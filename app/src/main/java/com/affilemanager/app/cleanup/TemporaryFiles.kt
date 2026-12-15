package com.affilemanager.app.cleanup

import com.affilemanager.app.model.FileEntry
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Path
import java.nio.file.attribute.BasicFileAttributes
import java.nio.file.attribute.FileTime
import java.util.Locale

enum class TemporaryFileKind { TEMPORARY, INCOMPLETE_DOWNLOAD, DESKTOP_METADATA, THUMBNAIL_CACHE }

/** In-memory review receipt, never persisted. The actual move must validate it again. */
class TemporaryFileCandidate internal constructor(
    val entry: FileEntry,
    val kind: TemporaryFileKind,
    private val volume: Path,
    private val modified: FileTime,
    private val created: FileTime,
    private val fileKey: Any?,
) {
    internal fun isUnchanged(source: File, nowMillis: Long = System.currentTimeMillis()): Boolean {
        val current = if (source.absolutePath == entry.absolutePath) {
            TemporaryFiles.inspect(entry, listOf(volume), nowMillis)
        } else null
        return current != null && current.kind == kind && current.modified == modified &&
            current.created == created && current.fileKey == fileKey
    }

    internal fun requireUnchanged(source: File, nowMillis: Long = System.currentTimeMillis()) {
        require(isUnchanged(source, nowMillis)) { "Failas pasikeitė po peržiūros: ${entry.name}" }
    }
}

internal object TemporaryFiles {
    const val MIN_AGE_DAYS = 7
    const val MIN_AGE_MS = MIN_AGE_DAYS * 86_400_000L
    const val MAX_RESULTS = 500
    private val partialExtensions = setOf("crdownload", "part", "partial", "opdownload")
    private val protectedDirs = setOf("android", "trash", "backups", "backup", "node_modules", "lost.dir")
    private val thumbnailName = Regex("""\.thumbdata[34]--?[0-9]+""")

    fun inspect(entry: FileEntry, volumes: List<Path>, nowMillis: Long): TemporaryFileCandidate? {
        if (entry.isDirectory || !entry.metadataComplete || !entry.isReadable || !entry.isWritable ||
            entry.modifiedAtMillis !in 1..(nowMillis - MIN_AGE_MS)) return null
        val name = entry.name
        val kind = when {
            name == ".DS_Store" || name.equals("Thumbs.db", ignoreCase = true) -> TemporaryFileKind.DESKTOP_METADATA
            name.startsWith(".thumbdata") && thumbnailName.matches(name) -> TemporaryFileKind.THUMBNAIL_CACHE
            name.startsWith('.') || '.' !in name -> return null
            else -> when (name.substringAfterLast('.').lowercase(Locale.ROOT)) {
                "tmp", "temp" -> TemporaryFileKind.TEMPORARY
                in partialExtensions -> TemporaryFileKind.INCOMPLETE_DOWNLOAD
                else -> return null
            }
        }
        val source = entry.file
        val path = source.toPath()
        val volume = volumes.firstOrNull { path != it && path.startsWith(it) } ?: return null
        val relative = volume.relativize(path)
        val parents = relative.nameCount - 1
        val first = relative.getName(0).toString().lowercase(Locale.ROOT)
        val downloads = first == "download" || first == "downloads"
        when (kind) {
            TemporaryFileKind.INCOMPLETE_DOWNLOAD -> if (!downloads || parents == 0) return null
            TemporaryFileKind.TEMPORARY -> if (parents == 0 || !downloads && first != "tmp" && first != "temp") return null
            TemporaryFileKind.THUMBNAIL_CACHE -> if (parents != 2 || first !in mediaDirs ||
                relative.getName(1).toString() != ".thumbnails") return null
            TemporaryFileKind.DESKTOP_METADATA -> Unit
        }
        if (kind != TemporaryFileKind.THUMBNAIL_CACHE && (0 until parents).any {
                val part = relative.getName(it).toString()
                part.startsWith('.') || part.lowercase(Locale.ROOT) in protectedDirs
            }) return null
        return try {
            // Roots have already been canonicalized. Reject links in every component and special files.
            if (path.toRealPath() != path || !source.canRead() || !source.canWrite()) return null
            val attrs = Files.readAttributes(path, BasicFileAttributes::class.java, LinkOption.NOFOLLOW_LINKS)
            // Some Android NIO providers expose only whole seconds; java.io.File retains millis.
            // Compare each clock against the same API, including when rechecking the receipt.
            if (!attrs.isRegularFile || attrs.size() != entry.sizeBytes ||
                source.lastModified() != entry.modifiedAtMillis) return null
            TemporaryFileCandidate(entry, kind, volume, attrs.lastModifiedTime(), attrs.creationTime(), attrs.fileKey())
        } catch (_: IOException) {
            null
        } catch (_: SecurityException) {
            null
        }
    }

    private val mediaDirs = setOf("dcim", "pictures")
}
