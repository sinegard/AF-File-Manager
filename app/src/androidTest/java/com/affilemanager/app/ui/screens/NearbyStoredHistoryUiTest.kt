package com.affilemanager.app.ui.screens

import android.graphics.Bitmap
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.core.app.ApplicationProvider
import com.affilemanager.app.AFFileManagerApplication
import com.affilemanager.app.transfer.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class NearbyStoredHistoryUiTest {
    @get:Rule val compose = createComposeRule()

    @Test fun anEmptySessionNeverAppearsThenChatCanBePagedAndThePictureRemoved() {
        check(android.os.Build.MODEL.contains("sdk", true))
        val app = ApplicationProvider.getApplicationContext<AFFileManagerApplication>()
        val history = NearbyTransferHistoryController
        history.initialize(app)
        compose.waitUntil(10_000) { history.revision.value > 0 }
        val suffix = System.nanoTime()
        val name = "Test group $suffix"
        val peer = NearbyPairing.create("10.0.2.2", 8080, "12345678." + "A".repeat(43), "Tester")
        history.beginGroupSession(NearbyGroupInvite(peer, name))
        assertTrue(runBlocking { history.page(null, 0) }.none { it.groupName == name })
        val cover = Bitmap.createBitmap(192, 120, Bitmap.Config.ARGB_8888)
        cover.eraseColor(android.graphics.Color.BLUE)
        history.updateGroupBanner(NearbyGroupBanner.encode(cover))
        cover.recycle()
        repeat(101) { index ->
            history.recordMessage(NearbyChatMessage("$suffix:$index", "Ada", "message-$index", false, System.currentTimeMillis()))
        }
        history.endSession()
        fun current() = runBlocking { history.page(null, 0) }.firstOrNull { it.groupName == name }
        compose.waitUntil(10_000) { current()?.messageCount == 101 }
        val entry = requireNotNull(current())
        assertNotNull(entry.avatar)
        assertNull(history.error.value)
        compose.setContent { MaterialTheme {
            NearbyTransferHistoryDialog(null, null, {}, {}, {})
        } }
        compose.waitUntil(10_000) { compose.onAllNodesWithText(name).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("nearby_history_avatar_${entry.id}").performClick()
        compose.onNodeWithText("Remove").performClick()
        compose.waitUntil(10_000) { current()?.avatar == null }
        compose.onNodeWithText(name).performClick()
        compose.waitUntil(10_000) { compose.onAllNodesWithTag("nearby_next_page").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("nearby_transfer_files").performScrollToNode(hasText("message-100"))
        compose.onNodeWithText("message-100").assertIsDisplayed()
        compose.onNodeWithTag("nearby_next_page").performClick()
        compose.waitUntil(10_000) { compose.onAllNodesWithText("message-0").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("message-0").assertIsDisplayed()
        compose.onNodeWithTag("nearby_next_page").assertIsNotEnabled()
    }
}
