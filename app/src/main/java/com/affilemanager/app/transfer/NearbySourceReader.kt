package com.affilemanager.app.transfer

import androidx.core.net.toUri
import android.app.Application
import android.net.Uri
import android.provider.DocumentsContract
import androidx.documentfile.provider.DocumentFile
import com.affilemanager.app.advanced.AdvancedAccessManager
import com.affilemanager.app.advanced.PrivilegedFileRepository
import com.affilemanager.app.core.FileSystemRules
import com.affilemanager.app.data.LocalFileRepository
import com.affilemanager.app.data.SafFileRepository
import com.affilemanager.app.model.EntryKind
import com.affilemanager.app.model.FileEntry
import com.affilemanager.app.model.SortDirection
import com.affilemanager.app.model.SortMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.file.Files

/** Session-internal access only. This does not change exported providers, grants or root mode. */
internal class NearbySourceReader(
    private val app: Application,
    private val local: LocalFileRepository,
    private val saf: SafFileRepository,
    private val privileged: PrivilegedFileRepository,
    private val access: AdvancedAccessManager,
) {
    data class Node(val entry: FileEntry, val uri: String? = null, val privilegedPath: String? = null)

    internal fun documentUri(path: String): Uri? {
        if (path.startsWith("content://")) {
            val uri = path.toUri()
            val tree = runCatching { DocumentsContract.getTreeDocumentId(uri) }.getOrNull() ?: return null
            require(app.contentResolver.persistedUriPermissions.any {
                it.isReadPermission && it.uri.authority == uri.authority &&
                    runCatching { DocumentsContract.getTreeDocumentId(it.uri) == tree }.getOrDefault(false)
            }) { "Pasirinkta dokumentų vieta nepasiekiama" }
            return uri
        }
        return app.contentResolver.persistedUriPermissions.asSequence().filter {
            it.isReadPermission && it.uri.authority == "com.android.externalstorage.documents"
        }.mapNotNull { permission ->
            val tree = runCatching { DocumentsContract.getTreeDocumentId(permission.uri) }.getOrNull()
                ?: return@mapNotNull null
            NearbyDocumentPathRules.documentId(path, tree)?.let {
                DocumentsContract.buildDocumentUriUsingTree(permission.uri, it)
            }
        }.firstOrNull()
    }

    fun needsAuthorizedRead(path: String): Boolean = path.startsWith("content://") ||
        NearbyAndroidSource.matches(path) || documentUri(path) != null ||
        (access.state.value.connected && (path == "/" || !File(path).canRead()))

    private fun privilegedAndroidPath(path: String): Boolean =
        access.state.value.connected && NearbyAndroidSource.isProtected(path) &&
            privileged.roots.any { it.path == "/" || path == it.path || path.startsWith(it.path + "/") }

    /** A filtered Android/data listing is not evidence that the whole folder is empty. */
    suspend fun transferNode(path: String): Node {
        if (android.os.Build.VERSION.SDK_INT >= 30 && NearbyAndroidSource.restrictedRoot(path) &&
            !privilegedAndroidPath(path)) {
            val tree = documentUri(path)?.let { DocumentsContract.getTreeDocumentId(it).substringAfter(':') }
            if (tree?.trimEnd('/') != "Android/${File(path).name}") {
                error(if (File(path).name == "data") "Android/data prieigai reikia aktyvaus root arba Shizuku"
                    else "Aplankas nepasiekiamas: Android/obb")
            }
        }
        return node(path)
    }

    suspend fun node(path: String): Node = withContext(Dispatchers.IO) {
        // A broad removable-volume grant can hide protected content. Only use the
        // active backend for paths explicitly within its existing allowed roots.
        if (privilegedAndroidPath(path)) return@withContext protectedRead(path) {
            val entry = privileged.readEntry(path)
            Node(entry, privilegedPath = entry.absolutePath)
        }
        documentUri(path)?.let { uri ->
            val file = DocumentFile.fromTreeUri(app, uri)
                ?: throw IllegalArgumentException("Dokumentas nepasiekiamas")
            require(file.exists() && file.canRead()) { "Dokumentas nepasiekiamas" }
            return@withContext Node(FileEntry(uri.toString(), file.name.orEmpty(),
                FileSystemRules.detectKind(file.name.orEmpty(), file.type, file.isDirectory), file.length(), file.lastModified(),
                file.name?.startsWith('.') == true, true, file.canWrite()), uri = uri.toString())
        }
        require(!path.startsWith("content://")) { "Pasirinkta dokumentų vieta nepasiekiama" }
        if (access.state.value.connected && !NearbyAndroidSource.isProtected(path) && (path == "/" || !File(path).canRead())) {
            val entry = privileged.readEntry(path)
            return@withContext Node(entry, privilegedPath = entry.absolutePath)
        }
        val file = File(path).absoluteFile
        require(!Files.isSymbolicLink(file.toPath())) { "Simbolinės nuorodos telefonu nesiunčiamos" }
        require(file.exists() && file.canRead() && (file.isFile || file.isDirectory)) { "Failas nepasiekiamas: ${file.name}" }
        Node(local.toEntry(file))
    }

    suspend fun children(node: Node, hidden: Boolean = true): List<Node> {
        val entries = when {
            node.uri != null -> saf.list(node.uri).getOrThrow().map { it.uri }
            node.privilegedPath != null -> protectedRead(node.privilegedPath) {
                privileged.list(node.privilegedPath, true, SortMode.NAME, SortDirection.ASCENDING)
                    .getOrThrow().map { it.absolutePath }
            }
            else -> withContext(Dispatchers.IO) {
                val children = ArrayList<String>()
                var characters = 0L
                Files.newDirectoryStream(File(node.entry.absolutePath).toPath()).use { stream ->
                    for (child in stream) {
                        kotlinx.coroutines.currentCoroutineContext().ensureActive()
                        require(children.size < NearbySourcePreparer.MAX_FILES + NearbySourcePreparer.MAX_DIRECTORIES) { "Siuntimo rinkinio kelių aprašas per didelis" }
                        val path = child.toString()
                        characters += path.length
                        require(characters <= NearbySourcePreparer.MAX_PATH_PAYLOAD_CHARS) { "Siuntimo rinkinio kelių aprašas per didelis" }
                        children += path
                    }
                }
                children
            }
        }
        return entries.map { this.node(it) }.filter { hidden || !it.entry.isHidden }
    }

    suspend fun roots(): List<FileEntry> = withContext(Dispatchers.IO) {
        val roots = local.roots().map { FileEntry(it.path, it.title, EntryKind.DIRECTORY, 0, 0, false, true, false) }.toMutableList()
        app.contentResolver.persistedUriPermissions.filter { it.isReadPermission }.take(100).forEach {
            runCatching { node(it.uri.toString()) }.getOrNull()?.entry?.takeIf(FileEntry::isDirectory)?.let(roots::add)
        }
        if (access.state.value.connected) privileged.availableRoots().getOrThrow().forEach {
            roots += FileEntry(it.path, it.title, EntryKind.DIRECTORY, 0, 0, false, true, false)
        }
        roots.distinctBy(FileEntry::absolutePath)
    }

    suspend fun list(path: String, hidden: Boolean): Result<List<FileEntry>> = withContext(Dispatchers.IO) {
        runCatching { if (path.isEmpty()) roots() else children(node(path), hidden).map { it.entry } }
    }

    private inline fun <T> protectedRead(path: String, block: () -> T): T = try {
        block()
    } catch (denied: SecurityException) {
        if (!NearbyAndroidSource.isProtected(path)) throw denied
        val reason = if (path.contains("/Android/data")) "Android/data šiuo privilegijuotu režimu nepasiekiamas"
            else "Aplankas nepasiekiamas: Android/obb"
        throw IllegalStateException(reason, denied)
    }

    fun parent(path: String): String? {
        if (path.isEmpty()) return null
        if (!path.startsWith("content://")) return File(path).parent ?: ""
        val uri = path.toUri()
        val tree = runCatching { DocumentsContract.getTreeDocumentId(uri) }.getOrNull() ?: return ""
        val doc = runCatching { DocumentsContract.getDocumentId(uri) }.getOrNull() ?: return ""
        // ExternalStorage document IDs have a stable path. Other providers use opaque IDs;
        // Back retains the exact navigation stack and Up returns to the authorized roots.
        if (uri.authority != "com.android.externalstorage.documents") return ""
        val parent = NearbyDocumentPathRules.parentDocumentId(doc, tree) ?: return ""
        return DocumentsContract.buildDocumentUriUsingTree(uri, parent).toString()
    }
}

internal object NearbyAndroidSource {
    private val source = Regex("^/storage/[^/]+/(?:[0-9]+/)?Android(?:/(data|obb)(?:/.*)?)?/?$")
    fun matches(path: String): Boolean = source.matches(path)
    fun isProtected(path: String): Boolean = source.matchEntire(path)?.groups?.get(1) != null
    fun restrictedRoot(path: String): Boolean = isProtected(path) &&
        path.trimEnd('/').substringAfterLast('/') in setOf("data", "obb") &&
        path.trimEnd('/').substringBeforeLast('/').endsWith("/Android")
}

internal object NearbyDocumentPathRules {
    fun parentDocumentId(document: String, grantedTree: String): String? {
        val prefix = if (grantedTree.endsWith(':')) grantedTree else "$grantedTree/"
        if (document == grantedTree || !document.startsWith(prefix) || ':' !in document) return null
        val relative = document.substringAfter(':')
        if (relative.split('/').any { it == "." || it == ".." || it.any(Char::isISOControl) }) return null
        val parent = if ('/' in relative) document.substringBeforeLast('/') else document.substringBefore(':') + ":"
        return parent.takeIf { it == grantedTree || it.startsWith(prefix) }
    }

    fun documentId(path: String, grantedTree: String): String? {
        val volume = grantedTree.substringBefore(':')
        if (!Regex("[A-Za-z0-9-]{1,128}").matches(volume) || volume.equals("primary", true)) return null
        val prefix = "/storage/$volume"
        if (path != prefix && !path.startsWith("$prefix/")) return null
        val relative = path.removePrefix(prefix).removePrefix("/")
        if (relative.split('/').any { it == "." || it == ".." || it.any(Char::isISOControl) }) return null
        val root = grantedTree.substringAfter(':', "").trimEnd('/')
        if (root.isNotEmpty() && relative != root && !relative.startsWith("$root/")) return null
        return "$volume:$relative"
    }
}
