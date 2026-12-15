package com.affilemanager.app.sync

import com.affilemanager.app.network.RemoteClient
import com.affilemanager.app.network.RemoteEntry
import com.affilemanager.app.network.RemotePath
import com.affilemanager.app.operations.OperationContext
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.security.MessageDigest
import java.util.UUID
import kotlin.coroutines.coroutineContext

data class SyncRevision(val length: Long, val modified: Long?, val sha256: String?)

internal class SyncVersions(private val client: RemoteClient, private val maxReadBytes: Long = Long.MAX_VALUE) {
    var previewBytes: Long = 0L
        private set
    private fun unchanged(matches: Boolean) = check(matches) { "Po peržiūros failai pasikeitė; peržiūrėkite atnaujintą planą" }

    suspend fun local(file: File): SyncRevision {
        unchanged(Files.isRegularFile(file.toPath(), NOFOLLOW_LINKS) && file.canonicalFile == file.absoluteFile)
        val size = file.length()
        val time = file.lastModified()
        val digest = MessageDigest.getInstance("SHA-256")
        Files.newInputStream(file.toPath(), NOFOLLOW_LINKS).use { input ->
            val block = ByteArray(128 * 1024)
            var remaining = size
            while (remaining > 0) {
                coroutineContext.ensureActive()
                val count = input.read(block, 0, minOf(block.size.toLong(), remaining).toInt())
                unchanged(count > 0)
                remaining -= count
                digest.update(block, 0, count)
            }
            unchanged(input.read() == -1)
        }
        unchanged(size == file.length() && time == file.lastModified())
        return SyncRevision(size, time, java.util.Base64.getEncoder().encodeToString(digest.digest()))
    }

    private suspend fun entry(path: String): RemoteEntry? {
        val listing = client.list(RemotePath.normalize("$path/.."))
        return listing.firstOrNull { RemotePath.normalize(it.path) == path }
    }

    suspend fun remote(item: RemoteEntry, hash: Boolean): SyncRevision {
        unchanged(!item.directory && item.sizeBytes >= 0)
        val stamp = SyncRevision(item.sizeBytes, item.modifiedAtMillis, null)
        if (!hash) return stamp
        require(item.sizeBytes <= maxReadBytes - previewBytes) { "Fono 1 GB riba viršyta; paleiskite rankiniu būdu" }
        previewBytes += item.sizeBytes
        // At most one private file at a time; a new download without overwrite
        // does not need an additional remote read during the preview.
        val temp = File.createTempFile("af-sync-", ".part").canonicalFile
        try {
            client.download(item.path, temp, maxBytes = item.sizeBytes)
            val actual = local(temp)
            unchanged(actual.length == item.sizeBytes)
            return stamp.copy(sha256 = actual.sha256)
        } finally { Files.deleteIfExists(temp.toPath()) }
    }

    private suspend fun verifyRemote(path: String, expected: SyncRevision?) {
        val current = entry(path)
        unchanged(if (expected == null) current == null else current != null &&
            remote(current, expected.sha256 != null) == expected)
    }

    // Some FTP servers omit dotfiles from LIST. Read AF's own staging/backup
    // path directly, with the original byte limit and a mandatory content check.
    private suspend fun verifyPrivateCopy(path: String, expected: SyncRevision) {
        val copy = RemoteEntry(path.substringAfterLast('/'), path, false, expected.length, null)
        unchanged(expected.sha256 != null && remote(copy, hash = true).sha256 == expected.sha256)
    }

    private suspend fun verifyLocal(file: File, expected: SyncRevision?) {
        unchanged(file.canonicalFile == file.absoluteFile)
        if (expected == null) unchanged(Files.notExists(file.toPath(), NOFOLLOW_LINKS))
        else unchanged(local(file) == expected)
    }

    suspend fun download(action: SyncAction, source: String, target: File, op: OperationContext) {
        val expected = requireNotNull(action.source)
        val previous = action.destination
        val parent = requireNotNull(target.parentFile)
        verifyLocal(target, previous)
        verifyRemote(source, expected.copy(sha256 = null))
        val stage = File.createTempFile(".af-sync-", ".partial", parent)
        val backup = File(parent, ".af-sync-backup-${UUID.randomUUID()}")
        try {
            client.download(source, stage, op, expected.length)
            op.checkpoint()
            val received = local(stage)
            unchanged(received.length == expected.length && (expected.sha256 == null || received.sha256 == expected.sha256))
            verifyRemote(source, expected.copy(sha256 = null))
            expected.modified?.let { stage.setLastModified(it) }
            verifyLocal(target, previous)
            if (previous != null) Files.move(target.toPath(), backup.toPath())
            try {
                if (previous != null) verifyLocal(backup, previous)
                Files.move(stage.toPath(), target.toPath())
            } catch (failure: Throwable) {
                if (previous != null && Files.notExists(target.toPath(), NOFOLLOW_LINKS)) {
                    runCatching { Files.move(backup.toPath(), target.toPath()) }.onFailure(failure::addSuppressed)
                }
                throw failure
            }
            if (previous != null) Files.delete(backup.toPath())
        } finally { Files.deleteIfExists(stage.toPath()) }
    }

    suspend fun upload(action: SyncAction, source: File, target: String, op: OperationContext) {
        val expected = requireNotNull(action.source)
        val previous = action.destination
        val stage = RemotePath.temporarySibling(target, "af-sync")
        val backup = RemotePath.temporarySibling(target, "af-sync-backup")
        verifyLocal(source, expected)
        verifyRemote(target, previous?.copy(sha256 = null))
        verifyRemote(stage, null)
        client.upload(source, stage, op)
        var published = false
        try {
            op.checkpoint()
            verifyPrivateCopy(stage, expected)
            verifyLocal(source, expected)
            verifyRemote(target, previous)
            if (previous != null) {
                verifyRemote(backup, null)
                client.rename(target, backup)
            }
            try {
                if (previous != null) {
                    // Renaming on some servers changes mtime. Compare the actual bytes.
                    verifyPrivateCopy(backup, previous)
                }
                verifyRemote(target, null)
                client.rename(stage, target)
                published = true
            } catch (failure: Throwable) {
                if (previous != null) withContext(NonCancellable) {
                    runCatching {
                        verifyRemote(target, null)
                        client.rename(backup, target)
                    }.onFailure(failure::addSuppressed)
                }
                throw failure
            }
            if (previous != null) withContext(NonCancellable) { client.delete(backup) }
        } finally {
            if (!published) withContext(NonCancellable) { runCatching { client.delete(stage) } }
        }
    }
}
