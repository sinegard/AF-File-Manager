package com.affilemanager.app.transfer

import okhttp3.OkHttpClient
import okhttp3.Request
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.net.InetAddress
import java.net.Socket
import java.util.Locale
import javax.net.ssl.SSLException

class NearbyTlsTest {
    @get:Rule val temporary = TemporaryFolder()
    private val address = InetAddress.getByName("127.0.0.1")
    private val base = OkHttpClient()

    @Test fun allAfLanguagesUseGregorianDatesIncludingTheGeneralizedTimeBoundary() {
        val original = Locale.getDefault(Locale.Category.FORMAT)
        val now = java.time.Instant.parse("2049-12-17T12:34:56Z").toEpochMilli()
        try {
            for (tag in com.affilemanager.app.ui.localization.AppLanguageManager.SUPPORTED_LANGUAGE_TAGS) {
                Locale.setDefault(Locale.Category.FORMAT, Locale.forLanguageTag(tag))
                val leaf = nearbySessionCertificate("192.168.10.20", now).certificate
                assertEquals(tag, now - 86_400_000, leaf.notBefore.time)
                assertEquals(tag, now + 30L * 86_400_000, leaf.notAfter.time)
            }
        } finally {
            Locale.setDefault(Locale.Category.FORMAT, original)
        }
    }

    @Test fun nonLatinDigitsDoNotChangeCertificateValidityOrTheProcessLocale() {
        val original = Locale.getDefault()
        val format = Locale.getDefault(Locale.Category.FORMAT)
        val display = Locale.getDefault(Locale.Category.DISPLAY)
        try {
            for (tag in listOf("ar-EG", "fa-IR", "bn-BD", "en-US-u-nu-arab", "th-TH-u-ca-buddhist", "lt-LT", "en-US")) {
                val locale = Locale.forLanguageTag(tag)
                Locale.setDefault(locale)
                val leaf = nearbySessionCertificate("127.0.0.1").certificate
                leaf.verify(leaf.publicKey)
                leaf.checkValidity()
                assertEquals(31L * 86_400_000, leaf.notAfter.time - leaf.notBefore.time)
                assertEquals("EC", leaf.publicKey.algorithm)
                assertTrue(leaf.subjectAlternativeNames.any { row -> row[0] == 7 && row[1] == "127.0.0.1" })
                LanHttpServer(temporary.newFolder(), address, requireSenderApproval = true).use { server ->
                    val session = server.start()
                    val request = Request.Builder().url(session.url).build()
                    NearbyTls.client(base, session.code).newCall(request).execute().use {
                        assertEquals(tag, 401, it.code)
                        assertNotNull(it.handshake)
                    }
                    assertEquals(locale, Locale.getDefault())
                    assertEquals(locale, Locale.getDefault(Locale.Category.FORMAT))
                }
            }
        } finally {
            Locale.setDefault(original)
            Locale.setDefault(Locale.Category.FORMAT, format)
            Locale.setDefault(Locale.Category.DISPLAY, display)
        }
    }

    @Test fun onlyCanonicalSha256PinsAreAccepted() {
        val encoder = java.util.Base64.getUrlEncoder().withoutPadding()
        val prefix = "example.secret."
        for (byte in 0..255) {
            val pin = encoder.encodeToString(ByteArray(32) { byte.toByte() })
            assertTrue(NearbyTls.hasPin(prefix + pin))
        }
        val pin = encoder.encodeToString(ByteArray(32))
        assertFalse(NearbyTls.hasPin(prefix + pin.dropLast(1) + "B"))
        assertFalse(NearbyTls.hasPin(prefix + pin + "="))
        assertFalse(NearbyTls.hasPin(prefix + pin.drop(1)))
        assertFalse(NearbyTls.hasPin(pin))
        assertFalse(NearbyTls.hasPin(prefix + " ".repeat(43)))
    }

    @Test fun previousCertificateAndPlaintextNeverReachLoginOrConsent() {
        val root = temporary.newFolder()
        fun server() = LanHttpServer(root, address, requireSenderApproval = true, requestedCode = "same-test-code")
        val previous = server().use { it.start().code }
        server().use { receiver ->
            val session = receiver.start()
            assertNotEquals(previous, session.code)
            assertThrows(IllegalArgumentException::class.java) { NearbyTls.client(base, "same-test-code") }
            val request = Request.Builder().url(session.url).build()
            assertThrows(SSLException::class.java) { NearbyTls.client(base, previous).newCall(request).execute().close() }
            Socket(address, session.port).use { socket ->
                socket.soTimeout = 3000
                socket.getOutputStream().write("GET / HTTP/1.1\r\nHost: localhost\r\n\r\n".toByteArray())
                val first = try { socket.getInputStream().read() } catch (_: java.net.SocketException) { -1 }
                assertTrue(first == -1 || first == 21) // closed or TLS alert, never HTTP
            }
            NearbyTls.client(base, session.code).newCall(request).execute().use {
                assertNotNull(it.handshake)
                assertEquals(401, it.code)
            }
            assertTrue(receiver.pendingNearbySenders().isEmpty())
            assertTrue(root.list()!!.isEmpty())
        }
    }

    @Test fun browserShareDoesNotExposePhoneRoutes() {
        LanHttpServer(temporary.newFolder(), address).use { server ->
            val session = server.start()
            assertEquals("http", session.scheme)
            val request = Request.Builder().url(session.url + "nearby/group/members").build()
            base.newCall(request).execute().use { assertEquals(403, it.code) }
        }
    }
}
