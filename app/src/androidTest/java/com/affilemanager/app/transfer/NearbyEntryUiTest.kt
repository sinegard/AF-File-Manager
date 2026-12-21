package com.affilemanager.app.transfer

import android.content.ComponentName
import android.content.Intent
import android.os.Build
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModelProvider
import com.affilemanager.app.MainActivity
import com.affilemanager.app.ui.MainViewModel
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.io.File

class NearbyEntryUiTest {
    private lateinit var original: Intent
    private lateinit var activity: MainActivity

    @org.junit.Before fun prepareOwnedEmulator() {
        check(Build.MODEL.contains("sdk", true))
        activity = compose.activity
        original = activity.intent
        val app = activity.application
        val ui = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().uiAutomation
        WifiDirectController.requiredPermissions().forEach { permission ->
            android.os.ParcelFileDescriptor.AutoCloseInputStream(
                ui.executeShellCommand("pm grant ${app.packageName} $permission")
            ).use { it.readBytes() }
        }
        check(WifiDirectController.hasPermission(app))
    }

    @org.junit.After fun restoreScenarioIdentity() {
        // ActivityScenario matches teardown events against its initial launch intent,
        // even for singleTask activities which handled another real intent in the test.
        if (::original.isInitialized) compose.runOnUiThread { activity.intent = original }
    }
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    private fun displayed(tag: String) {
        compose.waitUntil(20_000) { compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag(tag).assertIsDisplayed()
    }

    @Test fun onlyPrivateTileCanOpenReceiveAndHistoryDoesNotReplayIt() {
        check(Build.MODEL.contains("sdk", true))
        val app = compose.activity.application
        val tile = NearbyShortcuts.receive(app)
        val mgr = app.packageManager
        assertFalse(mgr.getActivityInfo(requireNotNull(tile.component), 0).exported)
        assertEquals("android.permission.BIND_QUICK_SETTINGS_TILE",
            mgr.getServiceInfo(ComponentName(app, NearbyReceiveTile::class.java), 0).permission)
        assertFalse(NearbyShortcuts.fromTile(app, Intent(tile).setClass(app, MainActivity::class.java)))
        assertFalse(NearbyShortcuts.fromTile(app, Intent(tile).addFlags(Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY)))
        assertTrue(WifiDirectController.hasPermission(app))
        try {
            compose.runOnIdle { app.startActivity(tile) }
            displayed("nearby_receive_dialog")
            compose.waitUntil(12_000) { WifiDirectController.state.value.status != WifiDirectStatus.IDLE }
            assertNull(NearbyTransferController.connection.state.value)
        } finally {
            compose.runOnIdle { WifiDirectController.stop(app); LanTransferController.stop(app) }
        }
    }

    @Test fun viewShareOpensPreviewOnly() = share(NearbyShortcuts.OPEN)
    @Test fun deviceShareOpensDiscoveryWithoutSending() = share(NearbyShortcuts.DISCOVER)
    @Test fun ordinaryShareStaysInSender() = share(null)

    private fun share(target: String?) {
        check(Build.MODEL.contains("sdk", true))
        val app = compose.activity.application
        val vm = ViewModelProvider(compose.activity)[MainViewModel::class.java]
        val file = File(app.cacheDir, "shares/entry-${System.nanoTime()}.txt").apply {
            parentFile!!.mkdirs()
            writeText("AF test fixture")
        }
        try {
            val uri = FileProvider.getUriForFile(app, "${app.packageName}.files", file)
            fun choices(action: String) = app.packageManager.queryIntentActivities(
                Intent(action).setPackage(app.packageName).setType("text/plain"), 0
            ).map { it.activityInfo.name }
            assertTrue(choices(Intent.ACTION_SEND).containsAll(listOf(MainActivity::class.java.name,
                NearbyShortcuts.OPEN, NearbyShortcuts.DISCOVER)))
            assertFalse(choices(Intent.ACTION_SEND_MULTIPLE).contains(NearbyShortcuts.OPEN))
            assertTrue(choices(Intent.ACTION_SEND_MULTIPLE).contains(NearbyShortcuts.DISCOVER))
            val intent = Intent(Intent.ACTION_SEND).setClassName(app, target ?: MainActivity::class.java.name)
                .setType("text/plain").putExtra(Intent.EXTRA_STREAM, uri)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            compose.runOnIdle { app.startActivity(intent) }
            when (target) {
                NearbyShortcuts.OPEN -> {
                    compose.waitUntil(15_000) { vm.preview.value is com.affilemanager.app.ui.PreviewTarget.ContentFile }
                    compose.onNodeWithTag("nearby_send_dialog").assertDoesNotExist()
                }
                NearbyShortcuts.DISCOVER -> displayed("wifi_direct_discovery_dialog")
                else -> displayed("nearby_send_dialog")
            }
            assertNull(NearbyTransferController.connection.state.value)
            assertFalse(NearbyTransferController.state.value.status in
                setOf(NearbyTransferStatus.STARTING, NearbyTransferStatus.RUNNING))
        } finally {
            compose.runOnIdle { WifiDirectController.stop(app) }
            check(file.delete())
        }
    }
}
