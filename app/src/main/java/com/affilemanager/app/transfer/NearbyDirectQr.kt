package com.affilemanager.app.transfer

import java.security.SecureRandom

/** Only for an ephemeral group created by AF. Never part of pairing, NSD, logs or clipboard. */
internal class NearbyDirectLink private constructor(val networkName: String, val passphrase: String) {
    override fun toString() = "NearbyDirectLink(redacted)"

    fun displayPayload(payload: String): String {
        val extended = "$payload&wfd=$networkName.$passphrase"
        return if (extended.length <= NearbyPairing.MAX_PAYLOAD_LENGTH) extended else payload
    }

    companion object {
        private val pattern = Regex("DIRECT-[A-Za-z0-9]{2}-AF-[a-f0-9]{12}\\.[a-f0-9]{32}")
        fun fresh(): NearbyDirectLink {
            val random = ByteArray(23).also(SecureRandom()::nextBytes)
            val hex = random.joinToString("") { "%02x".format(java.util.Locale.ROOT, it) }
            return NearbyDirectLink("DIRECT-${hex.take(2)}-AF-${hex.substring(2, 14)}", hex.substring(14))
        }

        fun parse(payload: String): NearbyDirectLink? {
            if (payload.length > NearbyPairing.MAX_PAYLOAD_LENGTH) return null
            val data = payload.substringAfter("&wfd=", "")
            if (!pattern.matches(data)) return null
            return NearbyDirectLink(data.substringBefore('.'), data.substringAfter('.'))
        }
    }
}

/** Parse and validate the AF invitation first. Never put Wi-Fi credentials into a text field. */
internal class NearbyScan(val pairing: NearbyPairing, val group: NearbyGroupInvite?, val link: NearbyDirectLink?) {
    override fun toString() = "NearbyScan(redacted)"

    companion object {
        fun parse(payload: String): NearbyScan {
            val value = payload.trim()
            val group = if (value.startsWith("${NearbyPairing.SCHEME}://group-tls?")) NearbyGroupInvite.parse(value) else null
            val pairing = group?.organizer ?: NearbyPairing.parse(value)
            val link = NearbyDirectLink.parse(value)
            require(!value.contains("&wfd=") || link != null) { "Netinkamas susiejimo kodas" }
            return NearbyScan(pairing, group, link)
        }
    }
}
