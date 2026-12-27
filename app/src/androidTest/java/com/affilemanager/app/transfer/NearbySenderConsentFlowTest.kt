package com.affilemanager.app.transfer

import androidx.test.ext.junit.rules.ActivityScenarioRule
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.core.app.ApplicationProvider
import com.affilemanager.app.AFFileManagerApplication
import com.affilemanager.app.MainActivity
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.net.Inet4Address
import java.net.NetworkInterface

class NearbySenderConsentFlowTest {
    @get:Rule val screen = ActivityScenarioRule(MainActivity::class.java)
    private val app get() = ApplicationProvider.getApplicationContext<AFFileManagerApplication>()

    @Test fun actualSenderAndReceiverWaitForTheOwnerThenTransferAnExactFile() = exercise(allow = true)
    @Test fun rejectingTheActualSenderEndsItsWaitWithoutUploadingOrStagingAnything() = exercise(allow = false)

    @Test fun incorrectGroupCodeCanBeCorrectedWithoutRestartingTheMemberListener() = runBlocking<Unit> {
        check(android.os.Build.MODEL.contains("sdk", true))
        val root = File(app.cacheDir, "group-retry-${System.nanoTime()}").apply { check(mkdir()) }
        val address = NetworkInterface.getNetworkInterfaces().toList().flatMap { it.inetAddresses.toList() }
            .first { it is Inet4Address && it.isSiteLocalAddress }
        try {
            LanHttpServer(root, address, groupMode = true, requireSenderApproval = true).use { host ->
                val session = host.start()
                val organizer = NearbyPairing.create(session.address, session.port, session.code)
                val invite = NearbyGroupInvite(organizer, "Owned group")
                val wrong = organizer.copy(code = "wrong-local." + session.code.substringAfterLast('.'))
                LanTransferController.start(app, root.path, phoneReceiver = true, groupMode = true,
                    bindAddress = session.address, joinInvite = invite.copy(organizer = wrong))
                withTimeout(20_000) {
                    while (NearbyGroupController.state.value.status != NearbyGroupStatus.ERROR) delay(50)
                }
                assertTrue(host.pendingNearbySenders().isEmpty())
                val lan = LanTransferController.state.value
                val own = requireNotNull(NearbyGroupController.state.value.retryListener(lan, root.path))
                NearbyGroupController.join(invite, own)
                withTimeout(15_000) { while (host.pendingNearbySenders().isEmpty()) delay(50) }
                assertEquals(NearbyGroupStatus.JOINING, NearbyGroupController.state.value.status)
                assertTrue(host.decideNearbySender(host.pendingNearbySenders().single().id, true))
                withTimeout(20_000) {
                    while (NearbyGroupController.state.value.status == NearbyGroupStatus.JOINING) delay(50)
                }
                assertEquals(NearbyGroupStatus.JOINED, NearbyGroupController.state.value.status)
                assertEquals(lan.receiveSessionId, LanTransferController.state.value.receiveSessionId)
                assertEquals(2, NearbyGroupController.state.value.members.size)
            }
        } finally {
            NearbyGroupController.leave()
            LanTransferController.stop(app)
            withTimeout(10_000) { while (LanTransferController.state.value.status == LanTransferStatus.RUNNING) delay(25) }
            check(root.deleteRecursively())
        }
    }

    private fun exercise(allow: Boolean) = runBlocking<Unit> {
        check(android.os.Build.MODEL.contains("sdk", true))
        val fixture = File(app.cacheDir, "consent-flow-${System.nanoTime()}").apply { check(mkdir()) }
        val source = File(fixture, "source.txt").apply { writeText("actual AF sender to actual AF receiver, explicit owner consent") }
        val destination = File(fixture, "receive").apply { check(mkdir()) }
        val address = NetworkInterface.getNetworkInterfaces().toList().flatMap { it.inetAddresses.toList() }
            .first { it is Inet4Address && it.isSiteLocalAddress }.hostAddress!!
        var prepared: PreparedNearbyTransfer? = null
        try {
            NearbyTransferController.connection.clear(); NearbyTransferController.clearFinished()
            LanTransferController.start(app, destination.path, options = LanTransferOptions(password = "owned-flow-code"),
                bindAddress = address, phoneReceiver = true)
            withTimeout(15_000) { while (LanTransferController.state.value.status !in setOf(LanTransferStatus.RUNNING, LanTransferStatus.ERROR)) delay(25) }
            val receiver = LanTransferController.state.value
            assertEquals(receiver.message, LanTransferStatus.RUNNING, receiver.status)
            val uri = java.net.URI(receiver.url!!)
            assertEquals("https", uri.scheme)
            prepared = app.graph.nearbySources.prepareLocalPaths(listOf(source.path)).getOrThrow()
            val paired = NearbyPairing.create(uri.host, uri.port, requireNotNull(receiver.code))
            assertTrue(receiver.manualPassword)
            val fields = NearbyDiscoveryPayload.attributes(paired, paired.receiverName, "Android",
                manualPassword = receiver.manualPassword)
            val device = requireNotNull(NearbyDiscoveryPayload.decode("AF", uri.port, uri.host, fields))
            val selected = device.withPassword("owned-flow-code", paired.code.substringAfterLast('.'))
            assertEquals(paired, selected)
            NearbyTransferController.start(app, selected, prepared)
            val instrumentation = InstrumentationRegistry.getInstrumentation()
            ReceiverConsentRuntimeVerifier.awaitDecision(instrumentation)
            delay(1200)
            assertTrue(destination.list()!!.isEmpty())
            assertTrue(NearbyTransferController.state.value.message.orEmpty().contains("patvirtinimo"))
            ReceiverConsentRuntimeVerifier.click(instrumentation, if (allow) "nearby_sender_allow" else "nearby_sender_deny")
            withTimeout(25_000) { while (NearbyTransferController.state.value.status in setOf(NearbyTransferStatus.STARTING, NearbyTransferStatus.RUNNING)) delay(25) }
            val finished = NearbyTransferController.state.value
            assertEquals(finished.message, if (allow) NearbyTransferStatus.COMPLETED else NearbyTransferStatus.ERROR, finished.status)
            if (allow) assertEquals(source.readText(), File(destination, source.name).readText()) else assertTrue(destination.list()!!.isEmpty())
            assertEquals("actual AF sender to actual AF receiver, explicit owner consent", source.readText())
        } finally {
            LanTransferController.stop(app)
            withTimeout(10_000) { while (LanTransferController.state.value.status == LanTransferStatus.RUNNING) delay(25) }
            NearbyTransferController.connection.clear(); NearbyTransferController.clearFinished()
            prepared?.let { app.graph.nearbySources.discard(it) }
            check(fixture.deleteRecursively())
        }
    }
}
