package com.affilemanager.app.sync

import com.affilemanager.app.network.RemoteClient
import com.affilemanager.app.network.RemoteEntry
import com.affilemanager.app.network.RemotePath
import com.affilemanager.app.operations.OperationContext
import com.affilemanager.app.operations.publishingStorageChanges
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.file.Files
import kotlin.coroutines.coroutineContext

enum class SyncMode {
    LOCAL_TO_REMOTE,
    REMOTE_TO_LOCAL,
    TWO_WAY,
}

enum class SyncConflictPolicy {
    REPORT_ONLY,
    NEWEST_WINS,
    LOCAL_WINS,
    REMOTE_WINS,
    KEEP_BOTH,
}

enum class SyncActionType {
    CREATE_LOCAL_DIRECTORY,
    CREATE_REMOTE_DIRECTORY,
    UPLOAD,
    DOWNLOAD,
    CONFLICT,
    SKIP,
}

data class SyncAction(
    val relativePath: String,
    val type: SyncActionType,
    val reason: String,
    val sizeBytes: Long = 0,
    val targetRelativePath: String? = null,
    val source: SyncRevision? = null,
    val destination: SyncRevision? = null,
)

data class SyncPreview(
    val actions: List<SyncAction>,
    val totalTransferBytes: Long,
    val truncated: Boolean,
    val localRootPath: String,
    val remoteRootPath: String,
    val verificationBytes: Long,
)

class SyncEngine(private val onMutation: suspend (List<File>) -> Unit = {}) {
    companion object {
        private const val MAX_SYNC_ENTRIES = 100_000
        private const val MAX_DEPTH = 64
        private const val TIMESTAMP_TOLERANCE_MS = 2_000L
    }

    suspend fun preview(
        localRoot: File,
        remoteRoot: String,
        remote: RemoteClient,
        mode: SyncMode,
        conflictPolicy: SyncConflictPolicy,
        maxNetworkBytes: Long = Long.MAX_VALUE,
    ): SyncPreview = withContext(Dispatchers.IO) {
        require(localRoot.isDirectory) { "Vietinis sinchronizavimo aplankas nepasiekiamas" }
        val root = localRoot.canonicalPath
        val local = scanLocal(localRoot)
        val remoteEntries = scanRemote(remote, RemotePath.normalize(remoteRoot))
        val paths = (local.keys + remoteEntries.keys).sorted()
        require(paths.size <= MAX_SYNC_ENTRIES) { "Sinchronizavimo elementų riba viršyta" }
        val actions = mutableListOf<SyncAction>()
        val existingPaths = paths.toHashSet()
        val reservedPaths = existingPaths.toMutableSet()
        val preserved = mutableSetOf<String>()
        val versions = SyncVersions(remote, maxNetworkBytes)
        var totalBytes = 0L

        paths.forEach { relative ->
            coroutineContext.ensureActive()
            val localEntry = local[relative]
            val remoteEntry = remoteEntries[relative]
            val decisions = decide(relative, localEntry, remoteEntry, mode, conflictPolicy, reservedPaths)
            if (decisions.none { it.type == SyncActionType.UPLOAD || it.type == SyncActionType.DOWNLOAD }) {
                actions += decisions
                return@forEach
            }
            val here = localEntry?.let { versions.local(safeLocal(localRoot, relative)) }
            val there = remoteEntry?.let { versions.remote(it, hash = here != null) }
            if (here != null && there != null && here.sha256 == there.sha256) {
                actions += SyncAction(relative, SyncActionType.SKIP, "Praleista")
                return@forEach
            }
            decisions.forEach decision@{ action ->
                val upload = action.type == SyncActionType.UPLOAD
                val source = requireNotNull(if (upload) here else there)
                val alternative = action.targetRelativePath
                if (alternative != null) {
                    // A previous run may already have preserved this exact version. Never
                    // infer ownership from a name alone, including after a half-finished run.
                    val old = priorAlternative(relative, if (upload) "vietinis" else "nuotolinis", paths = existingPaths) { name ->
                        if (upload) {
                            val candidate = remoteEntries[name]
                            name !in local && candidate != null && !candidate.directory && candidate.sizeBytes == source.length &&
                                versions.remote(candidate, hash = true).sha256 == source.sha256
                        } else {
                            val candidate = local[name]
                            name !in remoteEntries && candidate != null && !candidate.directory && candidate.size == source.length &&
                                versions.local(safeLocal(localRoot, name)).sha256 == source.sha256
                        }
                    }
                    if (old != null) {
                        preserved += old
                        return@decision
                    }
                }
                actions += action.copy(source = source, destination = if (alternative != null) null else if (upload) there else here)
            }
            require(actions.size <= MAX_SYNC_ENTRIES * 2) { "Sinchronizavimo veiksmų riba viršyta" }
        }
        val effective = actions.filterNot { it.relativePath in preserved }
        var verification = versions.previewBytes
        for (action in effective) {
            totalBytes = Math.addExact(totalBytes, action.sizeBytes)
            if (action.type == SyncActionType.UPLOAD) {
                // Read back staging, then validate the old destination and its renamed backup.
                verification = Math.addExact(verification, action.sizeBytes)
                repeat(2) { verification = Math.addExact(verification, action.destination?.length ?: 0L) }
            }
        }
        require(totalBytes <= maxNetworkBytes - verification) { "Fono 1 GB riba viršyta; paleiskite rankiniu būdu" }
        SyncPreview(effective, totalBytes, false, root, RemotePath.normalize(remoteRoot), verification)
    }

    suspend fun execute(
        preview: SyncPreview,
        localRoot: File,
        remoteRoot: String,
        remote: RemoteClient,
        operation: OperationContext,
    ) = withContext(Dispatchers.IO) {
        require(preview.actions.none { it.type == SyncActionType.CONFLICT }) { "Pirmiausia išspręskite sinchronizavimo konfliktus" }
        val versions = SyncVersions(remote)
        operation.setTotals(preview.actions.count { it.type != SyncActionType.SKIP }, preview.totalTransferBytes)
        publishingStorageChanges(onMutation, {
            preview.actions.filter { it.type == SyncActionType.DOWNLOAD }
                .map { safeLocal(localRoot, it.targetRelativePath ?: it.relativePath) }
        }) {
        preview.actions.forEach { action ->
            operation.checkpoint()
            require(localRoot.canonicalPath == preview.localRootPath && RemotePath.normalize(remoteRoot) == preview.remoteRootPath) {
                "Po peržiūros failai pasikeitė; peržiūrėkite atnaujintą planą"
            }
            val sourceLocal = safeLocal(localRoot, action.relativePath)
            val sourceRemote = joinRelative(remoteRoot, action.relativePath)
            val targetRelative = action.targetRelativePath ?: action.relativePath
            val targetLocal = safeLocal(localRoot, targetRelative)
            val targetRemote = joinRelative(remoteRoot, targetRelative)
            when (action.type) {
                SyncActionType.CREATE_LOCAL_DIRECTORY -> require(targetLocal.isDirectory || targetLocal.mkdirs()) { "Nepavyko sukurti $targetRelative" }
                SyncActionType.CREATE_REMOTE_DIRECTORY -> remote.createDirectory(targetRemote)
                SyncActionType.UPLOAD -> {
                    ensureRemoteParents(remote, remoteRoot, targetRelative)
                    versions.upload(action, sourceLocal, targetRemote, operation)
                }
                SyncActionType.DOWNLOAD -> {
                    targetLocal.parentFile?.mkdirs()
                    versions.download(action, sourceRemote, targetLocal, operation)
                }
                SyncActionType.CONFLICT -> error("Neišspręstas konfliktas")
                SyncActionType.SKIP -> Unit
            }
            if (action.type != SyncActionType.SKIP && action.type != SyncActionType.UPLOAD && action.type != SyncActionType.DOWNLOAD) {
                operation.progress(itemDelta = 1, currentName = action.relativePath)
            }
        }
        }
    }

    private fun decide(
        path: String,
        local: LocalNode?,
        remote: RemoteEntry?,
        mode: SyncMode,
        policy: SyncConflictPolicy,
        reservedPaths: MutableSet<String>,
    ): List<SyncAction> {
        if (local == null && remote != null) {
            return listOf(when (mode) {
                SyncMode.LOCAL_TO_REMOTE -> SyncAction(path, SyncActionType.SKIP, "Tik nuotolinis elementas")
                SyncMode.REMOTE_TO_LOCAL, SyncMode.TWO_WAY -> if (remote.directory) {
                    SyncAction(path, SyncActionType.CREATE_LOCAL_DIRECTORY, "Trūksta vietinio aplanko")
                } else {
                    SyncAction(path, SyncActionType.DOWNLOAD, "Trūksta vietinio failo", remote.sizeBytes)
                }
            })
        }
        if (local != null && remote == null) {
            return listOf(when (mode) {
                SyncMode.REMOTE_TO_LOCAL -> SyncAction(path, SyncActionType.SKIP, "Tik vietinis elementas")
                SyncMode.LOCAL_TO_REMOTE, SyncMode.TWO_WAY -> if (local.directory) {
                    SyncAction(path, SyncActionType.CREATE_REMOTE_DIRECTORY, "Trūksta nuotolinio aplanko")
                } else {
                    SyncAction(path, SyncActionType.UPLOAD, "Trūksta nuotolinio failo", local.size)
                }
            })
        }
        require(local != null && remote != null)
        if (local.directory != remote.directory) return listOf(SyncAction(path, SyncActionType.CONFLICT, "Failo ir aplanko tipai nesutampa"))
        if (local.directory) return listOf(SyncAction(path, SyncActionType.SKIP, "Aplankas yra abiejose pusėse"))
        val timeDifference = kotlin.math.abs(local.modified - (remote.modifiedAtMillis ?: 0L))
        if (local.size == remote.sizeBytes && timeDifference <= TIMESTAMP_TOLERANCE_MS) {
            return listOf(SyncAction(path, SyncActionType.SKIP, "Failai sutampa pagal dydį ir laiką"))
        }
        return when (mode) {
            SyncMode.LOCAL_TO_REMOTE -> listOf(SyncAction(path, SyncActionType.UPLOAD, "Vietinis šaltinis yra autoritetingas", local.size))
            SyncMode.REMOTE_TO_LOCAL -> listOf(SyncAction(path, SyncActionType.DOWNLOAD, "Nuotolinis šaltinis yra autoritetingas", remote.sizeBytes))
            SyncMode.TWO_WAY -> resolveConflict(path, local, remote, policy, reservedPaths)
        }
    }

    private fun resolveConflict(
        path: String,
        local: LocalNode,
        remote: RemoteEntry,
        policy: SyncConflictPolicy,
        reservedPaths: MutableSet<String>,
    ): List<SyncAction> = when (policy) {
        SyncConflictPolicy.REPORT_ONLY -> listOf(SyncAction(path, SyncActionType.CONFLICT, "Abi versijos skiriasi"))
        SyncConflictPolicy.LOCAL_WINS -> listOf(SyncAction(path, SyncActionType.UPLOAD, "Pasirinkta vietinė versija", local.size))
        SyncConflictPolicy.REMOTE_WINS -> listOf(SyncAction(path, SyncActionType.DOWNLOAD, "Pasirinkta nuotolinė versija", remote.sizeBytes))
        SyncConflictPolicy.NEWEST_WINS -> {
            val remoteTime = remote.modifiedAtMillis
            listOf(
                if (remoteTime == null) SyncAction(path, SyncActionType.CONFLICT, "Serveris nepateikė keitimo laiko")
                else if (local.modified >= remoteTime) SyncAction(path, SyncActionType.UPLOAD, "Vietinė versija naujesnė", local.size)
                else SyncAction(path, SyncActionType.DOWNLOAD, "Nuotolinė versija naujesnė", remote.sizeBytes),
            )
        }
        SyncConflictPolicy.KEEP_BOTH -> {
            val localCopy = reserveAlternative(path, "nuotolinis", reservedPaths)
            val remoteCopy = reserveAlternative(path, "vietinis", reservedPaths)
            listOf(
                SyncAction(path, SyncActionType.DOWNLOAD, "Nuotolinė versija paliekama atskiru vardu", remote.sizeBytes, localCopy),
                SyncAction(path, SyncActionType.UPLOAD, "Vietinė versija paliekama atskiru vardu", local.size, remoteCopy),
            )
        }
    }

    private fun alternative(path: String, label: String, number: Int): String {
        val parent = path.substringBeforeLast('/', "")
        val name = path.substringAfterLast('/')
        val dot = name.lastIndexOf('.').takeIf { it > 0 } ?: name.length
        val stem = name.substring(0, dot)
        val extension = name.substring(dot)
        val suffix = if (number == 1) " ($label)" else " ($label $number)"
        val candidateName = "$stem$suffix$extension"
        return if (parent.isBlank()) candidateName else "$parent/$candidateName"
    }

    private suspend fun priorAlternative(path: String, label: String, paths: Set<String>, matches: suspend (String) -> Boolean): String? {
        for (number in 1..10_000) {
            val candidate = alternative(path, label, number)
            if (candidate !in paths) break
            if (matches(candidate)) return candidate
        }
        return null
    }

    private fun reserveAlternative(path: String, label: String, reserved: MutableSet<String>): String {
        var number = 1
        while (true) {
            val candidate = alternative(path, label, number)
            if (reserved.add(candidate)) return candidate
            number += 1
            require(number <= 10_000) { "Nepavyko parinkti unikalaus sinchronizavimo vardo" }
        }
    }

    private fun scanLocal(root: File): Map<String, LocalNode> {
        val result = linkedMapOf<String, LocalNode>()
        val pending = ArrayDeque<Pair<File, Int>>()
        requireNotNull(root.listFiles()) { "Vietinis sinchronizavimo aplankas nepasiekiamas" }.forEach { pending.add(it to 1) }
        while (pending.isNotEmpty()) {
            val (file, depth) = pending.removeLast()
            require(!Files.isSymbolicLink(file.toPath())) { "Simbolinė nuoroda nepalaikoma" }
            require(depth <= MAX_DEPTH) { "Vietinių aplankų gylio riba viršyta" }
            val relative = file.relativeTo(root).invariantSeparatorsPath
            result[relative] = LocalNode(file.isDirectory, file.length(), file.lastModified())
            require(result.size <= MAX_SYNC_ENTRIES) { "Sinchronizavimo elementų riba viršyta" }
            if (file.isDirectory) file.listFiles()?.forEach { pending.add(it to depth + 1) }
                ?: throw SecurityException("Aplankas neperskaitomas: ${file.name}")
        }
        return result
    }

    private suspend fun scanRemote(remote: RemoteClient, root: String): Map<String, RemoteEntry> {
        val result = linkedMapOf<String, RemoteEntry>()
        val pending = ArrayDeque<Pair<String, Int>>()
        pending.add(root to 0)
        while (pending.isNotEmpty()) {
            coroutineContext.ensureActive()
            val (directory, depth) = pending.removeLast()
            require(depth <= MAX_DEPTH) { "Nuotolinių aplankų gylio riba viršyta" }
            remote.list(directory).forEach { entry ->
                val relative = relativeRemote(root, entry.path)
                result[relative] = entry
                require(result.size <= MAX_SYNC_ENTRIES) { "Sinchronizavimo elementų riba viršyta" }
                if (entry.directory) pending.add(entry.path to depth + 1)
            }
        }
        return result
    }

    private suspend fun ensureRemoteParents(remote: RemoteClient, root: String, relative: String) {
        val parts = relative.split('/').dropLast(1)
        var current = RemotePath.normalize(root)
        parts.forEach { part ->
            current = RemotePath.join(current, part)
            runCatching { remote.createDirectory(current) }
        }
    }

    private fun safeLocal(root: File, relative: String): File {
        val target = File(root.canonicalFile, relative)
        require(target == target.canonicalFile && target.toPath().startsWith(root.canonicalFile.toPath())) { "Vietinis kelias išeina už sinchronizavimo šaknies" }
        return target
    }

    private fun joinRelative(root: String, relative: String): String = relative.split('/')
        .filter(String::isNotBlank)
        .fold(RemotePath.normalize(root), RemotePath::join)

    private fun relativeRemote(root: String, path: String): String {
        val normalizedRoot = RemotePath.normalize(root).trimEnd('/')
        val normalizedPath = RemotePath.normalize(path)
        require(normalizedPath == normalizedRoot || normalizedPath.startsWith("$normalizedRoot/")) {
            "Serveris grąžino kelią už sinchronizavimo šaknies"
        }
        return normalizedPath.removePrefix(normalizedRoot).trimStart('/')
    }

    private data class LocalNode(val directory: Boolean, val size: Long, val modified: Long)
}
