package com.affilemanager.app.transfer

import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.Socket

/** Old protocol fixtures also go through TLS and an explicit per-sender approval. */
internal class ApprovedTestLink(private val server: LanHttpServer) {
    private val session = server.start()
    private val client = NearbyTls.client(OkHttpClient(), session.code)
    val port = session.port
    fun socket(): Socket = client.sslSocketFactory.createSocket()
    fun connected(): Socket = client.sslSocketFactory.createSocket(session.address, port)
    fun approve(): okhttp3.Headers {
        val login = Request.Builder().url(session.url + "login").header("X-AF-Sender-Approval", "1")
            .post(FormBody.Builder().add("code", session.code).add("client", NearbySenderApproval.clientId())
                .add("name", "Test").build()).build()
        val ticket = client.newCall(login).execute().use {
            check(it.code == 202)
            requireNotNull(it.header("X-AF-Approval-Request"))
        }
        check(server.decideNearbySender(server.pendingNearbySenders().single().id, true))
        val poll = Request.Builder().url(session.url + "nearby/approval").header("X-AF-Approval-Request", ticket)
            .post(FormBody.Builder().build()).build()
        return client.newCall(poll).execute().use {
            check(it.code == 200)
            it.headers
        }
    }
    fun cookie() = requireNotNull(approve()["Set-Cookie"]).substringBefore(';')
}
