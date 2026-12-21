package com.affilemanager.app.transfer

import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.nio.file.FileAlreadyExistsException
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout

class NearbyFileConflictsTest {
    @get:Rule val temp = TemporaryFolder()

    private val broker = NearbyFileConflicts()
    private val request = NearbySaveRequest(broker, "Phone", 3) {}

    private fun prompt(last: NearbyFilePrompt? = null) = runBlocking {
        withTimeout(3_000) { broker.current.filterNotNull().first { it !== last } }
    }

    private fun publish(file: File, stage: File): File =
        request.publishLocal(LanReceiveDirectory.Local(temp.root, temp.root), stage, file.name) {
            java.nio.file.Files.move(stage.toPath(), it.toPath())
        }

    @Test fun renameRechecksNewNameAndOverwritesOnlyAnUnchangedConfirmedFile() {
        val existing = temp.newFile("movie.mp4").apply { writeText("old") }
        val other = temp.newFile("other.mp4").apply { writeText("aaa") }
        val stage = temp.newFile("part").apply { writeText("new") }
        val worker = Executors.newSingleThreadExecutor()
        try {
            val result = worker.submit<File> { publish(existing, stage) }
            val first = prompt()
            assertTrue(first.canReplace)
            assertEquals("movie (1).mp4", first.suggestedName)
            for (bad in listOf("../x", "x/y", "x\\y", ".", "..", "  ", first.name, ".af-nearby-x.partial", "x\u202Etxt", "あ".repeat(90))) {
                assertFalse(first.decide(NearbyFileChoice.Rename(bad)))
            }
            assertTrue(first.decide(NearbyFileChoice.Rename(other.name)))
            assertFalse(first.decide(NearbyFileChoice.Overwrite))
            val second = prompt(first)
            assertEquals(other.name, second.name)
            val date = other.lastModified()
            other.writeText("bbb")
            check(other.setLastModified(date))
            assertTrue(second.decide(NearbyFileChoice.Overwrite))
            val changed = prompt(second)
            assertEquals("bbb", other.readText())
            assertTrue(changed.decide(NearbyFileChoice.Overwrite))
            assertEquals(other, result.get(3, TimeUnit.SECONDS))
            assertEquals("old", existing.readText())
            assertEquals("new", other.readText())
            assertNull(broker.current.value)
        } finally { broker.close(); worker.shutdownNow() }
    }

    @Test fun rejectedRenameAllowsAnotherNameWithoutReuploadOrOverwrite() {
        val original = temp.newFile("movie.mp4").apply { writeText("old") }
        val stage = temp.newFile("stage").apply { writeText("new") }
        val worker = Executors.newSingleThreadExecutor()
        try {
            val result = worker.submit<File> {
                request.publishLocal(LanReceiveDirectory.Local(temp.root, temp.root), stage, original.name) {
                    if (it.name == "blocked.mp4") throw java.nio.file.AccessDeniedException(it.path)
                    java.nio.file.Files.move(stage.toPath(), it.toPath())
                }
            }
            val first = prompt()
            assertTrue(first.decide(NearbyFileChoice.Rename("blocked.mp4")))
            val retry = prompt(first)
            assertFalse(retry.canReplace)
            assertFalse(retry.decide(NearbyFileChoice.Overwrite))
            assertTrue(retry.decide(NearbyFileChoice.Rename("kept.mp4")))
            assertEquals("new", result.get(3, TimeUnit.SECONDS).readText())
            assertEquals("old", original.readText())
            assertFalse(File(temp.root, "blocked.mp4").exists())
        } finally { broker.close(); worker.shutdownNow() }
    }

    @Test fun providerRejectionWithoutMatchingFileOnlyOffersRename() {
        val worker = Executors.newSingleThreadExecutor()
        try {
            val result = worker.submit<String> {
                request.publish("video.mp4", "Videos", { null }, { "video (1).mp4" }) { name, replace ->
                    assertNull(replace)
                    if (name == "video.mp4") throw FileAlreadyExistsException(name)
                    name
                }
            }
            val conflict = prompt()
            assertFalse(conflict.canReplace)
            assertFalse(conflict.decide(NearbyFileChoice.Overwrite))
            assertTrue(conflict.decide(NearbyFileChoice.Rename("naujas.mp4")))
            assertEquals("naujas.mp4", result.get(3, TimeUnit.SECONDS))
        } finally { broker.close(); worker.shutdownNow() }
    }

    @Test fun closedOrTimedOutQueueDoesNotTouchExistingFiles() {
        val file = temp.newFile("original").apply { writeText("old") }
        val stage = temp.newFile("incoming").apply { writeText("new") }
        for (queue in listOf(NearbyFileConflicts(0), broker.apply { close() })) {
            val result = runCatching {
                NearbySaveRequest(queue, null, 3) {}.publishLocal(
                    LanReceiveDirectory.Local(temp.root, temp.root), stage, file.name,
                ) { error("must not publish") }
            }
            assertTrue(result.exceptionOrNull() is NearbySaveSkipped)
            assertNull(queue.current.value)
            assertEquals("old", file.readText())
            assertEquals("new", stage.readText())
        }
    }
}
