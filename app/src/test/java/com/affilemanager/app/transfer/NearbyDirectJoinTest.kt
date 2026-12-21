package com.affilemanager.app.transfer

import org.junit.Assert.*
import org.junit.Test

class NearbyDirectJoinTest {
    private val host = NearbyPairing.create("192.168.49.1", 8090, "testonly." + "A".repeat(43), "Tester")
    private val group = NearbyGroupInvite(host, "Local")

    @Test fun directCredentialsAreFreshAndOnlyInTheScreenCode() {
        val first = NearbyDirectLink.fresh()
        val second = NearbyDirectLink.fresh()
        assertNotEquals(first.networkName, second.networkName)
        assertNotEquals(first.passphrase, second.passphrase)
        for (base in listOf(host.encoded(), group.encoded())) {
            val payload = first.displayPayload(base)
            val scan = NearbyScan.parse(payload)
            assertEquals(host, scan.pairing)
            assertEquals(first.networkName, scan.link!!.networkName)
            assertTrue(first.passphrase == scan.link!!.passphrase)
            assertEquals(base, scan.group?.encoded() ?: scan.pairing.encoded())
            assertNull(NearbyScan.parse(base).link)
            assertFalse(listOf(base, scan.toString(), first.toString()).any { first.passphrase in it })
            assertTrue(runCatching { NearbyScan.parse(payload + "&wfd=invalid") }.isFailure)
            assertTrue(runCatching { NearbyScan.parse(payload.replace(host.host, "203.0.113.1")) }.isFailure)
            assertTrue(runCatching { NearbyScan.parse(payload.dropLast(4)) }.isFailure)
            assertTrue(runCatching { NearbyScan.parse(payload.replace(first.networkName, "HomeNetwork")) }.isFailure)
        }
        val ad = NearbyDiscoveryPayload.attributes(host, "Tester", "Test phone", group.groupName)
        assertFalse(ad.values.any { first.passphrase in it.decodeToString() || host.code in it.decodeToString() })
        assertEquals(host, NearbyPairing.parse(first.displayPayload(host.encoded())))
        assertEquals(group, NearbyGroupInvite.parse(first.displayPayload(group.encoded())))
    }

    @Test fun discoveryAcceptsThePrivateCodeOrTheRightFullInviteOnly() {
        val device = NearbyDiscoveredDevice("AF", host.receiverName, "Device", host.host, host.port)
        assertEquals(host, device.withPrivateCode(host.code))
        assertEquals(host, device.withPrivateCode(host.encoded()))
        assertEquals(host, device.copy(groupName = group.groupName).withPrivateCode(group.encoded()))
        assertTrue(runCatching { device.withPrivateCode(group.encoded()) }.isFailure)
        assertTrue(runCatching { device.copy(port = 8081).withPrivateCode(host.encoded()) }.isFailure)
        assertTrue(runCatching { device.copy(host = "10.0.0.4").withPrivateCode(host.encoded()) }.isFailure)
        assertTrue(runCatching { device.withPrivateCode("testonly") }.isFailure)
    }

    @Test fun localPeerKeepsTheSocketSourceWithTwoInterfacesOnTheSameSubnet() {
        val ethernet = NearbyReturnRoute.Interface("10.0.2.15", 24, false)
        val wifi = NearbyReturnRoute.Interface("10.0.2.16", 24, false)
        for (interfaces in listOf(listOf(ethernet, wifi), listOf(wifi, ethernet))) {
            for (source in interfaces) {
                assertEquals(source.ip, NearbyReturnRoute.select(source.ip, source.ip, interfaces, null))
                assertEquals(source.ip, NearbyReturnRoute.select(source.ip, source.ip, listOf(source), null))
                assertEquals(source.ip, NearbyReturnRoute.select("10.0.2.17", source.ip, interfaces, null))
            }
        }
    }

    @Test fun localPeerRequiresAnAssignedOrdinaryAddressAndDoesNotOverrideDirect() {
        val local = NearbyReturnRoute.Interface(host.host, 24, false)
        val link = NearbyReturnRoute.Interface("192.168.49.72", 24, true)
        assertNull(NearbyReturnRoute.select(host.host, host.host, emptyList(), null))
        assertNull(NearbyReturnRoute.select(host.host, host.host, listOf(local.copy(direct = true)), null))
        assertNull(NearbyReturnRoute.select(host.host, null, listOf(local), null))
        assertEquals(link.ip, NearbyReturnRoute.select(host.host, host.host, listOf(local, link), host.host))
        assertEquals(link.ip, NearbyReturnRoute.select(host.host, link.ip, listOf(local, link), null))
    }

    @Test fun anUnrelatedRouteOrPublicAddressNeverReplacesTheGroupInterface() {
        val home = NearbyReturnRoute.Interface("192.168.0.2", 24, false)
        val link = NearbyReturnRoute.Interface("192.168.49.72", 24, true)
        val public = NearbyReturnRoute.Interface("203.0.113.15", 28, false)
        val all = listOf(home, link, public)
        assertEquals(link.ip, NearbyReturnRoute.select(host.host, public.ip, all, host.host))
        assertEquals(link.ip, NearbyReturnRoute.select(host.host, home.ip, all, host.host))
        assertEquals(link.ip, NearbyReturnRoute.select(host.host, null, all, host.host))
        assertNull(NearbyReturnRoute.select(host.host, home.ip, listOf(home), host.host))
        assertNull(NearbyReturnRoute.select(public.ip, home.ip, all, null))
        assertEquals(home.ip, NearbyReturnRoute.select("192.168.0.5", home.ip, all, null))
        assertNull(NearbyReturnRoute.select("10.0.0.5", public.ip, all, null))
        assertNull(NearbyReturnRoute.select(host.host, null, listOf(link.copy(prefix = 30)), host.host))
    }

    @Test fun retryCannotReuseAChangedListenerOrInterruptOtherTransfers() {
        val own = host.copy(host = "192.168.49.2")
        val state = NearbyGroupState(NearbyGroupStatus.ERROR, group.groupName, own, host)
        val lan = LanTransferState(LanTransferStatus.RUNNING, "/owned", url = own.endpoint, code = own.code,
            groupMode = true, phoneReceiver = true)
        assertEquals(own, state.retryListener(lan, "/owned"))
        for (changed in listOf(lan.copy(groupMode = false), lan.copy(phoneReceiver = false),
            lan.copy(code = "changed"), lan.copy(url = host.endpoint), lan.copy(rootPath = "/different"),
            lan.copy(readOnly = true), lan.copy(protocol = LanTransferProtocol.FTP),
            lan.copy(status = LanTransferStatus.STARTING))) {
            assertNull(state.retryListener(changed, "/owned"))
        }
        assertNull(state.copy(status = NearbyGroupStatus.JOINED).retryListener(lan, "/owned"))
    }

    @Test fun protectedSourceRecognitionDoesNotDependOnSelectingAChildFirst() {
        for (root in listOf("/storage/emulated/0", "/storage/1234-ABCD")) {
            assertTrue(NearbyAndroidSource.matches("$root/Android"))
            assertTrue(NearbyAndroidSource.restrictedRoot("$root/Android/data"))
            assertTrue(NearbyAndroidSource.restrictedRoot("$root/Android/obb/"))
            assertTrue(NearbyAndroidSource.isProtected("$root/Android/data/sample/files"))
            assertFalse(NearbyAndroidSource.isProtected("$root/Android/database"))
            assertFalse(NearbyAndroidSource.matches("$root/Android/media"))
            assertFalse(NearbyAndroidSource.matches("$root/Downloads/Android/data"))
        }
    }
}
