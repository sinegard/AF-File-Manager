package com.affilemanager.app.search

import com.affilemanager.app.core.FileSystemRules
import com.affilemanager.app.cleanup.OldMediaRules
import com.affilemanager.app.cleanup.TemporaryFileCandidate
import com.affilemanager.app.cleanup.TemporaryFiles
import com.affilemanager.app.data.LocalFileRepository
import com.affilemanager.app.model.DuplicateGroup
import com.affilemanager.app.model.DuplicateAnalysisResult
import com.affilemanager.app.model.DirectoryContentUsage
import com.affilemanager.app.model.DirectoryContentsUsage
import com.affilemanager.app.model.DirectoryUsage
import com.affilemanager.app.model.EntryKind
import com.affilemanager.app.model.FileEntry
import com.affilemanager.app.model.FileSearchResult
import com.affilemanager.app.model.FileTypeUsage
import com.affilemanager.app.model.SearchFilters
import com.affilemanager.app.model.StorageAnalysis
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Path
import java.security.MessageDigest
import java.util.Locale
import kotlin.coroutines.coroutineContext

enum class AnalysisScanPhase { SCANNING, FINDING_DUPLICATES }

data class AnalysisProgress(
    val phase: AnalysisScanPhase = AnalysisScanPhase.SCANNING,
    val scannedFiles: Int = 0,
    val scannedDirectories: Int = 0,
    val scannedBytes: Long = 0L,
    val currentPath: String? = null,
    val hashedFiles: Int = 0,
)

class FileSearchEngine(
    private val toEntry: (File) -> FileEntry,
    private val maxScannedEntries: Int = MAX_SCANNED_ENTRIES,
    private val maxResults: Int = MAX_RESULTS,
    private val maxDuplicateCandidates: Int = MAX_DUPLICATE_CANDIDATES,
    private val maxDirectoryChildren: Int = MAX_CLEANUP_FOLDER_CHILDREN,
    private val maxDirectoryUsageEntries: Int = MAX_CLEANUP_FOLDER_SCANNED_ENTRIES,
) {
    companion object {
        const val MAX_SCANNED_ENTRIES = 200_000
        const val MAX_RESULTS = 5_000
        const val MAX_DUPLICATE_CANDIDATES = 20_000
        const val MAX_CLEANUP_PACKAGES = 2_000
        const val MAX_SIMILAR_IMAGE_CANDIDATES = 1_000
        const val MAX_OLD_MEDIA_FILES = 500
        const val MAX_CLEANUP_FOLDER_CHILDREN = 10_000
        const val MAX_CLEANUP_FOLDER_SCANNED_ENTRIES = 50_000
        const val MAX_ANALYSIS_ROOTS = 16
        private const val HASH_BUFFER = 256 * 1_024
        private const val MAX_DIRECTORY_DEPTH = 64
        private const val MAX_CONTENT_FILE_BYTES = 4L * 1_024L * 1_024L
        private const val MAX_CONTENT_SCAN_BYTES = 256L * 1_024L * 1_024L
        private const val MAX_CONTENT_SCAN_FILES = 5_000
        private val TEXT_CONTENT_EXTENSIONS = setOf(
            "txt", "md", "csv", "json", "xml", "yaml", "yml", "log", "html", "htm", "smil", "smi",
            "lua", "kt", "kts", "java", "c", "h", "cpp", "hpp", "cs", "js", "jsx", "ts", "tsx", "py",
            "sh", "sql", "css", "scss", "sass", "less", "php", "rb", "go", "rs", "swift", "dart", "vue",
            "svelte", "smali", "gradle", "properties", "toml", "ini", "conf", "cfg", "proto", "graphql",
            "gql", "env", "gitignore",
        )
    }

    constructor(localFiles: LocalFileRepository) : this(localFiles::toEntry)

    suspend fun search(
        roots: List<String>,
        filters: SearchFilters,
        pathPredicate: (FileEntry) -> Boolean = { true },
    ): FileSearchResult = withContext(Dispatchers.IO) {
        require(roots.isNotEmpty()) { "Nepasirinkta paieškos vieta" }
        val regex = if (filters.useRegex && filters.query.isNotBlank()) {
            Regex(filters.query, RegexOption.IGNORE_CASE)
        } else {
            null
        }
        val results = mutableListOf<FileEntry>()
        var contentFilesScanned = 0
        var contentBytesScanned = 0L
        var contentLimitReached = false
        val rootPaths = roots.map { File(it).absoluteFile.toPath().normalize().toString() }.toSet()
        val walk = walk(roots) { file ->
            val normalizedPath = file.absoluteFile.toPath().normalize().toString()
            if (normalizedPath in rootPaths) return@walk WalkAction.DESCEND
            if (!filters.includeHidden && (file.isHidden || file.name.startsWith('.'))) return@walk WalkAction.SKIP_CHILDREN
            val entry = toEntry(file)
            val nameMatches = when {
                filters.query.isBlank() -> true
                regex != null -> regex.containsMatchIn(entry.name)
                else -> entry.name.contains(filters.query, ignoreCase = true)
            }
            val extensionMatches = filters.matchExtension && filters.query.isNotBlank() && when {
                regex != null -> regex.containsMatchIn(entry.extension)
                else -> entry.extension.contains(filters.query.trimStart('.'), ignoreCase = true)
            }
            val contentMatches = if (filters.searchContents && filters.query.isNotBlank() && file.isFile &&
                entry.extension in TEXT_CONTENT_EXTENSIONS && file.length() in 0..MAX_CONTENT_FILE_BYTES
            ) {
                val length = file.length().coerceAtLeast(0L)
                if (contentFilesScanned >= MAX_CONTENT_SCAN_FILES ||
                    contentBytesScanned > MAX_CONTENT_SCAN_BYTES - length
                ) {
                    contentLimitReached = true
                    false
                } else {
                    contentFilesScanned += 1
                    contentBytesScanned += length
                    try {
                        coroutineContext.ensureActive()
                        val text = file.readText(Charsets.UTF_8)
                        coroutineContext.ensureActive()
                        if (regex != null) regex.containsMatchIn(text) else text.contains(filters.query, ignoreCase = true)
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Throwable) {
                        false
                    }
                }
            } else false
            val alternateQuerySurface = filters.matchExtension || filters.searchContents
            val queryMatches = filters.query.isBlank() || if (alternateQuerySurface) {
                extensionMatches || contentMatches
            } else {
                nameMatches
            }
            val matches = queryMatches &&
                (filters.minBytes == null || entry.sizeBytes >= filters.minBytes) &&
                (filters.maxBytes == null || entry.sizeBytes <= filters.maxBytes) &&
                (filters.modifiedAfter == null || entry.modifiedAtMillis >= filters.modifiedAfter) &&
                (filters.modifiedBefore == null || entry.modifiedAtMillis <= filters.modifiedBefore) &&
                (filters.kinds.isEmpty() || entry.kind in filters.kinds) &&
                pathPredicate(entry)
            if (matches) results += entry
            if (results.size >= maxResults) WalkAction.STOP else WalkAction.DESCEND
        }
        FileSearchResult(
            entries = results.sortedWith(compareByDescending<FileEntry> { it.isDirectory }.thenBy { it.name.lowercase() }.thenBy { it.absolutePath }),
            scannedEntries = walk.visited,
            truncated = walk.limitReached || walk.stoppedEarly || contentLimitReached,
        )
    }

    suspend fun duplicates(
        roots: List<String>,
        onProgress: (AnalysisProgress) -> Unit = {},
    ): DuplicateAnalysisResult = withContext(Dispatchers.IO) {
        val bySize = mutableMapOf<Long, MutableList<File>>()
        var candidates = 0
        var candidateBytes = 0L
        var lastProgressAt = 0L
        fun publish(currentPath: String?, hashedFiles: Int = 0, force: Boolean = false) {
            val now = System.nanoTime()
            if (!force && candidates % 64 != 0 && now - lastProgressAt < 100_000_000L) return
            lastProgressAt = now
            onProgress(
                AnalysisProgress(
                    phase = AnalysisScanPhase.FINDING_DUPLICATES,
                    scannedFiles = candidates,
                    scannedBytes = candidateBytes,
                    currentPath = currentPath,
                    hashedFiles = hashedFiles,
                ),
            )
        }
        val walk = walk(roots) { file ->
            if (Files.isSymbolicLink(file.toPath())) return@walk WalkAction.SKIP_CHILDREN
            if (file.isFile && file.length() > 0) {
                if (candidates >= maxDuplicateCandidates) return@walk WalkAction.STOP
                candidates += 1
                candidateBytes = saturatedAdd(candidateBytes, file.length().coerceAtLeast(0L))
                bySize.getOrPut(file.length()) { mutableListOf() }.add(file)
                publish(file.absolutePath)
            }
            WalkAction.DESCEND
        }

        val groups = mutableListOf<DuplicateGroup>()
        var hashedFiles = 0
        bySize.filterValues { it.size > 1 }.forEach { (size, files) ->
            val byHash = files.mapNotNull { file ->
                coroutineContext.ensureActive()
                val hash = try {
                    sha256(file)
                } catch (cancelled: kotlinx.coroutines.CancellationException) {
                    throw cancelled
                } catch (_: Throwable) {
                    null
                }
                hash?.let {
                    hashedFiles += 1
                    publish(file.absolutePath, hashedFiles)
                    it to file
                }
            }.groupBy(keySelector = { it.first }, valueTransform = { it.second })
            byHash.filterValues { it.size > 1 }.forEach { (hash, duplicates) ->
                groups += DuplicateGroup(hash, size, duplicates.map(File::getAbsolutePath).sorted())
            }
        }
        publish(currentPath = null, hashedFiles = hashedFiles, force = true)
        DuplicateAnalysisResult(
            groups = groups.sortedByDescending { it.sizeBytes * it.paths.size },
            scannedCandidates = candidates,
            truncated = walk.limitReached || walk.stoppedEarly,
        )
    }

    suspend fun analyze(
        roots: List<String>,
        nowMillis: Long = System.currentTimeMillis(),
        storageVolumes: List<String> = emptyList(),
        onProgress: (AnalysisProgress) -> Unit = {},
    ): StorageAnalysis = withContext(Dispatchers.IO) {
        var files = 0
        var directories = 0
        var bytes = 0L
        var processedEntries = 0
        var lastProgressAt = 0L
        fun publish(currentPath: String?, force: Boolean = false) {
            val now = System.nanoTime()
            if (!force && processedEntries % 64 != 0 && now - lastProgressAt < 100_000_000L) return
            lastProgressAt = now
            onProgress(
                AnalysisProgress(
                    phase = AnalysisScanPhase.SCANNING,
                    scannedFiles = files,
                    scannedDirectories = directories,
                    scannedBytes = bytes,
                    currentPath = currentPath,
                ),
            )
        }
        val largest = java.util.PriorityQueue<FileEntry>(compareBy { it.sizeBytes })
        val oldest = java.util.PriorityQueue<FileEntry>(compareByDescending { it.modifiedAtMillis })
        val installerAndArchives = java.util.PriorityQueue<FileEntry>(compareBy { it.sizeBytes })
        val similarImageCandidates = java.util.PriorityQueue<FileEntry>(compareBy { it.sizeBytes })
        val oldMedia = java.util.PriorityQueue<FileEntry>(compareByDescending { it.modifiedAtMillis })
        val temporaryOrder = compareByDescending<TemporaryFileCandidate> { it.entry.sizeBytes }.thenBy { it.entry.absolutePath }
        val temporary = java.util.PriorityQueue(temporaryOrder.reversed())
        var temporaryTruncated = false
        val volumes = storageVolumes.take(MAX_ANALYSIS_ROOTS).mapNotNull { path ->
            runCatching { File(path).canonicalFile.toPath() }.getOrNull()
        }.distinct().sortedByDescending { it.nameCount }
        val emptyDirectories = mutableListOf<String>()
        val directoryBytes = mutableMapOf<String, Long>()
        val directoryFiles = mutableMapOf<String, Int>()
        val typeBytes = mutableMapOf<EntryKind, Long>()
        val typeFiles = mutableMapOf<EntryKind, Int>()
        val normalizedRoots = roots.map { File(it).canonicalFile }.distinctBy(File::getAbsolutePath)
        val walk = walk(roots) { file ->
            if (Files.isSymbolicLink(file.toPath())) return@walk WalkAction.SKIP_CHILDREN
            if (file.isDirectory) {
                directories += 1
                directoryBytes.putIfAbsent(file.absolutePath, 0L)
                directoryFiles.putIfAbsent(file.absolutePath, 0)
                if (emptyDirectories.size < 1_000 && file.list()?.isEmpty() == true) emptyDirectories += file.absolutePath
            } else {
                files += 1
                val fileBytes = file.length().coerceAtLeast(0)
                bytes = saturatedAdd(bytes, fileBytes)
                val entry = toEntry(file)
                TemporaryFiles.inspect(entry, volumes, nowMillis)?.let { candidate ->
                    temporary.add(candidate)
                    if (temporary.size > TemporaryFiles.MAX_RESULTS) {
                        temporary.remove()
                        temporaryTruncated = true
                    }
                }
                typeBytes[entry.kind] = saturatedAdd(typeBytes[entry.kind] ?: 0L, fileBytes)
                typeFiles[entry.kind] = (typeFiles[entry.kind] ?: 0) + 1
                val containingRoot = normalizedRoots
                    .asSequence()
                    .filter(File::isDirectory)
                    .filter { root -> file.toPath().normalize().startsWith(root.toPath().normalize()) }
                    .maxByOrNull { it.absolutePath.length }
                var parent = file.parentFile
                var depth = 0
                while (parent != null && containingRoot != null && depth <= 64) {
                    val parentPath = parent.absolutePath
                    directoryBytes[parentPath] = saturatedAdd(directoryBytes[parentPath] ?: 0L, fileBytes)
                    directoryFiles[parentPath] = (directoryFiles[parentPath] ?: 0) + 1
                    if (parent == containingRoot) break
                    parent = parent.parentFile
                    depth += 1
                }
                largest += entry
                if (largest.size > 100) largest.remove()
                oldest += entry
                if (oldest.size > 100) oldest.remove()
                if (entry.kind == EntryKind.APK || entry.kind == EntryKind.ARCHIVE) {
                    installerAndArchives += entry
                    if (installerAndArchives.size > MAX_CLEANUP_PACKAGES) installerAndArchives.remove()
                }
                if (entry.kind == EntryKind.IMAGE && fileBytes >= 32L * 1_024L) {
                    similarImageCandidates += entry
                    if (similarImageCandidates.size > MAX_SIMILAR_IMAGE_CANDIDATES) similarImageCandidates.remove()
                }
                if (OldMediaRules.isOldCandidate(entry, nowMillis)) {
                    oldMedia += entry
                    if (oldMedia.size > MAX_OLD_MEDIA_FILES) oldMedia.remove()
                }
            }
            processedEntries += 1
            publish(file.absolutePath)
            WalkAction.DESCEND
        }
        publish(currentPath = null, force = true)
        StorageAnalysis(
            scannedFiles = files,
            scannedDirectories = directories,
            totalBytes = bytes,
            largestFiles = largest.toList().sortedByDescending { it.sizeBytes },
            oldestFiles = oldest.toList().sortedBy { it.modifiedAtMillis },
            emptyDirectories = emptyDirectories,
            truncated = walk.limitReached,
            largestDirectories = directoryBytes.entries
                .asSequence()
                .map { (path, size) -> DirectoryUsage(path, size, directoryFiles[path] ?: 0) }
                .sortedByDescending(DirectoryUsage::sizeBytes)
                .take(100)
                .toList(),
            typeUsage = typeBytes.entries
                .map { (kind, size) -> FileTypeUsage(kind, size, typeFiles[kind] ?: 0) }
                .sortedByDescending(FileTypeUsage::sizeBytes),
            installerAndArchiveFiles = installerAndArchives.toList().sortedByDescending(FileEntry::sizeBytes),
            similarImageCandidates = similarImageCandidates.toList().sortedByDescending(FileEntry::sizeBytes),
            oldMediaFiles = oldMedia.toList().sortedBy(FileEntry::modifiedAtMillis),
            temporaryFiles = temporary.sortedWith(temporaryOrder),
            temporaryFilesTruncated = temporaryTruncated,
        )
    }

    suspend fun directoryContentsWithUsage(
        analysisRootPath: String,
        directoryPath: String,
    ): DirectoryContentsUsage = directoryContentsWithUsage(listOf(analysisRootPath), directoryPath)

    suspend fun directoryContentsWithUsage(
        analysisRootPaths: List<String>,
        directoryPath: String,
    ): DirectoryContentsUsage = withContext(Dispatchers.IO) {
        val analysisRoots = analysisRootPaths
            .take(MAX_ANALYSIS_ROOTS)
            .map { File(it).canonicalFile }
            .filter(File::isDirectory)
            .distinctBy(File::getAbsolutePath)
        val directory = File(directoryPath).canonicalFile
        require(analysisRoots.isNotEmpty()) { "Analizės vieta nebepasiekiama" }
        require(directory.isDirectory) { "Tai nėra aplankas" }
        require(analysisRoots.any { root -> FileSystemRules.isContained(root, directory) }) {
            "Aplankas yra už analizuojamos vietos ribų"
        }

        val children = ArrayList<File>(minOf(maxDirectoryChildren, 256))
        var listingTruncated = false
        Files.newDirectoryStream(directory.toPath()).use { stream ->
            val iterator = stream.iterator()
            while (iterator.hasNext()) {
                coroutineContext.ensureActive()
                val childPath = iterator.next()
                if (Files.isSymbolicLink(childPath)) {
                    listingTruncated = true
                    continue
                }
                val child = childPath.toFile().canonicalFile
                if (!FileSystemRules.isContained(directory, child)) {
                    listingTruncated = true
                    continue
                }
                if (children.size >= maxDirectoryChildren) {
                    listingTruncated = true
                    break
                }
                children += child
            }
        }

        val budget = DirectoryUsageBudget(maxDirectoryUsageEntries)
        val usageEntries = children.map { child ->
            coroutineContext.ensureActive()
            if (child.isDirectory) {
                val usage = calculateDirectoryUsage(child.toPath(), budget)
                DirectoryContentUsage(
                    entry = toEntry(child).copy(
                        sizeBytes = usage.bytes,
                        metadataComplete = usage.complete,
                    ),
                    fileCount = usage.fileCount,
                )
            } else {
                DirectoryContentUsage(entry = toEntry(child), fileCount = 1)
            }
        }.sortedWith { left, right ->
            when {
                left.entry.isDirectory != right.entry.isDirectory -> if (left.entry.isDirectory) -1 else 1
                left.entry.metadataComplete != right.entry.metadataComplete -> if (left.entry.metadataComplete) -1 else 1
                left.entry.sizeBytes != right.entry.sizeBytes -> right.entry.sizeBytes.compareTo(left.entry.sizeBytes)
                else -> left.entry.name.lowercase(Locale.ROOT).compareTo(right.entry.name.lowercase(Locale.ROOT))
            }
        }
        val totalBytes = usageEntries.fold(0L) { total, usage -> saturatedAdd(total, usage.entry.sizeBytes) }
        DirectoryContentsUsage(
            directoryPath = directory.absolutePath,
            entries = usageEntries,
            totalBytes = totalBytes,
            scannedEntries = maxDirectoryUsageEntries - budget.remainingEntries,
            truncated = listingTruncated || usageEntries.any { it.entry.isDirectory && !it.entry.metadataComplete },
        )
    }

    private suspend fun calculateDirectoryUsage(
        root: Path,
        budget: DirectoryUsageBudget,
    ): DirectoryUsageResult {
        if (!budget.tryConsume()) return DirectoryUsageResult(0L, 0, complete = false)
        var bytes = 0L
        var fileCount = 0
        var complete = true
        val pending = ArrayDeque<Pair<Path, Int>>()
        pending.add(root to 0)
        while (pending.isNotEmpty()) {
            coroutineContext.ensureActive()
            val (current, depth) = pending.removeLast()
            if (Files.isSymbolicLink(current)) {
                complete = false
                continue
            }
            try {
                if (Files.isDirectory(current, LinkOption.NOFOLLOW_LINKS)) {
                    if (depth >= MAX_DIRECTORY_DEPTH) {
                        complete = false
                        continue
                    }
                    Files.newDirectoryStream(current).use { stream ->
                        val iterator = stream.iterator()
                        while (iterator.hasNext()) {
                            coroutineContext.ensureActive()
                            if (!budget.tryConsume()) {
                                return DirectoryUsageResult(bytes, fileCount, complete = false)
                            }
                            pending.add(iterator.next() to depth + 1)
                        }
                    }
                } else if (Files.isRegularFile(current, LinkOption.NOFOLLOW_LINKS)) {
                    bytes = saturatedAdd(bytes, Files.size(current).coerceAtLeast(0L))
                    fileCount += 1
                }
            } catch (_: SecurityException) {
                complete = false
            } catch (_: java.io.IOException) {
                complete = false
            }
        }
        return DirectoryUsageResult(bytes, fileCount, complete)
    }

    private data class DirectoryUsageBudget(var remainingEntries: Int) {
        fun tryConsume(): Boolean {
            if (remainingEntries <= 0) return false
            remainingEntries -= 1
            return true
        }
    }

    private data class DirectoryUsageResult(
        val bytes: Long,
        val fileCount: Int,
        val complete: Boolean,
    )

    private fun saturatedAdd(left: Long, right: Long): Long =
        if (right > 0 && left > Long.MAX_VALUE - right) Long.MAX_VALUE else left + right

    private enum class WalkAction { DESCEND, SKIP_CHILDREN, STOP }

    private data class WalkResult(val visited: Int, val limitReached: Boolean, val stoppedEarly: Boolean)

    private suspend fun walk(roots: List<String>, visitor: (File) -> WalkAction): WalkResult {
        val pending = ArrayDeque<Pair<File, Int>>()
        roots.distinct().forEach { pending.add(File(it) to 0) }
        var visited = 0
        while (pending.isNotEmpty()) {
            coroutineContext.ensureActive()
            val (current, depth) = pending.removeLast()
            if (!current.exists()) continue
            visited += 1
            if (visited > maxScannedEntries) return WalkResult(maxScannedEntries, limitReached = true, stoppedEarly = false)
            when (visitor(current)) {
                WalkAction.STOP -> return WalkResult(visited, limitReached = false, stoppedEarly = pending.isNotEmpty() || current.isDirectory)
                WalkAction.SKIP_CHILDREN -> continue
                WalkAction.DESCEND -> Unit
            }
            if (current.isDirectory && depth < 64) {
                current.listFiles()?.forEach { child -> pending.add(child to depth + 1) }
            }
        }
        return WalkResult(visited, limitReached = false, stoppedEarly = false)
    }

    private suspend fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { input ->
            val buffer = ByteArray(HASH_BUFFER)
            while (true) {
                coroutineContext.ensureActive()
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { byte -> "%02x".format(byte) }
    }
}
