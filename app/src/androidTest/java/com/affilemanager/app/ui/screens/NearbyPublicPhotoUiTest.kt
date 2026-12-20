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
                toggle.performScrollTo().assertIsDisplayed().assertIsOn()
                compose.waitForIdle()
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
