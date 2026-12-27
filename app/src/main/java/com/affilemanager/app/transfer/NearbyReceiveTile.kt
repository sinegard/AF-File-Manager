package com.affilemanager.app.transfer

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.affilemanager.app.AFFileManagerApplication
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import androidx.core.service.quicksettings.PendingIntentActivityWrapper
import androidx.core.service.quicksettings.TileServiceCompat

enum class NearbyEntry { SEND, DISCOVER, RECEIVE }

internal object NearbyShortcuts {
    const val RECEIVE = "com.affilemanager.app.NearbyReceiveShortcut"
    const val DISCOVER = "com.affilemanager.app.NearbyDevicesShare"
    const val OPEN = "com.affilemanager.app.NearbyOpenShare"
    private const val RECEIVE_ACTION = "com.affilemanager.app.action.QUICK_RECEIVE"

    fun receive(context: Context): Intent = Intent(RECEIVE_ACTION)
        .setClassName(context, RECEIVE)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)

    fun fromTile(context: Context, intent: Intent): Boolean =
        intent.component == android.content.ComponentName(context, RECEIVE) &&
            intent.action == RECEIVE_ACTION && intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY == 0
}

internal enum class NearbyTileMode { READY, STARTING, RECEIVING, OCCUPIED }

internal fun nearbyTileMode(lan: LanTransferState, wifi: WifiDirectState, sending: Boolean): NearbyTileMode {
    if (lan.status == LanTransferStatus.STARTING || lan.status == LanTransferStatus.RUNNING) {
        if (!lan.phoneReceiver || lan.groupMode || lan.protocol != LanTransferProtocol.WEB || !lan.directReceive) {
            return NearbyTileMode.OCCUPIED
        }
        if (lan.status == LanTransferStatus.STARTING) return NearbyTileMode.STARTING
        return NearbyTileMode.RECEIVING
    }
    return if (sending || wifi.status !in setOf(WifiDirectStatus.IDLE, WifiDirectStatus.ERROR))
        NearbyTileMode.OCCUPIED else NearbyTileMode.READY
}

class NearbyReceiveTile : TileService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var listening: Job? = null
    private var starting: Job? = null

    private fun mode(): NearbyTileMode = nearbyTileMode(
        LanTransferController.state.value, WifiDirectController.state.value,
        NearbyTransferController.connection.state.value != null ||
            NearbyTransferController.state.value.status in setOf(NearbyTransferStatus.STARTING, NearbyTransferStatus.RUNNING),
    )

    override fun onStartListening() {
        super.onStartListening()
        listening?.cancel()
        listening = scope.launch {
            combine(LanTransferController.state, WifiDirectController.state, NearbyTransferController.state,
                NearbyTransferController.connection.state) { _, _, _, _ -> mode() }
                .distinctUntilChanged().collect { mode ->
                    qsTile?.apply {
                        state = when (mode) {
                            NearbyTileMode.OCCUPIED -> Tile.STATE_UNAVAILABLE
                            NearbyTileMode.RECEIVING -> Tile.STATE_ACTIVE
                            else -> Tile.STATE_INACTIVE
                        }
                        updateTile()
                    }
                }
        }
    }

    override fun onStopListening() {
        listening?.cancel()
        super.onStopListening()
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    override fun onClick() {
        super.onClick()
        if (isLocked) unlockAndRun { toggle() } else toggle()
    }

    private fun toggle() {
        if (starting?.isActive == true || isLocked) return
        val graph = (application as AFFileManagerApplication).graph
        if (graph.appLock.enabled.value) return openReceive()
        when (mode()) {
            NearbyTileMode.OCCUPIED -> return
            NearbyTileMode.RECEIVING, NearbyTileMode.STARTING -> {
                LanTransferController.stop(this)
                return
            }
            NearbyTileMode.READY -> Unit
        }
        if (!WifiDirectController.hasPermission(this) ||
            !getSystemService(android.app.NotificationManager::class.java).areNotificationsEnabled()) return openReceive()
        starting = scope.launch {
            try {
                val (prefs, password, roots) = withContext(Dispatchers.IO) {
                    val primary = android.os.Environment.getExternalStorageDirectory().absolutePath
                    val prefs = graph.uiPreferences.loadShare(primary, android.os.Build.MODEL.take(80).ifBlank { "Android phone" })
                    val path = prefs.nearbyReceivePath
                    if (!path.startsWith("content://")) {
                        val folder = java.io.File(path)
                        require(folder.isDirectory && folder.canWrite())
                    }
                    Triple(prefs, graph.nearbyPasswords.read(NearbyPasswords.Use.RECEIVE),
                        graph.localFiles.roots().map { it.path })
                }
                if (isLocked || graph.appLock.enabled.value || mode() != NearbyTileMode.READY) return@launch
                LanTransferController.start(this@NearbyReceiveTile, prefs.nearbyReceivePath, prefs.durationMinutes,
                    options = LanTransferOptions(password = password.orEmpty()), receiverName = prefs.receiverName,
                    receiveConfiguration = NearbyReceiveConfiguration.from(prefs, roots),
                    phoneReceiver = true, createDirectGroup = true)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                openReceive()
            }
        }
    }

    private fun openReceive() {
        val receive = PendingIntentActivityWrapper(this, 0, NearbyShortcuts.receive(this),
            PendingIntent.FLAG_UPDATE_CURRENT, /* isMutable = */ false)
        TileServiceCompat.startActivityAndCollapse(this, receive)
    }
}
