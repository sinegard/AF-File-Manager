package com.affilemanager.app.transfer

import org.junit.Assert.*
import org.junit.Test

class NearbyDiscoveryPrivacyTest {
    @Test fun advertisingOnlyThePublicKeyRequiresASeparatePasswordAndExplicitComparison() {
        val pin = "A".repeat(43)
        val password = "test.only.123"
        val peer = NearbyPairing.create("192.168.49.1", 8080, "$password.$pin", "Tester")
        for (group in listOf(null, "Group")) {
            val fields = NearbyDiscoveryPayload.attributes(peer, "Tester", "Android", group, manualPassword = true)
            assertFalse(fields.values.any { it.decodeToString().contains(password) })
            assertEquals(pin, fields.getValue("tls").decodeToString())
            val device = requireNotNull(NearbyDiscoveryPayload.decode("AF", 8080, peer.host, fields))
            assertEquals(group, device.groupName)
            assertTrue(runCatching { device.withPassword(password, null) }.isFailure)
            assertTrue(runCatching { device.withPassword(password, "different") }.isFailure)
            assertTrue(runCatching { device.withPassword("short", pin) }.isFailure)
            assertNull(NearbyDiscoveryPayload.decode("AF", 8080, peer.host, fields + ("tls" to "invalid".toByteArray())))
            assertEquals(peer, device.withPassword(password, pin))
            assertEquals(peer, device.copy(certificatePin = "B".repeat(42) + "A").withPrivateCode(peer.code))
            assertEquals("0000 0000 0000 0000", NearbyTls.comparisonLabel(pin))
        }
        assertFalse("tls" in NearbyDiscoveryPayload.attributes(peer, "Tester", "Android"))
    }

    @Test fun tileNeverClaimsOtherTransfers() {
        val direct = LanTransferState(status = LanTransferStatus.RUNNING, phoneReceiver = true, directReceive = true)
        fun mode(lan: LanTransferState, sender: Boolean = false) = nearbyTileMode(lan, WifiDirectState(), sender)
        assertEquals(NearbyTileMode.OCCUPIED, mode(direct.copy(groupMode = true)))
        assertEquals(NearbyTileMode.OCCUPIED, mode(direct.copy(directReceive = false)))
        assertEquals(NearbyTileMode.OCCUPIED, mode(direct.copy(protocol = LanTransferProtocol.FTP)))
        assertEquals(NearbyTileMode.OCCUPIED, mode(LanTransferState(), true))
        assertEquals(NearbyTileMode.STARTING, mode(direct.copy(status = LanTransferStatus.STARTING)))
        assertEquals(NearbyTileMode.RECEIVING, mode(direct))
        assertEquals(NearbyTileMode.READY, mode(LanTransferState()))
    }

    @Test fun discoveryNeverPublishesAConnectionCredential() {
        val peer = NearbyPairing.create("192.168.1.20", 8080, "fixture-private-code." + "A".repeat(43), "Owned phone")
        val fields = NearbyDiscoveryPayload.attributes(peer, "Owned phone", "Android")
        assertFalse(fields.keys.any { it.lowercase() in setOf("code", "cookie", "token", "password", "pairing") })
        assertFalse(fields.values.any { it.contentEquals(peer.code.toByteArray()) })
    }

    @Test fun legacySecretBearingAdvertisementsAndNewAdvertisementsWithHiddenCredentialsAreRejected() {
        val peer = NearbyPairing.create("192.168.1.20", 8080, "fixture-private-code." + "A".repeat(43), "Owned phone")
        val public = NearbyDiscoveryPayload.attributes(peer, "Owned phone", "Android")
        for (key in listOf("code", "CoOkIe", "token", "password", "pairing")) {
            assertNull(NearbyDiscoveryPayload.decode("AF owned", 8080, peer.host, public + (key to peer.code.toByteArray())))
        }
        assertNull(NearbyDiscoveryPayload.decode("AF old", 8080, peer.host, public + ("v" to "1".toByteArray())))
        assertNull(NearbyDiscoveryPayload.decode("AF old", 8080, peer.host, public + ("v" to "2".toByteArray())))
    }
}
