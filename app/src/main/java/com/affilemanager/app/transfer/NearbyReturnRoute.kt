package com.affilemanager.app.transfer

import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** Pick the private local endpoint facing this particular peer, not the default mobile route. */
internal object NearbyReturnRoute {
    data class Interface(val ip: String, val prefix: Int, val direct: Boolean)

    fun select(host: String, routed: String?, interfaces: List<Interface>, directOwner: String?): String? {
        if (!NearbyPairing.isPrivateIpv4(host)) return null
        val local = interfaces.filter { NearbyPairing.isPrivateIpv4(it.ip) }
        // Two instances on one device can share a subnet across Wi-Fi and Ethernet.
        // For a local destination the socket's source is the destination itself.
        if (directOwner != host && routed == host && local.any { it.ip == host && !it.direct }) return host
        val matching = local.filter {
            it.ip != host && it.prefix in 1..30 &&
                ((bits(it.ip) xor bits(host)) ushr (32 - it.prefix)) == 0
        }
        if (directOwner == host) {
            matching.singleOrNull { it.direct }?.let { return it.ip }
            return matching.singleOrNull()?.ip ?: matching.find { it.ip == routed }?.ip
        }
        return matching.find { it.ip == routed }?.ip ?: matching.singleOrNull()?.ip ?:
            local.find { it.ip == routed && !it.direct }?.ip
    }

    private fun bits(address: String) = address.split('.').fold(0) { n, part -> (n shl 8) or part.toInt() }

    suspend fun address(peer: NearbyPairing): String = withContext(Dispatchers.IO) {
        require(NearbyPairing.isPrivateIpv4(peer.host)) { "Gavimo adresas turi būti privatus IPv4 adresas" }
        repeat(16) { attempt ->
            if (attempt > 0) delay(250)
            val wifi = WifiDirectController.state.value
            val owner = wifi.groupOwnerAddress.takeIf { wifi.status == WifiDirectStatus.CONNECTED && !wifi.isGroupOwner }
            val local = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty().filter {
                runCatching { it.isUp && !it.isLoopback }.getOrDefault(false)
            }.flatMap { network ->
                network.interfaceAddresses.mapNotNull { address ->
                    val ip = (address.address as? Inet4Address)?.hostAddress ?: return@mapNotNull null
                    Interface(ip, address.networkPrefixLength.toInt(), network.name.contains("p2p", true))
                }
            }
            val routed = runCatching {
                DatagramSocket().use { socket ->
                    socket.connect(InetAddress.getByName(peer.host), peer.port)
                    socket.localAddress.hostAddress
                }
            }.getOrNull()
            select(peer.host, routed, local, owner)?.let { return@withContext it }
        }
        error("Privatus Wi-Fi arba Ethernet IPv4 adresas nerastas")
    }
}
