package com.affilemanager.app.ui.screens

import android.content.res.Configuration
import android.os.LocaleList
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import com.affilemanager.app.AFFileManagerApplication
import com.affilemanager.app.transfer.*
import com.affilemanager.app.ui.theme.AFFileManagerTheme
import com.affilemanager.app.uiAuditDirectory
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.util.Locale

class NearbySenderConsentUiTest {
    @Test fun scanShowsOnlyTheTargetAndWaitsForAnExplicitTap() {
        val pair = NearbyPairing.create("192.168.49.1", 8443, "testonly." + "A".repeat(43), "Owned receiver")
        val scan = NearbyScan.parse(pair.encoded())
        var accepted = 0
        var cancelled = 0
        compose.setContent {
            MaterialTheme { NearbyScanDialog(scan, "Prisijungti", true, { cancelled++ }) { accepted++ } }
        }
        compose.onNodeWithText("Owned receiver").assertIsDisplayed()
        compose.onNodeWithText(pair.code, substring = true).assertDoesNotExist()
        compose.runOnIdle { assertEquals(0, accepted) }
        compose.onNodeWithTag("nearby_qr_connect").assertIsEnabled().performClick()
        compose.runOnIdle { assertEquals(1, accepted); assertEquals(0, cancelled) }
    }

    @Test fun generatedGroupQrImagesRoundTripAcrossDifferentTemporaryNetworks() {
        val app = ApplicationProvider.getApplicationContext<AFFileManagerApplication>()
        val host = NearbyPairing.create("192.168.49.1", 8443, "testonly." + "A".repeat(43))
        val group = NearbyGroupInvite(host, "Test group")
        val capture = File.createTempFile("af-direct-roundtrip", ".png", app.cacheDir)
        try {
            repeat(40) { index ->
                val expected = NearbyDirectLink.fresh().displayPayload(group.encoded())
                val bitmap = NearbyQrCode.create(expected, listOf(480, 720, 720, 1024)[index % 4])
                try {
                    capture.outputStream().use { check(bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)) }
                    assertTrue("QR round trip failed at $index", NearbyQrCode.decode(capture) == expected)
                } finally { bitmap.recycle() }
            }
        } finally { check(capture.delete()) }
    }

    @Test fun directGroupScanDoesNotStartWifiOnOpenOrShowPrivateCredentials() {
        val host = NearbyPairing.create("192.168.49.1", 8443, "testonly." + "A".repeat(43))
        val group = NearbyGroupInvite(host, "Test group")
        val link = NearbyDirectLink.fresh()
        val app = ApplicationProvider.getApplicationContext<AFFileManagerApplication>()
        val capture = File.createTempFile("af-direct-test", ".png", app.cacheDir)
        val rendered = NearbyQrCode.create(link.displayPayload(group.encoded()))
        val scan = try {
            capture.outputStream().use { check(rendered.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)) }
            NearbyScan.parse(NearbyQrCode.decode(capture))
        } finally {
            rendered.recycle()
            check(capture.delete())
        }
        assertTrue(scan.link?.passphrase == link.passphrase)
        assertEquals(group, scan.group)
        val before = WifiDirectController.state.value
        compose.setContent { MaterialTheme {
            NearbyScanDialog(scan, "Prisijungti", true, {}) { error("Scan alone does not grant consent") }
        } }
        compose.onNodeWithText("Test group").assertIsDisplayed()
        compose.onNodeWithText(link.passphrase, substring = true).assertDoesNotExist()
        compose.onNodeWithText(host.code, substring = true).assertDoesNotExist()
        compose.onNodeWithTag("nearby_qr_connect").assertIsDisplayed()
        compose.runOnIdle { assertEquals(before, WifiDirectController.state.value) }
    }

    @get:Rule val compose = createComposeRule()
    private val request = NearbySenderRequest("local-decision-id", "Owned sender with a deliberately long device name for layout", "192.168.1.20")
    private val state = LanTransferState(status = LanTransferStatus.RUNNING, phoneReceiver = true,
        receiveSessionId = "owned-session", pendingSenders = listOf(request))

    @Test fun lockHidesAllDecisionControlsAndCancelNeverApproves() {
        var unlocked by mutableStateOf(false)
        var current by mutableStateOf(state)
        val decisions = mutableListOf<Boolean>()
        compose.setContent { MaterialTheme { NearbySenderApprovalDialog(current, unlocked) { session, id, allow ->
            assertEquals(state.receiveSessionId, session); assertEquals(request.id, id); decisions += allow
            current = current.copy(pendingSenders = emptyList())
        } } }
        compose.onNodeWithTag("nearby_sender_allow").assertDoesNotExist()
        compose.onNodeWithTag("nearby_sender_name").assertDoesNotExist()
        compose.runOnIdle { unlocked = true }
        compose.onNodeWithTag("nearby_sender_allow").assertIsDisplayed()
        compose.onNodeWithTag("nearby_sender_deny").performClick()
        compose.runOnIdle { assertEquals(listOf(false), decisions) }
        compose.onNodeWithTag("nearby_sender_allow").assertDoesNotExist()
    }

    @Test fun backRejectsTheRequestInsteadOfSilentlyApprovingIt() {
        var current by mutableStateOf(state)
        val decisions = java.util.concurrent.CopyOnWriteArrayList<Boolean>()
        compose.setContent { MaterialTheme { NearbySenderApprovalDialog(current, true) { _, _, allow ->
            decisions += allow; current = current.copy(pendingSenders = emptyList())
        } } }
        compose.onNodeWithTag("nearby_sender_allow").assertIsDisplayed()
        // Compose visibility can precede Android transferring input focus from the previous IME/window.
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        automation.waitForIdle(300, 5_000)
        assertTrue(automation.performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_BACK))
        compose.waitUntil(5000) { decisions.isNotEmpty() }
        compose.runOnIdle { assertEquals(listOf(false), decisions) }
    }

    @Test fun largeTextEnglishLithuanianAndRtlKeepSeparateReadableDecisionControls() {
        var language by mutableStateOf("en")
        compose.setContent {
            val config = Configuration(LocalConfiguration.current).apply { setLocales(LocaleList(Locale.forLanguageTag(language))) }
            val density = LocalDensity.current
            CompositionLocalProvider(LocalConfiguration provides config, LocalDensity provides Density(density.density, 1.8f),
                LocalLayoutDirection provides if (language == "ar") LayoutDirection.Rtl else LayoutDirection.Ltr) {
                MaterialTheme { NearbySenderApprovalDialog(state, true) { _, _, _ -> } }
            }
        }
        for (tag in listOf("en", "lt", "ar")) {
            compose.runOnIdle { language = tag }
            compose.onNodeWithTag("nearby_sender_allow").assertIsDisplayed()
            compose.onNodeWithTag("nearby_sender_deny").assertIsDisplayed()
            compose.onNodeWithTag("nearby_sender_address").assertTextEquals(request.address)
            val allow = compose.onNodeWithTag("nearby_sender_allow").fetchSemanticsNode().boundsInRoot
            val deny = compose.onNodeWithTag("nearby_sender_deny").fetchSemanticsNode().boundsInRoot
            assertFalse("Approval and cancel overlap in $tag", allow.overlaps(deny))
            if (tag == "en") { compose.onNodeWithText("Confirm").assertExists(); compose.onNodeWithText("Patvirtinti").assertDoesNotExist() }
            if (tag == "lt") compose.onNodeWithText("Patvirtinti").assertExists()
            capture("receiver-consent-$tag-large.png")
        }
    }

    @Test fun discoverySelectionNeedsARealPrivateCodeAndCancelDoesNotConnect() {
        var open by mutableStateOf(true)
        var connects = 0
        val device = NearbyDiscoveredDevice("AF owned", "Owned receiver", "Android", "192.168.1.20", 8080)
        compose.setContent { AFFileManagerTheme {
            if (open) NearbyPrivateCodeDialog(device, { open = false }) { connects++ }
        } }
        compose.onNodeWithTag("nearby_private_code_connect").assertIsNotEnabled()
        compose.onNodeWithTag("nearby_private_code").performTextInput("12345678")
        compose.onNodeWithTag("nearby_private_code_connect").assertIsNotEnabled()
        compose.onNodeWithTag("nearby_private_code").performTextInput("." + "A".repeat(43))
        compose.onNodeWithTag("nearby_private_code_connect").assertIsEnabled()
        compose.onNodeWithText("Cancel").performClick()
        compose.runOnIdle { assertEquals(0, connects) }
    }

    @Test fun privateCodeEntryPreservesTheSameMaximumAsExistingQrAndManualPairing() {
        var length: Int? = null
        val device = NearbyDiscoveredDevice("AF owned", "Owned receiver", "Android", "192.168.1.20", 8080)
        compose.setContent { AFFileManagerTheme {
            NearbyPrivateCodeDialog(device, {}) { length = it.code.length }
        } }
        val code = "x".repeat(LanTransferOptions.MAX_PASSWORD_LENGTH) + "." + "A".repeat(43)
        compose.onNodeWithTag("nearby_private_code").performTextInput(code)
        compose.onNodeWithTag("nearby_private_code_connect").performClick()
        compose.runOnIdle { assertEquals(code.length, length) }
    }

    @Test fun passwordNeedsComparisonForEachSelectedDeviceAndCanSwitchToFullInvitation() {
        var target by mutableStateOf(NearbyDiscoveredDevice("AF", "Owned receiver", "Android", "192.168.1.20", 8080,
            certificatePin = "A".repeat(43)))
        var connects = 0
        compose.setContent { AFFileManagerTheme {
            var visible by remember { mutableStateOf(true) }
            if (visible) NearbyPrivateCodeDialog(target, { visible = false }) { connects++ }
        } }
        val input = compose.onNodeWithTag("nearby_private_code")
        val button = compose.onNodeWithTag("nearby_private_code_connect")
        val confirm = compose.onNodeWithTag("nearby_tls_confirm")
        input.performTextInput("test.only")
        button.assertIsNotEnabled()
        confirm.performScrollTo().performClick()
        button.assertIsEnabled()
        compose.runOnIdle { target = target.copy(groupName = "Other", certificatePin = "B".repeat(42) + "A") }
        confirm.assertIsOff()
        button.assertIsNotEnabled()
        input.performTextInput("test.only")
        confirm.performScrollTo().performClick()
        button.performClick()
        compose.runOnIdle { assertEquals(1, connects) }
        compose.onNodeWithTag("nearby_switch_code").performScrollTo().performClick()
        button.assertIsNotEnabled()
        confirm.assertDoesNotExist()
        input.performTextInput("test.only." + "A".repeat(43))
        button.assertIsEnabled()
        compose.onNodeWithText("Cancel").performClick()
        input.assertDoesNotExist()
        InstrumentationRegistry.getInstrumentation().uiAutomation.waitForIdle(300, 5_000)
    }

    private fun capture(name: String) {
        val app = ApplicationProvider.getApplicationContext<AFFileManagerApplication>()
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        automation.waitForIdle(200, 3000)
        val bitmap = requireNotNull(automation.takeScreenshot())
        try { File(uiAuditDirectory(app), name).outputStream().use { check(bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)) } }
        finally { bitmap.recycle() }
    }
}
