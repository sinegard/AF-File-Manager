package com.affilemanager.app.cleanup

import android.net.Uri
import android.os.Environment
import android.provider.DocumentsContract
import android.system.Os
import androidx.core.content.FileProvider
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import com.affilemanager.app.AFFileManagerApplication
import com.affilemanager.app.editing.EditOrigin
import com.affilemanager.app.media.editing.*
import com.affilemanager.app.model.EntryKind
import com.affilemanager.app.model.FileEntry
import com.affilemanager.app.operations.OperationContext
import com.affilemanager.app.provider.AfDocumentIdRules
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.util.UUID

class PrivateCopiesAndroidTest {
    private val app get() = ApplicationProvider.getApplicationContext<AFFileManagerApplication>()

    @Test fun installedApkExportKeepsItsSavedDestinationAndDropsOnlyTheWorkingCopy() = runBlocking<Unit> {
        val af = app
        val destination = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
            "af-apk-test-${UUID.randomUUID()}").apply { check(parentFile!!.isDirectory || parentFile!!.mkdirs()); check(mkdir()) }
        val packageName = InstrumentationRegistry.getInstrumentation().context.packageName
        @Suppress("DEPRECATION")
        val apk = File(af.packageManager.getApplicationInfo(packageName, 0).sourceDir)
        val entry = FileEntry(apk.path, "AF fixture", EntryKind.APK, apk.length(), apk.lastModified(),
            false, true, false, packageName = packageName)
        val id = AfDocumentIdRules.encode("primary", AfDocumentIdRules.relative(Environment.getExternalStorageDirectory(), destination))
        val uri = DocumentsContract.buildTreeDocumentUri("${af.packageName}.documents", id)
        val stages = File(af.cacheDir, CopyArea.APK_EXPORT.directory)
        val before = stages.list().orEmpty().toSet()
        fun hash(file: File): List<Byte> {
            val md = java.security.MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input ->
                val chunk = ByteArray(64 * 1024)
                while (true) { val count = input.read(chunk); if (count < 0) break; md.update(chunk, 0, count) }
            }
            return md.digest().toList()
        }
        try {
            val original = hash(apk)
            val result = af.graph.fileCategories.exportInstalledApps(listOf(entry), uri.toString(), af.graph.safFiles, OperationContext.background())
            assertEquals(1, result.exportedApps); assertEquals(0, result.failedApps)
            val output = destination.listFiles()!!.single()
            assertEquals(before, stages.list().orEmpty().toSet())
            af.operationCopies.sweepStages()
            assertEquals(original, hash(output)); assertEquals(original, hash(apk))
        } finally { destination.deleteRecursively() }
    }

    @Test fun preparedSendAndMediaHandoffSurviveMaintenanceAlongsideTheDraft() = runBlocking<Unit> {
        val af = app
        val fixture = File(java.io.File(af.filesDir, "visual-crops").apply { mkdirs() }, "scratch-test-${UUID.randomUUID()}").apply { check(mkdir()) }
        val source = fixture.resolve("original.wav").also { MediaTestFixtures.wav(it, 1200) }
        val text = fixture.resolve("document.txt").apply { writeText("saved original") }
        val uri = FileProvider.getUriForFile(af, "${af.packageName}.files", source)
        val prepared = af.graph.nearbySources.prepareContentUris(listOf(uri)).getOrThrow()
        val send = File(requireNotNull(prepared.cleanupRootPath))
        val edit = af.graph.editSessions.prepareFromFile(text.path, text.name, "text/plain", text,
            EditOrigin.Local(text.path, true), null, true)
        val draft = af.graph.editSessions.stageText(edit, "unsaved draft")
        val fileUri = Uri.fromFile(source)
        val export = MediaExportEngine(af).export(source, fileUri, MediaExportEngine.info(af, fileUri, source.length()),
            MediaEditOptions(MediaExportFormat.WAV, 0, 800), source.name)
        val copy = File(prepared.paths.single())
        val ws = MediaWorkspace.create(af, 1024 * 1024L)
        val scratch = af.operationCopies
        val protectedCopies = listOf("shares", "af-thumbnails-v1", "af-plan-execution").map { name ->
            File(af.cacheDir, name).apply { mkdirs() }.resolve("fixture-${UUID.randomUUID()}").apply { writeText(name) }
        }
        try {
            scratch.withStage(CopyArea.ARCHIVE_SHARE) { sharing ->
                sharing.resolve("file.txt").writeText("extracted copy")
                scratch.withStage(CopyArea.APK_EXPORT) { apk ->
                    apk.resolve("export.apk").writeText("intermediate")
                    ws.file("input.bin").writeText("worker")
                    assertEquals(0, scratch.sweepStages().errors + scratch.sweepMedia().errors)
                    assertArrayEquals(source.readBytes(), copy.readBytes())
                    assertTrue(MediaExportEngine.ownedFile(af, export.file) && export.file.length() > 0)
                    assertTrue(sharing.isDirectory && apk.isDirectory && ws.file("input.bin").isFile)
                    assertEquals("unsaved draft", draft.workingFile.readText())
                    assertEquals("saved original", text.readText())
                    assertTrue(protectedCopies.all { it.readText() == it.parentFile!!.name })

                    // Opt-in host kill/relaunch check. No production hook. The ordinary suite does not wait.
                    InstrumentationRegistry.getArguments().getString("afTestColdRestart")?.let { run ->
                        require(run.matches(Regex("[a-z0-9-]{1,48}")))
                        val manifest = File(af.filesDir, "af-test-cold-restart-$run")
                        check(!manifest.exists())
                        val lines = listOf(send, export.file, ws.directory, sharing, apk).map { "obsolete " + it.path } +
                            (listOf(source, text, draft.workingFile) + protectedCopies).map { "keep " + it.path }
                        fixture.resolve("ready").apply { writeText(lines.joinToString("\n")); check(renameTo(manifest)) }
                        delay(60_000)
                        error("Host did not stop the fixture process")
                    }
                }
            }
        } finally {
            ws.close(); af.graph.nearbySources.discard(prepared); export.file.delete()
            af.graph.editSessions.discard(draft); protectedCopies.forEach { it.delete() }; fixture.deleteRecursively()
        }
        assertFalse("Canonical transfer handoff left a private copy", send.exists())
    }

    @Test fun cleanupNeverFollowsRootJobOrNestedLinksEvenToAnotherRealPrivateJob() {
        val f = File(app.cacheDir, "scratch-link-test-${UUID.randomUUID()}").apply { check(mkdir()) }
        val cache = f.resolve("cache").apply { check(mkdir()) }
        val outside = f.resolve("originals").apply { check(mkdir()) }
        val original = outside.resolve("keep").apply { writeText("original") }
        val now = PrivateOperationCopies(cache, true)
        val old = PrivateOperationCopies(cache, true)
        val active = now.createStage(CopyArea.SEND)
        val keep = active.resolve("keep").apply { writeText("active") }
        val stale = old.createStage(CopyArea.SEND)
        val nested = stale.resolve("link")
        val alias = stale.parentFile!!.resolve(UUID.randomUUID().toString())
        val mediaRoot = cache.resolve("media-exports")
        val redirected = outside.resolve("af-export-1234.wav").apply { writeText("other") }
        try {
            Os.symlink(outside.path, nested.path); Os.symlink(active.path, alias.path); Os.symlink(outside.path, mediaRoot.path)
            assertFalse(PrivateOperationCopies.discardDirectStage(stale.parentFile!!, alias))
            val deleted = now.sweepStages()
            assertEquals(0, deleted.errors); assertFalse(stale.exists()); assertTrue(java.nio.file.Files.isSymbolicLink(alias.toPath()))
            assertEquals(0, now.sweepMedia().removed)
            assertTrue(runCatching { now.createMediaExport(MediaExportFormat.WAV) }.isFailure)
            assertEquals("original", original.readText()); assertEquals("active", keep.readText()); assertEquals("other", redirected.readText())
        } finally { nested.delete(); alias.delete(); mediaRoot.delete(); f.deleteRecursively() }
    }
}
