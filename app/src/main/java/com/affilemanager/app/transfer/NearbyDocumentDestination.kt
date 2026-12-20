package com.affilemanager.app.transfer

import android.net.Uri
import android.provider.DocumentsContract
import com.affilemanager.app.workflow.AfDocumentConflictException
import com.affilemanager.app.workflow.AfDocumentRecoveryException
import com.affilemanager.app.workflow.AfDocumentStorage
import com.affilemanager.app.workflow.AfLocationRef
import com.affilemanager.app.workflow.AfWorkflowPaths
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.UUID

/** An overwrite is a verified create-new with the original held under a recoverable name.
 * Never truncate a provider URI, or delete an unknown file that appeared during the prompt. */
internal class NearbyDocumentDestination(
    private val storage: AfDocumentStorage,
    private val folder: AfLocationRef,
    private val parentUri: Uri,
    private val checkpoint: () -> Unit,
    private val warning: (String) -> Unit,
) {
    val label: String = DocumentsContract.getDocumentId(parentUri)

    fun suggest(name: String): String = runBlocking {
        val used = storage.list(folder).mapTo(hashSetOf()) { it.name.lowercase() }
        suggestReceivedName(name) { it.lowercase() in used }
    }

    fun inspect(name: String): NearbyExistingFile? = runBlocking {
        version(AfWorkflowPaths.child(folder, name))
    }

    private suspend fun version(location: AfLocationRef): NearbyExistingFile? {
        checkpoint()
        val before = storage.freshStat(location) ?: return null
        val uri = storage.uriFor(location, write = true)
        val hash = if (before.directory) null else try {
            storage.hash(location, null, checkpoint).takeIf { storage.freshStat(location) == before }
        } catch (_: IOException) { null }
        return NearbyExistingFile(uri to before.modifiedAtMillis, before.sizeBytes, hash)
    }

    private suspend fun matches(location: AfLocationRef, original: NearbyExistingFile): Boolean {
        val node = storage.freshStat(location) ?: return false
        return !node.directory && node.sizeBytes == original.size && storage.hash(location, null) == original.hash
    }

    suspend fun replace(
        target: AfLocationRef, original: NearbyExistingFile, install: suspend () -> LanPublishedDocument,
    ): LanPublishedDocument {
        require(original.hash != null)
        if (version(target) != original) throw AfDocumentConflictException("Document destination changed")
        // A visible, unique sibling survives process death, even for removable media.
        val leaf = target.documentPath.substringAfterLast('/').takeLast(40).dropWhile { it.isLowSurrogate() }
        val backup = AfWorkflowPaths.child(folder, "AF-backup-${UUID.randomUUID()}-$leaf")
        checkpoint()
        storage.rename(target, backup)
        val result = try {
            check(matches(backup, original)) { "Document destination changed" }
            checkpoint()
            install()
        } catch (failure: Throwable) {
            // Do not overwrite another writer to roll back. Retain the backup and
            // report recovery instead of claiming the original was restored.
            try {
                withContext(NonCancellable) {
                    check(storage.freshStat(target) == null)
                    storage.rename(backup, target)
                    check(matches(target, original))
                }
            } catch (recovery: Throwable) {
                failure.addSuppressed(recovery)
                warning("Document recovery is required")
                throw AfDocumentRecoveryException(parentUri.toString(), failure)
            }
            throw failure
        }
        try {
            // installStream has synced and hash-checked the new file at this point.
            check(matches(backup, original))
            storage.delete(backup, recursive = false)
        } catch (_: Exception) {
            warning("Document recovery is required")
        }
        return result
    }
}
