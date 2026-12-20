package com.affilemanager.app.transfer

import android.graphics.Bitmap
import androidx.core.graphics.scale
import java.io.ByteArrayOutputStream

/** History owns the thumbnail, never a gallery URI or the full original image. */
internal object NearbyHistoryAvatar {
    const val EDGE = 72
    fun fromBanner(bytes: ByteArray): ByteArray? {
        val bitmap = NearbyGroupBanner.decode(bytes, highQuality = true)
        return try { thumbnail(bitmap) } finally { bitmap.recycle() }
    }

    fun thumbnail(bitmap: Bitmap): ByteArray? {
        val size = minOf(bitmap.width, bitmap.height)
        val crop = Bitmap.createBitmap(bitmap, (bitmap.width - size) / 2, (bitmap.height - size) / 2, size, size)
        val small = crop.scale(EDGE, EDGE)
        try {
            val stream = ByteArrayOutputStream()
            for (quality in listOf(85, 65, 40)) {
                stream.reset()
                if (small.compress(Bitmap.CompressFormat.JPEG, quality, stream) &&
                    stream.size() in 1..NearbyHistoryStore.MAX_AVATAR_BYTES) return stream.toByteArray()
            }
            return null
        } finally {
            if (small !== crop && small !== bitmap) small.recycle()
            if (crop !== bitmap) crop.recycle()
        }
    }

    fun initials(name: String): String = name.trim().split(Regex("\\s+")).take(2)
        .joinToString("") { word ->
            if (word.isEmpty()) "" else word.substring(0, word.offsetByCodePoints(0, 1))
        }.uppercase().ifEmpty { "?" }
}
