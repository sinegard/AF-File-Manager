package com.affilemanager.app.transfer

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.util.Base64

/** Snapshot at opt-in. The URI, source image and its metadata never enter the protocol. */
class NearbyProfilePhoto private constructor(internal val encoded: String) {
    override fun toString() = "NearbyProfilePhoto(redacted)"

    internal companion object {
        const val VERSION = "x-af-profile-version"
        const val PHOTO = "x-af-profile-photo"
        private const val MAX_LENGTH = (NearbyHistoryStore.MAX_AVATAR_BYTES + 2) / 3 * 4

        fun share(bitmap: Bitmap): NearbyProfilePhoto? = NearbyHistoryAvatar.thumbnail(bitmap)?.let {
            NearbyProfilePhoto(Base64.getEncoder().encodeToString(it))
        }

        fun restore(value: String): NearbyProfilePhoto? =
            if (decode(value) != null) NearbyProfilePhoto(value) else null

        private fun decode(value: String): ByteArray? {
            if (value.length !in 4..MAX_LENGTH) return null
            val bytes = try { Base64.getDecoder().decode(value) } catch (_: IllegalArgumentException) { return null }
            return bytes.takeIf {
                it.size in 4..NearbyHistoryStore.MAX_AVATAR_BYTES &&
                    it[0] == 0xff.toByte() && it[1] == 0xd8.toByte() &&
                    it[it.lastIndex - 1] == 0xff.toByte() && it.last() == 0xd9.toByte()
            }
        }

        // Incoming thumbnails are untrusted even after approval. Check dimensions
        // before allocating pixels, then re-encode so only the image reaches history.
        fun received(value: String): ByteArray? {
            val bytes = decode(value) ?: return null
            return try {
                val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
                if (options.outWidth != NearbyHistoryAvatar.EDGE || options.outHeight != NearbyHistoryAvatar.EDGE ||
                    options.outMimeType != "image/jpeg") return null
                val image = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
                try { NearbyHistoryAvatar.thumbnail(image) } finally { image.recycle() }
            } catch (_: RuntimeException) { null }
        }
    }
}
