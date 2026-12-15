package com.affilemanager.app

import android.graphics.Bitmap
import android.os.Environment
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.lifecycle.ViewModelProvider
import androidx.test.platform.app.InstrumentationRegistry
import com.affilemanager.app.cleanup.TemporaryFiles
import com.affilemanager.app.data.TrashRepository
import com.affilemanager.app.operations.OperationContext
import com.affilemanager.app.operations.OperationStatus
import com.affilemanager.app.ui.MainViewModel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.nio.file.Files

class TemporaryCleanupWorkflowTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun deviceCleanupShortcutRunsAFreshReadOnlyReview() {
        // This shortcut scans the active local volume. Never run this check against someone's phone.
        org.junit.Assume.assumeTrue(android.os.Build.HARDWARE in setOf("ranchu", "goldfish"))
        val vm = ViewModelProvider(compose.activity)[MainViewModel::class.java]
        val root = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
            "AF-cleanup-shortcut-${System.nanoTime()}").apply { check(mkdirs()) }
        val newFile = File(root, "newly-found.part")
        try {
            compose.onNodeWithTag("nav_analyze").performClick()
            compose.onNodeWithTag("open_device_cleanup").performClick()
            compose.onNodeWithTag("device_cleanup_temporary").performClick()
            val review = hasTestTag("cleanup_select_all_temporary")
            compose.waitUntil(40_000) { compose.onAllNodes(review).fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithTag("cleanup_move_selected").assertIsNotEnabled()
            compose.onNodeWithTag("cleanup_back").performClick()
            stageOld(compose.activity.application as AFFileManagerApplication, newFile, "a newly eligible test file".toByteArray(),
                System.currentTimeMillis() - TemporaryFiles.MIN_AGE_MS - 60_000)
            compose.onNodeWithTag("analyze_list").performScrollToNode(hasTestTag("open_device_cleanup"))
            compose.onNodeWithTag("open_device_cleanup").performClick()
            compose.onNodeWithTag("device_cleanup_temporary").performClick()
            compose.waitUntil(40_000) {
                !vm.analysisState.value.running && vm.analysisState.value.analysis?.temporaryFiles.orEmpty().any { it.entry.absolutePath == newFile.absolutePath }
            }
            compose.onNodeWithTag("cleanup_move_selected").assertIsNotEnabled()
            assertTrue(newFile.exists())
            captureReview(app = compose.activity.application as AFFileManagerApplication, name = "temporary-shortcut")
            compose.onNodeWithTag("cleanup_open_trash").performClick()
            compose.onNodeWithTag("trash-browser-dialog").assertIsDisplayed()
            assertTrue(newFile.exists())
        } finally {
            if (newFile.exists()) check(newFile.delete())
            check(root.delete())
        }
    }

    @Test fun reviewCancelGuardChangedDownloadTrashAndRestore() {
        val app = compose.activity.application as AFFileManagerApplication
        val vm = ViewModelProvider(compose.activity)[MainViewModel::class.java]
        val downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        val root = File(downloads, "AF-cleanup-test-${System.nanoTime()}").apply { check(mkdirs()) }
        val old = (System.currentTimeMillis() / 1000L) * 1000L - TemporaryFiles.MIN_AGE_MS - 60_000 + 371
        val bytes = byteArrayOf(91, 23, 18, 83, 24)
        val keep = File(root, "notes.txt")
        val active = File(root, "recent.part")
        val stale = File(root, "old-browser.crdownload")
        val resumed = File(root, "resumed.tmp")
        try {
            stageOld(app, keep, "owned document".toByteArray(), old)
            stageOld(app, stale, bytes, old)
            stageOld(app, resumed, "sleeping".toByteArray(), old)
            active.writeText("active")
            compose.runOnUiThread { vm.analyzeEntries(listOf(root.absolutePath)) }
            compose.waitUntil(30_000) { !vm.analysisState.value.running && vm.analysisState.value.analysis != null }
            assertEquals(setOf(stale.name, resumed.name), vm.analysisState.value.analysis!!.temporaryFiles.map { it.entry.name }.toSet())
            compose.onNodeWithTag("analyze_list").performScrollToNode(hasTestTag("analysis_overview_temporary_view_all"))
            compose.onNodeWithTag("analysis_overview_temporary_view_all").performClick()
            val selectAll = compose.onNodeWithTag("cleanup_select_all_temporary")
            val move = compose.onNodeWithTag("cleanup_move_selected")
            move.assertIsNotEnabled()
            compose.onNodeWithText("Incomplete download").assertIsDisplayed()
            compose.onNodeWithText(keep.name).assertDoesNotExist()
            compose.onNodeWithText(active.name).assertDoesNotExist()
            captureReview(app, "temporary-review")
            selectAll.performClick()
            move.assertIsEnabled()
            selectAll.performClick()
            move.assertIsNotEnabled()
            selectAll.performClick()
            move.performClick()
            compose.onNodeWithText("Cancel").performClick()
            assertArrayEquals(bytes, stale.readBytes())
            move.performClick()
            resumed.writeText("download resumed after review")
            val previousOperations = vm.operations.value.map { it.id }.toSet()
            compose.onNodeWithTag("cleanup_confirm_move").performClick()
            compose.waitUntil(30_000) { vm.operations.value.any { it.id !in previousOperations && it.finishedAtMillis != null } }
            val operation = vm.operations.value.first { it.id !in previousOperations }
            assertEquals(operation.message, OperationStatus.COMPLETED_WITH_ERRORS, operation.status)
            assertEquals(1, operation.errorCount)
            assertFalse(stale.exists())
            assertEquals("download resumed after review", resumed.readText())
            assertEquals("active", active.readText())
            assertEquals("owned document", keep.readText())
            assertTrue(vm.analysisState.value.analysis!!.temporaryFiles.isEmpty())
            val item = runBlocking { app.graph.trash.list() }.single { it.originalPath == stale.absolutePath }
            compose.runOnUiThread { vm.restoreTrash(item.id) }
            // Renaming the payload is visible before the asynchronous restore removes its metadata.
            compose.waitUntil(10_000) {
                stale.exists() && runBlocking { app.graph.trash.list() }.none { it.id == item.id }
            }
            assertArrayEquals(bytes, stale.readBytes())
            assertTrue(runBlocking { app.graph.trash.list() }.none { it.originalPath == stale.absolutePath })
        } finally {
            // Only the uniquely owned fixture, never the Downloads directory or the global trash.
            runBlocking { app.graph.trash.list().filter { it.originalPath == stale.absolutePath }.forEach { app.graph.trash.restore(it.id) } }
            listOf(keep, active, resumed, stale).forEach { if (it.exists()) check(it.delete()) }
            check(root.delete())
        }
    }

    @Test fun reviewedCrossVolumeFileCanBeRestoredByteForByte() = runBlocking {
        val app = compose.activity.application as AFFileManagerApplication
        val volume = Files.createTempDirectory(app.cacheDir.canonicalFile.toPath(), "af-volume-").toFile()
        val trashRoot = Files.createTempDirectory(requireNotNull(app.getExternalFilesDir(null)).toPath(), "af-trash-").toFile()
        try {
            assertNotEquals("Fixture must actually exercise the copy fallback", android.system.Os.stat(volume.path).st_dev,
                android.system.Os.stat(trashRoot.path).st_dev)
            val temp = File(volume, "Temp").apply { check(mkdir()) }
            val bytes = ByteArray(640 * 1024 + 17) { (it * 31).toByte() }
            val source = File(temp, "generated.tmp").apply {
                writeBytes(bytes)
                check(setLastModified(System.currentTimeMillis() - TemporaryFiles.MIN_AGE_MS - 60_000))
            }
            val paths = listOf(volume.absolutePath)
            val receipt = app.graph.search.analyze(paths, storageVolumes = paths).temporaryFiles.single()
            val repo = TrashRepository(app, configuredRoot = trashRoot)
            assertEquals(1, repo.moveToTrash(listOf(source.absolutePath), OperationContext.background(),
                mapOf(source.absolutePath to receipt)).movedItems)
            assertFalse(source.exists())
            val item = repo.list().single()
            assertArrayEquals(bytes, File(item.storedPath).readBytes())
            check(temp.delete())
            temp.writeText("folder path is now a file")
            assertTrue(repo.restore(item.id).isFailure)
            assertEquals(item.id, repo.list().single().id)
            assertArrayEquals(bytes, File(item.storedPath).readBytes())
            check(temp.delete() && temp.mkdir())
            source.writeText("keep the newer file")
            val restored = File(repo.restore(item.id).getOrThrow())
            assertNotEquals(source, restored)
            assertEquals("keep the newer file", source.readText())
            assertArrayEquals(bytes, restored.readBytes())
            assertTrue(repo.list().isEmpty())
        } finally {
            check(volume.deleteRecursively())
            check(trashRoot.deleteRecursively())
        }
    }

    @Test fun linkedFoldersNeverBecomeSuggestionsAndSwappedParentCannotRedirectMove() = runBlocking {
        val app = compose.activity.application as AFFileManagerApplication
        val base = Files.createTempDirectory(app.cacheDir.canonicalFile.toPath(), "af-clean-").toFile()
        val volume = File(base, "volume").apply { check(mkdir()) }
        val directory = File(volume, "Download").apply { check(mkdir()) }
        val elsewhere = File(base, "elsewhere").apply { check(mkdir()) }
        val retired = File(volume, "original")
        val linked = File(directory, "linked")
        val stamp = System.currentTimeMillis() - TemporaryFiles.MIN_AGE_MS - 100_000
        val target = File(elsewhere, "original.tmp").apply { writeText("protected"); check(setLastModified(stamp)) }
        val source = File(directory, target.name).apply { writeText("candidate"); check(setLastModified(stamp)) }
        val repository = TrashRepository(app, configuredRoot = File(base, "owned-trash"))
        try {
            Files.createSymbolicLink(linked.toPath(), elsewhere.toPath())
            val roots = listOf(volume.absolutePath)
            val scan = app.graph.search.analyze(roots, storageVolumes = roots)
            assertEquals(1, scan.scannedFiles)
            val receipt = scan.temporaryFiles.single()
            Files.delete(linked.toPath())
            check(directory.renameTo(retired))
            Files.createSymbolicLink(directory.toPath(), elsewhere.toPath())
            val failure = runCatching { repository.moveToTrash(listOf(source.absolutePath), OperationContext.background(),
                mapOf(source.absolutePath to receipt)) }.exceptionOrNull()
            assertNotNull(failure)
            assertEquals("protected", target.readText())
            assertEquals("candidate", File(retired, target.name).readText())
            assertTrue(repository.list().isEmpty())
        } finally {
            // Unlink either fixture link before cleaning its private test tree.
            if (Files.isSymbolicLink(directory.toPath())) Files.delete(directory.toPath())
            if (Files.isSymbolicLink(linked.toPath())) Files.delete(linked.toPath())
            check(base.deleteRecursively())
        }
    }

    private fun stageOld(app: AFFileManagerApplication, target: File, bytes: ByteArray, stamp: Long) {
        check(target.createNewFile())
        target.writeBytes(bytes)
        if (target.setLastModified(stamp) && kotlin.math.abs(target.lastModified() - stamp) < 1_000) return
        check(target.delete())
        // Android 8 exposes public Downloads as root-owned. Set the time in our own
        // directory first, then rename on the same volume; the AF scan uses the real on-disk time.
        val stage = File.createTempFile("af-clean-", ".fixture", requireNotNull(app.getExternalFilesDir(null)))
        try {
            stage.writeBytes(bytes)
            check(stage.setLastModified(stamp)) { "Fixture timestamp not writable in app storage" }
            val saved = stage.lastModified()
            check(kotlin.math.abs(saved - stamp) < 1_000 && !target.exists() && stage.renameTo(target))
            check(target.lastModified() == saved)
        } finally { if (stage.exists()) check(stage.delete()) }
    }

    private fun captureReview(app: AFFileManagerApplication, name: String) {
        compose.waitForIdle()
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        automation.waitForIdle(600, 5_000)
        val image = automation.takeScreenshot()
        try { File(uiAuditDirectory(app), "$name.png").outputStream().use {
            check(image.compress(Bitmap.CompressFormat.PNG, 100, it))
        } } finally { image.recycle() }
    }
}
