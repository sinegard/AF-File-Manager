package com.affilemanager.app.ui.screens

import com.affilemanager.app.transfer.startApprovedFixture

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import com.affilemanager.app.AFFileManagerApplication
import com.affilemanager.app.ui.IncomingShareUiState
import com.affilemanager.app.ui.MainViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.io.File

class NearbyIncomingShareTest {
    @get:Rule val compose = createComposeRule()

    @Test fun startingTransferHandsThePrivateCopyToTheServiceBeforeClosingTheDialog() {
        val app = ApplicationProvider.getApplicationContext<AFFileManagerApplication>()
        val source = File(java.io.File(app.cacheDir, "shares").apply { mkdirs() }, "forward-${System.nanoTime()}.txt").apply { writeText("forwarded from another app") }
        val destination = File(app.cacheDir, "receive-${System.nanoTime()}").apply { mkdir() }
        val stageRoot = File(app.cacheDir, "nearby-send-staging")
        val before = stageRoot.listFiles().orEmpty().map(File::getName).toSet()
        val address = java.net.NetworkInterface.getNetworkInterfaces().toList().flatMap { it.inetAddresses.toList() }
            .first { it is java.net.Inet4Address && it.isSiteLocalAddress }
        val uri = FileProvider.getUriForFile(app, "${app.packageName}.files", source)
        val request = mutableStateOf<IncomingShareUiState?>(IncomingShareUiState(789L, listOf(uri)))
        val visible = mutableStateOf(true)
        val store = ViewModelStore()
        try {
            com.affilemanager.app.transfer.LanHttpServer(destination, address, requireSenderApproval = true, requestedCode = "12345678").use { server ->
                val session = server.startApprovedFixture()
                val vm = MainViewModel(app).also { store.put("test", it) }
                compose.setContent { MaterialTheme {
                    if (visible.value) NearbySendDialog(vm, request.value, { request.value = null }, { visible.value = false })
                } }
                compose.waitUntil(10_000) { compose.onAllNodesWithText("Ready to send: 1").fetchSemanticsNodes().isNotEmpty() }
                val pairing = com.affilemanager.app.transfer.NearbyPairing.create(session.address, session.port, session.code)
                compose.onNodeWithTag("nearby_pairing_input").performTextInput(pairing.encoded())
                compose.onNodeWithTag("nearby_start_transfer").performScrollTo().performClick()
                compose.waitUntil(20_000) {
                    com.affilemanager.app.transfer.NearbyTransferController.state.value.status in setOf(
                        com.affilemanager.app.transfer.NearbyTransferStatus.COMPLETED,
                        com.affilemanager.app.transfer.NearbyTransferStatus.ERROR,
                    )
                }
                val finished = com.affilemanager.app.transfer.NearbyTransferController.state.value
                assertEquals(finished.message, com.affilemanager.app.transfer.NearbyTransferStatus.COMPLETED, finished.status)
                assertEquals(source.readText(), File(destination, source.name).readText())
                compose.waitUntil(10_000) { stageRoot.listFiles().orEmpty().all { it.name in before } }
                assertTrue(com.affilemanager.app.transfer.NearbyTransferController.state.value.files.all { it.localPath == null })
            }
        } finally {
            compose.runOnUiThread { store.clear() }
            com.affilemanager.app.transfer.LanTransferController.stop(app)
            com.affilemanager.app.transfer.NearbyTransferController.connection.clear()
            com.affilemanager.app.transfer.NearbyTransferController.clearFinished()
            source.delete()
            destination.deleteRecursively()
        }
    }

    @Test fun unavailableIncomingContentSettlesAndAllowsReturningToThePicker() {
        val app = ApplicationProvider.getApplicationContext<AFFileManagerApplication>()
        val request = mutableStateOf<IncomingShareUiState?>(IncomingShareUiState(456L,
            listOf(android.net.Uri.parse("content://com.affilemanager.missing.test/file.txt"))))
        val store = ViewModelStore()
        var consumed = 0
        try {
            val vm = MainViewModel(app).also { store.put("test", it) }
            compose.setContent { MaterialTheme { NearbySendDialog(vm, request.value,
                { consumed++; request.value = null }, {}) } }
            compose.waitUntil(10_000) { consumed == 1 }
            compose.onNodeWithTag("nearby_preparing").assertDoesNotExist()
            compose.onNodeWithText("Start transfer").assertIsNotEnabled()
            compose.onNodeWithText("Back").performClick()
            compose.onNodeWithText("Choose files to send").assertIsDisplayed()
        } finally { compose.runOnUiThread { store.clear() } }
    }

    @Test fun consumingIncomingRequestDoesNotCancelPreparationAndCloseCleansPrivateCopy() {
        val app = ApplicationProvider.getApplicationContext<AFFileManagerApplication>()
        val source = File(java.io.File(app.cacheDir, "shares").apply { mkdirs() }, "incoming-${System.nanoTime()}.txt").apply { writeText("shared fixture") }
        val stageRoot = File(app.cacheDir, "nearby-send-staging")
        val before = stageRoot.listFiles().orEmpty().map(File::getName).toSet()
        val uri = FileProvider.getUriForFile(app, "${app.packageName}.files", source)
        val request = mutableStateOf<IncomingShareUiState?>(IncomingShareUiState(123L, listOf(uri)))
        val visible = mutableStateOf(true)
        val store = ViewModelStore()
        var consumed = 0
        try {
            val vm = MainViewModel(app).also { store.put("test", it) }
            compose.setContent { MaterialTheme {
                if (visible.value) NearbySendDialog(vm, request.value, {
                    consumed++
                    request.value = null // This is what the real parent does.
                }, { visible.value = false })
            } }
            compose.waitUntil(10_000) { compose.onAllNodesWithText("Ready to send: 1").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("Pair the receiving phone").assertIsDisplayed()
            compose.onNodeWithText("Start transfer").assertIsNotEnabled()
            compose.runOnIdle { assertEquals(1, consumed) }
            assertEquals("shared fixture", source.readText())
            compose.onNodeWithContentDescription("Close").assertIsDisplayed().performClick()
            compose.waitUntil(10_000) { stageRoot.listFiles().orEmpty().all { it.name in before } }
            assertTrue(source.isFile)
        } finally {
            compose.runOnUiThread { store.clear() }
            source.delete()
        }
    }
}
