package com.affilemanager.app.cleanup

import com.affilemanager.app.media.editing.MediaExportFormat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.UUID

class PrivateOperationCopiesTest {
    @get:Rule val temp = TemporaryFolder()
    private val cache by lazy { temp.newFolder("cache") }

    @Test fun previousGenerationOnlyAndNeverTheDeliveredOrUserCopy() {
        val past = PrivateOperationCopies(cache, true)
        val now = PrivateOperationCopies(cache, true)
        fun create(c: PrivateOperationCopies) = CopyArea.entries.map {
            if (it == CopyArea.MEDIA_EXPORT) c.createMediaExport(MediaExportFormat.WAV).apply { writeText("export") }
            else c.createStage(it).resolve("payload").apply { writeText("stage") }
        }
        val old = create(past)
        val live = create(now)
        live.forEach { assertTrue(it.setLastModified(1_000L)) }
        val keep = listOf("edit-sessions/draft", "shares/received", "af-thumbnails-v1/preview",
            "af-plan-execution/paused.part", "Downloads/notes.tmp", "media-exports/af-export-personal.wav",
            "media-exports/unrelated.txt", "nearby-send-staging/unknown/data").map {
            cache.resolve(it).apply { parentFile!!.mkdirs(); writeText("keep") }
        }
        assertTrue(now.ownsCurrentExport(live[CopyArea.MEDIA_EXPORT.ordinal]))
        assertFalse(now.ownsCurrentExport(old[CopyArea.MEDIA_EXPORT.ordinal]))
        assertEquals(0, now.sweepStages().errors)
        assertEquals(0, now.sweepMedia().errors)
        assertTrue(old.none(File::exists))
        assertTrue(live.all(File::isFile))
        assertTrue(keep.all { it.readText() == "keep" })
        assertEquals(0, now.sweepStages().removed + now.sweepMedia().removed)
    }

    @Test fun exactLegacyLocationTypeAndNameAreAllRequired() {
        val copies = PrivateOperationCopies(cache, true)
        val id = UUID.randomUUID()
        val dirs = listOf("nearby-send-staging/$id", "archive-share-$id", "installed-share-$id",
            "installed-app-export-1234", "media-work/af-mediajob-$id")
        val stale = dirs.map { cache.resolve(it).apply { mkdirs(); resolve("copy").writeText("copy") } } +
            cache.resolve("media-exports/af-export-1234.gif").apply { parentFile!!.mkdir(); writeText("copy") }
        val safe = listOf("archive-share-not-a-uuid", "af-share-preparation/archive-share-$id",
            "shares/archive-share-$id", "media-exports/af-export-1234.txt", "installed-app-export-not-a-number",
            "nearby-send-staging/${UUID.randomUUID()}", "media-work/af-mediajob-${UUID.randomUUID()}").map {
            cache.resolve(it).apply { parentFile!!.mkdirs(); writeText("keep") }
        }
        val wrongType = cache.resolve("media-exports/af-export-345.mp4").apply { mkdir(); resolve("keep").writeText("keep") }
        copies.sweepStages(); copies.sweepMedia()
        assertTrue(stale.none(File::exists)); assertTrue(safe.all { it.readText() == "keep" })
        assertEquals("keep", wrongType.resolve("keep").readText())
    }

    @Test fun aSecondaryOrUnidentifiedProcessCannotCleanOrLoseItsJobs() {
        val primary = PrivateOperationCopies(cache, true)
        val secondary = PrivateOperationCopies(cache, false)
        val live = primary.createStage(CopyArea.SEND)
        val other = secondary.createStage(CopyArea.SEND)
        val handoff = secondary.createMediaExport(MediaExportFormat.MP4)
        assertEquals(0, secondary.sweepStages().removed + secondary.sweepMedia().removed)
        primary.sweepStages(); primary.sweepMedia()
        assertTrue(live.isDirectory && other.isDirectory && handoff.isFile)
        assertTrue(secondary.ownsCurrentExport(handoff)); assertFalse(primary.ownsCurrentExport(handoff))
    }

    @Test fun boundedPassMakesProgressWithoutTouchingCurrentStages() {
        val old = PrivateOperationCopies(cache, true).createStage(CopyArea.SEND)
        repeat(24) { old.resolve("$it").writeText("copy") }
        val now = PrivateOperationCopies(cache, true)
        val keep = now.createStage(CopyArea.SEND)
        val first = now.sweepStages(5)
        assertTrue(first.deferred && first.removed in 1..5 && first.errors == 0)
        assertTrue(old.exists())
        repeat(12) { assertEquals(0, now.sweepStages(5).errors) }
        assertFalse(old.exists()); assertTrue(keep.exists())
    }

    @Test fun unexpectedMediaWorkspaceIsLeftIntact() {
        val past = PrivateOperationCopies(cache, true)
        val ws = past.createStage(CopyArea.MEDIA_WORK)
        val first = ws.resolve("normal").apply { writeText("keep too") }
        val unexpected = ws.resolve("nested").apply { mkdir() }.resolve("file").apply { writeText("keep") }
        val result = PrivateOperationCopies(cache, true).sweepMedia()
        assertEquals(1, result.errors); assertEquals(0, result.removed)
        assertEquals("keep too", first.readText()); assertEquals("keep", unexpected.readText())
    }

    @Test fun successfulFailedAndCancelledSharePreparationRemoveTheirOwnStage() = runBlocking {
        val now = PrivateOperationCopies(cache, true)
        val staged = mutableListOf<File>()
        for (outcome in 0..2) {
            val result = runCatching { now.withStage(CopyArea.ARCHIVE_SHARE) {
                staged.add(it); it.resolve("copy").writeText("fixture")
                if (outcome == 1) error("test") else if (outcome == 2) throw CancellationException("test")
            } }
            assertEquals(outcome == 0, result.isSuccess)
            assertFalse(staged.last().exists())
        }
    }
}
