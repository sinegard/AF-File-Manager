package com.affilemanager.app.transfer

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.util.UUID

data class NearbyTransferHistoryFile(
    val id: String,
    val relativePath: String,
    val sizeBytes: Long,
    val transferredBytes: Long,
    val status: TransferFileStatus,
    val outgoing: Boolean,
    val localPath: String? = null,
    val notAttempted: Boolean = false,
    val savedName: String? = null,
    val senderName: String? = null,
)

data class NearbyTransferHistorySession(
    val id: String,
    val peerName: String,
    val startedAtMillis: Long,
    val updatedAtMillis: Long,
    val endedAtMillis: Long? = null,
    val files: List<NearbyTransferHistoryFile> = emptyList(),
    val totalFileCount: Int = 0,
    val totalBytes: Long = 0,
    val filesTruncated: Boolean = false,
    val messages: List<NearbyChatMessage> = emptyList(),
    val groupName: String? = null,
    val messageCount: Int = messages.size,
    val storedFileCount: Int = files.size,
    val avatar: ByteArray? = null,
)

internal object NearbyTransferHistoryRules {
    const val MAX_SESSIONS = 30_000
    const val MAX_FILES_PER_SESSION = 30_000
    const val MAX_MESSAGES_PER_SESSION = 30_000
    const val MAX_STORED_PATH_CHARS = 512
    const val MAX_LOCAL_PATH_CHARS = 4_096

    fun mergeFiles(
        session: NearbyTransferHistorySession,
        files: List<TransferFileProgress>,
        outgoing: Boolean,
        nowMillis: Long,
    ): NearbyTransferHistorySession {
        val byId = session.files.associateByTo(linkedMapOf()) { it.id }
        files.asSequence().filter { it.status.isHistoryTerminal() }.forEach { file ->
            val id = "${if (outgoing) 'o' else 'i'}:${file.batchId}:${file.relativePath}"
            if (id in byId || byId.size < MAX_FILES_PER_SESSION) {
                byId[id] = NearbyTransferHistoryFile(
                    id = id,
                    relativePath = file.relativePath.takeLast(MAX_STORED_PATH_CHARS),
                    sizeBytes = file.sizeBytes.coerceAtLeast(0L),
                    transferredBytes = file.transferredBytes.coerceIn(0L, file.sizeBytes.coerceAtLeast(0L)),
                    status = file.status,
                    outgoing = outgoing,
                    notAttempted = file.notAttempted,
                    senderName = file.senderName?.take(NearbyPairing.MAX_NAME_LENGTH),
                    savedName = file.savedName?.takeIf { it.length in 1..255 && '/' !in it && '\\' !in it && it.none(Char::isISOControl) },
                    localPath = file.localPath?.takeIf {
                        file.status == TransferFileStatus.COMPLETED &&
                            it.length in 1..MAX_LOCAL_PATH_CHARS &&
                            it.none(Char::isISOControl)
                    },
                )
            }
        }
        val logicalCount = maxOf(session.totalFileCount, files.size, byId.size)
        val logicalBytes = maxOf(
            session.totalBytes,
            files.sumOf { it.sizeBytes.coerceAtLeast(0L) },
            byId.values.sumOf(NearbyTransferHistoryFile::sizeBytes),
        )
        return session.copy(
            updatedAtMillis = nowMillis,
            files = byId.values.toList(),
            totalFileCount = logicalCount,
            totalBytes = logicalBytes,
            filesTruncated = session.filesTruncated || logicalCount > MAX_FILES_PER_SESSION,
        )
    }

    fun appendMessage(
        session: NearbyTransferHistorySession,
        message: NearbyChatMessage,
    ): NearbyTransferHistorySession = session.copy(
        updatedAtMillis = message.timestampMillis,
        messageCount = (session.messages.size + 1).coerceAtMost(MAX_MESSAGES_PER_SESSION),
        messages = (session.messages + message).takeLast(MAX_MESSAGES_PER_SESSION),
    )

    fun normalize(sessions: List<NearbyTransferHistorySession>): List<NearbyTransferHistorySession> = sessions
        .asSequence()
        .filter { it.id.isNotBlank() && it.peerName.isNotBlank() && it.startedAtMillis > 0L }
        .filter { it.messages.isNotEmpty() || it.files.isNotEmpty() }
        .distinctBy(NearbyTransferHistorySession::id)
        .sortedByDescending(NearbyTransferHistorySession::updatedAtMillis)
        .take(MAX_SESSIONS)
        .map { session ->
            session.copy(
                peerName = session.peerName.take(NearbyPairing.MAX_NAME_LENGTH),
                groupName = session.groupName?.filterNot(Char::isISOControl)?.trim()?.take(NearbyGroupInvite.MAX_GROUP_NAME_LENGTH)?.takeIf(String::isNotBlank),
                files = session.files.take(MAX_FILES_PER_SESSION).map { file ->
                    file.copy(
                        localPath = file.localPath?.takeIf {
                            file.status == TransferFileStatus.COMPLETED &&
                                it.length in 1..MAX_LOCAL_PATH_CHARS &&
                                it.none(Char::isISOControl)
                        },
                    )
                },
                messageCount = session.messages.size.coerceAtMost(MAX_MESSAGES_PER_SESSION),
                messages = session.messages.takeLast(MAX_MESSAGES_PER_SESSION),
            )
        }
        .toList()
}

object NearbyTransferHistoryController {
    private val mutableRevision = MutableStateFlow(0L)
    val revision: StateFlow<Long> = mutableRevision.asStateFlow()
    private val mutableError = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = mutableError.asStateFlow()

    // All changes (including a clear) have a single order. No disk I/O in UI/service callbacks.
    private val changes = Channel<() -> Unit>(512)
    @Volatile private var repository: NearbyHistoryStore? = null
    private var started = false
    private var current: NearbyTransferHistorySession? = null
    private var identity: String? = null
    private var outgoingSnapshot = emptyList<TransferFileProgress>()
    private var incomingSnapshot = emptyList<TransferFileProgress>()
    private var hasContent = false
    private var groupBanner: ByteArray? = null
    private var savedBanner: ByteArray? = null
    private var peerPhoto: String? = null
    private var savedPeerPhoto: String? = null

    @Synchronized
    fun initialize(context: Context) {
        if (started) return
        started = true
        val app = context.applicationContext
        CoroutineScope(Dispatchers.IO + SupervisorJob()).launch {
            try {
                repository = NearbyHistoryStore(app.noBackupFilesDir)
                mutableRevision.value++
            } catch (_: Exception) {
                mutableError.value = "Perdavimų istorijos perskaityti nepavyko"
                changes.cancel()
                return@launch
            }
            for (change in changes) {
                try {
                    change()
                    mutableRevision.value++
                } catch (_: Exception) {
                    mutableError.value = "Perdavimų istorijos išsaugoti nepavyko"
                }
            }
        }
    }

    private fun enqueue(change: NearbyHistoryStore.() -> Unit): Boolean {
        if (!started) return false
        if (changes.trySend { requireNotNull(repository).change() }.isSuccess) return true
        mutableError.value = "Perdavimų istorijos išsaugoti nepavyko"
        return false
    }

    internal suspend fun page(id: String?, number: Int) = kotlinx.coroutines.withContext(Dispatchers.IO) {
        try {
            repository?.page(id, number).orEmpty()
        } catch (_: Exception) {
            mutableError.value = "Perdavimų istorijos perskaityti nepavyko"
            emptyList()
        }
    }

    internal fun setAvatar(id: String, thumbnail: ByteArray?) {
        enqueue { avatar(id, thumbnail, custom = true) }
    }

    @Synchronized
    fun beginSession(pairing: NearbyPairing) {
        val group = NearbyGroupController.state.value
        if (group.status in setOf(NearbyGroupStatus.HOSTING, NearbyGroupStatus.JOINING, NearbyGroupStatus.JOINED) && group.organizer != null) {
            beginGroupSession(NearbyGroupInvite(group.organizer, group.groupName))
            return
        }
        begin(peerKey(pairing), pairing.receiverName)
    }

    // A name or reused network address is not proof of identity. Include the
    // current certificate pin, never the temporary password, in this in-memory key.
    private fun peerKey(pairing: NearbyPairing) =
        "phone:${pairing.host}:${pairing.port}:${pairing.code.substringAfterLast('.')}"

    @Synchronized
    internal fun updatePeerPhoto(pairing: NearbyPairing, encoded: String?) {
        val active = current ?: return
        if (active.groupName != null || identity != peerKey(pairing) || encoded == peerPhoto) return
        peerPhoto = encoded
        if (hasContent) storePicture(active.id)
    }

    @Synchronized
    fun beginGroupSession(invite: NearbyGroupInvite) {
        begin("group:${invite.organizer.host}:${invite.organizer.port}:${invite.organizer.code}", invite.groupName, invite.groupName)
    }

    private fun begin(key: String, peer: String, group: String? = null) {
        if (identity == key && current != null) return
        endSession()
        identity = key
        val now = System.currentTimeMillis()
        current = NearbyTransferHistorySession(UUID.randomUUID().toString(), peer, now, now, groupName = group)
    }

    private fun session(peer: String?): NearbyTransferHistorySession {
        if (current == null) begin(peer.orEmpty(), peer?.takeIf(String::isNotBlank) ?: "Kitas telefonas")
        return requireNotNull(current)
    }

    @Synchronized
    internal fun updateGroupBanner(bytes: ByteArray?) {
        val active = current ?: return
        if (active.groupName == null || groupBanner === bytes) return
        groupBanner = bytes
        if (hasContent) {
            storePicture(active.id)
        }
    }

    private fun storePicture(id: String) {
        if (current?.groupName == null) {
            val encoded = peerPhoto
            if (encoded == savedPeerPhoto) return
            if (enqueue {
                val image = if (encoded == null) null else NearbyProfilePhoto.received(encoded) ?: return@enqueue
                avatar(id, image, custom = false)
            }) savedPeerPhoto = encoded
            return
        }
        val bytes = groupBanner
        if (savedBanner === bytes) return
        if (enqueue {
            val small = bytes?.let { NearbyHistoryAvatar.fromBanner(it) }
            avatar(id, small, custom = false)
        }) savedBanner = bytes
    }

    @Synchronized
    fun recordTransfer(state: NearbyTransferState, outgoing: Boolean) {
        if (state.status != NearbyTransferStatus.IDLE) recordFiles(state.files, state.receiverName, outgoing)
    }

    @Synchronized
    fun recordReceive(progress: LanUploadProgress, peerName: String?) {
        recordFiles(progress.files, peerName, outgoing = false)
    }

    private fun recordFiles(files: List<TransferFileProgress>, peer: String?, outgoing: Boolean) {
        if (files.isEmpty()) return
        val before = if (outgoing) outgoingSnapshot else incomingSnapshot
        val changed = files.filterIndexed { index, file ->
            file.status.isHistoryTerminal() && before.getOrNull(index) != file
        }
        if (changed.isEmpty()) return
        val active = session(if (outgoing) peer else changed.first().senderName ?: peer)
        val delta = NearbyTransferHistoryRules.mergeFiles(active, changed, outgoing, System.currentTimeMillis())
        if (!enqueue { save(delta) }) return
        if (outgoing) outgoingSnapshot = files else incomingSnapshot = files
        hasContent = true
        storePicture(active.id)
    }

    @Synchronized
    fun recordMessage(message: NearbyChatMessage) {
        val active = session(message.senderName)
        if (!enqueue { save(NearbyTransferHistoryRules.appendMessage(active, message)) }) return
        hasContent = true
        storePicture(active.id)
    }

    @Synchronized
    fun endSession() {
        val id = current?.id
        if (hasContent && id != null) {
            val time = System.currentTimeMillis()
            enqueue { end(id, time) }
        }
        reset()
    }

    private fun reset() {
        identity = null
        current = null
        outgoingSnapshot = emptyList()
        incomingSnapshot = emptyList()
        hasContent = false
        groupBanner = null
        savedBanner = null
        peerPhoto = null
        savedPeerPhoto = null
    }

    @Synchronized
    fun clear() {
        if (enqueue {
            clear()
            mutableError.value = null
        }) reset()
    }
}

private fun TransferFileStatus.isHistoryTerminal(): Boolean =
    this == TransferFileStatus.COMPLETED || this == TransferFileStatus.FAILED || this == TransferFileStatus.CANCELLED
