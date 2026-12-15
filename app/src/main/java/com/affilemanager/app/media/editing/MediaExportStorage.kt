package com.affilemanager.app.media.editing

import android.content.Context
import com.affilemanager.app.cleanup.operationCopies
import kotlinx.coroutines.sync.Semaphore
import java.io.File

/** Startup cleanup must not load Media3, start a player, or delay restoration of file operations. */
internal object MediaExportStorage {
    val admission = Semaphore(1)
    private var startupCleaned = false // Access is serialized by admission.
    fun ownedFile(context: Context, file: File): Boolean = context.operationCopies.ownsCurrentExport(file)
    fun cleanAbandoned(context: Context) {
        if (!admission.tryAcquire()) return
        try { cleanOnce(context) } finally { admission.release() }
    }
    fun cleanOnce(context: Context) {
        if (startupCleaned) return
        val result = context.operationCopies.sweepMedia()
        if (result.deferred || result.errors != 0) android.util.Log.w("AFScratch", "AF_SCRATCH_MEDIA_CLEANUP_INCOMPLETE")
        startupCleaned = true
    }
}
