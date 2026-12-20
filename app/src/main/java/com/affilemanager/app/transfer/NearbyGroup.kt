package com.affilemanager.app.transfer

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.ensureActive
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.concurrent.TimeUnit
import kotlin.coroutines.coroutineContext

data class NearbyGroupInvite(
    val organizer: NearbyPairing,
    val groupName: String = "AF group",
) {
    fun encoded(): String = buildString {
        append(NearbyPairing.SCHEME).append("://group-tls?")
        append("host=").append(encode(organizer.host))
        append("&port=").append(organizer.port)
        append("&code=").append(encode(organizer.code))
        append("&name=").append(encode(organizer.receiverName))
        append("&group=").append(encode(groupName.take(MAX_GROUP_NAME_LENGTH)))
    }

    companion object {
        const val MAX_GROUP_NAME_LENGTH = 64

        fun parse(payload: String): NearbyGroupInvite {
            val normalized = payload.trim()
            require(normalized.length in 1..NearbyPairing.MAX_PAYLOAD_LENGTH) { "Netinkamas grupės kodas" }
            val uri = URI(normalized)
            require(uri.scheme == NearbyPairing.SCHEME && uri.host == "group-tls" && uri.fragment == null && uri.userInfo == null) {
                "Tai nėra AF grupės kodas"
            }
            val query = uri.rawQuery.orEmpty().split('&').take(10).associate { part ->
                decode(part.substringBefore('=')) to decode(part.substringAfter('=', ""))
            }
            val groupName = query["group"].orEmpty().trim().ifBlank { "AF group" }
            require(groupName.length <= MAX_GROUP_NAME_LENGTH && groupName.none(Char::isISOControl)) { "Netinkamas grupės vardas" }
            return NearbyGroupInvite(
                organizer = NearbyPairing.create(
                    query["host"].orEmpty(),
                    query["port"]?.toIntOrNull() ?: -1,
                    query["code"].orEmpty(),
                    query["name"].orEmpty(),
                ),
                groupName = groupName,
            )
        }

        private fun encode(value: String): String =
            URLEncoder.encode(value, StandardCharsets.UTF_8.name()).replace("+", "%20")

        private fun decode(value: String): String = URLDecoder.decode(value, StandardCharsets.UTF_8.name())
    }
}

data class NearbyGroupMember(
    val pairing: NearbyPairing,
    val organizer: Boolean = false,
    val messagesBlocked: Boolean = false,
)

internal object NearbyGroupCodec {
    fun encode(members: List<NearbyGroupMember>): ByteArray {
        require(members.size <= NearbyGroupDirectory.MAX_MEMBERS) { "Grupėje per daug dalyvių" }
        val array = JSONArray()
        members.forEach { member ->
            array.put(JSONObject().put("pairing", member.pairing.encoded()).put("organizer", member.organizer)
                .put("messagesBlocked", member.messagesBlocked))
        }
        return JSONObject().put("version", 1).put("members", array).toString().toByteArray(StandardCharsets.UTF_8)
    }

    fun decode(bytes: ByteArray): List<NearbyGroupMember> {
        require(bytes.size in 1..MAX_BYTES) { "Netinkamas grupės dalyvių sąrašas" }
        val root = JSONObject(bytes.toString(StandardCharsets.UTF_8))
        require(root.getInt("version") == 1) { "Nepalaikoma grupės versija" }
        val array = root.getJSONArray("members")
        require(array.length() <= NearbyGroupDirectory.MAX_MEMBERS) { "Grupėje per daug dalyvių" }
        return (0 until array.length()).map { index ->
            val item = array.getJSONObject(index)
            NearbyGroupMember(NearbyPairing.parse(item.getString("pairing")), item.optBoolean("organizer", false), item.optBoolean("messagesBlocked", false))
        }.distinctBy { "${it.pairing.host}:${it.pairing.port}" }
    }

    const val MAX_BYTES = 32 * 1_024
}

internal class NearbyGroupDirectory(
    private val nowMillis: () -> Long = System::currentTimeMillis,
) {
    companion object {
        const val MAX_MEMBERS = 10
        private const val MEMBER_TIMEOUT_MILLIS = 30_000L
    }

    private data class Record(val pairing: NearbyPairing, var lastSeenMillis: Long)
    private val members = linkedMapOf<String, Record>()
    private val removedIdentities = hashSetOf<String>()
    private val blockedMessages = hashSetOf<String>()

    @Synchronized
    fun join(pairing: NearbyPairing): Boolean {
        prune()
        val key = pairing.key()
        require(pairing.identity() !in removedIdentities) { "Organizatorius pašalino šį telefoną iš grupės" }
        val existing = members[key]
        if (existing == null) {
            require(members.size < MAX_MEMBERS - 1) { "Grupė pilna" }
            members[key] = Record(pairing, nowMillis())
            return true
        }
        existing.lastSeenMillis = nowMillis()
        members[key] = existing.copy(pairing = pairing)
        return false
    }

    @Synchronized
    fun heartbeat(pairing: NearbyPairing): Boolean {
        prune()
        val record = members[pairing.key()] ?: return false
        if (record.pairing != pairing || pairing.identity() in removedIdentities) return false
        record.lastSeenMillis = nowMillis()
        return true
    }

    @Synchronized
    fun leave(pairing: NearbyPairing): Boolean {
        if (members[pairing.key()]?.pairing != pairing) return false
        return members.remove(pairing.key()) != null
    }

    @Synchronized
    fun isRemoved(pairing: NearbyPairing): Boolean = pairing.identity() in removedIdentities

    /** Organizer-only local action; blocks this pairing identity for the current session. */
    @Synchronized
    fun remove(pairing: NearbyPairing): Boolean {
        val key = pairing.key()
        if (members[key]?.pairing != pairing) return false
        require(removedIdentities.size < 100) { "Grupės sesijos valdymo riba pasiekta" }
        if (members.remove(key) == null) return false
        removedIdentities += pairing.identity()
        blockedMessages -= pairing.identity()
        return true
    }

    @Synchronized
    fun setMessagesBlocked(pairing: NearbyPairing, blocked: Boolean): Boolean {
        if (members[pairing.key()]?.pairing != pairing) return false
        if (blocked) blockedMessages += pairing.identity() else blockedMessages -= pairing.identity()
        return true
    }

    @Synchronized
    fun messagesAllowed(host: String): Boolean = members.values.none {
        it.pairing.host == host && it.pairing.identity() in blockedMessages
    } && removedIdentities.none { it.startsWith("$host:") }

    @Synchronized
    fun messagesAllowed(pairing: NearbyPairing): Boolean =
        pairing.identity() !in blockedMessages && pairing.identity() !in removedIdentities

    @Synchronized
    fun memberAt(host: String): NearbyPairing? = members.values.map(Record::pairing)
        .filter { it.host == host }.singleOrNull()

    @Synchronized
    fun snapshot(organizer: NearbyPairing): List<NearbyGroupMember> {
        prune()
        return listOf(NearbyGroupMember(organizer, organizer = true)) +
            members.values.map { NearbyGroupMember(it.pairing, messagesBlocked = it.pairing.identity() in blockedMessages) }
    }

    @Synchronized
    private fun prune() {
        val minimum = nowMillis() - MEMBER_TIMEOUT_MILLIS
        members.entries.removeAll { it.value.lastSeenMillis < minimum }
        blockedMessages.retainAll(members.values.map { it.pairing.identity() }.toSet())
    }

    private fun NearbyPairing.key(): String = "$host:$port"
    private fun NearbyPairing.identity(): String = "$host:$code"
}

enum class NearbyGroupStatus { IDLE, HOSTING, JOINING, JOINED, ERROR }

data class NearbyGroupState(
    val status: NearbyGroupStatus = NearbyGroupStatus.IDLE,
    val groupName: String = "",
    val ownPairing: NearbyPairing? = null,
    val organizer: NearbyPairing? = null,
    val members: List<NearbyGroupMember> = emptyList(),
    val memberNotice: String? = null,
    val error: String? = null,
    val banner: ByteArray? = null,
)

/** Only retry on our own failed member listener, never on a host, a new session or another share. */
internal fun NearbyGroupState.retryListener(lan: LanTransferState, root: String): NearbyPairing? {
    val own = ownPairing ?: return null
    if (status != NearbyGroupStatus.ERROR || !lan.groupMode || !lan.phoneReceiver || lan.readOnly ||
        lan.status != LanTransferStatus.RUNNING || lan.protocol != LanTransferProtocol.WEB ||
        lan.rootPath != root || lan.code != own.code || lan.incomingUpload != null || lan.pendingSenders.isNotEmpty()) return null
    val uri = runCatching { URI(lan.url ?: return null) }.getOrNull() ?: return null
    return own.takeIf { uri.host == it.host && uri.port == it.port }
}

internal fun groupPairingConfirmed(previous: NearbyGroupState, current: NearbyGroupState): Boolean {
    if (current.status == NearbyGroupStatus.JOINED && previous.status != NearbyGroupStatus.JOINED) return true
    if (previous.status != NearbyGroupStatus.HOSTING || current.status != NearbyGroupStatus.HOSTING) return false
    val known = previous.members.mapTo(hashSetOf()) { "${it.pairing.host}:${it.pairing.port}" }
    return current.members.any { !it.organizer && "${it.pairing.host}:${it.pairing.port}" !in known }
}

object NearbyGroupController {
    private const val HEARTBEAT_MILLIS = 3_000L
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .callTimeout(15, TimeUnit.SECONDS)
        .followRedirects(false)
        .build()
    private val _state = MutableStateFlow(NearbyGroupState())
    val state: StateFlow<NearbyGroupState> = _state.asStateFlow()
    private var polling: Job? = null
    private var cookie: String? = null
    private var generation = 0L

    @Synchronized
    fun host(invite: NearbyGroupInvite) {
        generation++
        polling?.cancel()
        polling = null
        cookie = null
        _state.value = NearbyGroupState(
            status = NearbyGroupStatus.HOSTING,
            groupName = invite.groupName,
            ownPairing = invite.organizer,
            organizer = invite.organizer,
            members = listOf(NearbyGroupMember(invite.organizer, organizer = true)),
        )
        NearbyTransferHistoryController.beginGroupSession(invite)
    }

    @Synchronized
    internal fun hostMembers(invite: NearbyGroupInvite, members: List<NearbyGroupMember>) {
        val current = _state.value
        if (current.status == NearbyGroupStatus.HOSTING && current.organizer == invite.organizer) {
            _state.value = current.copy(
                members = members,
                memberNotice = membershipNotice(current.members, members) ?: current.memberNotice,
                error = null,
            )
        }
    }

    @Synchronized
    fun join(invite: NearbyGroupInvite, ownPairing: NearbyPairing) {
        require(ownPairing != invite.organizer) { "Negalima prisijungti prie savo grupės" }
        val activeGeneration = ++generation
        polling?.cancel()
        cookie = null
        _state.value = NearbyGroupState(
            status = NearbyGroupStatus.JOINING,
            groupName = invite.groupName,
            ownPairing = ownPairing,
            organizer = invite.organizer,
        )
        polling = scope.launch {
            try {
                val activeCookie = kotlinx.coroutines.runInterruptible {
                    NearbyLoginClient.login(client, invite.organizer, ownPairing.receiverName,
                        checkCancelled = { if (Thread.currentThread().isInterrupted) throw CancellationException("Siuntimas atšauktas") }).cookie
                }
                coroutineContext.ensureActive()
                synchronized(this@NearbyGroupController) {
                    if (generation != activeGeneration) return@launch
                    cookie = activeCookie
                }
                postPairing(invite.organizer, activeCookie, "/nearby/group/join", ownPairing)
                var banner: ByteArray? = null
                var bannerRevision: String? = null
                var bannerAttempts = 0
                var bannerError: String? = null
                coroutineContext.ensureActive()
                synchronized(this@NearbyGroupController) {
                    if (generation != activeGeneration) return@launch
                    NearbyTransferHistoryController.beginGroupSession(invite)
                }
                while (true) {
                    coroutineContext.ensureActive()
                    val snapshot = try {
                        postPairing(invite.organizer, activeCookie, "/nearby/group/heartbeat", ownPairing)
                        loadMembers(invite.organizer, activeCookie)
                    } catch (failure: java.io.IOException) {
                        // An interrupted heartbeat is not a voluntary departure. Retry within
                        // the directory's existing 30-second membership lease.
                        delay(HEARTBEAT_MILLIS)
                        postPairing(invite.organizer, activeCookie, "/nearby/group/heartbeat", ownPairing)
                        loadMembers(invite.organizer, activeCookie)
                    }
                    val members = snapshot.first
                    val newRevision = snapshot.second ?: "legacy"
                    if (newRevision != bannerRevision) { bannerRevision = newRevision; bannerAttempts = 0 }
                    if (bannerAttempts < 3 && (bannerAttempts == 0 || bannerError != null)) {
                        bannerAttempts++
                        try {
                            banner = if (newRevision == "none") null else loadBanner(invite.organizer, activeCookie, snapshot.third)
                            bannerError = null
                        } catch (cancelled: CancellationException) { throw cancelled
                        } catch (_: Exception) { bannerError = "Grupės paveikslėlio gauti nepavyko" }
                    }
                    coroutineContext.ensureActive()
                    synchronized(this@NearbyGroupController) {
                      if (generation != activeGeneration) return@launch
                      val current = _state.value
                      if (current.banner !== banner) NearbyTransferHistoryController.updateGroupBanner(banner)
                      _state.value = current.copy(
                        status = NearbyGroupStatus.JOINED,
                        members = members,
                        banner = banner,
                        memberNotice = if (current.status == NearbyGroupStatus.JOINED) {
                            membershipNotice(current.members, members) ?: current.memberNotice
                        } else {
                            null
                        },
                        error = bannerError,
                      )
                    }
                    delay(HEARTBEAT_MILLIS)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
              synchronized(this@NearbyGroupController) {
                if (generation != activeGeneration) return@launch
                _state.value = _state.value.copy(
                    status = NearbyGroupStatus.ERROR,
                    error = if (error is GroupMemberRemovedException) "Organizatorius pašalino šį telefoną iš grupės"
                        else (error.message ?: "Prisijungti prie grupės nepavyko").take(240),
                )
              }
            }
        }
    }

    @Synchronized
    fun leave() {
        val snapshot = _state.value
        val activeCookie = cookie
        generation++
        polling?.cancel()
        polling = null
        cookie = null
        _state.value = NearbyGroupState()
        if (snapshot.status != NearbyGroupStatus.IDLE) NearbyTransferHistoryController.endSession()
        if (snapshot.status in setOf(NearbyGroupStatus.JOINING, NearbyGroupStatus.JOINED, NearbyGroupStatus.ERROR) && snapshot.organizer != null && snapshot.ownPairing != null && activeCookie != null) {
            scope.launch {
                runCatching { postPairing(snapshot.organizer, activeCookie, "/nearby/group/leave", snapshot.ownPairing) }
            }
        }
    }

    internal fun sessionStopped() = leave()

    @Synchronized
    fun clearMemberNotice(notice: String) {
        _state.value.takeIf { it.memberNotice == notice }?.let { current ->
            _state.value = current.copy(memberNotice = null)
        }
    }

    private fun membershipNotice(
        previous: List<NearbyGroupMember>,
        current: List<NearbyGroupMember>,
    ): String? {
        val previousKeys = previous.mapTo(hashSetOf()) { "${it.pairing.host}:${it.pairing.port}" }
        val currentKeys = current.mapTo(hashSetOf()) { "${it.pairing.host}:${it.pairing.port}" }
        val joined = current.firstOrNull { member ->
            !member.organizer && "${member.pairing.host}:${member.pairing.port}" !in previousKeys
        }
        if (joined != null) return "${joined.pairing.receiverName} prisijungė prie grupės"
        val left = previous.firstOrNull { member ->
            !member.organizer && "${member.pairing.host}:${member.pairing.port}" !in currentKeys
        }
        return left?.let { "${it.pairing.receiverName} paliko grupę" }
    }

    private fun postPairing(organizer: NearbyPairing, cookie: String, path: String, pairing: NearbyPairing) {
        val body = pairing.encoded().toByteArray(StandardCharsets.UTF_8).toRequestBody(null)
        val request = Request.Builder().url(url(organizer, path)).header("Cookie", cookie).post(body).build()
        NearbyTls.client(client, organizer.code).newCall(request).execute().use { response ->
            if (response.code == 403 && response.header("X-AF-Group-State") == "removed") throw GroupMemberRemovedException()
            require(response.code == 200) { "Grupės ryšys atmestas (HTTP ${response.code})" }
        }
    }

    private fun loadMembers(organizer: NearbyPairing, cookie: String): Triple<List<NearbyGroupMember>, String?, Boolean> {
        val request = Request.Builder().url(url(organizer, "/nearby/group/members")).header("Cookie", cookie).get().build()
        return NearbyTls.client(client, organizer.code).newCall(request).execute().use { response ->
            if (response.code == 403 && response.header("X-AF-Group-State") == "removed") throw GroupMemberRemovedException()
            require(response.code == 200) { "Grupės sąrašo gauti nepavyko (HTTP ${response.code})" }
            val body = requireNotNull(response.body)
            val size = body.contentLength()
            require(size < 0 || size <= NearbyGroupCodec.MAX_BYTES) { "Grupės sąrašas per didelis" }
            val bytes = body.byteStream().use { input ->
                val output = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(4 * 1_024)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    require(output.size() + count <= NearbyGroupCodec.MAX_BYTES) { "Grupės sąrašas per didelis" }
                    output.write(buffer, 0, count)
                }
                output.toByteArray()
            }
            require(bytes.size <= NearbyGroupCodec.MAX_BYTES) { "Grupės sąrašas per didelis" }
            Triple(NearbyGroupCodec.decode(bytes), response.header("X-AF-Banner-Revision")?.takeIf { it == "none" || it.matches(Regex("[0-9a-f]{64}")) },
                response.header("X-AF-Banner-Format") == "2")
        }
    }

    private fun url(pairing: NearbyPairing, path: String): String = "${pairing.endpoint}$path"

    private class GroupMemberRemovedException : IllegalStateException()

    private fun loadBanner(pairing: NearbyPairing, activeCookie: String, highQuality: Boolean): ByteArray? {
        val path = if (highQuality) "banner-v2" else "banner"
        val limit = if (highQuality) NearbyGroupBanner.HIGH_MAX_BYTES else NearbyGroupBanner.MAX_BYTES
        val request = Request.Builder().url("${pairing.endpoint}/nearby/group/$path").header("Cookie", activeCookie).build()
        return NearbyTls.client(client, pairing.code).newCall(request).execute().use { response ->
            if (response.code == 404) return@use null
            require(response.isSuccessful && response.header("Content-Type")?.substringBefore(';') == "image/jpeg") { "Grupės paveikslėlio gauti nepavyko" }
            val body = requireNotNull(response.body)
            require(body.contentLength() <= limit) { "Grupės paveikslėlis per didelis" }
            body.byteStream().use { stream ->
                val output = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(4096)
                while (true) {
                    val count = stream.read(buffer)
                    if (count < 0) break
                    require(output.size() + count <= limit) { "Grupės paveikslėlis per didelis" }
                    output.write(buffer, 0, count)
                }
                output.toByteArray().also { NearbyGroupBanner.validate(it, highQuality) }
            }
        }
    }
}
