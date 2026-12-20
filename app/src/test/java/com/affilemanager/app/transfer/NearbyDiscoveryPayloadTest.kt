package com.affilemanager.app.transfer

import java.nio.charset.StandardCharsets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NearbyDiscoveryPayloadTest {
    @Test fun matchingDirectAdvertisementTakesPriorityOverTheHomeWifiAddress() {
        val host = NearbyPairing.create("192.168.49.1", 8088, "12345678." + "A".repeat(43), "Phone")
        val attributes = NearbyDiscoveryPayload.attributes(host, "Phone", "Android")
        fun resolve(owner: String?) = NearbyDiscoveryPayload.decode("AF", host.port, "192.168.0.5", attributes, owner)
        assertEquals(host.host, resolve(host.host)?.host)
        assertEquals("192.168.0.5", resolve(null)?.host)
        assertEquals("192.168.0.5", resolve("10.0.0.1")?.host)
    }

    @Test fun nonAsciiServiceLabelsFitTheDnsLimitWithoutBreakingUnicode() {
        for (name in listOf("新".repeat(40), "😀".repeat(30), "p".repeat(39) + "😀", "Phone")) {
            val label = NearbyDiscoveryPayload.serviceLabel(name)
            assertTrue(label.toByteArray(StandardCharsets.UTF_8).size <= 63)
            assertEquals(label, label.toByteArray(StandardCharsets.UTF_8).toString(StandardCharsets.UTF_8))
            assertTrue(label.startsWith("AF "))
        }
    }
    @Test fun groupDiscoveryIsOptionalAndItsUtf8MetadataRemainsBounded() {
        val pairing = NearbyPairing.create("192.168.1.20", 8088, "12345678." + "A".repeat(43), "Phone")
        val attributes = NearbyDiscoveryPayload.attributes(pairing, "Phone", "Android", "新".repeat(64))
        assertTrue(attributes.values.all { it.size <= 128 })
        val group = NearbyDiscoveryPayload.decode("AF group", 8088, "192.168.1.20", attributes)
        assertTrue(group?.groupName?.isNotBlank() == true)
        assertEquals(pairing, group?.withPrivateCode(pairing.code))
        val legacy = NearbyDiscoveryPayload.decode("AF phone", 8088, "192.168.1.20",
            NearbyDiscoveryPayload.attributes(pairing, "Phone", "Android"))
        assertNull(legacy?.groupName)
    }
    @Test
    fun advertisedPrivateReceiverRoundTripsWithoutPersistingAnything() {
        val pairing = NearbyPairing.create("192.168.1.20", 8088, "12345678." + "A".repeat(43), "My phone")
        val attributes = NearbyDiscoveryPayload.attributes(pairing, "My phone", "Samsung M13")
        val result = NearbyDiscoveryPayload.decode("AF My phone", 8088, "192.168.1.20", attributes)

        assertEquals(pairing, result?.withPrivateCode(pairing.code))
        assertEquals("My phone", result?.receiverName)
        assertEquals("Samsung M13", result?.deviceName)
        assertTrue(attributes.values.sumOf(ByteArray::size) < 512)
    }

    @Test
    fun publicOrMalformedAdvertisementsAreIgnored() {
        val valid = NearbyDiscoveryPayload.attributes(
            NearbyPairing.create("10.0.0.2", 8080, "12345678." + "A".repeat(43), "Phone"),
            "Phone",
            "Android",
        ).toMutableMap()
        valid["host"] = "203.0.113.7".toByteArray(StandardCharsets.US_ASCII)
        assertNull(NearbyDiscoveryPayload.decode("public", 8080, "203.0.113.7", valid))

        valid["code"] = "short".toByteArray(StandardCharsets.UTF_8)
        valid["host"] = "10.0.0.2".toByteArray(StandardCharsets.US_ASCII)
        assertNull(NearbyDiscoveryPayload.decode("bad-code", 8080, null, valid))
    }
}
