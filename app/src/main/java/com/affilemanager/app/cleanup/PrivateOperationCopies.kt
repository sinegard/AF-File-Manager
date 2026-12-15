package com.affilemanager.app.cleanup

import android.app.ActivityManager
import android.app.Application
import android.content.Context
import android.os.Build
import android.os.Process
import com.affilemanager.app.AFFileManagerApplication
import com.affilemanager.app.media.editing.MediaExportFormat
import com.affilemanager.app.media.editing.MediaWorkspace
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.nio.file.DirectoryIteratorException
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path
import java.util.UUID

internal val Context.operationCopies: PrivateOperationCopies
    get() = (applicationContext as AFFileManagerApplication).graph.operationCopies

/** These jobs have no cross-process resume record. Never register editor, provider-share or durable-transfer data here. */
internal enum class CopyArea(val directory: String, val prefix: String) {
    SEND("nearby-send-staging", ""),
    ARCHIVE_SHARE("af-share-preparation", "archive-share-"),
    APK_SHARE("af-share-preparation", "installed-share-"),
    APK_EXPORT("af-share-preparation", "installed-app-export-"),
    MEDIA_EXPORT("media-exports", "af-export-"),
    MEDIA_WORK("media-work", "af-mediajob-"),
}

internal class PrivateOperationCopies(
    cache: File,
    private val primary: Boolean,
    run: UUID = UUID.randomUUID(),
) {
    companion object {
        private const val UUID_TEXT = "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}"
        private val generated = Regex("afw-($UUID_TEXT)_$UUID_TEXT")
        private val legacyUuid = Regex(UUID_TEXT)
        private val legacyNumber = Regex("-?[0-9]{1,20}")
        private val processGeneration by lazy { UUID.randomUUID() }
        private const val MAX_ROOT_ENTRIES = 1024
        private const val MAX_DEPTH = 96

        /** The caller already owns this direct child. Do not canonicalize a link into a different job. */
        fun discardDirectStage(root: File, stage: File): Boolean = try {
            val path = directChild(root.toPath().toAbsolutePath(), stage.toPath().toAbsolutePath())
            when {
                path == null -> false
                Files.notExists(path, NOFOLLOW_LINKS) -> true
                !Files.isDirectory(path, NOFOLLOW_LINKS) -> false
                else -> TreePass(200_000, Sweep()).erase(path, 0)
            }
        } catch (_: IOException) { false } catch (_: DirectoryIteratorException) { false }
          catch (_: java.nio.file.InvalidPathException) { false } catch (_: SecurityException) { false }

        private fun directChild(root: Path, candidate: Path): Path? {
            val parent = candidate.parent ?: return null
            if (candidate != candidate.normalize() || root != root.normalize() || !Files.isDirectory(root, NOFOLLOW_LINKS)) return null
            // A transfer hands off canonical paths. Android's /data/data and /data/user/0 can name
            // the same sandbox; compare the parent identity, then operate through the trusted root.
            if (parent != root && (!Files.isDirectory(parent, NOFOLLOW_LINKS) || !Files.isSameFile(root, parent))) return null
            return root.resolve(candidate.fileName)
        }

        fun forApp(app: Application): PrivateOperationCopies {
            val name = runCatching {
                if (Build.VERSION.SDK_INT >= 28) Application.getProcessName()
                else (app.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager)?.runningAppProcesses
                    ?.firstOrNull { it.pid == Process.myPid() }?.processName
            }.getOrNull()
            return PrivateOperationCopies(app.cacheDir, primary = name == app.packageName, run = processGeneration)
        }
    }

    private val cache = cache.toPath().toAbsolutePath().normalize()
    private val generation = run.toString()
    // Unknown/secondary processes may still do normal work. They never sweep and their names are never swept.
    private val jobPrefix = (if (primary) "afw-" else "hold-") + generation + "_"
    private fun root(area: CopyArea) = cache.resolve(area.directory)

    private fun checkedRoot(area: CopyArea): Path {
        check(Files.isDirectory(cache, NOFOLLOW_LINKS)) { "Laikinos bendrinimo vietos sukurti nepavyko" }
        val root = root(area)
        if (!Files.exists(root, NOFOLLOW_LINKS)) {
            try { Files.createDirectory(root) } catch (_: java.nio.file.FileAlreadyExistsException) { /* racing creator */ }
        }
        check(Files.isDirectory(root, NOFOLLOW_LINKS)) { "Laikinos bendrinimo vietos sukurti nepavyko" }
        return root
    }

    fun createStage(area: CopyArea): File {
        require(area != CopyArea.MEDIA_EXPORT)
        return Files.createDirectory(checkedRoot(area).resolve(area.prefix + jobPrefix + UUID.randomUUID())).toFile()
    }

    suspend fun <T> withStage(area: CopyArea, block: suspend (File) -> T): T = withContext(Dispatchers.IO) {
        val stage = createStage(area)
        try { block(stage) } finally {
            if (!discardDirectStage(root(area).toFile(), stage)) android.util.Log.w("AFScratch", "AF_SCRATCH_STAGE_DEFERRED")
        }
    }

    fun createMediaExport(format: MediaExportFormat): File {
        val area = CopyArea.MEDIA_EXPORT
        return Files.createFile(checkedRoot(area).resolve(area.prefix + jobPrefix + UUID.randomUUID() + "." + format.extension)).toFile()
    }

    fun ownsCurrentExport(file: File): Boolean {
        val area = CopyArea.MEDIA_EXPORT
        val id = identifier(area, file.name) ?: return false
        if (!id.startsWith(jobPrefix) || !legacyUuid.matches(id.removePrefix(jobPrefix)) || !Files.isDirectory(cache, NOFOLLOW_LINKS)) return false
        val path = try { directChild(root(area), file.toPath().toAbsolutePath()) } catch (_: IOException) { null }
        return path != null && Files.isRegularFile(path, NOFOLLOW_LINKS)
    }

    data class Sweep(var removed: Int = 0, var deferred: Boolean = false, var errors: Int = 0)

    private class TreePass(var left: Int, val result: Sweep) {
        fun erase(path: Path, depth: Int): Boolean {
            if (left <= 0 || depth > MAX_DEPTH) { result.deferred = true; return false }
            left--
            if (Files.isDirectory(path, NOFOLLOW_LINKS)) {
                Files.newDirectoryStream(path).use { children ->
                    for (child in children) if (!erase(child, depth + 1)) return false
                }
            }
            if (Files.deleteIfExists(path)) result.removed++
            return true
        }
    }

    /** One bounded pass on IO per cold start. A large abandoned tree is continued on the next launch. */
    fun sweepStages(limitPerRoot: Int = 4096): Sweep = Sweep().also { result ->
        if (!primary || !Files.isDirectory(cache, NOFOLLOW_LINKS)) return@also
        scan(root(CopyArea.SEND), listOf(CopyArea.SEND), limitPerRoot, result)
        val preparation = listOf(CopyArea.ARCHIVE_SHARE, CopyArea.APK_SHARE, CopyArea.APK_EXPORT)
        scan(root(CopyArea.APK_EXPORT), preparation, limitPerRoot, result, legacy = false)
        scan(cache, preparation, limitPerRoot, result, tagged = false)
    }

    fun sweepMedia(): Sweep = Sweep().also { result ->
        if (!primary || !Files.isDirectory(cache, NOFOLLOW_LINKS)) return@also
        scan(root(CopyArea.MEDIA_EXPORT), listOf(CopyArea.MEDIA_EXPORT), 128, result)
        scan(root(CopyArea.MEDIA_WORK), listOf(CopyArea.MEDIA_WORK), 2048, result)
    }

    private fun identifier(area: CopyArea, name: String): String? {
        if (!name.startsWith(area.prefix)) return null
        val suffix = name.removePrefix(area.prefix)
        if (area != CopyArea.MEDIA_EXPORT) return suffix
        if (MediaExportFormat.entries.none { name.endsWith("." + it.extension) }) return null
        return suffix.substringBeforeLast('.')
    }

    private fun abandoned(area: CopyArea, name: String, tagged: Boolean, legacy: Boolean): Boolean {
        val id = identifier(area, name) ?: return false
        generated.matchEntire(id)?.let { return tagged && it.groupValues[1] != generation }
        if (!legacy) return false
        // Pre-generation AF used UUID.randomUUID or the platform's numeric createTempFile/Directory suffix.
        return if (area == CopyArea.APK_EXPORT || area == CopyArea.MEDIA_EXPORT) legacyNumber.matches(id)
        else legacyUuid.matches(id)
    }

    private fun scan(root: Path, areas: List<CopyArea>, limit: Int, result: Sweep, tagged: Boolean = true, legacy: Boolean = true) {
        if (!Files.isDirectory(root, NOFOLLOW_LINKS)) return
        val pass = TreePass(limit, result)
        var seen = 0
        try {
            Files.newDirectoryStream(root).use { entries ->
                for (path in entries) {
                    if (++seen > MAX_ROOT_ENTRIES || pass.left <= 0) { result.deferred = true; break }
                    val area = areas.firstOrNull { abandoned(it, path.fileName.toString(), tagged, legacy) } ?: continue
                    val matchesType = if (area == CopyArea.MEDIA_EXPORT) Files.isRegularFile(path, NOFOLLOW_LINKS)
                        else Files.isDirectory(path, NOFOLLOW_LINKS)
                    if (matchesType) try {
                        // Native export workspaces are flat and capped. Preserve unexpected contents for recovery.
                        if (area == CopyArea.MEDIA_WORK && !flatMediaWorkspace(path)) result.errors++
                        else pass.erase(path, 0)
                    } catch (_: IOException) { result.errors++ }
                }
            }
        } catch (_: IOException) { result.errors++ }
        catch (_: DirectoryIteratorException) { result.errors++ }
    }

    private fun flatMediaWorkspace(path: Path): Boolean = Files.newDirectoryStream(path).use { children ->
        var count = 0
        children.all { ++count <= MediaWorkspace.MAX_FILES && !Files.isDirectory(it, NOFOLLOW_LINKS) }
    }
}
