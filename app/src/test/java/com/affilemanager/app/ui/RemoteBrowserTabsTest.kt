package com.affilemanager.app.ui

import com.affilemanager.app.network.NetworkProfile
import com.affilemanager.app.network.NetworkProtocol
import com.affilemanager.app.network.RemoteClient
import com.affilemanager.app.network.RemoteEntry
import com.affilemanager.app.operations.OperationContext
import kotlinx.coroutines.Job
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class RemoteBrowserTabsTest {
    @Test fun tabsKeepNavigationAndSelectionEvenAtTheSamePathOnDifferentServers() {
        val tabs = RemoteBrowserTabs()
        val alpha = connection("alpha")
        val beta = connection("beta")
        val first = tabs.add(alpha, state(alpha, "/shared").copy(backHistory = listOf("/"), selectedPaths = setOf("/shared/a")))
        val second = tabs.add(alpha, state(alpha, "/shared/deeper"))
        val third = tabs.add(beta, state(beta, "/shared"))
        assertSame(alpha, tabs.connection("alpha"))
        assertEquals(2, tabs.connections().size)
        assertEquals(listOf("alpha", "alpha", "beta"), tabs.sftpItems().map(SftpTabItem::server))
        assertTrue(tabs.activate(first.id))
        assertEquals(listOf("/"), tabs.active!!.state.backHistory)
        assertEquals(setOf("/shared/a"), tabs.active!!.state.selectedPaths)
        assertTrue(tabs.activate(third.id))
        assertTrue(tabs.active!!.state.selectedPaths.isEmpty())
        assertEquals("/shared/deeper", second.state.path)
    }

    @Test fun removingOneTabCancelsItsListButDoesNotReleaseSharedOrOtherConnections() {
        val tabs = RemoteBrowserTabs()
        val alpha = connection("alpha")
        val beta = connection("beta")
        val first = tabs.add(alpha, state(alpha))
        val other = tabs.add(beta, state(beta))
        val second = tabs.add(alpha, state(alpha)).apply { listJob = Job() }
        val job = second.listJob!!
        assertEquals(emptySet<RemoteBrowserConnection>(), tabs.remove(listOf(second)))
        assertTrue(job.isCancelled)
        assertFalse(tabs.contains(second))
        assertSame(other, tabs.active)
        assertEquals(setOf(alpha), tabs.remove(listOf(first)))
        assertSame(other, tabs.active)
        assertEquals(setOf(beta), tabs.remove(listOf(other)))
        assertNull(tabs.active)
    }

    @Test fun boundsLargeParkedSnapshotsAndLimitsBothTabsAndConnections() {
        val tabs = RemoteBrowserTabs()
        val alpha = connection("alpha")
        val initial = tabs.add(alpha, state(alpha).copy(entries = List(RemoteBrowserTabs.MAX_PARKED_ENTRIES + 1) {
            RemoteEntry("$it", "/$it", false, 1, null)
        }, backHistory = listOf("/start"), selectedPaths = setOf("/42")))
        initial.needsListing = false
        repeat(RemoteBrowserTabs.MAX_CONNECTIONS - 1) { id ->
            val another = connection("other-$id")
            tabs.add(another, state(another))
        }
        assertTrue(initial.needsListing)
        assertTrue(initial.state.entries.isEmpty())
        assertEquals(setOf("/42"), initial.state.selectedPaths)
        assertEquals(listOf("/start"), initial.state.backHistory)
        val excess = connection("excess")
        assertThrows(IllegalArgumentException::class.java) { tabs.add(excess, state(excess)) }
        while (tabs.size < RemoteBrowserTabs.MAX_TABS) tabs.add(alpha, state(alpha))
        assertThrows(IllegalArgumentException::class.java) { tabs.add(alpha, state(alpha)) }
    }

    @Test fun trustAndEndpointCannotChangeUnderTheSameTabConnection() {
        val original = connection("alpha").profile
        assertTrue(original.sameBrowserConnection(original.copy(name = "label only", basePath = "/new-folder")))
        assertFalse(original.sameBrowserConnection(original.copy(port = 2222)))
        assertFalse(original.sameBrowserConnection(original.copy(host = "beta.invalid")))
        assertFalse(original.sameBrowserConnection(original.copy(username = "other")))
        assertFalse(original.sameBrowserConnection(original.copy(expectedHostKeySha256 = "a different key")))
    }

    private fun state(connection: RemoteBrowserConnection, path: String = "/") = NetworkUiState(connectedProfile = connection.profile, path = path)
    private fun connection(id: String) = RemoteBrowserConnection(NetworkProfile(id, id, NetworkProtocol.SFTP,
        "$id.invalid", 22, "fixture", "/"), object : RemoteClient {
        override suspend fun list(path: String) = emptyList<RemoteEntry>()
        override suspend fun download(remotePath: String, localDestination: File, operation: OperationContext?, maxBytes: Long?) = Unit
        override suspend fun upload(localSource: File, remotePath: String, operation: OperationContext?) = Unit
        override suspend fun createDirectory(path: String) = Unit
        override suspend fun createFile(path: String) = Unit
        override suspend fun rename(fromPath: String, toPath: String) = Unit
        override suspend fun delete(path: String, recursive: Boolean) = Unit
        override suspend fun close() = Unit
    })
}
