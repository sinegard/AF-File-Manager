package com.affilemanager.app.data

import com.affilemanager.app.operations.OperationContext
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class TrashTreeTransferTest {
    @get:Rule val temp = TemporaryFolder()

    @Test fun nestedFolderCanBeRestoredIncludingEmptyChildren() = runBlocking {
        val original = temp.newFolder("original")
        File(original, "inside/empty").mkdirs()
        File(original, "inside/file").writeText("one")
        val payload = File(temp.root, "payload")
        val restored = File(temp.root, "restored")
        for ((from, to) in listOf(original to payload, payload to restored)) {
            val transfer = TrashTreeTransfer(OperationContext.background(), 4, 3L)
            transfer.copy(from, to)
            transfer.removeCopied(to)
            assertFalse(from.exists())
            assertTrue(File(to, "inside/empty").isDirectory)
            assertEquals("one", File(to, "inside/file").readText())
        }
    }

    @Test fun newChildrenAndChangedBytesAreNeverSwept() = runBlocking {
        for (replacement in listOf(true, false)) {
            val dir = temp.newFolder()
            val source = File(dir, "note").apply { writeText("old") }
            val transfer = TrashTreeTransfer(OperationContext.background(), 2, 3L)
            val copy = File(temp.root, "copy-$replacement")
            transfer.copy(dir, copy)
            val changed = if (replacement) source else File(dir, "new")
            val time = source.lastModified()
            changed.writeText("new")
            changed.setLastModified(time)
            assertTrue(runCatching { transfer.removeCopied(copy) }.isFailure)
            assertEquals("new", changed.readText())
            assertEquals("old", File(copy, "note").readText())
        }
    }

    @Test fun damagedPublishedCopyNeverConsumesTheOriginal() = runBlocking {
        val source = temp.newFile().apply { writeText("one") }
        val stage = File(temp.root, "stage")
        val saved = File(temp.root, "saved")
        val transfer = TrashTreeTransfer(OperationContext.background(), 1, 3L)
        transfer.copy(source, stage)
        check(stage.renameTo(saved))
        saved.writeText("bad")
        assertTrue(runCatching { transfer.removeCopied(saved) }.isFailure)
        assertEquals("one", source.readText())
    }
}
