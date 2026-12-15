package com.affilemanager.app.cleanup

import com.affilemanager.app.core.FileSystemRules
import com.affilemanager.app.model.FileEntry
import com.affilemanager.app.search.FileSearchEngine
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class TemporaryFilesTest {
    @get:Rule val folder = TemporaryFolder()
    private val now = 1_800_000_000_000L
    private val cutoff = now - TemporaryFiles.MIN_AGE_MS
    private val root get() = folder.root.canonicalFile

    private fun fixture(path: String, changed: Long = cutoff, size: Int = 1): File =
        File(root, path).apply {
            parentFile!!.mkdirs()
            writeBytes(ByteArray(size) { 42 })
            check(setLastModified(changed))
        }

    private fun entry(f: File) = FileEntry(f.absolutePath, f.name, FileSystemRules.detectKind(f), f.length(),
        f.lastModified(), f.isHidden, true, true)
    private fun inspect(f: File) = TemporaryFiles.inspect(entry(f), listOf(root.toPath()), now)

    @Test fun onlyKnownArtifactsInEligibleLocationsAndAtLeastSevenDaysOld() {
        mapOf("Download/video.MP4.crdownload" to TemporaryFileKind.INCOMPLETE_DOWNLOAD,
            "Downloads/sub/linux.iso.part" to TemporaryFileKind.INCOMPLETE_DOWNLOAD,
            "Download/linux.partial" to TemporaryFileKind.INCOMPLETE_DOWNLOAD,
            "Download/transfer.opdownload" to TemporaryFileKind.INCOMPLETE_DOWNLOAD,
            "Temp/editor.TMP" to TemporaryFileKind.TEMPORARY, "Download/export.temp" to TemporaryFileKind.TEMPORARY,
            "Pictures/Sub/.DS_Store" to TemporaryFileKind.DESKTOP_METADATA,
            "Music/Thumbs.db" to TemporaryFileKind.DESKTOP_METADATA,
            "DCIM/.thumbnails/.thumbdata3--1967290299" to TemporaryFileKind.THUMBNAIL_CACHE,
            "Pictures/.thumbnails/.thumbdata4-123" to TemporaryFileKind.THUMBNAIL_CACHE
        ).forEach { (name, reason) -> assertEquals(name, reason, inspect(fixture(name))?.kind) }
        listOf("Download/report.pdf", "Download/project.log", "Download/note.bak", "Download/.nomedia",
            "Download/video.tmp.jpg", "Documents/editor.tmp", "Documents/archive.part", "project/Download/a.part",
            "Download/Android/data/a.tmp", "Android/data/app/Thumbs.db", "Android/obb/.DS_Store",
            "Download/.git/Thumbs.db", "Download/Backups/copy.tmp", "Download/Trash/old.tmp",
            "Download/.af-incoming.part", "Pictures/.thumbnails/my-photo.jpg", "DCIM/.thumbdata4-123",
            "Pictures/.thumbnails/.thumbdata4-photo", "Download/desktop.ini", "Thumbs.db.txt"
        ).forEach { assertNull(it, inspect(fixture(it))) }
        assertNull(inspect(fixture("Download/too-recent.part", cutoff + 1)))
        assertNull(inspect(fixture("Download/future.tmp", now + TemporaryFiles.MIN_AGE_MS)))
        assertNull(inspect(fixture("Download/unknown.tmp", 0)))
        assertNull(inspect(File(root, "Download/folder.tmp").apply { check(mkdir()) }))
    }

    @Test fun changingAReviewedFileOrReplacingItWithADirectoryInvalidatesTheReceipt() {
        val source = fixture("Download/report.tmp")
        val reviewed = inspect(source)!!
        reviewed.requireUnchanged(source, now)
        assertThrows(IllegalArgumentException::class.java) { reviewed.requireUnchanged(fixture("Download/other.tmp"), now) }
        source.writeText("working again")
        assertThrows(IllegalArgumentException::class.java) { reviewed.requireUnchanged(source, now) }
        val renamed = File(source.parentFile, "saved.tmp")
        check(source.renameTo(renamed))
        check(source.mkdir())
        assertThrows(IllegalArgumentException::class.java) { reviewed.requireUnchanged(source, now) }
        assertEquals("working again", renamed.readText())
    }

    @Test fun scopedScanUsesVolumeBoundariesNotCoincidentalFolderNames() = runBlocking {
        val yes = fixture("Download/sub/report.tmp")
        fixture("project/Download/other.tmp")
        val engine = FileSearchEngine(::entry)
        val volumes = listOf(root.absolutePath)
        assertEquals(listOf(yes.absolutePath), engine.analyze(listOf(yes.parent!!), now, volumes)
            .temporaryFiles.map { it.entry.absolutePath })
        assertTrue(engine.analyze(listOf(File(root, "project").absolutePath), now, volumes).temporaryFiles.isEmpty())
        assertTrue(engine.analyze(listOf(root.absolutePath), now, emptyList()).temporaryFiles.isEmpty())
    }

    @Test fun boundedResultsKeepLargestAndFlagTruncationWithoutTreatingDuplicatesAsJunk() = runBlocking {
        val total = TemporaryFiles.MAX_RESULTS + 3
        repeat(total) { fixture("Download/${it.toString().padStart(3, '0')}.tmp", size = it + 1) }
        val engine = FileSearchEngine(::entry)
        val paths = listOf(root.absolutePath)
        val result = engine.analyze(paths, now, paths)
        assertEquals(total, result.scannedFiles)
        assertEquals(TemporaryFiles.MAX_RESULTS, result.temporaryFiles.size)
        assertTrue(result.temporaryFilesTruncated)
        assertFalse(result.truncated)
        assertEquals(total.toLong(), result.temporaryFiles.first().entry.sizeBytes)
        assertEquals(4L, result.temporaryFiles.last().entry.sizeBytes)
    }
}
