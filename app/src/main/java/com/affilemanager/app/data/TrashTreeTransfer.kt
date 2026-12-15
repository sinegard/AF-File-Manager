package com.affilemanager.app.data

import com.affilemanager.app.operations.OperationContext
import java.io.File
import java.io.OutputStream
import java.nio.channels.Channels
import java.nio.channels.FileChannel
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.StandardOpenOption.CREATE_NEW
import java.nio.file.StandardOpenOption.WRITE
import java.nio.file.attribute.BasicFileAttributes
import java.security.MessageDigest

/** Cross-volume move. Only copied, still identical entries may be unlinked.
 * A directory is removed with a single empty-directory delete, never a new traversal. */
internal class TrashTreeTransfer(
    private val operation: OperationContext,
    private val maxEntries: Int,
    private val maxBytes: Long,
) {
    private data class Copied(
        val file: File,
        val identity: Any?,
        val size: Long,
        val time: Long,
        val digest: ByteArray?,
    )

    private val buffer = ByteArray(128 * 1024)
    private val copied = ArrayList<Copied>()
    private var bytes = 0L
    private var count = 0

    private fun attributes(file: File): BasicFileAttributes {
        check(file.absoluteFile == file.canonicalFile) { "Simbolinė nuoroda nepalaikoma" }
        return Files.readAttributes(file.toPath(), BasicFileAttributes::class.java, NOFOLLOW_LINKS).also {
            check(it.isRegularFile || it.isDirectory) { "Simbolinė nuoroda nepalaikoma" }
        }
    }

    private suspend fun digest(source: File, length: Long, output: OutputStream? = null): ByteArray {
        var remaining = length
        val hash = MessageDigest.getInstance("SHA-256")
        Files.newInputStream(source.toPath(), NOFOLLOW_LINKS).use { input ->
            while (remaining > 0) {
                operation.checkpoint()
                val n = input.read(buffer, 0, minOf(remaining, buffer.size.toLong()).toInt())
                check(n > 0) { "Šiukšlinės kopija nepatikrinta" }
                output?.write(buffer, 0, n)
                hash.update(buffer, 0, n)
                remaining -= n
            }
            check(input.read() == -1) { "Šiukšlinės kopija nepatikrinta" }
        }
        return hash.digest()
    }

    suspend fun copy(source: File, target: File) {
        require(!Files.isSymbolicLink(source.toPath()) && !Files.isSymbolicLink(target.toPath()))
        val from = source.canonicalFile
        val to = target.canonicalFile
        require(!to.toPath().startsWith(from.toPath())) { "Netinkamas šiukšlinės kelias" }
        copyNode(from, to, 0)
        check(count == maxEntries && bytes == maxBytes) { "Šiukšlinės kopija nepatikrinta" }
    }

    private suspend fun copyNode(source: File, target: File, depth: Int) {
        operation.checkpoint()
        require(++count <= maxEntries && depth <= 64) { "Per daug elementų" }
        val attr = attributes(source)
        val time = attr.lastModifiedTime().toMillis()
        val hash = if (attr.isDirectory) {
            Files.createDirectory(target.toPath())
            Files.newDirectoryStream(source.toPath()).use { children ->
                for (child in children) copyNode(child.toFile(), File(target, child.fileName.toString()), depth + 1)
            }
            null
        } else {
            bytes = Math.addExact(bytes, attr.size())
            check(bytes <= maxBytes) { "Šiukšlinės kopija nepatikrinta" }
            val hash = FileChannel.open(target.toPath(), CREATE_NEW, WRITE, NOFOLLOW_LINKS).use { channel ->
                digest(source, attr.size(), Channels.newOutputStream(channel)).also { channel.force(true) }
            }
            check(hash.contentEquals(digest(target, attr.size()))) { "Šiukšlinės kopija nepatikrinta" }
            hash
        }
        target.setLastModified(time)
        copied += Copied(source, attr.fileKey(), attr.size(), time, hash)
    }

    suspend fun removeCopied(published: File) {
        val source = copied.last().file.toPath()
        val destination = published.absoluteFile.toPath()
        require(destination != source)
        for (entry in copied) {
            operation.checkpoint()
            val saved = destination.resolve(source.relativize(entry.file.toPath())).toFile()
            val savedAttributes = attributes(saved)
            check(if (entry.digest == null) savedAttributes.isDirectory else
                savedAttributes.isRegularFile && savedAttributes.size() == entry.size &&
                    entry.digest.contentEquals(digest(saved, entry.size))) { "Šiukšlinės kopija nepatikrinta" }
            val attr = attributes(entry.file)
            val same = if (entry.digest == null) attr.isDirectory else
                attr.isRegularFile && attr.size() == entry.size && attr.lastModifiedTime().toMillis() == entry.time &&
                    entry.digest.contentEquals(digest(entry.file, entry.size))
            check(same && attr.fileKey() == entry.identity && attributes(entry.file).fileKey() == entry.identity &&
                savedAttributes.fileKey() == attributes(saved).fileKey()) {
                "Šaltinis pasikeitė"
            }
            Files.delete(entry.file.toPath())
        }
    }
}
