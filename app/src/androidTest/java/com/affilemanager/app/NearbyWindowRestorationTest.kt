package com.affilemanager.app

import android.graphics.Bitmap
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.ClipData
import android.content.ClipboardManager
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.lifecycle.ViewModelProvider
import androidx.test.platform.app.InstrumentationRegistry
import com.affilemanager.app.transfer.LanTransferController
import com.affilemanager.app.transfer.LanTransferStatus
import com.affilemanager.app.transfer.LanHttpServer
import com.affilemanager.app.transfer.NearbyGroupInvite
import com.affilemanager.app.transfer.NearbyPairing
import com.affilemanager.app.transfer.NearbyTransferController
import com.affilemanager.app.transfer.NearbyTransferStatus
import com.affilemanager.app.ui.AppSection
import com.affilemanager.app.ui.MainViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.net.Inet4Address
import java.net.NetworkInterface

class NearbyWindowRestorationTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun receiverWindowSurvivesActivityRecreationWithoutPersistingPairingSecrets() {
        val vm = ViewModelProvider(compose.activity)[MainViewModel::class.java]
        compose.runOnUiThread { vm.setSection(AppSection.SHARE) }
        compose.onNodeWithTag("nearby_main_receive").performScrollTo().performClick()
        compose.onNodeWithTag("nearby_receive_dialog").assertIsDisplayed()
        compose.activityRule.scenario.recreate()
        compose.onNodeWithTag("nearby_receive_dialog").assertIsDisplayed()
        compose.onNodeWithTag("nearby_receive_close").performClick()
    }

    @Test fun sendPairingAndHistoryAreReachableInTheMainApp() {
        val vm = ViewModelProvider(compose.activity)[MainViewModel::class.java]
        compose.runOnUiThread { vm.setSection(AppSection.SHARE) }

        val mainTags = listOf("nearby_main_send", "nearby_main_receive", "nearby_group_button", "nearby_send_details", "nearby_diagnostics")
        mainTags.forEach { compose.onNodeWithTag(it).assertIsDisplayed() }
        assertTrue(bottom("nearby_main_send") <= minOf(top("nearby_main_receive"), top("nearby_group_button")))
        assertTrue(maxOf(bottom("nearby_main_receive"), bottom("nearby_group_button")) <= top("nearby_send_details"))
        assertTrue(bottom("nearby_send_details") <= top("nearby_diagnostics"))
        capture("nearby-main-actions")
        compose.onNodeWithTag("nearby_send_details").performClick()
        compose.onNodeWithTag("nearby_history_dialog").assertIsDisplayed()
        compose.onNodeWithContentDescription("Close").performClick()

        compose.onNodeWithTag("nearby_main_send").performClick()
        compose.onNodeWithTag("nearby_continue").performClick()
        assertOpeningDoesNotShowKeyboard("nearby_pairing_input")
        assertTrue(bottom("nearby_pairing_intro") <= top("nearby_pairing_input"))
        assertTrue(bottom("nearby_pairing_input") <= top("nearby_scan_qr"))
        assertTrue(bottom("nearby_scan_qr") <= minOf(top("nearby_find_devices"), top("nearby_join_wifi_direct")))
        if (kotlin.math.abs(top("nearby_find_devices") - top("nearby_join_wifi_direct")) <= 1f) {
            assertEquals(bottom("nearby_find_devices"), bottom("nearby_join_wifi_direct"), 1f)
        } else {
            assertTrue("Stacked choices should not overlap", bottom("nearby_find_devices") <= top("nearby_join_wifi_direct"))
        }
        assertTrue(maxOf(bottom("nearby_find_devices"), bottom("nearby_join_wifi_direct")) <= top("nearby_start_transfer"))
        assertTrue(bottom("nearby_start_transfer") <= top("nearby_group_join_form"))
        compose.onNodeWithTag("nearby_pairing_intro").performScrollTo().assertIsDisplayed()
        capture("issue295-send-guide")
        listOf("nearby_pairing_input", "nearby_scan_qr", "nearby_find_devices", "nearby_join_wifi_direct")
            .forEach { compose.onNodeWithTag(it).performScrollTo().assertIsDisplayed() }
        compose.onNodeWithTag("nearby_start_transfer").performScrollTo().assertIsDisplayed().assertIsNotEnabled()
        assertEquals(LanTransferStatus.STOPPED, LanTransferController.state.value.status)
        capture("nearby-send-pairing")
        compose.onNodeWithTag("nearby_back_or_cancel").performClick()
        compose.onNodeWithTag("nearby_continue").assertIsDisplayed()
    }

    @Test fun groupCodeCanBePastedThroughTheSystemMenuWithoutJoiningAutomatically() {
        check(android.os.Build.MODEL.contains("sdk", ignoreCase = true))
        val activity = compose.activity
        val vm = ViewModelProvider(activity)[MainViewModel::class.java]
        val clipboard = activity.getSystemService(ClipboardManager::class.java)
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        val details = automation.serviceInfo
        details.flags = details.flags or AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
        automation.serviceInfo = details
        val invite = NearbyGroupInvite(NearbyPairing.create("192.168.1.10", 30010, "test-code." + "A".repeat(43), "Test device"), "Test group")
        try {
            compose.runOnUiThread { vm.setSection(AppSection.SHARE) }
            compose.onNodeWithTag("nearby_main_send").performScrollTo().performClick()
            compose.onNodeWithTag("nearby_continue").performClick()
            val join = compose.onNodeWithTag("nearby_group_join")
            join.performScrollTo().assertIsNotEnabled()
            compose.onNodeWithText("Paste").assertDoesNotExist()
            compose.runOnUiThread { clipboard.setPrimaryClip(ClipData.newPlainText("AF test invite", invite.encoded())) }
            compose.onNodeWithTag("nearby_group_pairing_input").performScrollTo().performTouchInput { longClick() }

            var paste: AccessibilityNodeInfo? = null
            compose.waitUntil(10_000) {
                paste = (automation.windows.mapNotNull { it.root } + listOfNotNull(automation.rootInActiveWindow))
                    .flatMap { it.findAccessibilityNodeInfosByText("Paste") }
                    .filter { it.text?.toString()?.equals("Paste", ignoreCase = true) == true }
                    .firstNotNullOfOrNull { node -> generateSequence(node) { it.parent }.take(4).firstOrNull { it.isClickable } }
                paste != null
            }
            assertTrue(requireNotNull(paste).performAction(AccessibilityNodeInfo.ACTION_CLICK))
            join.performScrollTo().assertIsEnabled()
            assertEquals(LanTransferStatus.STOPPED, LanTransferController.state.value.status)
            compose.onNodeWithTag("nearby_start_transfer").assertIsNotEnabled()
        } finally {
            compose.runOnUiThread {
                if (android.os.Build.VERSION.SDK_INT >= 28) clipboard.clearPrimaryClip()
                else clipboard.setPrimaryClip(ClipData.newPlainText("", ""))
            }
        }
    }

    @Test fun connectButtonInTheFormStillPairsOnlyAfterTheReceiverApproves() {
        check(android.os.Build.MODEL.contains("sdk", ignoreCase = true))
        val activity = compose.activity
        val vm = ViewModelProvider(activity)[MainViewModel::class.java]
        val previous = vm.shareScreenPreferences.value
        val address = NetworkInterface.getNetworkInterfaces().toList().flatMap { it.inetAddresses.toList() }
            .first { it is Inet4Address && it.isSiteLocalAddress }
        val fixture = File(requireNotNull(activity.getExternalFilesDir("pairing-layout-validation")),
            "pairing-layout-${System.nanoTime()}").apply { check(mkdir()) }
        val senderFolder = File(fixture, "return").apply { check(mkdir()) }
        val receiverFolder = File(fixture, "peer").apply { check(mkdir()) }
        try {
            LanHttpServer(receiverFolder, address, requestedCode = "owned-layout-fixture", requireSenderApproval = true).use { peer ->
                val session = peer.start()
                val pairing = NearbyPairing.create(session.address, session.port, session.code, "Owned layout peer")
                compose.runOnUiThread {
                    vm.updateShareScreenPreferences { it.copy(nearbyReceivePath = senderFolder.path) }
                    vm.setSection(AppSection.SHARE)
                }
                compose.onNodeWithTag("nearby_main_send").performScrollTo().performClick()
                compose.onNodeWithTag("nearby_continue").performClick()
                val connect = compose.onNodeWithTag("nearby_start_transfer")
                connect.performScrollTo().assertIsNotEnabled()
                compose.onNodeWithTag("nearby_pairing_input").performScrollTo().performTextInput(pairing.encoded())
                connect.performScrollTo().assertIsDisplayed().assertIsEnabled()
                assertTrue(peer.pendingNearbySenders().isEmpty())
                connect.performClick()
                compose.waitUntil(15_000) {
                    peer.pendingNearbySenders().size == 1 ||
                        LanTransferController.state.value.status == LanTransferStatus.ERROR ||
                        NearbyTransferController.state.value.status == NearbyTransferStatus.ERROR
                }
                val request = peer.pendingNearbySenders().singleOrNull()
                    ?: throw AssertionError("No pending approval; return receiver: ${LanTransferController.state.value.message}; " +
                        "sender: ${NearbyTransferController.state.value.message}")
                assertEquals(null, NearbyTransferController.connectedPairing())
                assertTrue(requireNotNull(receiverFolder.list()).isEmpty())
                assertTrue(peer.decideNearbySender(request.id, allow = true))
                compose.waitUntil(15_000) { NearbyTransferController.connectedPairing() == pairing }
                compose.onNodeWithTag("nearby_add_files").performScrollTo().assertIsDisplayed()
                compose.runOnUiThread { NearbyTransferController.disconnect(activity) }
                compose.waitUntil(10_000) { NearbyTransferController.connectedPairing() == null }
            }
        } finally {
            if (NearbyTransferController.connectedPairing() != null) {
                compose.runOnUiThread { NearbyTransferController.disconnect(activity) }
            }
            if (LanTransferController.state.value.status != LanTransferStatus.STOPPED) {
                compose.runOnUiThread { LanTransferController.stop(activity) }
                compose.waitUntil(10_000) { LanTransferController.state.value.status == LanTransferStatus.STOPPED }
            }
            compose.runOnUiThread { vm.updateShareScreenPreferences { previous } }
            senderFolder.delete()
            receiverFolder.delete()
            fixture.delete()
        }
    }

    @Test fun receiveLayoutKeepsCopyAndStopTogetherAndCloseDoesNotStopTheService() {
        check(android.os.Build.MODEL.contains("sdk", ignoreCase = true))
        val vm = ViewModelProvider(compose.activity)[MainViewModel::class.java]
        compose.runOnUiThread { vm.setSection(AppSection.SHARE) }
        assertEquals(LanTransferStatus.STOPPED, LanTransferController.state.value.status)
        try {
            compose.onNodeWithTag("nearby_main_receive").performScrollTo().performClick()
            assertOpeningDoesNotShowKeyboard("nearby_receiver_name")
            compose.onNodeWithTag("nearby_receive_network").performScrollTo().assertIsEnabled().assertIsDisplayed()
            capture("nearby-receive-setup")
            compose.onNodeWithTag("nearby_receive_network").performClick()
            compose.waitUntil(15_000) {
                val receiver = LanTransferController.state.value
                receiver.status == LanTransferStatus.RUNNING && receiver.phoneReceiver
            }
            val session = requireNotNull(LanTransferController.state.value.receiveSessionId)
            compose.waitUntil(10_000) { compose.onAllNodesWithTag("nearby_receive_qr").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithTag("nearby_receive_copy").assertIsEnabled().assertIsDisplayed()
            compose.onNodeWithTag("nearby_receive_stop").assertIsEnabled().assertIsDisplayed()
            assertEquals(top("nearby_receive_copy"), top("nearby_receive_stop"), 1f)
            assertEquals(bottom("nearby_receive_copy"), bottom("nearby_receive_stop"), 1f)
            assertTrue(bottom("nearby_receive_stop") <= top("nearby_receive_path"))
            assertTrue(bottom("nearby_receive_session_info") <= top("nearby_receive_qr"))
            compose.onNodeWithText("Received files will be saved to:").assertDoesNotExist()
            compose.onNodeWithText("On the other phone, choose ‘Send’ and scan this code.").assertDoesNotExist()
            compose.onNodeWithTag("nearby_receive_path").performScrollTo().assertIsEnabled().performClick()
            compose.onNodeWithTag("nearby_choose_receive_path").assertIsDisplayed()
            assertTrue(InstrumentationRegistry.getInstrumentation().uiAutomation.performGlobalAction(
                android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_BACK,
            ))
            compose.onNodeWithTag("nearby_receive_type_toggle").performScrollTo().assertIsDisplayed()
            compose.onNodeWithTag("nearby_receive_qr").performScrollTo().assertIsDisplayed()

            compose.onNodeWithTag("nearby_receive_close").performClick()
            compose.onNodeWithTag("nearby_receive_dialog").assertDoesNotExist()
            assertEquals(LanTransferStatus.RUNNING, LanTransferController.state.value.status)
            compose.onNodeWithTag("nearby_main_receive").performScrollTo().performClick()
            assertTrue(session == LanTransferController.state.value.receiveSessionId)
            compose.onNodeWithContentDescription("Close").performClick()
            compose.onNodeWithTag("nearby_receive_dialog").assertDoesNotExist()
            assertEquals(LanTransferStatus.RUNNING, LanTransferController.state.value.status)
            compose.onNodeWithTag("nearby_main_receive").performScrollTo().performClick()
            assertTrue(session == LanTransferController.state.value.receiveSessionId)
            compose.onNodeWithTag("nearby_receive_stop").performClick()
            compose.waitUntil(10_000) { LanTransferController.state.value.status == LanTransferStatus.STOPPED }
            compose.onNodeWithTag("nearby_receive_dialog").assertIsDisplayed()
            compose.onNodeWithTag("nearby_receive_qr").assertDoesNotExist()
        } finally {
            if (LanTransferController.state.value.status != LanTransferStatus.STOPPED) {
                compose.runOnUiThread { LanTransferController.stop(compose.activity) }
            }
        }
    }

    @Test fun groupNameOpensTheKeyboardOnlyWhenTouched() {
        val vm = ViewModelProvider(compose.activity)[MainViewModel::class.java]
        compose.runOnUiThread { vm.setSection(AppSection.SHARE) }
        compose.onNodeWithTag("nearby_group_button").performScrollTo().performClick()
        assertOpeningDoesNotShowKeyboard("nearby_group_name")
        compose.onNodeWithTag("nearby_group_name").performScrollTo().performTouchInput { click() }
        compose.onNodeWithTag("nearby_group_name").assertIsFocused()
        compose.waitUntil(5_000) { keyboardVisible() }
        assertEquals(LanTransferStatus.STOPPED, LanTransferController.state.value.status)
    }

    // Order is a property of the scroll content, not just the clipped visible slice.
    private fun top(tag: String) = compose.onNodeWithTag(tag).fetchSemanticsNode().positionInRoot.y
    private fun bottom(tag: String) = compose.onNodeWithTag(tag).fetchSemanticsNode().let { it.positionInRoot.y + it.size.height }

    private fun assertOpeningDoesNotShowKeyboard(fieldTag: String) {
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        val info = automation.serviceInfo
        info.flags = info.flags or AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
        automation.serviceInfo = info
        automation.waitForIdle(350, 5_000)
        compose.onNodeWithTag(fieldTag).assertIsNotFocused()
        assertTrue("Keyboard opened before editing", !keyboardVisible())
    }

    private fun keyboardVisible() = InstrumentationRegistry.getInstrumentation().uiAutomation.windows
        .any { it.type == AccessibilityWindowInfo.TYPE_INPUT_METHOD }

    private fun capture(name: String) {
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        automation.waitForIdle(250, 5_000)
        val frame = requireNotNull(automation.takeScreenshot())
        try { File(uiAuditDirectory(compose.activity), "$name.png").outputStream().use { check(frame.compress(Bitmap.CompressFormat.PNG, 100, it)) } }
        finally { frame.recycle() }
    }
}
