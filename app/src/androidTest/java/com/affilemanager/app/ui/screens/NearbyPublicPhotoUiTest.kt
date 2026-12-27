package com.affilemanager.app.ui.screens

import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Color
import android.os.LocaleList
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.core.content.FileProvider
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import com.affilemanager.app.AFFileManagerApplication
import com.affilemanager.app.transfer.LanTransferState
import com.affilemanager.app.transfer.LanTransferController
import com.affilemanager.app.transfer.LanTransferStatus
import com.affilemanager.app.transfer.NearbyChatMessage
import com.affilemanager.app.transfer.NearbyGroupBanner
import com.affilemanager.app.transfer.NearbyGroupController
import com.affilemanager.app.transfer.NearbyGroupStatus
import com.affilemanager.app.transfer.NearbyHistoryAvatar
import com.affilemanager.app.transfer.NearbyTransferHistoryController
import kotlinx.coroutines.runBlocking
import com.affilemanager.app.ui.MainViewModel
import com.affilemanager.app.uiAuditDirectory
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.util.Locale

class NearbyPublicPhotoUiTest {
    @get:Rule val compose = createComposeRule()

    @Test fun rememberedReceiverPasswordIsOptInAndNotUsedForGroups() {
        check(android.os.Build.MODEL.contains("sdk", true))
        val app = ApplicationProvider.getApplicationContext<AFFileManagerApplication>()
        val vault = app.graph.nearbyPasswords
        val receive = com.affilemanager.app.transfer.NearbyPasswords.Use.RECEIVE
        val group = com.affilemanager.app.transfer.NearbyPasswords.Use.GROUP
        check(vault.read(receive) == null && vault.read(group) == null)
        val store = androidx.lifecycle.ViewModelStore()
        val vm = MainViewModel(app).also { store.put("password-test", it) }
        val sample = java.util.UUID.randomUUID().toString()
        fun node(tag: String) = compose.onNodeWithTag("nearby_$tag")
        fun toggled(tag: String, on: Boolean) = compose.waitUntil(10_000) {
            compose.onAllNodes(hasTestTag("nearby_$tag") and (if (on) isOn() else isOff())).fetchSemanticsNodes().size == 1
        }
        fun ready(tag: String) = compose.waitUntil(10_000) {
            compose.onAllNodes(hasTestTag("nearby_$tag") and isEnabled()).fetchSemanticsNodes().size == 1
        }
        fun tapCheckbox(tag: String, to: Boolean) {
            ready(tag)
            // Text input starts a real IME resize outside the Compose test clock.
            // Wait for the window and the scrolled control before injecting exactly one tap.
            val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
            automation.waitForIdle(300, 5_000)
            val control = node(tag).performScrollTo()
            val input = node(tag.removePrefix("remember_") + "_password").getUnclippedBoundsInRoot()
            val target = control.getUnclippedBoundsInRoot()
            assertTrue(target.left >= input.left && target.right <= input.right &&
                target.top >= input.top && target.bottom <= input.bottom)
            automation.waitForIdle(300, 5_000)
            control.assertIsDisplayed().assertIsEnabled()
            if (to) control.assertIsOff() else control.assertIsOn()
            control.performTouchInput { click() }
            toggled(tag, to)
            node("password_error").assertDoesNotExist()
        }
        try {
            compose.setContent {
                MaterialTheme {
                    NearbyPhoneTransferCard(vm, app.cacheDir.path, LanTransferState(), receiverName = "Test",
                        receiverAvatarUri = "", onReceiverNameChange = {},
                        durationMinutes = 15, onDurationMinutesChange = {})
                }
            }
            node("main_receive").performClick()
            ready("receive_password")
            node("remember_receive").assertIsOff().assertIsNotEnabled()
            node("receive_password").performScrollTo().performTextInput(sample)
            tapCheckbox("remember_receive", true)
            ready("remember_receive")
            node("remember_receive").assertIsOn()
            assertTrue(vault.read(receive) == sample)
            node("receive_close").performClick()
            node("main_receive").performClick()
            ready("remember_receive")
            node("password_error").assertDoesNotExist()
            assertTrue(vault.read(receive) == sample)
            tapCheckbox("remember_receive", false)
            ready("receive_password")
            node("remember_receive").assertIsOff().assertIsNotEnabled()
            assertNull(vault.read(receive))
            node("receive_close").performClick()
            node("group_button").performClick()
            ready("group_password")
            node("remember_group").assertIsOff().assertIsNotEnabled()
            node("group_password").performScrollTo().performTextInput(sample)
            tapCheckbox("remember_group", true)
            ready("remember_group")
            assertTrue(vault.read(group) == sample)
            assertNull(vault.read(receive))
            tapCheckbox("remember_group", false)
            ready("group_password")
            assertNull(vault.read(group))
        } finally {
            store.clear()
            vault.forget(receive)
            vault.forget(group)
        }
    }

    @Test fun reopeningHostWithUnavailablePhotoAndStaleResultsKeepsCurrentGroupPicture() {
        check(android.os.Build.MODEL.contains("sdk", true))
        val app = ApplicationProvider.getApplicationContext<AFFileManagerApplication>()
        val store = androidx.lifecycle.ViewModelStore()
        val vm = MainViewModel(app).also { store.put("group-photo", it) }
        val history = NearbyTransferHistoryController
        val name = "Own group ${System.nanoTime()}"
        val folder = File(app.cacheDir, "group-${System.nanoTime()}").apply { check(mkdir()) }
        val address = java.net.NetworkInterface.getNetworkInterfaces().toList().flatMap { it.inetAddresses.toList() }
            .first { it is java.net.Inet4Address && it.isSiteLocalAddress }.hostAddress
        fun image(color: Int): ByteArray {
            val bitmap = Bitmap.createBitmap(256, 144, Bitmap.Config.ARGB_8888)
            bitmap.eraseColor(color)
            return try { requireNotNull(NearbyGroupBanner.encode(bitmap)) } finally { bitmap.recycle() }
        }
        val original = image(Color.BLUE)
        val updated = image(Color.GREEN)
        fun current() = runBlocking { history.page(null, 0).firstOrNull { it.groupName == name } }
        try {
            history.initialize(app)
            LanTransferController.start(app, folder.path, groupName = name, bindAddress = address,
                groupMode = true, phoneReceiver = true, groupBanner = original)
            compose.waitUntil(15_000) { NearbyGroupController.state.value.status == NearbyGroupStatus.HOSTING }
            val id = requireNotNull(LanTransferController.state.value.receiveSessionId)
            history.recordMessage(NearbyChatMessage("first", "Sender", "hello", false, System.currentTimeMillis()))
            compose.waitUntil(5_000) { current()?.avatar != null }
            compose.setContent {
                MaterialTheme {
                    NearbyPhoneTransferCard(vm, folder.path, LanTransferController.state.collectAsState().value,
                        receiverName = "Test", groupAvatarUri = "content://${app.packageName}.files/app_cache_shares/missing.png",
                        onReceiverNameChange = {}, durationMinutes = 15, onDurationMinutesChange = {})
                }
            }
            repeat(2) {
                compose.onNodeWithTag("nearby_group_button").performClick()
                compose.onNodeWithTag("nearby_group_dialog").assertIsDisplayed()
                compose.onNodeWithText("Close").performClick()
                compose.waitForIdle()
            }
            assertArrayEquals(NearbyHistoryAvatar.fromBanner(original), current()?.avatar)
            LanTransferController.updateGroupBanner(app, id, updated)
            compose.waitUntil(5_000) { current()?.avatar.contentEquals(NearbyHistoryAvatar.fromBanner(updated)) }
            LanTransferController.updateGroupBanner(app, "different-session", original)
            InstrumentationRegistry.getInstrumentation().waitForIdleSync()
            history.recordMessage(NearbyChatMessage("next", "Sender", "again", false, System.currentTimeMillis()))
            compose.waitUntil(5_000) { current()?.messageCount == 2 }
            assertArrayEquals(NearbyHistoryAvatar.fromBanner(updated), current()?.avatar)
        } finally {
            LanTransferController.stop(app)
            compose.waitUntil(10_000) { LanTransferController.state.value.status != LanTransferStatus.RUNNING }
            store.clear()
            check(folder.deleteRecursively())
        }
    }

    @Test fun sharingIsOffUntilOptInAndSelectingADifferentPhotoResetsIt() {
        check(android.os.Build.MODEL.contains("sdk", true))
        val app = ApplicationProvider.getApplicationContext<AFFileManagerApplication>()
        val store = androidx.lifecycle.ViewModelStore()
        val vm = MainViewModel(app).also { store.put("public-photo", it) }
        val original = vm.shareScreenPreferences.value
        val language = mutableStateOf("en")
        val source = File(app.cacheDir, "shares/photo-${System.nanoTime()}.png")
        val second = File(source.parentFile, "other-${source.name}")
        source.parentFile!!.mkdirs()
        fun local(file: File, color: Int): String {
            val bitmap = Bitmap.createBitmap(160, 160, Bitmap.Config.ARGB_8888)
            bitmap.eraseColor(color)
            file.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
            bitmap.recycle()
            return FileProvider.getUriForFile(app, "${app.packageName}.files", file).toString()
        }
        val firstUri = local(source, Color.CYAN)
        val otherUri = local(second, Color.GREEN)
        try {
            vm.updateShareScreenPreferences { it.copy(receiverAvatarUri = firstUri, publicPhoto = null) }
            compose.setContent {
                val lang = language.value
                val config = Configuration(LocalConfiguration.current).apply { setLocales(LocaleList(Locale.forLanguageTag(lang))) }
                val prefs = vm.shareScreenPreferences.collectAsState().value
                CompositionLocalProvider(
                    LocalConfiguration provides config,
                    LocalDensity provides Density(LocalDensity.current.density, if (lang == "en") 1f else 1.5f),
                    LocalLayoutDirection provides if (lang == "ar") LayoutDirection.Rtl else LayoutDirection.Ltr,
                ) {
                    MaterialTheme {
                        NearbyPhoneTransferCard(vm, app.cacheDir.path, LanTransferState(), receiverName = "Test",
                            receiverAvatarUri = prefs.receiverAvatarUri, onReceiverNameChange = {},
                            durationMinutes = 15, onDurationMinutesChange = {})
                    }
                }
            }
            compose.onNodeWithTag("nearby_main_receive").performClick()
            val tag = "nearby_share_profile"
            fun ready() {
                compose.waitUntil(10_000) { compose.onAllNodes(hasTestTag(tag) and isEnabled()).fetchSemanticsNodes().size == 1 }
            }
            ready()
            val toggle = compose.onNodeWithTag(tag)
            toggle.performScrollTo().assertIsOff().performClick().assertIsOn()
            assertNotNull(app.graph.uiPreferences.outgoingPhoto)
            for (lang in listOf("en", "lt", "ar", "de")) {
                compose.runOnIdle { language.value = lang }
                val resources = app.createConfigurationContext(Configuration(app.resources.configuration).apply {
                    setLocale(Locale.forLanguageTag(lang))
                })
                val remember = compose.onNodeWithTag("nearby_remember_receive")
                    .assertContentDescriptionEquals(resources.getString(com.affilemanager.app.R.string.nearby_remember_password))
                val box = compose.onNodeWithTag("nearby_receive_password").getUnclippedBoundsInRoot()
                val action = remember.getUnclippedBoundsInRoot()
                assertTrue(action.left >= box.left && action.right <= box.right &&
                    action.top >= box.top && action.bottom <= box.bottom)
                toggle.performScrollTo().assertIsDisplayed().assertIsOn()
                compose.waitForIdle()
                val slider = compose.onNodeWithTag("nearby_receive_concurrency").getUnclippedBoundsInRoot()
                val consent = toggle.getUnclippedBoundsInRoot()
                val start = compose.onNodeWithTag("nearby_receive_network").getUnclippedBoundsInRoot()
                assertTrue(slider.bottom <= consent.top && consent.bottom <= start.top)
                val frame = requireNotNull(InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot())
                try {
                    File(uiAuditDirectory(app), "profile-$lang.png").outputStream().use {
                        check(frame.compress(Bitmap.CompressFormat.PNG, 100, it))
                    }
                } finally { frame.recycle() }
            }
            toggle.performClick().assertIsOff()
            assertNull(app.graph.uiPreferences.outgoingPhoto)
            toggle.performClick().assertIsOn()
            compose.runOnIdle { vm.updateShareScreenPreferences { it.copy(receiverAvatarUri = otherUri) } }
            ready()
            toggle.assertIsOff()
            assertNull(app.graph.uiPreferences.outgoingPhoto)
        } finally {
            compose.runOnIdle { vm.updateShareScreenPreferences { original } }
            store.clear()
            check(source.delete() && second.delete())
        }
    }
}
