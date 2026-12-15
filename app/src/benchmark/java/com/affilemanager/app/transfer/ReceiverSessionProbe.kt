package com.affilemanager.app.transfer

import androidx.annotation.Keep
import okhttp3.OkHttpClient
import java.net.URI

/** In-process boundary for the isolated optimized harness. Never compiled into release. */
@Keep
object ReceiverSessionProbe {
    private val client = OkHttpClient()

    @JvmStatic fun code(origin: String): String {
        val state = LanTransferController.state.value
        check(state.phoneReceiver && state.url == "$origin/" && state.status == LanTransferStatus.RUNNING)
        return checkNotNull(state.code)
    }

    @JvmStatic fun sockets(origin: String) = NearbyTls.client(client, code(origin)).sslSocketFactory

    @JvmStatic fun login(origin: String, confirm: Runnable): String {
        val uri = URI(origin)
        val pairing = NearbyPairing.create(uri.host, uri.port, code(origin))
        return NearbyLoginClient.login(client, pairing, "Owned group sender", onWaiting = confirm::run).cookie
    }
}
