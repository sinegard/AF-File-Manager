package com.affilemanager.app.transfer

import java.io.File
import com.affilemanager.app.cleanup.PrivateOperationCopies

/** Only private transfer copies, never an original or a symbolic link's target. */
internal object NearbyStagingCleanup {
    @Synchronized
    fun delete(stagingRoot: File, path: String): Boolean =
        PrivateOperationCopies.discardDirectStage(stagingRoot, File(path))
}
