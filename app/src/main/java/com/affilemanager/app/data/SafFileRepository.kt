package com.affilemanager.app.data

import androidx.core.net.toUri
import com.affilemanager.app.core.commitChanges
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.documentfile.provider.DocumentFile
import com.affilemanager.app.model.EntryKind
import com.affilemanager.app.core.FileSystemRules
import com.affilemanager.app.operations.OperationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.ensureActive
import kotlin.coroutines.coroutineContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

data class SafLocation(
    val uri: String,
    val title: String,
    val providerPackageName: String? = null,
    val providerLabel: String? = null,
    val folderName: String? = null,
    val canWrite: Boolean = false,
    val customTitle: String? = null,
)

internal object SafLocationRules {
    private const val MAX_TITLE_LENGTH = 120

    fun normalizeTitle(value: String): String {
        val title = value.trim()
        require(title.isNotEmpty()) { "Pavadinimas negali būti tuščias" }
        require(title.length <= MAX_TITLE_LENGTH) { "Jungties pavadinimas per ilgas" }
        require(title.none(Char::isISOControl)) { "Pavadinime yra neleistinų ženklų" }
        return title
    }
}

data class SafEntry(
    val uri: String,
    val name: String,
    val directory: Boolean,
    val sizeBytes: Long,
    val modifiedAtMillis: Long,
    val mimeType: String?,
    val kind: EntryKind,
    val canWrite: Boolean,
)

class SafFileRepository(
    private val context: Context,
    private val onMutation: suspend (List<File>) -> Unit = {},
    private val onDocumentsChanged: suspend (List<String>) -> Unit = com.affilemanager.app.thumbnail.ThumbnailInvalidation::documents,
) {
    companion object {
        private const val PREFS = "saf_locations_v1"
        private const val KEY_LOCATIONS = "locations"
        private const val MAX_LOCATIONS = 100
        private const val MAX_DIRECTORY_ENTRIES = 50_000
        private const val MAX_COPY_ENTRIES = 100_000
        private const val MAX_DEPTH = 64
        private const val BUFFER_SIZE = 256 * 1_024
    }

    private val resolver: ContentResolver = context.contentResolver
    private val preferences = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    suspend fun locations(): List<SafLocation> = withContext(Dispatchers.IO) {
        val array = JSONArray(preferences.getString(KEY_LOCATIONS, "[]") ?: "[]")
        require(array.length() <= MAX_LOCATIONS) { "SAF vietų riba viršyta" }
        (0 until array.length()).map { index ->
            val item = array.getJSONObject(index)
            describeLocation(
                uri = Uri.parse(item.getString("uri")),
                storedTitle = item.optionalString("title"),
                storedCustomTitle = item.optionalString("customTitle"),
                storedProviderPackage = item.optionalString("providerPackage"),
                storedProviderLabel = item.optionalString("providerLabel"),
                storedFolderName = item.optionalString("folderName"),
            )
        }
    }

    private fun JSONObject.optionalString(key: String): String? =
        if (!has(key) || isNull(key)) null else optString(key).takeIf(String::isNotBlank)

    suspend fun addLocation(uri: Uri, title: String = "", customTitle: String? = null): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val permissionBefore = resolver.persistedUriPermissions.firstOrNull { it.uri == uri }
            try {
                persistBestAvailablePermission(uri)
                val root = DocumentFile.fromTreeUri(context, uri)
                    ?: throw IllegalArgumentException("Pasirinkta dokumentų vieta nepasiekiama")
                require(root.isDirectory) { "Pasirinkta vieta nėra aplankas" }
                val current = locations().toMutableList().apply { removeAll { it.uri == uri.toString() } }
                current += describeLocation(uri, storedTitle = title.takeIf(String::isNotBlank),
                    storedCustomTitle = customTitle?.let(SafLocationRules::normalizeTitle))
                require(current.size <= MAX_LOCATIONS) { "Per daug pasirinktų vietų" }
                writeLocations(current)
            } catch (error: Throwable) {
                releasePermissionAddedAfter(uri, permissionBefore?.isReadPermission == true, permissionBefore?.isWritePermission == true)
                throw error
            }
        }
    }

    suspend fun removeLocation(uri: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val updated = locations().filterNot { it.uri == uri }
            writeLocations(updated)
            releasePersistedPermission(uri.toUri())
            Unit
        }
    }

    suspend fun renameLocation(uri: String, requestedTitle: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val title = SafLocationRules.normalizeTitle(requestedTitle)
            var found = false
            val updated = locations().map { location ->
                if (location.uri == uri) {
                    found = true
                    location.copy(title = title, customTitle = title)
                } else {
                    location
                }
            }
            require(found) { "Vieta nebeegzistuoja" }
            writeLocations(updated)
        }
    }

    suspend fun list(treeOrDirectoryUri: String): Result<List<SafEntry>> = withContext(Dispatchers.IO) {
        runCatching {
            val uri = treeOrDirectoryUri.toUri()
            val documentId = if (isTreeRootUri(uri)) DocumentsContract.getTreeDocumentId(uri) else DocumentsContract.getDocumentId(uri)
            val parent = DocumentsContract.buildDocumentUriUsingTree(uri, documentId)
            resolver.query(parent, arrayOf(DocumentsContract.Document.COLUMN_MIME_TYPE), null, null, null)?.use { cursor ->
                require(cursor.moveToFirst() && cursor.getString(0) == DocumentsContract.Document.MIME_TYPE_DIR) { "Tai nėra aplankas" }
            } ?: error("Aplankas nepasiekiamas")
            val children = DocumentsContract.buildChildDocumentsUriUsingTree(uri, documentId)
            val writableGrant = context.checkCallingOrSelfUriPermission(parent, Intent.FLAG_GRANT_WRITE_URI_PERMISSION) == android.content.pm.PackageManager.PERMISSION_GRANTED
            val projection = arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE, DocumentsContract.Document.COLUMN_SIZE,
                DocumentsContract.Document.COLUMN_LAST_MODIFIED, DocumentsContract.Document.COLUMN_FLAGS)
            val entries = arrayListOf<SafEntry>()
            var metadataBytes = 0L
            resolver.query(children, projection, null, null, null)?.use { cursor ->
                while (cursor.moveToNext()) {
                    coroutineContext.ensureActive()
                    require(entries.size < MAX_DIRECTORY_ENTRIES) { "Aplanke per daug elementų" }
                    val child = DocumentsContract.buildDocumentUriUsingTree(uri, cursor.getString(0))
                    val name = cursor.getString(1) ?: error("Netinkami failo metaduomenys")
                    val mime = cursor.getString(2)
                    val directory = mime == DocumentsContract.Document.MIME_TYPE_DIR
                    metadataBytes += 256L + (child.toString().length.toLong() + name.length + mime.orEmpty().length) * 4L
                    require(metadataBytes <= 24L * 1_024 * 1_024) { "Operacijos metaduomenys viršija ribą" }
                    val flags = cursor.getInt(5)
                    val supportsWrite = flags and (DocumentsContract.Document.FLAG_SUPPORTS_WRITE or DocumentsContract.Document.FLAG_SUPPORTS_DELETE) != 0 ||
                        directory && flags and DocumentsContract.Document.FLAG_DIR_SUPPORTS_CREATE != 0
                    entries += SafEntry(child.toString(), name, directory,
                        if (cursor.isNull(3)) 0 else cursor.getLong(3).coerceAtLeast(0),
                        if (cursor.isNull(4)) 0 else cursor.getLong(4).coerceAtLeast(0), mime,
                        if (directory) EntryKind.DIRECTORY else kindFromMime(mime, name), supportsWrite && writableGrant)
                }
            } ?: error("Aplankas nepasiekiamas")
            entries.sortedWith(compareByDescending<SafEntry> { it.directory }.thenBy { it.name.lowercase() })
        }
    }

    suspend fun resolveAddress(address: String): Result<SafEntry> = withContext(Dispatchers.IO) {
        runCatching {
            require(address.length <= 4096 && address.none(Char::isISOControl)) { "Netinkamas kelias" }
            val uri = address.toUri()
            require(uri.scheme == "content" && DocumentsContract.isTreeUri(uri)) { "Pasirinkti aplanką" }
            val treeId = DocumentsContract.getTreeDocumentId(uri)
            require(resolver.persistedUriPermissions.any { permission ->
                permission.isReadPermission && permission.uri.authority == uri.authority &&
                    DocumentsContract.isTreeUri(permission.uri) &&
                    DocumentsContract.getTreeDocumentId(permission.uri) == treeId
            }) { "Pasirinkti aplanką" }
            val directory = document(uri)
            require(directory.isDirectory && directory.canRead()) { "Aplankas nepasiekiamas" }
            toEntry(directory)
        }
    }

    suspend fun createDirectory(parentUri: String, name: String): Result<SafEntry> = withContext(Dispatchers.IO) {
        runCatching {
            val parent = document(parentUri)
            val created = parent.createDirectory(name) ?: throw IllegalStateException("Aplanko sukurti nepavyko")
            toEntry(created)
        }
    }

    suspend fun createFile(parentUri: String, name: String, mimeType: String = "application/octet-stream"): Result<SafEntry> = withContext(Dispatchers.IO) {
        runCatching {
            val parent = document(parentUri)
            val created = parent.createFile(mimeType, name) ?: throw IllegalStateException("Failo sukurti nepavyko")
            toEntry(created)
        }
    }

    suspend fun rename(uri: String, name: String): Result<SafEntry> = withContext(Dispatchers.IO) {
        runCatching {
            val file = document(uri)
            check(file.renameTo(name)) { "Pervadinti nepavyko" }
            onDocumentsChanged(listOf(uri, file.uri.toString()))
            toEntry(file)
        }
    }

    suspend fun delete(uri: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            try { check(document(uri).delete()) { "Ištrinti nepavyko" } }
            finally { onDocumentsChanged(listOf(uri)) }
        }
    }

    suspend fun selectionInfo(uris: Collection<String>): Result<FileSelectionSummary> = withContext(Dispatchers.IO) {
        runCatching {
            val roots = uris.map(String::trim).filter(String::isNotEmpty).distinct()
            require(roots.isNotEmpty() && roots.size <= 10_000) { "Netinkamas pasirinktų elementų skaičius" }
            data class Pending(val file: DocumentFile, val depth: Int, val selectedRoot: Boolean)
            val pending = ArrayDeque<Pending>()
            roots.asReversed().forEach { pending.add(Pending(document(it), 0, true)) }
            val seen = hashSetOf<String>()
            var files = 0
            var folders = 0
            var bytes = 0L
            var scanned = 0
            var complete = true
            while (pending.isNotEmpty()) {
                coroutineContext.ensureActive()
                if (scanned >= MAX_COPY_ENTRIES) { complete = false; break }
                val current = pending.removeLast()
                if (!seen.add(current.file.uri.toString())) { complete = false; continue }
                scanned++
                when {
                    current.file.isDirectory -> {
                        if (!current.selectedRoot) folders++
                        if (current.depth >= MAX_DEPTH) { complete = false; continue }
                        val children = runCatching { current.file.listFiles() }.getOrElse { complete = false; emptyArray() }
                        if (children.size > MAX_DIRECTORY_ENTRIES) complete = false
                        children.take(MAX_DIRECTORY_ENTRIES).asReversed().forEach {
                            pending.add(Pending(it, current.depth + 1, false))
                        }
                    }
                    current.file.isFile -> {
                        files++
                        val value = current.file.length().coerceAtLeast(0L)
                        bytes = if (value > Long.MAX_VALUE - bytes) Long.MAX_VALUE else bytes + value
                    }
                    else -> complete = false
                }
            }
            FileSelectionSummary(roots.size, files, folders, bytes, scanned, complete)
        }
    }

    suspend fun copyFromLocal(source: File, parentUri: String, operation: OperationContext? = null): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                require(source.exists()) { "Vietinis šaltinis nebeegzistuoja" }
                val counter = CopyCounter()
                try { copyLocalNode(source, document(parentUri), operation, counter, 0) }
                finally { onDocumentsChanged(listOf(parentUri)) }
            }
        }

    suspend fun copyToLocal(sourceUri: String, destinationDirectory: File, operation: OperationContext? = null): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                require(destinationDirectory.isDirectory) { "Vietinis paskirties aplankas nepasiekiamas" }
                val counter = CopyCounter()
                val target = copySafNode(document(sourceUri), destinationDirectory, operation, counter, 0)
                onMutation(listOf(target))
            }
        }

    private fun document(uri: String): DocumentFile = document(uri.toUri())

    private fun document(uri: Uri): DocumentFile = if (usesPersistedTreeAccess(uri)) {
        DocumentFile.fromTreeUri(context, uri)
    } else {
        DocumentFile.fromSingleUri(context, uri)
    }
        ?: throw IllegalArgumentException("Dokumentas nepasiekiamas")

    /**
     * Both the selected root and every child returned from it retain the original `tree` segment.
     * DocumentFile 1.1 resolves the active document segment while preserving that tree grant, so
     * child folders must also remain tree-backed or listing/creation becomes unsupported.
     */
    internal fun usesPersistedTreeAccess(uri: Uri): Boolean = DocumentsContract.isTreeUri(uri)

    /** Distinguishes the originally selected root for labels and navigation boundaries. */
    internal fun isTreeRootUri(uri: Uri): Boolean {
        if (!DocumentsContract.isTreeUri(uri)) return false
        val treeId = runCatching { DocumentsContract.getTreeDocumentId(uri) }.getOrNull()
        val documentId = runCatching { DocumentsContract.getDocumentId(uri) }.getOrNull()
        return documentId == null || documentId == treeId
    }

    private fun persistBestAvailablePermission(uri: Uri) {
        val read = Intent.FLAG_GRANT_READ_URI_PERMISSION
        val write = Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        val combined = runCatching { resolver.takePersistableUriPermission(uri, read or write) }
        if (combined.isSuccess) return
        runCatching { resolver.takePersistableUriPermission(uri, read) }
            .getOrElse { throw combined.exceptionOrNull() ?: it }
    }

    private fun releasePersistedPermission(uri: Uri) {
        val permission = resolver.persistedUriPermissions.firstOrNull { it.uri == uri } ?: return
        val flags = (if (permission.isReadPermission) Intent.FLAG_GRANT_READ_URI_PERMISSION else 0) or
            (if (permission.isWritePermission) Intent.FLAG_GRANT_WRITE_URI_PERMISSION else 0)
        if (flags != 0) runCatching { resolver.releasePersistableUriPermission(uri, flags) }
    }

    private fun releasePermissionAddedAfter(uri: Uri, hadRead: Boolean, hadWrite: Boolean) {
        val permission = resolver.persistedUriPermissions.firstOrNull { it.uri == uri } ?: return
        val addedFlags = (if (permission.isReadPermission && !hadRead) Intent.FLAG_GRANT_READ_URI_PERMISSION else 0) or
            (if (permission.isWritePermission && !hadWrite) Intent.FLAG_GRANT_WRITE_URI_PERMISSION else 0)
        if (addedFlags != 0) runCatching { resolver.releasePersistableUriPermission(uri, addedFlags) }
    }

    @Suppress("DEPRECATION")
    private fun describeLocation(
        uri: Uri,
        storedTitle: String? = null,
        storedCustomTitle: String? = null,
        storedProviderPackage: String? = null,
        storedProviderLabel: String? = null,
        storedFolderName: String? = null,
    ): SafLocation {
        val provider = uri.authority?.let { authority -> context.packageManager.resolveContentProvider(authority, 0) }
        val packageName = provider?.packageName ?: storedProviderPackage
        val providerLabel = provider?.loadLabel(context.packageManager)?.toString()?.takeIf(String::isNotBlank)
            ?: storedProviderLabel
        val root = runCatching { DocumentFile.fromTreeUri(context, uri) }.getOrNull()
        val folderName = root?.name?.takeIf(String::isNotBlank)
            ?: storedFolderName
            ?: runCatching { DocumentsContract.getTreeDocumentId(uri).substringAfterLast(':') }
                .getOrNull()?.takeIf { it.isNotBlank() && it.length <= 120 }
        val title = storedCustomTitle ?: providerLabel ?: storedTitle ?: folderName ?: "Android dokumentai"
        return SafLocation(
            uri = uri.toString(),
            title = title,
            customTitle = storedCustomTitle,
            providerPackageName = packageName,
            providerLabel = providerLabel,
            folderName = folderName,
            canWrite = root?.canWrite() == true,
        )
    }

    private fun toEntry(file: DocumentFile) = SafEntry(
        uri = file.uri.toString(),
        name = file.name ?: "Be pavadinimo",
        directory = file.isDirectory,
        sizeBytes = file.length().coerceAtLeast(0),
        modifiedAtMillis = file.lastModified().coerceAtLeast(0),
        mimeType = file.type,
        kind = if (file.isDirectory) EntryKind.DIRECTORY else kindFromMime(file.type, file.name),
        canWrite = file.canWrite(),
    )

    private fun kindFromMime(mime: String?, name: String?): EntryKind = when {
        mime?.startsWith("image/") == true -> EntryKind.IMAGE
        mime?.startsWith("video/") == true -> EntryKind.VIDEO
        mime?.startsWith("audio/") == true -> EntryKind.AUDIO
        name?.endsWith(".apk", ignoreCase = true) == true -> EntryKind.APK
        name?.substringAfterLast('.', "")?.lowercase() in setOf("zip", "7z", "rar", "tar", "gz") -> EntryKind.ARCHIVE
        mime?.startsWith("text/") == true || mime == "application/pdf" -> EntryKind.DOCUMENT
        else -> EntryKind.OTHER
    }

    private suspend fun copyLocalNode(
        source: File,
        destinationParent: DocumentFile,
        operation: OperationContext?,
        counter: CopyCounter,
        depth: Int,
    ) {
        countCopyNode(counter, depth)
        val safeName = FileSystemRules.validateFileName(source.name).getOrThrow()
        val targetName = freeDocumentName(destinationParent, safeName)
        if (source.isDirectory) {
            val partialName = freeDocumentName(destinationParent, ".$targetName.af-partial")
            val directory = destinationParent.createDirectory(partialName)
                ?: throw IllegalStateException("SAF aplanko sukurti nepavyko")
            try {
                val children = source.listFiles() ?: throw SecurityException("Vietinis aplankas neperskaitomas")
                require(children.size <= MAX_DIRECTORY_ENTRIES) { "Vietiniame aplanke per daug elementų" }
                children.forEach { child -> copyLocalNode(child, directory, operation, counter, depth + 1) }
                check(directory.renameTo(targetName)) { "SAF aplanko kopijos užbaigti nepavyko" }
                operation?.progress(itemDelta = 1, currentName = source.name)
            } catch (error: Throwable) {
                directory.delete()
                throw error
            }
            return
        }
        require(source.isFile) { "Nepalaikomas vietinio elemento tipas" }
        val partialName = freeDocumentName(destinationParent, ".$targetName.af-partial")
        val mime = android.webkit.MimeTypeMap.getSingleton()
            .getMimeTypeFromExtension(source.extension.lowercase()) ?: "application/octet-stream"
        val partial = destinationParent.createFile(mime, partialName)
            ?: throw IllegalStateException("SAF failo sukurti nepavyko")
        try {
            var written = 0L
            source.inputStream().buffered().use { input ->
                val output = resolver.openOutputStream(partial.uri, "w")?.buffered()
                    ?: throw IllegalStateException("SAF failo negalima įrašyti")
                output.use { sink ->
                    val buffer = ByteArray(BUFFER_SIZE)
                    while (true) {
                        operation?.checkpoint()
                        val read = input.read(buffer)
                        if (read < 0) break
                        sink.write(buffer, 0, read)
                        written = Math.addExact(written, read.toLong())
                        operation?.progress(byteDelta = read.toLong(), currentName = source.name)
                    }
                }
            }
            require(written == source.length()) { "SAF kopijos dydis nesutampa" }
            val providerLength = partial.length()
            if (providerLength > 0) require(providerLength == source.length()) { "SAF teikėjas grąžino kitą failo dydį" }
            check(partial.renameTo(targetName)) { "SAF kopijos užbaigti nepavyko" }
            operation?.progress(itemDelta = 1, currentName = source.name)
        } catch (error: Throwable) {
            partial.delete()
            throw error
        }
    }

    private suspend fun copySafNode(
        source: DocumentFile,
        destinationParent: File,
        operation: OperationContext?,
        counter: CopyCounter,
        depth: Int,
    ): File {
        countCopyNode(counter, depth)
        val safeName = FileSystemRules.validateFileName(source.name ?: "Be pavadinimo").getOrThrow()
        val requested = File(destinationParent, safeName)
        val target = if (requested.exists()) FileSystemRules.keepBothTarget(requested) else requested
        require(target.canonicalFile.toPath().startsWith(destinationParent.canonicalFile.toPath())) { "SAF vardas išeina už paskirties" }
        if (source.isDirectory) {
            val partialDirectory = File(destinationParent, ".${target.name}.af-partial-${System.nanoTime()}")
            require(partialDirectory.mkdir()) { "Laikino vietinio aplanko sukurti nepavyko" }
            try {
                val children = source.listFiles()
                require(children.size <= MAX_DIRECTORY_ENTRIES) { "SAF aplanke per daug elementų" }
                children.forEach { child -> copySafNode(child, partialDirectory, operation, counter, depth + 1) }
                require(partialDirectory.renameTo(target)) { "Vietinio aplanko kopijos užbaigti nepavyko" }
                operation?.progress(itemDelta = 1, currentName = safeName)
            } finally {
                if (partialDirectory.exists()) partialDirectory.deleteRecursively()
            }
            return target
        }
        require(source.isFile) { "Nepalaikomas SAF elemento tipas" }
        val partial = File(destinationParent, ".${target.name}.af-partial")
        try {
            var written = 0L
            val input = resolver.openInputStream(source.uri)?.buffered()
                ?: throw IllegalStateException("SAF failo negalima perskaityti")
            input.use { sourceStream ->
                partial.outputStream().buffered().use { output ->
                    val buffer = ByteArray(BUFFER_SIZE)
                    while (true) {
                        operation?.checkpoint()
                        val read = sourceStream.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        written = Math.addExact(written, read.toLong())
                        operation?.progress(byteDelta = read.toLong(), currentName = safeName)
                    }
                }
            }
            val declared = source.length()
            if (declared > 0) require(written == declared) { "Vietinės kopijos dydis nesutampa" }
            runCatching {
                Files.move(partial.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE)
            }.getOrElse {
                Files.move(partial.toPath(), target.toPath())
            }
            operation?.progress(itemDelta = 1, currentName = safeName)
        } finally {
            if (partial.exists()) partial.delete()
        }
        return target
    }

    private fun freeDocumentName(parent: DocumentFile, requested: String): String {
        if (parent.findFile(requested) == null) return requested
        val dot = requested.lastIndexOf('.').takeIf { it > 0 } ?: requested.length
        val stem = requested.substring(0, dot)
        val extension = requested.substring(dot)
        for (number in 2..10_000) {
            val candidate = "$stem ($number)$extension"
            if (parent.findFile(candidate) == null) return candidate
        }
        throw IllegalStateException("Nepavyko parinkti laisvo SAF vardo")
    }

    private fun countCopyNode(counter: CopyCounter, depth: Int) {
        require(depth <= MAX_DEPTH) { "Kopijuojamų aplankų gylio riba viršyta" }
        counter.entries += 1
        require(counter.entries <= MAX_COPY_ENTRIES) { "Kopijuojamų elementų riba viršyta" }
    }

    private fun writeLocations(locations: List<SafLocation>) {
        val array = JSONArray()
        locations.forEach { location ->
            array.put(
                JSONObject()
                    .put("uri", location.uri)
                    .put("title", location.title)
                    .put("customTitle", location.customTitle ?: JSONObject.NULL)
                    .put("providerPackage", location.providerPackageName ?: JSONObject.NULL)
                    .put("providerLabel", location.providerLabel ?: JSONObject.NULL)
                    .put("folderName", location.folderName ?: JSONObject.NULL),
            )
        }
        check(preferences.commitChanges { putString(KEY_LOCATIONS, array.toString()) }) { "Vietos įrašyti nepavyko" }
    }

    private class CopyCounter(var entries: Int = 0)
}
