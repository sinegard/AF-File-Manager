package com.affilemanager.app.transfer

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.affilemanager.app.model.EntryKind
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.net.Inet4Address
import java.net.NetworkInterface
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.nio.file.Files
import java.util.UUID

class NearbyReceiveDestinationSafetyAndroidTest {
    @Test fun aTypeDestinationRejectsAnExistingParentAlias() = withFixture { base, typed, victim ->
        val alias = File(typed, "batch")
        Files.createSymbolicLink(alias.toPath(), victim.toPath())
        try {
            val result = runCatching { NearbyReceiveDestinations(base, mapOf(EntryKind.DOCUMENT to typed)).directory("batch", "payload.txt") }
            assertTrue("Type routing silently followed an unselected directory", result.isFailure)
            assertEquals("unselected", File(victim, "marker.txt").readText())
        } finally { Files.deleteIfExists(alias.toPath()) }
    }

    @Test fun aTypeDestinationCannotCreateAChildThroughAParentAlias() = withFixture { base, typed, victim ->
        val alias = File(typed, "batch")
        Files.createSymbolicLink(alias.toPath(), victim.toPath())
        try {
            val result = runCatching { NearbyReceiveDestinations(base, mapOf(EntryKind.DOCUMENT to typed)).directory("batch/new-folder", "payload.txt") }
            assertFalse("Type routing created an unselected referent's child", File(victim, "new-folder").exists())
            assertTrue(result.isFailure)
        } finally { Files.deleteIfExists(alias.toPath()) }
    }

    @Test fun aBrokenTypeDestinationAliasDoesNotCreateItsMissingReferent() = withFixture { base, typed, _ ->
        val alias = File(typed, "batch")
        val missing = File(typed, "missing-referent")
        Files.createSymbolicLink(alias.toPath(), missing.toPath())
        try {
            val result = runCatching { NearbyReceiveDestinations(base, mapOf(EntryKind.DOCUMENT to typed)).directory("batch/child", "payload.txt") }
            assertFalse("Type routing created a broken alias's referent", missing.exists())
            assertTrue(result.isFailure)
        } finally { Files.deleteIfExists(alias.toPath()) }
    }

    @Test fun aQueuedUploadRejectsAnAliasInItsTypeDestination() = queuedUpload(true)
    @Test fun anOrdinaryQueuedUploadReachesItsSelectedTypeDestination() = queuedUpload(false)

    private fun queuedUpload(aliasTarget: Boolean) = withFixture { base, typed, victim ->
        check(File(base, "batch").mkdir())
        val alias = File(typed, "batch")
        if (aliasTarget) Files.createSymbolicLink(alias.toPath(), victim.toPath())
        val batch = UUID.randomUUID().toString()
        val payload = "received bytes".toByteArray()
        try {
            val address = NetworkInterface.getNetworkInterfaces().toList().flatMap { it.inetAddresses.toList() }
                .first { it is Inet4Address && it.isSiteLocalAddress }
            LanHttpServer(base, address, requireSenderApproval = true,
                receiveDestinations = mapOf(EntryKind.DOCUMENT to typed)).use { server ->
                val session = server.startApprovedFixture()
                val peer = NearbyPairing.create(session.address, session.port, session.code)
                val baseClient = OkHttpClient.Builder().followRedirects(false).build()
                val cookie = NearbyLoginClient.login(baseClient, peer, "Own test sender").cookie
                val client = NearbyTls.client(baseClient, peer.code)
                fun post(path: String, data: ByteArray): Int {
                    val request = Request.Builder().url(peer.endpoint.trimEnd('/') + path)
                        .header("Cookie", cookie).header("X-AF-Batch-ID", batch)
                        .post(data.toRequestBody()).build()
                    return client.newCall(request).execute().use { it.code }
                }
                val manifest = NearbyTransferManifest.encode(listOf(TransferFileProgress("batch/payload.txt", payload.size.toLong())))
                assertEquals(200, post("/nearby/manifest", manifest))
                val status = post("/upload?dir=batch&name=payload.txt&fileIndex=1&fileCount=1", payload)
                assertEquals("unselected", File(victim, "marker.txt").readText())
                if (aliasTarget) {
                    assertFalse("Authenticated upload wrote into an unselected referent", File(victim, "payload.txt").exists())
                    assertTrue("Alias upload was not visibly rejected: $status", status in 400..499)
                    assertTrue(Files.isSymbolicLink(alias.toPath()))
                } else {
                    assertEquals(201, status)
                    assertArrayEquals(payload, File(typed, "batch/payload.txt").readBytes())
                    assertFalse(File(base, "batch/payload.txt").exists())
                }
                assertFalse(typed.walkTopDown().any { !Files.isSymbolicLink(it.toPath()) && it.name.startsWith(".af-upload-") })
            }
        } finally { if (aliasTarget) Files.deleteIfExists(alias.toPath()) }
    }

    private fun withFixture(block: (File, File, File) -> Unit) {
        check(android.os.Build.MODEL.contains("sdk", ignoreCase = true))
        val context = ApplicationProvider.getApplicationContext<Context>()
        val root = File(context.cacheDir, "receive-route-${UUID.randomUUID()}").apply { check(mkdir()) }
        val base = File(root, "base").apply { check(mkdir()) }
        val typed = File(root, "typed").apply { check(mkdir()) }
        val victim = File(typed, "unselected").apply { check(mkdir()) }
        File(victim, "marker.txt").writeText("unselected")
        try { block(base, typed, victim) } finally {
            assertEquals("unselected", File(victim, "marker.txt").readText())
            check(root.deleteRecursively())
        }
    }
}
