package com.affilemanager.app.ui

import com.affilemanager.app.network.NetworkProfile
import com.affilemanager.app.network.NetworkProtocol
import com.affilemanager.app.network.RemoteClient
import kotlinx.coroutines.Job
import java.util.UUID

data class SftpTabItem(val id: String, val server: String, val path: String)

internal class RemoteBrowserConnection(val profile: NetworkProfile, val client: RemoteClient)

/** Owned by the ViewModel's main thread. Clients are shared only by tabs of the same connection. */
internal class RemoteBrowserTabs {
    class Tab(val connection: RemoteBrowserConnection, var state: NetworkUiState) {
        val id: String = UUID.randomUUID().toString()
        var listJob: Job? = null
        var listRequest: Long = 0
        var needsListing = true

        fun trimIfInactive() {
            if (state.entries.size > MAX_PARKED_ENTRIES) {
                state = state.copy(entries = emptyList())
                needsListing = true
            }
        }
    }

    private val slots = linkedMapOf<String, Tab>()
    var active: Tab? = null
        private set
    val size get() = slots.size

    fun all(): List<Tab> = slots.values.toList()
    fun contains(tab: Tab): Boolean = slots[tab.id] === tab
    fun connection(profileId: String): RemoteBrowserConnection? = slots.values.firstOrNull {
        it.connection.profile.id == profileId
    }?.connection

    fun connections(): Set<RemoteBrowserConnection> = slots.values.mapTo(linkedSetOf(), Tab::connection)

    fun sftpItems(): List<SftpTabItem> = slots.values.filter { it.connection.profile.protocol == NetworkProtocol.SFTP }
        .map { SftpTabItem(it.id, it.connection.profile.name, it.state.path) }

    fun add(connection: RemoteBrowserConnection, state: NetworkUiState): Tab {
        require(size < MAX_TABS)
        require(slots.isEmpty() || connection.profile.protocol == NetworkProtocol.SFTP &&
            slots.values.all { it.connection.profile.protocol == NetworkProtocol.SFTP })
        require(this.connection(connection.profile.id)?.let { it === connection } != false)
        require(connection in connections() || connections().size < MAX_CONNECTIONS)
        active?.trimIfInactive()
        return Tab(connection, state).also { slots[it.id] = it; active = it }
    }

    fun activate(id: String): Boolean {
        val next = slots[id] ?: return false
        if (next === active) return false
        active?.trimIfInactive()
        active = next
        return true
    }

    /** Returns only connections whose final tab was removed, to be closed by the owner. */
    fun remove(tabs: List<Tab>): Set<RemoteBrowserConnection> {
        val priorOrder = all()
        val priorActive = active
        val removed = linkedSetOf<RemoteBrowserConnection>()
        tabs.forEach { tab ->
            if (slots.remove(tab.id) === tab) {
                tab.listJob?.cancel()
                tab.listJob = null
                removed.add(tab.connection)
            }
        }
        if (priorActive != null && !contains(priorActive)) {
            val index = priorOrder.indexOf(priorActive)
            active = priorOrder.take(index).lastOrNull(::contains)
                ?: priorOrder.drop(index + 1).firstOrNull(::contains)
        }
        return removed - connections()
    }

    companion object {
        const val MAX_TABS = 8
        const val MAX_CONNECTIONS = 4
        const val MAX_PARKED_ENTRIES = 2_000
    }
}

/** A saved profile edit must not redirect an existing SFTP session to another endpoint/key. */
internal fun NetworkProfile.sameBrowserConnection(other: NetworkProfile): Boolean =
    copy(name = other.name, basePath = other.basePath) == other
