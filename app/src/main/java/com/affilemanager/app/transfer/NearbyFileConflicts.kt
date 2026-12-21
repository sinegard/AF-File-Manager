package com.affilemanager.app.transfer

import com.affilemanager.app.core.FileSystemRules
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.nio.file.FileAlreadyExistsException
import java.io.File
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING
import java.nio.file.attribute.BasicFileAttributes
import java.security.MessageDigest
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.CancellationException
import java.util.concurrent.TimeUnit

internal const val NEARBY_DECISION_MILLIS = 4 * 60_000L

/** Only the local, unlocked receiver can answer. No paths or decisions on the wire. */
class NearbyFileConflicts internal constructor(
    private val waitNanos: Long = TimeUnit.MILLISECONDS.toNanos(NEARBY_DECISION_MILLIS),
) {
    private val waiting = ArrayDeque<NearbyFilePrompt>()
    private val active = MutableStateFlow<NearbyFilePrompt?>(null)
    internal val current = active.asStateFlow()
    private var closed = false

    @Synchronized internal fun close() {
        closed = true
        waiting.clear()
        active.value = null
    }

    internal fun deadline() = System.nanoTime() + waitNanos

    // Serialize competing publications of the same name, never the UI wait.
    private val slots = Array(32) { Any() }
    internal fun slot(name: String): Any = slots[name.lowercase().hashCode() and 31]

    internal fun ask(prompt: NearbyFilePrompt, deadline: Long, checkpoint: () -> Unit): NearbyFileChoice {
        synchronized(this) {
            if (closed) throw NearbySaveSkipped()
            check(waiting.size < 5) // One per admitted upload at most.
            waiting.addLast(prompt)
            active.value = waiting.first()
        }
        try {
            while (true) {
                checkpoint()
                if (synchronized(this) { closed }) throw NearbySaveSkipped()
                val remaining = deadline - System.nanoTime()
                if (remaining <= 0) throw NearbySaveSkipped()
                val answer = prompt.poll(minOf(remaining, TimeUnit.MILLISECONDS.toNanos(200))) ?: continue
                checkpoint()
                if (answer == NearbyFileChoice.Skip) throw NearbySaveSkipped()
                return answer
            }
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
            throw NearbySaveSkipped()
        } finally {
            synchronized(this) {
                waiting.remove(prompt)
                active.value = waiting.firstOrNull()
            }
        }
    }
}

internal class NearbySaveSkipped : CancellationException("Siuntimas atšauktas")

internal sealed interface NearbyFileChoice {
    data class Rename(val name: String) : NearbyFileChoice
    data object Overwrite : NearbyFileChoice
    data object Skip : NearbyFileChoice
}

internal class NearbyFilePrompt(
    val sender: String?, val folder: String, val name: String, val incomingSize: Long,
    val existingSize: Long?, val canReplace: Boolean, val suggestedName: String,
) {
    private val answer = ArrayBlockingQueue<NearbyFileChoice>(1)
    private var answered = false

    @Synchronized fun decide(choice: NearbyFileChoice): Boolean {
        if (answered) return false
        when (choice) {
            is NearbyFileChoice.Rename -> if (!validRename(choice.name)) return false
            NearbyFileChoice.Overwrite -> if (!canReplace) return false
            NearbyFileChoice.Skip -> Unit
        }
        answered = true
        return answer.offer(choice)
    }

    fun validRename(value: String): Boolean =
        value != name && value.toByteArray().size <= 255 && safeDisplayName(value) &&
            FileSystemRules.validateFileName(value).getOrNull() == value

    fun poll(nanos: Long): NearbyFileChoice? = answer.poll(nanos, TimeUnit.NANOSECONDS)

    companion object {
        fun safeDisplayName(value: String): Boolean = !value.startsWith(".af-", ignoreCase = true) &&
            value.none { it.isISOControl() || it in '\u202A'..'\u202E' || it in '\u2066'..'\u2069' }
    }
}

internal data class NearbyExistingFile(val identity: Any, val size: Long, val hash: String?)

internal fun suggestReceivedName(name: String, used: (String) -> Boolean): String {
    val dot = name.lastIndexOf('.').takeIf { it > 0 } ?: name.length
    val extension = name.substring(dot).takeIf { it.length <= 32 }.orEmpty()
    val stem = name.take(dot).takeIf { NearbyFilePrompt.safeDisplayName(it) } ?: "AF"
    for (index in 1..10_000) {
        val tail = " ($index)$extension"
        var prefix = stem.take(240 - tail.length)
        while (prefix.isNotEmpty() && (prefix.last().isHighSurrogate() || (prefix + tail).toByteArray().size > 255)) {
            prefix = prefix.dropLast(1)
        }
        val candidate = prefix + tail
        if (!used(candidate)) return candidate
    }
    return ""
}

/** The staged bytes stay owned by the upload worker while the receiver decides. */
class NearbySaveRequest internal constructor(
    private val conflicts: NearbyFileConflicts,
    private val sender: String?,
    private val size: Long,
    private val checkpoint: () -> Unit,
) {
    internal fun <T> publish(
        original: String,
        folder: String,
        inspect: (String) -> NearbyExistingFile?,
        suggestion: (String) -> String,
        install: (String, NearbyExistingFile?) -> T,
    ): T {
        var name = original
        var replace: NearbyExistingFile? = null
        var deadline: Long? = null
        repeat(32) {
            checkpoint()
            try {
                return synchronized(conflicts.slot(name)) {
                    checkpoint()
                    install(name, replace)
                }
            } catch (_: FileAlreadyExistsException) {
                // A provider can also change the requested name without an identifiable
                // existing file. Never offer overwrite based only on the exception.
                val existing = inspect(name)
                val prompt = NearbyFilePrompt(sender, folder, name, size, existing?.size,
                    existing?.hash != null && NearbyFilePrompt.safeDisplayName(name), suggestion(name))
                val limit = deadline ?: conflicts.deadline().also { deadline = it }
                when (val choice = conflicts.ask(prompt, limit, checkpoint)) {
                    is NearbyFileChoice.Rename -> { name = choice.name; replace = null }
                    NearbyFileChoice.Overwrite -> replace = requireNotNull(existing)
                    NearbyFileChoice.Skip -> throw NearbySaveSkipped()
                }
            }
        }
        throw FileAlreadyExistsException(original)
    }

    internal fun publishLocal(
        destination: LanReceiveDirectory.Local, stage: File, original: String, create: (File) -> Unit,
    ): File {
        val directory = destination.directory
        fun attrs(file: File) = Files.readAttributes(file.toPath(), BasicFileAttributes::class.java, NOFOLLOW_LINKS)
        val parentKey = attrs(directory).fileKey()
        val source = attrs(stage)
        fun checkStage() {
            checkpoint()
            FileSystemRules.containedNonSymbolicPath(destination.root, directory)
            val now = attrs(stage)
            check(attrs(directory).fileKey() == parentKey && now.isRegularFile && now.fileKey() == source.fileKey() &&
                now.size() == size && now.lastModifiedTime() == source.lastModifiedTime())
        }
        fun inspect(name: String): NearbyExistingFile? {
            checkStage()
            val file = File(directory, name)
            if (!Files.exists(file.toPath(), NOFOLLOW_LINKS)) return null
            val before = attrs(file)
            val key = before.fileKey()
            val id = (key ?: before.creationTime()) to before.lastModifiedTime()
            val hash = if (!before.isRegularFile || Files.isSameFile(file.toPath(), stage.toPath())) null else try {
                val digest = MessageDigest.getInstance("SHA-256")
                Files.newInputStream(file.toPath(), NOFOLLOW_LINKS).use { input ->
                    val buffer = ByteArray(128 * 1024)
                    var remaining = before.size()
                    while (remaining > 0) {
                        checkpoint()
                        val read = input.read(buffer, 0, minOf(remaining, buffer.size.toLong()).toInt())
                        if (read <= 0) break
                        digest.update(buffer, 0, read)
                        remaining -= read
                    }
                    val after = attrs(file)
                    if (remaining != 0L || after.fileKey() != key || after.creationTime() != before.creationTime() || after.size() != before.size() ||
                        after.lastModifiedTime() != before.lastModifiedTime()) null
                    else digest.digest().joinToString("") { "%02x".format(it) }
                }
            } catch (_: java.io.IOException) { null }
            return NearbyExistingFile(id, before.size(), hash)
        }
        var retriedRejectedName = false
        return publish(original, directory.path, ::inspect,
            { suggestReceivedName(it) { candidate -> Files.exists(File(directory, candidate).toPath(), NOFOLLOW_LINKS) } }) { name, replace ->
            checkStage()
            val target = File(directory, name)
            if (replace == null) {
                if (Files.exists(target.toPath(), NOFOLLOW_LINKS)) throw FileAlreadyExistsException(name)
                try {
                    create(target)
                } catch (failure: java.nio.file.FileSystemException) {
                    // Some shared-storage providers reject a particular media name even
                    // with write access to its directory. Keep the upload for one more
                    // explicit choice, but never retry an ambiguous/partial publication.
                    if (failure is FileAlreadyExistsException || name == original || retriedRejectedName ||
                        TransferFailure.classify(failure, TransferPhase.COMMIT) != TransferFailure.PERMISSION ||
                        !directory.canWrite() || !Files.notExists(target.toPath(), NOFOLLOW_LINKS)) throw failure
                    checkStage()
                    retriedRejectedName = true
                    throw FileAlreadyExistsException(name).apply {
                        initCause(failure)
                    }
                }
            } else {
                if (replace != inspect(name)) throw FileAlreadyExistsException(name)
                checkStage()
                // Same directory. If atomic replacement is unavailable, never delete the original.
                Files.move(stage.toPath(), target.toPath(), ATOMIC_MOVE, REPLACE_EXISTING)
            }
            target
        }
    }
}
