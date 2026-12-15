package com.affilemanager.app.ui.screens

import android.content.ClipboardManager
import android.graphics.Bitmap
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.core.app.ApplicationProvider
import com.affilemanager.app.AFFileManagerApplication
import com.affilemanager.app.transfer.TransferFileProgress
import com.affilemanager.app.transfer.TransferFileStatus
import com.affilemanager.app.transfer.NearbyContact
import com.affilemanager.app.transfer.NearbyTransferHistoryFile
import com.affilemanager.app.transfer.NearbyTransferHistorySession
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.io.File

class NearbyTransferDetailsTest {
    @Test fun historyKeepsBothGroupSendersInTheListAndGrid() {
        val group = NearbyTransferHistorySession("g", "Group", 1, 2, groupName = "Group",
            totalFileCount = 2, totalBytes = 2,
            files = listOf("Ana", "Ben").map { name ->
                NearbyTransferHistoryFile(name, "$name.txt", 1, 1, TransferFileStatus.COMPLETED, false, senderName = name)
            })
        compose.setContent { MaterialTheme {
            NearbyTransferHistoryDialog(listOf(group), null, {}, {}, {})
        } }
        compose.onNodeWithTag("nearby_history_avatar_g").assertIsDisplayed()
        compose.onNodeWithText("Group").performClick()
        repeat(2) { layout ->
            if (layout == 1) compose.onNodeWithTag("nearby_files_view_toggle").performClick()
            compose.onNodeWithTag("nearby_transfer_files").performScrollToNode(hasText("Ana"))
            compose.onNodeWithText("Ana").assertIsDisplayed()
            compose.onNodeWithTag("nearby_transfer_files").performScrollToNode(hasText("Ben"))
            compose.onNodeWithText("Ben").assertIsDisplayed()
            compose.onNodeWithText("Group").assertDoesNotExist()
        }
    }

    @Test fun folderDrilldownRetainsOriginalRowIndexAndStopsOnlyTheSelectedFile() {
        val files = listOf(
            TransferFileProgress("outside.txt", 1, batchId = "a"),
            TransferFileProgress("photos/done.jpg", 10, transferredBytes = 10, status = TransferFileStatus.COMPLETED, localPath = "/done.jpg", batchId = "a"),
            TransferFileProgress("photos/waiting.jpg", 10, batchId = "a"),
        )
        var stopped = -1
        var previewed = false
        compose.setContent { com.affilemanager.app.ui.theme.AFFileManagerTheme {
            NearbyTransferDetails(files, 10, 21, 3, { previewed = true }, {}, onCancelFile = { _, index -> stopped = index })
        } }
        compose.onNodeWithTag("nearby_folder_open_a").performClick()
        compose.onNodeWithTag("nearby_transfer_file_0").assertIsDisplayed()
        compose.onNodeWithTag("nearby_transfer_preview_0").assertIsDisplayed()
        compose.onNodeWithTag("nearby_transfer_stop_1").performClick()
        assertEquals(2, stopped)
        assertEquals(false, previewed)
        compose.onNodeWithText("outside.txt").assertDoesNotExist()
    }
    @get:Rule val compose = createComposeRule()

    @org.junit.Before fun isolateUnpairedFixture() {
        check(android.os.Build.MODEL.contains("sdk", ignoreCase = true))
        com.affilemanager.app.transfer.NearbyTransferController.connection.clear()
        com.affilemanager.app.transfer.NearbyTransferController.clearFinished()
    }

    @Test fun receivingShowsDetailsOnceAndTheOriginalQrControlsRemainReachable() {
        val app = ApplicationProvider.getApplicationContext<AFFileManagerApplication>()
        val store = androidx.lifecycle.ViewModelStore()
        val state = mutableStateOf(com.affilemanager.app.transfer.LanTransferState())
        try {
            val vm = com.affilemanager.app.ui.MainViewModel(app).also { store.put("test", it) }
            compose.setContent { MaterialTheme { NearbyPhoneTransferCard(vm, app.cacheDir.path, state.value,
                receiverName = "Test receiver", onReceiverNameChange = {},
                durationMinutes = 15, onDurationMinutesChange = {}) } }
            compose.onNodeWithText("Receive").performClick()
            compose.onNodeWithTag("nearby_receive_dialog").assertIsDisplayed()
            compose.runOnIdle {
                state.value = com.affilemanager.app.transfer.LanTransferState(
                    status = com.affilemanager.app.transfer.LanTransferStatus.RUNNING,
                    url = "https://10.0.2.15:8080/", code = "12345678." + "A".repeat(43),
                    phoneReceiver = true,
                    incomingUpload = com.affilemanager.app.transfer.LanUploadProgress("", 0, 1, 0, 0, 0, 10,
                        files = listOf(TransferFileProgress("pending.txt", 10))),
                )
            }
            compose.waitUntil(10_000) { compose.onAllNodesWithTag("nearby_transfer_details").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("Stop receiving").assertIsEnabled()
            compose.onAllNodesWithText("Close").onFirst().performClick()
            compose.onNodeWithText("Receive").performClick()
            compose.onNodeWithTag("nearby_receive_dialog").assertIsDisplayed()
            compose.waitUntil(10_000) { compose.onAllNodesWithTag("nearby_receive_qr").fetchSemanticsNodes().isNotEmpty() }
            compose.onNode(hasText("Files") and hasAnyAncestor(hasTestTag("nearby_receive_dialog"))).performClick()
            compose.waitUntil(5_000) { compose.onNodeWithTag("nearby_transfer_details").isDisplayed() }
            compose.onNodeWithTag("nearby_transfer_details").assertIsDisplayed()
        } finally { compose.runOnUiThread { store.clear() } }
    }

    @Test fun pairedDetailsCombineBothDirectionsAndCloseNeverDisconnects() {
        val app = ApplicationProvider.getApplicationContext<AFFileManagerApplication>()
        val store = androidx.lifecycle.ViewModelStore()
        val peer = com.affilemanager.app.transfer.NearbyPairing("192.168.1.10", 8080, "12345678", "Other phone")
        val controller = com.affilemanager.app.transfer.NearbyTransferController
        fun showFile(index: Int, name: String) {
            val row = hasTestTag("nearby_transfer_file_$index") and hasAnyDescendant(hasText(name))
            // The receiving and sending groups need not fit simultaneously on a
            // small phone. Reach each real row before asserting its visibility.
            compose.onNodeWithTag("nearby_transfer_files", useUnmergedTree = true).performScrollToNode(row)
            compose.onNode(row, useUnmergedTree = true).assertIsDisplayed()
        }
        try {
            controller.connection.remember(peer)
            controller.publish(com.affilemanager.app.transfer.NearbyTransferState(
                status = com.affilemanager.app.transfer.NearbyTransferStatus.RUNNING,
                files = listOf(TransferFileProgress("sending.txt", 20))))
            val vm = com.affilemanager.app.ui.MainViewModel(app).also { store.put("paired-test", it) }
            val lan = com.affilemanager.app.transfer.LanTransferState(status = com.affilemanager.app.transfer.LanTransferStatus.RUNNING,
                incomingUpload = com.affilemanager.app.transfer.LanUploadProgress("", 0, 1, 0, 0, 0, 30,
                    files = listOf(TransferFileProgress("receiving.txt", 30))))
            compose.setContent { com.affilemanager.app.ui.theme.AFFileManagerTheme {
                NearbyPhoneTransferCard(
                    viewModel = vm,
                    receiveDirectory = app.cacheDir.path,
                    lanState = lan,
                    receiverName = "Test",
                    onReceiverNameChange = {},
                    durationMinutes = 15,
                    onDurationMinutesChange = {},
                )
            } }
            compose.onNodeWithText("Receive").assertDoesNotExist()
            compose.onNodeWithText("Send").assertDoesNotExist()
            compose.onNodeWithTag("nearby_send_details").performClick()
            showFile(0, "sending.txt")
            showFile(1, "receiving.txt")
            compose.onNodeWithTag("nearby_files_view_toggle").performClick()
            showFile(0, "sending.txt")
            showFile(1, "receiving.txt")
            compose.onNodeWithTag("nearby_files_view_toggle").performClick()
            compose.onNodeWithContentDescription("Close").performClick()
            assertEquals(peer, controller.connectedPairing())
            compose.onNodeWithTag("nearby_send_details").performClick()
            compose.onNodeWithContentDescription("Close").performClick()
            compose.onNodeWithTag("nearby_disconnect").performClick()
            compose.onNodeWithTag("nearby_confirm_disconnect").assertIsDisplayed()
            compose.onAllNodesWithText("Cancel").onFirst().performClick()
            assertEquals(peer, controller.connectedPairing())
            compose.onNodeWithTag("nearby_send_details").performClick()
            compose.runOnIdle { controller.connection.clear() }
            compose.onNodeWithTag("nearby_transfer_details").assertDoesNotExist()
            // Session loss dismisses the modal, not the evidence of finished/pending files.
            compose.onNodeWithTag("nearby_send_details").performClick()
            showFile(0, "sending.txt")
            showFile(1, "receiving.txt")
        } finally {
            compose.runOnUiThread { store.clear() }
            controller.connection.clear(); controller.publish(com.affilemanager.app.transfer.NearbyTransferState())
        }
    }

    @Test fun pairedScreenHidesOtherProtocolSetupButKeepsSessionActions() {
        val app = ApplicationProvider.getApplicationContext<AFFileManagerApplication>()
        val store = androidx.lifecycle.ViewModelStore()
        val controller = com.affilemanager.app.transfer.NearbyTransferController
        try {
            controller.connection.remember(com.affilemanager.app.transfer.NearbyPairing("192.168.1.10", 8080, "12345678", "Other phone"))
            val vm = com.affilemanager.app.ui.MainViewModel(app).also { store.put("paired-screen", it) }
            compose.setContent { com.affilemanager.app.ui.theme.AFFileManagerTheme {
                SharingScreen(vm, androidx.compose.foundation.layout.PaddingValues())
            } }
            compose.onNodeWithText("FTP").assertDoesNotExist()
            compose.onNodeWithText("WebDAV").assertDoesNotExist()
            compose.onNodeWithText("Receive").assertDoesNotExist()
            compose.onNodeWithTag("nearby_add_files").assertIsEnabled()
            compose.onNodeWithTag("nearby_disconnect").assertIsDisplayed()
            compose.onNodeWithTag("nearby_send_details").assertIsDisplayed()
        } finally { compose.runOnUiThread { store.clear() }; controller.connection.clear() }
    }

    @Test fun pairedDetailsShowParticipantCapsulesAndSendMessages() {
        var sent: String? = null
        val messages = listOf(
            com.affilemanager.app.transfer.NearbyChatMessage("1", "Alice phone", "Already sent", true, 1),
            com.affilemanager.app.transfer.NearbyChatMessage("2", "Bob phone", "Received reply", false, 2),
        )
        compose.setContent { com.affilemanager.app.ui.theme.AFFileManagerTheme {
            NearbyTransferDetails(
                files = emptyList(), transferredBytes = 0, totalBytes = 0, totalFiles = 0,
                onPreview = {}, onDismiss = {}, localName = "Alice phone", peerName = "Bob phone",
                chatMessages = messages, onSendMessage = { sent = it },
            )
        } }
        compose.onNodeWithText("Alice phone").assertIsDisplayed()
        compose.onNodeWithText("Bob phone").assertIsDisplayed()
        compose.onNodeWithText("Already sent").assertIsDisplayed()
        compose.onNodeWithText("Received reply").assertIsDisplayed()
        val outgoingBounds = compose.onNodeWithTag("nearby_chat_message_0").fetchSemanticsNode().boundsInRoot
        val incomingBounds = compose.onNodeWithTag("nearby_chat_message_1").fetchSemanticsNode().boundsInRoot
        assertTrue("outgoing message was not aligned to the right", outgoingBounds.left > incomingBounds.left)
        compose.onNodeWithTag("nearby_chat_message_0").performTouchInput { longClick() }
        lateinit var clipboard: ClipboardManager
        compose.runOnIdle {
            clipboard = ApplicationProvider.getApplicationContext<AFFileManagerApplication>()
                .getSystemService(ClipboardManager::class.java)
        }
        compose.waitUntil(5_000) {
            clipboard.primaryClip?.getItemAt(0)?.text?.toString() == "Already sent"
        }
        compose.onNodeWithTag("nearby_chat_input").performTextInput("New message")
        compose.onNodeWithTag("nearby_chat_send").assertIsEnabled().performClick()
        compose.runOnIdle { assertEquals("New message", sent) }
    }

    @Test fun onlyCompleteReceivedFilesOfferPreviewAndClosingDoesNotCancel() {
        val app = ApplicationProvider.getApplicationContext<AFFileManagerApplication>()
        val photo = File(app.cacheDir, "transfer-preview-${System.nanoTime()}.png")
        val bitmap = Bitmap.createBitmap(60, 40, Bitmap.Config.ARGB_8888).apply { eraseColor(0xff008577.toInt()) }
        photo.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()
        var opened: String? = null
        var closed = 0
        var cancelled = 0
        var cancelledFileIndex = -1
        val details = mutableStateOf(listOf(
            TransferFileProgress("Pictures/ready.png", photo.length(), photo.length(), TransferFileStatus.COMPLETED, photo.path, batchId = "batch"),
            TransferFileProgress("Pictures/still-receiving.png", 4096, 2048, TransferFileStatus.TRANSFERRING, batchId = "batch"),
            TransferFileProgress("Documents/this-is-a-long-document-name-that-must-stay-inside-the-row.pdf", 8192, batchId = "batch"),
        ))
        try {
            compose.setContent { MaterialTheme {
                NearbyTransferDetails(
                    files = details.value,
                    transferredBytes = photo.length() + 2048,
                    totalBytes = photo.length() + 12288,
                    totalFiles = 3,
                    onPreview = { opened = it.absolutePath },
                    onDismiss = { closed++ },
                    onCancel = { cancelled++ },
                    onCancelFile = { _, index -> cancelledFileIndex = index },
                    bytesPerSecond = 1_024,
                    remainingMillis = 2_000,
                )
            } }
            compose.onNodeWithTag("nearby_transfer_files").performScrollToNode(hasTestTag("nearby_transfer_preview_0"))
            compose.onNodeWithTag("nearby_transfer_preview_0").assertIsEnabled().performClick()
            compose.onNodeWithTag("transfer_rate_eta").assertIsDisplayed()
            compose.runOnIdle { assertEquals(photo.path, opened) }
            compose.onNodeWithTag("nearby_transfer_preview_1").assertDoesNotExist()
            compose.onNodeWithTag("nearby_transfer_preview_2").assertDoesNotExist()
            compose.onNodeWithTag("nearby_transfer_files").performScrollToNode(hasTestTag("nearby_transfer_stop_1"))
            compose.onNodeWithTag("nearby_transfer_stop_1").assertIsEnabled().performClick()
            compose.runOnIdle { assertEquals(1, cancelledFileIndex); assertEquals(0, cancelled) }
            val evidence = requireNotNull(app.getExternalFilesDir("validation"))
            val screenshot = if (android.os.Build.VERSION.SDK_INT >= 28) {
                compose.onNodeWithTag("nearby_transfer_details").captureToImage().asAndroidBitmap()
            } else requireNotNull(androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot())
            screenshot.let {
                File(evidence, "nearby-details-${app.resources.displayMetrics.widthPixels}.png").outputStream().use { out -> it.compress(Bitmap.CompressFormat.PNG, 100, out) }
            }
            compose.onAllNodesWithText("Close").onFirst().performClick()
            compose.runOnIdle { assertEquals(1, closed); assertEquals(0, cancelled) }
            compose.onNodeWithText("Cancel").performClick()
            compose.runOnIdle { assertEquals(1, cancelled) }
        } finally { photo.delete() }
    }

    @Test fun detailsFollowTheNewestTransferAndThenTheNewestMessage() {
        val files = mutableStateOf(
            List(30) { index ->
                TransferFileProgress(
                    relativePath = "file-$index.bin",
                    sizeBytes = 1_024,
                    status = if (index == 29) TransferFileStatus.TRANSFERRING else TransferFileStatus.COMPLETED,
                )
            },
        )
        val messages = mutableStateOf(emptyList<com.affilemanager.app.transfer.NearbyChatMessage>())
        compose.setContent { MaterialTheme {
            NearbyTransferDetails(
                files = files.value,
                transferredBytes = 29L * 1_024,
                totalBytes = 30L * 1_024,
                totalFiles = 30,
                onPreview = {},
                onDismiss = {},
                chatMessages = messages.value,
            )
        } }
        compose.waitUntil(5_000) {
            compose.onAllNodesWithTag("nearby_transfer_file_29").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("nearby_transfer_file_29").assertIsDisplayed()
        compose.runOnIdle {
            messages.value = listOf(
                com.affilemanager.app.transfer.NearbyChatMessage("new", "Other phone", "Newest message", false, 1),
            )
        }
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Newest message").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Newest message").assertIsDisplayed()
    }

    @Test fun fileViewToggleShowsFourColumnsAndPreservesFileActions() {
        val app = ApplicationProvider.getApplicationContext<AFFileManagerApplication>()
        val photo = File(app.cacheDir, "grid-preview-${System.nanoTime()}.png")
        val bitmap = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888)
        photo.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()
        var opened: String? = null
        var stopped = -1
        try {
            val files = List(8) { index ->
                TransferFileProgress("file-$index.png", 100,
                    transferredBytes = if (index == 0) 100 else 0,
                    status = if (index == 0) TransferFileStatus.COMPLETED else TransferFileStatus.WAITING,
                    localPath = if (index == 0) photo.path else null, batchId = "grid-batch")
            }
            compose.setContent { MaterialTheme {
                NearbyTransferDetails(files, 100, 800, 8, onPreview = { opened = it.absolutePath },
                    onDismiss = {}, onCancelFile = { _, index -> stopped = index })
            } }
            compose.onNodeWithTag("nearby_files_view_toggle").performClick()
            val bounds = (0..3).map { index ->
                compose.onNodeWithTag("nearby_transfer_file_$index").fetchSemanticsNode().boundsInRoot
            }
            assertTrue("first four files must share a row", bounds.all { it.top == bounds[0].top })
            assertTrue("four columns must be ordered", bounds.zipWithNext().all { (left, right) -> left.right <= right.left })
            compose.onNodeWithTag("nearby_transfer_preview_0").performClick()
            compose.onNodeWithTag("nearby_transfer_stop_1").performClick()
            compose.runOnIdle { assertEquals(photo.path, opened); assertEquals(1, stopped) }
            compose.onNodeWithTag("nearby_files_view_toggle").performClick()
            compose.onNodeWithTag("nearby_transfer_files").performScrollToIndex(1)
            compose.onNodeWithTag("nearby_transfer_file_0").assertIsDisplayed()
        } finally { photo.delete() }
    }

    @Test fun byteProgressDoesNotTakeManualScrollingAwayFromTheUser() {
        val files = mutableStateOf(
            List(30) { index ->
                TransferFileProgress(
                    relativePath = "file-$index.bin",
                    sizeBytes = 1_024,
                    transferredBytes = if (index == 29) 128 else 1_024,
                    status = if (index == 29) TransferFileStatus.TRANSFERRING else TransferFileStatus.COMPLETED,
                )
            },
        )
        compose.setContent { MaterialTheme {
            NearbyTransferDetails(
                files = files.value,
                transferredBytes = files.value.sumOf { it.transferredBytes },
                totalBytes = 30L * 1_024,
                totalFiles = 30,
                onPreview = {},
                onDismiss = {},
            )
        } }
        compose.waitUntil(5_000) {
            compose.onAllNodesWithTag("nearby_transfer_file_29").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("nearby_transfer_files").performScrollToIndex(0)
        compose.onNodeWithTag("nearby_transfer_file_0").assertIsDisplayed()
        compose.runOnIdle {
            files.value = files.value.toMutableList().apply {
                this[29] = this[29].copy(transferredBytes = 512)
            }
        }
        compose.waitForIdle()
        compose.onNodeWithTag("nearby_transfer_file_0").assertIsDisplayed()
    }

    @Test fun transferHistoryRestoresARealPreviewInsteadOfAFalseLock() {
        val app = ApplicationProvider.getApplicationContext<AFFileManagerApplication>()
        val photo = File(app.cacheDir, "history-preview-${System.nanoTime()}.png")
        val bitmap = Bitmap.createBitmap(32, 24, Bitmap.Config.ARGB_8888).apply { eraseColor(0xff00695c.toInt()) }
        photo.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()
        var opened: String? = null
        val session = NearbyTransferHistorySession(
            id = "history",
            peerName = "History phone",
            startedAtMillis = System.currentTimeMillis(),
            updatedAtMillis = System.currentTimeMillis(),
            files = listOf(
                NearbyTransferHistoryFile(
                    id = "incoming-photo",
                    relativePath = "Pictures/photo.png",
                    sizeBytes = photo.length(),
                    transferredBytes = photo.length(),
                    status = TransferFileStatus.COMPLETED,
                    outgoing = false,
                    localPath = photo.path,
                ),
            ),
            totalFileCount = 1,
            totalBytes = photo.length(),
        )
        try {
            compose.setContent { MaterialTheme {
                NearbyTransferHistoryDialog(
                    sessions = listOf(session),
                    error = null,
                    onDismiss = {},
                    onClear = {},
                    onPreview = { opened = it.absolutePath },
                )
            } }
            compose.onNodeWithText("History phone").performClick()
            compose.waitUntil(5_000) {
                compose.onAllNodesWithTag("nearby_transfer_preview_0").fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithTag("nearby_transfer_preview_0").assertIsEnabled().performClick()
            compose.runOnIdle { assertEquals(photo.canonicalPath, opened) }
        } finally {
            photo.delete()
        }
    }

    @Test fun internalContactRowShowsTheNameAndTogglesItsOwnSelection() {
        var toggles = 0
        compose.setContent { MaterialTheme {
            NearbyContactRow(
                contact = NearbyContact("lookup-key", "Ada Example"),
                selected = false,
                onToggle = { toggles++ },
            )
        } }

        compose.onNodeWithText("Ada Example").assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(1, toggles) }
    }

    @Test fun receiveDestinationCanBeChosenFromRecentPaths() {
        val app = ApplicationProvider.getApplicationContext<AFFileManagerApplication>()
        val store = androidx.lifecycle.ViewModelStore()
        val destination = File(android.os.Environment.getExternalStorageDirectory(), "AFHistory-${System.nanoTime()}")
        check(destination.mkdir())
        val vm = com.affilemanager.app.ui.MainViewModel(app).also { store.put("receive-path-test", it) }
        val before = vm.shareScreenPreferences.value
        try {
            vm.updateShareScreenPreferences { it.copy(nearbyPathHistory = listOf(destination.path)) }
            compose.setContent { MaterialTheme {
                NearbyPhoneTransferCard(
                    viewModel = vm, receiveDirectory = before.nearbyReceivePath,
                    lanState = com.affilemanager.app.transfer.LanTransferState(),
                    receiverName = "Phone", onReceiverNameChange = {},
                    durationMinutes = 15, onDurationMinutesChange = {},
                )
            } }
            compose.onNodeWithText("Receive").performClick()
            compose.onNodeWithTag("nearby_receive_path").performClick()
            compose.onNodeWithText(destination.path).performClick()
            compose.waitUntil(10_000) { vm.shareScreenPreferences.value.nearbyReceivePath == destination.path }
            compose.onNode(hasTestTag("nearby_receive_path") and hasText(destination.path)).assertIsDisplayed()
        } finally {
            compose.runOnUiThread { vm.updateShareScreenPreferences { before }; store.clear() }
            check(destination.delete())
        }
    }

    @Test fun sendingFolderShowsItsOwnProgressAndOpensFileDetails() {
        val app = ApplicationProvider.getApplicationContext<AFFileManagerApplication>()
        val store = androidx.lifecycle.ViewModelStore()
        val controller = com.affilemanager.app.transfer.NearbyTransferController
        try {
            controller.publish(com.affilemanager.app.transfer.NearbyTransferState(
                status = com.affilemanager.app.transfer.NearbyTransferStatus.RUNNING,
                files = listOf(
                    TransferFileProgress("Project/one.txt", 100, 40, TransferFileStatus.TRANSFERRING),
                    TransferFileProgress("Project/two.txt", 100, 0, TransferFileStatus.WAITING),
                ),
            ))
            val vm = com.affilemanager.app.ui.MainViewModel(app).also { store.put("folder-progress-test", it) }
            compose.setContent { MaterialTheme {
                NearbyPhoneTransferCard(vm, app.cacheDir.path,
                    com.affilemanager.app.transfer.LanTransferState(), receiverName = "Phone",
                    onReceiverNameChange = {}, durationMinutes = 15, onDurationMinutesChange = {})
            } }
            compose.onNodeWithTag("nearby_folder_progress").assertIsDisplayed()
            compose.onNodeWithText("Cancel transfer").assertIsDisplayed()
            compose.onNodeWithTag("nearby_open_folder_progress").performClick()
            compose.onNodeWithTag("nearby_transfer_details").assertIsDisplayed()
            compose.onNodeWithText("one.txt").assertIsDisplayed()
        } finally {
            compose.runOnUiThread { store.clear() }
            controller.publish(com.affilemanager.app.transfer.NearbyTransferState())
        }
    }
}
