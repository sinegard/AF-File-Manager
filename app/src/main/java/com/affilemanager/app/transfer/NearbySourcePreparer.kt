package com.affilemanager.app.transfer

import androidx.core.net.toUri
import android.app.Application
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import android.provider.OpenableColumns
import androidx.core.content.ContextCompat
import com.affilemanager.app.core.FileSystemRules
import com.affilemanager.app.cleanup.CopyArea
import com.affilemanager.app.cleanup.operationCopies
import com.affilemanager.app.data.FileCategoryRepository
import com.affilemanager.app.model.FileEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.file.Files
import kotlin.coroutines.coroutineContext

data class PreparedNearbyTransfer(
    val paths: List<String>,
    val relativePaths: List<String> = paths.map { File(it).name },
    val directories: List<String> = emptyList(),
    val cleanupRootPath: String? = null,
    val fileSizes: List<Long> = emptyList(),
    val totalBytes: Long = fileSizes.sum(),
    /** A non-null entry is streamed from ContentResolver instead of being duplicated in cache. */
    val sourceUris: List<String?> = List(paths.size) { null },
    /** Internal, already-authorized Root/Shizuku streams; never included in a wire manifest. */
    val privilegedPaths: List<String?> = List(paths.size) { null },
) {
    init {
        require(paths.size == relativePaths.size && paths.size == sourceUris.size && paths.size == privilegedPaths.size) {
            "Siuntimo rinkinio keliai nesutampa"
        }
        require(paths.indices.all { index ->
            listOf(paths[index].takeIf(String::isNotBlank), sourceUris[index], privilegedPaths[index]).count { it != null } == 1
        }) { "Siuntimo rinkinio keliai nesutampa" }
    }

    companion object {
        fun empty(): PreparedNearbyTransfer = PreparedNearbyTransfer(emptyList(), emptyList())
    }
}

/** Single owned, initially empty contact stage. Reserve names before opening any output. */
internal class ContactExportNames {
    private val used = HashSet<String>()
    private val suffix = HashMap<String, Int>()

    fun next(name: String): String {
        var end = minOf(name.length, 220)
        if (end > 0 && name[end - 1].isHighSurrogate()) end--
        while (end > 0 && name.substring(0, end).toByteArray().size > 220) {
            end = name.offsetByCodePoints(end, -1)
        }
        val stem = name.substring(0, end).trimEnd().ifBlank { "contact" }
        val key = stem.lowercase(java.util.Locale.ROOT)
        var number = suffix[key] ?: 0
        while (number <= NearbySourcePreparer.MAX_CONTACTS) {
            val candidate = if (number == 0) "$stem.vcf" else "$stem ($number).vcf"
            number++
            if (used.add(candidate.lowercase(java.util.Locale.ROOT))) {
                suffix[key] = number
                return candidate
            }
        }
        error("Netinkamas siunčiamų elementų skaičius")
    }
}

data class NearbyContact(
    val lookupKey: String,
    val displayName: String,
    val photoUri: String? = null,
)

data class NearbyContactPage(
    val contacts: List<NearbyContact>,
    val truncated: Boolean,
    val nextOffset: Int? = null,
)

class NearbySourcePreparer internal constructor(
    private val application: Application,
    private val fileCategories: FileCategoryRepository,
    internal val reader: NearbySourceReader? = null,
) {
    companion object {
        const val MAX_FILES = 30_000
        const val MAX_DIRECTORIES = 16_000
        const val MAX_TOTAL_BYTES = 60L * 1_024L * 1_024L * 1_024L
        const val MAX_PATH_PAYLOAD_CHARS = 4_000_000
        // Each chosen contact becomes one VCF. Paging the address book has no batch limit.
        const val MAX_CONTACTS = MAX_FILES
        const val CONTACT_PAGE_ROWS = 240
        private const val MAX_DEPTH = 64
        private const val BUFFER_SIZE = 256 * 1_024
    }

    private val stagingRoot = File(application.cacheDir, "nearby-send-staging")

    suspend fun prepareEntries(entries: Collection<FileEntry>): Result<PreparedNearbyTransfer> =
        prepareResult {
                val selected = entries.distinctBy(FileEntry::absolutePath)
                require(selected.isNotEmpty()) { "Pasirinkite bent vieną failą" }
                require(selected.size <= MAX_FILES) { "Vienu kartu galima siųsti iki $MAX_FILES failų" }
                if (reader != null && selected.any { it.packageName == null && reader.needsAuthorizedRead(it.absolutePath) }) {
                    return@prepareResult prepareAuthorizedEntries(selected)
                }
                val installed = selected.filter { it.packageName != null }
                val local = selected.filter { it.packageName == null }
                if (installed.isEmpty()) return@prepareResult prepareLocalNodes(local.map { File(it.absolutePath) })

                val stage = newStage()
                try {
                    val localPrepared = local.takeIf(List<FileEntry>::isNotEmpty)
                        ?.let { prepareLocalNodes(it.map { entry -> File(entry.absolutePath) }) }
                    val usedNames = (localPrepared?.relativePaths.orEmpty() + localPrepared?.directories.orEmpty())
                        .mapTo(hashSetOf()) { it.substringBefore('/').lowercase(java.util.Locale.ROOT) }
                    val appFiles = installed.mapIndexed { index, entry ->
                        coroutineContext.ensureActive()
                        val directory = File(stage, index.toString()).apply {
                            require(mkdir()) { "Laikinos programos kopijos sukurti nepavyko" }
                        }
                        fileCategories.stageInstalledApp(entry, directory)
                    }
                    validatedFiles(
                        files = localPrepared?.paths.orEmpty().map(::File) + appFiles,
                        relativePaths = localPrepared?.relativePaths.orEmpty() +
                            appFiles.map { uniqueName(it.name, usedNames) },
                        directories = localPrepared?.directories.orEmpty(),
                        cleanupRoot = stage,
                    )
                } catch (error: Throwable) {
                    safeDeleteStage(stage.path)
                    throw error
                }
        }

    private suspend fun prepareResult(block: suspend () -> PreparedNearbyTransfer): Result<PreparedNearbyTransfer> {
        var owned: PreparedNearbyTransfer? = null
        var delivered = false
        try {
            val result = withContext(Dispatchers.IO) { runCatching { block().also { owned = it } } }
            delivered = result.isSuccess
            return result
        } finally {
            if (!delivered) withContext(NonCancellable + Dispatchers.IO) { owned?.cleanupRootPath?.let(::safeDeleteStage) }
        }
    }

    suspend fun prepareContentUris(
        uris: Collection<Uri>,
        copyToPrivateStage: Boolean = true,
    ): Result<PreparedNearbyTransfer> {
        var ownedStage: File? = null
        var delivered = false
        try {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val selected = uris.distinctBy(Uri::toString)
                    require(selected.isNotEmpty()) { "Pasirinkite bent vieną failą" }
                    require(selected.size <= MAX_FILES) { "Vienu kartu galima siųsti iki $MAX_FILES failų" }
                    if (copyToPrivateStage) {
                        val stage = newStage().also { ownedStage = it }
                        copyContentUris(selected, stage)
                    } else {
                        prepareDirectContentUris(selected) { stage -> ownedStage = stage }
                    }
                }
            }
            delivered = result.isSuccess
            return result
        } finally {
            // withContext may discard a completed result on cancellation while
            // dispatching back to the UI. That result has not acquired an owner.
            if (!delivered) withContext(NonCancellable + Dispatchers.IO) { ownedStage?.let { safeDeleteStage(it.path) } }
        }
    }

    suspend fun loadContacts(
        offset: Int = 0,
        query: String = "",
        descending: Boolean = false,
    ): Result<NearbyContactPage> = withContext(Dispatchers.IO) {
        runCatching {
            require(
                ContextCompat.checkSelfPermission(application, android.Manifest.permission.READ_CONTACTS) ==
                    PackageManager.PERMISSION_GRANTED,
            ) { "Kontaktų leidimas nesuteiktas" }
            val projection = arrayOf(
                ContactsContract.Contacts.LOOKUP_KEY,
                ContactsContract.Contacts.DISPLAY_NAME_PRIMARY,
                ContactsContract.Contacts.PHOTO_THUMBNAIL_URI,
            )
            require(offset >= 0 && query.length <= 200) { "Kontakto duomenys netinkami" }
            val filter = query.trim()
            val uri = if (filter.isEmpty()) ContactsContract.Contacts.CONTENT_URI
                else Uri.withAppendedPath(ContactsContract.Contacts.CONTENT_FILTER_URI, Uri.encode(filter))
            application.contentResolver.query(
                uri,
                projection,
                null,
                null,
                "${ContactsContract.Contacts.DISPLAY_NAME_PRIMARY} COLLATE LOCALIZED ${if (descending) "DESC" else "ASC"}, ${ContactsContract.Contacts._ID} ASC",
            )?.use { cursor ->
                readContactPage(cursor, offset)
            } ?: throw IllegalStateException("Kontaktų sąrašo perskaityti nepavyko")
        }
    }

    internal suspend fun readContactPage(cursor: android.database.Cursor, offset: Int): NearbyContactPage {
        val contacts = ArrayList<NearbyContact>(CONTACT_PAGE_ROWS)
        val lookupIndex = cursor.getColumnIndexOrThrow(ContactsContract.Contacts.LOOKUP_KEY)
        val nameIndex = cursor.getColumnIndexOrThrow(ContactsContract.Contacts.DISPLAY_NAME_PRIMARY)
        val photoIndex = cursor.getColumnIndexOrThrow(ContactsContract.Contacts.PHOTO_THUMBNAIL_URI)
        val seen = HashSet<String>()
        cursor.moveToPosition(offset - 1)
        var scanned = 0
        while (contacts.size < CONTACT_PAGE_ROWS && scanned < CONTACT_PAGE_ROWS * 8 && cursor.moveToNext()) {
            coroutineContext.ensureActive()
            scanned++
            val lookup = cursor.getString(lookupIndex)?.takeIf { it.isNotBlank() && it.length <= 1_024 } ?: continue
            if (!seen.add(lookup)) continue
            contacts += NearbyContact(lookup, cursor.getString(nameIndex)?.trim().orEmpty().take(200),
                cursor.getString(photoIndex)?.takeIf(String::isNotBlank)?.take(2_048))
        }
        val next = (offset.toLong() + scanned).takeIf { it < cursor.count && it <= Int.MAX_VALUE }?.toInt()
        return NearbyContactPage(contacts, truncated = false, nextOffset = next)
    }

    suspend fun prepareContacts(contacts: Collection<NearbyContact>): Result<PreparedNearbyTransfer> =
        withContext(Dispatchers.IO) {
            runCatching {
                require(
                    ContextCompat.checkSelfPermission(application, android.Manifest.permission.READ_CONTACTS) ==
                        PackageManager.PERMISSION_GRANTED,
                ) { "Kontaktų leidimas nesuteiktas" }
                val selected = contacts.distinctBy(NearbyContact::lookupKey)
                require(selected.isNotEmpty()) { "Pasirinkite bent vieną kontaktą" }
                require(selected.size <= MAX_CONTACTS) { "Vienu kartu galima siųsti iki $MAX_CONTACTS kontaktų" }
                val stage = newStage()
                try {
                    var batchBytes = 0L
                val names = ContactExportNames()
                val files = selected.mapIndexed { index, contact ->
                        coroutineContext.ensureActive()
                        require(
                            contact.lookupKey.isNotBlank() && contact.lookupKey.length <= 1_024 &&
                                contact.lookupKey.none(Char::isISOControl),
                        ) { "Kontakto duomenys netinkami" }
                        val baseName = contact.displayName
                            .replace(Regex("[\\p{Cc}\\p{Cf}/\\\\]"), "_")
                            .trim()
                            .ifBlank { "contact-${index + 1}" }
                    val target = File(stage, names.next(baseName))
                        val uri = Uri.withAppendedPath(ContactsContract.Contacts.CONTENT_VCARD_URI, contact.lookupKey)
                        batchBytes = copyContentUri(uri, target, batchBytes)
                        target
                    }
                    validatedFiles(files, files.map(File::getName), emptyList(), stage)
                } catch (failure: Throwable) {
                    safeDeleteStage(stage.path)
                    throw failure
                }
            }
        }

    private suspend fun copyContentUris(uris: List<Uri>, stage: File): PreparedNearbyTransfer {
        var batchBytes = 0L
        val files = uris.mapIndexed { index, uri ->
            coroutineContext.ensureActive()
            require(uri.scheme == "content") { "Palaikomos tik Android dokumentų nuorodos" }
            val target = uniqueFile(stage, contentName(uri, index))
            batchBytes = copyContentUri(uri, target, batchBytes)
            target
        }
        return validatedFiles(files, files.map(File::getName), emptyList(), stage)
    }

    /**
     * Keeps seekable Android documents at their provider. Unknown-length streams are the only
     * entries copied into a private stage because HTTP upload admission needs an exact length.
     */
    private suspend fun prepareDirectContentUris(
        uris: List<Uri>,
        onStageCreated: (File) -> Unit,
    ): PreparedNearbyTransfer {
        val paths = ArrayList<String>(uris.size)
        val sourceUris = ArrayList<String?>(uris.size)
        val relativePaths = ArrayList<String>(uris.size)
        val sizes = ArrayList<Long>(uris.size)
        val usedNames = HashSet<String>()
        var totalBytes = 0L
        var stage: File? = null
        try {
            uris.forEachIndexed { index, uri ->
                coroutineContext.ensureActive()
                require(uri.scheme == "content") { "Palaikomos tik Android dokumentų nuorodos" }
                val name = uniqueName(contentName(uri, index), usedNames)
                val knownSize = contentLength(uri)
                if (knownSize != null) {
                    require(knownSize in 0..LanHttpServer.MAX_UPLOAD_BYTES) { "Failas viršija saugyklos ribą" }
                    application.contentResolver.openInputStream(uri)?.use { Unit }
                        ?: throw IllegalArgumentException("Failo srautas nepasiekiamas: $name")
                    totalBytes = Math.addExact(totalBytes, knownSize)
                    require(totalBytes <= MAX_TOTAL_BYTES) { "Siuntimo rinkinys viršija 60 GB ribą" }
                    paths += ""
                    sourceUris += uri.toString()
                    relativePaths += name
                    sizes += knownSize
                } else {
                    val ownedStage = stage ?: newStage().also { created -> stage = created; onStageCreated(created) }
                    val target = uniqueFile(ownedStage, name)
                    totalBytes = copyContentUri(uri, target, totalBytes)
                    paths += target.canonicalPath
                    sourceUris += null
                    relativePaths += target.name
                    sizes += target.length()
                }
            }
            val payloadChars = paths.sumOf(String::length) + sourceUris.filterNotNull().sumOf(String::length) +
                relativePaths.sumOf(String::length)
            require(payloadChars <= MAX_PATH_PAYLOAD_CHARS) { "Siuntimo rinkinio kelių aprašas per didelis" }
            return PreparedNearbyTransfer(
                paths = paths,
                relativePaths = relativePaths.map(::normalizeRelative),
                cleanupRootPath = stage?.canonicalPath,
                fileSizes = sizes,
                totalBytes = totalBytes,
                sourceUris = sourceUris,
            )
        } catch (failure: Throwable) {
            stage?.deleteRecursively()
            throw failure
        }
    }

    private suspend fun copyContentUri(uri: Uri, target: File, batchBytesBefore: Long): Long {
        var batchBytes = batchBytesBefore
        application.contentResolver.openInputStream(uri)?.buffered()?.use { input ->
            target.outputStream().buffered().use { output ->
                val buffer = ByteArray(BUFFER_SIZE)
                var total = 0L
                try {
                    while (true) {
                        coroutineContext.ensureActive()
                        val read = input.read(buffer)
                        if (read < 0) break
                        total = Math.addExact(total, read.toLong())
                        require(total <= LanHttpServer.MAX_UPLOAD_BYTES) { "Failas viršija saugyklos ribą" }
                        batchBytes = Math.addExact(batchBytes, read.toLong())
                        require(batchBytes <= MAX_TOTAL_BYTES) { "Siuntimo rinkinys viršija 60 GB ribą" }
                        output.write(buffer, 0, read)
                    }
                } finally { buffer.fill(0) }
            }
        } ?: throw IllegalArgumentException("Failo srautas nepasiekiamas")
        return batchBytes
    }

    private fun contentLength(uri: Uri): Long? {
        val descriptorSize = runCatching {
            application.contentResolver.openAssetFileDescriptor(uri, "r")?.use { descriptor ->
                descriptor.length.takeIf { it >= 0L }
            }
        }.getOrNull()
        val statSize = runCatching {
            application.contentResolver.openFileDescriptor(uri, "r")?.use { descriptor ->
                descriptor.statSize.takeIf { it >= 0L }
            }
        }.getOrNull()
        var providerSize: Long? = null
        runCatching {
            application.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)
        }.getOrNull()?.use { cursor ->
            if (cursor.moveToFirst()) {
                cursor.getColumnIndex(OpenableColumns.SIZE).takeIf { it >= 0 && !cursor.isNull(it) }
                    ?.let { index -> providerSize = cursor.getLong(index).takeIf { it >= 0L } }
            }
        }
        // A seekable descriptor reflects the actual stream better than a provider's occasionally
        // stale metadata column, especially for large videos replaced in place.
        return descriptorSize ?: statSize ?: providerSize
    }

    suspend fun discard(prepared: PreparedNearbyTransfer) = withContext(Dispatchers.IO) {
        prepared.cleanupRootPath?.let(::safeDeleteStage)
    }

    suspend fun prepareLocalPaths(paths: Collection<String>): Result<PreparedNearbyTransfer> = prepareResult {
            if (reader != null && paths.any(reader::needsAuthorizedRead)) {
                require(paths.size <= MAX_FILES) { "Vienu kartu galima pasirinkti iki $MAX_FILES pradinių elementų" }
                return@prepareResult prepareAuthorizedEntries(paths.distinct().map { reader.transferNode(it).entry })
            }
            val selected = paths.asSequence()
                // Keep the selected filesystem node unresolved until the symbolic-link check.
                // Canonicalizing first would silently turn a selected link into its target.
                .map { File(it).toPath().toAbsolutePath().normalize().toFile() }
                .onEach { require(it.exists()) { "Failas nepasiekiamas: ${it.name}" } }
                .distinctBy(File::getAbsolutePath)
                .sortedBy { it.absolutePath.length }
                .toList()
            require(selected.isNotEmpty()) { "Pasirinkite bent vieną failą ar aplanką" }
            require(selected.size <= MAX_FILES) { "Vienu kartu galima pasirinkti iki $MAX_FILES pradinių elementų" }
            // A large multi-selection must not compare every path to every other path.
            // These are unresolved absolute paths: selected symlinks are still rejected below.
            val selectedDirectories = selected.filter(File::isDirectory).mapTo(hashSetOf()) { it.toPath() }
            val compact = selected.filter { candidate ->
                var parent = candidate.toPath().parent
                var covered = false
                while (parent != null && !covered) {
                    covered = parent in selectedDirectories
                    parent = parent.parent
                }
                !covered
            }
            prepareLocalNodes(compact)
    }

    /** Same bounded batch for raw files, authorized documents and protected sources. */
    private suspend fun prepareAuthorizedEntries(entries: List<FileEntry>): PreparedNearbyTransfer {
        val sourceReader = requireNotNull(reader)
        val paths = ArrayList<String>()
        val uris = ArrayList<String?>()
        val privileged = ArrayList<String?>()
        val relativePaths = ArrayList<String>()
        val sizes = ArrayList<Long>()
        val directories = LinkedHashSet<String>()
        val seen = HashSet<String>()
        val usedNames = HashSet<String>()
        var stage: File? = null
        var total = 0L
        var chars = 0L
        var pendingChars = 0L
        fun ownedStage(): File = stage ?: newStage().also { stage = it }
        data class Pending(val path: String, val relative: String, val depth: Int)
        val pending = ArrayDeque<Pending>()
        fun enqueue(path: String, relative: String, depth: Int) {
            require(pending.size + paths.size + directories.size < MAX_FILES + MAX_DIRECTORIES) { "Siuntimo rinkinio kelių aprašas per didelis" }
            pendingChars += path.length + relative.length
            require(chars + pendingChars <= MAX_PATH_PAYLOAD_CHARS) { "Siuntimo rinkinio kelių aprašas per didelis" }
            pending.add(Pending(path, normalizeRelative(relative), depth))
        }
        fun addFile(path: String, uri: String?, privilegedPath: String?, relative: String, size: Long) {
            require(paths.size < MAX_FILES) { "Siunčiamame rinkinyje daugiau nei $MAX_FILES failų" }
            require(size in 0..LanHttpServer.MAX_UPLOAD_BYTES) { "Failas viršija saugyklos ribą" }
            total = Math.addExact(total, size)
            require(total <= MAX_TOTAL_BYTES) { "Siuntimo rinkinys viršija 60 GB ribą" }
            chars += relative.length + path.length + (uri?.length ?: 0) + (privilegedPath?.length ?: 0)
            require(chars + pendingChars <= MAX_PATH_PAYLOAD_CHARS) { "Siuntimo rinkinio kelių aprašas per didelis" }
            paths += path; uris += uri; privileged += privilegedPath
            relativePaths += normalizeRelative(relative); sizes += size
        }
        try {
            // Depth first: a selected parent must own its complete hierarchy before
            // an overlapping child from another picker page is considered as a root.
            entries.sortedByDescending { it.absolutePath.length }.forEach { entry ->
                coroutineContext.ensureActive()
                if (entry.packageName != null) {
                    val directory = File(ownedStage(), "app-${paths.size}").apply { require(mkdir()) }
                    val file = fileCategories.stageInstalledApp(entry, directory)
                    addFile(file.canonicalPath, null, null, uniqueName(file.name, usedNames), file.length())
                } else enqueue(entry.absolutePath, uniqueName(entry.name, usedNames), 0)
            }
            while (pending.isNotEmpty()) {
                coroutineContext.ensureActive()
                val current = pending.removeLast()
                pendingChars -= current.path.length + current.relative.length
                require(current.depth <= MAX_DEPTH) { "Siunčiamo aplanko gylio riba viršyta" }
                val node = sourceReader.transferNode(current.path)
                if (!seen.add(node.entry.absolutePath)) continue
                if (node.entry.isDirectory) {
                    require(directories.size < MAX_DIRECTORIES) { "Siunčiamame rinkinyje per daug aplankų" }
                    directories += current.relative
                    chars += current.relative.length
                    require(chars + pendingChars <= MAX_PATH_PAYLOAD_CHARS) { "Siuntimo rinkinio kelių aprašas per didelis" }
                    sourceReader.children(node).forEach { child ->
                        enqueue(child.entry.absolutePath, "${current.relative}/${child.entry.name}", current.depth + 1)
                    }
                } else if (node.uri != null) {
                    val uri = node.uri.toUri()
                    val size = contentLength(uri)
                    if (size == null) {
                        val file = uniqueFile(ownedStage(), node.entry.name)
                        copyContentUri(uri, file, total)
                        addFile(file.canonicalPath, null, null, current.relative, file.length())
                    } else {
                        application.contentResolver.openInputStream(uri)?.use { Unit }
                            ?: throw IllegalArgumentException("Failo srautas nepasiekiamas")
                        addFile("", node.uri, null, current.relative, size)
                    }
                } else if (node.privilegedPath != null) {
                    addFile("", null, node.privilegedPath, current.relative, node.entry.sizeBytes)
                } else {
                    addFile(node.entry.absolutePath, null, null, current.relative, node.entry.sizeBytes)
                }
            }
            require(paths.isNotEmpty() || directories.isNotEmpty()) { "Pasirinkite bent vieną failą ar aplanką" }
            NearbyTransferMemory.requireAvailable(paths.size, chars.toInt())
            return PreparedNearbyTransfer(paths, relativePaths, directories.toList(), stage?.canonicalPath, sizes, total, uris, privileged)
        } catch (failure: Throwable) {
            stage?.let { safeDeleteStage(it.path) }
            throw failure
        }
    }

    private suspend fun prepareLocalNodes(roots: List<File>): PreparedNearbyTransfer {
        val files = ArrayList<File>()
        val relativePaths = ArrayList<String>()
        val directories = LinkedHashSet<String>()
        var pathCharacters = 0L
        val pending = ArrayDeque<Triple<File, String, Int>>()
        var pendingPathCharacters = roots.sumOf { it.absolutePath.length.toLong() + it.name.length }
        require(pendingPathCharacters <= MAX_PATH_PAYLOAD_CHARS) { "Siuntimo rinkinio kelių aprašas per didelis" }
        roots.asReversed().forEach { root -> pending.add(Triple(root, root.name, 0)) }
        while (pending.isNotEmpty()) {
            coroutineContext.ensureActive()
            val (node, relative, depth) = pending.removeLast()
            pendingPathCharacters -= node.absolutePath.length + relative.length
            require(depth <= MAX_DEPTH) { "Siunčiamo aplanko gylio riba viršyta" }
            pathCharacters += relative.length + if (node.isDirectory) 0 else node.absolutePath.length
            require(pathCharacters <= MAX_PATH_PAYLOAD_CHARS) { "Siuntimo rinkinio kelių aprašas per didelis" }
            require(!Files.isSymbolicLink(node.toPath())) { "Simbolinės nuorodos telefonu nesiunčiamos" }
            if (node.isDirectory) {
                require(node.canRead()) { "Aplankas nepasiekiamas: ${node.name}" }
                directories += normalizeRelative(relative)
                require(directories.size <= MAX_DIRECTORIES) { "Siunčiamame rinkinyje per daug aplankų" }
                val children = ArrayList<File>()
                Files.newDirectoryStream(node.toPath()).use { stream ->
                    for (child in stream) {
                        coroutineContext.ensureActive()
                        require(children.size + pending.size + files.size + directories.size < MAX_FILES + MAX_DIRECTORIES) {
                            "Siuntimo rinkinio kelių aprašas per didelis"
                        }
                        val childFile = child.toFile()
                        pendingPathCharacters += childFile.absolutePath.length + relative.length + 1 + childFile.name.length
                        require(pathCharacters + pendingPathCharacters <= MAX_PATH_PAYLOAD_CHARS) { "Siuntimo rinkinio kelių aprašas per didelis" }
                        children += childFile
                    }
                }
                children.sortBy(File::getName)
                children.asReversed().forEach { child ->
                    require(FileSystemRules.isContained(node, child)) { "Aplanko elementas išeina už pasirinkto aplanko" }
                    pending.add(Triple(child, "$relative/${child.name}", depth + 1))
                }
            } else {
                require(node.isFile) { "Nepalaikomas elementas: ${node.name}" }
                files += node
                relativePaths += normalizeRelative(relative)
                require(files.size <= MAX_FILES) { "Siunčiamame rinkinyje daugiau nei $MAX_FILES failų" }
            }
        }
        require(files.isNotEmpty() || directories.isNotEmpty()) {
            "Pasirinktame rinkinyje nėra siunčiamų failų ar aplankų"
        }
        return validatedFiles(files, relativePaths, directories.toList(), cleanupRoot = null)
    }

    private fun validatedFiles(
        files: List<File>,
        relativePaths: List<String>,
        directories: List<String>,
        cleanupRoot: File?,
    ): PreparedNearbyTransfer {
        require(files.size == relativePaths.size) { "Siuntimo rinkinio keliai nesutampa" }
        require(files.size <= MAX_FILES && (files.isNotEmpty() || directories.isNotEmpty())) {
            "Netinkamas siunčiamų elementų skaičius"
        }
        var total = 0L
        val canonical = files.map { file ->
            val source = file.canonicalFile
            require(source.isFile && source.canRead()) { "Failas nepasiekiamas: ${file.name}" }
            require(source.length() in 0..LanHttpServer.MAX_UPLOAD_BYTES) { "Failas viršija saugyklos ribą" }
            total = Math.addExact(total, source.length())
            require(total <= MAX_TOTAL_BYTES) { "Siuntimo rinkinys viršija 60 GB ribą" }
            source.absolutePath
        }
        val normalizedRelative = relativePaths.map(::normalizeRelative)
        val normalizedDirectories = directories.map(::normalizeRelative).distinct()
        val payloadChars = canonical.sumOf(String::length) + normalizedRelative.sumOf(String::length) +
            normalizedDirectories.sumOf(String::length)
        require(payloadChars <= MAX_PATH_PAYLOAD_CHARS) { "Siuntimo rinkinio kelių aprašas per didelis" }
        NearbyTransferMemory.requireAvailable(files.size, payloadChars)
        return PreparedNearbyTransfer(
            paths = canonical,
            relativePaths = normalizedRelative,
            directories = normalizedDirectories,
            cleanupRootPath = cleanupRoot?.canonicalPath,
            fileSizes = files.map { it.length() },
            sourceUris = List(files.size) { null },
        )
    }

    private fun normalizeRelative(value: String): String {
        val parts = value.replace('\\', '/').split('/').filter(String::isNotBlank)
        require(parts.isNotEmpty() && parts.size <= MAX_DEPTH + 1) { "Netinkamas santykinis siuntimo kelias" }
        return parts.joinToString("/") { FileSystemRules.validateFileName(it).getOrThrow() }
    }

    private fun newStage(): File = application.operationCopies.createStage(CopyArea.SEND)

    private fun safeDeleteStage(path: String) {
        if (!NearbyStagingCleanup.delete(stagingRoot, path)) {
            android.util.Log.w("NearbyTransfer", "nearby_stage_cleanup_failed")
        }
    }

    private fun contentName(uri: Uri, index: Int): String {
        var displayName: String? = null
        runCatching {
            application.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
        }.getOrNull()?.use { cursor ->
            if (cursor.moveToFirst()) {
                cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME).takeIf { it >= 0 && !cursor.isNull(it) }
                    ?.let { displayName = cursor.getString(it) }
            }
        }
        val cleaned = displayName.orEmpty()
            .replace(Regex("[\\p{Cc}\\p{Cf}/\\\\]"), "_")
            .trim()
            .take(200)
        return cleaned.ifBlank { "file-${index + 1}" }
    }

    private fun uniqueFile(parent: File, name: String): File {
        val stem = name.substringBeforeLast('.', name)
        val extension = name.substringAfterLast('.', "").takeIf { it.isNotEmpty() }?.let { ".$it" }.orEmpty()
        var candidate = File(parent, name)
        var suffix = 1
        while (candidate.exists()) {
            candidate = File(parent, "$stem ($suffix)$extension")
            suffix += 1
        }
        return candidate
    }

    private fun uniqueName(name: String, used: MutableSet<String>): String {
        val stem = name.substringBeforeLast('.', name)
        val extension = name.substringAfterLast('.', "").takeIf(String::isNotEmpty)?.let { ".$it" }.orEmpty()
        var candidate = name
        var suffix = 1
        while (!used.add(candidate.lowercase(java.util.Locale.ROOT))) {
            candidate = "$stem ($suffix)$extension"
            suffix += 1
        }
        return candidate
    }
}
