package com.affilemanager.app.sync

import com.affilemanager.app.network.RemoteClient
import com.affilemanager.app.network.RemoteEntry
import com.affilemanager.app.operations.OperationContext
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class SyncEngineTest {
    @get:Rule
    val temporary = TemporaryFolder()

    @Test
    fun reportOnlyKeepsConflictVisible() = runBlocking {
        val local = temporary.newFolder("local")
        File(local, "note.txt").writeText("local")
        val remote = FakeRemote(mutableMapOf("/note.txt" to "remote content".toByteArray()))

        val preview = SyncEngine().preview(local, "/", remote, SyncMode.TWO_WAY, SyncConflictPolicy.REPORT_ONLY)

        assertTrue(preview.actions.any { it.type == SyncActionType.CONFLICT && it.relativePath == "note.txt" })
    }

    @Test
    fun keepBothCreatesTwoExplicitUniqueActions() = runBlocking {
        val local = temporary.newFolder("local-both")
        File(local, "note.txt").writeText("local")
        val remote = FakeRemote(mutableMapOf("/note.txt" to "remote content".toByteArray()))

        val preview = SyncEngine().preview(local, "/", remote, SyncMode.TWO_WAY, SyncConflictPolicy.KEEP_BOTH)

        assertFalse(preview.actions.any { it.type == SyncActionType.CONFLICT })
        assertEquals(setOf(SyncActionType.UPLOAD, SyncActionType.DOWNLOAD), preview.actions.map { it.type }.toSet())
        assertEquals(2, preview.actions.mapNotNull { it.targetRelativePath }.distinct().size)
    }

    @Test
    fun repeatedKeepBothIsIdleEvenAfterReopeningTheApp() = runBlocking {
        val local = temporary.newFolder("both")
        val original = File(local, "note.txt").apply { writeText("local") }
        val files = mutableMapOf("/note.txt" to "remote content".toByteArray())
        val remote = FakeRemote(files)
        repeat(3) { run ->
            val engine = SyncEngine()
            val preview = engine.preview(local, "/", remote, SyncMode.TWO_WAY, SyncConflictPolicy.KEEP_BOTH)
            if (run > 0) assertTrue(preview.actions.all { it.type == SyncActionType.SKIP })
            engine.execute(preview, local, "/", remote, OperationContext.background())
            assertEquals(2, local.listFiles()!!.size)
            assertEquals(2, files.size)
            assertEquals("local", original.readText())
            assertEquals("remote content", files.getValue("/note.txt").decodeToString())
        }
    }

    @Test
    fun eitherSideChangingWithoutSizeOrTimeChangeInvalidatesReplacement() = runBlocking {
        for (mode in listOf(SyncMode.REMOTE_TO_LOCAL, SyncMode.LOCAL_TO_REMOTE)) {
            val local = temporary.newFolder(mode.name)
            val file = File(local, "note.txt").apply { writeText("local") }
            val files = mutableMapOf("/note.txt" to "remote".toByteArray())
            val remote = FakeRemote(files)
            val engine = SyncEngine()
            suspend fun preview() = engine.preview(local, "/", remote, mode, SyncConflictPolicy.REPORT_ONLY)
            val old = preview()
            val timestamp = file.lastModified()
            if (mode == SyncMode.REMOTE_TO_LOCAL) {
                file.writeText("other")
                file.setLastModified(timestamp)
            } else files["/note.txt"] = "server".toByteArray()
            assertFalse(old == preview())
            assertTrue(runCatching { engine.execute(old, local, "/", remote, OperationContext.background()) }.isFailure)
            assertEquals(if (mode == SyncMode.REMOTE_TO_LOCAL) "other" else "local", file.readText())
            assertEquals(if (mode == SyncMode.LOCAL_TO_REMOTE) "server" else "remote", files.getValue("/note.txt").decodeToString())
        }
    }

    @Test fun downloadDoesNotOverwriteANewFileCreatedDuringTransfer() = runBlocking {
        val local = temporary.newFolder("concurrent")
        val target = File(local, "note.txt")
        val remote = FakeRemote(mutableMapOf("/note.txt" to "remote".toByteArray())) {
            target.writeText("new")
        }
        val engine = SyncEngine()
        val plan = engine.preview(local, "/", remote, SyncMode.TWO_WAY, SyncConflictPolicy.KEEP_BOTH)
        assertTrue(runCatching { engine.execute(plan, local, "/", remote, OperationContext.background()) }.isFailure)
        assertEquals("new", target.readText())
    }

    @Test fun corruptUploadAndWrongRootLeaveOriginalsIntact() = runBlocking {
        val local = temporary.newFolder()
        val source = File(local, "note").apply { writeText("original") }
        val files = mutableMapOf("/note" to "earlier".toByteArray())
        val remote = FakeRemote(files, corruptUpload = true)
        val engine = SyncEngine()
        val plan = engine.preview(local, "/", remote, SyncMode.LOCAL_TO_REMOTE, SyncConflictPolicy.LOCAL_WINS)
        for (root in listOf("/other", "/")) {
            assertTrue(runCatching { engine.execute(plan, local, root, remote, OperationContext.background()) }.isFailure)
            assertEquals("earlier", String(files.values.single()))
            assertEquals("original", source.readText())
        }
    }

    @Test fun backgroundBudgetIsCheckedBeforeReadingTheOldRemoteContents() = runBlocking {
        val local = temporary.newFolder()
        File(local, "note").writeText("local")
        var requests = 0
        val remote = FakeRemote(mutableMapOf("/note" to "remote".toByteArray())) { requests++ }
        assertTrue(runCatching {
            SyncEngine().preview(local, "/", remote, SyncMode.LOCAL_TO_REMOTE, SyncConflictPolicy.LOCAL_WINS, maxNetworkBytes = 2L)
        }.isFailure)
        assertEquals(0, requests)
    }

    @Test fun uploadVerifiesAndPublishesEvenWhenListingOmitsDotfiles() = runBlocking {
        val local = temporary.newFolder()
        File(local, "note").writeText("new version")
        val files = mutableMapOf("/note" to "earlier".toByteArray())
        val remote = FakeRemote(files, hideDotfiles = true)
        val engine = SyncEngine()
        val plan = engine.preview(local, "/", remote, SyncMode.LOCAL_TO_REMOTE, SyncConflictPolicy.LOCAL_WINS)
        engine.execute(plan, local, "/", remote, OperationContext.background())
        assertEquals("/note", files.keys.single())
        assertEquals("new version", String(files.values.single()))
    }

    private class FakeRemote(
        private val files: MutableMap<String, ByteArray>,
        val corruptUpload: Boolean = false,
        val hideDotfiles: Boolean = false,
        val duringDownload: () -> Unit = {},
    ) : RemoteClient {
        override suspend fun list(path: String): List<RemoteEntry> = files.filterKeys {
            !hideDotfiles || !it.substringAfterLast('/').startsWith('.')
        }.map { (filePath, bytes) ->
            RemoteEntry(filePath.substringAfterLast('/'), filePath, false, bytes.size.toLong(), 1L)
        }

        override suspend fun download(remotePath: String, localDestination: File, operation: OperationContext?, maxBytes: Long?) {
            localDestination.writeBytes(requireNotNull(files[remotePath]))
            duringDownload()
        }

        override suspend fun upload(localSource: File, remotePath: String, operation: OperationContext?) {
            files[remotePath] = localSource.readBytes().also { if (corruptUpload) it[0] = 0 }
        }

        override suspend fun createDirectory(path: String) = Unit
        override suspend fun createFile(path: String) { files[path] = ByteArray(0) }
        override suspend fun rename(fromPath: String, toPath: String) { files[toPath] = requireNotNull(files.remove(fromPath)) }
        override suspend fun delete(path: String, recursive: Boolean) { files.remove(path) }
        override suspend fun close() = Unit
    }
}
