package com.affilemanager.app.transfer

import org.junit.Assert.*
import org.junit.Test

class NearbyPrimaryReceiveFolderTest {
    private val primary = "/storage/emulated/0"

    @Test fun exactPrimaryFolderAndItsTypeFoldersKeepTheirNames() {
        val tree = "primary:Files Sharing"
        assertEquals(tree, NearbyPrimaryReceiveFolder.documentId(primary, "$primary/Files Sharing"))
        val video = NearbyPrimaryReceiveFolder.documentId(primary, "$primary/Files Sharing/My videos")!!
        assertEquals("primary:Files Sharing/My videos", video)
        assertTrue(NearbyPrimaryReceiveFolder.covers(tree, tree))
        assertTrue(NearbyPrimaryReceiveFolder.covers(tree, video))
        listOf("primary:", "primary:Files", "primary:Files Sharing2", "1234-ABCD:Files Sharing").forEach {
            assertFalse(NearbyPrimaryReceiveFolder.covers(it, video))
        }
        assertFalse(NearbyPrimaryReceiveFolder.covers(tree, "primary:Files Sharing2/Videos"))
    }

    @Test fun aliasesRootsOtherVolumesAndProtectedPathsAreNotInferred() {
        listOf(primary, "$primary/", "$primary/../10/Pictures", "$primary/Pictures/./Trip",
            "$primary/Pictures//Trip", "$primary/Pictures/Trip\\name", "$primary/Pictures/Trip\nname",
            "$primary/Android/data/another.app", "$primary/Android/obb", "$primary/android/data",
            "/storage/emulated/00/Pictures", "/storage/1234-ABCD/Pictures", "/sdcard/Pictures").forEach {
            assertNull(it, NearbyPrimaryReceiveFolder.documentId(primary, it))
        }
    }
}
