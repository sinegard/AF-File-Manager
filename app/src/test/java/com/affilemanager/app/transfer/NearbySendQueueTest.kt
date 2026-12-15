package com.affilemanager.app.transfer

import com.affilemanager.app.ui.screens.nearbyFileIndexInBatch
import org.junit.Assert.*
import org.junit.Test

class NearbySendQueueTest {
    private val peer = NearbyPairing("192.168.1.10", 8080, "test-password")
    private fun source(name: String) = PreparedNearbyTransfer(listOf("/test/$name"), fileSizes = listOf(10))

    @Test fun delayedCancellationCannotStopANewSelection() {
        val queue = NearbySendQueue {}
        val first = queue.enqueue(peer, source("first"), null)
        val old = queue.pendingIds().toSet()
        val next = queue.enqueue(peer, source("second"), null)
        assertEquals(listOf(first.id), queue.cancel(old).map { it.id })
        assertEquals(listOf(next.id), queue.pendingIds())
        assertTrue(queue.cancel(old).isEmpty())
        queue.ready(next.id, next.state.files, true)
        assertEquals(next.id, queue.takeNext()?.id)
    }

    @Test fun retryClaimsOnlyOneFailedRowAndCannotReplayCompletedOrActiveFiles() {
        val queue = NearbySendQueue { }
        val batch = queue.enqueue(peer, PreparedNearbyTransfer(listOf("/test/one", "/test/two", "/test/three"), fileSizes = listOf(10, 10, 10)), null)
        queue.ready(batch.id, batch.state.files, true)
        val files = batch.state.files.mapIndexed { index, file -> file.copy(status = when (index) {
            0 -> TransferFileStatus.COMPLETED; 1 -> TransferFileStatus.FAILED; else -> TransferFileStatus.TRANSFERRING
        }, failure = if (index == 1) TransferFailure.PERMISSION else null) }
        queue.update(batch.id, batch.state.copy(files = files, status = NearbyTransferStatus.RUNNING))
        assertThrows(IllegalArgumentException::class.java) { queue.claimRetry(batch.id, 1) }
        assertThrows(IllegalArgumentException::class.java) { queue.claimRetry(batch.id, 3) }
        queue.claimRetry(batch.id, 2)
        assertTrue(queue.get(batch.id)!!.state.files[1].retrySubmitted)
        assertThrows(IllegalArgumentException::class.java) { queue.claimRetry(batch.id, 2) }
        queue.update(batch.id, batch.state.copy(files = files, status = NearbyTransferStatus.RUNNING))
        assertTrue(queue.get(batch.id)!!.state.files[1].retrySubmitted)
        queue.finishRetryClaim(batch.id, 2, "receiver unavailable")
        queue.claimRetry(batch.id, 2)
        queue.finishRetryClaim(batch.id, 2, received = true)
        assertEquals(TransferFileStatus.COMPLETED, queue.get(batch.id)!!.state.files[1].status)
        assertNull(queue.get(batch.id)!!.state.files[1].failure)
        assertEquals(10L, queue.get(batch.id)!!.state.files[1].transferredBytes)
    }

    @Test fun stagedRetryRequiresNewSourceSelectionAndStopPreservesAnExistingFailure() {
        val queue = NearbySendQueue { }
        val batch = queue.enqueue(peer, PreparedNearbyTransfer(listOf("/private/old-stage/one"),
            fileSizes = listOf(10), cleanupRootPath = "/private/old-stage"), null)
        val failed = batch.state.files.single().copy(status = TransferFileStatus.FAILED, failure = TransferFailure.PERMISSION)
        queue.update(batch.id, batch.state.copy(files = listOf(failed)))
        assertThrows(IllegalArgumentException::class.java) { queue.claimRetry(batch.id, 1) }
        queue.cancel()
        val result = queue.get(batch.id)!!.state.files.single()
        assertEquals(TransferFileStatus.FAILED, result.status)
        assertEquals(TransferFailure.PERMISSION, result.failure)
    }

    @Test fun mixedBatchRetryKeepsOriginalPathsAndUrisButRejectsOnlyTheExpiredStage() {
        val queue = NearbySendQueue { }
        val sources = PreparedNearbyTransfer(listOf("/original/one.txt", "/private/stage/two.txt", ""),
            relativePaths = listOf("one.txt", "two.txt", "three.txt"), fileSizes = listOf(10, 10, 10),
            sourceUris = listOf(null, null, "content://fixture/three"), cleanupRootPath = "/private/stage")
        val batch = queue.enqueue(peer, sources, null)
        queue.update(batch.id, batch.state.copy(status = NearbyTransferStatus.ERROR,
            files = batch.state.files.map { it.copy(status = TransferFileStatus.FAILED) }))
        queue.claimRetry(batch.id, 1)
        queue.claimRetry(batch.id, 3)
        assertThrows(IllegalArgumentException::class.java) { queue.claimRetry(batch.id, 2) }
        assertTrue(queue.get(batch.id)!!.state.files[0].retrySubmitted)
        assertTrue(queue.get(batch.id)!!.state.files[2].retrySubmitted)
        assertFalse(queue.get(batch.id)!!.state.files[1].retrySubmitted)
    }

    @Test fun anAlreadyReceivedReceiptRepairsTheBatchStatusWithoutAnotherUpload() {
        val queue = NearbySendQueue { }
        val batch = queue.enqueue(peer, source("one.txt"), null)
        queue.update(batch.id, batch.state.copy(status = NearbyTransferStatus.ERROR,
            files = batch.state.files.map { it.copy(status = TransferFileStatus.FAILED) }))
        queue.claimRetry(batch.id, 1)
        queue.finishRetryClaim(batch.id, 1, received = true)
        val reconciled = queue.get(batch.id)!!.state
        assertEquals(NearbyTransferStatus.COMPLETED, reconciled.status)
        assertEquals(1, reconciled.completedFiles)
        assertEquals("Baigta", reconciled.message)
        assertFalse(queue.hasPending())
    }

    @Test fun groupSharesStageUntilLastRecipientFinishesAndRetainsIndependentCancellation() {
        val queue = NearbySendQueue { }
        val staged = source("one.txt").copy(cleanupRootPath = "/private/stage")
        val batches = queue.enqueueGroup(listOf(peer, peer.copy(host = "192.168.1.11")), staged, null)
        assertEquals(2, batches.size)
        assertEquals(batches[0].groupId, batches[1].groupId)
        assertSame(staged, batches[1].sources)
        assertTrue(queue.stageInUse("/private/stage", excludingId = batches[0].id))
        assertTrue(queue.cancelFile(batches[0].id, 1))
        assertEquals(TransferFileStatus.WAITING, queue.get(batches[1].id)!!.state.files.single().status)
        queue.cancel(setOf(batches[0].id))
        assertTrue(queue.stageInUse("/private/stage"))
        queue.ready(batches[1].id, batches[1].state.files, true)
        assertEquals(batches[1].id, queue.takeNext()!!.id)
        queue.update(batches[1].id, batches[1].state.copy(status = NearbyTransferStatus.COMPLETED))
        assertFalse(queue.stageInUse("/private/stage"))
    }

    @Test fun oversizedGroupAdmissionRollsBackEveryRecipient() {
        var snapshot = NearbyTransferState()
        val queue = NearbySendQueue { snapshot = it }
        val halfBudget = source("one.txt").copy(totalBytes = NearbySourcePreparer.MAX_TOTAL_BYTES / 2 + 1)
        assertTrue(runCatching { queue.enqueueGroup(listOf(peer, peer.copy(host = "192.168.1.11")), halfBudget, null) }.isFailure)
        assertFalse(queue.hasPending())
        assertTrue(snapshot.files.isEmpty())
        assertNull(queue.nextToPrepare())
        assertTrue(runCatching { queue.enqueueGroup(listOf(peer, peer), source("one.txt"), null) }.isFailure)
    }

    @Test fun appendPreservesProgressAndSendsInAdmissionOrder() {
        var snapshot = NearbyTransferState()
        val queue = NearbySendQueue { snapshot = it }
        val first = queue.enqueue(peer, source("one.txt"), null)
        queue.ready(first.id, first.state.files, true)
        assertEquals(first.id, queue.takeNext()!!.id)
        queue.update(first.id, first.state.copy(status = NearbyTransferStatus.RUNNING,
            files = first.state.files.map { it.copy(status = TransferFileStatus.TRANSFERRING, transferredBytes = 4) }))
        val second = queue.enqueue(peer, source("two.txt"), null)
        queue.ready(second.id, second.state.files, true)
        assertNull(queue.takeNext())
        assertEquals(listOf("one.txt", "two.txt"), snapshot.files.map { it.relativePath })
        assertEquals(4L, snapshot.files.first().transferredBytes)
        assertEquals(TransferFileStatus.WAITING, snapshot.files.last().status)
        queue.update(first.id, first.state.copy(status = NearbyTransferStatus.COMPLETED,
            files = first.state.files.map { it.copy(status = TransferFileStatus.COMPLETED, transferredBytes = 10) }))
        assertEquals(second.id, queue.takeNext()!!.id)
        assertEquals(2, snapshot.files.size)
    }

    @Test fun oldServiceCleanupCannotCancelNewlySubmittedWorkOrResurrectCancelledProgress() {
        val queue = NearbySendQueue { }
        val old = queue.enqueue(peer, source("old.txt"), null)
        queue.ready(old.id, old.state.files, true)
        queue.takeNext()
        val fresh = queue.enqueue(peer, source("fresh.txt"), null)
        queue.cancel(setOf(old.id))
        queue.update(old.id, old.state.copy(status = NearbyTransferStatus.RUNNING))
        assertEquals(NearbyTransferStatus.CANCELLED, queue.get(old.id)!!.state.status)
        assertEquals(NearbyTransferStatus.STARTING, queue.get(fresh.id)!!.state.status)
        queue.ready(fresh.id, fresh.state.files, true)
        assertEquals(fresh.id, queue.takeNext()!!.id)
    }

    @Test fun queueRejectsUnboundedWorkAndAnotherPeerWithoutReplacingExistingFiles() {
        var snapshot = NearbyTransferState()
        val queue = NearbySendQueue { snapshot = it }
        repeat(16) { queue.enqueue(peer, source("$it.txt"), null) }
        assertTrue(runCatching { queue.enqueue(peer, source("overflow.txt"), null) }.isFailure)
        assertTrue(runCatching { queue.enqueue(peer.copy(host = "192.168.1.11"), source("other.txt"), null) }.isFailure)
        assertEquals(16, snapshot.files.size)
        assertEquals((0..15).map { "$it.txt" }, snapshot.files.map { it.relativePath })
    }

    @Test fun emptyBatchIsAdmittedForPairingWithoutInventingAFile() {
        val queue = NearbySendQueue { }

        val batch = queue.enqueue(peer, PreparedNearbyTransfer.empty(), null)
        queue.ready(batch.id, emptyList(), announced = true)

        assertEquals(batch.id, queue.takeNext()!!.id)
        assertTrue(batch.state.files.isEmpty())
    }

    @Test fun exactFileIndexCancelsOnlyThatDuplicateNameAndProgressCannotResurrectIt() {
        var snapshot = NearbyTransferState()
        val queue = NearbySendQueue { snapshot = it }
        val duplicateNames = PreparedNearbyTransfer(
            paths = listOf("/test/first.txt", "/test/second.txt"),
            relativePaths = listOf("same.txt", "same.txt"),
            fileSizes = listOf(10, 10),
        )
        val batch = queue.enqueue(peer, duplicateNames, null)
        queue.ready(batch.id, batch.state.files, announced = true)

        assertTrue(queue.cancelFile(batch.id, 2))
        assertEquals(listOf(TransferFileStatus.WAITING, TransferFileStatus.CANCELLED), snapshot.files.map { it.status })

        queue.update(
            batch.id,
            snapshot.copy(files = snapshot.files.map { it.copy(status = TransferFileStatus.TRANSFERRING) }),
        )
        assertEquals(listOf(TransferFileStatus.TRANSFERRING, TransferFileStatus.CANCELLED), snapshot.files.map { it.status })
        assertFalse(queue.cancelFile(batch.id, 0))
        assertFalse(queue.cancelFile(batch.id, 3))
    }

    @Test fun combinedQueueRowsMapToTheirOwnBatchIndex() {
        val rows = listOf(
            TransferFileProgress("first/a.txt", 1, batchId = "batch-a"),
            TransferFileProgress("first/b.txt", 1, batchId = "batch-a"),
            TransferFileProgress("second/a.txt", 1, batchId = "batch-b"),
            TransferFileProgress("second/b.txt", 1, batchId = "batch-b"),
        )

        assertEquals(2, nearbyFileIndexInBatch(rows, 1))
        assertEquals(1, nearbyFileIndexInBatch(rows, 2))
        assertEquals(2, nearbyFileIndexInBatch(rows, 3))
        assertEquals(0, nearbyFileIndexInBatch(rows, 8))
    }
}
