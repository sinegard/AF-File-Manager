package com.affilemanager.app.core

import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class StorageSpaceTest {
    @get:Rule val folder = TemporaryFolder()

    @Test fun unknownFullAndOverflowNeverAdmitWrites() {
        for (available in listOf(null, -1L, 0L)) {
            assertFalse(StorageSpace.fits(available, 0))
            assertFalse(StorageSpace.fits(available, 1, 1))
        }
        assertFalse(StorageSpace.fits(10, -1))
        assertFalse(StorageSpace.fits(10, 0, -1))
        assertFalse(StorageSpace.fits(10, 1, 10))
        assertTrue(StorageSpace.fits(10, 1, 9))
        assertFalse(StorageSpace.fits(Long.MAX_VALUE, Long.MAX_VALUE, 1))
        assertTrue(StorageSpace.fits(Long.MAX_VALUE, Long.MAX_VALUE - 1, 1))
    }

    @Test fun existingVolumeCanBeMeasuredAndMissingVolumeCannot() {
        assertTrue(requireNotNull(StorageSpace.available(folder.root)) > 0L)
        assertNull(StorageSpace.available(folder.root.resolve("missing")))
    }
}
