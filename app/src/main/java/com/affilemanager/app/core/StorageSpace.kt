package com.affilemanager.app.core

import android.os.StatFs
import java.io.File
import java.io.IOException
import java.nio.file.Files

/** Bytes available to the app **now**, on the actual volume serving this path.
 * Never budget space Android might reclaim by evicting other apps' caches.
 * This is a preflight only: writers must still handle a failed or partial write.
 */
internal object StorageSpace {
    fun available(directory: File): Long? {
        val bytes = try {
            StatFs(directory.absolutePath).availableBytes
        } catch (_: RuntimeException) {
            // NIO also works when StatFs is unavailable, e.g. in the JVM file engines.
            try {
                Files.getFileStore(directory.toPath()).usableSpace
            } catch (_: IOException) {
                null
            } catch (_: RuntimeException) {
                null
            }
        }
        return bytes?.takeIf { it >= 0L }
    }

    /** Missing capacity is not permission to write. Avoid request + reserve overflow. */
    fun fits(available: Long?, request: Long, reserve: Long = 0L): Boolean =
        available != null && available > 0L && request >= 0L && reserve >= 0L &&
            reserve <= available && request <= available - reserve
}
