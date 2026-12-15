package com.affilemanager.app.ui.screens

import android.content.res.Configuration
import android.graphics.Bitmap
import android.os.LocaleList
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import com.affilemanager.app.AFFileManagerApplication
import com.affilemanager.app.transfer.LanTransferState
import com.affilemanager.app.transfer.LanTransferStatus
import com.affilemanager.app.transfer.NearbyGroupController
import com.affilemanager.app.transfer.NearbyGroupInvite
import com.affilemanager.app.transfer.NearbyGroupMember
import com.affilemanager.app.transfer.NearbyPairing
import com.affilemanager.app.ui.MainViewModel
import com.affilemanager.app.ui.localization.UiTranslator
import com.affilemanager.app.uiAuditDirectory
import java.io.File
import java.util.Locale
import org.junit.Rule
import org.junit.Test
import org.junit.Assert.*

class NearbyGroupManageUiTest {
    @get:Rule val compose = createComposeRule()

    @Test fun organizerCanReachDeviceManagementAndRemovalConfirmation() {
        val app = ApplicationProvider.getApplicationContext<AFFileManagerApplication>()
        val store = androidx.lifecycle.ViewModelStore()
        val organizer = NearbyPairing.create("192.168.1.10", 30010, "11111111." + "A".repeat(43), "Organizer")
        val member = NearbyPairing.create("192.168.1.11", 30011, "22222222." + "A".repeat(43), "Peer phone")
        val invite = NearbyGroupInvite(organizer, "Home")
        val language = mutableStateOf("en")
        try {
            NearbyGroupController.host(invite)
            NearbyGroupController.hostMembers(invite, listOf(NearbyGroupMember(organizer, true), NearbyGroupMember(member)))
            val vm = MainViewModel(app).also { store.put("group-manage-test", it) }
            compose.setContent {
                val activeLanguage = language.value
                val config = Configuration(LocalConfiguration.current).apply { setLocales(LocaleList(Locale.forLanguageTag(activeLanguage))) }
                val density = LocalDensity.current
                CompositionLocalProvider(
                    LocalConfiguration provides config,
                    LocalDensity provides Density(density.density, if (activeLanguage == "ar") 1.5f else 1f),
                    LocalLayoutDirection provides if (activeLanguage == "ar") LayoutDirection.Rtl else LayoutDirection.Ltr,
                ) {
                    MaterialTheme {
                        NearbyPhoneTransferCard(
                            viewModel = vm,
                            receiveDirectory = app.cacheDir.path,
                            lanState = LanTransferState(status = LanTransferStatus.RUNNING, groupMode = true),
                            receiverName = "Organizer", onReceiverNameChange = {},
                            durationMinutes = 15, onDurationMinutesChange = {},
                        )
                    }
                }
            }
            compose.onNodeWithText("Group (2)").performClick()
            val manage = compose.onNodeWithTag("nearby_group_manage_devices")
            fun assertPlacementAndCount(locale: String) {
                val manageNode = manage.fetchSemanticsNode()
                val pathNode = compose.onNodeWithTag("nearby_receive_path").fetchSemanticsNode()
                assertTrue(manageNode.positionInRoot.y + manageNode.size.height <= pathNode.positionInRoot.y)
                manage.performScrollTo().assertIsDisplayed()
                    .assertTextContains(UiTranslator.translate("Tvarkyti įrenginius", locale))
                    .assertTextContains(UiTranslator.translate("2/10 dalyvių", locale))
            }
            assertPlacementAndCount("en")
            compose.onNodeWithText("Received files will be saved to:").assertDoesNotExist()
            compose.runOnIdle { language.value = "ar" }
            assertPlacementAndCount("ar")
            val snapshot = requireNotNull(InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot())
            try {
                File(uiAuditDirectory(app), "issue295-group-rtl-large.png").outputStream().use {
                    check(snapshot.compress(Bitmap.CompressFormat.PNG, 100, it))
                }
            } finally { snapshot.recycle() }
            compose.runOnIdle { language.value = "en" }
            val ownRow = "group_member_${organizer.host}_${organizer.port}"
            val peerRow = "group_member_${member.host}_${member.port}"
            compose.onNodeWithTag(ownRow).performScrollTo().assertIsDisplayed()
            compose.onNodeWithTag("group_hide_own_row").performScrollTo().performClick()
            compose.waitUntil(5000) { vm.shareScreenPreferences.value.hideOwnGroupRow }
            compose.onAllNodesWithTag(ownRow).assertCountEquals(0)
            compose.onNodeWithTag(peerRow).performScrollTo().assertIsDisplayed()
            assertEquals(2, NearbyGroupController.state.value.members.size)
            compose.onNodeWithTag("group_hide_own_row").performScrollTo().performClick()
            compose.waitUntil(5000) { !vm.shareScreenPreferences.value.hideOwnGroupRow }
            compose.onNodeWithTag(ownRow).performScrollTo().assertIsDisplayed()
            manage.performScrollTo().performClick()
            compose.onNodeWithTag("nearby_group_devices_dialog").assertIsDisplayed()
            compose.onNode(hasText("Peer phone") and hasAnyAncestor(hasTestTag("nearby_group_devices_dialog")))
                .assertIsDisplayed()
            compose.onNodeWithTag("nearby_group_remove_192.168.1.11").performClick()
            compose.onNodeWithText("Remove from group?").assertIsDisplayed()
        } finally {
            compose.runOnUiThread { store.clear() }
            NearbyGroupController.leave()
        }
    }
}
