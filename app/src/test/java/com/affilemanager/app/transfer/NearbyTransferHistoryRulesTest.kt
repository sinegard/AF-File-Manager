package com.affilemanager.app.transfer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class NearbyTransferHistoryRulesTest {
    @Test fun `received document references retain their actual conflict name without granting failed partials`() {
        val uri = "content://com.android.externalstorage.documents/tree/ABCD-1234%3AFolder/document/ABCD-1234%3AFolder%2Ffile%20(1).txt"
        val merged = NearbyTransferHistoryRules.mergeFiles(session(), listOf(
            TransferFileProgress("file.txt", 3, 3, TransferFileStatus.COMPLETED, localPath = uri, savedName = "file (1).txt"),
            TransferFileProgress("failed.txt", 3, 1, TransferFileStatus.FAILED, localPath = uri, savedName = "../unsafe"),
        ), outgoing = false, nowMillis = 2)
        assertEquals(uri, merged.files.first().localPath)
        assertEquals("file (1).txt", merged.files.first().savedName)
        assertEquals(null, merged.files.last().localPath)
        assertEquals(null, merged.files.last().savedName)
    }

    @Test
    fun `progress-only updates are not retained but terminal files are`() {
        val session = session()
        val merged = NearbyTransferHistoryRules.mergeFiles(
            session,
            listOf(
                TransferFileProgress("waiting.txt", 10, 2, TransferFileStatus.TRANSFERRING),
                TransferFileProgress("done.txt", 20, 20, TransferFileStatus.COMPLETED, batchId = "batch"),
            ),
            outgoing = true,
            nowMillis = 2,
        )

        assertEquals(listOf("done.txt"), merged.files.map(NearbyTransferHistoryFile::relativePath))
        assertEquals(2, merged.totalFileCount)
        assertEquals(30, merged.totalBytes)
        assertFalse(merged.filesTruncated)
    }

    @Test
    fun `same transfer row is updated instead of duplicated`() {
        val first = NearbyTransferHistoryRules.mergeFiles(
            session(),
            listOf(TransferFileProgress("done.txt", 20, 10, TransferFileStatus.FAILED, batchId = "batch")),
            outgoing = false,
            nowMillis = 2,
        )
        val retried = NearbyTransferHistoryRules.mergeFiles(
            first,
            listOf(TransferFileProgress("done.txt", 20, 20, TransferFileStatus.COMPLETED, batchId = "batch")),
            outgoing = false,
            nowMillis = 3,
        )

        assertEquals(1, retried.files.size)
        assertEquals(TransferFileStatus.COMPLETED, retried.files.single().status)
        assertFalse(retried.files.single().outgoing)
    }

    @Test
    fun `no content means no log row even if a manifest had pending files`() {
        val session = session().copy(totalFileCount = 3, totalBytes = 10)
        assertEquals(emptyList<NearbyTransferHistorySession>(), NearbyTransferHistoryRules.normalize(listOf(session)))
    }

    @Test
    fun `history keeps only bounded newest sessions`() {
        val sessions = (0..NearbyTransferHistoryRules.MAX_SESSIONS + 4).map { index ->
            session(id = index.toString(), updated = index.toLong() + 1)
                .copy(messages = listOf(NearbyChatMessage("id", "Sender", "hello", false, 1)))
        }

        val normalized = NearbyTransferHistoryRules.normalize(sessions)

        assertEquals(NearbyTransferHistoryRules.MAX_SESSIONS, normalized.size)
        assertEquals((NearbyTransferHistoryRules.MAX_SESSIONS + 4).toString(), normalized.first().id)
    }

    @Test
    fun `only a completed readable-reference candidate is retained and a later cleanup clears it`() {
        val completed = NearbyTransferHistoryRules.mergeFiles(
            session(),
            listOf(
                TransferFileProgress(
                    relativePath = "photo.jpg",
                    sizeBytes = 20,
                    transferredBytes = 20,
                    status = TransferFileStatus.COMPLETED,
                    localPath = "/received/photo.jpg",
                    batchId = "batch",
                ),
                TransferFileProgress(
                    relativePath = "failed.jpg",
                    sizeBytes = 10,
                    transferredBytes = 2,
                    status = TransferFileStatus.FAILED,
                    localPath = "/partial/failed.jpg",
                    batchId = "batch",
                ),
            ),
            outgoing = false,
            nowMillis = 2,
        )
        assertEquals("/received/photo.jpg", completed.files.first { it.relativePath == "photo.jpg" }.localPath)
        assertEquals(null, completed.files.first { it.relativePath == "failed.jpg" }.localPath)

        val afterPrivateStageCleanup = NearbyTransferHistoryRules.mergeFiles(
            completed,
            listOf(
                TransferFileProgress(
                    relativePath = "photo.jpg",
                    sizeBytes = 20,
                    transferredBytes = 20,
                    status = TransferFileStatus.COMPLETED,
                    localPath = null,
                    batchId = "batch",
                ),
            ),
            outgoing = false,
            nowMillis = 3,
        )
        assertEquals(null, afterPrivateStageCleanup.files.first { it.relativePath == "photo.jpg" }.localPath)
    }

    private fun session(id: String = "session", updated: Long = 1) = NearbyTransferHistorySession(
        id = id,
        peerName = "Peer",
        startedAtMillis = 1,
        updatedAtMillis = updated,
    )
}
