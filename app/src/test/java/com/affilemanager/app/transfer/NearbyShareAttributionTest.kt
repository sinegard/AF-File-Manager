package com.affilemanager.app.transfer

import com.affilemanager.app.ui.screens.nearbyGridRows
import org.junit.Assert.*
import org.junit.Test

class NearbyShareAttributionTest {
    @Test fun manifestCannotSupplyItsOwnIdentityAndProgressKeepsApprovedSender() {
        val receive = NearbyReceiveFiles()
        val files = listOf(TransferFileProgress("item", 1, senderName = "not from approval"))
        val decoded = NearbyTransferManifest.decode(NearbyTransferManifest.encode(files))
        assertNull(decoded.single().senderName)
        receive.announce(decoded, senderName = "Sam")
        receive.validate(1, "item", 1)
        receive.record(1, TransferFileProgress("item", 1, 1, TransferFileStatus.COMPLETED))
        val session = NearbyTransferHistorySession("g", "Shared group", 1, 1)
        val stored = NearbyTransferHistoryRules.mergeFiles(session, receive.snapshot(), false, 2)
        assertEquals("Sam", stored.files.single().senderName)
    }

    @Test fun sameNamedContactsAreUniqueEvenWhenOneAlreadyContainsASuffix() {
        val names = ContactExportNames()
        val all = hashSetOf<String>()
        assertTrue(all.add(names.next("Next (1)").lowercase()))
        repeat(29_999) { assertTrue(all.add(names.next(if (it % 2 == 0) "Next" else "NEXT").lowercase())) }
        assertEquals(30_000, all.size)
        val wide = names.next("界".repeat(220))
        assertTrue(wide.toByteArray().size <= 255)
        assertFalse(wide.contains('?'))
    }

    @Test fun gridSplitsOnDirectionSenderAndFourColumns() {
        val files = listOf(null, "Ada", "Ada", "Bob", "Bob", "Bob", "Bob", "Bob", "Ada").mapIndexed { i, n ->
            TransferFileProgress("f$i", 1, senderName = n)
        }
        assertEquals(listOf(0..0, 1..2, 3..6, 7..7, 8..8), nearbyGridRows(files, 1))
        assertEquals("AB", NearbyHistoryAvatar.initials("  Ada  Black "))
    }
}
