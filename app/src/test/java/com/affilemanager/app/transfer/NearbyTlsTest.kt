package com.affilemanager.app.transfer

import okhttp3.OkHttpClient
import okhttp3.Request
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.net.InetAddress
import java.net.Socket
import javax.net.ssl.SSLException

class NearbyTlsTest {
    @get:Rule val temporary = TemporaryFolder()
    private val address = InetAddress.getByName("127.0.0.1")
    private val base = OkHttpClient()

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
