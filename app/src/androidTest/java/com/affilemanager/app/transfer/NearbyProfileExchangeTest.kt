package com.affilemanager.app.transfer

import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import com.affilemanager.app.AFFileManagerApplication
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.net.Inet4Address
import java.net.NetworkInterface
import java.util.Locale
import java.util.concurrent.atomic.AtomicReference

class NearbyProfileExchangeTest {
    @Test fun androidParsesSessionDatesWithNonLatinDigitsAndAt2050Boundary() {
        val before = Locale.getDefault(Locale.Category.FORMAT)
        val now = java.time.Instant.parse("2049-12-17T12:34:56Z").toEpochMilli()
        try {
            for (tag in listOf("ar-EG-u-nu-arab", "fa-IR", "th-TH-u-ca-buddhist", "bn-BD", "en-US")) {
                Locale.setDefault(Locale.Category.FORMAT, Locale.forLanguageTag(tag))
                val cert = nearbySessionCertificate("192.168.49.1", now).certificate
                cert.verify(cert.publicKey)
                assertEquals(tag, now - 86_400_000L, cert.notBefore.time)
                assertEquals(tag, now + 30L * 86_400_000L, cert.notAfter.time)
            }
        } finally { Locale.setDefault(Locale.Category.FORMAT, before) }
    }

    private val app = ApplicationProvider.getApplicationContext<AFFileManagerApplication>()
    private val address = NetworkInterface.getNetworkInterfaces().toList().flatMap { it.inetAddresses.toList() }
        .first { it is Inet4Address && it.isSiteLocalAddress }
    private val history = NearbyTransferHistoryController
    private fun picture(color: Int): NearbyProfilePhoto {
        val source = Bitmap.createBitmap(320, 180, Bitmap.Config.ARGB_8888)
        source.eraseColor(color)
        return try { requireNotNull(NearbyProfilePhoto.share(source)) } finally { source.recycle() }
    }

    @Test fun delayedPhotosOnlyUpdateTheirSessionAndNeverReplaceManualPictures() = runBlocking<Unit> {
        check(android.os.Build.MODEL.contains("sdk", true))
        history.initialize(app)
        val name = "Same-${System.nanoTime()}"
        val first = NearbyPairing.create("10.0.2.2", 15001, "test-code." + "A".repeat(43), name)
        val second = first.copy(code = "test-code." + "B".repeat(42) + "A")
        val blue = picture(Color.BLUE)
        val red = picture(Color.RED)
        val local = requireNotNull(NearbyProfilePhoto.received(red.encoded))
        suspend fun entries() = history.page(null, 0).filter { it.peerName == name }
        fun message(id: String) = history.recordMessage(NearbyChatMessage(id, name, "text", false, System.currentTimeMillis()))
        try {
            history.beginSession(first)
            history.updatePeerPhoto(first, blue.encoded)
            assertTrue(entries().isEmpty())
            message("one")
            withTimeout(5_000) { while (entries().firstOrNull()?.avatar == null) delay(25) }
            val id = entries().single().id
            history.beginSession(second)
            history.updatePeerPhoto(first, red.encoded)
            history.updatePeerPhoto(second, "corrupt")
            message("two")
            withTimeout(5_000) { while (entries().size != 2) delay(25) }
            val current = entries().single { it.id != id }
            assertNull(current.avatar)
            history.updatePeerPhoto(second, blue.encoded)
            withTimeout(5_000) { while (entries().single { it.id != id }.avatar == null) delay(25) }
            history.setAvatar(current.id, local)
            history.updatePeerPhoto(second, null)
            history.updatePeerPhoto(second, blue.encoded)
            message("three")
            withTimeout(5_000) { while (entries().single { it.id != id }.messageCount != 2) delay(25) }
            assertArrayEquals(local, entries().single { it.id != id }.avatar)
            assertArrayEquals(NearbyProfilePhoto.received(blue.encoded), entries().single { it.id == id }.avatar)
            assertNull(history.error.value)
        } finally { history.endSession() }
    }

    @Test fun untrustedPhotosAreRejectedBeforeHistoryUse() {
        assertNull(NearbyProfilePhoto.received("not a photo"))
        assertNull(NearbyProfilePhoto.received("A".repeat(5500)))
        assertNull(NearbyProfilePhoto.received("/9j/2Q=="))
        val oversized = Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888)
        val stream = java.io.ByteArrayOutputStream()
        try { check(oversized.compress(Bitmap.CompressFormat.JPEG, 80, stream)) } finally { oversized.recycle() }
        assertTrue(stream.size() <= NearbyHistoryStore.MAX_AVATAR_BYTES)
        assertNull(NearbyProfilePhoto.received(java.util.Base64.getEncoder().encodeToString(stream.toByteArray())))
    }

    @Test fun onlyApprovedDirectPeersCanExchangeThumbnails() {
        check(android.os.Build.MODEL.contains("sdk", true))
        val folder = File(app.cacheDir, "profile-${System.nanoTime()}").apply { check(mkdir()) }
        val own = picture(Color.BLUE)
        val incoming = picture(Color.GREEN)
        for (group in listOf(false, true)) {
            val observed = AtomicReference<String?>()
            LanHttpServer(folder, address, requireSenderApproval = true, groupMode = group,
                sharedProfile = { own }, onPeerPhoto = { _, value -> observed.set(value) }).use { host ->
                val session = host.start()
                val peer = NearbyPairing.create(session.address, session.port, session.code)
                val base = OkHttpClient()
                val client = NearbyTls.client(base, session.code)
                fun exchange(cookie: String?, modern: Boolean, expected: Int, advertised: NearbyPairing = peer): String? {
                    val req = Request.Builder().url("${peer.endpoint}/nearby/peer")
                        .apply {
                            cookie?.let { header("Cookie", it) }
                            if (modern) {
                                header(NearbyProfilePhoto.VERSION, "1")
                                header(NearbyProfilePhoto.PHOTO, incoming.encoded)
                            }
                        }.post(advertised.encoded().toRequestBody()).build()
                    return client.newCall(req).execute().use {
                        assertEquals(expected, it.code)
                        it.header(NearbyProfilePhoto.PHOTO)
                    }
                }
                val accepted = NearbyLoginClient.login(base, peer, "Own test sender", onWaiting = {
                    assertNull(exchange(null, true, 401))
                    assertNull(observed.get())
                    assertTrue(host.decideNearbySender(host.pendingNearbySenders().single().id, true))
                })
                assertEquals(!group, accepted.profileSupported)
                // Sender approval must not let a peer advertise another device's address.
                val otherHost = if (peer.host == "10.0.2.15") "10.0.2.16" else "10.0.2.15"
                assertNull(exchange(accepted.cookie, true, 400, peer.copy(host = otherHost)))
                assertNull(observed.get())
                assertNull(exchange(accepted.cookie, false, 200))
                assertNull(observed.get())
                val remote = exchange(accepted.cookie, true, 200)
                assertEquals(if (group) null else own.encoded, remote)
                assertEquals(if (group) null else incoming.encoded, observed.get())
            }
        }
        assertTrue(folder.delete())
    }

    @Test fun nonLatinLocaleTransfersFileAndChatAndStoresTheOtherPhonesPhoto() = runBlocking<Unit> {
        check(android.os.Build.MODEL.contains("sdk", true))
        val original = Locale.getDefault()
        val root = File(app.cacheDir, "locale-${System.nanoTime()}").apply { check(mkdir()) }
        val dst = File(root, "receive").apply { check(mkdir()) }
        val source = File(root, "test.txt").apply { writeText("AF هاتف 123") }
        val other = picture(Color.CYAN)
        val own = picture(Color.MAGENTA)
        val before = app.graph.uiPreferences.outgoingPhoto
        val received = AtomicReference<String?>()
        val message = AtomicReference<String?>()
        val name = "AF-${System.nanoTime()}"
        try {
            Locale.setDefault(Locale.forLanguageTag("ar-EG-u-nu-arab"))
            history.initialize(app)
            app.graph.uiPreferences.outgoingPhoto = own
            NearbyTransferController.connection.clear()
            NearbyTransferController.clearFinished()
            LanHttpServer(dst, address, requireSenderApproval = true, onNearbyMessage = message::set,
                sharedProfile = { other }, onPeerPhoto = { _, value -> received.set(value) }).use { host ->
                val session = host.start()
                val peer = NearbyPairing.create(session.address, session.port, session.code, name)
                val pairing = peer.copy(receiverName = "Sender")
                val batch = PreparedNearbyTransfer(paths = listOf(source.path), relativePaths = listOf(source.name),
                    directories = emptyList(), cleanupRootPath = null)
                NearbyTransferController.start(app, peer, batch, pairing)
                withTimeout(15_000) { while (host.pendingNearbySenders().isEmpty()) delay(50) }
                assertNull(received.get())
                assertTrue(dst.list()!!.isEmpty())
                assertTrue(host.decideNearbySender(host.pendingNearbySenders().single().id, true))
                withTimeout(20_000) {
                    while (NearbyTransferController.state.value.status in setOf(NearbyTransferStatus.STARTING, NearbyTransferStatus.RUNNING)) delay(50)
                }
                val state = NearbyTransferController.state.value
                assertEquals(state.message, NearbyTransferStatus.COMPLETED, state.status)
                assertEquals(own.encoded, received.get())
                assertArrayEquals(source.readBytes(), File(dst, source.name).readBytes())
                NearbyTransferController.sendMessage(app, "Žinutė اختبار", "Sender")
                withTimeout(12_000) {
                    while (message.get() == null || history.page(null, 0).none { it.peerName == name && it.avatar != null && it.messageCount > 0 }) delay(50)
                }
                assertEquals("Žinutė اختبار", message.get())
                val saved = history.page(null, 0).first { it.peerName == name }
                assertArrayEquals(NearbyProfilePhoto.received(other.encoded), saved.avatar)
                assertNull(history.error.value)
            }
        } finally {
            Locale.setDefault(original)
            app.graph.uiPreferences.outgoingPhoto = before
            NearbyTransferController.connection.clear()
            NearbyTransferController.clearFinished()
            NearbyChatController.endSession()
            check(root.deleteRecursively())
        }
    }
}
