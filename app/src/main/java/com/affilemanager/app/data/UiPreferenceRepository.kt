package com.affilemanager.app.data

import com.affilemanager.app.core.commitChanges
import android.content.Context
import com.affilemanager.app.model.ConflictPolicy
import com.affilemanager.app.model.EntryKind
import com.affilemanager.app.operations.TransferFailurePolicy
import com.affilemanager.app.operations.TransferVerification
import com.affilemanager.app.transfer.LanTransferProtocol
import com.affilemanager.app.transfer.LanSessionDuration
import com.affilemanager.app.transfer.NearbyGroupInvite
import com.affilemanager.app.transfer.NearbyProfilePhoto
import org.json.JSONArray
import org.json.JSONObject

data class ShareScreenPreferences(
    val sharedPath: String,
    val protocol: LanTransferProtocol = LanTransferProtocol.WEB,
    val durationMinutes: Int = 15,
    val portText: String = "",
    val username: String = "",
    val readOnly: Boolean = false,
    val anonymous: Boolean = false,
    val receiverName: String = "Android phone",
    val groupName: String = "AF group",
    val ftpPath: String = sharedPath,
    val webDavPath: String = sharedPath,
    val nearbyReceivePath: String = sharedPath,
    val nearbyPathHistory: List<String> = emptyList(),
    val receiverAvatarUri: String = "",
    val groupAvatarUri: String = "",
    val hideOwnGroupRow: Boolean = false,
    val nearbyConcurrentUploads: Int = 1,
    val nearbyTypePaths: Map<EntryKind, String> = emptyMap(),
    val publicPhoto: NearbyProfilePhoto? = null,
) {
    fun withNearbyReceivePath(path: String): ShareScreenPreferences = copy(
        nearbyReceivePath = path,
        nearbyPathHistory = (listOf(path, nearbyReceivePath) + nearbyPathHistory).distinct().take(6),
    )
    fun pathFor(protocol: LanTransferProtocol): String = when (protocol) {
        LanTransferProtocol.WEB -> sharedPath
        LanTransferProtocol.FTP -> ftpPath
        LanTransferProtocol.WEBDAV -> webDavPath
    }

    fun withPathFor(protocol: LanTransferProtocol, path: String): ShareScreenPreferences = when (protocol) {
        LanTransferProtocol.WEB -> copy(sharedPath = path)
        LanTransferProtocol.FTP -> copy(ftpPath = path)
        LanTransferProtocol.WEBDAV -> copy(webDavPath = path)
    }
}

enum class SearchScopePreference { CURRENT_FOLDER, ALL_STORAGE, SELECTED_STORAGE }

data class SearchDraftPreferences(
    val scope: SearchScopePreference = SearchScopePreference.CURRENT_FOLDER,
    val selectedStoragePaths: Set<String> = emptySet(),
    val includeHidden: Boolean = false,
    val useRegex: Boolean = false,
    val matchExtension: Boolean = false,
    val searchContents: Boolean = false,
    val kinds: Set<EntryKind> = emptySet(),
    val minimumMiB: String = "",
    val maximumMiB: String = "",
    val newerThanDays: Int? = null,
    val olderThanDays: Int? = null,
    val tags: Set<String> = emptySet(),
    val advancedExpanded: Boolean = false,
)

data class RecentViewPreferences(
    val sort: String = "RECENT",
    val ascending: Boolean = false,
    val dateRange: String = "ALL",
)

/** Persists non-secret screen choices. Temporary passwords and pairing codes never enter this store. */
class UiPreferenceRepository(context: Context) {
    // Both services see consent changes immediately, before the queued preferences write.
    @Volatile internal var outgoingPhoto: NearbyProfilePhoto? = null
    private val preferences = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val ownFiles = "content://${context.packageName}.files/"

    private fun avatarUri(saved: String): String {
        val old = "${ownFiles}app_internal/visual-crops/"
        return if (saved.startsWith(old)) "${ownFiles}visual_crops/" + saved.removePrefix(old) else saved
    }

    fun loadShare(defaultPath: String, defaultReceiverName: String): ShareScreenPreferences = runCatching {
        val json = JSONObject(preferences.getString(KEY_SHARE, null) ?: return@runCatching defaultShare(defaultPath, defaultReceiverName))
        UiPreferenceRules.normalizeShare(
            ShareScreenPreferences(
                sharedPath = json.optString("sharedPath", defaultPath),
                protocol = enumValueOrDefault(json.optString("protocol"), LanTransferProtocol.WEB),
                durationMinutes = json.optInt("durationMinutes", 15),
                portText = json.optString("portText"),
                username = json.optString("username"),
                readOnly = json.optBoolean("readOnly"),
                anonymous = json.optBoolean("anonymous"),
                receiverName = json.optString("receiverName", defaultReceiverName),
                groupName = json.optString("groupName", "AF group"),
                ftpPath = json.optString("ftpPath", json.optString("sharedPath", defaultPath)),
                webDavPath = json.optString("webDavPath", json.optString("sharedPath", defaultPath)),
                nearbyReceivePath = json.optString("nearbyReceivePath", json.optString("sharedPath", defaultPath)),
                nearbyPathHistory = json.optJSONArray("nearbyPathHistory")?.let { history ->
                    (0 until history.length()).map { index -> history.optString(index) }
                }.orEmpty(),
                receiverAvatarUri = avatarUri(json.optString("receiverAvatarUri")),
                publicPhoto = NearbyProfilePhoto.restore(json.optString("publicPhotoV1")),
                groupAvatarUri = avatarUri(json.optString("groupAvatarUri")),
                hideOwnGroupRow = json.optBoolean("hideOwnGroupRow", false),
                nearbyConcurrentUploads = json.optInt("nearbyConcurrentUploads", 1),
                nearbyTypePaths = json.optJSONObject("nearbyTypePaths")?.let { paths ->
                    EntryKind.entries.mapNotNull { kind -> paths.optString(kind.name).takeIf(String::isNotBlank)?.let { kind to it } }.toMap()
                }.orEmpty(),
            ),
            defaultPath = defaultPath,
            defaultReceiverName = defaultReceiverName,
        )
    }.getOrElse { defaultShare(defaultPath, defaultReceiverName) }

    fun saveShare(value: ShareScreenPreferences, defaultPath: String, defaultReceiverName: String) {
        val normalized = UiPreferenceRules.normalizeShare(value, defaultPath, defaultReceiverName)
        val json = JSONObject()
            .put("version", 4)
            .put("sharedPath", normalized.sharedPath)
            .put("ftpPath", normalized.ftpPath)
            .put("webDavPath", normalized.webDavPath)
            .put("nearbyReceivePath", normalized.nearbyReceivePath)
            .put("nearbyPathHistory", JSONArray(normalized.nearbyPathHistory))
            .put("receiverAvatarUri", normalized.receiverAvatarUri)
            .put("publicPhotoV1", normalized.publicPhoto?.encoded)
            .put("groupAvatarUri", normalized.groupAvatarUri)
            .put("hideOwnGroupRow", normalized.hideOwnGroupRow)
            .put("nearbyConcurrentUploads", normalized.nearbyConcurrentUploads)
            .put("nearbyTypePaths", JSONObject(normalized.nearbyTypePaths.mapKeys { it.key.name }))
            .put("protocol", normalized.protocol.name)
            .put("durationMinutes", normalized.durationMinutes)
            .put("portText", normalized.portText)
            .put("username", normalized.username)
            .put("readOnly", normalized.readOnly)
            .put("anonymous", normalized.anonymous)
            .put("receiverName", normalized.receiverName)
            .put("groupName", normalized.groupName)
        check(preferences.commitChanges { putString(KEY_SHARE, json.toString()) }) {
            "Nustatymų įrašyti nepavyko"
        }
    }

    fun loadSearchDraft(): SearchDraftPreferences = runCatching {
        val json = JSONObject(preferences.getString(KEY_SEARCH, null) ?: return@runCatching SearchDraftPreferences())
        UiPreferenceRules.normalizeSearch(
            SearchDraftPreferences(
                scope = enumValueOrDefault(json.optString("scope"), SearchScopePreference.CURRENT_FOLDER),
                selectedStoragePaths = json.stringSet("selectedStoragePaths"),
                includeHidden = json.optBoolean("includeHidden"),
                useRegex = json.optBoolean("useRegex"),
                matchExtension = json.optBoolean("matchExtension"),
                searchContents = json.optBoolean("searchContents"),
                kinds = json.stringSet("kinds").mapNotNullTo(linkedSetOf()) { enumValueOrNull<EntryKind>(it) },
                minimumMiB = json.optString("minimumMiB"),
                maximumMiB = json.optString("maximumMiB"),
                newerThanDays = json.optionalInt("newerThanDays"),
                olderThanDays = json.optionalInt("olderThanDays"),
                tags = json.stringSet("tags"),
                advancedExpanded = json.optBoolean("advancedExpanded"),
            ),
        )
    }.getOrElse { SearchDraftPreferences() }

    fun saveSearchDraft(value: SearchDraftPreferences) {
        val normalized = UiPreferenceRules.normalizeSearch(value)
        val json = JSONObject()
            .put("scope", normalized.scope.name)
            .put("selectedStoragePaths", normalized.selectedStoragePaths.toJsonArray())
            .put("includeHidden", normalized.includeHidden)
            .put("useRegex", normalized.useRegex)
            .put("matchExtension", normalized.matchExtension)
            .put("searchContents", normalized.searchContents)
            .put("kinds", normalized.kinds.map(EntryKind::name).toJsonArray())
            .put("minimumMiB", normalized.minimumMiB)
            .put("maximumMiB", normalized.maximumMiB)
            .put("newerThanDays", normalized.newerThanDays ?: JSONObject.NULL)
            .put("olderThanDays", normalized.olderThanDays ?: JSONObject.NULL)
            .put("tags", normalized.tags.toJsonArray())
            .put("advancedExpanded", normalized.advancedExpanded)
        check(preferences.commitChanges { putString(KEY_SEARCH, json.toString()) }) {
            "Nustatymų įrašyti nepavyko"
        }
    }

    fun loadRecentView(): RecentViewPreferences = runCatching {
        val json = JSONObject(preferences.getString(KEY_RECENT_VIEW, null) ?: return@runCatching RecentViewPreferences())
        RecentViewPreferences(
            sort = json.optString("sort").takeIf { it in setOf("RECENT", "NAME", "SIZE", "TYPE") } ?: "RECENT",
            ascending = json.optBoolean("ascending"),
            dateRange = json.optString("dateRange").takeIf { it in setOf("ALL", "TODAY", "LAST_7_DAYS", "LAST_30_DAYS") } ?: "ALL",
        )
    }.getOrDefault(RecentViewPreferences())

    fun saveRecentView(value: RecentViewPreferences) {
        val json = JSONObject()
            .put("sort", value.sort)
            .put("ascending", value.ascending)
            .put("dateRange", value.dateRange)
        check(preferences.commitChanges { putString(KEY_RECENT_VIEW, json.toString()) }) {
            "Nustatymų įrašyti nepavyko"
        }
    }

    fun loadTransferPreferences(): TransferPreferences = runCatching {
        val raw = preferences.getString(KEY_TRANSFER, null) ?: return@runCatching TransferPreferences()
        if (raw.length > 4_096) return@runCatching TransferPreferences()
        val json = JSONObject(raw)
        if (json.optInt("version") != 1) return@runCatching TransferPreferences()
        fun readOptions(key: String, moving: Boolean): TransferOptions {
            val defaults = TransferOptions.defaults(moving)
            val options = json.optJSONObject(key) ?: return defaults
            val policy = enumValueOrNull<ConflictPolicy>(options.optString("conflictPolicy")) ?: return defaults
            val verification = enumValueOrNull<TransferVerification>(options.optString("verification")) ?: return defaults
            val failure = enumValueOrNull<TransferFailurePolicy>(options.optString("failurePolicy")) ?: return defaults
            val ask = options.opt("askBeforeTransfer") as? Boolean ?: return defaults
            return TransferOptions(policy, verification, failure, ask).normalized(moving)
        }
        TransferPreferences(copy = readOptions("copy", false), move = readOptions("move", true))
    }.getOrDefault(TransferPreferences())

    fun saveTransferPreferences(value: TransferPreferences) {
        fun writeOptions(options: TransferOptions) = JSONObject()
            .put("conflictPolicy", options.conflictPolicy.name)
            .put("verification", options.verification.name)
            .put("failurePolicy", options.failurePolicy.name)
            .put("askBeforeTransfer", options.askBeforeTransfer)
        val json = JSONObject().put("version", 1)
            .put("copy", writeOptions(value.optionsFor(false)))
            .put("move", writeOptions(value.optionsFor(true)))
        check(preferences.commitChanges { putString(KEY_TRANSFER, json.toString()) }) {
            "Nustatymų įrašyti nepavyko"
        }
    }

    fun loadFeatureVisibility(): FeatureVisibility = runCatching {
        val json = JSONObject(preferences.getString(KEY_FEATURES, null) ?: return@runCatching FeatureVisibility())
        if (json.optInt("version") != 1) return@runCatching FeatureVisibility()
        val names = json.stringSet("hidden")
        FeatureVisibility(OptionalFeature.entries.filterTo(linkedSetOf()) { it.name in names })
    }.getOrDefault(FeatureVisibility())

    fun saveFeatureVisibility(value: FeatureVisibility) {
        val json = JSONObject().put("version", 1)
            .put("hidden", value.hidden.sortedBy { it.ordinal }.map { it.name }.toJsonArray())
        check(preferences.commitChanges { putString(KEY_FEATURES, json.toString()) }) {
            "Nustatymų įrašyti nepavyko"
        }
    }

    private fun defaultShare(defaultPath: String, defaultReceiverName: String): ShareScreenPreferences =
        UiPreferenceRules.normalizeShare(
            ShareScreenPreferences(sharedPath = defaultPath, receiverName = defaultReceiverName),
            defaultPath,
            defaultReceiverName,
        )

    private fun JSONObject.stringSet(key: String): Set<String> {
        val array = optJSONArray(key) ?: return emptySet()
        return buildSet {
            repeat(array.length()) { index ->
                array.optString(index).takeIf(String::isNotBlank)?.let(::add)
            }
        }
    }

    private fun JSONObject.optionalInt(key: String): Int? =
        if (!has(key) || isNull(key)) null else optInt(key)

    private fun Collection<String>.toJsonArray(): JSONArray = JSONArray().also { array -> forEach(array::put) }

    private inline fun <reified T : Enum<T>> enumValueOrDefault(value: String, default: T): T =
        enumValueOrNull<T>(value) ?: default

    private inline fun <reified T : Enum<T>> enumValueOrNull(value: String): T? =
        enumValues<T>().firstOrNull { it.name == value }

    private companion object {
        const val PREFS = "ui_preferences_v1"
        const val KEY_SHARE = "share"
        const val KEY_SEARCH = "search"
        const val KEY_RECENT_VIEW = "recent_view"
        const val KEY_TRANSFER = "transfer_options"
        const val KEY_FEATURES = "feature_visibility"
    }
}

internal object UiPreferenceRules {
    private const val MAX_PATH_LENGTH = 4_096
    private const val MAX_USERNAME_LENGTH = 128
    private const val MAX_RECEIVER_NAME_LENGTH = 80
    private const val MAX_GROUP_NAME_LENGTH = NearbyGroupInvite.MAX_GROUP_NAME_LENGTH
    private const val MAX_SELECTED_ROOTS = 32
    private const val MAX_TAGS = 40
    private const val MAX_TAG_LENGTH = 120
    private val supportedDayChoices = setOf(7, 30, 365)

    fun normalizeShare(
        value: ShareScreenPreferences,
        defaultPath: String,
        defaultReceiverName: String,
    ): ShareScreenPreferences {
        val safeDefaultPath = cleanSingleLine(defaultPath, MAX_PATH_LENGTH).ifBlank { "/" }
        val safeDefaultName = cleanSingleLine(defaultReceiverName, MAX_RECEIVER_NAME_LENGTH).ifBlank { "Android phone" }
        return value.copy(
            sharedPath = cleanSingleLine(value.sharedPath, MAX_PATH_LENGTH).ifBlank { safeDefaultPath },
            ftpPath = cleanSingleLine(value.ftpPath, MAX_PATH_LENGTH).ifBlank { safeDefaultPath },
            webDavPath = cleanSingleLine(value.webDavPath, MAX_PATH_LENGTH).ifBlank { safeDefaultPath },
            nearbyReceivePath = cleanSingleLine(value.nearbyReceivePath, MAX_PATH_LENGTH).ifBlank { safeDefaultPath },
            nearbyPathHistory = value.nearbyPathHistory.asSequence()
                .map { cleanSingleLine(it, MAX_PATH_LENGTH) }
                .filter(String::isNotBlank).distinct().take(6).toList(),
            receiverAvatarUri = value.receiverAvatarUri.takeIf { it.startsWith("content://") && it.length <= 2_048 }.orEmpty(),
            publicPhoto = value.publicPhoto.takeIf {
                value.receiverAvatarUri.startsWith("content://") && value.receiverAvatarUri.length <= 2_048
            },
            groupAvatarUri = value.groupAvatarUri.takeIf { it.startsWith("content://") && it.length <= 2_048 }.orEmpty(),
            nearbyConcurrentUploads = value.nearbyConcurrentUploads.coerceIn(1, 5),
            nearbyTypePaths = value.nearbyTypePaths.filterKeys { it in setOf(EntryKind.IMAGE, EntryKind.VIDEO, EntryKind.AUDIO, EntryKind.DOCUMENT, EntryKind.ARCHIVE, EntryKind.APK) }
                .mapValues { cleanSingleLine(it.value, MAX_PATH_LENGTH) }.filterValues(String::isNotBlank),
            durationMinutes = LanSessionDuration.normalize(value.durationMinutes),
            portText = value.portText.filter(Char::isDigit).take(5),
            username = cleanSingleLine(value.username, MAX_USERNAME_LENGTH),
            receiverName = cleanSingleLine(value.receiverName, MAX_RECEIVER_NAME_LENGTH).ifBlank { safeDefaultName },
            groupName = cleanSingleLine(value.groupName, MAX_GROUP_NAME_LENGTH).ifBlank { "AF group" },
        )
    }

    fun normalizeSearch(value: SearchDraftPreferences): SearchDraftPreferences = value.copy(
        selectedStoragePaths = value.selectedStoragePaths.asSequence()
            .map { cleanSingleLine(it, MAX_PATH_LENGTH) }
            .filter(String::isNotBlank)
            .distinct()
            .take(MAX_SELECTED_ROOTS)
            .toCollection(linkedSetOf()),
        minimumMiB = decimal(value.minimumMiB),
        maximumMiB = decimal(value.maximumMiB),
        newerThanDays = value.newerThanDays?.takeIf(supportedDayChoices::contains),
        olderThanDays = value.olderThanDays?.takeIf(supportedDayChoices::contains),
        tags = value.tags.asSequence()
            .map { cleanSingleLine(it, MAX_TAG_LENGTH) }
            .filter(String::isNotBlank)
            .distinct()
            .take(MAX_TAGS)
            .toCollection(linkedSetOf()),
    )

    private fun decimal(value: String): String {
        var decimalSeen = false
        return buildString {
            value.forEach { character ->
                when {
                    character.isDigit() -> append(character)
                    (character == '.' || character == ',') && !decimalSeen -> {
                        append('.')
                        decimalSeen = true
                    }
                }
            }
        }.take(16)
    }

    private fun cleanSingleLine(value: String, maximumLength: Int): String =
        value.filterNot(Char::isISOControl).trim().take(maximumLength)
}
