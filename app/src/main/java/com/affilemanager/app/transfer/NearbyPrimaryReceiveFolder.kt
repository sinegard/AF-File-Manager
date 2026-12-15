package com.affilemanager.app.transfer

import androidx.core.net.toUri
import android.net.Uri
import android.os.Environment
import android.provider.DocumentsContract
import java.io.File

/** Mapping only for the OS picker and an already approved primary receive directory. */
internal object NearbyPrimaryReceiveFolder {
    private const val AUTHORITY = "com.android.externalstorage.documents"
    private const val PRIMARY = "primary:"

    fun documentId(primaryPath: String, path: String): String? {
        val prefix = primaryPath.trimEnd('/') + "/"
        if (path.length > 4_096 || !path.startsWith(prefix)) return null
        val relative = path.removePrefix(prefix)
        val parts = relative.split('/')
        if (parts.first().equals("Android", ignoreCase = true) || parts.any { part ->
                part.isEmpty() || part == "." || part == ".." || part.any { it.isISOControl() || it == '\\' }
            }) return null
        return "$PRIMARY$relative"
    }

    fun covers(tree: String, document: String): Boolean =
        tree.startsWith(PRIMARY) && tree.length > PRIMARY.length &&
            (document == tree || document.startsWith("$tree/"))

    /** Suggest a starting location, never treat the suggestion as a grant. */
    @Suppress("DEPRECATION")
    fun pickerStart(path: String): Uri? {
        if (path.startsWith("content://")) return path.toUri()
        val primary = Environment.getExternalStorageDirectory().path
        return documentId(primary, path)?.let { DocumentsContract.buildDocumentUri(AUTHORITY, it) }
    }

    /** The caller supplies only persisted Android read+write tree grants. */
    @Suppress("DEPRECATION")
    fun grantedDirectory(directory: File, grants: Sequence<Uri>): Uri? {
        val id = documentId(Environment.getExternalStorageDirectory().canonicalPath, directory.path) ?: return null
        return grants.filter { it.authority == AUTHORITY && DocumentsContract.isTreeUri(it) }
            .map { it to DocumentsContract.getTreeDocumentId(it) }
            .filter { (_, tree) -> covers(tree, id) }
            .maxByOrNull { (_, tree) -> tree.length }
            ?.let { (tree, _) -> DocumentsContract.buildDocumentUriUsingTree(tree, id) }
    }
}
