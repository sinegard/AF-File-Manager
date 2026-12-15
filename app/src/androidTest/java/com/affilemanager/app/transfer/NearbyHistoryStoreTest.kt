package com.affilemanager.app.transfer

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.nio.file.Files

class NearbyHistoryStoreTest {
    private val dir = Files.createTempDirectory(
        ApplicationProvider.getApplicationContext<Context>().cacheDir.toPath(), "history-"
    ).toFile()
    private val legacy = File(dir, "nearby-transfer-history.json")
    private val group = NearbyTransferHistorySession("g", "Group", 1L, 2L, groupName = "Group")
    private fun message(n: Int) = NearbyChatMessage("id-$n", "Sam", "line $n " + "x".repeat(300), false, n.toLong())
    private val first = NearbyTransferHistoryFile("one", "one.txt", 5, 1, TransferFileStatus.FAILED, false, senderName = "Ali")

    @After fun removeOwnDatabase() {
        for (file in dir.listFiles().orEmpty()) {
            check(file.isFile && file.name.startsWith("nearby-transfer-history.") && file.delete())
        }
        check(dir.delete())
    }

    @Test fun commitsOnlyContentAndRetainsLastThirtyThousandMessagesAcrossReopen() {
        NearbyHistoryStore(dir).use { store ->
            store.save(group)
            store.end(group.id, 100)
            assertTrue(store.page(null, 0).isEmpty())
            // More than the previous 8 MiB limit, in one session, plus a separate file.
            store.save(group.copy(messages = (0 until 30_000).map(::message)))
            store.save(group.copy(messages = listOf(message(30_000))))
            store.save(group.copy(files = listOf(first)))
            store.save(group.copy(files = listOf(first.copy(status = TransferFileStatus.COMPLETED, transferredBytes = 5))))
        }
        NearbyHistoryStore(dir).use { store ->
            val summary = store.page(null, 0).single()
            assertEquals(30_000, summary.messageCount)
            assertEquals(1, summary.totalFileCount)
            assertEquals(5L, summary.totalBytes)
            assertTrue(summary.messages.isEmpty())
            val latest = store.page("g", 0).single()
            assertEquals(99, latest.messages.size)
            assertEquals(message(30_000), latest.messages.last())
            assertEquals(TransferFileStatus.COMPLETED, latest.files.single().status)
            assertEquals("Ali", latest.files.single().senderName)
            assertEquals(message(1), store.page("g", 300).single().messages.single())
            store.clear()
            assertTrue(store.page(null, 0).isEmpty())
        }
    }

    @Test fun failedImportKeepsSourceThenValidLegacyDataMigratesOnce() {
        legacy.writeText("""{"version":2,"sessions":[{"id":"broken"}]}""")
        val original = legacy.readText()
        assertTrue(runCatching { NearbyHistoryStore(dir).close() }.isFailure)
        assertEquals(original, legacy.readText())
        legacy.writeText("""{"version":2,"sessions":[
            {"id":"empty","peer":"Empty","started":1,"updated":4},
            {"id":"old","peer":"Old","started":1,"updated":3,"files":[
                {"id":"a","path":"a.txt","size":1,"transferred":1,"status":"COMPLETED","localPath":"/test/a.txt"}],
             "messages":[{"id":"m","body":"hello","timestamp":2,"sender":"Old"}]}]}""")
        repeat(2) {
            NearbyHistoryStore(dir).use { store ->
                assertFalse(legacy.exists())
                assertEquals("old", store.page(null, 0).single().id)
                val details = store.page("old", 0).single()
                assertEquals("/test/a.txt", details.files.single().localPath)
                assertEquals("hello", details.messages.single().body)
            }
        }
    }

    @Test fun pagesSessionsAndKeepsPhotosPrivateToOneRow() {
        NearbyHistoryStore(dir).use { store ->
            repeat(102) { i -> store.save(group.copy(id = "s$i", updatedAtMillis = i.toLong(), messages = listOf(message(i)))) }
            store.avatar("s101", byteArrayOf(1, 2), custom = true)
            store.avatar("s101", byteArrayOf(3), custom = false)
            val newest = store.page(null, 0)
            assertEquals(101, newest.size)
            assertArrayEquals(byteArrayOf(1, 2), newest.first().avatar)
            assertNull(newest[1].avatar)
            assertEquals(listOf("s1", "s0"), store.page(null, 1).map { it.id })
            store.avatar("s101", null, custom = true)
            assertNull(store.page(null, 0).first().avatar)
        }
    }
}
