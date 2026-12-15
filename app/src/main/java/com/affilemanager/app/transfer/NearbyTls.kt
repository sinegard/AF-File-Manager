package com.affilemanager.app.transfer

import okhttp3.ConnectionSpec
import okhttp3.OkHttpClient
import okhttp3.tls.HandshakeCertificates
import okhttp3.tls.HeldCertificate
import java.net.Proxy
import java.security.MessageDigest
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import java.util.Base64
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLServerSocket
import javax.net.ssl.X509TrustManager

/** The out-of-band code binds a private login secret to this receiver session's certificate.
 * Neither part is obtained from the network discovery response. */
internal object NearbyTls {
    const val PROTOCOL_LABEL = "AF ↔ AF · HTTPS (TLS 1.2+)"
    private const val PIN_LENGTH = 43 // SHA-256, base64url without padding
    const val MAX_CODE_LENGTH = LanTransferOptions.MAX_PASSWORD_LENGTH + 1 + PIN_LENGTH
    // A SHA-256 pin has 256 bits. In base64url the last two padding bits must be zero.
    private val pinPattern = Regex("[A-Za-z0-9_-]{42}[AEIMQUYcgkosw048]")

    class Listener(val socket: SSLServerSocket, val code: String)

    fun listen(address: String, secret: String): Listener {
        val now = System.currentTimeMillis()
        val key = HeldCertificate.Builder().ecdsa256().commonName("AF File Manager")
            .addSubjectAlternativeName(address)
            .validityInterval(now - TimeUnit.DAYS.toMillis(1), now + TimeUnit.DAYS.toMillis(30))
            .build()
        val credentials = HandshakeCertificates.Builder().heldCertificate(key).build()
        val socket = credentials.sslContext().serverSocketFactory.createServerSocket() as SSLServerSocket
        socket.enabledProtocols = socket.supportedProtocols.filter { it == "TLSv1.3" || it == "TLSv1.2" }.toTypedArray()
        val pin = Base64.getUrlEncoder().withoutPadding().encodeToString(digest(key.certificate))
        return Listener(socket, "$secret.$pin")
    }

    private fun digest(certificate: X509Certificate) = MessageDigest.getInstance("SHA-256").digest(certificate.encoded)

    fun hasPin(code: String): Boolean {
        val separator = code.length - PIN_LENGTH - 1
        return separator in LanTransferOptions.MIN_PASSWORD_LENGTH..LanTransferOptions.MAX_PASSWORD_LENGTH &&
            code[separator] == '.' && pinPattern.matches(code.substring(separator + 1))
    }

    private class SessionTrust(private val pin: ByteArray) : X509TrustManager {
        override fun checkClientTrusted(chain: Array<out X509Certificate>, authType: String): Unit =
            throw CertificateException("Client certificates not supported")
        override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
        override fun checkServerTrusted(chain: Array<out X509Certificate>, authType: String) {
            val leaf = chain.singleOrNull() ?: throw CertificateException("Expected one receiver certificate")
            if (!MessageDigest.isEqual(pin, digest(leaf))) throw CertificateException("Wrong receiver certificate")
            leaf.checkValidity()
        }
    }

    // Reuse TLS sessions for multi-file transfers. Never retain the login code in the cache.
    private val clients = LinkedHashMap<Pair<OkHttpClient, String>, OkHttpClient>(16, 0.75f, true)

    @Synchronized fun client(base: OkHttpClient, code: String): OkHttpClient {
        require(hasPin(code)) { "Netinkamas vienkartinis kodas" }
        val pin = code.substringAfterLast('.')
        return clients.getOrPut(base to pin) {
            val trust = SessionTrust(Base64.getUrlDecoder().decode(pin))
            val context = SSLContext.getInstance("TLS").apply { init(null, arrayOf(trust), null) }
            // Keep OkHttp's IP/SAN verification in addition to the session pin.
            base.newBuilder().sslSocketFactory(context.socketFactory, trust)
                .connectionSpecs(listOf(ConnectionSpec.MODERN_TLS)).proxy(Proxy.NO_PROXY)
                .followRedirects(false).followSslRedirects(false).build()
        }.also { if (clients.size > 16) clients.remove(clients.keys.first()) }
    }
}
