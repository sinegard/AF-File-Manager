package com.affilemanager.app.transfer

import android.Manifest
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.rules.ActivityScenarioRule
import androidx.test.platform.app.InstrumentationRegistry
import com.affilemanager.app.AFFileManagerApplication
import com.affilemanager.app.MainActivity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class NearbyDirectHostAndroidTest {
    @get:Rule val screen = ActivityScenarioRule(MainActivity::class.java)

    @Test fun anOwnedTemporaryGroupHasAPrivateAddressAndQrOnlyCredentials() = runBlocking<Unit> {
        val test = InstrumentationRegistry.getInstrumentation()
        org.junit.Assume.assumeTrue(InstrumentationRegistry.getArguments().getString("afTestDirectHost") == "1" &&
            android.os.Build.MODEL.contains("sdk", true) && android.os.Build.VERSION.SDK_INT >= 33)
        val app = ApplicationProvider.getApplicationContext<AFFileManagerApplication>()
        test.uiAutomation.grantRuntimePermission(app.packageName, Manifest.permission.NEARBY_WIFI_DEVICES)
        check(WifiDirectController.state.value.status == WifiDirectStatus.IDLE)
        val own = java.io.File(app.cacheDir, "af-host-${System.nanoTime()}").apply { check(mkdir()) }
        try {
            val cancelled = WifiDirectAttempt(app)
            val hostAttempt = WifiDirectAttempt(app)
            test.runOnMainSync {
                assertTrue(cancelled.start())
                cancelled.cancel()
                assertEquals(WifiDirectStatus.IDLE, WifiDirectController.state.value.status)
                assertTrue(hostAttempt.start())
            }
            val result = withTimeout(50_000L) { WifiDirectController.state.first {
                it.status in setOf(WifiDirectStatus.CONNECTED, WifiDirectStatus.ERROR)
            } }
            assertEquals(result.message, WifiDirectStatus.CONNECTED, result.status)
            assertTrue(result.isGroupOwner)
            val host = requireNotNull(result.groupOwnerAddress)
            assertTrue(NearbyPairing.isPrivateIpv4(host))
            val link = requireNotNull(WifiDirectController.hostLink(host))
            assertNull(WifiDirectController.hostLink("203.0.113.1"))
            test.runOnMainSync {
                val unrelated = WifiDirectAttempt(app)
                assertFalse(unrelated.start())
                unrelated.cancel()
                cancelled.cancel()
                assertTrue(hostAttempt.current)
                hostAttempt.handOff()
                hostAttempt.cancel()
                WifiDirectController.discover(app)
            }
            assertSame(link, WifiDirectController.hostLink(host))
            LanTransferController.start(app, own.path, phoneReceiver = true, groupMode = true, bindAddress = host)
            val listener = withTimeout(15_000) { LanTransferController.state.first {
                it.status in setOf(LanTransferStatus.RUNNING, LanTransferStatus.ERROR)
            } }
            assertEquals(listener.message, LanTransferStatus.RUNNING, listener.status)
            val group = withTimeout(5_000) { NearbyGroupController.state.first { it.status == NearbyGroupStatus.HOSTING } }
            val invitation = NearbyGroupInvite(requireNotNull(group.organizer), group.groupName)
            assertEquals(host, invitation.organizer.host)
            assertTrue(listener.phoneReceiver && listener.groupMode)
            val scanned = NearbyScan.parse(link.displayPayload(invitation.encoded()))
            assertTrue(scanned.group == invitation && scanned.link?.passphrase == link.passphrase)
            assertFalse(invitation.encoded().contains(link.passphrase))
        } finally {
            LanTransferController.stop(app)
            withTimeout(10_000) { while (LanTransferController.state.value.status == LanTransferStatus.RUNNING) delay(50) }
            test.runOnMainSync { WifiDirectController.stop(app) }
            check(own.deleteRecursively())
        }
        assertEquals(WifiDirectStatus.IDLE, WifiDirectController.state.value.status)
    }
}
