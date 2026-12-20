package com.affilemanager.app.transfer

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.SystemClock
import android.provider.DocumentsContract
import android.util.Log
import android.view.accessibility.AccessibilityNodeInfo
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import com.affilemanager.app.AFFileManagerApplication
import com.affilemanager.app.media.editing.MediaTestFixtures
import com.affilemanager.app.model.EntryKind
import com.affilemanager.app.ui.MainViewModel
import com.affilemanager.app.ui.screens.NearbyReceiveLocation
import com.affilemanager.app.ui.screens.NearbyFileConflictDialog
import com.affilemanager.app.uiAuditDirectory
import okhttp3.FormBody
import okhttp3.Headers
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.io.DataOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.net.InetAddress
import java.nio.file.FileSystemException
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.TimeUnit
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

/** Real DocumentsUI grant and provider publication; raw errno is a controlled fixture, not HONOR firmware. */
class Issue215PrimaryFolderGrantTest {
    @get:Rule val compose = createComposeRule()
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private val app get() = ApplicationProvider.getApplicationContext<AFFileManagerApplication>()
    private var client = OkHttpClient.Builder().followRedirects(false).readTimeout(45, TimeUnit.SECONDS).build()

    @Test fun exactAndroidGrantRecoversSaveInTheSameCustomVideosAndPhotosFolders() {
        check(Build.MODEL.contains("sdk", ignoreCase = true)) { "Owned emulator only" }
        val id = UUID.randomUUID().toString().take(8)
        @Suppress("DEPRECATION") val primary = Environment.getExternalStorageDirectory().canonicalFile
        val root = File(primary, "AF issue 215 $id").apply { check(mkdir()) }
        val photos = File(root, "Photos").apply { check(mkdir()) }
        val videos = File(root, "Videos").apply { check(mkdir()) }
        val unrelated = File(primary, "${root.name}-similar").apply { check(mkdir()) }
        val originals = File(app.cacheDir, "issue215-originals-$id").apply { check(mkdir()) }
        val conflict = File(videos, "sample.mp4").apply { writeText("Existing video name; keep these bytes") }
        val conflictHash = digest(conflict.inputStream())
        val views = ViewModelStore()
        val vm = MainViewModel(app).also { views.put("issue215", it) }
        val before = vm.shareScreenPreferences.value
        val sessionBefore = LanTransferController.state.value
        assertEquals(LanTransferStatus.STOPPED, sessionBefore.status)
        val types = mapOf(EntryKind.VIDEO to videos.path, EntryKind.IMAGE to photos.path)
        val config = NearbyReceiveConfiguration(typePaths = types, approvedRootPaths = listOf(primary.path))
        val store = NearbyReceiveStorage(app, app.graph.nearbySourceReader, root.path, config)
        val conflicts = NearbyFileConflicts()
        assertFalse(store.usesDocuments)
        val rawOpenDenials = AtomicInteger()
        val denyRawPublication = ReceivedFileCommitter(
            moveFile = { from, to -> throw FileSystemException(from.name, to.name, "Operation not permitted") },
            openNewTarget = { file ->
                rawOpenDenials.incrementAndGet()
                throw FileSystemException(file.name, null, "Operation not permitted")
            },
        )
        val grantId = "primary:${root.name}"
        val grant = DocumentsContract.buildTreeDocumentUri("com.android.externalstorage.documents", grantId)
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        try {
            val movie = File(originals, "sample.mp4").also { MediaTestFixtures.video(it, audio = false); padMp4(it, 30 * 1_048_576) }
            val photo = File(originals, "image.jpg").also { file ->
                val bitmap = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888)
                try { bitmap.eraseColor(Color.rgb(38, 163, 148)); file.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it)) } }
                finally { bitmap.recycle() }
            }
            val movieHash = digest(movie.inputStream())
            val photoHash = digest(photo.inputStream())
            compose.runOnIdle { vm.updateShareScreenPreferences { it.withNearbyReceivePath(root.path).copy(nearbyTypePaths = types) } }
            LanHttpServer(root, InetAddress.getByName("127.0.0.1"), durationMinutes = 0, receiveStorage = store,
                requireSenderApproval = true, fileConflicts = conflicts, receivedFileCommitter = denyRawPublication,
                onUploadProgress = LanTransferController::publishUpload).use { server ->
                val session = server.start()
                client = NearbyTls.client(client, session.code)
                val endpoint = session.url
                val receiverId = UUID.randomUUID().toString()
                LanTransferController.attachReceiver(store)
                LanTransferController.publish(LanTransferState(status = LanTransferStatus.RUNNING, rootPath = root.path,
                    rootName = root.name, phoneReceiver = true, fileConflicts = conflicts, url = endpoint, receiveSessionId = receiverId))
                assertEquals(401, post(endpoint, "upload?name=unapproved.jpg", photo.asRequestBody()).status)
                val pending = post(endpoint, "login", FormBody.Builder().add("code", session.code)
                    .add("client", NearbySenderApproval.clientId()).add("name", "Owned test sender").build(),
                    headers = mapOf("X-AF-Sender-Approval" to "1"))
                assertEquals(202, pending.status)
                assertTrue(server.decideNearbySender(server.pendingNearbySenders().single().id, true))
                val approved = post(endpoint, "nearby/approval", byteArrayOf().toRequestBody(),
                    headers = mapOf("X-AF-Approval-Request" to requireNotNull(pending.headers["X-AF-Approval-Request"])))
                assertEquals(200, approved.status)
                val cookie = requireNotNull(approved.headers["Set-Cookie"]).substringBefore(';')
                val batch = announce(endpoint, cookie, listOf(movie, photo))
                compose.setContent { MaterialTheme {
                    val state by LanTransferController.state.collectAsState()
                    NearbyFileConflictDialog(state, unlocked = true)
                    Column(Modifier.fillMaxSize().systemBarsPadding().padding(16.dp)) {
                        NearbyReceiveLocation(vm, state)
                    }
                } }
                fun decide(file: File, id: String, count: Int, choose: () -> Unit): Reply {
                    val worker = Executors.newSingleThreadExecutor()
                    try {
                        val response = worker.submit<Reply> { upload(endpoint, cookie, id, file, 1, count) }
                        compose.waitUntil(20_000) { conflicts.current.value != null || response.isDone }
                        assertEquals(file.name, conflicts.current.value?.name)
                        compose.waitForIdle()
                        choose()
                        return response.get(25, TimeUnit.SECONDS)
                    } finally { worker.shutdownNow() }
                }
                val failure = decide(movie, batch, 2) {
                    compose.onNodeWithTag("nearby_conflict_name").performTextReplacement("local.mp4")
                    compose.onNodeWithTag("nearby_conflict_save").performClick()
                }
                assertTrue(failure.status >= 400)
                assertEquals(TransferFailure.PERMISSION.code, failure.headers[LanHttpServer.ERROR_CODE_HEADER])
                assertEquals(TransferPhase.COMMIT_COPY_OPEN.code, failure.headers[LanHttpServer.ERROR_PHASE_HEADER])
                val failed = LanTransferController.state.value.incomingUpload!!.files.single { it.name == movie.name }
                assertEquals(TransferFileStatus.FAILED, failed.status)
                assertEquals(movie.length(), failed.transferredBytes)
                assertNull(failed.localPath)
                assertEquals(listOf(conflict.name), videos.list()!!.toList())
                assertEquals(1, rawOpenDenials.get())
                compose.onNodeWithTag("nearby_receive_path").performClick()
                compose.onNodeWithTag("nearby_receive_android_folder").assertIsDisplayed()
                capture("receive-location-menu")
                compose.onNodeWithTag("nearby_receive_android_folder").performClick()
                chooseExactFolderWithDocumentsUi(root.name)
                compose.waitUntil(20_000) { !vm.nearbyReceiveFolderChanging.value &&
                    vm.shareScreenPreferences.value.nearbyReceivePath == grant.toString() }
                assertNull(vm.nearbyReceiveFolderError.value)
                assertEquals(types, vm.shareScreenPreferences.value.nearbyTypePaths)
                assertTrue(store.usesDocuments)
                assertEquals(receiverId, LanTransferController.state.value.receiveSessionId)
                assertEquals(endpoint, LanTransferController.state.value.url)
                capture("authorized-receive-folder")
                assertTrue(NearbyReceiveStorage(app, app.graph.nearbySourceReader, root.path, config).usesDocuments)
                val elsewhere = NearbyReceiveStorage(app, app.graph.nearbySourceReader, unrelated.path,
                    NearbyReceiveConfiguration(approvedRootPaths = listOf(primary.path)))
                assertFalse(elsewhere.usesDocuments)

                assertEquals(201, decide(movie, batch, 2) {
                    assertEquals("sample (1).mp4", conflicts.current.value?.suggestedName)
                    capture("receive-conflict")
                    compose.onNodeWithTag("nearby_conflict_save").performClick()
                }.status)
                assertEquals(201, upload(endpoint, cookie, batch, photo, 2, 2).status)
                val completed = LanTransferController.state.value.incomingUpload!!.files
                assertEquals(listOf(TransferFileStatus.COMPLETED, TransferFileStatus.COMPLETED), completed.map { it.status })
                assertEquals(listOf("sample (1).mp4", "image.jpg"), completed.map { it.savedName })
                listOf(movieHash, photoHash).zip(completed).forEach { (expected, row) ->
                    val uri = Uri.parse(requireNotNull(row.localPath))
                    assertEquals(grantId, DocumentsContract.getTreeDocumentId(uri))
                    assertEquals(expected, digest(requireNotNull(app.contentResolver.openInputStream(uri))))
                }
                assertEquals(movie.length(), File(videos, "sample (1).mp4").length())
                assertEquals(movieHash, digest(File(videos, "sample (1).mp4").inputStream()))
                assertEquals(photoHash, digest(File(photos, "image.jpg").inputStream()))
                assertEquals(movieHash, digest(movie.inputStream()))
                assertEquals(photoHash, digest(photo.inputStream()))
                assertEquals(conflictHash, digest(conflict.inputStream()))
                assertEquals(setOf(conflict.name, "sample (1).mp4"), videos.list()!!.toSet())
                assertEquals(listOf("image.jpg"), photos.list()!!.toList())
                assertEquals(setOf("Videos", "Photos"), root.list()!!.toSet())
                assertEquals(1, rawOpenDenials.get())

                val replacement = File(originals, "image.jpg").apply { writeText("Explicit replacement") }
                val nextBatch = announce(endpoint, cookie, listOf(replacement))
                assertEquals(201, decide(replacement, nextBatch, 1) {
                    compose.onNodeWithTag("nearby_conflict_replace").performClick()
                    compose.onNodeWithTag("nearby_conflict_back").performClick()
                    assertEquals(photoHash, digest(File(photos, photo.name).inputStream()))
                    compose.onNodeWithTag("nearby_conflict_replace").performClick()
                    compose.onNodeWithTag("nearby_conflict_confirm").assertIsDisplayed()
                    capture("receive-confirm-overwrite")
                    compose.onNodeWithTag("nearby_conflict_confirm").performClick()
                }.status)
                assertEquals(replacement.readText(), File(photos, photo.name).readText())
                assertEquals(listOf("image.jpg"), photos.list()!!.toList())
                // Simulate cancellation after the old document has been moved out
                // of the way, but before we have a verified new document.
                val location = com.affilemanager.app.workflow.AfLocationRef.document(grant.toString())
                val folder = com.affilemanager.app.workflow.AfWorkflowPaths.child(location, photos.name)
                val storage = com.affilemanager.app.workflow.AfDocumentStorage(app)
                kotlinx.coroutines.runBlocking {
                    try {
                        val destination = NearbyDocumentDestination(storage, folder, storage.uriFor(folder), {}, { error(it) })
                        val target = com.affilemanager.app.workflow.AfWorkflowPaths.child(folder, photo.name)
                        val beforeReplace = requireNotNull(destination.inspect(photo.name))
                        val aborted = runCatching {
                            destination.replace(target, beforeReplace) {
                                assertFalse(File(photos, photo.name).exists())
                                throw java.util.concurrent.CancellationException("Test cancellation")
                            }
                        }
                        assertTrue(aborted.exceptionOrNull() is java.util.concurrent.CancellationException)
                        assertEquals(replacement.readText(), File(photos, photo.name).readText())
                        assertEquals(listOf(photo.name), photos.list()!!.toList())
                    } finally { storage.close() }
                }

                app.contentResolver.releasePersistableUriPermission(grant, Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
                val revoked = runCatching { (store.directory("", photo.name, true) as LanReceiveDirectory.Documents).open("revoked.jpg").close() }
                assertTrue(revoked.exceptionOrNull() is SecurityException)
                assertFalse(File(photos, "revoked.jpg").exists())
                assertFalse(NearbyReceiveStorage(app, app.graph.nearbySourceReader, root.path, config).usesDocuments)
                Log.i("Issue215Grant", "raw=EPERM_after_sync provider=sha256_verified movieBytes=${movie.length()} photoBytes=${photo.length()} sameApproval=true conflictKept=true writeGrantRevoked=true")
            }
        } finally {
            LanTransferController.detachReceiver(store)
            LanTransferController.publish(sessionBefore)
            compose.runOnIdle { vm.updateShareScreenPreferences { before } }
            views.clear()
            app.contentResolver.persistedUriPermissions.singleOrNull { it.uri == grant }?.let { permission ->
                val remaining = (if (permission.isReadPermission) Intent.FLAG_GRANT_READ_URI_PERMISSION else 0) or
                    (if (permission.isWritePermission) Intent.FLAG_GRANT_WRITE_URI_PERMISSION else 0)
                if (remaining and flags != 0) app.contentResolver.releasePersistableUriPermission(grant, remaining)
            }
            // These are unique test-owned fixtures, not a user-selected volume or other directory.
            check(listOf(root, unrelated).all { it.parentFile == primary && it.name.startsWith("AF issue 215 $id") })
            check(root.deleteRecursively() && unrelated.delete() && originals.deleteRecursively())
        }
    }

    private class Reply(val status: Int, val headers: Headers)

    private fun post(endpoint: String, path: String, body: RequestBody, headers: Map<String, String> = emptyMap()): Reply =
        client.newCall(Request.Builder().url(endpoint + path).post(body).apply {
            headers.forEach { (key, value) -> header(key, value) }
        }.build()).execute().use { Reply(it.code, it.headers) }

    private fun announce(endpoint: String, cookie: String, files: List<File>): String {
        val id = UUID.randomUUID().toString()
        val manifest = NearbyTransferManifest.encode(files.map { TransferFileProgress(it.name, it.length()) })
        assertEquals(200, post(endpoint, "nearby/manifest", manifest.toRequestBody(), mapOf("Cookie" to cookie, "X-AF-Batch-ID" to id)).status)
        return id
    }

    private fun upload(endpoint: String, cookie: String, batch: String, file: File, index: Int, count: Int): Reply {
        val url = (endpoint + "upload").toHttpUrl().newBuilder().addQueryParameter("name", file.name)
            .addQueryParameter("fileIndex", index.toString()).addQueryParameter("fileCount", count.toString()).build()
        return post(endpoint, url.encodedPath.removePrefix("/") + "?" + url.encodedQuery, file.asRequestBody(),
            mapOf("Cookie" to cookie, "X-AF-Batch-ID" to batch))
    }

    private fun chooseExactFolderWithDocumentsUi(expectedFolder: String) {
        fun find(vararg labels: String): AccessibilityNodeInfo? {
            val window = instrumentation.uiAutomation.rootInActiveWindow ?: return null
            if (!window.packageName.toString().contains("documentsui", ignoreCase = true)) return null
            return labels.flatMap(window::findAccessibilityNodeInfosByText).firstOrNull { node ->
                node.isVisibleToUser && labels.any { it.equals(node.text?.toString(), ignoreCase = true) }
            }
        }
        fun wait(vararg labels: String): AccessibilityNodeInfo {
            val until = SystemClock.elapsedRealtime() + 10_000
            while (SystemClock.elapsedRealtime() < until) {
                find(*labels)?.let { return it }
                SystemClock.sleep(80)
            }
            error("Android folder picker did not show ${labels.joinToString()}")
        }
        fun click(node: AccessibilityNodeInfo) {
            var clickable: AccessibilityNodeInfo? = node
            while (clickable != null && !clickable.isClickable) clickable = clickable.parent
            check(clickable?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true) { "Android folder choice failed" }
        }
        wait(expectedFolder) // Verify the launcher's suggested folder is actually shown.
        click(wait("Use this folder", "Select", "Use folder"))
        if (Build.VERSION.SDK_INT >= 30) click(wait("Allow"))
    }

    private fun digest(input: InputStream): String = input.use {
        val hash = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(64 * 1024)
        while (true) {
            val count = it.read(buffer)
            if (count < 0) break
            hash.update(buffer, 0, count)
        }
        hash.digest().joinToString("") { byte -> "%02x".format(byte) }
    }

    private fun capture(name: String) {
        compose.waitForIdle()
        instrumentation.waitForIdleSync()
        instrumentation.uiAutomation.waitForIdle(250, 4_000)
        val bitmap = requireNotNull(instrumentation.uiAutomation.takeScreenshot())
        try { File(uiAuditDirectory(app), "$name.png").outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) } }
        finally { bitmap.recycle() }
    }

    private fun padMp4(file: File, bytes: Int) {
        val unused = bytes - file.length().toInt()
        check(unused > 8)
        DataOutputStream(FileOutputStream(file, true).buffered()).use { out ->
            out.writeInt(unused)
            out.writeBytes("free") // A legal MP4 padding box; preserves the platform-encoded video.
            val buffer = ByteArray(64 * 1024)
            var remaining = unused - 8
            while (remaining > 0) {
                val count = minOf(remaining, buffer.size)
                out.write(buffer, 0, count)
                remaining -= count
            }
        }
    }
}
