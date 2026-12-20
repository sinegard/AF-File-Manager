package com.affilemanager.app.transfer

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.affilemanager.app.AFFileManagerApplication
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class NearbySourcePreparerTest {
    @Test fun filteredAndroidDataIsNotAnEmptySuccessAndOurOwnFilesStillSend() = runBlocking<Unit> {
        org.junit.Assume.assumeTrue(android.os.Build.VERSION.SDK_INT >= 30 && android.os.Build.MODEL.contains("sdk", true))
        val app = ApplicationProvider.getApplicationContext<AFFileManagerApplication>()
        check(!app.graph.advancedAccess.state.value.connected)
        val own = File(app.getExternalFilesDir(null), "af-test-${UUID.randomUUID()}.txt").apply { writeText("owned") }
        try {
            val data = own.parentFile!!.parentFile!!.parentFile!!
            assertEquals("data", data.name)
            val rejected = app.graph.nearbySources.prepareLocalPaths(listOf(data.path))
            assertEquals("Android/data prieigai reikia aktyvaus root arba Shizuku", rejected.exceptionOrNull()?.message)
            val prepared = app.graph.nearbySources.prepareLocalPaths(listOf(own.path)).getOrThrow()
            assertEquals(listOf(own.path), prepared.paths)
            assertEquals(listOf(5L), prepared.fileSizes)
        } finally { check(own.delete()) }
    }

    @Test fun aDisappearedSelectionDoesNotSilentlyTurnIntoAPartialBatch() = runBlocking<Unit> {
        val app = ApplicationProvider.getApplicationContext<AFFileManagerApplication>()
        val root = File(app.cacheDir, "missing-selection-${UUID.randomUUID()}").apply { check(mkdir()) }
        val kept = File(root, "kept.txt").apply { writeText("keep original") }
        try {
            val prepared = app.graph.nearbySources.prepareLocalPaths(listOf(kept.path, File(root, "missing.txt").path))
            assertTrue(prepared.isFailure)
            assertEquals("keep original", kept.readText())
        } finally { check(root.deleteRecursively()) }
    }
    @Test fun longPathMetadataStopsBeforeAnUnboundedDirectoryListingIsBuilt() = runBlocking<Unit> {
        check(android.os.Build.MODEL.contains("sdk", ignoreCase = true))
        val app = ApplicationProvider.getApplicationContext<AFFileManagerApplication>()
        val root = File(app.cacheDir, "paths-${UUID.randomUUID().toString().take(8)}").apply { check(mkdir()) }
        try {
            var nested = root
            repeat(10) { nested = File(nested, "d".repeat(220)).apply { check(mkdir()) } }
            repeat(1_100) { check(File(nested, "f$it.txt").createNewFile()) }
            val prepared = app.graph.nearbySources.prepareLocalPaths(listOf(root.path))
            assertTrue(prepared.isFailure)
            assertEquals("Siuntimo rinkinio kelių aprašas per didelis", prepared.exceptionOrNull()?.message)
            assertEquals(1_100, nested.listFiles()!!.size)
        } finally { check(root.deleteRecursively()) }
    }

    @Test fun thirtyThousandFilesAndEightThousandFoldersArePreparedWithoutQuadraticSelection() = runBlocking<Unit> {
        check(android.os.Build.MODEL.contains("sdk", ignoreCase = true))
        val app = ApplicationProvider.getApplicationContext<AFFileManagerApplication>()
        val root = File(app.cacheDir, "bulk-${UUID.randomUUID().toString().take(8)}").apply { check(mkdir()) }
        try {
            val sources = (0 until 30_000).map { File(root, "f$it.txt").apply { check(createNewFile()) } }
            repeat(7_999) { check(File(root, "d$it").mkdir()) }
            val started = android.os.SystemClock.elapsedRealtime()
            // Selected descendants must not be sent a second time when their parent is selected.
            val prepared = app.graph.nearbySources.prepareLocalPaths(listOf(root.path) + sources.take(29_999).map { it.path }).getOrThrow()
            val elapsed = android.os.SystemClock.elapsedRealtime() - started
            assertEquals(30_000, prepared.paths.size)
            assertEquals(8_000, prepared.directories.size)
            assertEquals(30_000, prepared.relativePaths.distinct().size)
            assertEquals(0L, prepared.totalBytes)
            assertTrue("Bulk preparation took ${elapsed}ms", elapsed < 120_000)
            assertTrue(prepared.paths.all { File(it).isFile })
            assertEquals(null, prepared.cleanupRootPath)
            android.util.Log.i("AFBulkTest", "files=30000 folders=8000 preparationMillis=$elapsed")
        } finally { check(root.deleteRecursively()) }
    }

    @Test fun cancellationDuringTheReturnHandoffRemovesTheUndeliveredCopy() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<AFFileManagerApplication>()
        val source = File(app.cacheDir, "cancel-share-${UUID.randomUUID()}.txt").apply { writeText("cancel fixture") }
        val pipe = File(java.io.File(app.cacheDir, "shares").apply { mkdirs() }, "cancel-feed-${UUID.randomUUID()}.txt")
        android.system.Os.mkfifo(pipe.path, 384)
        val stageRoot = File(app.cacheDir, "nearby-send-staging")
        val before = stageRoot.listFiles().orEmpty().map(File::getName).toSet()
        val uri = androidx.core.content.FileProvider.getUriForFile(app, "${app.packageName}.files", pipe)
        val queue = java.util.concurrent.LinkedBlockingQueue<Runnable>()
        val dispatcher = object : kotlinx.coroutines.CoroutineDispatcher() {
            override fun dispatch(context: kotlin.coroutines.CoroutineContext, block: Runnable) { queue.put(block) }
        }
        var delivered = false
        var writer: Thread? = null
        val writerError = java.util.concurrent.atomic.AtomicReference<Throwable>()
        val job = kotlinx.coroutines.CoroutineScope(dispatcher).launch {
            app.graph.nearbySources.prepareContentUris(listOf(uri)).getOrThrow()
            delivered = true
        }
        try {
            requireNotNull(queue.poll(10, java.util.concurrent.TimeUnit.SECONDS)).run() // Start; IO preparation dispatches separately.
            // The FIFO has no writer until the caller has suspended. A tiny regular
            // file can finish on IO before withContext suspends and return inline,
            // leaving no queued return handoff for this exact-race test to cancel.
            writer = Thread {
                try { pipe.outputStream().use { it.write(source.readBytes()) } }
                catch (error: Throwable) { writerError.set(error) }
            }.apply {
                isDaemon = true
                start()
            }
            val returnToCaller = requireNotNull(queue.poll(10, java.util.concurrent.TimeUnit.SECONDS))
            assertTrue(stageRoot.listFiles().orEmpty().any { it.name !in before })
            assertTrue(stageRoot.listFiles().orEmpty().filter { it.name !in before }
                .flatMap { it.listFiles().orEmpty().toList() }.any { it.isFile && it.readText() == "cancel fixture" })
            job.cancel() // Exact race: a prepared result exists but has no caller owner.
            returnToCaller.run()
            val completionDeadline = android.os.SystemClock.elapsedRealtime() + 10_000
            while (!job.isCompleted) {
                // Cleanup may finish on IO after the completion check without
                // scheduling another caller runnable. Null means recheck the job,
                // not that a completed cleanup failed to return a continuation.
                queue.poll(50, java.util.concurrent.TimeUnit.MILLISECONDS)?.run()
                check(job.isCompleted || android.os.SystemClock.elapsedRealtime() < completionDeadline) { "Cancellation cleanup did not complete" }
            }
            assertTrue(job.isCancelled)
            assertTrue(!delivered)
            assertTrue(stageRoot.listFiles().orEmpty().all { it.name in before })
            assertEquals("cancel fixture", source.readText())
            writer.join(10_000)
            assertTrue(!writer.isAlive)
            assertEquals(null, writerError.get())
        } finally {
            job.cancel()
            pipe.delete()
            source.delete()
        }
    }
    @Test
    fun emptyDirectoryRemainsARealTransferItem() = runBlocking {
        val application = ApplicationProvider.getApplicationContext<AFFileManagerApplication>()
        val root = File(application.cacheDir, "nearby-empty-${UUID.randomUUID()}").apply { mkdirs() }
        try {
            val prepared = application.graph.nearbySources.prepareLocalPaths(listOf(root.absolutePath)).getOrThrow()

            assertTrue(prepared.paths.isEmpty())
            assertEquals(listOf(root.name), prepared.directories)
            assertTrue(prepared.relativePaths.isEmpty())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun systemDocumentIsStreamedDirectlyWithoutASecondLargeCacheCopy() = runBlocking {
        val application = ApplicationProvider.getApplicationContext<AFFileManagerApplication>()
        val source = File(java.io.File(application.cacheDir, "shares").apply { mkdirs() }, "direct-video-${UUID.randomUUID()}.mp4")
        val stageRoot = File(application.cacheDir, "nearby-send-staging")
        val before = stageRoot.listFiles().orEmpty().map(File::getName).toSet()
        val payload = ByteArray(4 * 1_024 * 1_024) { index -> (index and 0xff).toByte() }
        source.outputStream().use { it.write(payload) }
        payload.fill(0)
        val uri = androidx.core.content.FileProvider.getUriForFile(application, "${application.packageName}.files", source)
        try {
            val prepared = application.graph.nearbySources
                .prepareContentUris(listOf(uri), copyToPrivateStage = false)
                .getOrThrow()

            assertEquals(listOf(""), prepared.paths)
            assertEquals(listOf(uri.toString()), prepared.sourceUris)
            assertEquals(listOf(source.length()), prepared.fileSizes)
            assertEquals(null, prepared.cleanupRootPath)
            assertTrue(stageRoot.listFiles().orEmpty().all { it.name in before })
        } finally {
            source.delete()
        }
    }

    @Test
    fun selectedLocalFileAndInstalledAppRemainInOneTransferBasket() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<AFFileManagerApplication>()
        val source = File(app.cacheDir, "selected-${UUID.randomUUID()}.txt").apply { writeText("local file") }
        val applicationInfo = app.packageManager.getApplicationInfo(app.packageName, 0)
        val installed = app.graph.localFiles.toEntry(File(applicationInfo.sourceDir)).copy(
            name = "AF File Manager",
            packageName = app.packageName,
        )
        var prepared: PreparedNearbyTransfer? = null
        try {
            prepared = app.graph.nearbySources.prepareEntries(listOf(app.graph.localFiles.toEntry(source), installed)).getOrThrow()
            assertEquals(2, prepared.paths.size)
            assertEquals(2, prepared.relativePaths.distinct().size)
            assertTrue(prepared.relativePaths.contains(source.name))
            assertTrue(prepared.paths.any { it != source.canonicalPath && File(it).isFile })
        } finally {
            prepared?.let { app.graph.nearbySources.discard(it) }
            source.delete()
        }
    }
}
