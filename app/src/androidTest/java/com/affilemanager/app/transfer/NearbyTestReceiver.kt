package com.affilemanager.app.transfer

import java.net.InetAddress
import java.net.InetSocketAddress
import kotlin.concurrent.thread

/** For transfer-only fixtures with a single, test-owned sender. Consent UI has separate tests. */
internal fun LanHttpServer.startApprovedFixture(): LanServerSession {
    val session = start()
    check(session.scheme == "https")
    thread(isDaemon = true, name = "af-test-receiver-owner") {
        while (currentSession() === session) {
            pendingNearbySenders().firstOrNull()?.let { decideNearbySender(it.id, true) }
            Thread.sleep(25)
        }
    }
    return session
}

internal fun fixtureListener(address: InetAddress, backlog: Int): NearbyTls.Listener =
    NearbyTls.listen(requireNotNull(address.hostAddress), "12345678").also {
        it.socket.bind(InetSocketAddress(address, 0), backlog)
    }

/** In-process instrumentation only. No public receiver endpoint gives out this code. */
internal object OwnedReceiver {
    // Benchmark and its instrumentation are optimized separately. Only cross
    // their boundary with framework types, not R8-rewritten StateFlow accessors.
    private val probe = try {
        Class.forName("com.affilemanager.app.transfer.ReceiverSessionProbe")
    } catch (_: ClassNotFoundException) { null }

    private fun call(method: String, origin: String, confirm: Runnable? = null): Any = try {
        if (confirm == null) checkNotNull(probe).getMethod(method, String::class.java).invoke(null, origin)
        else checkNotNull(probe).getMethod(method, String::class.java, Runnable::class.java).invoke(null, origin, confirm)
    } catch (failure: java.lang.reflect.InvocationTargetException) {
        throw failure.targetException
    }

    @JvmStatic fun code(origin: String): String {
        if (probe != null) return call("code", origin) as String
        val state = LanTransferController.state.value
        check(state.phoneReceiver && state.url == "$origin/" && state.status == LanTransferStatus.RUNNING)
        return requireNotNull(state.code)
    }

    @JvmStatic fun sockets(origin: String) = if (probe != null) call("sockets", origin) as javax.net.ssl.SSLSocketFactory
        else NearbyTls.client(okhttp3.OkHttpClient(), code(origin)).sslSocketFactory

    @JvmStatic fun login(test: android.app.Instrumentation, origin: String): String {
        var clicked = false
        val confirm = Runnable {
            if (!clicked) {
                ReceiverConsentRuntimeVerifier.awaitDecision(test)
                ReceiverConsentRuntimeVerifier.click(test, "nearby_sender_allow")
                clicked = true
            }
        }
        if (probe != null) return call("login", origin, confirm) as String
        val uri = java.net.URI(origin)
        val pairing = NearbyPairing.create(uri.host, uri.port, code(origin))
        return NearbyLoginClient.login(okhttp3.OkHttpClient(), pairing, "Owned group sender", onWaiting = confirm::run).cookie
    }
}
