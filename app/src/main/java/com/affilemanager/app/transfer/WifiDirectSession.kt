@file:Suppress("DEPRECATION")

package com.affilemanager.app.transfer

import android.Manifest
import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.NetworkInfo
import android.net.wifi.p2p.WifiP2pConfig
import android.net.wifi.p2p.WifiP2pDevice
import android.net.wifi.p2p.WifiP2pManager
import android.location.LocationManager
import androidx.core.location.LocationManagerCompat
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.net.wifi.WpsInfo
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class WifiDirectStatus { IDLE, DISCOVERING, CREATING_GROUP, CONNECTING, CONNECTED, ERROR }

/** A dialog may release its own attempt until the transfer service takes responsibility. */
internal class WifiDirectAttempt(context: Context) {
    private val app = context.applicationContext
    private var ticket: Long? = null
    val current get() = ticket == WifiDirectController.generation

    fun start(action: (Context) -> Unit = WifiDirectController::createGroup): Boolean {
        check(Looper.myLooper() == Looper.getMainLooper())
        val before = WifiDirectController.generation
        action(app)
        if (before == WifiDirectController.generation) return false
        ticket = WifiDirectController.generation
        return true
    }

    fun handOff() { ticket = null }

    fun cancel() {
        if (current) WifiDirectController.stop(app)
        handOff()
    }
}

data class WifiDirectPeer(
    val name: String,
    val address: String,
)

data class WifiDirectState(
    val status: WifiDirectStatus = WifiDirectStatus.IDLE,
    val peers: List<WifiDirectPeer> = emptyList(),
    val groupOwnerAddress: String? = null,
    val isGroupOwner: Boolean = false,
    val message: String? = null,
)

/**
 * Owns one process-local Android Wi-Fi Direct group or peer connection.
 *
 * Wi-Fi Direct only supplies the private link. Authentication, file admission, atomic writes,
 * cancellation, and progress continue through the existing nearby-transfer HTTP protocol.
 */
object WifiDirectController {
    private enum class Role { NONE, HOST, CLIENT }

    private val mutableState = MutableStateFlow(WifiDirectState())
    val state: StateFlow<WifiDirectState> = mutableState.asStateFlow()

    private val mainHandler = Handler(Looper.getMainLooper())
    private var applicationContext: Context? = null
    private var manager: WifiP2pManager? = null
    private var channel: WifiP2pManager.Channel? = null
    private var receiverRegistered = false
    private var role = Role.NONE
    internal var generation = 0L
        private set
    private var retry: Runnable? = null
    private var pendingAction: DirectAction? = null
    private var releasing: WifiP2pManager.Channel? = null
    private var ownsConnection = false
    private var directLink: NearbyDirectLink? = null
    private var refresh: Runnable? = null
    private var deadline: Runnable? = null

    internal fun hostLink(address: String): NearbyDirectLink? = directLink?.takeIf {
        val state = mutableState.value
        role == Role.HOST && ownsConnection && state.status == WifiDirectStatus.CONNECTED &&
            state.isGroupOwner && state.groupOwnerAddress == address
    }

    internal fun connectedTo(link: NearbyDirectLink, host: String): Boolean {
        val state = mutableState.value
        return role == Role.CLIENT && state.status == WifiDirectStatus.CONNECTED &&
            !state.isGroupOwner && state.groupOwnerAddress == host &&
            (directLink == null || (directLink?.networkName == link.networkName && directLink?.passphrase == link.passphrase))
    }

    private val receiver = object : BroadcastReceiver() {
        @Suppress("DEPRECATION")
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                WifiP2pManager.WIFI_P2P_STATE_CHANGED_ACTION -> {
                    val enabled = intent.getIntExtra(
                        WifiP2pManager.EXTRA_WIFI_STATE,
                        WifiP2pManager.WIFI_P2P_STATE_DISABLED,
                    ) == WifiP2pManager.WIFI_P2P_STATE_ENABLED
                    if (!enabled && role != Role.NONE) fail("Wi-Fi Direct yra išjungtas")
                }
                WifiP2pManager.WIFI_P2P_PEERS_CHANGED_ACTION ->
                    if (mutableState.value.status == WifiDirectStatus.DISCOVERING) requestPeers()
                WifiP2pManager.WIFI_P2P_CONNECTION_CHANGED_ACTION -> {
                    val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        intent.getParcelableExtra(WifiP2pManager.EXTRA_NETWORK_INFO, NetworkInfo::class.java)
                    } else {
                        @Suppress("DEPRECATION")
                        intent.getParcelableExtra(WifiP2pManager.EXTRA_NETWORK_INFO)
                    }
                    if (info?.isConnected == true && ownsConnection) requestConnectionInfo()
                    else if (role != Role.NONE && mutableState.value.status == WifiDirectStatus.CONNECTED) {
                        fail("Wi-Fi Direct ryšys nutrūko")
                    }
                }
            }
        }
    }

    fun requiredPermissions(): Array<String> =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) arrayOf(Manifest.permission.NEARBY_WIFI_DEVICES)
        else arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION)

    fun hasPermission(context: Context): Boolean {
        val required = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) Manifest.permission.NEARBY_WIFI_DEVICES
            else Manifest.permission.ACCESS_FINE_LOCATION
        return ContextCompat.checkSelfPermission(context, required) == PackageManager.PERMISSION_GRANTED
    }

    @SuppressLint("MissingPermission")
    fun createGroup(context: Context) = onMain {
        val app = context.applicationContext
        if (!begin(app, WifiDirectStatus.CREATING_GROUP)) return@onMain
        role = Role.HOST
        withManager(app) { wifi, activeChannel ->
            whenFree(wifi, activeChannel) { retryBusy ->
                val listener = directAction(wifi, activeChannel, retryBusy,
                    onSuccess = { ownsConnection = true; requestConnectionInfo() },
                    fallback = "Wi-Fi Direct grupės sukurti nepavyko",
                )
                if (Build.VERSION.SDK_INT >= 29) {
                    // AF generates fresh group credentials. Never read or reuse saved network credentials.
                    val link = NearbyDirectLink.fresh()
                    directLink = link
                    wifi.createGroup(activeChannel, link.config(), listener)
                } else wifi.createGroup(activeChannel, listener)
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun discover(context: Context) = onMain {
        val app = context.applicationContext
        if (!begin(app, WifiDirectStatus.DISCOVERING)) return@onMain
        role = Role.CLIENT
        if (!locationEnabled(app)) return@onMain fail(LOCATION_REQUIRED)
        withManager(app) { wifi, activeChannel ->
            whenFree(wifi, activeChannel) { retryBusy ->
                wifi.discoverPeers(activeChannel, DirectAction(wifi, activeChannel, retryBusy, connecting = false,
                    onSuccess = { scheduleRefresh(); requestPeers() },
                    fallback = "Wi-Fi Direct įrenginių paieška nepavyko",
                ))
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun connect(context: Context, peer: WifiDirectPeer) = onMain {
        val app = context.applicationContext
        if (peer.address.isBlank() || !begin(app, WifiDirectStatus.CONNECTING)) return@onMain
        role = Role.CLIENT
        withManager(app) { wifi, activeChannel ->
            val config = WifiP2pConfig().apply {
                deviceAddress = peer.address
                wps.setup = WpsInfo.PBC
                groupOwnerIntent = 0
            }
            whenFree(wifi, activeChannel) { retryBusy ->
                wifi.connect(activeChannel, config, directAction(wifi, activeChannel, retryBusy,
                    onSuccess = { ownsConnection = true; requestConnectionInfo() },
                    fallback = "Prisijungti per Wi-Fi Direct nepavyko",
                ))
            }
        }
    }

    @androidx.annotation.RequiresApi(29)
    private fun NearbyDirectLink.config(): WifiP2pConfig = WifiP2pConfig.Builder()
        .setNetworkName(networkName).setPassphrase(passphrase).enablePersistentMode(false).build()

    @SuppressLint("MissingPermission")
    internal fun connectFromQr(context: Context, link: NearbyDirectLink) = onMain {
        val app = context.applicationContext
        if (!begin(app, WifiDirectStatus.CONNECTING)) return@onMain
        if (Build.VERSION.SDK_INT < 29) return@onMain fail("Prisijungti per Wi-Fi Direct nepavyko")
        role = Role.CLIENT
        directLink = link
        withManager(app) { wifi, activeChannel ->
            whenFree(wifi, activeChannel) { retryBusy ->
                wifi.connect(activeChannel, link.config(), directAction(wifi, activeChannel, retryBusy,
                    onSuccess = { ownsConnection = true; requestConnectionInfo() },
                    fallback = "Prisijungti per Wi-Fi Direct nepavyko",
                ))
            }
        }
    }

    private fun begin(app: Context, status: WifiDirectStatus): Boolean {
        if (ownsConnection || mutableState.value.status in setOf(WifiDirectStatus.CREATING_GROUP, WifiDirectStatus.CONNECTING)) return false
        generation++
        clearTimers()
        directLink = null
        mutableState.value = WifiDirectState(status = status)
        if (!hasPermission(app)) {
            fail("Wi-Fi Direct leidimas nesuteiktas")
            return false
        }
        val epoch = generation
        deadline = Runnable {
            if (generation == epoch && mutableState.value.status == status) {
                if (status == WifiDirectStatus.DISCOVERING && mutableState.value.peers.isNotEmpty()) {
                    clearTimers()
                    return@Runnable
                }
                fail(if (status == WifiDirectStatus.DISCOVERING) "Wi-Fi Direct įrenginių paieška nepavyko"
                     else "Prisijungti per Wi-Fi Direct nepavyko")
            }
        }.also { mainHandler.postDelayed(it, 45_000L) }
        return true
    }

    private fun clearTimers() {
        retry?.let(mainHandler::removeCallbacks)
        retry = null
        refresh?.let(mainHandler::removeCallbacks)
        deadline?.let(mainHandler::removeCallbacks)
        refresh = null
        deadline = null
    }

    private fun scheduleRefresh() {
        val epoch = generation
        refresh = Runnable {
            if (generation == epoch && mutableState.value.status == WifiDirectStatus.DISCOVERING) {
                scheduleRefresh()
                requestPeers()
            }
        }.also { mainHandler.postDelayed(it, 3_000L) }
    }

    private fun locationEnabled(context: Context): Boolean =
        context.getSystemService(LocationManager::class.java)?.let(LocationManagerCompat::isLocationEnabled) != false

    fun stop(context: Context) = onMain {
        val app = context.applicationContext
        generation++
        clearTimers()
        val owned = ownsConnection
        val previous = mutableState.value.status
        ownsConnection = false
        directLink = null
        role = Role.NONE
        val wifi = manager
        val activeChannel = channel
        mutableState.value = WifiDirectState()
        val pending = pendingAction
        pendingAction = null
        unregister()
        if (wifi == null || activeChannel == null) return@onMain
        if (!hasPermission(app)) return@onMain closeChannel(activeChannel)
        if (previous == WifiDirectStatus.DISCOVERING) {
            runCatching { wifi.stopPeerDiscovery(activeChannel, null) }
        }
        when {
            owned -> releaseOwned(wifi, activeChannel, previous == WifiDirectStatus.CONNECTING)
            // Android can report success *after* Back. Wait for that result before deciding
            // whether a group belongs to us. A rejected request never authorizes removal.
            pending != null -> holdForRelease(activeChannel)
            else -> closeChannel(activeChannel)
        }
    }

    private fun holdForRelease(active: WifiP2pManager.Channel) {
        releasing = active
        mainHandler.postDelayed({ if (releasing === active) closeChannel(active) }, 2_000L)
    }

    private fun closeChannel(active: WifiP2pManager.Channel) {
        if (releasing === active) releasing = null
        if (Build.VERSION.SDK_INT >= 27) runCatching { active.close() }
    }

    private fun releaseOwned(wifi: WifiP2pManager, active: WifiP2pManager.Channel, cancel: Boolean) {
        holdForRelease(active)
        runCatching {
            if (cancel) wifi.cancelConnect(active, null)
            wifi.removeGroup(active, object : WifiP2pManager.ActionListener {
                override fun onSuccess() = closeChannel(active)
                override fun onFailure(reason: Int) = closeChannel(active)
            })
        }.onFailure { closeChannel(active) }
    }

    @SuppressLint("MissingPermission")
    private fun requestPeers() {
        val wifi = manager ?: return
        val activeChannel = channel ?: return
        val context = applicationContext ?: return
        if (!hasPermission(context)) return fail("Wi-Fi Direct leidimas nesuteiktas")
        if (!locationEnabled(context)) return fail(LOCATION_REQUIRED)
        val epoch = generation
        val callback = WifiP2pManager.PeerListListener peersResult@{ list ->
            if (generation != epoch || mutableState.value.status != WifiDirectStatus.DISCOVERING) return@peersResult
            val peers = list.deviceList.asSequence()
                .filter { it.status != WifiP2pDevice.UNAVAILABLE }
                .map { device ->
                    WifiDirectPeer(
                        name = device.deviceName.takeUnless(String::isBlank) ?: "Wi-Fi Direct įrenginys",
                        address = device.deviceAddress.orEmpty(),
                    )
                }
                .filter { it.address.isNotBlank() }
                .distinctBy(WifiDirectPeer::address)
                .sortedBy { it.name.lowercase() }
                .take(MAX_VISIBLE_PEERS)
                .toList()
            mutableState.value = mutableState.value.copy(peers = peers, message = null)
        }
        try {
            wifi.requestPeers(activeChannel, callback)
        } catch (_: SecurityException) {
            fail("Wi-Fi Direct leidimas nesuteiktas")
        } catch (_: RuntimeException) {
            fail("Wi-Fi Direct įrenginių paieška nepavyko")
        }
    }

    @SuppressLint("MissingPermission")
    private fun requestConnectionInfo() {
        val wifi = manager ?: return
        val activeChannel = channel ?: return
        val context = applicationContext ?: return
        if (!hasPermission(context)) return fail("Wi-Fi Direct leidimas nesuteiktas")
        val epoch = generation
        val callback = WifiP2pManager.ConnectionInfoListener infoResult@{ info ->
            if (generation != epoch || !ownsConnection) return@infoResult
            val address = info.groupOwnerAddress?.hostAddress
            if (!info.groupFormed || address.isNullOrBlank()) {
                if (mutableState.value.status != WifiDirectStatus.CONNECTED && refresh == null) {
                    refresh = Runnable {
                        refresh = null
                        if (generation == epoch && ownsConnection) requestConnectionInfo()
                    }.also { mainHandler.postDelayed(it, 750L) }
                }
                return@infoResult
            }
            if (info.isGroupOwner != (role == Role.HOST) || !NearbyPairing.isPrivateIpv4(address)) {
                return@infoResult fail("Prisijungti per Wi-Fi Direct nepavyko")
            }
            clearTimers()
            mutableState.value = WifiDirectState(
                status = WifiDirectStatus.CONNECTED,
                groupOwnerAddress = address,
                isGroupOwner = info.isGroupOwner,
            )
        }
        try {
            wifi.requestConnectionInfo(activeChannel, callback)
        } catch (_: SecurityException) {
            fail("Wi-Fi Direct leidimas nesuteiktas")
        } catch (_: RuntimeException) {
            fail("Wi-Fi Direct ryšys nutrūko")
        }
    }

    @SuppressLint("MissingPermission")
    private fun whenFree(
        wifi: WifiP2pManager,
        activeChannel: WifiP2pManager.Channel,
        attempt: Int = 0,
        after: (retryBusy: () -> Unit) -> Unit,
    ) {
        val epoch = generation
        fun retryBusy() {
            if (generation != epoch || channel !== activeChannel) return
            if (attempt >= 4) return fail("Wi-Fi Direct šiuo metu užimtas")
            retry = Runnable {
                if (generation == epoch && channel === activeChannel) {
                    retry = null
                    whenFree(wifi, activeChannel, attempt + 1, after)
                }
            }.also { mainHandler.postDelayed(it, 200L shl attempt) }
        }
        if (releasing != null) return retryBusy()
        try {
            wifi.requestGroupInfo(activeChannel) { group ->
                if (generation != epoch || channel !== activeChannel) return@requestGroupInfo
                if (group != null) return@requestGroupInfo retryBusy()
                try {
                    after(::retryBusy)
                } catch (_: SecurityException) {
                    pendingAction = null
                    fail("Wi-Fi Direct leidimas nesuteiktas")
                } catch (_: RuntimeException) {
                    pendingAction = null
                    fail("Prisijungti per Wi-Fi Direct nepavyko")
                }
            }
        } catch (_: SecurityException) {
            fail("Wi-Fi Direct leidimas nesuteiktas")
        } catch (_: RuntimeException) {
            fail("Prisijungti per Wi-Fi Direct nepavyko")
        }
    }

    private fun withManager(
        context: Context,
        action: (WifiP2pManager, WifiP2pManager.Channel) -> Unit,
    ) {
        val wifi = context.getSystemService(Context.WIFI_P2P_SERVICE) as? WifiP2pManager
            ?: return fail("Šis telefonas nepalaiko Wi-Fi Direct")
        applicationContext = context
        manager = wifi
        try {
            val activeChannel = channel ?: run {
                val token = Any()
                channelToken = token
                wifi.initialize(context, Looper.getMainLooper()) {
                    if (channelToken === token && role != Role.NONE) {
                        channel = null
                        fail("Wi-Fi Direct ryšys nutrūko")
                    }
                }?.also { channel = it } ?: return fail("Šis telefonas nepalaiko Wi-Fi Direct")
            }
            register(context)
            action(wifi, activeChannel)
        } catch (_: SecurityException) {
            fail("Wi-Fi Direct leidimas nesuteiktas")
        } catch (_: RuntimeException) {
            fail("Prisijungti per Wi-Fi Direct nepavyko")
        }
    }

    private fun register(context: Context) {
        if (receiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(WifiP2pManager.WIFI_P2P_STATE_CHANGED_ACTION)
            addAction(WifiP2pManager.WIFI_P2P_PEERS_CHANGED_ACTION)
            addAction(WifiP2pManager.WIFI_P2P_CONNECTION_CHANGED_ACTION)
        }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_EXPORTED)
        receiverRegistered = true
    }

    private fun unregister() {
        val context = applicationContext
        if (receiverRegistered && context != null) runCatching { context.unregisterReceiver(receiver) }
        receiverRegistered = false
        applicationContext = null
        manager = null
        channelToken = null
        channel = null
    }

    private var channelToken: Any? = null

    private fun directAction(
        wifi: WifiP2pManager, active: WifiP2pManager.Channel, retryBusy: () -> Unit,
        onSuccess: () -> Unit, fallback: String,
    ) = DirectAction(wifi, active, retryBusy, true, onSuccess, fallback).also { pendingAction = it }

    private class DirectAction(
        private val wifi: WifiP2pManager,
        private val active: WifiP2pManager.Channel,
        private val retryBusy: () -> Unit,
        private val connecting: Boolean,
        private val onSuccess: () -> Unit,
        private val fallback: String,
    ) : WifiP2pManager.ActionListener {
        private val epoch = generation
        private val client = role == Role.CLIENT

        override fun onSuccess() {
            if (pendingAction === this) pendingAction = null
            if (epoch == generation) onSuccess.invoke()
            else if (connecting && releasing === active) releaseOwned(wifi, active, client)
        }

        override fun onFailure(reason: Int) {
            if (pendingAction === this) pendingAction = null
            when {
                epoch != generation -> if (connecting && releasing === active) closeChannel(active)
                reason == WifiP2pManager.BUSY -> retryBusy()
                else -> fail(failureMessage(reason, fallback))
            }
        }
    }

    private fun fail(message: String) {
        applicationContext?.let(::stop) ?: run { generation++; clearTimers(); directLink = null; role = Role.NONE }
        mutableState.value = WifiDirectState(status = WifiDirectStatus.ERROR, message = message)
    }

    private fun failureMessage(reason: Int, fallback: String): String = when (reason) {
        WifiP2pManager.P2P_UNSUPPORTED -> "Šis telefonas nepalaiko Wi-Fi Direct"
        WifiP2pManager.BUSY -> "Wi-Fi Direct šiuo metu užimtas"
        else -> fallback
    }

    private fun onMain(action: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) action() else mainHandler.post(action)
    }

    internal const val LOCATION_REQUIRED = "Įjunkite vietovės nustatymą, kad būtų galima rasti Wi-Fi Direct įrenginius."
    private const val MAX_VISIBLE_PEERS = 64
}
