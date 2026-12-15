package com.affilemanager.app.editing

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.OutputStream
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DocumentWriteTest {
    @get:Rule val folder = TemporaryFolder()

    @Test fun missingWorkingFileCannotTruncateProvider() {
        val store = hostEditSessionStore(folder.newFolder())
        val s = store.prepareFromStream("a", "note.txt", "text/plain", EditOrigin.Content("a",true),
            3L, null, true) { "old".byteInputStream() }
        assertTrue(s.workingFile.delete())
        var opened = false
        assertTrue(runCatching { store.writeWorkingCopy(s) { opened = true; ByteArrayOutputStream() } }.isFailure)
        assertFalse(opened)
    }

    @Test fun failedDocumentStreamRollsBackAndNeverOverwritesAnIndependentChange() {
        for (independent in listOf(false, true)) {
            val store = hostEditSessionStore(folder.newFolder())
            val directory = folder.newFolder()
            val original = store.prepareFromStream("a", "note.txt", "text/plain", EditOrigin.Content("a",true),
                3L, null, true) { "old".byteInputStream() }
            val edited = store.stageText(original, "edited")
            val provider = ByteArrayOutputStream().apply { write("old".toByteArray()) }
            var writes = 0
            val result = runCatching {
                store.saveDocument(edited, directory, "a", original.originRevision,
                    read = { provider.toByteArray().inputStream() },
                    write = {
                        writes++
                        provider.reset()
                        if (writes > 1) provider else object : OutputStream() {
                            override fun write(b: Int) {
                                provider.write(if (independent) 'x'.code else b)
                                throw IOException("provider stopped")
                            }
                        }
                    })
            }
            assertTrue(result.isFailure)
            assertEquals(if (independent) "x" else "old", provider.toString())
            assertEquals(if (independent) 1 else 0, directory.listFiles()!!.size)
            if (independent) {
                assertEquals("old", directory.listFiles()!!.single().readText())
                // Simulate reopening AF. A private backup must be recoverable without
                // either overwriting a third-party edit or sharing the private directory.
                val reopened = hostEditSessionStore(folder.newFolder())
                val copy = reopened.recoveryCopies(directory).single()
                assertEquals("AF-note.txt", copy.suggestion)
                val output = ByteArrayOutputStream()
                fun export() = reopened.exportRecovery(directory, copy,
                    read = { output.toByteArray().inputStream() }, write = { output })
                output.write("existing".toByteArray())
                assertTrue(runCatching { export() }.isFailure)
                assertEquals("existing", output.toString())
                output.reset()
                assertTrue(runCatching {
                    reopened.exportRecovery(directory, copy, read = { "".byteInputStream() }, write = { output })
                }.isFailure)
                assertEquals(copy, reopened.recoveryCopies(directory).single())
                output.reset()
                export()
                assertEquals("old", output.toString())
                assertTrue(reopened.recoveryCopies(directory).isEmpty())
                assertEquals("x", provider.toString())
            }
        }
    }
}
