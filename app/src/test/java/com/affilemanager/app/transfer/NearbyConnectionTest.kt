package com.affilemanager.app.transfer

import org.junit.Assert.*
import org.junit.Test

class NearbyConnectionTest {
    @Test fun advertisedBatchLimitsArePeerLocalAndResetOnExpiry() {
        var time = 0L
        val connection = NearbyConnection { time }
        val first = NearbyPairing.create("192.168.1.2", 8080, "12345678." + "A".repeat(43))
        val second = first.copy(host = "192.168.1.3")
        connection.beginGroup(listOf(first, second))
        connection.remember(first, "af_session=first", expires = 100L)
        connection.setCapacity(first, "30000")
        connection.remember(second, "af_session=second", expires = 200L)
        connection.setCapacity(second, "5000")
        assertEquals(30_000, connection.capacity(first).files)
        assertEquals(5_000, connection.capacity(second).files)
        time = 101L
        assertEquals(8_000, connection.capacity(first).files)
        assertEquals(5_000, connection.capacity(second).files)
        connection.clear()
        assertEquals(8_000, connection.capacity(second).files)
    }

    @Test fun groupSessionsAreIsolatedReusedAndForgottenOnExpiryOrAnUnrelatedPeer() {
        var time = 0L
        val connection = NearbyConnection { time }
        val first = NearbyPairing.create("192.168.1.2", 8080, "12345678." + "A".repeat(43))
        val second = first.copy(host = "192.168.1.3")
        connection.beginGroup(listOf(first, second))
        connection.remember(first, "af_session=first", expires = 100L)
        connection.setQueueSupported(first, true)
        connection.remember(second, "af_session=second", expires = 200L)
        assertEquals("af_session=first", connection.cookieFor(first))
        assertEquals("af_session=second", connection.cookieFor(second))
        assertTrue(connection.supportsQueue(first))
        assertFalse(connection.supportsQueue(second))
        time = 100L
        assertNull(connection.cookieFor(first))
        assertNotNull(connection.cookieFor(second))
        connection.remember(first, "af_session=fresh", expires = 300L)
        connection.clearIfRejected(second, 403)
        assertNotNull(connection.cookieFor(first))
        assertNull(connection.cookieFor(second))
        connection.remember(first.copy(port = 8081), "af_session=unrelated")
        assertNull(connection.cookieFor(first))
        connection.clear()
        assertNull(connection.pairing())
    }
    @Test fun rejectedSessionIsForgottenWithoutClearingAnotherPeerOrRetryingFiles() {
        val connection = NearbyConnection { 0L }
        val peer = NearbyPairing.create("192.168.1.2", 8080, "12345678." + "A".repeat(43))
        connection.remember(peer, "af_session=private")
        assertFalse(connection.clearIfRejected(peer, 500))
        assertTrue(connection.clearIfRejected(peer.copy(port = 8081), 401))
        assertNotNull(connection.cookieFor(peer))
        assertTrue(connection.clearIfRejected(peer, 403))
        assertNull(connection.pairing())
        assertNull(connection.cookieFor(peer))
    }
    @Test fun repeatedBatchesReuseOnlyTheExactPeerAndExpireWithoutRenewingOnReads() {
        var time = 100L
        val connection = NearbyConnection { time }
        val peer = NearbyPairing.create("192.168.1.2", 8080, "12345678." + "A".repeat(43))
        connection.remember(peer, "af_session=private", expires = 200L)
        assertEquals("af_session=private", connection.cookieFor(peer))
        assertNull(connection.cookieFor(peer.copy(code = "87654321")))
        time = 199
        assertEquals(peer, connection.pairing())
        time = 200
        assertNull(connection.pairing())
        assertNull(connection.cookieFor(peer))
    }
    @Test fun changingPeerAndDisconnectForgetOldCredentialsWhileManualLifetimeNeedsExplicitClear() {
        var time = 0L
        val connection = NearbyConnection { time }
        val peer = NearbyPairing.create("192.168.1.2", 8080, "12345678." + "A".repeat(43))
        connection.remember(peer, "af_session=private", expires = Long.MAX_VALUE)
        connection.remember(peer.copy(port = 8081))
        assertNull(connection.cookieFor(peer.copy(port = 8081)))
        connection.clear()
        assertNull(connection.pairing())
        connection.remember(peer, "af_session=private", expires = Long.MAX_VALUE)
        time = 15 * 60_000L
        assertEquals("af_session=private", connection.cookieFor(peer))
        connection.clear()
        assertNull(connection.cookieFor(peer))
    }

    @Test fun aRemoteTimedLifetimeCannotExceedTwoHours() {
        var time = 0L
        val connection = NearbyConnection { time }
        val peer = NearbyPairing.create("192.168.1.2", 8080, "12345678." + "A".repeat(43))
        connection.remember(peer, "af_session=private", expires = Long.MAX_VALUE - 1)
        time = LanSessionDuration.MAX_TIMED_MINUTES * 60_000L - 1
        assertNotNull(connection.cookieFor(peer))
        time += 1
        assertNull(connection.cookieFor(peer))
    }
}
