package com.affilemanager.app.ui

import androidx.core.net.toUri
import com.affilemanager.app.ui.localization.appString
import com.affilemanager.app.ui.localization.appLanguageContext
import com.affilemanager.app.media.editing.MediaExportEngine
import com.affilemanager.app.media.editing.MediaExportFile

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.content.ContentResolver
import android.provider.OpenableColumns
import android.provider.Settings
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.affilemanager.app.AFFileManagerApplication
import com.affilemanager.app.R
import com.affilemanager.app.cleanup.CopyArea
import com.affilemanager.app.advanced.AdvancedAccessMode
import com.affilemanager.app.advanced.AdvancedAccessBackend
import com.affilemanager.app.advanced.AdvancedAccessState
import com.affilemanager.app.advanced.ClonedAppStorage
import com.affilemanager.app.advanced.PrivilegedPathRules
import com.affilemanager.app.archive.ArchiveEntryInfo
import com.affilemanager.app.archive.ArchivePasswordSession
import com.affilemanager.app.archive.ArchivePasswordRequiredException
import com.affilemanager.app.archive.ArchiveFormat
import com.affilemanager.app.archive.ArchiveCompressionRules
import com.affilemanager.app.archive.ArchiveMutationRules
import com.affilemanager.app.core.FileSystemRules
import com.affilemanager.app.data.SafLocation
import com.affilemanager.app.data.RemovableStorageAccess
import com.affilemanager.app.data.SafEntry
import com.affilemanager.app.data.RecentItem
import com.affilemanager.app.data.RecentFileItem
import com.affilemanager.app.data.SavedSearch
import com.affilemanager.app.data.SearchDraftPreferences
import com.affilemanager.app.data.ShareScreenPreferences
import com.affilemanager.app.data.TrashBrowserEntry
import com.affilemanager.app.data.TrashItem
import com.affilemanager.app.data.TrashPathRules
import com.affilemanager.app.data.TrashRetentionPeriod
import com.affilemanager.app.data.PanelWorkspace
import com.affilemanager.app.data.WorkspaceSession
import com.affilemanager.app.data.WorkspaceTab
import com.affilemanager.app.data.WorkspaceSessionRepository
import com.affilemanager.app.cleanup.DeviceCleanupSnapshot
import com.affilemanager.app.data.FileTagSnapshot
import com.affilemanager.app.data.FileCategory
import com.affilemanager.app.data.CategoryStorageScope
import com.affilemanager.app.data.CategoryViewMode
import com.affilemanager.app.data.DirectoryDisplayDefaults
import com.affilemanager.app.data.DirectoryDisplaySettings
import com.affilemanager.app.data.DirectoryDisplayRules
import com.affilemanager.app.data.DirectorySortSettings
import com.affilemanager.app.data.DirectoryGridStyle
import com.affilemanager.app.data.DirectoryLayoutMode
import com.affilemanager.app.data.HomeCustomization
import com.affilemanager.app.data.HomeCustomizationRules
import com.affilemanager.app.data.HomeDisplayArea
import com.affilemanager.app.data.HomeSection
import com.affilemanager.app.data.HomeShortcut
import com.affilemanager.app.data.HomeShortcutNavigationRules
import com.affilemanager.app.editing.EditConflict
import com.affilemanager.app.editing.EditDestination
import com.affilemanager.app.editing.EditDestinationRules
import com.affilemanager.app.editing.EditExistingPolicy
import com.affilemanager.app.editing.EditOrigin
import com.affilemanager.app.editing.EditSaveAsConflict
import com.affilemanager.app.editing.EditSaveAsResult
import com.affilemanager.app.editing.EditSaveResult
import com.affilemanager.app.editing.EditSession
import com.affilemanager.app.editing.EditabilityRules
import com.affilemanager.app.editing.FileRevision
import com.affilemanager.app.editing.LineEnding
import com.affilemanager.app.editing.TextEncoding
import com.affilemanager.app.model.ClipboardMode
import com.affilemanager.app.model.ClipboardSource
import com.affilemanager.app.model.ContentFileEntry
import com.affilemanager.app.model.ClipboardState
import com.affilemanager.app.model.ConflictPolicy
import com.affilemanager.app.model.DuplicateGroup
import com.affilemanager.app.model.DirectoryContentsUsage
import com.affilemanager.app.model.EntryKind
import com.affilemanager.app.model.FileEntry
import com.affilemanager.app.model.SearchFilters
import com.affilemanager.app.model.SimilarImageGroup
import com.affilemanager.app.model.SortDirection
import com.affilemanager.app.model.SortMode
import com.affilemanager.app.model.StorageAnalysis
import com.affilemanager.app.model.StorageRoot
import com.affilemanager.app.model.StorageRootKind
import com.affilemanager.app.data.FileSelectionSummary
import com.affilemanager.app.network.NetworkProfile
import com.affilemanager.app.network.NetworkProfileRules
import com.affilemanager.app.network.NextcloudLoginClient
import com.affilemanager.app.network.NetworkProtocol
import com.affilemanager.app.network.RemoteClient
import com.affilemanager.app.network.RemoteEntry
import com.affilemanager.app.network.RemoteErrorInfo
import com.affilemanager.app.network.RemoteErrorPresenter
import com.affilemanager.app.network.RemoteOperation
import com.affilemanager.app.network.RemotePath
import com.affilemanager.app.network.ReconnectingRemoteClient
import com.affilemanager.app.network.RemoteCopyEngine
import com.affilemanager.app.network.RemoteSelectionInfoScanner
import com.affilemanager.app.operations.OperationStatus
import com.affilemanager.app.operations.OperationContext
import com.affilemanager.app.operations.BatchRenamePreview
import com.affilemanager.app.operations.BatchRenameSpec
import com.affilemanager.app.operations.BatchRenameUndo
import com.affilemanager.app.operations.DurableTransferPlanner
import com.affilemanager.app.operations.TransferFailurePolicy
import com.affilemanager.app.operations.TransferVerification
import com.affilemanager.app.pdfsigning.PdfSignaturePlacement
import com.affilemanager.app.pdfsigning.SavedSignature
import com.affilemanager.app.pdfsigning.SignatureDrawing
import com.affilemanager.app.security.VaultHeader
import com.affilemanager.app.sync.SyncActionType
import com.affilemanager.app.sync.SyncConflictPolicy
import com.affilemanager.app.sync.SyncMode
import com.affilemanager.app.sync.SyncPreview
import com.affilemanager.app.sync.SyncSchedule
import com.affilemanager.app.terminal.LocalPtyBackend
import com.affilemanager.app.terminal.PrivilegedPtyBackend
import com.affilemanager.app.terminal.ShellCommandRules
import com.affilemanager.app.terminal.SshTerminalBackend
import com.affilemanager.app.terminal.TerminalPasteRules
import com.affilemanager.app.terminal.TerminalPasteResult
import com.affilemanager.app.transfer.PreparedNearbyTransfer
import com.affilemanager.app.update.AppRelease
import com.affilemanager.app.update.AppUpdateState
import com.affilemanager.app.workflow.AfAutomationRule
import com.affilemanager.app.workflow.AfAutomationSchedule
import com.affilemanager.app.workflow.AfDestinationRef
import com.affilemanager.app.workflow.AfLocationKind
import com.affilemanager.app.workflow.AfLocationRef
import com.affilemanager.app.workflow.AfOperationReceipt
import com.affilemanager.app.workflow.AfPlanDefinition
import com.affilemanager.app.workflow.AfPreflightSummary
import com.affilemanager.app.workflow.AfPreflightFingerprint
import com.affilemanager.app.workflow.AfSourceRef
import com.affilemanager.app.workflow.AfSourceKind
import com.affilemanager.app.workflow.AfUndoPreview
import com.affilemanager.app.workflow.AfWorkflowLimits
import com.affilemanager.app.workflow.AfWorkflowPaths
import com.affilemanager.app.workflow.AfWorkflowSnapshot
import com.affilemanager.app.workflow.identityKey
import com.affilemanager.app.ui.preview.RemotePreviewCache
import com.affilemanager.app.ui.preview.MediaNavigationRules
import com.affilemanager.app.ui.preview.PreviewSource
import com.affilemanager.app.ui.preview.canOpenAsText
import com.affilemanager.app.ui.preview.previewSource
import com.affilemanager.app.ui.theme.AppColorPalette
import com.affilemanager.app.ui.theme.AppThemeMode
import com.affilemanager.app.search.AnalysisProgress
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.io.FileNotFoundException
import java.util.UUID

private const val ADVANCED_STORAGE_SCROLL_OWNER = "advanced-storage"
private const val MAX_ARCHIVE_THUMBNAIL_BYTES = 32L * 1_024L * 1_024L
private const val MAX_ARCHIVE_PREVIEW_BYTES = 256L * 1_024L * 1_024L
private const val MAX_ARCHIVE_MATERIALIZED_ITEMS = 256
private const val MAX_ARCHIVE_SHARE_FILES = 1_000

enum class AppSection {
    FILES,
    ANALYZE,
    CONNECTIONS,
    SHARE,
    TOOLS,
}

enum class PanelId {
    LEFT,
    RIGHT,
}

data class SharingWidgetTarget(val phone: Boolean, val sequence: Long)

data class PanelUiState(
    val path: String = Environment.getExternalStorageDirectory().absolutePath,
    val entries: List<FileEntry> = emptyList(),
    val selectedPaths: Set<String> = emptySet(),
    val sortMode: SortMode = SortMode.NAME,
    val sortDirection: SortDirection = SortDirection.ASCENDING,
    val includeHidden: Boolean = false,
    val grid: Boolean = false,
    val showThumbnails: Boolean = false,
    val iconScalePercent: Int = 100,
    val spacingScalePercent: Int = 100,
    val gridColumns: Int = 3,
    val gridColumnsLandscape: Int? = null,
    val gridStyle: DirectoryGridStyle = DirectoryGridStyle.CARDS,
    val loading: Boolean = false,
    val listingScannedEntries: Int = 0,
    val listingMetadataEntries: Int = 0,
    val listingTruncated: Boolean = false,
    val error: String? = null,
    val backHistory: List<String> = emptyList(),
    val forwardHistory: List<String> = emptyList(),
    val returnToHomeAtBoundary: Boolean = false,
    val scrollToTopRequest: Long = 0L,
)

data class SearchUiState(
    val filters: SearchFilters = SearchFilters(),
    val roots: List<String> = emptyList(),
    val results: List<FileEntry> = emptyList(),
    val selectedPaths: Set<String> = emptySet(),
    val scannedEntries: Int = 0,
    val truncated: Boolean = false,
    val running: Boolean = false,
    val error: String? = null,
)

data class RecentFilesUiState(
    val addedItems: List<RecentFileItem> = emptyList(),
    val openedItems: List<RecentFileItem> = emptyList(),
    val loading: Boolean = false,
    val error: String? = null,
) {
    val items: List<RecentFileItem> = (addedItems + openedItems)
        .groupBy { it.entry.absolutePath }
        .mapNotNull { (_, values) -> values.maxByOrNull(RecentFileItem::recentAtMillis) }
        .sortedWith(compareByDescending<RecentFileItem> { it.recentAtMillis }.thenBy { it.entry.name.lowercase() })
        .take(com.affilemanager.app.data.RecentFileRepository.MAX_VISIBLE_ITEMS)
}

data class BatchRenameUiState(
    val open: Boolean = false,
    val sourcePaths: List<String> = emptyList(),
    val spec: BatchRenameSpec = BatchRenameSpec(),
    val preview: BatchRenamePreview? = null,
    val running: Boolean = false,
    val error: String? = null,
)

data class AnalysisUiState(
    val analysis: StorageAnalysis? = null,
    val duplicates: List<DuplicateGroup> = emptyList(),
    val duplicateCandidatesScanned: Int = 0,
    val duplicateScanTruncated: Boolean = false,
    val similarImages: List<SimilarImageGroup> = emptyList(),
    val rootPath: String? = null,
    val rootPaths: List<String> = emptyList(),
    val allStorage: Boolean = false,
    val running: Boolean = false,
    val similarImagesRunning: Boolean = false,
    val similarImagesAnalyzed: Boolean = false,
    val similarImagesError: String? = null,
    val progress: AnalysisProgress? = null,
    val cancelled: Boolean = false,
    val error: String? = null,
)

data class IncomingShareUiState(
    val requestId: Long,
    val uris: List<Uri>,
    val entry: com.affilemanager.app.transfer.NearbyEntry = com.affilemanager.app.transfer.NearbyEntry.SEND,
)

data class DeviceCleanupUiState(
    val open: Boolean = false,
    val loading: Boolean = false,
    val snapshot: DeviceCleanupSnapshot? = null,
    val error: String? = null,
)

enum class CleanupReviewTarget { OVERVIEW, TEMPORARY_FILES }

private data class DeviceCleanupLoadResult(
    val snapshot: DeviceCleanupSnapshot,
    val standardScanError: String?,
)

data class FileCategoryUiState(
    val open: Boolean = false,
    val category: FileCategory? = null,
    val entries: List<FileEntry> = emptyList(),
    val selectedPaths: Set<String> = emptySet(),
    val grid: Boolean = false,
    val iconScalePercent: Int = 100,
    val spacingScalePercent: Int = 100,
    val gridColumns: Int = 3,
    val gridColumnsLandscape: Int? = null,
    val gridStyle: DirectoryGridStyle = DirectoryGridStyle.CARDS,
    val showThumbnails: Boolean = false,
    val showSystemApps: Boolean = false,
    val appScope: com.affilemanager.app.data.InstalledAppScope = com.affilemanager.app.data.InstalledAppScope.USER,
    val storageScope: CategoryStorageScope = CategoryStorageScope.ALL,
    val viewMode: CategoryViewMode = CategoryViewMode.FILES,
    val parentFolderPath: String? = null,
    val sortMode: SortMode = SortMode.NAME,
    val sortDirection: SortDirection = SortDirection.ASCENDING,
    val scannedRows: Int = 0,
    val nextOffset: Int? = null,
    val truncated: Boolean = false,
    val loading: Boolean = false,
    val loadingMore: Boolean = false,
    val scrollToTopRequest: Long = 0L,
    val error: String? = null,
)

internal object AnalysisSelectionRules {
    fun canModify(roots: Collection<File>, candidate: File): Boolean = roots.any { root ->
        when {
            root.isFile -> candidate == root
            root.isDirectory -> candidate != root && FileSystemRules.isContained(root, candidate)
            else -> false
        }
    }
}

data class AdvancedBrowserUiState(
    val open: Boolean = false,
    val title: String = "Apsaugoti Android failai",
    val path: String = "",
    val entries: List<FileEntry> = emptyList(),
    val selectedPaths: Set<String> = emptySet(),
    val backHistory: List<String> = emptyList(),
    val includeHidden: Boolean = false,
    val grid: Boolean = false,
    val iconScalePercent: Int = 100,
    val spacingScalePercent: Int = 100,
    val gridColumns: Int = 3,
    val gridColumnsLandscape: Int? = null,
    val gridStyle: DirectoryGridStyle = DirectoryGridStyle.CARDS,
    val sortMode: SortMode = SortMode.NAME,
    val sortDirection: SortDirection = SortDirection.ASCENDING,
    val loading: Boolean = false,
    val error: String? = null,
)

enum class PanelComparisonStatus { SAME, DIFFERENT, LEFT_ONLY, RIGHT_ONLY }

data class PanelComparisonEntry(
    val name: String,
    val status: PanelComparisonStatus,
    val leftPath: String? = null,
    val rightPath: String? = null,
    val detail: String,
)

data class PanelComparisonUiState(
    val open: Boolean = false,
    val running: Boolean = false,
    val leftPath: String = "",
    val rightPath: String = "",
    val entries: List<PanelComparisonEntry> = emptyList(),
    val error: String? = null,
)

data class NetworkUiState(
    val profiles: List<NetworkProfile> = emptyList(),
    val connectedProfile: NetworkProfile? = null,
    val path: String = "/",
    val entries: List<RemoteEntry> = emptyList(),
    val selectedPaths: Set<String> = emptySet(),
    val backHistory: List<String> = emptyList(),
    val forwardHistory: List<String> = emptyList(),
    val includeHidden: Boolean = false,
    val grid: Boolean = false,
    val iconScalePercent: Int = 100,
    val spacingScalePercent: Int = 100,
    val gridColumns: Int = 3,
    val gridColumnsLandscape: Int? = null,
    val gridStyle: DirectoryGridStyle = DirectoryGridStyle.CARDS,
    val sortMode: SortMode = SortMode.NAME,
    val sortDirection: SortDirection = SortDirection.ASCENDING,
    val openingPath: String? = null,
    val loading: Boolean = false,
    val error: RemoteErrorInfo? = null,
    val browserTabId: String? = null,
    val sftpTabs: List<SftpTabItem> = emptyList(),
    val connecting: Boolean = false,
    val connectionError: RemoteErrorInfo? = null,
)

data class RemoteClipboardState(
    val profileId: String,
    val entries: List<RemoteEntry>,
)

data class AfClipboardState(
    val sources: List<AfSourceRef>,
    val moveAfterVerifiedCopies: Boolean = false,
)

enum class AfWorkflowTab { PLANS, TIMELINE, AUTOMATION }

data class AfWorkflowUiState(
    val open: Boolean = false,
    val tab: AfWorkflowTab = AfWorkflowTab.PLANS,
    val editingPlanId: String? = null,
    val name: String = "",
    val sources: List<AfSourceRef> = emptyList(),
    val destinations: List<AfDestinationRef> = emptyList(),
    val conflictPolicy: ConflictPolicy = ConflictPolicy.KEEP_BOTH,
    val verification: TransferVerification = TransferVerification.SIZE,
    val failurePolicy: TransferFailurePolicy = TransferFailurePolicy.STOP,
    val deleteSourcesAfterVerifiedCopies: Boolean = false,
    val fileManagerTransfer: Boolean = false,
    val preview: AfPreflightSummary? = null,
    val automationPreview: AfPreflightSummary? = null,
    val undoPreview: AfUndoPreview? = null,
    val selectedReceiptId: String? = null,
    val timelineQuery: String = "",
    val working: Boolean = false,
    val error: String? = null,
)

data class SafBrowserUiState(
    val location: SafLocation? = null,
    val currentUri: String? = null,
    val title: String = "",
    val entries: List<SafEntry> = emptyList(),
    val selectedUris: Set<String> = emptySet(),
    val backStack: List<Pair<String, String>> = emptyList(),
    val grid: Boolean = false,
    val iconScalePercent: Int = 100,
    val spacingScalePercent: Int = 100,
    val gridColumns: Int = 3,
    val gridColumnsLandscape: Int? = null,
    val gridStyle: DirectoryGridStyle = DirectoryGridStyle.CARDS,
    val showThumbnails: Boolean = false,
    val sortMode: SortMode = SortMode.NAME,
    val sortDirection: SortDirection = SortDirection.ASCENDING,
    val loading: Boolean = false,
    val error: String? = null,
)

data class TrashBrowserUiState(
    val open: Boolean = false,
    val itemId: String? = null,
    val relativePath: String = "",
    val rootName: String? = null,
    val entries: List<TrashBrowserEntry> = emptyList(),
    val grid: Boolean = false,
    val iconScalePercent: Int = 100,
    val spacingScalePercent: Int = 100,
    val gridColumns: Int = 3,
    val gridColumnsLandscape: Int? = null,
    val gridStyle: DirectoryGridStyle = DirectoryGridStyle.CARDS,
    val showThumbnails: Boolean = false,
    val sortMode: SortMode = SortMode.NAME,
    val sortDirection: SortDirection = SortDirection.ASCENDING,
    val storedItemCount: Int = 0,
    val storedItemCountComplete: Boolean = true,
    val retentionPeriod: TrashRetentionPeriod = TrashRetentionPeriod.NEVER,
    val loading: Boolean = false,
    val emptying: Boolean = false,
    val error: String? = null,
)

data class SyncUiState(
    val mode: SyncMode = SyncMode.TWO_WAY,
    val conflictPolicy: SyncConflictPolicy = SyncConflictPolicy.REPORT_ONLY,
    val localRoot: String = "",
    val remoteRoot: String = "/",
    val preview: SyncPreview? = null,
    val running: Boolean = false,
    val error: String? = null,
)

data class FileEditUiState(
    val sourceKey: String? = null,
    val temporaryDownload: Boolean = false,
    val session: EditSession? = null,
    val text: String? = null,
    val stagedText: String? = null,
    val encoding: TextEncoding? = null,
    val stagedEncoding: TextEncoding? = null,
    val lineEnding: LineEnding? = null,
    val stagedLineEnding: LineEnding? = null,
    val textChanged: Boolean = false,
    val preparing: Boolean = false,
    val saving: Boolean = false,
    val modifyingPdf: Boolean = false,
    val modifyingMedia: Boolean = false,
    val exportOnly: Boolean = false,
    val status: String? = null,
    val error: String? = null,
    val conflict: EditConflict? = null,
    val saveAsConflict: EditSaveAsConflict? = null,
    val confirmDiscard: Boolean = false,
    val closeAfterSave: Boolean = false,
) {
    val modifying: Boolean get() = modifyingPdf || modifyingMedia
    val formatChanged: Boolean get() = encoding != stagedEncoding || lineEnding != stagedLineEnding
    val hasOriginChanges: Boolean get() = textChanged || formatChanged || session?.hasOriginChanges == true
    val hasUnsavedChanges: Boolean get() = textChanged || formatChanged || session?.hasUnsavedChanges == true
}

data class InitialMediaPlayback(val speed: Float, val loop: Boolean, val autoPlay: Boolean,
    val requestId: String = java.util.UUID.randomUUID().toString()) {
    init { require(speed.isFinite() && speed in .5f..2f) }
}

sealed interface PreviewTarget {
    data class LocalFile(
        val entry: FileEntry,
        val playbackStart: InitialMediaPlayback? = null,
        val advancedOrigin: Boolean = false,
    ) : PreviewTarget
    data class TrashFile(val itemId: String, val entry: FileEntry) : PreviewTarget
    data class ContentFile(val entry: ContentFileEntry) : PreviewTarget
    data class RemoteFile(
        val remote: RemoteEntry,
        val cachedFile: File,
        val profileId: String,
        val connectionName: String,
    ) : PreviewTarget
    data class PrivilegedFile(
        val entry: FileEntry,
        val cachedFile: File,
        val localOrigin: Boolean = false,
        val playbackStart: InitialMediaPlayback? = null,
    ) : PreviewTarget
    data class Archive(val file: FileEntry, val entries: List<ArchiveEntryInfo>,
        val browser: ArchiveBrowserUiState = ArchiveBrowserUiState()) : PreviewTarget
    data class RemoteArchive(
        val remote: RemoteEntry,
        val file: FileEntry,
        val profileId: String,
        val connectionName: String,
        val entries: List<ArchiveEntryInfo>,
        val browser: ArchiveBrowserUiState = ArchiveBrowserUiState(),
    ) : PreviewTarget
    data class ArchiveEntry(val file: FileEntry) : PreviewTarget
    data class Vault(val file: FileEntry, val header: VaultHeader) : PreviewTarget
}

data class SignatureLibraryUiState(
    val items: List<SavedSignature> = emptyList(),
    val loading: Boolean = false,
    val error: String? = null,
)

data class ArchiveUnlockUiState(
    val target: PreviewTarget,
    val busy: Boolean = false,
    val error: String? = null,
)

enum class NextcloudLoginPhase { IDLE, STARTING, WAITING_FOR_BROWSER, SAVING }

data class NextcloudLoginUiState(
    val open: Boolean = false,
    val server: String = "",
    val phase: NextcloudLoginPhase = NextcloudLoginPhase.IDLE,
    val error: String? = null,
) {
    val running: Boolean get() = phase != NextcloudLoginPhase.IDLE
}

enum class UiMessageAction { UNDO_BATCH_RENAME }

data class UiMessage(
    val text: String,
    val error: Boolean = false,
    val action: UiMessageAction? = null,
)

enum class HomeToolPage {
    FAVORITES,
    TAGS,
}

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val graph = (application as AFFileManagerApplication).graph
    private val nextcloudLoginClient = NextcloudLoginClient()
    private var nextcloudLoginJob: Job? = null
    private val legacyFilesHomeDisplayIdentity = "virtual:files-home"
    private val remotePreviewCache = RemotePreviewCache(application.cacheDir)
    private val archiveMaterializationMutex = Mutex()
    private val archivePasswords = ArchivePasswordSession()
    private val _archiveUnlock = MutableStateFlow<ArchiveUnlockUiState?>(null)
    val archiveUnlock = _archiveUnlock.asStateFlow()
    private var archiveUnlockJob: Job? = null
    private var archiveBrowseRequestId = 0L
    private var archiveReturnTarget: PreviewTarget? = null
    private var archiveMaterializationKey: String? = null
    private var archiveMaterializationRoot: File? = null
    private val archiveMaterializedFiles = linkedMapOf<String, File>()
    private val initialPrimaryPath = Environment.getExternalStorageDirectory().absolutePath
    private val initialDownloadsPath = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        .takeIf(File::isDirectory)?.absolutePath ?: initialPrimaryPath
    private val initialWorkspace = graph.workspaceSession.load(initialDownloadsPath, initialPrimaryPath)
    private val defaultReceiverName = Build.MODEL.take(80).ifBlank { "Android phone" }
    private val homeBuiltInShortcuts = listOf(
        HomeShortcut(
            id = "builtin.downloads",
            title = "Atsisiuntimai",
            path = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS).absolutePath,
            builtIn = true,
        ),
        HomeShortcut(
            id = "builtin.documents",
            title = "Dokumentai",
            path = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS).absolutePath,
            builtIn = true,
        ),
        HomeShortcut(
            id = "builtin.pictures",
            title = "Nuotraukos",
            path = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DCIM).absolutePath,
            builtIn = true,
        ),
        HomeShortcut(
            id = "builtin.videos",
            title = "Vaizdo įrašai",
            path = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES).absolutePath,
            builtIn = true,
        ),
        HomeShortcut(
            id = "builtin.music",
            title = "Muzika",
            path = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC).absolutePath,
            builtIn = true,
        ),
        HomeShortcut(
            id = "builtin.archives",
            title = "Archyvai",
            path = initialPrimaryPath,
            builtIn = true,
        ),
        HomeShortcut(
            id = "builtin.apps",
            title = "Programos",
            path = initialPrimaryPath,
            builtIn = true,
        ),
        HomeShortcut(
            id = "builtin.installed_apps",
            title = "Įdiegtos programos",
            path = initialPrimaryPath,
            builtIn = true,
        ),
    ) + listOfNotNull(
        if (ClonedAppStorage.shouldOffer(Build.MANUFACTURER, File(initialPrimaryPath))) {
            HomeShortcut(
                id = ClonedAppStorage.SHORTCUT_ID,
                title = "Klonuotų programų failai",
                path = initialPrimaryPath,
                builtIn = true,
            )
        } else null,
    )

    private val _section = MutableStateFlow(AppSection.FILES)
    val section: StateFlow<AppSection> = _section.asStateFlow()
    private val _sharingWidgetTarget = MutableStateFlow<SharingWidgetTarget?>(null)
    val sharingWidgetTarget = _sharingWidgetTarget.asStateFlow()

    val updateState: StateFlow<AppUpdateState> = graph.updates.state
    val appearanceSettings = graph.appearance.settings

    private val _filesHomeVisible = MutableStateFlow(true)
    val filesHomeVisible: StateFlow<Boolean> = _filesHomeVisible.asStateFlow()

    private val _homeToolPage = MutableStateFlow<HomeToolPage?>(null)
    val homeToolPage: StateFlow<HomeToolPage?> = _homeToolPage.asStateFlow()

    private val _filesHomeDisplaySettings = MutableStateFlow(initialHomeDisplaySettings(HomeDisplayArea.QUICK_LOCATIONS))
    val filesHomeDisplaySettings: StateFlow<DirectoryDisplaySettings> = _filesHomeDisplaySettings.asStateFlow()

    private val _storageHomeDisplaySettings = MutableStateFlow(initialHomeDisplaySettings(HomeDisplayArea.STORAGE))
    val storageHomeDisplaySettings: StateFlow<DirectoryDisplaySettings> = _storageHomeDisplaySettings.asStateFlow()

    private val _favoritesHomeDisplaySettings = MutableStateFlow(initialHomeDisplaySettings(HomeDisplayArea.FAVORITES))
    val favoritesHomeDisplaySettings: StateFlow<DirectoryDisplaySettings> = _favoritesHomeDisplaySettings.asStateFlow()

    private val _tagsHomeDisplaySettings = MutableStateFlow(initialHomeDisplaySettings(HomeDisplayArea.TAGS))
    val tagsHomeDisplaySettings: StateFlow<DirectoryDisplaySettings> = _tagsHomeDisplaySettings.asStateFlow()

    private val _homeCustomization = MutableStateFlow(
        runCatching { graph.navigation.homeCustomization(homeBuiltInShortcuts) }
            .getOrElse { HomeCustomizationRules.normalize(HomeCustomization(), homeBuiltInShortcuts) },
    )
    val homeCustomization: StateFlow<HomeCustomization> = _homeCustomization.asStateFlow()

    private val _activePanel = MutableStateFlow(PanelId.LEFT)
    val activePanel: StateFlow<PanelId> = _activePanel.asStateFlow()

    private val _leftTabs = MutableStateFlow(initialWorkspace.left)
    val leftTabs: StateFlow<PanelWorkspace> = _leftTabs.asStateFlow()

    private val _rightTabs = MutableStateFlow(initialWorkspace.right)
    val rightTabs: StateFlow<PanelWorkspace> = _rightTabs.asStateFlow()

    private val fileScrollPositions = FileScrollPositionStore()

    private val _leftPanel = MutableStateFlow(initialWorkspace.left.activeTab.toPanelUiState())
    val leftPanel: StateFlow<PanelUiState> = _leftPanel.asStateFlow()

    private val _rightPanel = MutableStateFlow(initialWorkspace.right.activeTab.toPanelUiState())
    val rightPanel: StateFlow<PanelUiState> = _rightPanel.asStateFlow()

    private val _roots = MutableStateFlow<List<StorageRoot>>(emptyList())
    val roots: StateFlow<List<StorageRoot>> = _roots.asStateFlow()

    private val _recentFiles = MutableStateFlow(RecentFilesUiState())
    val recentFiles: StateFlow<RecentFilesUiState> = _recentFiles.asStateFlow()

    private val _fileCategory = MutableStateFlow(FileCategoryUiState())
    val fileCategory: StateFlow<FileCategoryUiState> = _fileCategory.asStateFlow()

    private val _cleanupRequested = MutableStateFlow<CleanupReviewTarget?>(null)
    val cleanupRequested = _cleanupRequested.asStateFlow()

    private val _deviceCleanup = MutableStateFlow(DeviceCleanupUiState())
    private var deviceCleanupJob: Job? = null
    val deviceCleanup: StateFlow<DeviceCleanupUiState> = _deviceCleanup.asStateFlow()

    private val _clipboard = MutableStateFlow<ClipboardState?>(null)
    val clipboard: StateFlow<ClipboardState?> = _clipboard.asStateFlow()

    private val _remoteClipboard = MutableStateFlow<RemoteClipboardState?>(null)
    val remoteClipboard: StateFlow<RemoteClipboardState?> = _remoteClipboard.asStateFlow()

    private val _afClipboard = MutableStateFlow<AfClipboardState?>(null)
    val afClipboard: StateFlow<AfClipboardState?> = _afClipboard.asStateFlow()

    private val _transferPreferences = MutableStateFlow(graph.uiPreferences.loadTransferPreferences())
    val transferPreferences = _transferPreferences.asStateFlow()

    fun saveTransferOptions(moving: Boolean, options: com.affilemanager.app.data.TransferOptions): Boolean {
        val next = _transferPreferences.value.withOptions(moving, options)
        return runCatching { graph.uiPreferences.saveTransferPreferences(next) }
            .onSuccess { _transferPreferences.value = next }
            .onFailure { message("Nustatymų įrašyti nepavyko", true) }
            .isSuccess
    }

    fun pasteUsingSavedOptions(panel: PanelId): Boolean {
        val shared = _afClipboard.value
        if (shared?.sources?.any { it.location.kind == AfLocationKind.DOCUMENT } == true) {
            val options = _transferPreferences.value.optionsFor(shared.moveAfterVerifiedCopies)
            if (options.askBeforeTransfer) return false
            pasteDocumentClipboardToLocal(panel, options)
            return true
        }
        val clipboard = _clipboard.value ?: return false
        if (clipboard.source != ClipboardSource.LOCAL || _remoteClipboard.value != null) return false
        val options = _transferPreferences.value.optionsFor(clipboard.mode == ClipboardMode.MOVE)
        if (options.askBeforeTransfer) return false
        paste(panel, options.conflictPolicy, options.verification, options.failurePolicy)
        return true
    }

    val afWorkflowSnapshot: StateFlow<AfWorkflowSnapshot> = graph.workflows.snapshot
    private val _afWorkflowUi = MutableStateFlow(AfWorkflowUiState())
    val afWorkflowUi: StateFlow<AfWorkflowUiState> = _afWorkflowUi.asStateFlow()

    private val _searchState = MutableStateFlow(SearchUiState())
    val searchState: StateFlow<SearchUiState> = _searchState.asStateFlow()

    private val _searchDraftPreferences = MutableStateFlow(graph.uiPreferences.loadSearchDraft())
    val searchDraftPreferences: StateFlow<SearchDraftPreferences> = _searchDraftPreferences.asStateFlow()

    private val _shareScreenPreferences = MutableStateFlow(
        graph.uiPreferences.loadShare(initialPrimaryPath, defaultReceiverName).also {
            graph.uiPreferences.outgoingPhoto = it.publicPhoto
        },
    )
    val shareScreenPreferences: StateFlow<ShareScreenPreferences> = _shareScreenPreferences.asStateFlow()

    private val _featureVisibility = MutableStateFlow(graph.uiPreferences.loadFeatureVisibility())
    val featureVisibility = _featureVisibility.asStateFlow()

    fun setFeatureVisible(feature: com.affilemanager.app.data.OptionalFeature, visible: Boolean) {
        saveFeatureVisibility(_featureVisibility.value.withVisibility(feature, visible))
    }

    fun resetFeatureVisibility() = saveFeatureVisibility(com.affilemanager.app.data.FeatureVisibility())

    private fun saveFeatureVisibility(value: com.affilemanager.app.data.FeatureVisibility) {
        // One small synchronous commit keeps rapid toggles ordered and never reports an unsaved choice.
        runCatching { graph.uiPreferences.saveFeatureVisibility(value) }
            .onSuccess { _featureVisibility.value = value }
            .onFailure { message("Nustatymų įrašyti nepavyko") }
    }

    private val _analysisState = MutableStateFlow(AnalysisUiState())
    val analysisState: StateFlow<AnalysisUiState> = _analysisState.asStateFlow()

    val advancedAccess: StateFlow<AdvancedAccessState> = graph.advancedAccess.state

    private val _advancedBrowser = MutableStateFlow(AdvancedBrowserUiState())
    val advancedBrowser: StateFlow<AdvancedBrowserUiState> = _advancedBrowser.asStateFlow()

    private val _panelComparison = MutableStateFlow(PanelComparisonUiState())
    val panelComparison: StateFlow<PanelComparisonUiState> = _panelComparison.asStateFlow()

    private val _batchRename = MutableStateFlow(BatchRenameUiState())
    val batchRename: StateFlow<BatchRenameUiState> = _batchRename.asStateFlow()

    private val _renameUndo = MutableStateFlow<BatchRenameUndo?>(null)
    val renameUndo: StateFlow<BatchRenameUndo?> = _renameUndo.asStateFlow()

    private val _networkState = MutableStateFlow(NetworkUiState())
    val networkState: StateFlow<NetworkUiState> = _networkState.asStateFlow()

    private val _nextcloudLogin = MutableStateFlow(NextcloudLoginUiState())
    val nextcloudLogin: StateFlow<NextcloudLoginUiState> = _nextcloudLogin.asStateFlow()

    private val _trashItems = MutableStateFlow<List<TrashItem>>(emptyList())
    val trashItems: StateFlow<List<TrashItem>> = _trashItems.asStateFlow()

    private val _trashBrowser = MutableStateFlow(TrashBrowserUiState())
    val trashBrowser: StateFlow<TrashBrowserUiState> = _trashBrowser.asStateFlow()

    private val _safLocations = MutableStateFlow<List<SafLocation>>(emptyList())
    val safLocations: StateFlow<List<SafLocation>> = _safLocations.asStateFlow()

    private val _safBrowser = MutableStateFlow(SafBrowserUiState())
    val safBrowser: StateFlow<SafBrowserUiState> = _safBrowser.asStateFlow()

    private val _incomingShare = MutableStateFlow<IncomingShareUiState?>(null)
    val incomingShare: StateFlow<IncomingShareUiState?> = _incomingShare.asStateFlow()

    private val _favorites = MutableStateFlow<List<String>>(emptyList())
    val favorites: StateFlow<List<String>> = _favorites.asStateFlow()

    private val _recents = MutableStateFlow<List<RecentItem>>(emptyList())
    val recents: StateFlow<List<RecentItem>> = _recents.asStateFlow()

    private val _savedSearches = MutableStateFlow<List<SavedSearch>>(emptyList())
    val savedSearches: StateFlow<List<SavedSearch>> = _savedSearches.asStateFlow()

    private val _tagSnapshot = MutableStateFlow(FileTagSnapshot())
    val tagSnapshot: StateFlow<FileTagSnapshot> = _tagSnapshot.asStateFlow()

    private val _syncState = MutableStateFlow(SyncUiState())
    val syncState: StateFlow<SyncUiState> = _syncState.asStateFlow()

    private val _syncSchedules = MutableStateFlow<List<SyncSchedule>>(emptyList())
    val syncSchedules: StateFlow<List<SyncSchedule>> = _syncSchedules.asStateFlow()

    val appLockEnabled = graph.appLock.enabled

    private val _preview = MutableStateFlow<PreviewTarget?>(null)
    val preview: StateFlow<PreviewTarget?> = _preview.asStateFlow()

    private val _fileEditState = MutableStateFlow(FileEditUiState())
    val fileEditState: StateFlow<FileEditUiState> = _fileEditState.asStateFlow()

    private val _signatureLibrary = MutableStateFlow(SignatureLibraryUiState())
    val signatureLibrary: StateFlow<SignatureLibraryUiState> = _signatureLibrary.asStateFlow()

    val terminalState: StateFlow<TerminalUiState> = graph.terminalSessions.state

    val operations = graph.operationManager.operations
    val operationResults = graph.operationManager.resultNotifications
    fun dismissOperationResult(id: String) = graph.operationManager.dismissResult(id)

    private val _messages = MutableSharedFlow<UiMessage>(extraBufferCapacity = 16)
    val messages: SharedFlow<UiMessage> = _messages.asSharedFlow()

    private val remoteTabs = RemoteBrowserTabs()
    private val retiringRemoteConnections = mutableSetOf<RemoteBrowserConnection>()
    private val remoteMutations = mutableSetOf<RemoteBrowserConnection>()
    @Volatile private var activeRemoteConnection: RemoteBrowserConnection? = null
    private val remoteClient: RemoteClient? get() = activeRemoteConnection?.client
    private var remoteConnectJob: Job? = null
    private var syncPreviewJob: Job? = null
    private var syncPreviewRequestId = 0L
    private var searchJob: Job? = null
    private var analysisJob: Job? = null
    private var analysisRequestId = 0L
    private var similarImagesJob: Job? = null
    private var advancedBrowserJob: Job? = null
    private var advancedFileOpenRequestId = 0L
    private var advancedFileOpenJob: Job? = null
    private var recentFilesJob: Job? = null
    private var fileCategoryJob: Job? = null
    private var categoryFolderReturnState: FileCategoryUiState? = null
    private var safBrowserJob: Job? = null
    private var batchRenamePreviewJob: Job? = null
    private var remoteFileOpenJob: Job? = null
    private var remoteFileOpenRequestId = 0L
    private var fileEditJob: Job? = null
    private var fileEditRequestId = 0L
    private var signatureLibraryJob: Job? = null
    private var leftPanelRefreshJob: Job? = null
    private var rightPanelRefreshJob: Job? = null
    private val handledOperations = ArrayDeque<String>()
    private val workspaceSaveRequests = Channel<WorkspaceSession>(Channel.CONFLATED)
    private val sharePreferenceSaveRequests = Channel<ShareScreenPreferences>(Channel.CONFLATED)
    private val searchDraftSaveRequests = Channel<SearchDraftPreferences>(Channel.CONFLATED)

    init {
        viewModelScope.launch {
            com.affilemanager.app.transfer.NearbyGroupController.state
                .map { it.memberNotice to it.error }.distinctUntilChanged().collect { (notice, error) ->
                    if (error != null) message(error, true)
                    else if (notice != null) message(notice)
                }
        }
        viewModelScope.launch {
            graph.terminalSessions.notices.collectLatest { message(it, true) }
        }
        graph.applicationScope.launch {
            for (session in workspaceSaveRequests) {
                runCatching { graph.workspaceSession.save(session) }
                    .onFailure { message(it.message ?: "Darbo sesijos išsaugoti nepavyko", true) }
            }
        }
        graph.applicationScope.launch {
            for (settings in sharePreferenceSaveRequests) {
                runCatching { graph.uiPreferences.saveShare(settings, initialPrimaryPath, defaultReceiverName) }
                    .onFailure { message(it.message ?: "Nustatymų įrašyti nepavyko", true) }
            }
        }
        graph.applicationScope.launch {
            for (settings in searchDraftSaveRequests) {
                runCatching { graph.uiPreferences.saveSearchDraft(settings) }
                    .onFailure { message(it.message ?: "Nustatymų įrašyti nepavyko", true) }
            }
        }
        refreshPermissionDependentState()
        refreshProfiles()
        refreshTrash()
        refreshSafLocations()
        refreshNavigationState()
        refreshRecentFiles()
        refreshTags()
        refreshSyncSchedules()
        viewModelScope.launch {
            operations.collectLatest { snapshots ->
                snapshots.filter {
                    it.status in setOf(OperationStatus.SUCCEEDED, OperationStatus.COMPLETED_WITH_ERRORS, OperationStatus.FAILED, OperationStatus.CANCELLED) && it.id !in handledOperations
                }.forEach { snapshot ->
                    handledOperations.add(snapshot.id)
                    while (handledOperations.size > 128) handledOperations.removeFirst()
                    refreshPanel(PanelId.LEFT)
                    refreshPanel(PanelId.RIGHT)
                    refreshTrash()
                    refreshRecentFiles()
                    if (_safBrowser.value.location != null) refreshSafBrowser()
                }
            }
        }
    }

    fun openSharingFromWidget(phone: Boolean) {
        setSection(AppSection.SHARE)
        _sharingWidgetTarget.value = SharingWidgetTarget(phone, android.os.SystemClock.elapsedRealtimeNanos())
    }

    fun setSection(section: AppSection) {
        if (section != AppSection.SHARE) _sharingWidgetTarget.value = null
        val previousSection = _section.value
        val filesDestinationReselected = SectionNavigationRules.shouldShowFilesHome(previousSection, section)
        if (filesDestinationReselected && _fileCategory.value.open) closeFileCategory()
        _section.value = section
        if (section == AppSection.FILES) {
            if (filesDestinationReselected) {
                _homeToolPage.value = null
                _filesHomeVisible.value = true
            }
            refreshRecentFiles()
        } else {
            _homeToolPage.value = null
        }
        if (section == AppSection.TOOLS) {
            graph.advancedAccess.refreshCapabilities()
            refreshTrash()
            refreshSafLocations()
            refreshSyncSchedules()
        }
    }

    fun updateShareScreenPreferences(transform: (ShareScreenPreferences) -> ShareScreenPreferences) {
        val before = _shareScreenPreferences.value
        val proposed = transform(before)
        val updated = if (proposed.receiverAvatarUri != before.receiverAvatarUri) proposed.copy(publicPhoto = null) else proposed
        if (updated == before) return
        graph.uiPreferences.outgoingPhoto = updated.publicPhoto
        _shareScreenPreferences.value = updated
        sharePreferenceSaveRequests.trySend(updated)
    }

    private val _nearbyReceiveFolderError = MutableStateFlow<String?>(null)
    val nearbyReceiveFolderError = _nearbyReceiveFolderError.asStateFlow()
    private val _nearbyReceiveFolderChanging = MutableStateFlow(false)
    val nearbyReceiveFolderChanging = _nearbyReceiveFolderChanging.asStateFlow()
    private var nearbyReceiveFolderJob: Job? = null

    fun changeNearbyReceiveDirectory(path: String, grant: Uri? = null) = changeNearbyReceiveTarget(path, grant, null)

    fun changeNearbyReceiveTypeDirectory(kind: EntryKind, path: String, grant: Uri? = null) {
        require(kind in com.affilemanager.app.transfer.NearbyReceiveConfiguration.TYPES)
        changeNearbyReceiveTarget(path, grant, kind)
    }

    suspend fun nearbyReceivePathLabel(path: String): String = withContext(Dispatchers.IO) {
        if (path.startsWith("content://")) graph.nearbySourceReader.node(path).entry.name else path
    }

    private fun changeNearbyReceiveTarget(path: String, grant: Uri?, kind: EntryKind?) {
        nearbyReceiveFolderJob?.cancel()
        nearbyReceiveFolderJob = viewModelScope.launch {
            _nearbyReceiveFolderError.value = null
            _nearbyReceiveFolderChanging.value = true
            val before = shareScreenPreferences.value
            var priorRead = false
            var priorWrite = false
            var saved = false
            val resolver = getApplication<Application>().contentResolver
            try {
                if (kind != null) require(com.affilemanager.app.transfer.LanTransferController.state.value.status !in setOf(
                    com.affilemanager.app.transfer.LanTransferStatus.STARTING, com.affilemanager.app.transfer.LanTransferStatus.RUNNING)) {
                    "Gavimo nustatymai pasikeitė"
                }
                val updated = if (kind == null) before.withNearbyReceivePath(path)
                    else before.copy(nearbyTypePaths = before.nearbyTypePaths + (kind to path))
                val commit = withContext(Dispatchers.IO) {
                    grant?.let { uri ->
                        resolver.persistedUriPermissions.firstOrNull { it.uri == uri }?.let {
                            priorRead = it.isReadPermission; priorWrite = it.isWritePermission
                        }
                        resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
                    }
                    val config = com.affilemanager.app.transfer.NearbyReceiveConfiguration.from(updated,
                        graph.localFiles.roots().map { it.path })
                    com.affilemanager.app.transfer.LanTransferController.prepareReceivePathChange(getApplication(), updated.nearbyReceivePath, config)
                }
                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                val actual = shareScreenPreferences.value
                require(before.nearbyTypePaths == actual.nearbyTypePaths && before.nearbyReceivePath == actual.nearbyReceivePath &&
                    before.nearbyConcurrentUploads == actual.nearbyConcurrentUploads) { "Gavimo nustatymai pasikeitė" }
                // Neither operation suspends: the active receiver and visible preference change together.
                commit()
                updateShareScreenPreferences { if (kind == null) it.withNearbyReceivePath(path)
                    else it.copy(nearbyTypePaths = it.nearbyTypePaths + (kind to path)) }
                saved = true
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (failure: Exception) { _nearbyReceiveFolderError.value = failure.message ?: "Gavimo katalogas nepasiekiamas" }
            finally {
                if (!saved && grant != null) withContext(kotlinx.coroutines.NonCancellable + Dispatchers.IO) {
                    resolver.persistedUriPermissions.firstOrNull { it.uri == grant }?.let { actual ->
                        val flags = (if (!priorRead && actual.isReadPermission) Intent.FLAG_GRANT_READ_URI_PERMISSION else 0) or
                            (if (!priorWrite && actual.isWritePermission) Intent.FLAG_GRANT_WRITE_URI_PERMISSION else 0)
                        if (flags != 0) runCatching { resolver.releasePersistableUriPermission(grant, flags) }
                    }
                }
                _nearbyReceiveFolderChanging.value = false
            }
        }
    }

    suspend fun listNearbyReceivePickerDirectory(path: String): Result<List<FileEntry>> = withContext(Dispatchers.IO) {
        runCatching {
            val roots = graph.localFiles.roots()
            if (path.isNotEmpty() && !path.startsWith("content://")) require(roots.any {
                FileSystemRules.isContained(File(it.path), File(path))
            }) { "Gavimo katalogas nepasiekiamas" }
            graph.nearbySourceReader.list(path, hidden = false).getOrThrow().filter { entry ->
                entry.isDirectory && if (entry.absolutePath.startsWith("content://")) entry.isWritable
                    else roots.any { FileSystemRules.isContained(File(it.path), File(entry.absolutePath)) }
            }
        }
    }

    fun nearbyReceivePickerParent(path: String): String? =
        if (_roots.value.any { it.path == path }) "" else graph.nearbySourceReader.parent(path)

    fun updateSearchDraftPreferences(settings: SearchDraftPreferences) {
        if (settings == _searchDraftPreferences.value) return
        _searchDraftPreferences.value = settings
        searchDraftSaveRequests.trySend(settings)
    }

    fun setAdvancedAccessMode(mode: AdvancedAccessMode) {
        graph.advancedAccess.setMode(mode)
        if (mode == AdvancedAccessMode.OFF) closeAdvancedBrowser()
    }

    fun requestShizukuAccess() = graph.advancedAccess.requestShizukuAccess()

    fun requestRootAccess() = graph.advancedAccess.requestRootAccess()

    fun refreshAdvancedAccess() = graph.advancedAccess.refreshCapabilities()

    fun openRootFromHome(panel: PanelId = _activePanel.value) {
        val rootBackend = graph.advancedAccess.state.value.activeBackend in setOf(
            AdvancedAccessBackend.ROOT,
            AdvancedAccessBackend.SHIZUKU_ROOT,
        )
        if (rootBackend) {
            openAdvancedBrowser("/")
        } else {
            openLocalDirectoryFromHome(panel, "/")
        }
    }

    fun showFilesHome() {
        if (_fileCategory.value.open) closeFileCategory()
        _section.value = AppSection.FILES
        _homeToolPage.value = null
        _filesHomeVisible.value = true
        refreshRecentFiles()
    }

    fun openHomeToolPage(page: HomeToolPage) {
        if (_fileCategory.value.open) closeFileCategory()
        _section.value = AppSection.FILES
        _filesHomeVisible.value = true
        _homeToolPage.value = page
    }

    fun closeHomeToolPage() {
        _homeToolPage.value = null
    }

    fun openAdvancedBrowser(preferredPath: String? = null) {
        advancedBrowserJob?.cancel()
        val displayDefaults = runCatching { graph.navigation.directoryDisplayDefaults() }.getOrNull()
        val rootBackend = graph.advancedAccess.state.value.activeBackend in setOf(
            AdvancedAccessBackend.ROOT,
            AdvancedAccessBackend.SHIZUKU_ROOT,
        )
        val title = if (preferredPath == "/" || (preferredPath == null && rootBackend)) "Root" else "Apsaugoti Android failai"
        _advancedBrowser.value = AdvancedBrowserUiState(
            open = true,
            title = title,
            loading = true,
            sortMode = displayDefaults?.sortMode ?: SortMode.NAME,
            sortDirection = displayDefaults?.sortDirection ?: SortDirection.ASCENDING,
        )
        advancedBrowserJob = viewModelScope.launch {
            try {
                if (!rootBackend) {
                    val accessible = graph.privilegedFiles.probeAndroidData().getOrThrow()
                    require(accessible) { "Android/data šiuo privilegijuotu režimu nepasiekiamas" }
                }
                val roots = graph.privilegedFiles.availableRoots().getOrThrow()
                val target = preferredPath ?: roots.firstOrNull()?.path
                    ?: throw IllegalStateException("Privilegijuoti aplankai nepasiekiami")
                loadAdvancedDirectory(target, pushHistory = false, resetScroll = true)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                _advancedBrowser.update { it.copy(loading = false, error = error.message ?: "Privilegijuotos vietos atidaryti nepavyko") }
            } finally {
                advancedBrowserJob = null
            }
        }
    }

    fun closeAdvancedBrowser() {
        advancedBrowserJob?.cancel()
        advancedBrowserJob = null
        _advancedBrowser.value = AdvancedBrowserUiState()
    }

    fun navigateAdvanced(path: String) {
        advancedBrowserJob?.cancel()
        advancedBrowserJob = viewModelScope.launch {
            try {
                loadAdvancedDirectory(path, pushHistory = true, resetScroll = true)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                _advancedBrowser.update { it.copy(loading = false, error = error.message ?: "Aplanko atidaryti nepavyko") }
            } finally {
                advancedBrowserJob = null
            }
        }
    }

    fun navigateAdvancedBack(): Boolean {
        val state = _advancedBrowser.value
        val decision = AdvancedBrowserBackRules.decide(
            currentPath = state.path,
            backHistory = state.backHistory,
            allowedRoots = graph.privilegedFiles.roots.map { it.path },
        )
        val target = decision.targetPath
        if (target == null) {
            closeAdvancedBrowser()
            return false
        }
        advancedBrowserJob?.cancel()
        advancedBrowserJob = viewModelScope.launch {
            _advancedBrowser.update {
                it.copy(
                    backHistory = if (decision.consumeHistory) it.backHistory.dropLast(1) else it.backHistory,
                    loading = true,
                    selectedPaths = emptySet(),
                    error = null,
                )
            }
            runCatching { loadAdvancedDirectory(target, pushHistory = false, resetScroll = false) }
                .onFailure { error -> _advancedBrowser.update { it.copy(loading = false, error = error.message ?: "Aplanko atidaryti nepavyko") } }
            advancedBrowserJob = null
        }
        return true
    }

    fun canNavigateAdvancedUp(): Boolean = graph.privilegedFiles.roots
        .map { it.path }
        .let { roots -> runCatching { PrivilegedPathRules.parent(_advancedBrowser.value.path, roots) }.getOrNull() != null }

    fun navigateAdvancedUp(): Boolean {
        val roots = graph.privilegedFiles.roots.map { it.path }
        val parent = runCatching { PrivilegedPathRules.parent(_advancedBrowser.value.path, roots) }.getOrNull()
            ?: return false
        navigateAdvanced(parent)
        return true
    }

    fun refreshAdvancedBrowser() = refreshAdvancedBrowser(null)

    private fun refreshAdvancedBrowser(localWritePath: String?) {
        val state = _advancedBrowser.value
        if (!state.open || state.path.isBlank()) return
        advancedBrowserJob?.cancel()
        advancedBrowserJob = viewModelScope.launch {
            _advancedBrowser.update { it.copy(loading = true, error = null) }
            graph.privilegedFiles.list(state.path, state.includeHidden, state.sortMode, state.sortDirection,
                localWritePath = localWritePath?.takeIf { File(it).parent == state.path }).fold(
                onSuccess = { entries -> _advancedBrowser.update { it.copy(entries = entries, selectedPaths = it.selectedPaths.intersect(entries.map(FileEntry::absolutePath).toSet()), loading = false) } },
                onFailure = { error -> _advancedBrowser.update { it.copy(loading = false, error = error.message ?: "Aplanko atnaujinti nepavyko") } },
            )
            advancedBrowserJob = null
        }
    }

    fun toggleAdvancedHidden() {
        _advancedBrowser.update { it.copy(includeHidden = !it.includeHidden, selectedPaths = emptySet()) }
        refreshAdvancedBrowser()
    }

    fun toggleAdvancedLayout() {
        val state = _advancedBrowser.value
        setAdvancedDisplaySettings(
            DirectoryDisplaySettings(
                layoutMode = if (state.grid) DirectoryLayoutMode.LIST else DirectoryLayoutMode.GRID,
                iconScalePercent = state.iconScalePercent,
                spacingScalePercent = state.spacingScalePercent,
                gridColumns = state.gridColumns,
                gridColumnsLandscape = state.gridColumnsLandscape,
                gridStyle = state.gridStyle,
                showThumbnails = false,
            ),
        )
    }

    fun advancedScrollPosition(path: String, grid: Boolean): FileScrollPosition =
        fileScrollPositions.read(FileScrollKey(ADVANCED_STORAGE_SCROLL_OWNER, path, grid))

    fun saveAdvancedScrollPosition(
        path: String,
        grid: Boolean,
        firstVisibleItemIndex: Int,
        firstVisibleItemScrollOffset: Int,
    ) {
        fileScrollPositions.write(
            FileScrollKey(ADVANCED_STORAGE_SCROLL_OWNER, path, grid),
            firstVisibleItemIndex,
            firstVisibleItemScrollOffset,
        )
    }

    fun setAdvancedDisplaySettings(settings: DirectoryDisplaySettings) {
        val state = _advancedBrowser.value
        if (state.path.isBlank()) return
        val normalized = settings.copy(showThumbnails = false)
        runCatching { graph.navigation.setDirectoryDisplaySettings("privileged:${state.path}", normalized) }
            .onSuccess {
                _advancedBrowser.update { current ->
                    current.copy(
                        grid = normalized.layoutMode == DirectoryLayoutMode.GRID,
                        iconScalePercent = normalized.iconScalePercent,
                        spacingScalePercent = normalized.spacingScalePercent,
                        gridColumns = normalized.gridColumns,
                        gridColumnsLandscape = normalized.gridColumnsLandscape,
                        gridStyle = normalized.gridStyle,
                    )
                }
            }
            .onFailure { message(it.message ?: "Rodinio nustatymo išsaugoti nepavyko", true) }
    }

    fun setAdvancedSort(mode: SortMode, direction: SortDirection) {
        _advancedBrowser.update { it.copy(sortMode = mode, sortDirection = direction, selectedPaths = emptySet()) }
        refreshAdvancedBrowser()
    }

    fun toggleAdvancedSelection(path: String) {
        _advancedBrowser.update { state ->
            val selection = state.selectedPaths.toMutableSet()
            if (!selection.add(path)) selection.remove(path)
            state.copy(selectedPaths = selection)
        }
    }

    fun clearAdvancedSelection() {
        _advancedBrowser.update { it.copy(selectedPaths = emptySet()) }
    }

    fun toggleSelectAllAdvanced() {
        _advancedBrowser.update { state ->
            val all = state.entries.take(PrivilegedPathRules.MAX_SELECTED_ROOTS).map(FileEntry::absolutePath).toSet()
            state.copy(selectedPaths = if (all.isNotEmpty() && state.selectedPaths.containsAll(all)) emptySet() else all)
        }
    }

    fun copyAdvancedSelection(move: Boolean, append: Boolean = false) {
        val selected = _advancedBrowser.value.entries.asSequence()
            .map(FileEntry::absolutePath)
            .filter { it in _advancedBrowser.value.selectedPaths }
            .toList()
        if (selected.isEmpty()) return
        val existing = if (append) {
            val current = _clipboard.value
            if (current == null || current.source != ClipboardSource.PRIVILEGED || current.mode != ClipboardMode.COPY) {
                message("Nėra privilegijuoto kopijavimo rinkinio, kurį būtų galima papildyti", true)
                return
            }
            current.paths
        } else emptyList()
        val merged = ClipboardMergeRules.merge(
            existing = existing,
            additional = selected,
            maximum = PrivilegedPathRules.MAX_SELECTED_ROOTS,
            key = PrivilegedPathRules::normalizeAbsolute,
        )
        _clipboard.value = ClipboardState(
            paths = merged.items,
            mode = if (move) ClipboardMode.MOVE else ClipboardMode.COPY,
            source = ClipboardSource.PRIVILEGED,
        )
        _afClipboard.value = null
        _remoteClipboard.value = null
        clearAdvancedSelection()
        message(
            if (append) "Į privilegijuotą iškarpinę įtraukta: ${merged.addedCount} · iš viso: ${merged.items.size}"
            else if (move) "Paruošta perkelti: ${merged.items.size}"
            else "Nukopijuota į iškarpinę: ${merged.items.size}",
        )
    }

    fun pasteIntoAdvanced(conflictPolicy: ConflictPolicy = ConflictPolicy.KEEP_BOTH) {
        val clipboard = _clipboard.value ?: return
        val destination = _advancedBrowser.value.path
        if (destination.isBlank()) return
        val moving = clipboard.mode == ClipboardMode.MOVE
        graph.operationManager.submit("Kopijuojama į apsaugotą Android vietą") {
            val result = when (clipboard.source) {
                ClipboardSource.LOCAL -> graph.privilegedFiles.copyFromLocal(clipboard.paths, destination, moving, conflictPolicy, this)
                ClipboardSource.PRIVILEGED -> graph.privilegedFiles.copyWithin(clipboard.paths, destination, moving, conflictPolicy, this)
            }
            note("Nukopijuota: ${result.copiedRoots} · praleista: ${result.skippedRoots}")
            if (moving && result.skippedRoots == 0) _clipboard.value = null
            refreshAdvancedBrowser()
            if (clipboard.source == ClipboardSource.LOCAL && moving) {
                refreshPanel(PanelId.LEFT)
                refreshPanel(PanelId.RIGHT)
            }
        }.onFailure { message(it.message ?: "Įklijavimo pradėti nepavyko", true) }
    }

    fun createAdvancedDirectory(name: String) {
        val path = _advancedBrowser.value.path
        viewModelScope.launch {
            graph.privilegedFiles.createDirectory(path, name).fold(
                onSuccess = { refreshAdvancedBrowser() },
                onFailure = { message(it.message ?: "Aplanko sukurti nepavyko", true) },
            )
        }
    }

    fun createAdvancedFile(name: String) {
        val path = _advancedBrowser.value.path
        viewModelScope.launch {
            graph.privilegedFiles.createFile(path, name).fold(
                onSuccess = { refreshAdvancedBrowser() },
                onFailure = { message(it.message ?: "Failo sukurti nepavyko", true) },
            )
        }
    }

    fun renameAdvanced(path: String, name: String) {
        viewModelScope.launch {
            graph.privilegedFiles.rename(path, name).fold(
                onSuccess = { clearAdvancedSelection(); refreshAdvancedBrowser() },
                onFailure = { message(it.message ?: "Pervadinti nepavyko", true) },
            )
        }
    }

    fun deleteAdvancedSelectionPermanently() {
        val selected = _advancedBrowser.value.selectedPaths.toList()
        if (selected.isEmpty()) return
        graph.operationManager.submit("Šalinami pasirinkti apsaugoti failai") {
            graph.privilegedFiles.deletePermanently(selected, this)
            clearAdvancedSelection()
            refreshAdvancedBrowser()
        }.onFailure { message(it.message ?: "Trynimo pradėti nepavyko", true) }
    }

    fun openAdvancedEntry(entry: FileEntry) {
        if (entry.isDirectory) {
            navigateAdvanced(entry.absolutePath)
            return
        }
        advancedFileOpenJob?.cancel()
        val requestId = ++advancedFileOpenRequestId
        advancedFileOpenJob = viewModelScope.launch {
            try {
                val readableLocalFile = withContext(Dispatchers.IO) {
                    AdvancedPreviewRouting.directlyReadableFile(entry, ::canExposeLocalPreview)
                }
                if (readableLocalFile != null) {
                    open(graph.localFiles.toEntry(readableLocalFile), null, advancedOrigin = true)
                } else {
                    graph.privilegedFiles.stageForPreview(entry).fold(
                        onSuccess = { cached ->
                            val privilegedOrigin = runCatching {
                                com.affilemanager.app.advanced.PrivilegedPathRules.requireWithinAllowed(
                                    entry.absolutePath, graph.privilegedFiles.roots.map { it.path }, allowRoot = false,
                                )
                            }.isSuccess
                            _preview.value = PreviewTarget.PrivilegedFile(entry, cached, localOrigin = !privilegedOrigin)
                        },
                        onFailure = { message(it.message ?: "Failo atidaryti nepavyko", true) },
                    )
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                message(error.message ?: "Failo atidaryti nepavyko", true)
            } finally {
                if (advancedFileOpenRequestId == requestId) advancedFileOpenJob = null
            }
        }
    }

    private suspend fun loadAdvancedDirectory(path: String, pushHistory: Boolean, resetScroll: Boolean) {
        val before = _advancedBrowser.value
        if (resetScroll && before.path != path) fileScrollPositions.reset(ADVANCED_STORAGE_SCROLL_OWNER, path)
        val display = runCatching { graph.navigation.directoryDisplaySettings("privileged:$path") }.getOrNull()
            ?: DirectoryDisplaySettings()
        _advancedBrowser.update { it.copy(loading = true, error = null, selectedPaths = emptySet()) }
        val entries = graph.privilegedFiles.list(path, before.includeHidden, before.sortMode, before.sortDirection).getOrThrow()
        _advancedBrowser.update { state ->
            val history = if (pushHistory && before.path.isNotBlank() && before.path != path) {
                (before.backHistory + before.path).takeLast(128)
            } else before.backHistory
            state.copy(
                path = path,
                entries = entries,
                backHistory = history,
                grid = display.layoutMode == DirectoryLayoutMode.GRID,
                iconScalePercent = display.iconScalePercent,
                spacingScalePercent = display.spacingScalePercent,
                gridColumns = display.gridColumns,
                gridColumnsLandscape = display.gridColumnsLandscape,
                gridStyle = display.gridStyle,
                loading = false,
                error = null,
            )
        }
    }

    fun setThemeMode(mode: AppThemeMode) {
        runCatching { graph.appearance.setThemeMode(mode) }
            .onFailure { message(it.message ?: "Išvaizdos nustatymo išsaugoti nepavyko", true) }
    }

    fun setAutomaticDualPane(enabled: Boolean) {
        runCatching { graph.appearance.setAutomaticDualPane(enabled) }
            .onFailure { message(it.message ?: "Išvaizdos nustatymo išsaugoti nepavyko", true) }
    }

    fun setShowFileLocationsHeader(visible: Boolean) {
        runCatching { graph.appearance.setShowFileLocationsHeader(visible) }
            .onFailure { message(it.message ?: "Išvaizdos nustatymo išsaugoti nepavyko", true) }
    }

    fun setBrowserBarsAtBottom(atBottom: Boolean) {
        runCatching { graph.appearance.setBrowserBarsAtBottom(atBottom) }
            .onFailure { message(it.message ?: "Išvaizdos nustatymo išsaugoti nepavyko", true) }
    }

    fun setColorPalette(palette: AppColorPalette) {
        runCatching { graph.appearance.setColorPalette(palette) }
            .onFailure { message(it.message ?: "Išvaizdos nustatymo išsaugoti nepavyko", true) }
    }

    fun setAmoledBlack(enabled: Boolean) {
        runCatching { graph.appearance.setAmoledBlack(enabled) }
            .onFailure { message(it.message ?: "Išvaizdos nustatymo išsaugoti nepavyko", true) }
    }

    fun setInterfaceScalePercent(percent: Int) {
        runCatching { graph.appearance.setInterfaceScalePercent(percent) }
            .onFailure { message(it.message ?: "Išvaizdos nustatymo išsaugoti nepavyko", true) }
    }

    fun activatePanel(panel: PanelId) {
        _activePanel.value = panel
    }

    fun refreshRecentFiles() {
        recentFilesJob?.cancel()
        recentFilesJob = viewModelScope.launch {
            _recentFiles.update { it.copy(loading = true, error = null) }
            runCatching { graph.recentFiles.snapshot() }
                .onSuccess { snapshot ->
                    _recentFiles.value = RecentFilesUiState(
                        addedItems = snapshot.added,
                        openedItems = snapshot.opened,
                    )
                }
                .onFailure { error ->
                    if (error is CancellationException) throw error
                    _recentFiles.value = RecentFilesUiState(error = error.message ?: "Naujausių failų įkelti nepavyko")
                }
        }
    }

    private fun homeDisplayIdentity(area: HomeDisplayArea): String =
        "virtual:files-home:${area.name.lowercase()}"

    private fun initialHomeDisplaySettings(area: HomeDisplayArea): DirectoryDisplaySettings {
        val saved = runCatching {
            graph.navigation.directoryDisplaySettingsOverride(homeDisplayIdentity(area))
                ?: graph.navigation.directoryDisplaySettingsOverride(legacyFilesHomeDisplayIdentity)
                ?: graph.navigation.directoryDisplayDefaults()?.settings
        }.getOrNull()
        return normalizeHomeDisplaySettings(area, saved ?: DirectoryDisplaySettings(gridColumns = 2))
    }

    private fun normalizeHomeDisplaySettings(
        area: HomeDisplayArea,
        settings: DirectoryDisplaySettings,
    ): DirectoryDisplaySettings = settings.copy(
        showThumbnails = false,
        gridColumns = settings.gridColumns.coerceIn(
            1,
            if (area == HomeDisplayArea.STORAGE) 3 else DirectoryDisplayRules.MAX_GRID_COLUMNS,
        ),
        gridColumnsLandscape = settings.gridColumnsLandscape?.coerceIn(1,
            if (area == HomeDisplayArea.STORAGE) 3 else DirectoryDisplayRules.MAX_GRID_COLUMNS),
    )

    private fun homeDisplayFlow(area: HomeDisplayArea): MutableStateFlow<DirectoryDisplaySettings> = when (area) {
        HomeDisplayArea.STORAGE -> _storageHomeDisplaySettings
        HomeDisplayArea.QUICK_LOCATIONS -> _filesHomeDisplaySettings
        HomeDisplayArea.FAVORITES -> _favoritesHomeDisplaySettings
        HomeDisplayArea.TAGS -> _tagsHomeDisplaySettings
    }

    fun toggleFilesHomeLayout() {
        toggleHomeDisplayLayout(HomeDisplayArea.QUICK_LOCATIONS)
    }

    fun toggleHomeDisplayLayout(area: HomeDisplayArea) {
        val current = homeDisplayFlow(area).value
        setHomeDisplaySettings(
            area,
            current.copy(
                layoutMode = if (current.layoutMode == DirectoryLayoutMode.GRID) {
                    DirectoryLayoutMode.LIST
                } else {
                    DirectoryLayoutMode.GRID
                },
                showThumbnails = false,
            ),
        )
    }

    fun setFilesHomeDisplaySettings(settings: DirectoryDisplaySettings) {
        setHomeDisplaySettings(HomeDisplayArea.QUICK_LOCATIONS, settings)
    }

    fun setHomeDisplaySettings(area: HomeDisplayArea, settings: DirectoryDisplaySettings) {
        val homeSettings = normalizeHomeDisplaySettings(area, settings)
        runCatching { graph.navigation.setDirectoryDisplaySettings(homeDisplayIdentity(area), homeSettings) }
            .onSuccess { homeDisplayFlow(area).value = homeSettings }
            .onFailure { message(it.message ?: "Pradžios rodinio nustatymo išsaugoti nepavyko", true) }
    }

    fun applyDirectoryDisplaySettingsToAll(
        settings: DirectoryDisplaySettings,
        requestedSortMode: SortMode?,
        requestedSortDirection: SortDirection,
    ) {
        val normalized = DirectoryDisplaySettings(
            layoutMode = settings.layoutMode,
            iconScalePercent = settings.iconScalePercent,
            spacingScalePercent = settings.spacingScalePercent,
            gridColumns = settings.gridColumns,
            gridColumnsLandscape = settings.gridColumnsLandscape,
            gridStyle = settings.gridStyle,
            showThumbnails = settings.showThumbnails,
        )
        val previousDefaults = runCatching { graph.navigation.directoryDisplayDefaults() }.getOrNull()
        val sortMode = requestedSortMode ?: previousDefaults?.sortMode ?: SortMode.NAME
        val sortDirection = requestedSortMode?.let { requestedSortDirection }
            ?: previousDefaults?.sortDirection
            ?: SortDirection.ASCENDING
        runCatching {
            graph.navigation.setDirectoryDisplayDefaults(
                DirectoryDisplayDefaults(normalized, sortMode, sortDirection),
            )
        }.onSuccess {
            _leftPanel.update { it.withDirectoryDisplaySettings(normalized).copy(sortMode = sortMode, sortDirection = sortDirection) }
            _rightPanel.update { it.withDirectoryDisplaySettings(normalized).copy(sortMode = sortMode, sortDirection = sortDirection) }
            _fileCategory.update {
                it.withFileCategoryDisplaySettings(normalized).copy(sortMode = sortMode, sortDirection = sortDirection)
            }
            _trashBrowser.update {
                it.withTrashDisplaySettings(normalized).copy(sortMode = sortMode, sortDirection = sortDirection)
            }
            _safBrowser.update {
                it.withSafDisplaySettings(normalized).copy(sortMode = sortMode, sortDirection = sortDirection)
            }
            _advancedBrowser.update {
                it.copy(
                    grid = normalized.layoutMode == DirectoryLayoutMode.GRID,
                    iconScalePercent = normalized.iconScalePercent,
                    spacingScalePercent = normalized.spacingScalePercent,
                    gridColumns = normalized.gridColumns,
                    gridColumnsLandscape = normalized.gridColumnsLandscape,
                    gridStyle = normalized.gridStyle,
                    sortMode = sortMode,
                    sortDirection = sortDirection,
                )
            }
            remoteTabs.all().forEach { tab ->
                tab.state = tab.state.withDirectoryDisplaySettings(normalized.copy(showThumbnails = false))
                    .copy(sortMode = sortMode, sortDirection = sortDirection)
            }
            publishRemoteBrowser()
            _leftTabs.update { workspace -> workspace.withGlobalDisplayDefaults(normalized, sortMode, sortDirection) }
            _rightTabs.update { workspace -> workspace.withGlobalDisplayDefaults(normalized, sortMode, sortDirection) }
            persistWorkspace()
            refreshPanel(PanelId.LEFT)
            refreshPanel(PanelId.RIGHT)
            if (_advancedBrowser.value.open) refreshAdvancedBrowser()
            if (_trashBrowser.value.open) refreshTrashBrowser()
            if (_safBrowser.value.location != null) refreshSafBrowser()
            message("Rodinio nustatymai pritaikyti visiems aplankams")
        }.onFailure { error ->
            message(error.message ?: "Bendrų rodinio nustatymų išsaugoti nepavyko", true)
        }
    }

    fun currentDirectoryDisplayDefaults(): DirectoryDisplayDefaults =
        runCatching { graph.navigation.directoryDisplayDefaults() }.getOrNull()
            ?: activePanelState().let { state ->
                DirectoryDisplayDefaults(state.directoryDisplaySettings(), state.sortMode, state.sortDirection)
            }

    fun moveHomeSection(section: HomeSection, offset: Int) {
        updateHomeCustomization { HomeCustomizationRules.moveSection(it, section, offset) }
    }

    fun moveHomeShortcut(id: String, offset: Int) {
        updateHomeCustomization { HomeCustomizationRules.moveShortcut(it, id, offset) }
    }

    fun setHomeShortcutVisible(id: String, visible: Boolean) {
        updateHomeCustomization { HomeCustomizationRules.setShortcutVisible(it, id, visible) }
    }

    fun setHomeShortcutSection(id: String, section: HomeSection) {
        updateHomeCustomization { HomeCustomizationRules.setShortcutSection(it, id, section) }
    }

    fun setHomeSectionVisible(section: HomeSection, visible: Boolean) {
        updateHomeCustomization { HomeCustomizationRules.setSectionVisible(it, section, visible) }
    }

    fun moveHomeTool(id: String, offset: Int) {
        updateHomeCustomization { HomeCustomizationRules.moveTool(it, id, offset) }
    }

    fun setHomeToolVisible(id: String, visible: Boolean) {
        updateHomeCustomization { HomeCustomizationRules.setToolVisible(it, id, visible) }
    }

    suspend fun loadAdvancedSelectionInfo(paths: Collection<String>): Result<FileSelectionSummary> =
        graph.privilegedFiles.selectionInfo(paths)

    fun setCustomColors(colors: com.affilemanager.app.ui.theme.CustomThemeColors): Boolean =
        runCatching { graph.appearance.setCustomColors(colors) }
            .onFailure { message(it.message ?: "Išvaizdos nustatymo išsaugoti nepavyko", true) }.isSuccess

    private var wallpaperJob: kotlinx.coroutines.Job? = null

    fun setWallpaper(uri: Uri?) {
        if (wallpaperJob?.isActive == true) return
        wallpaperJob = viewModelScope.launch(Dispatchers.IO) {
            val context = getApplication<Application>()
            val old = graph.appearance.settings.value.wallpaperRevision
            var revision = 0L
              runCatching {
                  com.affilemanager.app.ui.theme.AppearanceWallpaper.cleanup(context, old)
                  if (uri != null) revision = com.affilemanager.app.ui.theme.AppearanceWallpaper.import(context, uri) { coroutineContext.ensureActive() }
                  coroutineContext.ensureActive()
                  graph.appearance.setWallpaperRevision(revision)
              }.onSuccess {
                  com.affilemanager.app.ui.theme.AppearanceWallpaper.cleanup(context, revision)
              }.onFailure {
                  if (revision != 0L) com.affilemanager.app.ui.theme.AppearanceWallpaper.file(context, revision).delete()
                  if (it is kotlinx.coroutines.CancellationException) throw it
                message(it.message ?: "Išvaizdos nustatymo išsaugoti nepavyko", true)
            }
        }
    }

    fun setCardTransparency(percent: Int) {
        runCatching { graph.appearance.setCardTransparency(percent) }
            .onFailure { message("Išvaizdos nustatymo išsaugoti nepavyko", true) }
    }

    fun setWallpaperShading(percent: Int) {
        runCatching { graph.appearance.setWallpaperShading(percent) }
            .onFailure { message("Išvaizdos nustatymo išsaugoti nepavyko", true) }
    }

    fun setTransparentMenus(enabled: Boolean) {
        runCatching { graph.appearance.setTransparentMenus(enabled) }
            .onFailure { message("Išvaizdos nustatymo išsaugoti nepavyko", true) }
    }

    fun beginIncomingShare(uris: List<Uri>, error: String? = null,
        entry: com.affilemanager.app.transfer.NearbyEntry = com.affilemanager.app.transfer.NearbyEntry.SEND) {
        if (error != null) { message(error, true); return }
        if (entry == com.affilemanager.app.transfer.NearbyEntry.RECEIVE) {
            if (uris.isNotEmpty()) return
            _section.value = AppSection.SHARE
            _incomingShare.value = IncomingShareUiState(System.nanoTime(), emptyList(), entry)
            return
        }
        val accepted = try {
            com.affilemanager.app.core.ExternalShareRules.collect(uris.asSequence(), Uri::toString) {
                it.scheme in setOf("content", "file")
            }
        } catch (failure: IllegalArgumentException) {
            message(failure.message ?: "Failų paruošti nepavyko", true)
            return
        }
        if (accepted.isEmpty()) return
        _section.value = AppSection.SHARE
        _incomingShare.value = IncomingShareUiState(System.nanoTime(), accepted, entry)
    }

    fun consumeIncomingShare(requestId: Long) {
        _incomingShare.update { current -> if (current?.requestId == requestId) null else current }
    }

    fun moveHomeStorage(id: String, offset: Int) {
        val available = _roots.value.map(StorageRoot::id) + HomeCustomizationRules.ROOT_STORAGE_ID
        updateHomeCustomization { HomeCustomizationRules.moveStorage(it, available, id, offset) }
    }

    fun setHomeStorageVisible(id: String, visible: Boolean) {
        updateHomeCustomization { HomeCustomizationRules.setStorageVisible(it, id, visible) }
    }

    fun removeHomeShortcut(id: String) {
        updateHomeCustomization { HomeCustomizationRules.removeShortcut(it, id) }
    }

    fun addHomeShortcut(title: String, path: String, section: HomeSection = HomeSection.QUICK_LOCATIONS): Boolean {
        return runCatching {
            val file = File(path.trim()).canonicalFile
            require(file.exists()) { "Tokia failo ar aplanko vieta neegzistuoja" }
            val shortcutTitle = title.trim().ifEmpty { file.name.ifEmpty { file.absolutePath } }
            val shortcut = HomeShortcut(
                id = "custom.${UUID.randomUUID()}",
                title = shortcutTitle,
                path = file.absolutePath,
                section = section,
            )
            val updated = HomeCustomizationRules.addShortcut(_homeCustomization.value, shortcut)
            _homeCustomization.value = graph.navigation.setHomeCustomization(updated, homeBuiltInShortcuts)
        }.fold(
            onSuccess = { true },
            onFailure = {
                message(it.message ?: "Greitos vietos pridėti nepavyko", true)
                false
            },
        )
    }

    private fun updateHomeCustomization(transform: (HomeCustomization) -> HomeCustomization) {
        runCatching {
            graph.navigation.setHomeCustomization(transform(_homeCustomization.value), homeBuiltInShortcuts)
        }.onSuccess { _homeCustomization.value = it }
            .onFailure { message(it.message ?: "Pradžios ekrano nustatymų išsaugoti nepavyko", true) }
    }

    fun refreshPermissionDependentState() {
        viewModelScope.launch {
            _roots.value = graph.localFiles.roots()
            refreshPanel(PanelId.LEFT)
            refreshPanel(PanelId.RIGHT)
        }
    }

    fun refreshStorageRoots() {
        viewModelScope.launch {
            val previous = _roots.value
            val refreshed = graph.localFiles.roots()
            _roots.value = refreshed
            val removedRoots = previous.filter { old ->
                old.kind != StorageRootKind.INTERNAL && refreshed.none { current -> sameStoragePath(old.path, current.path) }
            }
            if (removedRoots.isEmpty()) return@launch
            val fallback = refreshed.firstOrNull { it.kind == StorageRootKind.INTERNAL } ?: refreshed.firstOrNull()
            if (fallback == null) return@launch
            listOf(PanelId.LEFT, PanelId.RIGHT).forEach { panel ->
                val panelPath = panelFlow(panel).value.path
                if (removedRoots.any { removed -> storagePathContains(removed.path, panelPath) }) {
                    navigate(panel, fallback.path, rememberHistory = false)
                }
            }
        }
    }

    private fun sameStoragePath(first: String, second: String): Boolean =
        normalizedStoragePath(first) == normalizedStoragePath(second)

    private fun storagePathContains(root: String, candidate: String): Boolean {
        val normalizedRoot = normalizedStoragePath(root)
        val normalizedCandidate = normalizedStoragePath(candidate)
        return normalizedCandidate == normalizedRoot || normalizedCandidate.startsWith("$normalizedRoot/")
    }

    private fun normalizedStoragePath(value: String): String {
        val normalized = value.replace('\\', '/').trimEnd('/')
        return normalized.ifEmpty { "/" }
    }

    fun navigate(panel: PanelId, path: String, rememberHistory: Boolean = true) {
        val target = runCatching { File(path).canonicalPath }.getOrElse {
            message(it.message ?: "Kelias nepasiekiamas", true)
            return
        }
        _filesHomeVisible.value = false
        val displaySettings = savedDirectoryDisplaySettings(target)
        val sortSettings = savedDirectorySortSettings(target)
        val currentState = panelFlow(panel).value
        if (currentState.path != target) {
            fileScrollPositions.reset(tabsFlow(panel).value.activeTabId, target)
        }
        panelFlow(panel).update { state ->
            if (state.path == target) return@update state.copy(selectedPaths = emptySet())
            state.copy(
                path = target,
                entries = emptyList(),
                selectedPaths = emptySet(),
                loading = true,
                listingScannedEntries = 0,
                listingMetadataEntries = 0,
                listingTruncated = false,
                error = null,
                backHistory = if (rememberHistory) (state.backHistory + state.path).takeLast(50) else state.backHistory,
                forwardHistory = if (rememberHistory) emptyList() else state.forwardHistory,
            ).withDirectoryDisplaySettings(displaySettings)
                .withDirectorySortSettings(sortSettings)
        }
        syncActiveTab(panel)
        refreshPanel(panel)
    }

    fun fileScrollPosition(key: FileScrollKey): FileScrollPosition = fileScrollPositions.read(key)

    fun saveFileScrollPosition(key: FileScrollKey, firstVisibleItemIndex: Int, firstVisibleItemScrollOffset: Int) {
        fileScrollPositions.write(key, firstVisibleItemIndex, firstVisibleItemScrollOffset)
    }

    fun navigateBack(panel: PanelId): Boolean {
        val flow = panelFlow(panel)
        val state = flow.value
        val target = state.backHistory.lastOrNull() ?: return false
        val displaySettings = savedDirectoryDisplaySettings(target)
        val sortSettings = savedDirectorySortSettings(target)
        flow.update {
            it.copy(
                path = target,
                entries = emptyList(),
                selectedPaths = emptySet(),
                loading = true,
                listingScannedEntries = 0,
                listingMetadataEntries = 0,
                listingTruncated = false,
                error = null,
                backHistory = it.backHistory.dropLast(1),
                forwardHistory = (it.forwardHistory + it.path).takeLast(50),
            ).withDirectoryDisplaySettings(displaySettings)
                .withDirectorySortSettings(sortSettings)
        }
        syncActiveTab(panel)
        refreshPanel(panel)
        return true
    }

    fun navigateForward(panel: PanelId): Boolean {
        val flow = panelFlow(panel)
        val state = flow.value
        val target = state.forwardHistory.lastOrNull() ?: return false
        val displaySettings = savedDirectoryDisplaySettings(target)
        val sortSettings = savedDirectorySortSettings(target)
        flow.update {
            it.copy(
                path = target,
                entries = emptyList(),
                selectedPaths = emptySet(),
                loading = true,
                listingScannedEntries = 0,
                listingMetadataEntries = 0,
                listingTruncated = false,
                error = null,
                backHistory = (it.backHistory + it.path).takeLast(50),
                forwardHistory = it.forwardHistory.dropLast(1),
            ).withDirectoryDisplaySettings(displaySettings)
                .withDirectorySortSettings(sortSettings)
        }
        syncActiveTab(panel)
        refreshPanel(panel)
        return true
    }

    fun navigateUp(panel: PanelId): Boolean {
        val state = panelFlow(panel).value
        val parent = File(state.path).parentFile ?: return false
        navigate(panel, parent.absolutePath)
        return true
    }

    fun openLocalAddress(panel: PanelId, requested: String) {
        if (requested.startsWith("content://")) { openSafAddress(requested); return }
        viewModelScope.launch {
            runCatching {
                require(requested.length <= 4096 && requested.none(Char::isISOControl)) { "Netinkamas kelias" }
                val directory = withContext(Dispatchers.IO) {
                    val input = File(requested)
                    (if (input.isAbsolute) input else File(panelFlow(panel).value.path, requested)).canonicalFile
                }
                if (shouldOpenWithAdvancedAccess(directory.path)) openAdvancedBrowser(directory.path)
                else {
                    require(withContext(Dispatchers.IO) { directory.isDirectory && directory.canRead() }) { "Aplankas nepasiekiamas" }
                    navigate(panel, directory.path)
                }
            }.onFailure { message(it.message ?: "Aplanko atidaryti nepavyko", true) }
        }
    }

    fun openSafAddress(requested: String) {
        viewModelScope.launch {
            graph.safFiles.resolveAddress(requested).fold(onSuccess = { entry ->
                val uri = requested.toUri()
                val root = _safLocations.value.firstOrNull { location ->
                    val saved = location.uri.toUri()
                    runCatching {
                        android.provider.DocumentsContract.isTreeUri(saved) && saved.authority == uri.authority &&
                            android.provider.DocumentsContract.getTreeDocumentId(saved) == android.provider.DocumentsContract.getTreeDocumentId(uri)
                    }.getOrDefault(false)
                }
                if (root == null) message("Pasirinkti aplanką", true)
                else {
                    openSafLocation(root)
                    if (android.provider.DocumentsContract.isDocumentUri(getApplication(), uri) &&
                        android.provider.DocumentsContract.getDocumentId(uri) != android.provider.DocumentsContract.getTreeDocumentId(uri)) openSafEntry(entry)
                }
            }, onFailure = { message(it.message ?: "Aplanko atidaryti nepavyko", true) })
        }
    }

    fun refreshPanel(panel: PanelId, scrollToTop: Boolean = false) {
        val flow = panelFlow(panel)
        val snapshot = flow.value
        panelRefreshJob(panel)?.cancel()
        val job = viewModelScope.launch {
            flow.update {
                it.copy(
                    loading = true,
                    scrollToTopRequest = it.scrollToTopRequest + if (scrollToTop) 1L else 0L,
                    listingScannedEntries = 0,
                    listingMetadataEntries = 0,
                    listingTruncated = false,
                    error = null,
                )
            }
            val result = graph.localFiles.listProgressively(
                directoryPath = snapshot.path,
                includeHidden = snapshot.includeHidden,
                sortMode = snapshot.sortMode,
                sortDirection = snapshot.sortDirection,
                onProgress = { update ->
                    flow.update { current ->
                        if (current.matchesListingRequest(snapshot)) {
                            current.copy(
                                // A refresh must not temporarily replace a full directory
                                // with its first partial batch: lazy item-key anchoring
                                // would clamp the viewport and then jump when it grows.
                                entries = if (snapshot.entries.isEmpty() || update.complete) update.entries else current.entries,
                                loading = !update.complete,
                                listingScannedEntries = update.scannedEntries,
                                listingMetadataEntries = update.metadataEntries,
                                listingTruncated = update.truncated,
                                error = null,
                            )
                        } else current
                    }
                },
            )
            result.fold(
                onSuccess = { entries ->
                    flow.update { current ->
                        if (current.matchesListingRequest(snapshot)) {
                            current.copy(
                                entries = entries,
                                loading = false,
                                listingMetadataEntries = entries.count(FileEntry::metadataComplete),
                                error = null,
                            )
                        } else current
                    }
                },
                onFailure = { error ->
                    flow.update { current ->
                        if (current.matchesListingRequest(snapshot)) {
                            current.copy(entries = emptyList(), loading = false, error = error.message)
                        } else current
                    }
                },
            )
        }
        setPanelRefreshJob(panel, job)
    }

    fun toggleHidden(panel: PanelId) {
        panelFlow(panel).update { it.copy(includeHidden = !it.includeHidden) }
        syncActiveTab(panel)
        refreshPanel(panel)
    }

    fun toggleGrid(panel: PanelId) {
        val current = panelFlow(panel).value
        setDirectoryDisplaySettings(
            panel,
            current.directoryDisplaySettings().copy(
                layoutMode = if (current.grid) DirectoryLayoutMode.LIST else DirectoryLayoutMode.GRID,
            ),
        )
    }

    fun toggleThumbnails(panel: PanelId) {
        val snapshot = panelFlow(panel).value
        setDirectoryDisplaySettings(panel, snapshot.directoryDisplaySettings().copy(showThumbnails = !snapshot.showThumbnails))
    }

    fun setDirectoryDisplaySettings(panel: PanelId, settings: DirectoryDisplaySettings) {
        val snapshot = panelFlow(panel).value
        runCatching { graph.navigation.setDirectoryDisplaySettings(snapshot.path, settings) }
            .onSuccess {
                _leftPanel.update { current ->
                    if (current.path == snapshot.path) current.withDirectoryDisplaySettings(settings) else current
                }
                _rightPanel.update { current ->
                    if (current.path == snapshot.path) current.withDirectoryDisplaySettings(settings) else current
                }
                if (_leftPanel.value.path == snapshot.path) syncActiveTab(PanelId.LEFT)
                if (_rightPanel.value.path == snapshot.path) syncActiveTab(PanelId.RIGHT)
            }
            .onFailure { message(it.message ?: "Katalogo vaizdo nustatymo išsaugoti nepavyko", true) }
    }

    fun setSort(panel: PanelId, mode: SortMode) {
        val snapshot = panelFlow(panel).value
        val next = if (snapshot.sortMode == mode) {
            DirectorySortSettings(
                mode = mode,
                direction = if (snapshot.sortDirection == SortDirection.ASCENDING) {
                    SortDirection.DESCENDING
                } else {
                    SortDirection.ASCENDING
                },
            )
        } else {
            DirectorySortSettings(mode = mode, direction = SortDirection.ASCENDING)
        }
        runCatching { graph.navigation.setDirectorySortSettings(snapshot.path, next) }
            .onFailure {
                message(it.message ?: "Katalogo rūšiavimo nustatymo išsaugoti nepavyko", true)
                return
            }
        panelFlow(panel).update {
            if (it.sortMode == mode) it.copy(sortDirection = if (it.sortDirection == SortDirection.ASCENDING) SortDirection.DESCENDING else SortDirection.ASCENDING)
            else it.copy(sortMode = mode, sortDirection = SortDirection.ASCENDING)
        }
        syncActiveTab(panel)
        refreshPanel(panel)
    }

    fun setSort(panel: PanelId, mode: SortMode, direction: SortDirection) {
        val snapshot = panelFlow(panel).value
        runCatching {
            graph.navigation.setDirectorySortSettings(snapshot.path, DirectorySortSettings(mode, direction))
        }.onFailure {
            message(it.message ?: "Katalogo rūšiavimo nustatymo išsaugoti nepavyko", true)
            return
        }
        panelFlow(panel).update { it.copy(sortMode = mode, sortDirection = direction) }
        syncActiveTab(panel)
        refreshPanel(panel)
    }

    fun newTab(panel: PanelId) {
        syncActiveTab(panel, persist = false)
        val tabsFlow = tabsFlow(panel)
        val current = tabsFlow.value
        if (current.tabs.size >= WorkspaceSessionRepository.MAX_TABS_PER_PANEL) {
            message("Viename skydelyje galima turėti iki ${WorkspaceSessionRepository.MAX_TABS_PER_PANEL} kortelių", true)
            return
        }
        val tab = graph.workspaceSession.newTab(panelFlow(panel).value.path)
        tabsFlow.value = current.copy(tabs = current.tabs + tab, activeTabId = tab.id)
        panelFlow(panel).value = tab.toPanelUiState()
        persistWorkspace()
        refreshPanel(panel)
    }

    fun duplicateTab(panel: PanelId) {
        syncActiveTab(panel, persist = false)
        val tabsFlow = tabsFlow(panel)
        val current = tabsFlow.value
        if (current.tabs.size >= WorkspaceSessionRepository.MAX_TABS_PER_PANEL) {
            message("Kortelių riba pasiekta", true)
            return
        }
        val source = current.activeTab
        val duplicate = source.copy(id = java.util.UUID.randomUUID().toString(), locked = false)
        tabsFlow.value = current.copy(tabs = current.tabs + duplicate, activeTabId = duplicate.id)
        panelFlow(panel).value = duplicate.toPanelUiState()
        persistWorkspace()
        refreshPanel(panel)
    }

    fun activateTab(panel: PanelId, tabId: String) {
        val tabsFlow = tabsFlow(panel)
        if (tabsFlow.value.activeTabId == tabId) return
        syncActiveTab(panel, persist = false)
        val tab = tabsFlow.value.tabs.firstOrNull { it.id == tabId } ?: return
        tabsFlow.update { it.copy(activeTabId = tabId) }
        panelFlow(panel).value = tab.toPanelUiState()
        activatePanel(panel)
        persistWorkspace()
        refreshPanel(panel)
    }

    fun toggleTabLock(panel: PanelId) {
        syncActiveTab(panel, persist = false)
        tabsFlow(panel).update { workspace ->
            workspace.copy(tabs = workspace.tabs.map { tab ->
                if (tab.id == workspace.activeTabId) tab.copy(locked = !tab.locked) else tab
            })
        }
        persistWorkspace()
    }

    fun closeActiveTab(panel: PanelId) {
        syncActiveTab(panel, persist = false)
        val flow = tabsFlow(panel)
        val workspace = flow.value
        val closing = workspace.activeTab
        if (closing.locked) {
            message("Kortelė užrakinta; pirmiausia ją atrakinkite", true)
            return
        }
        if (workspace.tabs.size == 1) {
            message("Paskutinės skydelio kortelės uždaryti negalima", true)
            return
        }
        val closingIndex = workspace.tabs.indexOfFirst { it.id == closing.id }
        val remaining = workspace.tabs.filterNot { it.id == closing.id }
        val next = remaining[closingIndex.coerceAtMost(remaining.lastIndex)]
        flow.value = workspace.copy(
            tabs = remaining,
            activeTabId = next.id,
            closedTabs = (listOf(closing.copy(locked = false)) + workspace.closedTabs).take(WorkspaceSessionRepository.MAX_CLOSED_TABS),
        )
        panelFlow(panel).value = next.toPanelUiState()
        persistWorkspace()
        refreshPanel(panel)
    }

    fun restoreClosedTab(panel: PanelId) {
        val flow = tabsFlow(panel)
        syncActiveTab(panel, persist = false)
        val workspace = flow.value
        val restored = workspace.closedTabs.firstOrNull() ?: run {
            message("Atkuriamų uždarytų kortelių nėra")
            return
        }
        if (workspace.tabs.size >= WorkspaceSessionRepository.MAX_TABS_PER_PANEL) {
            message("Kortelių riba pasiekta", true)
            return
        }
        flow.value = workspace.copy(
            tabs = workspace.tabs + restored,
            activeTabId = restored.id,
            closedTabs = workspace.closedTabs.drop(1),
        )
        panelFlow(panel).value = restored.toPanelUiState()
        persistWorkspace()
        refreshPanel(panel)
    }

    fun swapPanels() {
        syncActiveTab(PanelId.LEFT, persist = false)
        syncActiveTab(PanelId.RIGHT, persist = false)
        leftPanelRefreshJob?.cancel()
        rightPanelRefreshJob?.cancel()
        val leftWorkspace = _leftTabs.value
        val rightWorkspace = _rightTabs.value
        val leftState = _leftPanel.value
        val rightState = _rightPanel.value
        _leftTabs.value = rightWorkspace
        _rightTabs.value = leftWorkspace
        _leftPanel.value = rightState.copy(selectedPaths = emptySet())
        _rightPanel.value = leftState.copy(selectedPaths = emptySet())
        persistWorkspace()
        refreshPanel(PanelId.LEFT)
        refreshPanel(PanelId.RIGHT)
    }

    fun comparePanels() {
        val leftPath = _leftPanel.value.path
        val rightPath = _rightPanel.value.path
        _panelComparison.value = PanelComparisonUiState(open = true, running = true, leftPath = leftPath, rightPath = rightPath)
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val leftDirectory = File(leftPath).canonicalFile
                    val rightDirectory = File(rightPath).canonicalFile
                    require(leftDirectory.isDirectory && rightDirectory.isDirectory) { "Abu skydeliai turi rodyti pasiekiamus aplankus" }
                    val leftFiles = leftDirectory.listFiles()?.toList().orEmpty()
                    val rightFiles = rightDirectory.listFiles()?.toList().orEmpty()
                    require(leftFiles.size <= 50_000 && rightFiles.size <= 50_000) { "Greito palyginimo riba – 50 000 elementų skydelyje" }
                    val leftByName = leftFiles.associateBy(File::getName)
                    val rightByName = rightFiles.associateBy(File::getName)
                    (leftByName.keys + rightByName.keys).map { name ->
                        val left = leftByName[name]
                        val right = rightByName[name]
                        val status = when {
                            left == null -> PanelComparisonStatus.RIGHT_ONLY
                            right == null -> PanelComparisonStatus.LEFT_ONLY
                            left.isDirectory != right.isDirectory -> PanelComparisonStatus.DIFFERENT
                            left.isDirectory -> PanelComparisonStatus.SAME
                            left.length() == right.length() && left.lastModified() == right.lastModified() -> PanelComparisonStatus.SAME
                            else -> PanelComparisonStatus.DIFFERENT
                        }
                        PanelComparisonEntry(
                            name = name,
                            status = status,
                            leftPath = left?.absolutePath,
                            rightPath = right?.absolutePath,
                            detail = when (status) {
                                PanelComparisonStatus.SAME -> if (left?.isDirectory == true) "Aplankas abiejose pusėse" else "Sutampa dydis ir keitimo data"
                                PanelComparisonStatus.DIFFERENT -> "Skiriasi tipas, dydis arba keitimo data"
                                PanelComparisonStatus.LEFT_ONLY -> "Tik kairiajame skydelyje"
                                PanelComparisonStatus.RIGHT_ONLY -> "Tik dešiniajame skydelyje"
                            },
                        )
                    }.sortedWith(compareBy<PanelComparisonEntry> { it.status == PanelComparisonStatus.SAME }.thenBy { it.name.lowercase() })
                }
            }.onSuccess { entries ->
                if (_panelComparison.value.leftPath == leftPath && _panelComparison.value.rightPath == rightPath) {
                    _panelComparison.value = PanelComparisonUiState(true, false, leftPath, rightPath, entries)
                }
            }.onFailure { error ->
                _panelComparison.value = PanelComparisonUiState(true, false, leftPath, rightPath, error = error.message)
            }
        }
    }

    fun closePanelComparison() {
        _panelComparison.value = PanelComparisonUiState()
    }

    fun toggleSelection(panel: PanelId, path: String) {
        activatePanel(panel)
        panelFlow(panel).update { state ->
            val selection = state.selectedPaths.toMutableSet()
            if (!selection.add(path)) selection.remove(path)
            state.copy(selectedPaths = selection)
        }
    }

    fun selectAll(panel: PanelId) {
        panelFlow(panel).update { it.copy(selectedPaths = it.entries.map(FileEntry::absolutePath).toSet()) }
    }

    fun selectPaths(panel: PanelId, paths: Collection<String>) {
        activatePanel(panel)
        panelFlow(panel).update { state ->
            val available = state.entries.mapTo(hashSetOf(), FileEntry::absolutePath)
            state.copy(selectedPaths = paths.filterTo(linkedSetOf(), available::contains))
        }
    }

    fun setSelection(panel: PanelId, paths: Collection<String>, selected: Boolean) {
        if (paths.isEmpty()) return
        activatePanel(panel)
        panelFlow(panel).update { state ->
            val updated = state.selectedPaths.toMutableSet()
            if (selected) updated.addAll(paths) else updated.removeAll(paths.toSet())
            state.copy(selectedPaths = updated)
        }
    }

    fun selectOnly(panel: PanelId, path: String) {
        selectPaths(panel, listOf(path))
    }

    fun clearSelection(panel: PanelId) {
        panelFlow(panel).update { it.copy(selectedPaths = emptySet()) }
    }

    fun applyTags(paths: List<String>, tags: Set<String>, rating: Int?, newTagColorArgb: Int = 0xff1976d2.toInt()) {
        viewModelScope.launch {
            runCatching { withContext(Dispatchers.IO) { graph.fileTags.apply(paths, tags, rating, newTagColorArgb) } }
                .onSuccess {
                    _tagSnapshot.value = it
                    message("Žymos išsaugotos ${paths.distinct().size} elementui(-ams)")
                }
                .onFailure { message(it.message ?: "Žymų išsaugoti nepavyko", true) }
        }
    }

    fun clearTags(paths: List<String>) {
        viewModelScope.launch {
            runCatching { withContext(Dispatchers.IO) { graph.fileTags.clear(paths) } }
                .onSuccess {
                    _tagSnapshot.value = it
                    message("Žymos pašalintos")
                }
                .onFailure { message(it.message ?: "Žymų pašalinti nepavyko", true) }
        }
    }

    fun exportTags(panel: PanelId) {
        val directory = File(panelFlow(panel).value.path)
        viewModelScope.launch {
            runCatching { withContext(Dispatchers.IO) { graph.fileTags.exportTo(directory) } }
                .onSuccess { message("Žymos eksportuotos: ${it.name}") }
                .onFailure { message(it.message ?: "Žymų eksportuoti nepavyko", true) }
        }
    }

    fun importTags(path: String) {
        viewModelScope.launch {
            runCatching { withContext(Dispatchers.IO) { graph.fileTags.importFrom(File(path)) } }
                .onSuccess {
                    _tagSnapshot.value = it
                    message("Žymos importuotos")
                }
                .onFailure { message(it.message ?: "Žymų importuoti nepavyko", true) }
        }
    }

    fun refreshTags() {
        viewModelScope.launch {
            runCatching { withContext(Dispatchers.IO) { graph.fileTags.snapshot() } }
                .onSuccess { _tagSnapshot.value = it }
                .onFailure { message(it.message ?: "Žymų perskaityti nepavyko", true) }
        }
    }

    fun copySelection(panel: PanelId, move: Boolean) {
        val selected = panelFlow(panel).value.selectedPaths.toList()
        if (selected.isEmpty()) return
        if (setLocalClipboard(selected, move = move, append = false)) clearSelection(panel)
    }

    fun copyEntry(panel: PanelId, path: String, move: Boolean) {
        activatePanel(panel)
        setLocalClipboard(listOf(path), move = move, append = false)
    }

    fun copyEntries(paths: Collection<String>, move: Boolean) {
        setLocalClipboard(paths.distinct(), move = move, append = false)
    }

    fun addSelectionToClipboard(panel: PanelId) {
        val selected = panelFlow(panel).value.selectedPaths.toList()
        if (selected.isEmpty()) return
        if (setLocalClipboard(selected, move = false, append = true)) clearSelection(panel)
    }

    private fun setLocalClipboard(paths: List<String>, move: Boolean, append: Boolean): Boolean {
        val normalized = runCatching { paths.map { path -> FileSystemRules.nonSymbolicSource(File(path)).path } }
            .getOrElse { message(it.message ?: "Simbolinė nuoroda nepalaikoma", true); return false }
        if (normalized.isEmpty()) return false
        val mode = if (move) ClipboardMode.MOVE else ClipboardMode.COPY
        val additional = normalized.map { path ->
            AfSourceRef(
                location = AfLocationRef.local(path),
                displayName = File(path).name.ifBlank { path },
            ).normalized()
        }
        val existing = if (append) {
            val current = _afClipboard.value
            if (current == null) {
                message("Nėra kopijavimo rinkinio, kurį būtų galima papildyti", true)
                return false
            }
            if (current.moveAfterVerifiedCopies) {
                message("Iškirptų elementų negalima maišyti su „Kopijuoti daugiau“. Pradėkite naują rinkinį.", true)
                return false
            }
            current.sources
        } else {
            emptyList()
        }
        val merged = ClipboardMergeRules.merge(
            existing = existing,
            additional = additional,
            maximum = AfWorkflowLimits.MAX_SOURCE_ROOTS,
            key = { source -> "${source.kind}:${source.location.identityKey()}:${source.archiveEntryPath.orEmpty()}" },
        )
        _afClipboard.value = AfClipboardState(merged.items, moveAfterVerifiedCopies = move)
        val allLocal = merged.items.all { it.kind == com.affilemanager.app.workflow.AfSourceKind.FILE_SYSTEM && it.location.kind == AfLocationKind.LOCAL }
        _clipboard.value = if (allLocal) {
            ClipboardState(merged.items.map { it.location.path }, mode, ClipboardSource.LOCAL)
        } else {
            null
        }
        _remoteClipboard.value = null
        if (append) {
            message(
                if (merged.addedCount == 0) {
                    "Visi pasirinkti elementai jau yra kopijavimo rinkinyje (iš viso ${merged.items.size})"
                } else {
                    "Pridėta ${merged.addedCount} · iš viso ${merged.items.size}"
                },
            )
        } else {
            message(if (move) "Paruošta perkelti: ${merged.items.size}" else "Nukopijuota į rinkinį: ${merged.items.size}")
        }
        if (merged.limitReached) {
            message("Pasiekta kopijavimo rinkinio riba: ${AfWorkflowLimits.MAX_SOURCE_ROOTS} elementų", true)
        }
        return true
    }

    fun openFileCategory(category: FileCategory, forceRefresh: Boolean = false) {
        categoryFolderReturnState = null
        fileCategoryJob?.cancel()
        val display = savedDirectoryDisplaySettings(fileCategoryIdentity(category))
        val sort = runCatching { graph.navigation.directorySortSettings(fileCategoryIdentity(category)) }
            .onFailure { message(it.message ?: "Kategorijos rūšiavimo nustatymo perskaityti nepavyko", true) }
            .getOrDefault(DirectorySortSettings())
        _fileCategory.value = FileCategoryUiState(
            open = true,
            category = category,
            loading = true,
            grid = display.layoutMode == DirectoryLayoutMode.GRID,
            iconScalePercent = display.iconScalePercent,
            spacingScalePercent = display.spacingScalePercent,
            gridColumns = display.gridColumns,
            gridColumnsLandscape = display.gridColumnsLandscape,
            gridStyle = display.gridStyle,
            showThumbnails = display.showThumbnails,
            sortMode = sort.mode,
            sortDirection = sort.direction,
        )
        loadFileCategoryPage(reset = true, forceRefresh = forceRefresh)
    }

    private fun loadFileCategoryPage(reset: Boolean, forceRefresh: Boolean = false, preserveLoadedCount: Boolean = false) {
        val snapshot = _fileCategory.value
        val category = snapshot.category ?: return
        val offset = if (reset) 0 else snapshot.nextOffset ?: return
        if (!reset && (snapshot.loading || snapshot.loadingMore)) return
        val sortMode = snapshot.sortMode
        val sortDirection = snapshot.sortDirection
        val showSystemApps = snapshot.showSystemApps
        val appScope = snapshot.appScope
        val storageScope = snapshot.storageScope
        val viewMode = snapshot.viewMode
        val parentFolderPath = snapshot.parentFolderPath
        val retainedCount = if (reset && preserveLoadedCount) snapshot.entries.size else 0
        fileCategoryJob?.cancel()
        _fileCategory.update { current ->
            if (current.category != category) current else if (reset) {
                current.copy(
                    entries = if (preserveLoadedCount) current.entries else emptyList(),
                    selectedPaths = emptySet(),
                    scannedRows = 0,
                    nextOffset = null,
                    truncated = false,
                    loading = true,
                    loadingMore = false,
                    error = null,
                )
            } else {
                current.copy(loadingMore = true, error = null)
            }
        }
        fileCategoryJob = viewModelScope.launch {
            try {
                var currentOffset = offset
                var refresh = forceRefresh
                val pageEntries = ArrayList<FileEntry>()
                var pageScanned = 0
                var nextOffset: Int?
                var pageTruncated = false
                do {
                    val page = graph.fileCategories.loadPage(
                        category = category,
                        offset = currentOffset,
                        sortMode = sortMode,
                        sortDirection = sortDirection,
                        forceRefresh = refresh,
                        showSystemApps = showSystemApps,
                        appScope = appScope,
                        storageScope = storageScope,
                        viewMode = viewMode,
                        parentFolderPath = parentFolderPath,
                    )
                    refresh = false
                    pageEntries.addAll(page.entries)
                    pageScanned = Math.addExact(pageScanned, page.scannedRows)
                    nextOffset = page.nextOffset
                    pageTruncated = pageTruncated || page.truncated
                    if (nextOffset != null) currentOffset = nextOffset
                } while (nextOffset != null && pageEntries.size < maxOf(1, retainedCount) &&
                    pageScanned < com.affilemanager.app.data.FileCategoryRepository.MAX_QUERY_ROWS &&
                    pageEntries.size < com.affilemanager.app.data.FileCategoryRepository.MAX_RESULTS)

                val current = _fileCategory.value
                if (!current.open || current.category != category ||
                    current.sortMode != sortMode || current.sortDirection != sortDirection ||
                    current.showSystemApps != showSystemApps ||
                    current.appScope != appScope ||
                    current.storageScope != storageScope || current.viewMode != viewMode || current.parentFolderPath != parentFolderPath
                ) return@launch
                _fileCategory.update {
                    val merged = (if (reset) pageEntries else it.entries + pageEntries)
                        .distinctBy(FileEntry::absolutePath)
                        .take(com.affilemanager.app.data.FileCategoryRepository.MAX_RESULTS)
                    val reachedResultLimit = merged.size >= com.affilemanager.app.data.FileCategoryRepository.MAX_RESULTS
                    it.copy(
                        entries = merged,
                        scannedRows = (if (reset) pageScanned else it.scannedRows + pageScanned)
                            .coerceAtMost(com.affilemanager.app.data.FileCategoryRepository.MAX_QUERY_ROWS),
                        nextOffset = nextOffset.takeUnless { reachedResultLimit },
                        truncated = it.truncated || pageTruncated || (reachedResultLimit && nextOffset != null),
                        loading = false,
                        loadingMore = false,
                        error = null,
                    )
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                _fileCategory.update {
                    it.copy(
                        loading = false,
                        loadingMore = false,
                        error = error.message ?: "Failų kategorijos atidaryti nepavyko",
                    )
                }
            }
        }
    }

    fun refreshFileCategory() {
        refreshFileCategory(scrollToTop = true)
    }

    fun refreshFileCategory(scrollToTop: Boolean) {
        if (_fileCategory.value.category != null) {
            if (scrollToTop) _fileCategory.update { it.copy(scrollToTopRequest = it.scrollToTopRequest + 1L) }
            loadFileCategoryPage(reset = true, forceRefresh = true, preserveLoadedCount = !scrollToTop)
        }
    }

    suspend fun loadNearbyTransferCategoryPage(
        category: FileCategory,
        offset: Int,
        sortMode: SortMode = SortMode.NAME,
        sortDirection: SortDirection = SortDirection.ASCENDING,
        query: String = "",
        forceRefresh: Boolean = false,
        includeHidden: Boolean = false,
        storageScope: CategoryStorageScope = CategoryStorageScope.ALL,
        viewMode: CategoryViewMode = CategoryViewMode.FILES,
        appScope: com.affilemanager.app.data.InstalledAppScope = com.affilemanager.app.data.InstalledAppScope.USER,
    ): Result<com.affilemanager.app.data.FileCategoryPage> =
        withContext(Dispatchers.IO) {
            try {
                val page = graph.fileCategories.loadBrowsePage(
                    category = category,
                    offset = offset,
                    sortMode = sortMode,
                    sortDirection = sortDirection,
                    query = query,
                    forceRefresh = forceRefresh,
                    includeHidden = includeHidden,
                    storageScope = storageScope,
                    viewMode = viewMode,
                    appScope = appScope,
                )
                Result.success(page.copy(entries = page.entries.filter { includeHidden || !it.absolutePath.replace('\\', '/').split('/').any { segment -> segment.startsWith('.') } }))
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                Result.failure(failure)
            }
        }

    suspend fun prepareNearbyTransferEntries(
        entries: Collection<FileEntry>,
    ): Result<PreparedNearbyTransfer> = graph.nearbySources.prepareEntries(entries)

    suspend fun prepareNearbyTransferDocuments(
        uris: Collection<Uri>,
        copyToPrivateStage: Boolean = true,
    ): Result<PreparedNearbyTransfer> = graph.nearbySources.prepareContentUris(uris, copyToPrivateStage)

    suspend fun loadNearbyContacts(offset: Int = 0, query: String = "", descending: Boolean = false): Result<com.affilemanager.app.transfer.NearbyContactPage> =
        graph.nearbySources.loadContacts(offset, query, descending)

    suspend fun createNearbyReceiveTypeFolders(): Result<Unit> = withContext(Dispatchers.IO) {
        val before = shareScreenPreferences.value
        val document = runCatching { graph.nearbySourceReader.documentUri(before.nearbyReceivePath) }
        document.exceptionOrNull()?.let { error ->
            if (error is CancellationException) throw error
            return@withContext Result.failure(error)
        }
        document.getOrNull()?.let { uri ->
            return@withContext createNearbyDocumentTypeFolders(before, uri)
        }
        var creationAttempted = false
        try {
            val selected = File(before.nearbyReceivePath)
            val base = FileSystemRules.containedNonSymbolicPath(selected, selected)
            require(base.isDirectory && base.canWrite() && graph.localFiles.roots().any {
                FileSystemRules.isContained(File(it.path), base)
            }) { "Gavimo katalogas nepasiekiamas" }
            val originalIdentity = requireNotNull(java.nio.file.Files.readAttributes(base.toPath(),
                java.nio.file.attribute.BasicFileAttributes::class.java, java.nio.file.LinkOption.NOFOLLOW_LINKS).fileKey()) {
                "Gavimo katalogas nepasiekiamas"
            }
            // Preflight every name before creating anything. Existing directories
            // can be reused, but a file or link never becomes a routing target.
            val targets = com.affilemanager.app.transfer.NearbyReceiveFolderRules.preflight(base)
            targets.values.forEach { target ->
                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                require(java.nio.file.Files.readAttributes(base.toPath(), java.nio.file.attribute.BasicFileAttributes::class.java,
                    java.nio.file.LinkOption.NOFOLLOW_LINKS).fileKey() == originalIdentity) { "Gavimo katalogas nepasiekiamas" }
                FileSystemRules.containedNonSymbolicPath(base, target)
                if (!target.exists()) {
                    creationAttempted = true
                    graph.localFiles.createDirectory(base.path, target.name).getOrThrow()
                }
                require(target.isDirectory && target.canWrite()) { "Gavimo katalogas neleidžia rašyti" }
            }
            require(java.nio.file.Files.readAttributes(base.toPath(), java.nio.file.attribute.BasicFileAttributes::class.java,
                java.nio.file.LinkOption.NOFOLLOW_LINKS).fileKey() == originalIdentity) { "Gavimo katalogas nepasiekiamas" }
            withContext(Dispatchers.Main.immediate) {
                require(shareScreenPreferences.value.nearbyReceivePath == before.nearbyReceivePath &&
                    shareScreenPreferences.value.nearbyTypePaths == before.nearbyTypePaths) { "Gavimo nustatymai pasikeitė" }
                updateShareScreenPreferences { it.copy(nearbyTypePaths = targets.mapValues { target -> target.value.path }) }
            }
            Result.success(Unit)
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            Result.failure(if (creationAttempted) IllegalStateException(
                "Aplankų paruošimas nebaigtas, gavimo nustatymai nepakeisti. Patikrinkite pasirinktą aplanką.", failure) else failure)
        }
    }

    private suspend fun createNearbyDocumentTypeFolders(before: ShareScreenPreferences, uri: Uri): Result<Unit> {
        val storage = com.affilemanager.app.workflow.AfDocumentStorage(getApplication())
        val created = ArrayList<com.affilemanager.app.workflow.AfLocationRef>()
        var committed = false
        var failure: Throwable? = null
        try {
            val base = com.affilemanager.app.workflow.AfLocationRef.document(uri.toString())
            storage.uriFor(base, write = true)
            val targets = com.affilemanager.app.transfer.NearbyReceiveFolderRules.names.mapValues { (_, name) ->
                com.affilemanager.app.workflow.AfWorkflowPaths.child(base, name)
            }
            val existing = targets.mapValues { storage.stat(it.value) }
            require(existing.values.all { it == null || it.directory }) { "Toks pavadinimas jau naudojamas" }
            targets.forEach { (kind, location) ->
                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                if (existing[kind] == null) { storage.createDirectory(location); created += location }
            }
            val paths = targets.mapValues { storage.uriFor(it.value, write = true).toString() }
            withContext(Dispatchers.Main.immediate) {
                require(shareScreenPreferences.value.nearbyReceivePath == before.nearbyReceivePath &&
                    shareScreenPreferences.value.nearbyTypePaths == before.nearbyTypePaths &&
                    com.affilemanager.app.transfer.LanTransferController.state.value.status !in setOf(
                        com.affilemanager.app.transfer.LanTransferStatus.STARTING, com.affilemanager.app.transfer.LanTransferStatus.RUNNING)) { "Gavimo nustatymai pasikeitė" }
                updateShareScreenPreferences { it.copy(nearbyTypePaths = paths) }
                committed = true
            }
        } catch (error: Throwable) { failure = error }
        finally {
            withContext(kotlinx.coroutines.NonCancellable + Dispatchers.IO) {
                if (!committed) created.asReversed().forEach { location ->
                    runCatching { storage.delete(location, recursive = false) }.onFailure { cleanup ->
                        val recovery = IllegalStateException("Document recovery is required", cleanup)
                        failure?.let(recovery::addSuppressed); failure = recovery
                    }
                }
                storage.close()
            }
        }
        failure?.let { if (it is CancellationException) throw it; return Result.failure(it) }
        return Result.success(Unit)
    }

    suspend fun prepareNearbyTransferContacts(
        contacts: Collection<com.affilemanager.app.transfer.NearbyContact>,
    ): Result<PreparedNearbyTransfer> = graph.nearbySources.prepareContacts(contacts)

    suspend fun prepareNearbyTransferPaths(
        paths: Collection<String>,
        retainedEntries: Collection<FileEntry> = emptyList(),
    ): Result<PreparedNearbyTransfer> {
        if (retainedEntries.isEmpty()) return graph.nearbySources.prepareLocalPaths(paths)
        return withContext(Dispatchers.IO) {
            try {
                val limit = com.affilemanager.app.transfer.NearbySourcePreparer.MAX_FILES
                require(paths.size <= limit && retainedEntries.size <= limit) { "Vienu kartu galima siųsti iki $limit failų" }
                val combined = LinkedHashMap<String, FileEntry>()
                retainedEntries.forEach { entry -> combined[entry.absolutePath] = entry }
                paths.forEach { path ->
                    kotlinx.coroutines.currentCoroutineContext().ensureActive()
                    if (path !in combined) {
                        require(combined.size < limit) { "Vienu kartu galima siųsti iki $limit failų" }
                        combined[path] = graph.nearbySourceReader.transferNode(path).entry
                    }
                }
                graph.nearbySources.prepareEntries(combined.values)
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                Result.failure(failure)
            }
        }
    }

    fun discardNearbyTransferSources(prepared: PreparedNearbyTransfer) {
        viewModelScope.launch { graph.nearbySources.discard(prepared) }
    }

    fun loadMoreFileCategory() = loadFileCategoryPage(reset = false)

    @Suppress("DEPRECATION")
    fun openFileCategoryEntry(entry: FileEntry) {
        if (entry.isDirectory) {
            val current = _fileCategory.value
            if (current.category != null && current.category != FileCategory.INSTALLED_APPS) {
                categoryFolderReturnState = current
                _fileCategory.value = current.copy(
                    viewMode = CategoryViewMode.FILES,
                    parentFolderPath = entry.absolutePath,
                    entries = emptyList(), selectedPaths = emptySet(),
                    scrollToTopRequest = current.scrollToTopRequest + 1,
                )
                loadFileCategoryPage(reset = true)
            }
            return
        }
        if (_fileCategory.value.category != FileCategory.INSTALLED_APPS) {
            open(entry)
            return
        }
        val application = getApplication<Application>()
        runCatching {
            val packageName = entry.packageName
                ?: application.packageManager.getPackageArchiveInfo(entry.absolutePath, 0)?.packageName
                ?: error("Programos paketo nustatyti nepavyko")
            val intent = application.packageManager.getLaunchIntentForPackage(packageName)
                ?: Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:$packageName".toUri())
            application.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }.onFailure { message(it.message ?: "Programos atidaryti nepavyko", true) }
    }

    fun toggleFileCategoryLayout() {
        val state = _fileCategory.value
        setFileCategoryDisplaySettings(
            state.fileCategoryDisplaySettings().copy(
                layoutMode = if (state.grid) DirectoryLayoutMode.LIST else DirectoryLayoutMode.GRID,
            ),
        )
    }

    fun toggleFileCategoryThumbnails() {
        val state = _fileCategory.value
        setFileCategoryDisplaySettings(state.fileCategoryDisplaySettings().copy(showThumbnails = !state.showThumbnails))
    }

    fun setFileCategoryDisplaySettings(settings: DirectoryDisplaySettings) {
        val category = _fileCategory.value.category ?: return
        runCatching { graph.navigation.setDirectoryDisplaySettings(fileCategoryIdentity(category), settings) }
            .onSuccess {
                _fileCategory.update { current ->
                    if (current.category == category) current.withFileCategoryDisplaySettings(settings) else current
                }
            }
            .onFailure { message(it.message ?: "Kategorijos rodinio nustatymo išsaugoti nepavyko", true) }
    }

    fun setFileCategorySort(mode: SortMode, direction: SortDirection) {
        val state = _fileCategory.value
        if (state.category == null || (state.sortMode == mode && state.sortDirection == direction)) return
        runCatching {
            graph.navigation.setDirectorySortSettings(
                fileCategoryIdentity(state.category),
                DirectorySortSettings(mode, direction),
            )
        }.onFailure {
            message(it.message ?: "Kategorijos rūšiavimo nustatymo išsaugoti nepavyko", true)
            return
        }
        _fileCategory.update {
            it.copy(
                sortMode = mode,
                sortDirection = direction,
                selectedPaths = emptySet(),
                scrollToTopRequest = it.scrollToTopRequest + 1L,
            )
        }
        loadFileCategoryPage(reset = true)
    }

    fun toggleInstalledSystemApps() {
        val state = _fileCategory.value
        if (state.category != FileCategory.INSTALLED_APPS) return
        _fileCategory.update { it.copy(showSystemApps = !it.showSystemApps,
            appScope = if (it.showSystemApps) com.affilemanager.app.data.InstalledAppScope.USER else com.affilemanager.app.data.InstalledAppScope.ALL,
            selectedPaths = emptySet()) }
        loadFileCategoryPage(reset = true, forceRefresh = true)
    }

    fun setInstalledAppScope(scope: com.affilemanager.app.data.InstalledAppScope) {
        if (_fileCategory.value.category != FileCategory.INSTALLED_APPS) return
        _fileCategory.update { it.copy(appScope = scope, showSystemApps = scope != com.affilemanager.app.data.InstalledAppScope.USER,
            selectedPaths = emptySet(), scrollToTopRequest = it.scrollToTopRequest + 1) }
        loadFileCategoryPage(reset = true)
    }

    fun openInstalledAppFolders() {
        // App data must use the real privileged browser, never an APK inventory disguised as folders.
        if (!graph.advancedAccess.state.value.connected) {
            message("Android/data prieigai reikia aktyvaus root arba Shizuku")
            _section.value = AppSection.TOOLS
            return
        }
        closeFileCategory()
        openAdvancedBrowser("${Environment.getExternalStorageDirectory().absolutePath}/Android/data")
    }

    fun closeFileCategory() {
        fileCategoryJob?.cancel()
        fileCategoryJob = null
        _fileCategory.value = FileCategoryUiState()
        categoryFolderReturnState = null
    }

    fun backFileCategory() {
        val parent = categoryFolderReturnState
        if (parent != null && _fileCategory.value.parentFolderPath != null) {
            fileCategoryJob?.cancel()
            categoryFolderReturnState = null
            _fileCategory.value = parent.copy(selectedPaths = emptySet(), loading = false, loadingMore = false)
        } else closeFileCategory()
    }

    fun openTrashFromHome() {
        openTrashBrowser()
    }

    fun openCleanupFromHome() = requestStorageCleanup(CleanupReviewTarget.OVERVIEW)

    fun openTemporaryCleanup() {
        closeDeviceCleanup()
        requestStorageCleanup(CleanupReviewTarget.TEMPORARY_FILES)
    }

    private fun requestStorageCleanup(target: CleanupReviewTarget) {
        _section.value = AppSection.ANALYZE
        val activePath = activePanelState().path
        val normalizedActivePath = runCatching { File(activePath).absoluteFile.toPath().normalize() }.getOrNull()
        val analysisRoot = _roots.value
            .filter { root ->
                val normalizedRootPath = runCatching { File(root.path).absoluteFile.toPath().normalize() }.getOrNull()
                normalizedActivePath != null && normalizedRootPath != null && normalizedActivePath.startsWith(normalizedRootPath)
            }
            .maxByOrNull { it.path.length }
            ?.path
            ?: activePath
        analyze(analysisRoot)
        _cleanupRequested.value = target
    }

    fun consumeCleanupRequest() {
        _cleanupRequested.value = null
    }

    fun setFileCategoryView(scope: CategoryStorageScope, mode: CategoryViewMode) {
        val state = _fileCategory.value
        if (state.category == null || state.category == FileCategory.INSTALLED_APPS ||
            (state.storageScope == scope && state.viewMode == mode && state.parentFolderPath == null)) return
        categoryFolderReturnState = null
        _fileCategory.update {
            it.copy(storageScope = scope, viewMode = mode, parentFolderPath = null, selectedPaths = emptySet(),
                scrollToTopRequest = it.scrollToTopRequest + 1L)
        }
        loadFileCategoryPage(reset = true)
    }

    fun openDeviceCleanup() {
        _deviceCleanup.update { it.copy(open = true) }
        refreshDeviceCleanup()
    }

    fun closeDeviceCleanup() {
        deviceCleanupJob?.cancel()
        deviceCleanupJob = null
        _deviceCleanup.update { it.copy(open = false, loading = false) }
    }

    fun refreshDeviceCleanup() {
        if (_deviceCleanup.value.loading) return
        _deviceCleanup.update { it.copy(loading = true, error = null) }
        deviceCleanupJob = viewModelScope.launch {
            runCatching { loadDeviceCleanupSnapshot() }.fold(
                onSuccess = { result ->
                    _deviceCleanup.update {
                        it.copy(
                            loading = false,
                            snapshot = result.snapshot,
                            error = result.standardScanError,
                        )
                    }
                },
                onFailure = { error ->
                    if (error is CancellationException) throw error
                    _deviceCleanup.update { it.copy(loading = false, error = error.message ?: "Programų nuskaityti nepavyko") }
                },
            )
        }
    }

    fun forceStopApplication(packageName: String) {
        if (_deviceCleanup.value.loading) return
        _deviceCleanup.update { it.copy(loading = true, error = null) }
        deviceCleanupJob = viewModelScope.launch {
            runCatching { graph.privilegedApps.forceStop(packageName) }.fold(
                onSuccess = {
                    _deviceCleanup.update { it.copy(loading = false) }
                    message("Programa sustabdyta")
                    refreshDeviceCleanup()
                },
                onFailure = { error ->
                    if (error is CancellationException) throw error
                    _deviceCleanup.update {
                        it.copy(loading = false, error = error.message ?: "Programos sustabdyti nepavyko")
                    }
                },
            )
        }
    }

    private suspend fun loadDeviceCleanupSnapshot(): DeviceCleanupLoadResult {
        val standard = runCatching { graph.deviceCleanup.scan() }
        standard.exceptionOrNull()?.let { if (it is CancellationException) throw it }
        val privilegedAvailable = graph.advancedAccess.state.value.connected
        val privileged = if (privilegedAvailable) runCatching { graph.privilegedApps.listRunningApps() } else null
        privileged?.exceptionOrNull()?.let { if (it is CancellationException) throw it }
        val snapshot = standard.getOrElse {
            DeviceCleanupSnapshot(
                usageAccessGranted = graph.deviceCleanup.hasUsageAccess(),
                unusedApps = emptyList(),
                cachedApps = emptyList(),
                scannedApps = 0,
                cacheSizesAvailable = false,
                usageHistoryAvailable = false,
            )
        }
        return DeviceCleanupLoadResult(
            snapshot = snapshot.copy(
                runningApps = privileged?.getOrNull()?.apps.orEmpty(),
                privilegedAppAccessAvailable = privilegedAvailable,
                privilegedAppAccessError = privileged?.exceptionOrNull()?.message,
                runningAppsTruncated = privileged?.getOrNull()?.truncated == true,
            ),
            standardScanError = standard.exceptionOrNull()?.message?.takeIf(String::isNotBlank)
                ?: standard.exceptionOrNull()?.let { "Programų nuskaityti nepavyko" },
        )
    }

    fun openUsageAccessSettings() {
        runCatching {
            getApplication<Application>().startActivity(
                Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }.onFailure { message(it.message ?: "Naudojimo prieigos nustatymų atidaryti nepavyko", true) }
    }

    fun openApplicationSettings(packageName: String) {
        runCatching {
            getApplication<Application>().startActivity(
                com.affilemanager.app.cleanup.ApplicationActions.settingsIntent(packageName),
            )
        }.onFailure { applicationActionError("Programos nustatymų atidaryti nepavyko") }
    }

    fun requestApplicationUninstall(packageName: String) {
        runCatching {
            getApplication<Application>().startActivity(
                com.affilemanager.app.cleanup.ApplicationActions.uninstallIntent(packageName),
            )
        }.onFailure { applicationActionError("Programos šalinimo lango atidaryti nepavyko") }
    }

    private fun applicationActionError(text: String) {
        if (_deviceCleanup.value.open) _deviceCleanup.update { it.copy(error = text) }
        else message(text, true)
    }

    fun openTagFromHome(tag: String) {
        _section.value = AppSection.ANALYZE
        val searchRoots = _roots.value.map(StorageRoot::path).distinct().ifEmpty { listOf(initialPrimaryPath) }
        search(SearchFilters(tags = setOf(tag)), searchRoots)
    }

    fun toggleFileCategorySelection(path: String) {
        _fileCategory.update { state ->
            val selected = state.selectedPaths.toMutableSet()
            if (!selected.add(path)) selected.remove(path)
            state.copy(selectedPaths = selected)
        }
    }

    fun toggleAllFileCategoryEntries(visiblePaths: Set<String>) {
        _fileCategory.update { state ->
            val allSelected = visiblePaths.isNotEmpty() && visiblePaths.all(state.selectedPaths::contains)
            state.copy(selectedPaths = if (allSelected) state.selectedPaths - visiblePaths else state.selectedPaths + visiblePaths)
        }
    }

    fun clearFileCategorySelection() {
        _fileCategory.update { it.copy(selectedPaths = emptySet()) }
    }

    fun copyFileCategorySelection(move: Boolean, append: Boolean = false) {
        val paths = _fileCategory.value.selectedPaths.toList()
        if (paths.isEmpty()) return
        if (setLocalClipboard(paths, move, append)) clearFileCategorySelection()
    }

    fun trashFileCategorySelection() {
        val state = _fileCategory.value
        if (state.category == null || state.category == FileCategory.INSTALLED_APPS) return
        val paths = state.selectedPaths.toList()
        if (paths.isEmpty()) return
        graph.operationManager.submit("Keliama į šiukšlinę") {
            graph.trash.moveToTrash(paths, this)
            clearFileCategorySelection()
            refreshFileCategory()
        }.onFailure { message(it.message ?: "Operacijos pradėti nepavyko", true) }
    }

    fun uninstallSelectedInstalledApp() {
        val state = _fileCategory.value
        if (state.category != FileCategory.INSTALLED_APPS) return
        val selected = state.entries.filter { it.absolutePath in state.selectedPaths }
        if (selected.size != 1) {
            message("Pasirinkite vieną programą, kurią norite pašalinti", true)
            return
        }
        val packageName = selected.single().packageName
        if (packageName.isNullOrBlank()) {
            message("Programos paketo nustatyti nepavyko", true)
            return
        }
        runCatching {
            getApplication<Application>().startActivity(
                com.affilemanager.app.cleanup.ApplicationActions.uninstallIntent(packageName),
            )
        }.onSuccess {
            clearFileCategorySelection()
        }.onFailure { message(it.message ?: "Programos šalinimo lango atidaryti nepavyko", true) }
    }

    fun launchInstalledApp(entry: FileEntry) {
        runCatching {
            val context = getApplication<Application>()
            val intent = context.packageManager.getLaunchIntentForPackage(requireNotNull(entry.packageName))
                ?: throw IllegalStateException("Ši programa neturi paleidimo lango")
            context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }.onFailure { message(it.message ?: "Programos atidaryti nepavyko", true) }
    }

    fun exportSelectedInstalledApps(destinationUri: Uri) {
        val state = _fileCategory.value
        if (state.category != FileCategory.INSTALLED_APPS) return
        val selected = state.entries.filter { it.absolutePath in state.selectedPaths }
        if (selected.isEmpty()) return
        runCatching {
            getApplication<Application>().contentResolver.takePersistableUriPermission(
                destinationUri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
            )
        }
        graph.operationManager.submit("Išsaugomos įdiegtos programos") {
            graph.fileCategories.exportInstalledApps(selected, destinationUri.toString(), graph.safFiles, this)
            clearFileCategorySelection()
        }.onFailure { message(it.message ?: "Programų išsaugojimo pradėti nepavyko", true) }
    }

    fun paste(
        panel: PanelId,
        conflictPolicy: ConflictPolicy = ConflictPolicy.KEEP_BOTH,
        verification: TransferVerification = TransferVerification.SIZE,
        failurePolicy: TransferFailurePolicy = TransferFailurePolicy.STOP,
    ) {
        val clipboard = _clipboard.value ?: return
        val destination = panelFlow(panel).value.path
        val moving = clipboard.mode == ClipboardMode.MOVE
        if (clipboard.source == ClipboardSource.PRIVILEGED) {
            graph.operationManager.submit("Kopijuojama iš apsaugotos Android vietos") {
                val result = graph.privilegedFiles.copyToLocal(
                    sourcePaths = clipboard.paths,
                    destinationDirectory = File(destination),
                    move = moving,
                    conflictPolicy = conflictPolicy,
                    operation = this,
                )
                note("Nukopijuota: ${result.copiedRoots} · praleista: ${result.skippedRoots}")
                if (moving && result.skippedRoots == 0) {
                    _clipboard.value = null
                    _afClipboard.value = null
                }
                refreshPanel(panel)
                refreshRecentFiles()
                if (_advancedBrowser.value.open) refreshAdvancedBrowser()
            }.onFailure { message(it.message ?: "Operacijos pradėti nepavyko", true) }
            return
        }
        viewModelScope.launch {
            graph.durableTransfers.createAndSubmit(
                sourcePaths = clipboard.paths,
                destinationPath = destination,
                move = moving,
                conflictPolicy = conflictPolicy,
                verification = verification,
                failurePolicy = if (moving) TransferFailurePolicy.STOP else failurePolicy,
            ).onSuccess {
                if (moving) {
                    _clipboard.value = null
                    _afClipboard.value = null
                }
                message("Patvarus planas išsaugotas ir įtrauktas į operacijų eilę")
            }.onFailure { message(it.message ?: "Operacijos plano sukurti nepavyko", true) }
        }
    }

    fun moveSelectionToTrash(panel: PanelId) {
        val requestedState = panelFlow(panel).value
        val selected = requestedState.selectedPaths.toList()
        if (selected.isEmpty()) return
        graph.operationManager.submit("Keliama į šiukšlinę") {
            graph.trash.moveToTrash(selected, this)
            clearSelection(panel)
            if (panelFlow(panel).value.path == requestedState.path) refreshPanel(panel)
            refreshTrash()
        }.onFailure { message(it.message ?: "Operacijos pradėti nepavyko", true) }
    }

    fun moveLocalPathsToTrash(paths: Collection<String>) {
        val selected = runCatching { paths.asSequence().map { path ->
            FileSystemRules.nonSymbolicSource(File(path))
        }.filter(File::exists).map(File::getAbsolutePath).distinct().take(10_001).toList() }
            .getOrElse { message(it.message ?: "Simbolinė nuoroda nepalaikoma", true); return }
        if (selected.isEmpty()) return
        if (selected.size > 10_000) {
            message("Vienu metu galima tvarkyti iki 10 000 elementų", true)
            return
        }
        graph.operationManager.submit("Keliama į šiukšlinę") {
            graph.trash.moveToTrash(selected, this)
            refreshRecentFiles()
            refreshTrash()
            refreshPanel(PanelId.LEFT)
            refreshPanel(PanelId.RIGHT)
        }.onFailure { message(it.message ?: "Operacijos pradėti nepavyko", true) }
    }

    fun deleteSelectionPermanently(panel: PanelId) {
        val requestedState = panelFlow(panel).value
        val selected = requestedState.selectedPaths.toList()
        if (selected.isEmpty()) return
        graph.operationManager.submit("Trinama visam laikui") {
            graph.localFileOperator.deletePermanently(selected, this)
            clearSelection(panel)
            if (panelFlow(panel).value.path == requestedState.path) refreshPanel(panel)
        }.onFailure { message(it.message ?: "Operacijos pradėti nepavyko", true) }
    }

    fun createDirectory(panel: PanelId, name: String) {
        viewModelScope.launch {
            graph.localFiles.createDirectory(panelFlow(panel).value.path, name).fold(
                onSuccess = { created ->
                    runCatching { graph.recentFiles.recordAdded(created.absolutePath) }
                        .onFailure { message(it.message ?: "Naujausių failų įrašo išsaugoti nepavyko", true) }
                    refreshPanel(panel)
                    refreshRecentFiles()
                },
                onFailure = { message(it.message ?: "Aplanko sukurti nepavyko", true) },
            )
        }
    }

    fun createFile(panel: PanelId, name: String) {
        viewModelScope.launch {
            graph.localFiles.createEmptyFile(panelFlow(panel).value.path, name).fold(
                onSuccess = { created ->
                    runCatching { graph.recentFiles.recordAdded(created.absolutePath) }
                        .onFailure { message(it.message ?: "Naujausių failų įrašo išsaugoti nepavyko", true) }
                    refreshPanel(panel)
                    refreshRecentFiles()
                },
                onFailure = { message(it.message ?: "Failo sukurti nepavyko", true) },
            )
        }
    }

    fun rename(panel: PanelId, path: String, name: String) {
        viewModelScope.launch {
            graph.localFiles.rename(path, name).fold(
                onSuccess = { renamed ->
                    runCatching { graph.recentFiles.record(renamed.absolutePath) }
                    clearSelection(panel)
                    refreshPanel(panel)
                    refreshRecentFiles()
                },
                onFailure = { message(it.message ?: "Pervadinti nepavyko", true) },
            )
        }
    }

    fun beginBatchRename(paths: List<String>) {
        val sources = paths.distinct()
        if (sources.isEmpty()) return
        if (sources.size > com.affilemanager.app.operations.BatchRenameEngine.MAX_RENAME_ITEMS) {
            message("Vienu metu galima pervadinti iki ${com.affilemanager.app.operations.BatchRenameEngine.MAX_RENAME_ITEMS} elementų", true)
            return
        }
        _batchRename.value = BatchRenameUiState(open = true, sourcePaths = sources, running = true)
        scheduleBatchRenamePreview(immediate = true)
    }

    fun updateBatchRenameSpec(spec: BatchRenameSpec) {
        _batchRename.update { it.copy(spec = spec, preview = null, running = true, error = null) }
        scheduleBatchRenamePreview(immediate = false)
    }

    fun closeBatchRename() {
        batchRenamePreviewJob?.cancel()
        _batchRename.value = BatchRenameUiState()
    }

    fun executeBatchRename() {
        val preview = _batchRename.value.preview ?: return
        if (!preview.canExecute) return
        graph.operationManager.submit("Masinis pervadinimas") {
            val undo = graph.batchRename.execute(preview, this)
            _renameUndo.value = undo
            _leftPanel.update { it.copy(selectedPaths = emptySet()) }
            _rightPanel.update { it.copy(selectedPaths = emptySet()) }
            rerunSearchIfVisible()
            message(
                "Pervadinta: ${undo.items.size}",
                action = UiMessageAction.UNDO_BATCH_RENAME,
            )
        }.onSuccess {
            closeBatchRename()
        }.onFailure { message(it.message ?: "Pervadinimo pradėti nepavyko", true) }
    }

    fun undoBatchRename() {
        val undo = _renameUndo.value ?: return
        graph.operationManager.submit("Atšaukiamas masinis pervadinimas") {
            graph.batchRename.undo(undo, this)
            _renameUndo.value = null
            rerunSearchIfVisible()
            message("Pervadinimas atšauktas")
        }.onFailure { message(it.message ?: "Atšaukimo pradėti nepavyko", true) }
    }

    fun open(entry: FileEntry) = open(entry, null)
    fun openNearbyTransferEntry(entry: FileEntry) {
        if (entry.absolutePath.startsWith("content://")) openExternalUri(entry.absolutePath.toUri(), null)
        else open(entry)
    }
    fun openWidgetMedia(entry: FileEntry, playback: InitialMediaPlayback) = open(entry, playback)
    private fun open(entry: FileEntry, playback: InitialMediaPlayback?, advancedOrigin: Boolean = false) {
        cancelArchiveUnlock()
        if (entry.kind != EntryKind.ARCHIVE) archivePasswords.clear()
        if (entry.isDirectory) {
            if (shouldOpenWithAdvancedAccess(entry.absolutePath)) {
                openAdvancedBrowser(entry.absolutePath)
                return
            }
            if (!entry.isReadable) {
                message("Įjunkite Root arba Shizuku root prieigą skiltyje Daugiau", true)
                return
            }
            viewModelScope.launch {
                runCatching { graph.recentFiles.record(entry.absolutePath) }
                    .onSuccess { refreshRecentFiles() }
                    .onFailure { message(it.message ?: "Naujausių failų įrašo išsaugoti nepavyko", true) }
            }
            _section.value = AppSection.FILES
            navigate(_activePanel.value, entry.absolutePath)
            return
        }
        runCatching { _recents.value = graph.navigation.recordRecent(entry.absolutePath) }
            .onFailure { message(it.message ?: "Istorijos įrašyti nepavyko", true) }
        viewModelScope.launch {
            runCatching { graph.recentFiles.record(entry.absolutePath) }
                .onSuccess { refreshRecentFiles() }
                .onFailure { message(it.message ?: "Naujausių failų įrašo išsaugoti nepavyko", true) }
        }
        viewModelScope.launch {
            if (entry.extension == "afvault") {
                runCatching { graph.fileVault.inspect(entry.file) }
                    .onSuccess { _preview.value = PreviewTarget.Vault(entry, it) }
                    .onFailure { message(it.message ?: "Saugyklos perskaityti nepavyko", true) }
                return@launch
            }
            when (entry.kind) {
                com.affilemanager.app.model.EntryKind.ARCHIVE -> openArchivePreview(PreviewTarget.Archive(entry, emptyList()))
                else -> {
                    val directlyExposed = withContext(Dispatchers.IO) { canExposeLocalPreview(entry.file) }
                    if (directlyExposed) _preview.value = PreviewTarget.LocalFile(entry, playback, advancedOrigin)
                    else graph.privilegedFiles.stageForPreview(entry).fold(
                        onSuccess = { cached -> _preview.value = PreviewTarget.PrivilegedFile(entry, cached, localOrigin = true, playbackStart = playback) },
                        onFailure = { message(it.message ?: "Failo atidaryti nepavyko", true) },
                    )
                }
            }
        }
    }

    private fun canExposeLocalPreview(file: File): Boolean = runCatching {
        androidx.core.content.FileProvider.getUriForFile(
            getApplication(), "${getApplication<Application>().packageName}.files", file,
        )
    }.isSuccess

    fun canNavigatePreviewMedia(target: PreviewTarget): Boolean = when (target) {
        is PreviewTarget.LocalFile -> localMediaCandidates(target.entry).size > 1
        is PreviewTarget.RemoteFile -> remoteMediaCandidates(target.remote).size > 1
        else -> false
    }

    fun backgroundMediaPlaylist(target: PreviewTarget): List<com.affilemanager.app.media.BackgroundMediaItem> {
        if (target !is PreviewTarget.LocalFile || target.entry.kind !in setOf(EntryKind.AUDIO, EntryKind.VIDEO)) return emptyList()
        val entries = localMediaCandidates(target.entry)
        if (entries.size > 256) return emptyList()
        val items = entries.map { com.affilemanager.app.media.BackgroundMediaItem(Uri.fromFile(it.file).toString(), it.name.take(512)) }
        return items.takeIf { values -> values.sumOf { it.uri.length + it.title.length } <= 128 * 1024 }.orEmpty()
    }

    fun navigatePreviewMedia(delta: Int) {
        if (delta == 0) return
        if (_fileEditState.value.hasUnsavedChanges || _fileEditState.value.saving || _fileEditState.value.modifying) {
            message("Pirmiausia išsaugokite arba atmeskite redagavimo pakeitimus", true)
            return
        }
        when (val target = _preview.value) {
            is PreviewTarget.LocalFile -> {
                val next = MediaNavigationRules.next(
                    localMediaCandidates(target.entry),
                    target.entry.absolutePath,
                    delta,
                    FileEntry::absolutePath,
                ) ?: return
                open(next, null, target.advancedOrigin)
            }
            is PreviewTarget.RemoteFile -> {
                val next = MediaNavigationRules.next(
                    remoteMediaCandidates(target.remote),
                    target.remote.path,
                    delta,
                    RemoteEntry::path,
                ) ?: return
                openRemoteEntry(next)
            }
            else -> Unit
        }
    }

    private fun localMediaCandidates(current: FileEntry): List<FileEntry> {
        val category = _fileCategory.value
        val source = if (category.open && category.entries.any { it.absolutePath == current.absolutePath }) {
            category.entries
        } else {
            panelFlow(_activePanel.value).value.entries
        }
        return source.filter { entry ->
            !entry.isDirectory && entry.kind == current.kind && entry.kind in setOf(EntryKind.IMAGE, EntryKind.AUDIO, EntryKind.VIDEO)
        }
    }

    private fun remoteMediaCandidates(current: RemoteEntry): List<RemoteEntry> {
        val kind = FileSystemRules.detectKind(current.name, mimeType = null, isDirectory = false)
        if (kind !in setOf(EntryKind.IMAGE, EntryKind.AUDIO, EntryKind.VIDEO)) return emptyList()
        return visibleRemoteEntries(_networkState.value).filter { entry ->
            !entry.directory && FileSystemRules.detectKind(entry.name, mimeType = null, isDirectory = false) == kind
        }
    }

    fun prepareFileEdit() = prepareFileEdit(openAsText = false)

    fun prepareFileAsText() = prepareFileEdit(openAsText = true)

    private fun prepareFileEdit(openAsText: Boolean) {
        val target = _preview.value ?: return
        if (
            target is PreviewTarget.Archive ||
            target is PreviewTarget.RemoteArchive ||
            target is PreviewTarget.ArchiveEntry ||
            target is PreviewTarget.Vault
        ) return
        val source = target.previewSource()
        val context = getApplication<Application>()
        val mimeType = source.mimeType(context)
        if (openAsText && !target.canOpenAsText(source, mimeType)) return
        val existing = _fileEditState.value
        if (existing.sourceKey == source.key && (existing.session != null || existing.preparing)) return

        val requestId = ++fileEditRequestId
        fileEditJob?.cancel()
        val previousSession = existing.session
        val temporaryDownload = source is PreviewSource.Remote || source is PreviewSource.Privileged
        _fileEditState.value = FileEditUiState(
            sourceKey = source.key,
            temporaryDownload = temporaryDownload,
            preparing = true,
        )
        fileEditJob = viewModelScope.launch {
            var prepared: EditSession? = null
            try {
                withContext(Dispatchers.IO) { graph.editSessions.discard(previousSession) }
                val internalTextEditor = openAsText || EditabilityRules.supportsInternalText(source.name, mimeType, source.kind)
                val origin = when (target) {
                    is PreviewTarget.LocalFile -> if (target.advancedOrigin) {
                        advancedEditOrigin(target.entry, locallyReadable = true)
                    } else EditOrigin.Local(target.entry.absolutePath, target.entry.isWritable)
                    is PreviewTarget.TrashFile -> EditOrigin.Local(target.entry.absolutePath, target.entry.isWritable)
                    is PreviewTarget.ContentFile -> EditOrigin.Content(target.entry.uri, target.entry.isWritable)
                    is PreviewTarget.RemoteFile -> EditOrigin.Remote(
                        profileId = target.profileId,
                        connectionName = target.connectionName,
                        path = target.remote.path,
                    )
                    is PreviewTarget.PrivilegedFile -> if (target.localOrigin) {
                        EditOrigin.Local(target.entry.absolutePath, target.entry.isWritable)
                    } else EditOrigin.Privileged(target.entry.absolutePath, target.entry.isWritable)
                    is PreviewTarget.ArchiveEntry,
                    is PreviewTarget.Archive,
                    is PreviewTarget.RemoteArchive,
                    is PreviewTarget.Vault,
                    -> error("Šio peržiūros tipo tiesiogiai redaguoti negalima")
                }
                prepared = withContext(Dispatchers.IO) {
                    when (source) {
                        is PreviewSource.Content -> graph.editSessions.prepareFromStream(
                            sourceKey = source.key,
                            displayName = source.name,
                            mimeType = mimeType,
                            origin = origin,
                            expectedSizeBytes = source.sizeBytes,
                            modifiedAtMillis = source.modifiedAtMillis,
                            internalTextEditor = internalTextEditor,
                            openSource = { source.openInputStream(context) },
                        )
                        else -> graph.editSessions.prepareFromFile(
                            sourceKey = source.key,
                            displayName = source.name,
                            mimeType = mimeType,
                            sourceFile = requireNotNull(source.localFile) { "Source file is not available" },
                            origin = origin,
                            modifiedAtMillis = source.modifiedAtMillis,
                            internalTextEditor = internalTextEditor,
                        )
                    }.copy(requiresPlainTextValidation = openAsText)
                }
                val document = if (internalTextEditor) withContext(Dispatchers.IO) {
                    graph.editSessions.readTextDocument(requireNotNull(prepared))
                } else null
                if (_preview.value !== target) {
                    withContext(Dispatchers.IO) { graph.editSessions.discard(prepared) }
                    return@launch
                }
                _fileEditState.value = FileEditUiState(
                    sourceKey = source.key,
                    temporaryDownload = temporaryDownload,
                    session = prepared,
                    text = document?.text,
                    stagedText = document?.text,
                    encoding = document?.encoding,
                    stagedEncoding = document?.encoding,
                    lineEnding = document?.lineEnding,
                    stagedLineEnding = document?.lineEnding,
                    status = if (internalTextEditor) "Paruošta redaguoti" else "Redaguojama kopija paruošta",
                )
                if (source is PreviewSource.Remote) {
                    val removed = withContext(Dispatchers.IO) { remotePreviewCache.discard(source.cachedFile) }
                    if (!removed) message("Laikinos pradinio failo kopijos pašalinti nepavyko", true)
                }
                if (source is PreviewSource.Privileged) {
                    val removed = withContext(Dispatchers.IO) { graph.privilegedFiles.discardPreview(source.cachedFile) }
                    if (!removed) message("Laikinos pradinio failo kopijos pašalinti nepavyko", true)
                }
            } catch (cancelled: CancellationException) {
                withContext(NonCancellable + Dispatchers.IO) { graph.editSessions.discard(prepared) }
                throw cancelled
            } catch (error: Throwable) {
                withContext(Dispatchers.IO) { graph.editSessions.discard(prepared) }
                _fileEditState.value = FileEditUiState(
                    sourceKey = source.key,
                    temporaryDownload = temporaryDownload,
                    error = error.message ?: "Nepavyko paruošti redaguojamos kopijos",
                )
            } finally {
                if (fileEditRequestId == requestId) fileEditJob = null
            }
        }
    }

    private suspend fun advancedEditOrigin(entry: FileEntry, locallyReadable: Boolean): EditOrigin {
        // A directly readable advanced preview still needs the privileged writer
        // when the original belongs to another UID. Keep preview/delete routing intact.
        val appOwned = locallyReadable && withContext(Dispatchers.IO) {
            try {
                android.system.Os.stat(entry.absolutePath).st_uid == android.os.Process.myUid()
            } catch (error: android.system.ErrnoException) {
                throw IllegalStateException("Source file is not available", error)
            }
        }
        return if (appOwned) EditOrigin.Local(entry.absolutePath, entry.isWritable)
        else EditOrigin.Privileged(entry.absolutePath, entry.isWritable)
    }

    fun updateEditText(text: String) {
        _fileEditState.update { state ->
            if (state.session?.usesInternalTextEditor != true || state.saving || state.modifying) state
            else state.copy(
                text = text,
                textChanged = text != state.stagedText,
                status = null,
                error = null,
                conflict = null,
                saveAsConflict = null,
            )
        }
    }

    fun updateEditEncoding(encoding: TextEncoding) {
        _fileEditState.update { state ->
            if (state.session?.usesInternalTextEditor != true || state.saving || state.modifying) state
            else state.copy(encoding = encoding, status = null, error = null, conflict = null, saveAsConflict = null)
        }
    }

    fun updateEditLineEnding(lineEnding: LineEnding) {
        _fileEditState.update { state ->
            if (state.session?.usesInternalTextEditor != true || state.saving || state.modifying) state
            else state.copy(lineEnding = lineEnding, status = null, error = null, conflict = null, saveAsConflict = null)
        }
    }

    fun saveFileEdit(forceOverwrite: Boolean = false) {
        val snapshot = _fileEditState.value
        if (snapshot.session == null || snapshot.saving || snapshot.preparing || snapshot.modifying) return
        if (snapshot.exportOnly) {
            _fileEditState.update { it.copy(error = "Medijos rezultatą išsaugokite kaip naują failą") }
            return
        }
        val requestId = ++fileEditRequestId
        fileEditJob?.cancel()
        _fileEditState.update { it.copy(saving = true, status = null, error = null, conflict = null, saveAsConflict = null) }
        fileEditJob = viewModelScope.launch {
            try {
                var session = requireNotNull(snapshot.session)
                if (session.usesInternalTextEditor && (snapshot.textChanged || snapshot.formatChanged)) {
                    val text = requireNotNull(snapshot.text) { "Editor content is unavailable" }
                    val encoding = requireNotNull(snapshot.encoding) { "Editor encoding is unavailable" }
                    val lineEnding = requireNotNull(snapshot.lineEnding) { "Editor line ending is unavailable" }
                    session = withContext(Dispatchers.IO) {
                        graph.editSessions.stageText(session, text, encoding, lineEnding)
                    }
                    _fileEditState.update { current ->
                        if (current.session?.id == session.id) {
                            current.copy(
                                session = session,
                                stagedText = text,
                                stagedEncoding = encoding,
                                stagedLineEnding = lineEnding,
                                textChanged = false,
                            )
                        } else current
                    }
                } else {
                    session = withContext(Dispatchers.IO) { graph.editSessions.refreshWorking(session) }
                }

                val result = when (session.origin) {
                    is EditOrigin.Local -> withContext(Dispatchers.IO) {
                        graph.editSessions.saveLocal(session, forceOverwrite).also { result ->
                            if (result is EditSaveResult.Saved) graph.sharedStorageIndex.changed(listOf(File(session.origin.path)))
                        }
                    }
                    is EditOrigin.Content -> withContext(Dispatchers.IO) {
                        saveContentOrigin(session, forceOverwrite)
                    }
                    is EditOrigin.Remote -> saveRemoteOrigin(session, forceOverwrite)
                    is EditOrigin.Privileged -> withContext(Dispatchers.IO) {
                        graph.privilegedFiles.saveOrigin(session, forceOverwrite)
                    }
                }
                when (result) {
                    is EditSaveResult.Conflict -> _fileEditState.update { current ->
                        if (current.session?.id == session.id) {
                            current.copy(
                                session = session,
                                saving = false,
                                conflict = result.details,
                                closeAfterSave = false,
                                status = null,
                                error = null,
                            )
                        } else current
                    }
                    is EditSaveResult.Saved -> {
                        val saved = withContext(Dispatchers.IO) {
                            graph.editSessions.markOriginSaved(session, result.revision)
                        }
                        val completionStatus = result.warning ?: "Išsaugota pradinėje vietoje"
                        var shouldClose = false
                        _fileEditState.update { current ->
                            if (current.session?.id == session.id) {
                                shouldClose = EditSessionLifecycleRules.closeAfterSuccessfulSave(
                                    temporaryDownload = current.temporaryDownload,
                                    closeRequested = current.closeAfterSave,
                                )
                                current.copy(
                                    session = saved,
                                    saving = false,
                                    textChanged = false,
                                    stagedEncoding = current.encoding,
                                    stagedLineEnding = current.lineEnding,
                                    conflict = null,
                                    saveAsConflict = null,
                                    closeAfterSave = false,
                                    status = completionStatus,
                                    error = null,
                                )
                            } else current
                        }
                        if (shouldClose) {
                            message(completionStatus)
                            fileEditJob = null
                            closePreviewImmediately()
                        }
                        when (session.origin) {
                            is EditOrigin.Local -> {
                                refreshPanel(PanelId.LEFT)
                                refreshPanel(PanelId.RIGHT)
                                refreshAdvancedBrowser(session.origin.path)
                            }
                            is EditOrigin.Remote -> refreshRemoteAfterEdit(session.origin.profileId, session.origin.path)
                            is EditOrigin.Privileged -> refreshAdvancedBrowser()
                            is EditOrigin.Content -> Unit
                        }
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                _fileEditState.update {
                    it.copy(saving = false, closeAfterSave = false, error = error.message ?: "Failo išsaugoti nepavyko")
                }
            } finally {
                if (fileEditRequestId == requestId) fileEditJob = null
            }
        }
    }

    fun saveFileEditAs(destination: Uri) {
        val snapshot = _fileEditState.value
        if (snapshot.session == null || snapshot.saving || snapshot.preparing || snapshot.modifying) return
        val requestId = ++fileEditRequestId
        fileEditJob?.cancel()
        _fileEditState.update { it.copy(saving = true, status = null, error = null, conflict = null, saveAsConflict = null) }
        fileEditJob = viewModelScope.launch {
            try {
                var session = requireNotNull(snapshot.session)
                if (session.usesInternalTextEditor && (snapshot.textChanged || snapshot.formatChanged)) {
                    val text = requireNotNull(snapshot.text) { "Editor content is unavailable" }
                    val encoding = requireNotNull(snapshot.encoding) { "Editor encoding is unavailable" }
                    val lineEnding = requireNotNull(snapshot.lineEnding) { "Editor line ending is unavailable" }
                    session = withContext(Dispatchers.IO) {
                        graph.editSessions.stageText(session, text, encoding, lineEnding)
                    }
                } else {
                    session = withContext(Dispatchers.IO) { graph.editSessions.refreshWorking(session) }
                }
                val verified = withContext(Dispatchers.IO) { writeContentDestination(session, destination) }
                require(session.workingRevision.hasSameContent(verified)) { "Išsaugotos kopijos patikra nepavyko" }
                val saved = withContext(Dispatchers.IO) {
                    graph.editSessions.rebaseOrigin(
                        session = session,
                        destination = EditDestination.Content(
                            destination.toString(),
                            contentDisplayName(destination) ?: session.displayName,
                        ),
                        savedRevision = verified,
                    )
                }
                val completionStatus = "Išsaugota pasirinktoje vietoje"
                var shouldClose = false
                _fileEditState.update { current ->
                    if (current.session?.id == session.id) {
                        shouldClose = EditSessionLifecycleRules.closeAfterSuccessfulSave(
                            temporaryDownload = current.temporaryDownload,
                            closeRequested = current.closeAfterSave,
                        )
                        current.copy(
                            session = saved,
                            saving = false,
                            stagedText = current.text,
                            stagedEncoding = current.encoding,
                            stagedLineEnding = current.lineEnding,
                            textChanged = false,
                            conflict = null,
                            saveAsConflict = null,
                            closeAfterSave = false,
                            status = "Išsaugota pasirinktoje vietoje; tai dabar aktyvus failas",
                            error = null,
                        )
                    } else current
                }
                if (shouldClose) {
                    message(completionStatus)
                    fileEditJob = null
                    closePreviewImmediately()
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                _fileEditState.update {
                    it.copy(saving = false, closeAfterSave = false, error = error.message ?: "Kopijos išsaugoti nepavyko")
                }
            } finally {
                if (fileEditRequestId == requestId) fileEditJob = null
            }
        }
    }

    fun saveFileEditAsLocal(
        directoryPath: String,
        requestedName: String,
        policy: EditExistingPolicy = EditExistingPolicy.ASK,
    ) {
        val destination = runCatching {
            val name = EditDestinationRules.validateFileName(requestedName)
            EditDestination.Local(File(File(directoryPath).canonicalFile, name).absolutePath)
        }.getOrElse { error ->
            _fileEditState.update { it.copy(error = error.message ?: "Netinkamas failo vardas") }
            return
        }
        saveFileEditAsDestination(destination, policy)
    }

    fun saveFileEditAsRemote(
        directoryPath: String,
        requestedName: String,
        policy: EditExistingPolicy = EditExistingPolicy.ASK,
    ) {
        val profile = _networkState.value.connectedProfile
        if (profile == null || remoteClient == null) {
            _fileEditState.update { it.copy(error = "Prieš išsaugodami serveryje prisijunkite prie serverio") }
            return
        }
        val destination = runCatching {
            val name = EditDestinationRules.validateFileName(requestedName)
            EditDestination.Remote(
                profileId = profile.id,
                connectionName = profile.name,
                path = RemotePath.join(directoryPath, name),
            )
        }.getOrElse { error ->
            _fileEditState.update { it.copy(error = error.message ?: "Netinkamas failo vardas") }
            return
        }
        saveFileEditAsDestination(destination, policy)
    }

    fun resolveFileEditSaveAsConflict(policy: EditExistingPolicy) {
        require(policy != EditExistingPolicy.ASK) { "Choose replace or keep both" }
        val destination = _fileEditState.value.saveAsConflict?.destination ?: return
        _fileEditState.update { it.copy(saveAsConflict = null) }
        saveFileEditAsDestination(destination, policy)
    }

    fun dismissFileEditSaveAsConflict() {
        _fileEditState.update { it.copy(saveAsConflict = null) }
    }

    suspend fun listRemoteDirectoryForEdit(path: String): Result<List<RemoteEntry>> {
        val client = remoteClient ?: return Result.failure(IllegalStateException("Server connection is not active"))
        return runCatching { graph.remoteEdits.listDirectories(client, path) }
    }

    private fun saveFileEditAsDestination(destination: EditDestination, policy: EditExistingPolicy) {
        val snapshot = _fileEditState.value
        if (snapshot.session == null || snapshot.saving || snapshot.preparing || snapshot.modifying) return
        val requestId = ++fileEditRequestId
        fileEditJob?.cancel()
        _fileEditState.update {
            it.copy(saving = true, status = null, error = null, conflict = null, saveAsConflict = null)
        }
        fileEditJob = viewModelScope.launch {
            try {
                var session = requireNotNull(snapshot.session)
                if (session.usesInternalTextEditor && (snapshot.textChanged || snapshot.formatChanged)) {
                    val text = requireNotNull(snapshot.text) { "Editor content is unavailable" }
                    val encoding = requireNotNull(snapshot.encoding) { "Editor encoding is unavailable" }
                    val lineEnding = requireNotNull(snapshot.lineEnding) { "Editor line ending is unavailable" }
                    session = withContext(Dispatchers.IO) {
                        graph.editSessions.stageText(session, text, encoding, lineEnding)
                    }
                } else {
                    session = withContext(Dispatchers.IO) { graph.editSessions.refreshWorking(session) }
                }

                val result = when (destination) {
                    is EditDestination.Local -> withContext(Dispatchers.IO) {
                        val target = File(destination.path)
                        graph.editSessions.saveLocalAs(
                            session = session,
                            directoryPath = requireNotNull(target.parentFile).absolutePath,
                            requestedName = target.name,
                            policy = policy,
                        ).also { saved ->
                            if (saved is EditSaveAsResult.Saved) {
                                val actual = saved.destination as EditDestination.Local
                                graph.sharedStorageIndex.changed(listOf(File(actual.path)))
                            }
                        }
                    }
                    is EditDestination.Remote -> {
                        val connection = activeRemoteConnection
                        require(connection?.profile?.id == destination.profileId) {
                            "Vėl prisijunkite prie ${destination.connectionName}"
                        }
                        graph.remoteEdits.saveAs(
                            session = session,
                            client = requireNotNull(connection).client,
                            profileId = destination.profileId,
                            connectionName = destination.connectionName,
                            directoryPath = RemotePath.normalize("${destination.path}/.."),
                            requestedName = destination.displayName,
                            policy = policy,
                        )
                    }
                    is EditDestination.Content -> error("Content destinations use the Android document picker")
                }

                when (result) {
                    is EditSaveAsResult.Conflict -> _fileEditState.update { current ->
                        if (current.session?.id == session.id) {
                            current.copy(
                                session = session,
                                saving = false,
                                stagedText = current.text,
                                stagedEncoding = current.encoding,
                                stagedLineEnding = current.lineEnding,
                                textChanged = false,
                                saveAsConflict = result.details,
                                closeAfterSave = false,
                            )
                        } else current
                    }
                    is EditSaveAsResult.Saved -> {
                        val saved = withContext(Dispatchers.IO) {
                            graph.editSessions.rebaseOrigin(session, result.destination, result.revision)
                        }
                        val completionStatus = result.warning ?: "Išsaugota kaip ${result.destination.label}"
                        var shouldClose = false
                        _fileEditState.update { current ->
                            if (current.session?.id == session.id) {
                                shouldClose = EditSessionLifecycleRules.closeAfterSuccessfulSave(
                                    temporaryDownload = current.temporaryDownload,
                                    closeRequested = current.closeAfterSave,
                                )
                                current.copy(
                                    session = saved,
                                    saving = false,
                                    stagedText = current.text,
                                    stagedEncoding = current.encoding,
                                    stagedLineEnding = current.lineEnding,
                                    textChanged = false,
                                    conflict = null,
                                    saveAsConflict = null,
                                    closeAfterSave = false,
                                    status = result.warning ?: "Išsaugota kaip ${result.destination.label}; tai dabar aktyvus failas",
                                    error = null,
                                )
                            } else current
                        }
                        when (result.destination) {
                            is EditDestination.Local -> {
                                refreshPanel(PanelId.LEFT)
                                refreshPanel(PanelId.RIGHT)
                            }
                            is EditDestination.Remote -> refreshRemoteAfterEdit(result.destination.profileId, result.destination.path)
                            is EditDestination.Content -> Unit
                        }
                        if (shouldClose) {
                            message(completionStatus)
                            fileEditJob = null
                            closePreviewImmediately()
                        }
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                _fileEditState.update {
                    it.copy(saving = false, closeAfterSave = false, error = error.message ?: "Failo išsaugoti nepavyko")
                }
            } finally {
                if (fileEditRequestId == requestId) fileEditJob = null
            }
        }
    }

    fun refreshSignatureLibrary() {
        runSignatureLibraryOperation("Išsaugotų parašų įkelti nepavyko") {
            graph.signatureLibrary.load()
        }
    }

    fun saveSignature(name: String, drawing: SignatureDrawing) {
        runSignatureLibraryOperation("Parašo išsaugoti nepavyko") {
            graph.signatureLibrary.save(name, drawing)
        }
    }

    fun deleteSavedSignature(id: String) {
        runSignatureLibraryOperation("Parašo pašalinti nepavyko") {
            graph.signatureLibrary.delete(id)
        }
    }

    private fun runSignatureLibraryOperation(
        failureMessage: String,
        operation: () -> List<SavedSignature>,
    ) {
        if (signatureLibraryJob?.isActive == true) return
        _signatureLibrary.update { it.copy(loading = true, error = null) }
        signatureLibraryJob = viewModelScope.launch {
            try {
                val items = withContext(Dispatchers.IO) { operation() }
                _signatureLibrary.value = SignatureLibraryUiState(items = items)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Throwable) {
                _signatureLibrary.update { it.copy(loading = false, error = failureMessage) }
            } finally {
                signatureLibraryJob = null
            }
        }
    }

    fun applyPdfVisualSignature(
        drawing: SignatureDrawing,
        placement: PdfSignaturePlacement,
    ) {
        val snapshot = _fileEditState.value
        val session = snapshot.session ?: return
        if (snapshot.saving || snapshot.preparing || snapshot.modifying) return
        if (!session.displayName.endsWith(".pdf", ignoreCase = true) && session.mimeType != "application/pdf") {
            _fileEditState.update { it.copy(error = "Pasirašyti galima tik PDF failą") }
            return
        }
        val requestId = ++fileEditRequestId
        fileEditJob?.cancel()
        _fileEditState.update {
            it.copy(
                modifyingPdf = true,
                status = "Parašas įrašomas į privačią darbinę kopiją…",
                error = null,
                conflict = null,
                saveAsConflict = null,
            )
        }
        fileEditJob = viewModelScope.launch {
            try {
                val refreshed = withContext(Dispatchers.IO) {
                    graph.editSessions.transformWorking(session) { source, destination ->
                        graph.pdfSignatures.apply(source, destination, drawing, placement)
                    }
                }
                _fileEditState.update { current ->
                    if (current.session?.id == session.id) {
                        current.copy(
                            session = refreshed,
                            modifyingPdf = false,
                            status = "Matomas parašas pridėtas. Pasirinkite Išsaugoti arba Išsaugoti kaip.",
                            error = null,
                        )
                    } else current
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                _fileEditState.update { current ->
                    if (current.session?.id == session.id) {
                        current.copy(
                            modifyingPdf = false,
                            status = null,
                            error = error.message ?: "Parašo pridėti nepavyko",
                        )
                    } else current
                }
            } finally {
                if (fileEditRequestId == requestId) fileEditJob = null
            }
        }
    }

    /** The editor hands off an owned, verified export, not an arbitrary file path from an Intent. */
    fun acceptMediaExport(result: MediaExportFile): Boolean {
        val snapshot = _fileEditState.value
        val session = snapshot.session ?: return false
        val context = getApplication<Application>()
        if (snapshot.saving || snapshot.preparing || snapshot.modifying ||
            !MediaExportEngine.ownedFile(context, result.file) || result.sourceFile.canonicalFile != session.workingFile.canonicalFile ||
            result.sourceSha256 != session.workingRevision.sha256) return false
        val requestId = ++fileEditRequestId
        fileEditJob?.cancel()
        _fileEditState.update { it.copy(modifyingMedia = true, error = null, status = null, conflict = null, saveAsConflict = null) }
        fileEditJob = viewModelScope.launch {
            try {
                val jobContext = coroutineContext
                val refreshed = withContext(Dispatchers.IO) {
                    graph.editSessions.transformWorking(session) { _, destination ->
                        result.file.inputStream().use { input -> destination.outputStream().use { output ->
                            val buffer = ByteArray(64 * 1024); var bytes = 0L
                            while (true) {
                                jobContext.ensureActive()
                                val count = input.read(buffer); if (count < 0) break
                                bytes += count; require(bytes <= com.affilemanager.app.editing.EditLimits.MAX_FILE_BYTES)
                                output.write(buffer, 0, count)
                            }
                        } }
                    }.copy(displayName = result.displayName, mimeType = result.format.mimeType, usesInternalTextEditor = false)
                }
                _fileEditState.update { if (it.session?.id == session.id) it.copy(session = refreshed, exportOnly = true,
                    modifyingMedia = false, status = "Medija paruošta. Pasirinkite Išsaugoti kaip.", error = null) else it }
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (failure: Throwable) {
                _fileEditState.update { if (it.session?.id == session.id) it.copy(modifyingMedia = false,
                    error = failure.message ?: "Medijos konvertuoti nepavyko", status = null) else it }
            } finally {
                try { withContext(NonCancellable + Dispatchers.IO) { if (MediaExportEngine.ownedFile(context, result.file)) result.file.delete() } }
                finally { if (fileEditRequestId == requestId) {
                    fileEditJob = null
                    _fileEditState.update { if (it.session?.id == session.id) it.copy(modifyingMedia = false) else it }
                } }
            }
        }
        return true
    }

    fun refreshFileEditAfterExternalEditor() {
        val snapshot = _fileEditState.value
        val session = snapshot.session ?: return
        if (snapshot.saving || snapshot.preparing || snapshot.modifying) return
        val requestId = ++fileEditRequestId
        fileEditJob?.cancel()
        _fileEditState.update { it.copy(preparing = true, status = null, error = null) }
        fileEditJob = viewModelScope.launch {
            try {
                val refreshed = withContext(Dispatchers.IO) { graph.editSessions.refreshWorking(session) }
                val refreshedDocument = if (session.usesInternalTextEditor) withContext(Dispatchers.IO) {
                    graph.editSessions.readTextDocument(refreshed)
                } else null
                val refreshedText = refreshedDocument?.text ?: snapshot.text
                _fileEditState.update { current ->
                    if (current.session?.id == session.id) {
                        current.copy(
                            session = refreshed,
                            text = refreshedText,
                            stagedText = refreshedText,
                            encoding = refreshedDocument?.encoding ?: current.encoding,
                            stagedEncoding = refreshedDocument?.encoding ?: current.stagedEncoding,
                            lineEnding = refreshedDocument?.lineEnding ?: current.lineEnding,
                            stagedLineEnding = refreshedDocument?.lineEnding ?: current.stagedLineEnding,
                            textChanged = false,
                            preparing = false,
                            status = if (refreshed.workingRevision.hasSameContent(session.workingRevision)) {
                                "Išorinis redaktorius uždarytas nepakeitus turinio"
                            } else {
                                "Išorinio redaktoriaus pakeitimus galima išsaugoti"
                            },
                            error = null,
                        )
                    } else current
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                _fileEditState.update {
                    it.copy(preparing = false, error = error.message ?: "Redaguotos kopijos perskaityti nepavyko")
                }
            } finally {
                if (fileEditRequestId == requestId) fileEditJob = null
            }
        }
    }

    fun dismissFileEditConflict() {
        _fileEditState.update { it.copy(conflict = null) }
    }

    private fun shouldOpenWithAdvancedAccess(path: String): Boolean {
        if (!graph.advancedAccess.state.value.connected) return false
        val primary = Environment.getExternalStorageDirectory().absolutePath.trimEnd('/')
        return listOf("$primary/Android/data", "$primary/Android/obb").any { protectedRoot ->
            path == protectedRoot || path.startsWith("$protectedRoot/")
        }
    }

    fun mergeFileEditConflict() {
        val snapshot = _fileEditState.value
        val session = snapshot.session ?: return
        val origin = session.origin as? EditOrigin.Remote ?: run {
            message("Trijų versijų sujungimas dabar galimas nuotoliniams teksto failams", true)
            return
        }
        if (!session.usesInternalTextEditor || snapshot.conflict == null || snapshot.saving || snapshot.modifying) return
        val profile = _networkState.value.connectedProfile
        val client = remoteClient
        if (profile?.id != origin.profileId || client == null) {
            message("Prieš sujungdami vėl prisijunkite prie ${origin.connectionName}", true)
            return
        }
        val requestId = ++fileEditRequestId
        fileEditJob?.cancel()
        _fileEditState.update { it.copy(saving = true, status = "Lyginamos trys versijos…", error = null) }
        fileEditJob = viewModelScope.launch {
            try {
                val encoding = snapshot.encoding ?: TextEncoding.UTF8
                val base = withContext(Dispatchers.IO) { graph.editSessions.readBaseTextDocument(session, encoding) }
                val yours = withContext(Dispatchers.IO) { graph.editSessions.readTextDocument(session, encoding) }
                val current = graph.remoteEdits.readCurrentText(session, client, encoding)
                    ?: throw IllegalStateException("The current remote file no longer exists")
                val merge = withContext(Dispatchers.Default) {
                    graph.textMerge.merge(base.text, yours.text, current.document.text)
                }
                val rebased = withContext(Dispatchers.IO) {
                    graph.editSessions.rebaseAfterMerge(session, current.revision, current.document)
                }
                _fileEditState.update { state ->
                    if (state.session?.id != session.id) state else state.copy(
                        session = rebased,
                        text = merge.text,
                        textChanged = merge.text != yours.text,
                        saving = false,
                        conflict = null,
                        status = if (merge.clean) {
                            "Pakeitimai sujungti. Peržiūrėkite ir išsaugokite rezultatą."
                        } else {
                            "Redaktoriuje pažymėta konfliktų: ${merge.conflicts.size}. Išspręskite žymeklius ir išsaugokite."
                        },
                        error = null,
                    )
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                _fileEditState.update {
                    it.copy(saving = false, error = error.message ?: "Trijų versijų sujungimas nepavyko")
                }
            } finally {
                if (fileEditRequestId == requestId) fileEditJob = null
            }
        }
    }

    fun openAfWorkflowCenter(tab: AfWorkflowTab = AfWorkflowTab.PLANS) {
        _afWorkflowUi.update { it.copy(open = true, tab = tab, error = null) }
        viewModelScope.launch(Dispatchers.IO) { runCatching { graph.workflows.refresh() } }
    }

    fun closeAfWorkflowCenter() {
        _afWorkflowUi.value = AfWorkflowUiState()
    }

    fun startAfPlanFromClipboard(destinationPanel: PanelId? = null, remoteDestination: Boolean = false, documentDestination: Boolean = false) {
        val clipboard = _afClipboard.value
        if (clipboard == null || clipboard.sources.isEmpty()) {
            message("Pirmiausia nukopijuokite failus, tada atverkite „Įklijuoti į kelias vietas“", true)
            return
        }
        val destinations = buildList {
            destinationPanel?.let { panel ->
                add(AfDestinationRef(AfLocationRef.local(panelFlow(panel).value.path)))
            }
            if (remoteDestination) {
                val profile = _networkState.value.connectedProfile
                if (profile != null) {
                    add(AfDestinationRef(AfLocationRef.remote(profile.id, profile.name, _networkState.value.path)))
                }
            }
            if (documentDestination) {
                _safBrowser.value.currentUri?.let { add(AfDestinationRef(AfLocationRef.document(it))) }
            }
        }
        _afWorkflowUi.value = AfWorkflowUiState(
            open = true,
            tab = AfWorkflowTab.PLANS,
            name = "AF Plan ${System.currentTimeMillis()}",
            sources = clipboard.sources,
            destinations = destinations,
            deleteSourcesAfterVerifiedCopies = clipboard.moveAfterVerifiedCopies,
            verification = if (clipboard.moveAfterVerifiedCopies) TransferVerification.SHA256 else TransferVerification.SIZE,
        )
    }

    fun editAfPlan(plan: AfPlanDefinition) {
        _afWorkflowUi.value = AfWorkflowUiState(
            open = true,
            tab = AfWorkflowTab.PLANS,
            editingPlanId = plan.id,
            name = plan.name,
            sources = plan.sources,
            destinations = plan.destinations,
            conflictPolicy = plan.conflictPolicy,
            verification = plan.verification,
            failurePolicy = plan.failurePolicy,
            deleteSourcesAfterVerifiedCopies = plan.deleteSourcesAfterVerifiedCopies,
            fileManagerTransfer = plan.fileManagerTransfer,
        )
    }

    fun newAfPlanDraft() {
        val sources = _afClipboard.value?.sources.orEmpty()
        _afWorkflowUi.update {
            AfWorkflowUiState(
                open = true,
                tab = AfWorkflowTab.PLANS,
                name = if (sources.isEmpty()) "" else "AF Plan ${System.currentTimeMillis()}",
                sources = sources,
                deleteSourcesAfterVerifiedCopies = _afClipboard.value?.moveAfterVerifiedCopies == true,
            )
        }
    }

    fun setAfWorkflowTab(tab: AfWorkflowTab) {
        _afWorkflowUi.update { it.copy(tab = tab, error = null, undoPreview = null) }
    }

    fun setAfPlanName(name: String) = _afWorkflowUi.update {
        it.copy(name = name.take(AfWorkflowLimits.MAX_NAME_LENGTH), preview = null, error = null)
    }

    fun setAfPlanConflictPolicy(policy: ConflictPolicy) = _afWorkflowUi.update {
        it.copy(
            conflictPolicy = policy,
            failurePolicy = if (policy == ConflictPolicy.REPLACE) TransferFailurePolicy.STOP else it.failurePolicy,
            preview = null,
            error = null,
        )
    }

    fun setAfPlanVerification(verification: TransferVerification) = _afWorkflowUi.update {
        it.copy(verification = verification, preview = null, error = null)
    }

    fun setAfPlanFailurePolicy(policy: TransferFailurePolicy) = _afWorkflowUi.update {
        it.copy(
            failurePolicy = if (it.conflictPolicy == ConflictPolicy.REPLACE) TransferFailurePolicy.STOP else policy,
            preview = null,
            error = null,
        )
    }

    fun setAfPlanDeleteSources(enabled: Boolean) = _afWorkflowUi.update {
        it.copy(
            deleteSourcesAfterVerifiedCopies = enabled,
            failurePolicy = if (enabled) TransferFailurePolicy.STOP else it.failurePolicy,
            preview = null,
            error = null,
        )
    }

    fun addActiveLocalAfDestination() {
        addAfDestination(AfDestinationRef(AfLocationRef.local(activePanelState().path)))
    }

    fun addCurrentRemoteAfDestination() {
        val profile = _networkState.value.connectedProfile
        if (profile == null) {
            message("Prieš pridėdami dabartinį serverio aplanką prisijunkite prie serverio", true)
            return
        }
        addAfDestination(AfDestinationRef(AfLocationRef.remote(profile.id, profile.name, _networkState.value.path)))
    }

    fun removeAfDestination(index: Int) = _afWorkflowUi.update { state ->
        if (index !in state.destinations.indices) state
        else state.copy(destinations = state.destinations.filterIndexed { itemIndex, _ -> itemIndex != index }, preview = null)
    }

    fun removeAfSource(index: Int) = _afWorkflowUi.update { state ->
        if (index !in state.sources.indices) state
        else state.copy(sources = state.sources.filterIndexed { itemIndex, _ -> itemIndex != index }, preview = null)
    }

    fun toggleAfDestinationRequired(index: Int) = _afWorkflowUi.update { state ->
        if (index !in state.destinations.indices) state else state.copy(
            destinations = state.destinations.mapIndexed { itemIndex, destination ->
                if (itemIndex == index) destination.copy(required = !destination.required) else destination
            },
            preview = null,
        )
    }

    fun previewAfPlan() {
        val snapshot = _afWorkflowUi.value
        if (snapshot.working) return
        val plan = runCatching { snapshot.toPlanDefinition() }.getOrElse { error ->
            _afWorkflowUi.update { it.copy(error = error.message ?: "AF planas neužbaigtas") }
            return
        }
        _afWorkflowUi.update { it.copy(working = true, preview = null, error = null) }
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { graph.workflows.preview(plan) }
                .onSuccess { preview -> _afWorkflowUi.update { it.copy(working = false, preview = preview, error = null) } }
                .onFailure { error -> _afWorkflowUi.update { it.copy(working = false, error = error.message ?: "AF plano peržiūra nepavyko") } }
        }
    }

    fun saveAfPlan() {
        val snapshot = _afWorkflowUi.value
        if (snapshot.working) return
        val plan = runCatching { snapshot.toPlanDefinition() }.getOrElse { error ->
            _afWorkflowUi.update { it.copy(error = error.message ?: "AF planas neužbaigtas") }
            return
        }
        _afWorkflowUi.update { it.copy(working = true, error = null) }
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { graph.workflows.savePlan(plan) }
                .onSuccess { saved ->
                    _afWorkflowUi.update { it.copy(working = false, editingPlanId = saved.id, error = null) }
                    message("AF planas išsaugotas")
                }
                .onFailure { error -> _afWorkflowUi.update { it.copy(working = false, error = error.message ?: "AF plano išsaugoti nepavyko") } }
        }
    }

    fun runAfPlan() {
        val snapshot = _afWorkflowUi.value
        val preview = snapshot.preview ?: run {
            _afWorkflowUi.update { it.copy(error = "Prieš vykdydami peržiūrėkite AF planą") }
            return
        }
        if (!preview.canRun || snapshot.working) return
        _afWorkflowUi.update { it.copy(working = true, error = null) }
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val saved = if (preview.plan.fileManagerTransfer && snapshot.editingPlanId == null) preview.plan
                    else graph.workflows.savePlan(preview.plan)
                val fresh = graph.workflows.preview(saved)
                require(AfPreflightFingerprint.create(fresh) == AfPreflightFingerprint.create(preview)) {
                    "Po peržiūros failai pasikeitė; peržiūrėkite atnaujintą planą"
                }
                graph.workflows.submit(fresh)
            }.onSuccess {
                _afWorkflowUi.update { it.copy(working = false, editingPlanId = preview.plan.id, error = null) }
                message("AF planas įtrauktas į operacijų eilę")
            }.onFailure { error ->
                _afWorkflowUi.update { it.copy(working = false, error = error.message ?: "AF plano paleisti nepavyko") }
            }
        }
    }

    fun removeAfPlan(id: String) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { graph.workflows.removePlan(id) }
                .onFailure { message(it.message ?: "AF plano pašalinti nepavyko", true) }
        }
    }

    fun setAfTimelineQuery(query: String) = _afWorkflowUi.update { it.copy(timelineQuery = query.take(240)) }

    fun selectAfReceipt(id: String?) = _afWorkflowUi.update {
        it.copy(selectedReceiptId = id, undoPreview = null, error = null)
    }

    fun previewAfUndo(receiptId: String) {
        _afWorkflowUi.update { it.copy(working = true, undoPreview = null, error = null) }
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { graph.workflows.previewUndo(receiptId) }
                .onSuccess { preview -> _afWorkflowUi.update { it.copy(working = false, undoPreview = preview) } }
                .onFailure { error -> _afWorkflowUi.update { it.copy(working = false, error = error.message ?: "Atšaukimo peržiūra nepavyko") } }
        }
    }

    fun runAfUndo() {
        val state = _afWorkflowUi.value
        val receiptId = state.selectedReceiptId ?: return
        val preview = state.undoPreview ?: return
        graph.workflows.submitUndo(receiptId, preview)
            .onSuccess {
                _afWorkflowUi.update { it.copy(undoPreview = null, selectedReceiptId = null) }
                message("Saugus atšaukimas įtrauktas į operacijų eilę")
            }
            .onFailure { error -> _afWorkflowUi.update { it.copy(error = error.message ?: "Atšaukimo paleisti nepavyko") } }
    }

    fun createAfAutomation(
        plan: AfPlanDefinition,
        name: String,
        schedule: AfAutomationSchedule,
        unmeteredOnly: Boolean,
        chargingOnly: Boolean,
    ) {
        require(schedule != AfAutomationSchedule.MANUAL_ONLY) { "Pasirinkite automatinį tvarkaraštį" }
        val approved = _afWorkflowUi.value.automationPreview
        if (approved == null || approved.plan.id != plan.id || !approved.canRun) {
            _afWorkflowUi.update { it.copy(error = "Pirmiausia peržiūrėkite automatikos planą") }
            return
        }
        _afWorkflowUi.update { it.copy(working = true, error = null) }
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val preview = graph.workflows.preview(plan.copy(verification = TransferVerification.SHA256))
                require(com.affilemanager.app.workflow.AfAutomationPolicy.blocker(preview) == null) {
                    com.affilemanager.app.workflow.AfAutomationPolicy.blocker(preview)
                        ?: "AF plano peržiūroje yra kliūčių"
                }
                require(AfPreflightFingerprint.create(preview) == AfPreflightFingerprint.create(approved)) {
                    "Failai pasikeitė po peržiūros; peržiūrėkite automatikos planą iš naujo"
                }
                val rule = graph.workflows.saveAutomation(
                    AfAutomationRule(
                        name = name,
                        planId = plan.id,
                        enabled = true,
                        schedule = schedule,
                        unmeteredOnly = unmeteredOnly,
                        chargingOnly = chargingOnly,
                    ),
                )
                graph.workflows.approveAutomationPreview(rule.id, preview)
            }.onSuccess {
                _afWorkflowUi.update { it.copy(working = false, automationPreview = null, error = null) }
                message("Automatika išsaugota su dabartine peržiūra")
            }.onFailure { error -> _afWorkflowUi.update { it.copy(working = false, error = error.message ?: "Automatikos išsaugoti nepavyko") } }
        }
    }

    fun previewAfAutomation(plan: AfPlanDefinition) {
        if (_afWorkflowUi.value.working) return
        _afWorkflowUi.update { it.copy(working = true, automationPreview = null, error = null) }
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { graph.workflows.preview(plan.copy(verification = TransferVerification.SHA256)) }
                .onSuccess { preview ->
                    val blocker = com.affilemanager.app.workflow.AfAutomationPolicy.blocker(preview)
                    val reviewed = if (blocker == null || blocker in preview.blockers) preview
                    else preview.copy(blockers = (preview.blockers + blocker).distinct())
                    _afWorkflowUi.update { it.copy(working = false, automationPreview = reviewed, error = null) }
                }
                .onFailure { error ->
                    _afWorkflowUi.update {
                        it.copy(working = false, error = error.message ?: "Automatikos plano peržiūra nepavyko")
                    }
                }
        }
    }

    fun clearAfAutomationPreview() = _afWorkflowUi.update {
        it.copy(automationPreview = null, error = null)
    }

    fun setAfAutomationEnabled(rule: AfAutomationRule, enabled: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { graph.workflows.saveAutomation(rule.copy(enabled = enabled)) }
                .onFailure { message(it.message ?: "Automatikos atnaujinti nepavyko", true) }
        }
    }

    fun removeAfAutomation(id: String) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { graph.workflows.removeAutomation(id) }
                .onFailure { message(it.message ?: "Automatikos pašalinti nepavyko", true) }
        }
    }

    fun afReceiptJson(receiptId: String): String = graph.workflows.exportReceiptJson(receiptId)
    fun afReceiptText(receiptId: String): String = graph.workflows.exportReceiptText(receiptId)

    fun clearAfClipboard() {
        _afClipboard.value = null
        _clipboard.value = null
        _remoteClipboard.value = null
    }

    fun copyArchiveEntryToSet(entryPath: String) {
        val target = _preview.value as? PreviewTarget.Archive ?: run {
            message("Į AF planą galima pridėti tik vietinio archyvo įrašą", true)
            return
        }
        val source = runCatching {
            AfSourceRef(
                location = AfLocationRef.local(target.file.absolutePath),
                displayName = entryPath.trim('/').substringAfterLast('/').ifBlank {
                    target.file.name.substringBeforeLast('.', target.file.name)
                },
                kind = AfSourceKind.ARCHIVE_ENTRY,
                archiveEntryPath = entryPath,
            ).normalized()
        }.getOrElse { error ->
            message(error.message ?: "Archyvo įrašo pridėti nepavyko", true)
            return
        }
        val existing = _afClipboard.value
        if (existing?.moveAfterVerifiedCopies == true) {
            message("Archyvo įrašų negalima pridėti prie iškirpimo rinkinio", true)
            return
        }
        val merged = ClipboardMergeRules.merge(
            existing = existing?.sources.orEmpty(),
            additional = listOf(source),
            maximum = AfWorkflowLimits.MAX_SOURCE_ROOTS,
            key = { item -> "${item.kind}:${item.location.identityKey()}:${item.archiveEntryPath.orEmpty()}" },
        )
        _afClipboard.value = AfClipboardState(merged.items)
        _clipboard.value = null
        _remoteClipboard.value = null
        message(if (merged.addedCount > 0) "Archyvo įrašas pridėtas prie kopijavimo rinkinio" else "Archyvo įrašas jau yra kopijavimo rinkinyje")
    }

    private fun addAfDestination(destination: AfDestinationRef) {
        _afWorkflowUi.update { state ->
            if (state.destinations.any { it.location.identityKey() == destination.location.identityKey() }) {
                state.copy(error = "Ši paskirtis jau yra AF plane")
            } else if (state.destinations.size >= AfWorkflowLimits.MAX_DESTINATIONS) {
                state.copy(error = "Pasiekta AF plano paskirčių riba")
            } else {
                state.copy(destinations = state.destinations + destination, preview = null, error = null)
            }
        }
    }

    private fun AfWorkflowUiState.toPlanDefinition(): AfPlanDefinition = AfPlanDefinition(
        id = editingPlanId ?: UUID.randomUUID().toString(),
        name = name,
        sources = sources,
        destinations = destinations,
        conflictPolicy = conflictPolicy,
        verification = verification,
        failurePolicy = if (deleteSourcesAfterVerifiedCopies) TransferFailurePolicy.STOP else failurePolicy,
        deleteSourcesAfterVerifiedCopies = deleteSourcesAfterVerifiedCopies,
        fileManagerTransfer = fileManagerTransfer,
    ).normalized()

    fun closePreview() {
        if (_fileEditState.value.modifying) {
            return
        } else if (_fileEditState.value.saving) {
            _fileEditState.update { it.copy(closeAfterSave = true) }
        } else if (_fileEditState.value.hasUnsavedChanges) {
            _fileEditState.update { it.copy(confirmDiscard = true) }
        } else {
            closePreviewImmediately()
        }
    }

    fun keepEditing() {
        _fileEditState.update { it.copy(confirmDiscard = false) }
    }

    fun discardFileEditAndClose() {
        closePreviewImmediately()
    }

    fun openExternalUri(uri: Uri, mimeType: String?) {
        when (uri.scheme) {
            "file" -> {
                val path = uri.path
                if (path.isNullOrBlank()) {
                    message("Failo kelias nepateiktas", true)
                    return
                }
                runCatching { File(path).canonicalFile }
                    .onSuccess { file ->
                        if (file.isFile && file.canRead()) open(graph.localFiles.toEntry(file))
                        else message("Failas nepasiekiamas", true)
                    }
                    .onFailure { message(it.message ?: "Failas nepasiekiamas", true) }
            }
            "content" -> viewModelScope.launch {
                graph.contentFiles.describe(uri, mimeType).fold(
                    onSuccess = { _preview.value = PreviewTarget.ContentFile(it) },
                    onFailure = { message(it.message ?: "Failo atidaryti nepavyko", true) },
                )
            }
            else -> message("Šio tipo nuoroda nepalaikoma", true)
        }
    }

    fun extractArchive(file: FileEntry, destinationDirectory: String, password: CharArray? = null) {
        val secret = password ?: archivePasswords.borrow(file.file)
        val fallbackName = getApplication<Application>().appString(R.string.generated_extracted_name)
        val destinationRoot = runCatching { File(destinationDirectory).canonicalFile }.getOrElse {
            secret?.fill('\u0000')
            message(it.message ?: "Paskirties katalogas nepasiekiamas", true)
            return
        }
        if (!destinationRoot.isDirectory || !destinationRoot.canWrite()) {
            secret?.fill('\u0000')
            message("Paskirties katalogas neleidžia rašyti", true)
            return
        }
        val destination = FileSystemRules.keepBothTarget(
            File(destinationRoot, ArchiveMutationRules.extractionBaseName(file.name, fallbackName)),
        )
        val staging = File(destinationRoot, ".af-extract-${UUID.randomUUID()}")
        graph.operationManager.submit("Išpakuojamas ${file.name}") {
            try {
                graph.archives.extract(
                    archiveFile = file.file,
                    destinationDirectory = staging,
                    password = secret,
                    operation = this,
                    fallbackExtractedName = fallbackName,
                )
                require(!destination.exists() && staging.renameTo(destination)) { "Išpakavimo užbaigti nepavyko" }
                message("Archyvas išpakuotas į ${destination.absolutePath}")
                closePreview()
                refreshPanel(_activePanel.value)
            } finally {
                secret?.fill('\u0000')
                if (staging.exists()) staging.deleteRecursively()
            }
        }.onFailure {
            secret?.fill('\u0000')
            message(it.message ?: "Išpakavimo pradėti nepavyko", true)
        }
    }

    fun createArchive(
        panel: PanelId,
        name: String,
        format: ArchiveFormat,
        password: CharArray? = null,
        sourcePaths: Collection<String>? = null,
        compressionLevel: Int = ArchiveCompressionRules.DEFAULT_LEVEL,
        maxOutputBytes: Long? = null,
    ) {
        val state = panelFlow(panel).value
        val createEmpty = sourcePaths != null && sourcePaths.isEmpty()
        val requestedPaths = (sourcePaths ?: state.selectedPaths).distinct()
        if (requestedPaths.isEmpty() && !createEmpty) {
            password?.fill('\u0000')
            message("Nepasirinkta failų", true)
            return
        }
        if (createEmpty && password != null) {
            password.fill('\u0000')
            message("Tuščias archyvas negali būti užšifruotas", true)
            return
        }
        val availableByPath = state.entries.associateBy(FileEntry::absolutePath)
        val selectedEntries = requestedPaths.mapNotNull(availableByPath::get)
        if (selectedEntries.size != requestedPaths.size || selectedEntries.any { !it.isReadable || !it.file.exists() }) {
            password?.fill('\u0000')
            message("Kai kurie pasirinkti failai nebepasiekiami", true)
            return
        }
        val validatedName = FileSystemRules.validateFileName(name).getOrElse { error ->
            password?.fill('\u0000')
            message(error.message ?: "Netinkamas archyvo pavadinimas", true)
            return
        }
        val suffix = when (format) {
            ArchiveFormat.ZIP -> ".zip"
            ArchiveFormat.SEVEN_Z -> ".7z"
            ArchiveFormat.TAR -> ".tar"
            ArchiveFormat.TAR_GZ -> ".tar.gz"
            else -> ""
        }
        val fileName = if (validatedName.lowercase().endsWith(suffix)) validatedName else validatedName + suffix
        FileSystemRules.validateFileName(fileName).getOrElse { error ->
            password?.fill('\u0000')
            message(error.message ?: "Netinkamas archyvo pavadinimas", true)
            return
        }
        val directory = runCatching { File(state.path).canonicalFile }.getOrElse { error ->
            password?.fill('\u0000')
            message(error.message ?: "Aplankas nepasiekiamas", true)
            return
        }
        val requestedOutput = runCatching { File(directory, fileName).canonicalFile }.getOrElse { error ->
            password?.fill('\u0000')
            message(error.message ?: "Netinkamas archyvo pavadinimas", true)
            return
        }
        if (requestedOutput.parentFile != directory || !FileSystemRules.isContained(directory, requestedOutput)) {
            password?.fill('\u0000')
            message("Netinkamas archyvo pavadinimas", true)
            return
        }
        val output = FileSystemRules.keepBothTarget(requestedOutput)
        val sources = selectedEntries.map(FileEntry::file)
        val validatedCompressionLevel = runCatching { ArchiveCompressionRules.validated(compressionLevel) }.getOrElse { error ->
            password?.fill('\u0000')
            message(error.message ?: "Netinkamas suspaudimo lygis", true)
            return
        }
        graph.operationManager.submit("Kuriamas ${output.name}") {
            graph.archives.create(
                format = format,
                outputFile = output,
                sources = sources,
                password = password,
                operation = this,
                compressionLevel = validatedCompressionLevel,
                maxOutputBytes = maxOutputBytes,
            )
        }.onSuccess { clearSelection(panel) }
            .onFailure {
                password?.fill('\u0000')
                message(it.message ?: "Archyvo kūrimo pradėti nepavyko", true)
            }
    }

    suspend fun loadFileSelectionInfo(paths: Collection<String>): Result<FileSelectionSummary> = runCatching {
        graph.fileSelectionInfo.scan(paths)
    }

    fun encryptFile(file: FileEntry, passphrase: CharArray) {
        graph.operationManager.submit("Šifruojamas ${file.name}") {
            val destination = FileSystemRules.keepBothTarget(File(file.file.parentFile, "${file.name}.afvault"))
            graph.fileVault.encrypt(file.file, destination, passphrase, this)
        }.onFailure { message(it.message ?: "Šifravimo pradėti nepavyko", true) }
    }

    fun inspectVault(file: FileEntry) {
        viewModelScope.launch {
            runCatching { graph.fileVault.inspect(file.file) }
                .onSuccess { _preview.value = PreviewTarget.Vault(file, it) }
                .onFailure { message(it.message ?: "Saugyklos perskaityti nepavyko", true) }
        }
    }

    fun decryptVault(file: FileEntry, passphrase: CharArray) {
        graph.operationManager.submit("Iššifruojamas ${file.name}") {
            graph.fileVault.decrypt(file.file, file.file.parentFile ?: return@submit, passphrase, this)
        }.onSuccess { closePreview() }
            .onFailure { message(it.message ?: "Iššifravimo pradėti nepavyko", true) }
    }

    fun search(filters: SearchFilters, roots: List<String> = listOf(activePanelState().path)) {
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            _searchState.value = SearchUiState(filters = filters, roots = roots, running = true)
            try {
                val taggedPaths = if (filters.tags.isEmpty()) null else graph.fileTags.pathsWithAll(filters.tags)
                val pathPredicate: (FileEntry) -> Boolean = { entry ->
                    taggedPaths == null || entry.absolutePath in taggedPaths
                }
                val result = graph.fileCategories.searchIndexed(roots, filters, pathPredicate)
                    ?: graph.search.search(roots, filters, pathPredicate)
                _searchState.value = SearchUiState(
                    filters = filters,
                    roots = roots,
                    results = result.entries,
                    scannedEntries = result.scannedEntries,
                    truncated = result.truncated,
                    running = false,
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                _searchState.value = SearchUiState(filters = filters, roots = roots, running = false, error = error.message)
            }
        }
    }

    fun cancelSearch() {
        searchJob?.cancel()
        searchJob = null
        _searchState.update { it.copy(running = false, error = null) }
    }

    fun toggleSearchSelection(path: String) {
        _searchState.update { state ->
            val selection = state.selectedPaths.toMutableSet()
            if (!selection.add(path)) selection.remove(path)
            state.copy(selectedPaths = selection)
        }
    }

    fun clearSearchSelection() {
        _searchState.update { it.copy(selectedPaths = emptySet()) }
    }

    fun selectAllSearchResults() {
        _searchState.update { it.copy(selectedPaths = it.results.map(FileEntry::absolutePath).toSet()) }
    }

    fun copySearchSelection(move: Boolean) {
        val selected = orderedSearchSelection()
        if (selected.isEmpty()) return
        if (setLocalClipboard(selected, move = move, append = false)) clearSearchSelection()
    }

    fun addSearchSelectionToClipboard() {
        val selected = orderedSearchSelection()
        if (selected.isEmpty()) return
        if (setLocalClipboard(selected, move = false, append = true)) clearSearchSelection()
    }

    fun trashSearchSelection() {
        val selected = orderedSearchSelection()
        if (selected.isEmpty()) return
        graph.operationManager.submit("Keliama į šiukšlinę") {
            graph.trash.moveToTrash(selected, this)
            clearSearchSelection()
            rerunSearchIfVisible()
        }.onFailure { message(it.message ?: "Operacijos pradėti nepavyko", true) }
    }

    fun trashDuplicateCopies(paths: List<String>) {
        val selected = paths.distinct()
        if (selected.isEmpty()) return
        if (selected.size > 10_000) {
            message("Vienu metu galima tvarkyti iki 10 000 dublikatų", true)
            return
        }
        val analysisSnapshot = _analysisState.value
        graph.operationManager.submit("Dublikatų kopijos keliamos į šiukšlinę") {
            graph.trash.moveToTrash(selected, this)
            viewModelScope.launch { reanalyze(analysisSnapshot) }
        }.onFailure { message(it.message ?: "Dublikatų tvarkymo pradėti nepavyko", true) }
    }

    fun batchRenameSearchSelection() {
        beginBatchRename(orderedSearchSelection())
    }

    fun revealSearchResult(entry: FileEntry) {
        val panel = _activePanel.value
        val parent = entry.file.parentFile ?: return
        _section.value = AppSection.FILES
        navigate(panel, parent.absolutePath)
        panelFlow(panel).update { it.copy(selectedPaths = setOf(entry.absolutePath)) }
    }

    fun analyze(path: String = activePanelState().path) {
        startAnalysis(listOf(path), allStorage = false)
    }

    fun refreshAnalysis() {
        val state = _analysisState.value
        if (state.rootPaths.isEmpty() && state.rootPath == null) analyze() else reanalyze(state)
    }

    fun analyzeEntries(paths: Collection<String>) {
        val limit = com.affilemanager.app.search.FileSearchEngine.MAX_ANALYSIS_ROOTS
        val requested = paths.asSequence()
            .mapNotNull { path -> runCatching { File(path).canonicalFile }.getOrNull() }
            .filter(File::exists)
            .distinctBy(File::getAbsolutePath)
            .sortedBy { it.absolutePath.length }
            .toList()
        val compact = requested.filter { candidate ->
            requested.none { parent ->
                parent != candidate && FileSystemRules.isContained(parent, candidate)
            }
        }
        if (compact.isEmpty()) {
            message("Nepasirinkta paieškos vieta", true)
            return
        }
        if (compact.size > limit) {
            message("Vienu metu galima analizuoti iki $limit vietų", true)
        }
        _cleanupRequested.value = null
        _section.value = AppSection.ANALYZE
        startAnalysis(compact.take(limit).map(File::getAbsolutePath), allStorage = false)
    }

    fun analyzeAllStorage() {
        val paths = _roots.value.map(StorageRoot::path)
        if (paths.isEmpty()) {
            message("Nepasirinkta paieškos vieta", true)
            return
        }
        startAnalysis(paths, allStorage = true)
    }

    private fun startAnalysis(paths: List<String>, allStorage: Boolean) {
        val normalizedPaths = paths.asSequence()
            .mapNotNull { path -> runCatching { File(path).canonicalPath }.getOrNull() }
            .distinct()
            .take(com.affilemanager.app.search.FileSearchEngine.MAX_ANALYSIS_ROOTS)
            .toList()
        if (normalizedPaths.isEmpty()) {
            message("Analizės vieta nebepasiekiama", true)
            return
        }
        val requestId = ++analysisRequestId
        analysisJob?.cancel()
        similarImagesJob?.cancel()
        val singleRoot = normalizedPaths.singleOrNull().takeUnless { allStorage }
        _analysisState.value = AnalysisUiState(
            rootPath = singleRoot,
            rootPaths = normalizedPaths,
            allStorage = allStorage,
            running = true,
            cancelled = false,
        )
        analysisJob = viewModelScope.launch {
            try {
                val volumes = _roots.value.ifEmpty { graph.localFiles.roots() }.map(StorageRoot::path)
                val analysis = graph.search.analyze(normalizedPaths, storageVolumes = volumes) { progress ->
                    if (analysisRequestId == requestId) {
                        _analysisState.update { current ->
                            if (current.running && current.rootPaths == normalizedPaths) current.copy(progress = progress) else current
                        }
                    }
                }
                if (analysisRequestId != requestId) return@launch
                _analysisState.update { current -> current.copy(analysis = analysis) }
                val duplicateAnalysis = graph.search.duplicates(normalizedPaths) { progress ->
                    if (analysisRequestId == requestId) {
                        _analysisState.update { current ->
                            if (current.running && current.rootPaths == normalizedPaths) current.copy(progress = progress) else current
                        }
                    }
                }
                if (analysisRequestId != requestId) return@launch
                _analysisState.value = AnalysisUiState(
                    analysis = analysis,
                    duplicates = duplicateAnalysis.groups,
                    duplicateCandidatesScanned = duplicateAnalysis.scannedCandidates,
                    duplicateScanTruncated = duplicateAnalysis.truncated,
                    rootPath = singleRoot,
                    rootPaths = normalizedPaths,
                    allStorage = allStorage,
                    running = false,
                    progress = null,
                )
            } catch (cancelled: CancellationException) {
                if (analysisRequestId == requestId) {
                    _analysisState.update { it.copy(running = false, progress = null, cancelled = true) }
                }
                throw cancelled
            } catch (error: Throwable) {
                if (analysisRequestId != requestId) return@launch
                _analysisState.value = AnalysisUiState(
                    rootPath = singleRoot,
                    rootPaths = normalizedPaths,
                    allStorage = allStorage,
                    running = false,
                    progress = null,
                    error = error.message,
                )
            } finally {
                if (analysisRequestId == requestId) analysisJob = null
            }
        }
    }

    fun canDeletePreview(target: PreviewTarget): Boolean = when (target) {
        is PreviewTarget.ArchiveEntry -> false
        else -> true
    }

    fun deletePreviewTarget() {
        val target = _preview.value ?: return
        if (!canDeletePreview(target)) return
        if (_fileEditState.value.hasUnsavedChanges || _fileEditState.value.saving || _fileEditState.value.modifying) {
            message("Pirmiausia išsaugokite arba atmeskite redagavimo pakeitimus", true)
            return
        }

        val remoteProfileId = when (target) {
            is PreviewTarget.RemoteFile -> target.profileId
            is PreviewTarget.RemoteArchive -> target.profileId
            else -> null
        }
        val remoteConnection = activeRemoteConnection?.takeIf { it.profile.id == remoteProfileId }
        if (remoteProfileId != null && remoteConnection == null) {
            message("Serverio ryšys neaktyvus", true)
            return
        }
        val title = when (target) {
            is PreviewTarget.LocalFile -> "Keliama į šiukšlinę"
            is PreviewTarget.Archive -> "Keliama į šiukšlinę"
            is PreviewTarget.Vault -> "Keliama į šiukšlinę"
            is PreviewTarget.TrashFile -> "Šalinama iš šiukšliadėžės"
            is PreviewTarget.ContentFile -> "Šalinamas Android dokumentas"
            is PreviewTarget.RemoteFile -> "Šalinama iš serverio"
            is PreviewTarget.RemoteArchive -> "Šalinama iš serverio"
            is PreviewTarget.PrivilegedFile -> if (target.localOrigin) "Keliama į šiukšlinę" else "Šalinamas apsaugotas failas"
            is PreviewTarget.ArchiveEntry -> return
        }
        graph.operationManager.submit(title) {
            when (target) {
                is PreviewTarget.LocalFile -> graph.trash.moveToTrash(listOf(target.entry.absolutePath), this)
                is PreviewTarget.Archive -> graph.trash.moveToTrash(listOf(target.file.absolutePath), this)
                is PreviewTarget.Vault -> graph.trash.moveToTrash(listOf(target.file.absolutePath), this)
                is PreviewTarget.TrashFile -> graph.trash.deleteForever(target.itemId, this).getOrThrow()
                is PreviewTarget.ContentFile -> {
                    setTotals(1, target.entry.sizeBytes)
                    checkpoint()
                    graph.contentFiles.delete(target.entry.uri).getOrThrow()
                    progress(itemDelta = 1, byteDelta = target.entry.sizeBytes ?: 0L, currentName = target.entry.name)
                }
                is PreviewTarget.RemoteFile -> deleteRemotePreviewTarget(requireNotNull(remoteConnection), target.remote, this)
                is PreviewTarget.RemoteArchive -> deleteRemotePreviewTarget(requireNotNull(remoteConnection), target.remote, this)
                is PreviewTarget.PrivilegedFile -> if (target.localOrigin) {
                    graph.trash.moveToTrash(listOf(target.entry.absolutePath), this)
                } else graph.privilegedFiles.deletePermanently(listOf(target.entry.absolutePath), this)
                is PreviewTarget.ArchiveEntry -> return@submit
            }
            if (_preview.value == target) closePreviewImmediately()
            when (target) {
                is PreviewTarget.RemoteFile, is PreviewTarget.RemoteArchive -> Unit
                is PreviewTarget.PrivilegedFile -> if (!target.localOrigin) refreshAdvancedBrowser() else {
                    refreshPanel(PanelId.LEFT)
                    refreshPanel(PanelId.RIGHT)
                    refreshFileCategory()
                    refreshRecentFiles()
                    refreshTrash()
                }
                else -> {
                    refreshPanel(PanelId.LEFT)
                    refreshPanel(PanelId.RIGHT)
                    refreshFileCategory()
                    refreshRecentFiles()
                    refreshTrash()
                }
            }
        }.onFailure { message(it.message ?: "Trynimo pradėti nepavyko", true) }
    }

    private suspend fun deleteRemotePreviewTarget(
        connection: RemoteBrowserConnection,
        entry: RemoteEntry,
        operation: OperationContext,
    ) {
        operation.setTotals(1, entry.sizeBytes.takeIf { !entry.directory })
        operation.checkpoint()
        connection.client.delete(entry.path, recursive = entry.directory)
        operation.progress(
            itemDelta = 1,
            byteDelta = entry.sizeBytes.takeIf { !entry.directory } ?: 0L,
            currentName = entry.name,
        )
        withContext(Dispatchers.Main.immediate) {
            remoteFolderChanged(connection, RemotePath.normalize("${entry.path}/.."))
        }
    }

    fun cancelAnalysis() {
        if (_analysisState.value.running.not()) return
        consumeCleanupRequest()
        analysisRequestId += 1L
        analysisJob?.cancel()
        analysisJob = null
        _analysisState.update { it.copy(running = false, progress = null, cancelled = true) }
    }

    private fun reanalyze(state: AnalysisUiState) {
        val current = _analysisState.value
        if (current.rootPaths != state.rootPaths || current.allStorage != state.allStorage) return
        val paths = state.rootPaths.ifEmpty { listOfNotNull(state.rootPath) }
        if (paths.isNotEmpty()) startAnalysis(paths, state.allStorage)
    }

    suspend fun loadCleanupFolder(path: String): Result<DirectoryContentsUsage> {
        val state = _analysisState.value
        val rootPaths = state.rootPaths.ifEmpty { listOfNotNull(state.rootPath) }
        if (rootPaths.isEmpty()) return Result.failure(IllegalStateException("Analizės vieta nebepasiekiama"))
        return try {
            Result.success(graph.search.directoryContentsWithUsage(rootPaths, path))
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Throwable) {
            Result.failure(error)
        }
    }

    fun analyzeSimilarImages() {
        val analysis = _analysisState.value.analysis ?: return
        if (_analysisState.value.similarImagesRunning) return
        similarImagesJob?.cancel()
        similarImagesJob = viewModelScope.launch {
            _analysisState.update {
                it.copy(similarImagesRunning = true, similarImagesAnalyzed = false, similarImagesError = null)
            }
            try {
                val groups = graph.similarImages.find(analysis.similarImageCandidates)
                _analysisState.update {
                    it.copy(
                        similarImages = groups,
                        similarImagesRunning = false,
                        similarImagesAnalyzed = true,
                        similarImagesError = null,
                    )
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                _analysisState.update {
                    it.copy(
                        similarImagesRunning = false,
                        similarImagesAnalyzed = true,
                        similarImagesError = error.message ?: "Panašių nuotraukų analizė nepavyko",
                    )
                }
            }
        }
    }

    fun trashAnalysisSelection(paths: Collection<String>, keepOneCopy: Boolean = true) {
        val state = _analysisState.value
        val reviewed = state.analysis?.temporaryFiles.orEmpty().associateBy { it.entry.absolutePath }
        val rootPaths = state.rootPaths.ifEmpty { listOfNotNull(state.rootPath) }
        if (rootPaths.isEmpty() || paths.isEmpty()) return
        if (paths.size > 10_000) {
            message("Vienu metu galima tvarkyti iki 10 000 elementų", true)
            return
        }
        val requested = paths.distinct()
        graph.operationManager.submit("Pasirinkti failai keliami į šiukšlinę") {
            val roots = rootPaths.map { File(it).canonicalFile }.distinct()
            val selected = requested.asSequence()
                .map(::File)
                .map { file -> if (file.absolutePath in reviewed) file else FileSystemRules.nonSymbolicSource(file) }
                .filter { it.absolutePath in reviewed || it.exists() }
                .onEach { candidate ->
                    val allowed = if (candidate.absolutePath in reviewed) {
                        roots.any { candidate.toPath().startsWith(it.toPath()) }
                    } else AnalysisSelectionRules.canModify(roots, candidate)
                    require(allowed) {
                        "Pasirinktas failas yra už analizuojamo aplanko ribų"
                    }
                }
                .toList()
                .let(FileSystemRules::compactSourceRoots)
            require(selected.isNotEmpty()) { "Nepasirinkta failų" }
            val (movable, retainedRoots) = com.affilemanager.app.operations.CleanupCopyProtection.select(selected,
                state.duplicates.map { it.paths } + state.similarImages.map { group -> group.files.map { it.absolutePath } },
                keepOneCopy = keepOneCopy)
            require(movable.isNotEmpty()) { "Iš kiekvienos vienodų ar panašių failų grupės palikite bent vieną failą" }
            if (retainedRoots.isNotEmpty()) note("Iš kiekvienos vienodų ar panašių failų grupės palikite bent vieną failą")
            try {
                graph.trash.moveToTrash(movable.map(File::getAbsolutePath), this, reviewed)
                if (retainedRoots.isNotEmpty()) message("Iš kiekvienos vienodų ar panašių failų grupės palikite bent vieną failą")
            } finally {
                val removed = movable.filterNot(File::exists).map(File::getAbsolutePath)
                val stale = movable.mapNotNull { reviewed[it.absolutePath] }
                    .filterNot { it.isUnchanged(it.entry.file) }.toSet()
                if (removed.isNotEmpty() || stale.isNotEmpty()) _analysisState.update { current ->
                    val pruned = AnalysisResultPruner.prune(current, removed)
                    val analysis = pruned.analysis
                    if (stale.isEmpty() || analysis == null) pruned else
                        pruned.copy(analysis = analysis.copy(temporaryFiles = analysis.temporaryFiles.filterNot(stale::contains)))
                }
            }
        }.onFailure { message(it.message ?: "Valymo pradėti nepavyko", true) }
    }

    fun refreshTrash() {
        viewModelScope.launch {
            _trashItems.value = graph.trash.list()
            if (_trashBrowser.value.open) refreshTrashBrowser()
        }
    }

    fun openTrashBrowser() {
        val identity = trashDirectoryIdentity(null, "")
        val display = savedDirectoryDisplaySettings(identity)
        val sort = savedDirectorySortSettings(identity)
        _trashBrowser.value = TrashBrowserUiState(
            open = true,
            sortMode = sort.mode,
            sortDirection = sort.direction,
            retentionPeriod = graph.trashRetentionSettings.load(),
        ).withTrashDisplaySettings(display)
        refreshTrashBrowser()
    }

    fun closeTrashBrowser() {
        _trashBrowser.value = TrashBrowserUiState()
    }

    fun refreshTrashBrowser() {
        val snapshot = _trashBrowser.value
        if (!snapshot.open) return
        _trashBrowser.update { current ->
            if (current.itemId == snapshot.itemId && current.relativePath == snapshot.relativePath) {
                current.copy(loading = true, error = null)
            } else current
        }
        viewModelScope.launch {
            runCatching {
                graph.trash.browse(snapshot.itemId, snapshot.relativePath).getOrThrow() to graph.trash.storageState()
            }.fold(
                onSuccess = { (entries, storage) ->
                    _trashBrowser.update { current ->
                        if (current.itemId == snapshot.itemId && current.relativePath == snapshot.relativePath) {
                            current.copy(
                                entries = entries,
                                storedItemCount = storage.storedItemCount,
                                storedItemCountComplete = storage.countComplete,
                                loading = false,
                                error = null,
                            )
                        } else current
                    }
                },
                onFailure = { error ->
                    _trashBrowser.update { current ->
                        if (current.itemId == snapshot.itemId && current.relativePath == snapshot.relativePath) {
                            current.copy(entries = emptyList(), loading = false, error = error.message)
                        } else current
                    }
                },
            )
        }
    }

    fun openTrashEntry(entry: TrashBrowserEntry) {
        if (!entry.isDirectory) {
            _preview.value = PreviewTarget.TrashFile(entry.itemId, entry.toFileEntry())
            return
        }
        val current = _trashBrowser.value
        val nextItemId = current.itemId ?: entry.itemId
        val nextRelativePath = if (current.itemId == null) "" else entry.relativePath
        val nextRootName = current.rootName ?: entry.name
        val identity = trashDirectoryIdentity(nextItemId, nextRelativePath)
        val display = savedDirectoryDisplaySettings(identity)
        val sort = savedDirectorySortSettings(identity)
        _trashBrowser.update {
            it.copy(
                itemId = nextItemId,
                relativePath = nextRelativePath,
                rootName = nextRootName,
                entries = emptyList(),
                error = null,
            ).withTrashDisplaySettings(display)
                .withTrashSortSettings(sort)
        }
        refreshTrashBrowser()
    }

    fun navigateTrashBack(): Boolean {
        val current = _trashBrowser.value
        if (!current.open) return false
        if (current.itemId == null) {
            closeTrashBrowser()
            return true
        }
        val nextItemId = if (current.relativePath.isEmpty()) null else current.itemId
        val nextRelativePath = if (current.relativePath.isEmpty()) "" else TrashPathRules.parent(current.relativePath)
        val identity = trashDirectoryIdentity(nextItemId, nextRelativePath)
        val display = savedDirectoryDisplaySettings(identity)
        val sort = savedDirectorySortSettings(identity)
        _trashBrowser.update {
            it.copy(
                itemId = nextItemId,
                relativePath = nextRelativePath,
                rootName = if (nextItemId == null) null else it.rootName,
                entries = emptyList(),
                error = null,
            ).withTrashDisplaySettings(display)
                .withTrashSortSettings(sort)
        }
        refreshTrashBrowser()
        return true
    }

    fun toggleTrashThumbnails() {
        val snapshot = _trashBrowser.value
        if (!snapshot.open) return
        setTrashDisplaySettings(snapshot.trashDisplaySettings().copy(showThumbnails = !snapshot.showThumbnails))
    }

    fun toggleTrashLayout() {
        val snapshot = _trashBrowser.value
        if (!snapshot.open) return
        setTrashDisplaySettings(
            snapshot.trashDisplaySettings().copy(
                layoutMode = if (snapshot.grid) DirectoryLayoutMode.LIST else DirectoryLayoutMode.GRID,
            ),
        )
    }

    fun setTrashDisplaySettings(settings: DirectoryDisplaySettings) {
        val snapshot = _trashBrowser.value
        if (!snapshot.open) return
        val identity = trashDirectoryIdentity(snapshot.itemId, snapshot.relativePath)
        runCatching { graph.navigation.setDirectoryDisplaySettings(identity, settings) }
            .onSuccess {
                _trashBrowser.update { current ->
                    if (current.itemId == snapshot.itemId && current.relativePath == snapshot.relativePath) {
                        current.withTrashDisplaySettings(settings)
                    } else current
                }
            }
            .onFailure { message(it.message ?: "Šiukšliadėžės vaizdo nustatymo išsaugoti nepavyko", true) }
    }

    fun setTrashSort(mode: SortMode, direction: SortDirection) {
        val snapshot = _trashBrowser.value
        if (!snapshot.open) return
        val identity = trashDirectoryIdentity(snapshot.itemId, snapshot.relativePath)
        runCatching { graph.navigation.setDirectorySortSettings(identity, DirectorySortSettings(mode, direction)) }
            .onSuccess { _trashBrowser.update { it.copy(sortMode = mode, sortDirection = direction) } }
            .onFailure { message(it.message ?: "Šiukšliadėžės rūšiavimo nustatymo išsaugoti nepavyko", true) }
    }

    fun emptyTrash() {
        if (_trashBrowser.value.emptying) return
        _trashBrowser.update { it.copy(emptying = true, error = null) }
        graph.operationManager.submit("Išvaloma šiukšliadėžė") {
            try {
                val result = graph.trash.emptyAll(this)
                _trashBrowser.update {
                    it.copy(
                        itemId = null,
                        relativePath = "",
                        rootName = null,
                        entries = emptyList(),
                        storedItemCount = if (result.failedItems == 0) 0 else it.storedItemCount,
                        storedItemCountComplete = result.failedItems == 0,
                    ).withTrashDisplaySettings(savedDirectoryDisplaySettings(trashDirectoryIdentity(null, "")))
                }
                when {
                    result.failedItems > 0 -> {
                        val summary = "Ištrinta: ${result.deletedItems}, nepavyko ištrinti: ${result.failedItems}"
                        completeWithErrors(result.failedItems, summary)
                        message(summary, true)
                    }
                    result.deletedItems > 0 -> message("Šiukšliadėžė išvalyta: ${result.deletedItems}")
                    else -> message("Šiukšliadėžė jau tuščia")
                }
            } finally {
                _trashBrowser.update { current -> current.copy(emptying = false) }
                refreshTrash()
            }
        }.onFailure {
            _trashBrowser.update { current -> current.copy(emptying = false) }
            message(it.message ?: "Trynimo pradėti nepavyko", true)
        }
    }

    fun refreshNavigationState() {
        runCatching {
            _favorites.value = graph.navigation.favorites()
            _recents.value = graph.navigation.recents()
            _savedSearches.value = graph.navigation.savedSearches()
            _homeCustomization.value = graph.navigation.homeCustomization(homeBuiltInShortcuts)
        }.onFailure { message(it.message ?: "Naršymo nustatymų perskaityti nepavyko", true) }
    }

    fun toggleFavorite(path: String) {
        runCatching { _favorites.value = graph.navigation.toggleFavorite(path) }
            .onFailure { message(it.message ?: "Žymos pakeisti nepavyko", true) }
    }

    fun addSelectionToFavorites(panel: PanelId) {
        val selected = panelFlow(panel).value.selectedPaths
        if (selected.isEmpty()) return
        runCatching { graph.navigation.addFavorites(selected) }
            .onSuccess { updated ->
                _favorites.value = updated
                clearSelection(panel)
                message("Pridėta ${selected.size} · iš viso ${updated.size}")
            }
            .onFailure { message(it.message ?: "Vietos įrašyti nepavyko", true) }
    }

    fun setTrashRetentionPeriod(period: TrashRetentionPeriod) {
        runCatching {
            graph.trashRetentionSettings.save(period)
            graph.trashRetentionScheduler.synchronize(period)
        }.onFailure {
            message(it.message ?: "Šiukšliadėžės saugojimo laikotarpio išsaugoti nepavyko", true)
            return
        }
        _trashBrowser.update { it.copy(retentionPeriod = period) }
        if (period == TrashRetentionPeriod.NEVER) return
        graph.operationManager.submit("Valomi pasenę šiukšliadėžės elementai") {
            val result = graph.trash.deleteExpired(period)
            if (result.failedItems > 0) {
                if (result.deletedItems == 0) error("Pasenusių elementų ištrinti nepavyko")
                completeWithErrors(result.failedItems, "Kai kurių pasenusių elementų ištrinti nepavyko")
            }
            refreshTrash()
        }.onFailure { message(it.message ?: "Automatinio šiukšliadėžės valymo pradėti nepavyko", true) }
    }

    fun copyArchiveEntriesToSet(entryPaths: Set<String>) {
        val target = _preview.value as? PreviewTarget.Archive ?: run {
            message("Į kopijavimo rinkinį galima pridėti tik vietinio archyvo įrašus", true)
            return
        }
        val sources = runCatching {
            ArchiveMutationRules.normalizeSelection(entryPaths).map { entryPath ->
                AfSourceRef(
                    location = AfLocationRef.local(target.file.absolutePath),
                    displayName = entryPath.substringAfterLast('/'),
                    kind = AfSourceKind.ARCHIVE_ENTRY,
                    archiveEntryPath = entryPath,
                ).normalized()
            }
        }.getOrElse { error ->
            message(error.message ?: "Archyvo įrašų pridėti nepavyko", true)
            return
        }
        val existing = _afClipboard.value
        if (existing?.moveAfterVerifiedCopies == true) {
            message("Archyvo įrašų negalima pridėti prie iškirpimo rinkinio", true)
            return
        }
        val merged = ClipboardMergeRules.merge(
            existing = existing?.sources.orEmpty(),
            additional = sources,
            maximum = AfWorkflowLimits.MAX_SOURCE_ROOTS,
            key = { item -> "${item.kind}:${item.location.identityKey()}:${item.archiveEntryPath.orEmpty()}" },
        )
        _afClipboard.value = AfClipboardState(merged.items)
        _clipboard.value = null
        _remoteClipboard.value = null
        message(if (merged.addedCount > 0) "Archyvo įrašai pridėti prie kopijavimo rinkinio: ${merged.addedCount}" else "Pasirinkti archyvo įrašai jau yra kopijavimo rinkinyje")
    }

    fun refreshArchivePreview() {
        val target = _preview.value ?: return
        val archiveFile = target.archiveFile() ?: return
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { withArchivePassword(archiveFile) { graph.archives.list(archiveFile, it) } }
                .onSuccess { entries -> updateArchivePreviewEntries(target, entries) }
                .onFailure { message(it.message ?: "Archyvo perskaityti nepavyko", true) }
        }
    }

    private suspend fun <T> withArchivePassword(file: File, block: suspend (CharArray?) -> T): T {
        val borrowed = archivePasswords.borrow(file)
        return try { block(borrowed) } finally { borrowed?.fill('\u0000') }
    }

    fun updateArchiveBrowser(id: String, update: (ArchiveBrowserUiState) -> ArchiveBrowserUiState) {
        _preview.update { target ->
            when (target) {
                is PreviewTarget.Archive -> if (target.browser.id == id) target.copy(browser = update(target.browser)) else target
                is PreviewTarget.RemoteArchive -> if (target.browser.id == id) target.copy(browser = update(target.browser)) else target
                else -> target // A disposed browser cannot mutate the child or a newer archive.
            }
        }
    }

    private suspend fun openArchivePreview(target: PreviewTarget, password: CharArray? = null) {
        val file = requireNotNull(target.archiveFile())
        val job = kotlinx.coroutines.currentCoroutineContext()[Job]
        if (archiveUnlockJob !== job) archiveUnlockJob?.cancel()
        archiveUnlockJob = job
        val request = ++archiveBrowseRequestId
        try {
            val entries = graph.archives.listForBrowsing(file, password)
            kotlinx.coroutines.currentCoroutineContext().ensureActive()
            if (request != archiveBrowseRequestId) return
            if (password != null) archivePasswords.remember(file, password) else archivePasswords.clear()
            val previousFile = _preview.value.remoteCachedFile()
            _preview.value = when (target) {
                is PreviewTarget.Archive -> target.copy(entries = entries)
                is PreviewTarget.RemoteArchive -> target.copy(entries = entries)
                else -> error("Not an archive preview")
            }
            _archiveUnlock.value = null
            if (previousFile != null && previousFile.absolutePath != file.absolutePath) remotePreviewCache.discard(previousFile)
        } catch (error: ArchivePasswordRequiredException) {
            if (request == archiveBrowseRequestId) _archiveUnlock.value = ArchiveUnlockUiState(target)
        } catch (cancelled: CancellationException) { throw cancelled
        } catch (error: Throwable) {
            if (request != archiveBrowseRequestId) return
            if (password != null) _archiveUnlock.value = ArchiveUnlockUiState(target, error = "Archyvo atrakinti nepavyko. Patikrinkite slaptažodį ir failą.")
            else {
                remotePreviewCache.discard(target.remoteCachedFile())
                message(error.message ?: "Archyvo perskaityti nepavyko", true)
            }
        } finally {
            password?.fill('\u0000')
            if (archiveUnlockJob === job) archiveUnlockJob = null
            val pendingFile = _archiveUnlock.value?.target.remoteCachedFile()
            val shownFile = _preview.value.remoteCachedFile()
            val cached = target.remoteCachedFile()
            if (cached != null && cached != pendingFile && cached != shownFile) {
                withContext(NonCancellable + Dispatchers.IO) { remotePreviewCache.discard(cached) }
            }
        }
    }

    fun unlockArchive(password: CharArray) {
        val state = _archiveUnlock.value
        if (state == null || state.busy || password.size !in 1..1024) { password.fill('\u0000'); return }
        _archiveUnlock.value = state.copy(busy = true, error = null)
        archiveUnlockJob = viewModelScope.launch { openArchivePreview(state.target, password) }
    }

    fun cancelArchiveUnlock() {
        archiveBrowseRequestId++
        archiveUnlockJob?.cancel()
        archiveUnlockJob = null
        val target = _archiveUnlock.value?.target
        _archiveUnlock.value = null
        graph.applicationScope.launch { remotePreviewCache.discard(target.remoteCachedFile()) }
    }

    suspend fun materializeArchiveThumbnail(entryPath: String): Result<File> =
        materializeArchiveEntry(entryPath, MAX_ARCHIVE_THUMBNAIL_BYTES)

    fun openArchiveEntry(entryPath: String) {
        val returnTarget = _preview.value
        if (returnTarget.archiveFile() == null) return
        viewModelScope.launch {
            materializeArchiveEntry(entryPath, MAX_ARCHIVE_PREVIEW_BYTES).fold(
                onSuccess = { file ->
                    if (_preview.value != returnTarget) return@fold
                    archiveReturnTarget = returnTarget
                    _preview.value = PreviewTarget.ArchiveEntry(
                        graph.localFiles.toEntry(file).copy(name = entryPath.replace('\\', '/').substringAfterLast('/')),
                    )
                },
                onFailure = { message(it.message ?: "Archyvo įrašo atidaryti nepavyko", true) },
            )
        }
    }

    fun shareArchiveEntries(entryPaths: Set<String>) {
        val target = _preview.value
        val archive = target.archiveFile() ?: return
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                graph.operationCopies.withStage(CopyArea.ARCHIVE_SHARE) { stage ->
                    withArchivePassword(archive) { graph.archives.extractEntries(archive, entryPaths, stage, password = it) }
                    val files = stage.walkTopDown().filter(File::isFile).take(MAX_ARCHIVE_SHARE_FILES + 1).toList()
                    require(files.isNotEmpty()) { "Pasirinktuose archyvo įrašuose nėra failų" }
                    require(files.size <= MAX_ARCHIVE_SHARE_FILES) { "Pasirinkta per daug archyvo failų bendrinimui" }
                    graph.localShare.sharePrepared(files).getOrThrow()
                }
            }.onFailure { message(it.message ?: "Archyvo įrašų bendrinti nepavyko", true) }
        }
    }

    fun extractArchiveEntries(entryPaths: Set<String>, destinationDirectory: String, password: CharArray? = null) {
        val target = _preview.value
        val archive = target.archiveFile() ?: return
        val secret = password ?: archivePasswords.borrow(archive)
        val destinationParent = runCatching { File(destinationDirectory).canonicalFile }.getOrElse {
            secret?.fill('\u0000')
            message(it.message ?: "Paskirties katalogas nepasiekiamas", true)
            return
        }
        if (!destinationParent.isDirectory || !destinationParent.canWrite()) {
            secret?.fill('\u0000')
            message("Paskirties katalogas neleidžia rašyti", true)
            return
        }
        val archiveBaseName = ArchiveMutationRules.extractionBaseName(archive.name, "extracted")
        val destination = FileSystemRules.keepBothTarget(File(destinationParent, archiveBaseName))
        val staging = File(destinationParent, ".af-extract-${UUID.randomUUID()}")
        graph.operationManager.submit("Išpakuojami pasirinkti archyvo įrašai") {
            try {
                graph.archives.extractEntries(archive, entryPaths, staging, this, secret)
                require(!destination.exists() && staging.renameTo(destination)) { "Išpakavimo užbaigti nepavyko" }
                message("Pasirinkti archyvo įrašai išpakuoti į ${destination.absolutePath}")
                refreshPanel(_activePanel.value)
            } finally {
                secret?.fill('\u0000')
                if (staging.exists()) staging.deleteRecursively()
            }
        }.onFailure {
            secret?.fill('\u0000')
            message(it.message ?: "Išpakavimo pradėti nepavyko", true)
        }
    }

    fun renameArchiveEntry(entryPath: String, newName: String) {
        val target = _preview.value as? PreviewTarget.Archive ?: run {
            message("Nuotolinio archyvo tiesiogiai pakeisti negalima", true)
            return
        }
        graph.operationManager.submit("Pervadinamas archyvo įrašas") {
            runCatching { withArchivePassword(target.file.file) { graph.archives.renameZipEntry(target.file.file, entryPath, newName, it) } }
                .onSuccess { entries -> archivePasswords.rebindAfterOwnedMutation(target.file.file); updateArchivePreviewEntries(target, entries) }
                .onFailure { error -> message(error.message ?: "Archyvo įrašo pervadinti nepavyko", true); throw error }
        }.onFailure { message(it.message ?: "Pervadinimo pradėti nepavyko", true) }
    }

    fun deleteArchiveEntries(entryPaths: Set<String>) {
        val target = _preview.value as? PreviewTarget.Archive ?: run {
            message("Nuotolinio archyvo tiesiogiai pakeisti negalima", true)
            return
        }
        graph.operationManager.submit("Šalinami archyvo įrašai") {
            runCatching { withArchivePassword(target.file.file) { graph.archives.deleteZipEntries(target.file.file, entryPaths, it) } }
                .onSuccess { entries -> archivePasswords.rebindAfterOwnedMutation(target.file.file); updateArchivePreviewEntries(target, entries) }
                .onFailure { error -> message(error.message ?: "Archyvo įrašų pašalinti nepavyko", true); throw error }
        }.onFailure { message(it.message ?: "Šalinimo pradėti nepavyko", true) }
    }

    fun moveArchiveEntriesOut(entryPaths: Set<String>) {
        val target = _preview.value as? PreviewTarget.Archive ?: run {
            message("Nuotolinio archyvo tiesiogiai pakeisti negalima", true)
            return
        }
        val archive = target.file.file
        val destination = FileSystemRules.keepBothTarget(File(archive.parentFile, "${archive.name.substringBeforeLast('.')} - moved"))
        graph.operationManager.submit("Perkeliami archyvo įrašai") {
            val entries = withArchivePassword(archive) {
                graph.archives.extractEntries(archive, entryPaths, destination, this, it)
                graph.archives.deleteZipEntries(archive, entryPaths, it)
            }
            archivePasswords.rebindAfterOwnedMutation(archive)
            updateArchivePreviewEntries(target, entries)
            refreshPanel(_activePanel.value)
            message("Archyvo įrašai perkelti į ${destination.name}")
        }.onFailure { message(it.message ?: "Perkėlimo pradėti nepavyko", true) }
    }

    fun shareFileCategorySelection() {
        val state = _fileCategory.value
        val selected = state.entries.filter { it.absolutePath in state.selectedPaths }
        if (selected.isEmpty()) return
        viewModelScope.launch {
            val result = if (state.category == FileCategory.INSTALLED_APPS) {
                runCatching {
                    graph.operationCopies.withStage(CopyArea.APK_SHARE) { temporaryRoot ->
                        val staged = selected.mapIndexed { index, entry ->
                            val appDirectory = File(temporaryRoot, index.toString()).apply {
                                require(mkdir()) { "Laikinos APK vietos sukurti nepavyko" }
                            }
                            graph.fileCategories.stageInstalledApp(entry, appDirectory)
                        }
                        graph.localShare.sharePrepared(staged).getOrThrow()
                    }
                }
            } else {
                graph.localShare.share(selected.map(FileEntry::absolutePath))
            }
            result.fold(
                onSuccess = {
                    clearFileCategorySelection()
                    message("Atidarytas bendrinimo pasirinkimas")
                },
                onFailure = { message(it.message ?: "Bendrinimo atidaryti nepavyko", true) },
            )
        }
    }

    fun installedAppExportCancelled() {
        message("APK išsaugojimas atšauktas")
    }

    fun shareSelection(panel: PanelId) {
        val paths = panelFlow(panel).value.selectedPaths
        if (paths.isEmpty()) return
        viewModelScope.launch {
            graph.localShare.share(paths).fold(
                onSuccess = { count ->
                    clearSelection(panel)
                    message(if (count == 1) "Atidarytas bendrinimo pasirinkimas" else "Bendrinimui paruošta: $count")
                },
                onFailure = { message(it.message ?: "Bendrinimo atidaryti nepavyko", true) },
            )
        }
    }

    fun shareEntry(path: String) {
        viewModelScope.launch {
            graph.localShare.share(listOf(path)).onFailure {
                message(it.message ?: "Bendrinimo atidaryti nepavyko", true)
            }
        }
    }

    fun shareEntries(paths: Collection<String>) {
        val selected = paths.distinct().take(1_001)
        if (selected.isEmpty()) return
        if (selected.size > 1_000) {
            message("Vienu metu galima bendrinti iki 1 000 elementų", true)
            return
        }
        viewModelScope.launch {
            graph.localShare.share(selected).onFailure {
                message(it.message ?: "Bendrinimo atidaryti nepavyko", true)
            }
        }
    }

    fun bookmarkSelection(panel: PanelId) {
        bookmarkPaths(panelFlow(panel).value.selectedPaths)
        clearSelection(panel)
    }

    fun bookmarkPath(path: String) = bookmarkPaths(listOf(path))

    private fun bookmarkPaths(paths: Collection<String>) {
        runCatching {
            val existingPaths = _homeCustomization.value.shortcuts.mapTo(mutableSetOf(), HomeShortcut::path)
            val candidates = paths.asSequence().distinct().map(::File).filter(File::exists)
                .filterNot { it.absolutePath in existingPaths }.toList()
            require(candidates.isNotEmpty()) { "Pasirinktos vietos jau pažymėtos" }
            val updated = candidates.fold(_homeCustomization.value) { current, file ->
                HomeCustomizationRules.addShortcut(
                    current,
                    HomeShortcut(
                        id = "custom.${UUID.randomUUID()}",
                        title = file.name.ifBlank { file.absolutePath },
                        path = file.absolutePath,
                    ),
                )
            }
            graph.navigation.setHomeCustomization(updated, homeBuiltInShortcuts)
        }.onSuccess { updated ->
            _homeCustomization.value = updated
            message("Pridėta prie žymelių")
        }.onFailure { message(it.message ?: "Žymelės pridėti nepavyko", true) }
    }

    fun openQuickPath(path: String, panel: PanelId = _activePanel.value) {
        val file = File(path)
        if (file.isDirectory) navigate(panel, path)
        else if (file.isFile) open(graph.localFiles.toEntry(file))
        else message("Vieta nebeegzistuoja", true)
    }

    fun openQuickPathFromHome(path: String, panel: PanelId = _activePanel.value) {
        val file = File(path)
        when {
            file.isDirectory -> openLocalDirectoryFromHome(panel, path)
            file.isFile -> {
                _homeToolPage.value = null
                open(graph.localFiles.toEntry(file))
            }
            else -> message("Vieta nebeegzistuoja", true)
        }
    }

    fun openHomeShortcut(shortcutId: String, path: String, panel: PanelId = _activePanel.value) {
        if (shortcutId == ClonedAppStorage.SHORTCUT_ID) {
            openClonedAppStorage(panel)
            return
        }
        val category = HomeShortcutNavigationRules.categoryFor(shortcutId)
        _homeToolPage.value = null
        if (category != null) openFileCategory(category) else openQuickPathFromHome(path, panel)
    }

    fun openStorageRoot(root: StorageRoot, panel: PanelId = _activePanel.value) {
        val target = runCatching { File(root.path).canonicalPath }.getOrElse {
            message(it.message ?: "Saugykla nepasiekiama", true)
            return
        }
        val knownRoot = _roots.value.firstOrNull { candidate ->
            runCatching { File(candidate.path).canonicalPath == target }.getOrDefault(false)
        }
        if (knownRoot == null || !File(target).isDirectory) {
            message("Saugykla nebeprijungta", true)
            return
        }

        val documentLocation = _safLocations.value.firstOrNull { location ->
            knownRoot.requiresDocumentAccess && location.canWrite &&
                RemovableStorageAccess.belongsToVolume(location.uri, knownRoot.id, rootOnly = true) &&
                getApplication<Application>().contentResolver.persistedUriPermissions.any { permission ->
                    permission.uri.toString() == location.uri && permission.isReadPermission && permission.isWritePermission
                }
        }
        if (documentLocation != null) openSafLocation(documentLocation)
        else openLocalDirectoryFromHome(panel, target)
    }

    fun addRemovableStorageAccess(volumeId: String, uri: Uri) {
        val root = _roots.value.firstOrNull { it.id == volumeId && it.requiresDocumentAccess } ?: run {
            message("Saugykla nebeprijungta", true)
            return
        }
        if (!RemovableStorageAccess.belongsToVolume(uri.toString(), root.id, rootOnly = false)) {
            message("Vietos pridėti nepavyko", true)
            return
        }
        viewModelScope.launch {
            runCatching {
                val writable = withContext(Dispatchers.IO) {
                    androidx.documentfile.provider.DocumentFile.fromTreeUri(getApplication<Application>(), uri)?.canWrite() == true
                }
                require(writable) { "Vietos pridėti nepavyko" }
                graph.safFiles.addLocation(uri, root.title, customTitle = root.title).getOrThrow()
                val locations = graph.safFiles.locations()
                val selected = requireNotNull(locations.firstOrNull { it.uri == uri.toString() && it.canWrite })
                _safLocations.value = locations
                _section.value = AppSection.FILES
                openSafLocation(selected)
            }.onFailure { message(it.message ?: "Vietos pridėti nepavyko", true) }
        }
    }

    private fun openLocalDirectoryFromHome(panel: PanelId, targetPath: String) {
        val target = runCatching { File(targetPath).canonicalPath }.getOrElse {
            message(it.message ?: "Kelias nepasiekiamas", true)
            return
        }
        if (!File(target).isDirectory) {
            message("Vieta nebeegzistuoja", true)
            return
        }

        _section.value = AppSection.FILES
        _homeToolPage.value = null
        _filesHomeVisible.value = false
        val displaySettings = savedDirectoryDisplaySettings(target)
        val sortSettings = savedDirectorySortSettings(target)
        fileScrollPositions.reset(tabsFlow(panel).value.activeTabId, target)
        panelFlow(panel).update { state ->
            state.copy(
                path = target,
                entries = emptyList(),
                selectedPaths = emptySet(),
                loading = true,
                listingScannedEntries = 0,
                listingMetadataEntries = 0,
                listingTruncated = false,
                error = null,
                backHistory = emptyList(),
                forwardHistory = emptyList(),
                returnToHomeAtBoundary = true,
            ).withDirectoryDisplaySettings(displaySettings)
                .withDirectorySortSettings(sortSettings)
        }
        syncActiveTab(panel)
        refreshPanel(panel)
    }

    fun clearRecents() {
        runCatching { graph.navigation.clearRecents(); _recents.value = emptyList() }
            .onFailure { message(it.message ?: "Istorijos išvalyti nepavyko", true) }
    }

    fun saveSearch(name: String, roots: List<String>, filters: SearchFilters) {
        runCatching { _savedSearches.value = graph.navigation.saveSearch(name, roots, filters) }
            .onFailure { message(it.message ?: "Paieškos išsaugoti nepavyko", true) }
    }

    fun runSavedSearch(search: SavedSearch) {
        _section.value = AppSection.ANALYZE
        search(search.filters(), search.rootPaths)
    }

    fun removeSavedSearch(id: String) {
        runCatching { _savedSearches.value = graph.navigation.removeSearch(id) }
            .onFailure { message(it.message ?: "Paieškos pašalinti nepavyko", true) }
    }

    fun setAppLockEnabled(enabled: Boolean) {
        runCatching { graph.appLock.setEnabled(enabled) }
            .onSuccess { message(if (enabled) "Programos užraktas įjungtas" else "Programos užraktas išjungtas") }
            .onFailure { message(it.message ?: "Užrakto nustatymo pakeisti nepavyko", true) }
    }

    fun restoreTrash(id: String) {
        viewModelScope.launch {
            graph.trash.restore(id).fold(
                onSuccess = { refreshTrash(); refreshPanel(PanelId.LEFT); refreshPanel(PanelId.RIGHT) },
                onFailure = { message(it.message ?: "Atkurti nepavyko", true) },
            )
        }
    }

    fun deleteTrashForever(id: String) {
        graph.operationManager.submit("Šalinama iš šiukšliadėžės") {
            graph.trash.deleteForever(id, this).fold(
                onSuccess = { refreshTrash() },
                onFailure = { message(it.message ?: "Ištrinti nepavyko", true) },
            )
        }.onFailure { message(it.message ?: "Trynimo pradėti nepavyko", true) }
    }

    private fun openClonedAppStorage(panel: PanelId) {
        val normalLocation = ClonedAppStorage.normalLocation(File(initialPrimaryPath))
        if (normalLocation != null) {
            openLocalDirectoryFromHome(panel, normalLocation.absolutePath)
            return
        }
        if (graph.advancedAccess.state.value.activeBackend in setOf(
                AdvancedAccessBackend.ROOT,
                AdvancedAccessBackend.SHIZUKU_ROOT,
            )
        ) {
            openAdvancedBrowser(ClonedAppStorage.PRIVILEGED_PROFILE_ROOT)
            return
        }
        if (graph.advancedAccess.state.value.activeBackend == AdvancedAccessBackend.SHIZUKU_SHELL) {
            message(
                "Sistemos šaknis / atveriama tik su Root arba Shizuku root prieiga. Tai nėra įprastas Android leidimas ir AF File Manager jo neapeina.",
                true,
            )
            return
        }
        message(
            "Klonuotų programų saugykla priklauso kitam Android profiliui. Jai reikia Root arba Shizuku su root teisėmis.",
            true,
        )
    }

    fun refreshSafLocations() {
        viewModelScope.launch { _safLocations.value = graph.safFiles.locations() }
    }

    fun addSafLocation(uri: android.net.Uri, title: String) {
        viewModelScope.launch {
            graph.safFiles.addLocation(uri, title).fold(
                onSuccess = { refreshSafLocations() },
                onFailure = { message(it.message ?: "Vietos pridėti nepavyko", true) },
            )
        }
    }

    fun removeSafLocation(uri: String) {
        viewModelScope.launch {
            graph.safFiles.removeLocation(uri).fold(
                onSuccess = {
                    if (_safBrowser.value.location?.uri == uri) closeSafBrowser()
                    refreshSafLocations()
                },
                onFailure = { message(it.message ?: "Vietos pašalinti nepavyko", true) },
            )
        }
    }

    fun revealLocalEntry(panel: PanelId, path: String) {
        val file = runCatching { File(path).canonicalFile }.getOrElse {
            message("Vieta nebeegzistuoja", true)
            return
        }
        val parent = file.parentFile?.takeIf(File::isDirectory) ?: run {
            message("Vieta nebeegzistuoja", true)
            return
        }
        openLocalDirectoryFromHome(panel, parent.absolutePath)
        viewModelScope.launch {
            panelRefreshJob(panel)?.join()
            panelFlow(panel).update { state ->
                if (state.path == parent.absolutePath && state.entries.any { it.absolutePath == file.absolutePath }) {
                    state.copy(selectedPaths = setOf(file.absolutePath))
                } else state
            }
        }
    }

    fun renameSafLocation(uri: String, title: String) {
        viewModelScope.launch {
            graph.safFiles.renameLocation(uri, title).fold(
                onSuccess = { refreshSafLocations() },
                onFailure = { message(it.message ?: "Pervadinti nepavyko", true) },
            )
        }
    }

    fun openSafLocation(location: SafLocation) {
        val display = savedDirectoryDisplaySettings(safDirectoryIdentity(location.uri))
        val sort = runCatching { graph.navigation.directorySortSettings(safDirectoryIdentity(location.uri)) }
            .onFailure { message(it.message ?: "Dokumentų vietos rūšiavimo nustatymo perskaityti nepavyko", true) }
            .getOrDefault(DirectorySortSettings())
        _safBrowser.value = SafBrowserUiState(
            location = location,
            currentUri = location.uri,
            title = location.title,
            sortMode = sort.mode,
            sortDirection = sort.direction,
        ).withSafDisplaySettings(display)
        refreshSafBrowser()
    }

    fun openSafEntry(entry: SafEntry) {
        if (entry.directory) {
            val state = _safBrowser.value
            val current = state.currentUri ?: return
            val display = savedDirectoryDisplaySettings(safDirectoryIdentity(entry.uri))
            val sort = runCatching { graph.navigation.directorySortSettings(safDirectoryIdentity(entry.uri)) }
                .getOrDefault(DirectorySortSettings())
            _safBrowser.update {
                it.copy(
                    currentUri = entry.uri,
                    title = entry.name,
                    backStack = (it.backStack + (current to it.title)).takeLast(64),
                    entries = emptyList(),
                    selectedUris = emptySet(),
                    sortMode = sort.mode,
                    sortDirection = sort.direction,
                ).withSafDisplaySettings(display)
            }
            refreshSafBrowser()
        } else {
            val application = getApplication<Application>()
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(entry.uri.toUri(), entry.mimeType ?: "application/octet-stream")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching {
                application.startActivity(
                    Intent.createChooser(intent, application.appString(R.string.open_with_chooser_short))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }
                .onFailure { message(it.message ?: "Failo atidaryti nepavyko", true) }
        }
    }

    fun navigateSafBack(): Boolean {
        val state = _safBrowser.value
        val previous = state.backStack.lastOrNull() ?: return false
        val display = savedDirectoryDisplaySettings(safDirectoryIdentity(previous.first))
        val sort = runCatching { graph.navigation.directorySortSettings(safDirectoryIdentity(previous.first)) }
            .getOrDefault(DirectorySortSettings())
        _safBrowser.update {
            it.copy(
                currentUri = previous.first,
                title = previous.second,
                backStack = it.backStack.dropLast(1),
                entries = emptyList(),
                selectedUris = emptySet(),
                sortMode = sort.mode,
                sortDirection = sort.direction,
            ).withSafDisplaySettings(display)
        }
        refreshSafBrowser()
        return true
    }

    fun refreshSafBrowser() {
        val uri = _safBrowser.value.currentUri ?: return
        safBrowserJob?.cancel()
        safBrowserJob = viewModelScope.launch {
            _safBrowser.update { current ->
                if (current.currentUri == uri) current.copy(loading = true, error = null) else current
            }
            graph.safFiles.list(uri).fold(
                onSuccess = { entries ->
                    _safBrowser.update { current ->
                        if (current.currentUri == uri) current.copy(entries = entries, loading = false,
                            selectedUris = current.selectedUris.intersect(entries.mapTo(hashSetOf(), SafEntry::uri))) else current
                    }
                },
                onFailure = { error ->
                    _safBrowser.update { current ->
                        if (current.currentUri == uri) {
                            current.copy(entries = emptyList(), loading = false, error = error.message)
                        } else {
                            current
                        }
                    }
                },
            )
        }
    }

    fun toggleSafLayout() {
        val state = _safBrowser.value
        setSafDisplaySettings(
            state.safDisplaySettings().copy(
                layoutMode = if (state.grid) DirectoryLayoutMode.LIST else DirectoryLayoutMode.GRID,
            ),
        )
    }

    fun toggleSafThumbnails() {
        val state = _safBrowser.value
        setSafDisplaySettings(state.safDisplaySettings().copy(showThumbnails = !state.showThumbnails))
    }

    fun setSafDisplaySettings(settings: DirectoryDisplaySettings) {
        val uri = _safBrowser.value.currentUri ?: return
        runCatching { graph.navigation.setDirectoryDisplaySettings(safDirectoryIdentity(uri), settings) }
            .onSuccess {
                _safBrowser.update { current ->
                    if (current.currentUri == uri) current.withSafDisplaySettings(settings) else current
                }
            }
            .onFailure { message(it.message ?: "Dokumentų vietos rodinio nustatymo išsaugoti nepavyko", true) }
    }

    fun setSafSort(mode: SortMode, direction: SortDirection) {
        val uri = _safBrowser.value.currentUri ?: return
        runCatching {
            graph.navigation.setDirectorySortSettings(safDirectoryIdentity(uri), DirectorySortSettings(mode, direction))
        }.onSuccess {
            _safBrowser.update { current ->
                if (current.currentUri == uri) current.copy(sortMode = mode, sortDirection = direction) else current
            }
        }.onFailure { message(it.message ?: "Dokumentų vietos rūšiavimo nustatymo išsaugoti nepavyko", true) }
    }

    fun createSafDirectory(name: String) = mutateSaf { uri -> graph.safFiles.createDirectory(uri, name).map { Unit } }

    fun createSafFile(name: String) = mutateSaf { uri -> graph.safFiles.createFile(uri, name).map { Unit } }

    fun renameSafEntry(entry: SafEntry, name: String) {
        viewModelScope.launch {
            graph.safFiles.rename(entry.uri, name).fold(
                onSuccess = { refreshSafBrowser() },
                onFailure = { message(it.message ?: "Pervadinti nepavyko", true) },
            )
        }
    }

    fun deleteSafEntry(entry: SafEntry) {
        graph.operationManager.submit("Šalinamas ${entry.name}") {
            setTotals(1, entry.sizeBytes.takeIf { !entry.directory })
            checkpoint()
            graph.safFiles.delete(entry.uri).getOrThrow()
            progress(itemDelta = 1, byteDelta = entry.sizeBytes.takeIf { !entry.directory } ?: 0L, currentName = entry.name)
            refreshSafBrowser()
        }.onFailure { message(it.message ?: "Trynimo pradėti nepavyko", true) }
    }

    suspend fun loadSafSelectionInfo(uris: Collection<String>): Result<FileSelectionSummary> =
        graph.safFiles.selectionInfo(uris)

    fun copyLocalToSaf(localPath: String) {
        if (setLocalClipboard(listOf(localPath), move = false, append = false))
            startAfPlanFromClipboard(documentDestination = true)
    }

    fun copySafToLocal(entry: SafEntry, destinationPanel: PanelId = _activePanel.value) {
        copySafEntries(listOf(entry))
        startAfPlanFromClipboard(destinationPanel = destinationPanel)
    }

    fun pasteIntoSafUsingSavedOptions(): Boolean {
        val clipboard = _afClipboard.value ?: return false
        val options = _transferPreferences.value.optionsFor(clipboard.moveAfterVerifiedCopies)
        if (options.askBeforeTransfer) return false
        pasteIntoSaf(options)
        return true
    }

    fun pasteIntoSaf(options: com.affilemanager.app.data.TransferOptions) {
        val uri = _safBrowser.value.currentUri ?: return
        pasteSharedDocumentClipboard(AfLocationRef.document(uri), options)
    }

    fun pasteDocumentClipboardToLocal(panel: PanelId, options: com.affilemanager.app.data.TransferOptions) =
        pasteSharedDocumentClipboard(AfLocationRef.local(panelFlow(panel).value.path), options)

    fun pasteDocumentClipboardToRemote(options: com.affilemanager.app.data.TransferOptions) {
        val profile = _networkState.value.connectedProfile ?: return
        pasteSharedDocumentClipboard(AfLocationRef.remote(profile.id, profile.name, _networkState.value.path), options)
    }

    private fun pasteSharedDocumentClipboard(destination: AfLocationRef, requestedOptions: com.affilemanager.app.data.TransferOptions) {
        val clipboard = _afClipboard.value ?: return
        if (clipboard.sources.isEmpty()) return
        val moving = clipboard.moveAfterVerifiedCopies
        val options = requestedOptions.normalized(moving)
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val plan = AfPlanDefinition(
                    name = com.affilemanager.app.ui.localization.UiTranslator.translate(if (moving) "Perkelti" else "Kopijuoti",
                        getApplication<Application>().appLanguageContext().resources.configuration.locales[0].language),
                    sources = clipboard.sources,
                    destinations = listOf(AfDestinationRef(destination)),
                    conflictPolicy = options.conflictPolicy,
                    verification = if (moving) TransferVerification.SHA256 else options.verification,
                    failurePolicy = options.failurePolicy,
                    deleteSourcesAfterVerifiedCopies = moving,
                    fileManagerTransfer = true,
                )
                val preview = graph.workflows.preview(plan)
                if (!preview.canRun) {
                    _afWorkflowUi.value = AfWorkflowUiState(open = true, name = plan.name, sources = plan.sources,
                        destinations = plan.destinations, conflictPolicy = plan.conflictPolicy, verification = plan.verification,
                        failurePolicy = plan.failurePolicy, deleteSourcesAfterVerifiedCopies = moving, fileManagerTransfer = true, preview = preview)
                    return@runCatching
                }
                // The durable execution owns its plan; ordinary paste must not fill the saved-plan library.
                graph.workflows.submit(preview)
                if (moving && _afClipboard.value === clipboard) clearAfClipboard()
                message("Patvarus planas išsaugotas ir įtrauktas į operacijų eilę")
            }.onFailure { message(it.message ?: "Operacijos plano sukurti nepavyko", true) }
        }
    }

    fun toggleSafSelection(uri: String) = _safBrowser.update { state ->
        if (state.entries.none { it.uri == uri }) state
        else state.copy(selectedUris = if (uri in state.selectedUris) state.selectedUris - uri else state.selectedUris + uri)
    }

    fun clearSafSelection() = _safBrowser.update { it.copy(selectedUris = emptySet()) }

    fun setSafSelection(uris: Collection<String>, selected: Boolean) = _safBrowser.update { state ->
        val valid = uris.toSet().intersect(state.entries.mapTo(hashSetOf(), SafEntry::uri))
        state.copy(selectedUris = if (selected) state.selectedUris + valid else state.selectedUris - valid)
    }

    fun toggleAllSafSelection(uris: Collection<String>) = _safBrowser.update { state ->
        val visible = uris.toSet().intersect(state.entries.mapTo(hashSetOf(), SafEntry::uri))
        state.copy(selectedUris = if (visible.isNotEmpty() && state.selectedUris.containsAll(visible)) state.selectedUris - visible
            else state.selectedUris + visible)
    }

    fun copySafSelection(move: Boolean = false, append: Boolean = false) {
        val state = _safBrowser.value
        copySafEntries(state.entries.filter { it.uri in state.selectedUris }, move, append)
    }

    fun copySafEntries(entries: List<SafEntry>, move: Boolean = false, append: Boolean = false) {
        val state = _safBrowser.value
        val current = state.currentUri ?: return
        val visibleNames = state.entries.associate { it.uri to it.name }
        if (entries.isEmpty() || entries.any { visibleNames[it.uri] != it.name }) return
        val previous = if (append) _afClipboard.value else null
        if (append && previous == null) { message("Nėra kopijavimo rinkinio, kurį būtų galima papildyti", true); return }
        if (append && (move || previous?.moveAfterVerifiedCopies == true)) {
            message("Iškirptų elementų negalima maišyti su „Kopijuoti daugiau“. Pradėkite naują rinkinį.", true)
            return
        }
        runCatching {
            val additional = entries.map { AfSourceRef(AfWorkflowPaths.child(AfLocationRef.document(current), it.name), it.name).normalized() }
            val merged = ClipboardMergeRules.merge(previous?.sources.orEmpty(), additional, AfWorkflowLimits.MAX_SOURCE_ROOTS,
                key = { "${it.kind}:${it.location.identityKey()}:${it.archiveEntryPath.orEmpty()}" })
            _afClipboard.value = AfClipboardState(merged.items, moveAfterVerifiedCopies = move)
            _clipboard.value = null
            _remoteClipboard.value = null
            clearSafSelection()
            message(if (move) "Paruošta perkelti: ${merged.items.size}" else "Nukopijuota į iškarpinę: ${merged.items.size}")
        }.onFailure { message(it.message ?: "Kopijavimo pradėti nepavyko", true) }
    }

    fun closeSafBrowser() {
        safBrowserJob?.cancel()
        safBrowserJob = null
        _safBrowser.value = SafBrowserUiState()
    }

    fun openLocalTerminal(panel: PanelId = _activePanel.value) {
        val directory = File(panelFlow(panel).value.path)
        if (directory.absolutePath == File.separator) {
            val rootBackend = graph.advancedAccess.state.value.activeBackend in setOf(
                AdvancedAccessBackend.ROOT,
                AdvancedAccessBackend.SHIZUKU_ROOT,
            )
            if (rootBackend) openPrivilegedTerminal(directory.absolutePath)
            else message(
                "Root terminalui reikia aktyvios Root arba Shizuku root prieigos. Įprastas telefono terminalas root teisių neapsimeta.",
                true,
            )
            return
        }
        graph.terminalSessions.begin(
            location = TerminalLocation.PHONE,
            title = "Telefono terminalas",
            path = directory.absolutePath,
            openBackend = {
                val application = getApplication<Application>()
                LocalPtyBackend.open(
                    workingDirectory = directory,
                    homeDirectory = File(application.filesDir, "terminal-home"),
                    temporaryDirectory = File(application.cacheDir, "terminal-tmp"),
                )
            },
            errorInfo = { error ->
                TerminalFailureUi(
                    title = "Telefono terminalo atidaryti nepavyko",
                    detail = when (error) {
                        is SecurityException -> "Android saugos politika neleido terminalui pasiekti šio aplanko."
                        is IllegalArgumentException,
                        is IllegalStateException,
                        -> "Dabartinis aplankas terminalui nepasiekiamas arba nebegalioja."
                        else -> "Android terminalo proceso paleisti nepavyko."
                    },
                    suggestion = "Atverkite kitą telefono aplanką ir bandykite dar kartą.",
                    diagnosticCode = "LOCAL-PTY-${error.javaClass.simpleName.uppercase().filter(Char::isLetterOrDigit).take(24).ifBlank { "UNKNOWN" }}",
                )
            },
        )
    }

    fun openAdvancedTerminal() {
        val path = _advancedBrowser.value.path.takeIf(String::isNotBlank) ?: return
        openPrivilegedTerminal(path)
    }

    private fun openPrivilegedTerminal(path: String) {
        val access = graph.advancedAccess.state.value
        if (access.activeBackend == AdvancedAccessBackend.NONE) {
            message("Privilegijuota terminalo prieiga neaktyvi", true)
            return
        }
        val rootSession = access.activeBackend in setOf(
            AdvancedAccessBackend.ROOT,
            AdvancedAccessBackend.SHIZUKU_ROOT,
        )
        graph.terminalSessions.begin(
            location = TerminalLocation.PRIVILEGED,
            title = if (rootSession) "Root terminalas" else "Shizuku terminalas",
            path = path,
            openBackend = {
                PrivilegedPtyBackend.open(
                    service = graph.advancedAccess.privilegedTerminalServiceOrThrow(),
                    workingDirectory = path,
                )
            },
            errorInfo = { error ->
                TerminalFailureUi(
                    title = "Privilegijuoto terminalo atidaryti nepavyko",
                    detail = when (error) {
                        is SecurityException -> "Privilegijuota tarnyba neleido terminalui pasiekti šio aplanko."
                        is IllegalArgumentException,
                        is IllegalStateException,
                        -> "Privilegijuota prieiga arba dabartinis aplankas nebepasiekiamas."
                        else -> "Privilegijuoto terminalo proceso paleisti nepavyko."
                    },
                    suggestion = "Patikrinkite Root arba Shizuku būseną skiltyje Daugiau ir bandykite dar kartą.",
                    diagnosticCode = when (error) {
                        is android.os.DeadObjectException -> "PRIV-PTY-DISCONNECTED"
                        is SecurityException -> "PRIV-PTY-DENIED"
                        is IllegalArgumentException -> "PRIV-PTY-PATH"
                        is IllegalStateException -> "PRIV-PTY-STATE"
                        is java.io.IOException -> "PRIV-PTY-IO"
                        is UnsatisfiedLinkError -> "PRIV-PTY-NATIVE"
                        else -> "PRIV-PTY-FAILED"
                    },
                )
            },
        )
    }

    fun openRemoteTerminal() {
        val snapshot = _networkState.value
        val connected = snapshot.connectedProfile ?: return
        if (connected.protocol != NetworkProtocol.SFTP) {
            message("Serverio terminalas pasiekiamas tik per SFTP/SSH jungtį", true)
            return
        }
        val profileId = connected.id
        val remotePath = snapshot.path
        val pathStyle = ShellCommandRules.inferPathStyle(
            path = remotePath,
            directoryNames = snapshot.entries.asSequence().filter(RemoteEntry::directory).map(RemoteEntry::name).toList(),
        )
        graph.terminalSessions.begin(
            location = TerminalLocation.SERVER,
            title = connected.name,
            path = remotePath,
            openBackend = {
                val latest = graph.networkProfiles.list().firstOrNull { it.id == profileId }
                    ?: throw IllegalArgumentException("Išsaugotas SFTP/SSH profilis nebeegzistuoja")
                require(connected.sameBrowserConnection(NetworkProfileRules.normalize(latest))) {
                    "Vėl prisijunkite prie ${connected.name}"
                }
                val backend = graph.networkProfiles.secret(profileId).getOrThrow().use { secret ->
                    SshTerminalBackend.open(
                        profile = latest,
                        password = secret.password.copyOf(),
                        privateKeyPem = secret.privateKeyPem.copyOf(),
                        workingDirectory = remotePath,
                        pathStyle = pathStyle,
                    )
                }
                if (latest.expectedHostKeySha256 == null) {
                    graph.networkProfiles.updateSftpFingerprint(profileId, backend.trustedFingerprint).getOrThrow()
                    refreshProfiles()
                }
                backend
            },
            errorInfo = { error ->
                val info = RemoteErrorPresenter.present(NetworkProtocol.SFTP, RemoteOperation.CONNECT, error)
                TerminalFailureUi(
                    title = info.title,
                    detail = info.detail,
                    suggestion = info.suggestion,
                    diagnosticCode = info.diagnosticCode,
                )
            },
        )
    }

    fun requestTerminalClose() {
        graph.terminalSessions.requestClose()
    }

    fun dismissTerminalCloseConfirmation() {
        graph.terminalSessions.dismissCloseConfirmation()
    }

    fun confirmTerminalClose() {
        graph.terminalSessions.confirmClose()
    }

    fun pasteIntoTerminal(text: String) {
        if (text.isEmpty()) return
        when (graph.terminalSessions.paste(text)) {
            TerminalPasteResult.ACCEPTED -> Unit
            TerminalPasteResult.TOO_LARGE ->
                message("Iškarpinės turinys viršija 64 KiB terminalo įklijavimo ribą", true)
            TerminalPasteResult.BUSY ->
                message("Terminalo įvestis užimta; bandykite įklijuoti dar kartą", true)
        }
    }

    fun requestTerminalMultilinePaste(text: String) {
        graph.terminalSessions.requestMultilinePaste(text)
    }

    fun resolveTerminalMultilinePaste(asSingleLine: Boolean) {
        val text = graph.terminalSessions.takePendingMultilinePaste() ?: return
        pasteIntoTerminal(if (asSingleLine) TerminalPasteRules.asSingleLine(text) else text)
    }

    fun dismissTerminalMultilinePaste() {
        graph.terminalSessions.dismissMultilinePaste()
    }

    fun refreshTerminalClipboard() {
        graph.terminalSessions.refreshClipboardSnapshot()
    }

    fun copyLastTerminalOutput() {
        graph.terminalSessions.copyLastOutput()
    }

    fun dispatchTerminalKey(key: Int) {
        graph.terminalSessions.dispatchKey(key)
    }

    fun toggleTerminalCtrl() {
        graph.terminalSessions.toggleCtrl()
    }

    fun toggleTerminalAlt() {
        graph.terminalSessions.toggleAlt()
    }

    fun openNextcloudSetup() {
        nextcloudLoginJob?.cancel()
        nextcloudLoginJob = null
        _section.value = AppSection.CONNECTIONS
        _nextcloudLogin.value = NextcloudLoginUiState(open = true)
    }

    fun updateNextcloudServer(value: String) {
        if (_nextcloudLogin.value.running) return
        _nextcloudLogin.update { it.copy(server = value.take(8_192), error = null) }
    }

    fun cancelNextcloudSetup() {
        nextcloudLoginJob?.cancel()
        nextcloudLoginJob = null
        _nextcloudLogin.value = NextcloudLoginUiState()
    }

    fun startNextcloudLogin(openBrowser: (String) -> Unit) {
        val server = _nextcloudLogin.value.server.trim()
        if (server.isEmpty() || _nextcloudLogin.value.running) return
        nextcloudLoginJob?.cancel()
        nextcloudLoginJob = viewModelScope.launch {
            _nextcloudLogin.update { it.copy(phase = NextcloudLoginPhase.STARTING, error = null) }
            try {
                val login = nextcloudLoginClient.begin(server)
                _nextcloudLogin.update { it.copy(phase = NextcloudLoginPhase.WAITING_FOR_BROWSER) }
                openBrowser(login.loginUrl)
                nextcloudLoginClient.await(login).use { credentials ->
                    _nextcloudLogin.update { it.copy(phase = NextcloudLoginPhase.SAVING) }
                    val profile = credentials.profile()
                    graph.networkProfiles.save(profile, credentials.appPassword.copyOf()).getOrThrow()
                    val profiles = graph.networkProfiles.list()
                    _networkState.update { it.copy(profiles = profiles) }
                    _nextcloudLogin.value = NextcloudLoginUiState()
                    message("Nextcloud paskyra prijungta")
                    connectNetwork(profile)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                _nextcloudLogin.update {
                    it.copy(
                        phase = NextcloudLoginPhase.IDLE,
                        error = (error.message ?: "Nextcloud prijungti nepavyko").take(240),
                    )
                }
            } finally {
                nextcloudLoginJob = null
            }
        }
    }

    fun refreshProfiles() {
        viewModelScope.launch {
            runCatching { graph.networkProfiles.list() }
                .onSuccess { profiles -> _networkState.update { it.copy(profiles = profiles) } }
                .onFailure { message(it.message ?: "Profilių perskaityti nepavyko", true) }
        }
    }

    fun saveNetworkProfile(profile: NetworkProfile, password: CharArray?, privateKeyPem: CharArray? = null) {
        val editing = profile.id.isNotBlank()
        viewModelScope.launch {
            graph.networkProfiles.save(profile, password, privateKeyPem).fold(
                onSuccess = {
                    refreshProfiles()
                    message(if (editing) "Jungtis atnaujinta" else "Jungtis išsaugota")
                },
                onFailure = { message(it.message ?: "Profilio išsaugoti nepavyko", true) },
            )
        }
    }

    fun removeNetworkProfile(id: String) {
        viewModelScope.launch {
            graph.networkProfiles.remove(id).fold(
                onSuccess = {
                    closeRemoteTabs(remoteTabs.all().filter { it.connection.profile.id == id })
                    refreshProfiles()
                },
                onFailure = { message(it.message ?: "Profilio pašalinti nepavyko", true) },
            )
        }
    }

    fun connectNetwork(profile: NetworkProfile) {
        if (remoteConnectJob?.isActive == true || _networkState.value.connecting) return
        val normalized = NetworkProfileRules.normalize(profile)
        val append = normalized.protocol == NetworkProtocol.SFTP &&
            remoteTabs.active?.connection?.profile?.protocol == NetworkProtocol.SFTP
        clearRemoteConnectionError()
        val problem = runCatching { NetworkProfileRules.validate(normalized) }.exceptionOrNull()
        if (problem != null) {
            setRemoteConnectionError(RemoteErrorPresenter.invalidProfile(problem.message.orEmpty()))
            return
        }
        if (append && remoteTabs.size >= RemoteBrowserTabs.MAX_TABS) {
            setRemoteConnectionError(RemoteErrorPresenter.invalidProfile("Kortelių riba pasiekta"))
            return
        }
        val existing = if (append) remoteTabs.connection(normalized.id) else null
        if (existing != null) {
            if (!existing.profile.sameBrowserConnection(normalized)) {
                setRemoteConnectionError(RemoteErrorPresenter.invalidProfile("Vėl prisijunkite prie ${normalized.name}"))
                return
            }
            addRemoteBrowserTab(existing, normalized.basePath)
            return
        }
        if (remoteTabs.connections().size + retiringRemoteConnections.size >= RemoteBrowserTabs.MAX_CONNECTIONS) {
            setRemoteConnectionError(RemoteErrorPresenter.invalidProfile("Kortelių riba pasiekta"))
            return
        }
        _networkState.update { it.copy(connecting = true) }
        remoteConnectJob = viewModelScope.launch {
            var pending: RemoteClient? = null
            try {
                // A bounded network handshake must leave its client owned even if this ViewModel
                // is cleared while the IO result is returning to the main thread.
                withContext(NonCancellable) { pending = openRemoteConnection(normalized) }
                ensureActive()
                val initial = requireNotNull(pending)
                val pinned = initial.verifiedHostFingerprint?.let { fingerprint ->
                    if (normalized.expectedHostKeySha256 == null) {
                        graph.networkProfiles.updateSftpFingerprint(normalized.id, fingerprint).getOrThrow()
                        refreshProfiles()
                    }
                    normalized.copy(expectedHostKeySha256 = fingerprint, allowFirstUseTrust = false)
                } ?: normalized
                val client = ReconnectingRemoteClient(
                    initial = initial,
                    reconnect = {
                        val latest = graph.networkProfiles.list().firstOrNull { it.id == pinned.id }
                            ?: throw IllegalArgumentException("Profilis neberastas")
                        if (pinned.protocol == NetworkProtocol.SFTP) require(pinned.sameBrowserConnection(NetworkProfileRules.normalize(latest))) {
                            "Vėl prisijunkite prie ${pinned.name}"
                        }
                        openRemoteConnection(latest)
                    },
                    onReconnected = { message("Nuotolinis ryšys automatiškai atkurtas") },
                )
                if (!append) closeRemoteTabs(remoteTabs.all())
                addRemoteBrowserTab(RemoteBrowserConnection(pinned, client), normalized.basePath)
                pending = null
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                setRemoteConnectionError(RemoteErrorPresenter.present(normalized.protocol, RemoteOperation.CONNECT, error))
            } finally {
                withContext(NonCancellable) { pending?.let { runCatching { it.close() } } }
                _networkState.update { it.copy(connecting = false) }
                remoteConnectJob = null
            }
        }
    }

    fun clearRemoteConnectionError() = _networkState.update { it.copy(connectionError = null) }

    private fun setRemoteConnectionError(error: RemoteErrorInfo) = _networkState.update { it.copy(connectionError = error) }

    fun newSftpTab() {
        val current = remoteTabs.active ?: return
        if (current.connection.profile.protocol != NetworkProtocol.SFTP || _networkState.value.connecting) return
        if (remoteTabs.size >= RemoteBrowserTabs.MAX_TABS) {
            message("Kortelių riba pasiekta", true)
            return
        }
        addRemoteBrowserTab(current.connection, current.state.path)
    }

    fun activateSftpTab(id: String) {
        if (remoteTabs.active?.id == id || remoteTabs.all().none { it.id == id && it.connection.profile.protocol == NetworkProtocol.SFTP }) return
        cancelRemoteFileOpen()
        if (remoteTabs.activate(id)) onRemoteBrowserChanged()
    }

    fun closeSftpTab() {
        val active = remoteTabs.active ?: return
        if (active.connection.profile.protocol == NetworkProtocol.SFTP) closeRemoteTabs(listOf(active))
    }

    private fun addRemoteBrowserTab(connection: RemoteBrowserConnection, path: String) {
        cancelRemoteFileOpen()
        val normalizedPath = RemotePath.normalize(path)
        val identity = remoteDirectoryIdentity(connection.profile.id, normalizedPath)
        val state = NetworkUiState(connectedProfile = connection.profile, path = normalizedPath, loading = true)
            .withDirectoryDisplaySettings(savedDirectoryDisplaySettings(identity))
            .withDirectorySortSettings(savedDirectorySortSettings(identity))
        remoteTabs.add(connection, state)
        onRemoteBrowserChanged()
    }

    private fun onRemoteBrowserChanged() {
        resetRemoteSync()
        publishRemoteBrowser()
        remoteTabs.active?.takeIf { it.needsListing && it.listJob?.isActive != true }?.let(::listRemoteTab)
    }

    private fun publishRemoteBrowser() {
        val tab = remoteTabs.active
        activeRemoteConnection = tab?.connection
        _networkState.update { previous ->
            (tab?.state ?: NetworkUiState()).copy(
                profiles = previous.profiles,
                browserTabId = tab?.id,
                sftpTabs = remoteTabs.sftpItems(),
                connecting = previous.connecting,
                connectionError = previous.connectionError,
            )
        }
    }

    private fun updateRemoteTab(tab: RemoteBrowserTabs.Tab, transform: (NetworkUiState) -> NetworkUiState) {
        if (!remoteTabs.contains(tab)) return
        tab.state = transform(tab.state)
        if (remoteTabs.active === tab) publishRemoteBrowser() else tab.trimIfInactive()
    }

    private fun updateActiveRemoteTab(transform: (NetworkUiState) -> NetworkUiState) {
        remoteTabs.active?.let { updateRemoteTab(it, transform) }
    }

    private fun updateRemoteFolderPreferences(profileId: String, path: String, transform: (NetworkUiState) -> NetworkUiState) {
        remoteTabs.all().filter { it.connection.profile.id == profileId && it.state.path == path }.forEach { tab ->
            tab.state = transform(tab.state)
        }
        publishRemoteBrowser()
    }

    fun isRemoteBrowserPage(tabId: String?, path: String): Boolean =
        tabId != null && _networkState.value.let { it.browserTabId == tabId && it.path == path }

    fun navigateRemote(path: String): Boolean {
        val target = RemotePath.normalize(path)
        val current = _networkState.value
        if (target == current.path) return false
        val profileId = current.connectedProfile?.id ?: return false
        val identity = remoteDirectoryIdentity(profileId, target)
        val displaySettings = savedDirectoryDisplaySettings(identity)
        val sortSettings = savedDirectorySortSettings(identity)
        cancelRemoteFileOpen()
        updateActiveRemoteTab {
            it.copy(
                path = target,
                entries = emptyList(),
                selectedPaths = emptySet(),
                backHistory = (it.backHistory + it.path).takeLast(50),
                forwardHistory = emptyList(),
                loading = true,
                error = null,
            ).withDirectoryDisplaySettings(displaySettings)
                .withDirectorySortSettings(sortSettings)
        }
        resetRemoteSync()
        refreshRemote(target)
        return true
    }

    fun navigateRemoteBack(): Boolean {
        val current = _networkState.value
        val target = current.backHistory.lastOrNull() ?: return false
        val profileId = current.connectedProfile?.id ?: return false
        val identity = remoteDirectoryIdentity(profileId, target)
        val displaySettings = savedDirectoryDisplaySettings(identity)
        val sortSettings = savedDirectorySortSettings(identity)
        cancelRemoteFileOpen()
        updateActiveRemoteTab {
            it.copy(
                path = target,
                entries = emptyList(),
                selectedPaths = emptySet(),
                backHistory = it.backHistory.dropLast(1),
                forwardHistory = (it.forwardHistory + it.path).takeLast(50),
                loading = true,
                error = null,
            ).withDirectoryDisplaySettings(displaySettings)
                .withDirectorySortSettings(sortSettings)
        }
        resetRemoteSync()
        refreshRemote(target)
        return true
    }

    fun navigateRemoteForward(): Boolean {
        val current = _networkState.value
        val target = current.forwardHistory.lastOrNull() ?: return false
        val profileId = current.connectedProfile?.id ?: return false
        val identity = remoteDirectoryIdentity(profileId, target)
        val displaySettings = savedDirectoryDisplaySettings(identity)
        val sortSettings = savedDirectorySortSettings(identity)
        cancelRemoteFileOpen()
        updateActiveRemoteTab {
            it.copy(
                path = target,
                entries = emptyList(),
                selectedPaths = emptySet(),
                backHistory = (it.backHistory + it.path).takeLast(50),
                forwardHistory = it.forwardHistory.dropLast(1),
                loading = true,
                error = null,
            ).withDirectoryDisplaySettings(displaySettings)
                .withDirectorySortSettings(sortSettings)
        }
        resetRemoteSync()
        refreshRemote(target)
        return true
    }

    fun navigateRemoteUp(): Boolean {
        val current = _networkState.value.path
        if (current == "/") return false
        return navigateRemote(RemotePath.normalize("$current/.."))
    }

    fun openRemoteEntry(entry: RemoteEntry) {
        if (entry.directory) {
            navigateRemote(entry.path)
            return
        }
        val tab = remoteTabs.active ?: return
        val path = tab.state.path
        val profile = tab.connection.profile
        val client = tab.connection.client
        if (entry.sizeBytes !in 0..RemotePreviewCache.MAX_FILE_BYTES) {
            message("Nuotolinis failas per didelis greitajai peržiūrai. Naudokite „Kopijuoti į telefoną“.", true)
            return
        }

        cancelRemoteFileOpen()
        val requestId = ++remoteFileOpenRequestId
        remoteFileOpenJob = viewModelScope.launch {
            var destination: File? = null
            updateRemoteTab(tab) { it.copy(openingPath = entry.path) }
            try {
                destination = withContext(Dispatchers.IO) {
                    remotePreviewCache.createDestination(profile.id, entry)
                }
                client.download(
                    remotePath = entry.path,
                    localDestination = requireNotNull(destination),
                    operation = OperationContext.background(),
                    maxBytes = RemotePreviewCache.MAX_FILE_BYTES,
                )
                withContext(Dispatchers.IO) {
                    remotePreviewCache.validateCompleted(requireNotNull(destination))
                }
                if (remoteTabs.active !== tab || tab.state.path != path || remoteFileOpenRequestId != requestId) {
                    withContext(Dispatchers.IO) { remotePreviewCache.discard(destination) }
                    return@launch
                }

                val cachedFile = requireNotNull(destination)
                val kind = FileSystemRules.detectKind(entry.name, mimeType = null, isDirectory = false)
                val openedTarget = if (kind == EntryKind.ARCHIVE) {
                    val previewEntry = FileEntry(
                        absolutePath = cachedFile.absolutePath,
                        name = entry.name,
                        kind = kind,
                        sizeBytes = cachedFile.length().coerceAtLeast(0),
                        modifiedAtMillis = entry.modifiedAtMillis ?: cachedFile.lastModified().coerceAtLeast(0),
                        isHidden = entry.name.startsWith('.'),
                        isReadable = cachedFile.canRead(),
                        isWritable = false,
                    )
                    val archiveTarget = PreviewTarget.RemoteArchive(
                        remote = entry,
                        file = previewEntry,
                        profileId = profile.id,
                        connectionName = profile.name,
                        entries = emptyList(),
                    )
                    openArchivePreview(archiveTarget)
                    return@launch
                } else {
                    PreviewTarget.RemoteFile(
                        remote = entry,
                        cachedFile = cachedFile,
                        profileId = profile.id,
                        connectionName = profile.name,
                    )
                }
                val previousTarget = _preview.value
                _preview.value = openedTarget
                val previousFile = previousTarget.remoteCachedFile()
                if (previousFile != null && previousFile.absolutePath != cachedFile.absolutePath) {
                    withContext(Dispatchers.IO) { remotePreviewCache.discard(previousFile) }
                }
            } catch (cancelled: CancellationException) {
                withContext(NonCancellable + Dispatchers.IO) { remotePreviewCache.discard(destination) }
                throw cancelled
            } catch (_: Throwable) {
                withContext(Dispatchers.IO) { remotePreviewCache.discard(destination) }
                if (remoteTabs.active === tab && remoteFileOpenRequestId == requestId) message("Nuotolinio failo atidaryti nepavyko", true)
            } finally {
                if (remoteFileOpenRequestId == requestId) {
                    updateRemoteTab(tab) { it.copy(openingPath = null) }
                    remoteFileOpenJob = null
                }
            }
        }
    }

    fun toggleRemoteHidden() {
        updateActiveRemoteTab { state ->
            val updated = state.copy(includeHidden = !state.includeHidden)
            val available = visibleRemoteEntries(updated).map(RemoteEntry::path)
            updated.copy(selectedPaths = RemoteSelectionRules.retainAvailable(updated.selectedPaths, available))
        }
    }

    fun toggleRemoteGrid() {
        val current = _networkState.value
        setRemoteDirectoryDisplaySettings(
            current.directoryDisplaySettings().copy(
                layoutMode = if (current.grid) DirectoryLayoutMode.LIST else DirectoryLayoutMode.GRID,
                showThumbnails = false,
            ),
        )
    }

    fun setRemoteDirectoryDisplaySettings(settings: DirectoryDisplaySettings) {
        val current = _networkState.value
        val profileId = current.connectedProfile?.id ?: return
        val remoteSettings = settings.copy(showThumbnails = false)
        val identity = remoteDirectoryIdentity(profileId, current.path)
        runCatching { graph.navigation.setDirectoryDisplaySettings(identity, remoteSettings) }
            .onSuccess { updateRemoteFolderPreferences(profileId, current.path) { it.withDirectoryDisplaySettings(remoteSettings) } }
            .onFailure { message(it.message ?: "Katalogo vaizdo nustatymo išsaugoti nepavyko", true) }
    }

    fun setRemoteSort(mode: SortMode) {
        val snapshot = _networkState.value
        val profileId = snapshot.connectedProfile?.id ?: return
        val next = DirectorySortSettings(
            mode = mode,
            direction = if (snapshot.sortMode == mode && snapshot.sortDirection == SortDirection.ASCENDING) {
                SortDirection.DESCENDING
            } else {
                SortDirection.ASCENDING
            },
        )
        val identity = remoteDirectoryIdentity(profileId, snapshot.path)
        runCatching { graph.navigation.setDirectorySortSettings(identity, next) }
            .onSuccess { updateRemoteFolderPreferences(profileId, snapshot.path) { it.withDirectorySortSettings(next) } }
            .onFailure { message(it.message ?: "Katalogo rūšiavimo nustatymo išsaugoti nepavyko", true) }
    }

    private val _networkProfileEditor = MutableStateFlow<NetworkProfile?>(null)
    val networkProfileEditor = _networkProfileEditor.asStateFlow()

    fun openNetworkProfileEditor(profile: NetworkProfile) {
        _networkProfileEditor.value = profile
        _section.value = AppSection.CONNECTIONS
    }

    fun consumeNetworkProfileEditor() { _networkProfileEditor.value = null }

    fun openCloudProfile(profile: NetworkProfile) {
        _section.value = AppSection.CONNECTIONS
        connectNetwork(profile)
    }

    fun setRemoteSort(mode: SortMode, direction: SortDirection) {
        val snapshot = _networkState.value
        val profileId = snapshot.connectedProfile?.id ?: return
        val next = DirectorySortSettings(mode, direction)
        val identity = remoteDirectoryIdentity(profileId, snapshot.path)
        runCatching { graph.navigation.setDirectorySortSettings(identity, next) }
            .onSuccess { updateRemoteFolderPreferences(profileId, snapshot.path) { it.withDirectorySortSettings(next) } }
            .onFailure { message(it.message ?: "Katalogo rūšiavimo nustatymo išsaugoti nepavyko", true) }
    }

    fun refreshRemote(path: String = _networkState.value.path) {
        val tab = remoteTabs.active ?: return
        if (tab.state.path == RemotePath.normalize(path)) listRemoteTab(tab)
    }

    private fun listRemoteTab(tab: RemoteBrowserTabs.Tab) {
        val path = tab.state.path
        val request = ++tab.listRequest
        tab.listJob?.cancel()
        tab.needsListing = false
        updateRemoteTab(tab) { it.copy(loading = true, error = null) }
        tab.listJob = viewModelScope.launch {
            try {
                val entries = tab.connection.client.list(path)
                ensureActive()
                if (tab.listRequest == request && tab.state.path == path) {
                    tab.needsListing = false
                    updateRemoteTab(tab) { state ->
                        val updated = state.copy(entries = entries, loading = false)
                        val available = if (updated.selectedPaths.isEmpty()) emptyList() else visibleRemoteEntries(updated).map(RemoteEntry::path)
                        updated.copy(selectedPaths = RemoteSelectionRules.retainAvailable(updated.selectedPaths, available))
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                if (tab.listRequest == request && tab.state.path == path) updateRemoteTab(tab) {
                    it.copy(loading = false, error = RemoteErrorPresenter.present(tab.connection.profile.protocol, RemoteOperation.LIST, error))
                }
            } finally {
                if (tab.listRequest == request) tab.listJob = null
            }
        }
    }

    private fun remoteFolderChanged(connection: RemoteBrowserConnection, path: String) {
        remoteTabs.all().filter { it.connection === connection && it.state.path == path }.forEach { tab ->
            if (remoteTabs.active === tab) listRemoteTab(tab) else {
                tab.listRequest += 1
                tab.listJob?.cancel()
                tab.listJob = null
                tab.needsListing = true
                tab.state = tab.state.copy(entries = emptyList(), loading = true, error = null)
            }
        }
    }

    private fun refreshRemoteAfterEdit(profileId: String, path: String) {
        remoteTabs.connection(profileId)?.let { remoteFolderChanged(it, RemotePath.normalize("$path/..")) }
    }

    fun toggleRemoteSelection(path: String) {
        var limitReached = false
        updateActiveRemoteTab { state ->
            val available = visibleRemoteEntries(state).map(RemoteEntry::path)
            val result = RemoteSelectionRules.toggle(
                current = state.selectedPaths,
                availablePaths = available,
                path = path,
                maximum = RemoteCopyEngine.MAX_SELECTED_ROOTS,
            )
            limitReached = result.limitReached
            state.copy(selectedPaths = result.selectedPaths)
        }
        if (limitReached) message("Vienu metu galima pasirinkti iki ${RemoteCopyEngine.MAX_SELECTED_ROOTS} failų ar aplankų", true)
    }

    fun selectAllRemote() {
        var limitReached = false
        updateActiveRemoteTab { state ->
            val result = RemoteSelectionRules.selectAll(
                availablePaths = visibleRemoteEntries(state).map(RemoteEntry::path),
                maximum = RemoteCopyEngine.MAX_SELECTED_ROOTS,
            )
            limitReached = result.limitReached
            state.copy(selectedPaths = result.selectedPaths)
        }
        if (limitReached) message("Pasirinkti pirmi ${RemoteCopyEngine.MAX_SELECTED_ROOTS} elementų", true)
    }

    fun selectRemotePaths(paths: List<String>) {
        var limitReached = false
        updateActiveRemoteTab { state ->
            val available = visibleRemoteEntries(state).map(RemoteEntry::path).toHashSet()
            val requested = paths.filter(available::contains).distinct()
            val result = RemoteSelectionRules.selectAll(requested, RemoteCopyEngine.MAX_SELECTED_ROOTS)
            limitReached = result.limitReached
            state.copy(selectedPaths = result.selectedPaths)
        }
        if (limitReached) message("Pasirinkti pirmi ${RemoteCopyEngine.MAX_SELECTED_ROOTS} elementų", true)
    }

    fun setRemoteSelection(paths: List<String>, selected: Boolean) {
        if (paths.isEmpty()) return
        var limitReached = false
        updateActiveRemoteTab { state ->
            val result = RemoteSelectionRules.set(
                current = state.selectedPaths,
                availablePaths = visibleRemoteEntries(state).map(RemoteEntry::path),
                paths = paths,
                selected = selected,
                maximum = RemoteCopyEngine.MAX_SELECTED_ROOTS,
            )
            limitReached = result.limitReached
            state.copy(selectedPaths = result.selectedPaths)
        }
        if (limitReached) message("Vienu metu galima pasirinkti iki ${RemoteCopyEngine.MAX_SELECTED_ROOTS} failų ar aplankų", true)
    }

    fun clearRemoteSelection() {
        updateActiveRemoteTab { it.copy(selectedPaths = emptySet()) }
    }

    fun copyRemoteSelection() {
        val state = _networkState.value
        val entries = state.entries.filter { it.path in state.selectedPaths }
        setRemoteClipboard(entries)
    }

    fun addRemoteSelectionToClipboard() {
        val state = _networkState.value
        val entries = state.entries.filter { it.path in state.selectedPaths }
        setRemoteClipboard(entries, append = true)
    }

    fun copyRemoteEntry(entry: RemoteEntry) {
        setRemoteClipboard(listOf(entry))
    }

    private fun setRemoteClipboard(entries: List<RemoteEntry>, append: Boolean = false) {
        val profile = _networkState.value.connectedProfile ?: return
        val additional = entries.map { entry ->
            AfSourceRef(
                location = AfLocationRef.remote(profile.id, profile.name, entry.path),
                displayName = entry.name,
            ).normalized()
        }
        val existing = if (append) {
            val current = _afClipboard.value
            if (current == null) {
                message("Nėra kopijavimo rinkinio, kurį būtų galima papildyti", true)
                return
            }
            if (current.moveAfterVerifiedCopies) {
                message("Iškirptų elementų negalima maišyti su „Kopijuoti daugiau“. Pradėkite naują rinkinį.", true)
                return
            }
            current.sources
        } else {
            emptyList()
        }
        val merged = ClipboardMergeRules.merge(
            existing = existing,
            additional = additional,
            maximum = AfWorkflowLimits.MAX_SOURCE_ROOTS,
            key = { source -> "${source.kind}:${source.location.identityKey()}:${source.archiveEntryPath.orEmpty()}" },
        )
        if (merged.items.isEmpty()) return
        _afClipboard.value = AfClipboardState(merged.items)
        val onlyThisProfile = merged.items.all {
            it.kind == com.affilemanager.app.workflow.AfSourceKind.FILE_SYSTEM &&
                it.location.kind == AfLocationKind.REMOTE &&
                it.location.profileId == profile.id
        }
        _remoteClipboard.value = if (onlyThisProfile) {
            val legacyExisting = if (append && _remoteClipboard.value?.profileId == profile.id) {
                _remoteClipboard.value?.entries.orEmpty()
            } else {
                emptyList()
            }
            val legacy = ClipboardMergeRules.merge(
                existing = legacyExisting,
                additional = entries,
                maximum = RemoteCopyEngine.MAX_SELECTED_ROOTS,
                key = { entry -> RemotePath.normalize(entry.path) },
            )
            RemoteClipboardState(profile.id, legacy.items)
        } else {
            null
        }
        _clipboard.value = null
        clearRemoteSelection()
        if (append) {
            message(
                if (merged.addedCount == 0) {
                    "Visi pasirinkti elementai jau yra kopijavimo rinkinyje (iš viso ${merged.items.size})"
                } else {
                    "Iš šio serverio pridėta: ${merged.addedCount} · iš viso ${merged.items.size}"
                },
            )
        } else {
            message("Nukopijuota iš serverio: ${merged.items.size}")
        }
        if (merged.limitReached) {
            message("Pasiekta kopijavimo rinkinio riba: ${AfWorkflowLimits.MAX_SOURCE_ROOTS} elementų", true)
        }
    }

    fun connectSavedNetworkProfile(profileId: String) {
        viewModelScope.launch {
            val profile = graph.networkProfiles.list().firstOrNull { it.id == profileId }
            if (profile == null) {
                setRemoteConnectionError(RemoteErrorPresenter.invalidProfile("Profilis neberastas"))
            } else {
                connectNetwork(profile)
            }
        }
    }

    fun pasteRemoteClipboard(destinationPanel: PanelId = _activePanel.value): Boolean {
        val clipboard = _remoteClipboard.value ?: return false
        val profile = _networkState.value.connectedProfile
        if (profile == null || profile.id != clipboard.profileId || remoteClient == null) {
            message("Serverio iškarpinė nebegalioja; prisijunkite prie to paties serverio", true)
            return false
        }
        return enqueueRemoteDownload(clipboard.entries, destinationPanel)
    }

    fun remoteDownloadSelection(destinationPanel: PanelId = _activePanel.value) {
        val state = _networkState.value
        val entries = state.entries.filter { it.path in state.selectedPaths }
        if (entries.isEmpty()) return
        if (enqueueRemoteDownload(entries, destinationPanel)) clearRemoteSelection()
    }

    fun remoteDownload(entry: RemoteEntry, destinationPanel: PanelId = _activePanel.value) {
        enqueueRemoteDownload(listOf(entry), destinationPanel)
    }

    private fun enqueueRemoteDownload(entries: List<RemoteEntry>, destinationPanel: PanelId): Boolean {
        val client = remoteClient ?: return false
        if (entries.isEmpty() || entries.size > RemoteCopyEngine.MAX_SELECTED_ROOTS) return false
        val destination = File(panelFlow(destinationPanel).value.path)
        val title = if (entries.size == 1) {
            "Kopijuojama iš serverio: ${entries.first().name}"
        } else {
            "Kopijuojama iš serverio: ${entries.size}"
        }
        return graph.operationManager.submit(title) {
            val result = graph.remoteCopies.download(entries, destination, client, this)
            if (result.failures.isNotEmpty()) {
                completeWithErrors(
                    result.failures.size,
                    result.failures.joinToString("; ") { "${it.sourceName}: ${it.message}" },
                )
            } else {
                note("Nukopijuota į ${destination.absolutePath}")
            }
            if (result.copiedRoots > 0) refreshPanel(destinationPanel)
            entries.asSequence()
                .filterNot(RemoteEntry::directory)
                .map { entry -> File(destination, entry.name) }
                .filter(File::isFile)
                .forEach { copied -> runCatching { graph.recentFiles.recordAdded(copied.absolutePath) } }
            if (result.copiedRoots > 0) refreshRecentFiles()
        }.onFailure { message(it.message ?: "Atsisiuntimo pradėti nepavyko", true) }.isSuccess
    }

    fun remoteUpload(localPaths: List<String>, remoteDirectory: String = _networkState.value.path): Boolean {
        val connection = remoteTabs.active?.connection ?: return false
        val sources = localPaths.distinct().map(::File)
        if (sources.isEmpty() || sources.size > RemoteCopyEngine.MAX_SELECTED_ROOTS) return false
        val normalizedRemoteDirectory = RemotePath.normalize(remoteDirectory)
        return graph.operationManager.submit("Kopijuojama į serverį: ${sources.size}") {
            val result = graph.remoteCopies.upload(sources, normalizedRemoteDirectory, connection.client, this)
            if (result.failures.isNotEmpty()) {
                completeWithErrors(
                    result.failures.size,
                    result.failures.joinToString("; ") { "${it.sourceName}: ${it.message}" },
                )
            } else {
                note("Nukopijuota į $normalizedRemoteDirectory")
            }
            if (result.copiedRoots > 0) withContext(Dispatchers.Main.immediate) {
                remoteFolderChanged(connection, normalizedRemoteDirectory)
            }
        }.onFailure { message(it.message ?: "Įkėlimo pradėti nepavyko", true) }.isSuccess
    }

    fun pasteLocalClipboardToRemote(): Boolean {
        val clipboard = _clipboard.value ?: return false
        if (clipboard.source != ClipboardSource.LOCAL) {
            message("Į serverį pirmiausia nukopijuokite failą iš apsaugotos vietos į telefoną", true)
            return false
        }
        if (clipboard.mode != ClipboardMode.COPY) {
            message("Į serverį galima įklijuoti tik nukopijuotus, ne iškirptus elementus", true)
            return false
        }
        return remoteUpload(clipboard.paths)
    }

    suspend fun listLocalDirectoryForUpload(path: String): Result<List<FileEntry>> = graph.localFiles.list(
        directoryPath = path,
        includeHidden = false,
        sortMode = SortMode.NAME,
        sortDirection = SortDirection.ASCENDING,
    )

    suspend fun listLocalPickerDirectory(path: String, includeHidden: Boolean): Result<List<FileEntry>> = graph.localFiles.list(
        directoryPath = path, includeHidden = includeHidden, sortMode = SortMode.NAME, sortDirection = SortDirection.ASCENDING)

    suspend fun listNearbyPickerDirectory(path: String, includeHidden: Boolean = false): Result<List<FileEntry>> =
        graph.nearbySourceReader.list(path, includeHidden)

    fun nearbyPickerParent(path: String): String? = graph.nearbySourceReader.parent(path)

    suspend fun loadLocalPickerCategory(category: FileCategory, root: StorageRoot, offset: Int, includeHidden: Boolean): Result<com.affilemanager.app.data.FileCategoryPage> =
        withContext(Dispatchers.IO) { runCatching {
            require(_roots.value.any { it.path == root.path && it.kind == root.kind }) { "Saugykla nepasiekiama" }
            val scope = when(root.kind) {
                com.affilemanager.app.model.StorageRootKind.INTERNAL -> CategoryStorageScope.INTERNAL
                com.affilemanager.app.model.StorageRootKind.USB_STORAGE -> CategoryStorageScope.USB
                com.affilemanager.app.model.StorageRootKind.SD_CARD -> CategoryStorageScope.SD_CARD
                else -> CategoryStorageScope.ALL
            }
            val page = graph.fileCategories.loadBrowsePage(category, offset, SortMode.NAME, SortDirection.ASCENDING, storageScope = scope,
                includeHidden = includeHidden)
            page.copy(entries = page.entries.filter { entry ->
                ensureActive()
                FileSystemRules.isContained(File(root.path), entry.file) &&
                    (includeHidden || !entry.absolutePath.replace('\\', '/').split('/').any { it.startsWith('.') })
            })
        }.onFailure { if (it is CancellationException) throw it } }

    fun remoteCreateDirectory(name: String) {
        remoteCreateItem(name, directory = true)
    }

    fun remoteCreateFile(name: String) {
        remoteCreateItem(name, directory = false)
    }

    private fun remoteCreateItem(name: String, directory: Boolean) {
        val tab = remoteTabs.active ?: return
        val parentPath = tab.state.path
        val safeName = FileSystemRules.validateFileName(name).fold(
            onSuccess = { it },
            onFailure = {
                message(it.message ?: "Netinkamas pavadinimas", true)
                return
            },
        )
        val operation = if (directory) RemoteOperation.CREATE_DIRECTORY else RemoteOperation.CREATE_FILE
        performRemoteMutation(tab, parentPath, operation) { client ->
            val target = RemotePath.join(parentPath, safeName)
            if (directory) client.createDirectory(target) else client.createFile(target)
        }
    }

    fun remoteRename(entry: RemoteEntry, name: String) {
        val tab = remoteTabs.active ?: return
        val parent = RemotePath.normalize("${entry.path}/..")
        if (tab.state.path != parent) return
        performRemoteMutation(tab, parent, RemoteOperation.RENAME) { client ->
            client.rename(entry.path, RemotePath.join(parent, name))
        }
    }

    private fun performRemoteMutation(tab: RemoteBrowserTabs.Tab, path: String, operation: RemoteOperation,
                                      action: suspend (RemoteClient) -> Unit) {
        if (!remoteMutations.add(tab.connection)) {
            message("Operacija jau vykdoma", true)
            return
        }
        val requestAtStart = tab.listRequest
        updateRemoteTab(tab) { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            try {
                action(tab.connection.client)
                remoteFolderChanged(tab.connection, path)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                val info = RemoteErrorPresenter.present(tab.connection.profile.protocol, operation, error)
                if (remoteTabs.contains(tab) && tab.state.path == path && tab.listRequest == requestAtStart) {
                    updateRemoteTab(tab) { it.copy(loading = false, error = info) }
                } else message(info.title, true)
            } finally { remoteMutations.remove(tab.connection) }
        }
    }

    fun remoteDelete(entry: RemoteEntry) {
        remoteDelete(listOf(entry))
    }

    fun remoteDelete(entries: List<RemoteEntry>) {
        val tab = remoteTabs.active ?: return
        val path = tab.state.path
        val client = tab.connection.client
        val selected = entries.distinctBy { RemotePath.normalize(it.path) }.take(RemoteCopyEngine.MAX_SELECTED_ROOTS)
        if (selected.isEmpty()) return
        graph.operationManager.submit("Šalinama iš serverio: ${selected.size}") {
            var firstFailure: Throwable? = null
            var deleted = 0
            setTotals(selected.size, selected.takeIf { values -> values.none(RemoteEntry::directory) }?.sumOf(RemoteEntry::sizeBytes))
            selected.forEach { entry ->
                checkpoint()
                runCatching { client.delete(entry.path, recursive = entry.directory) }
                    .onSuccess { deleted += 1; progress(itemDelta = 1, byteDelta = entry.sizeBytes.takeIf { !entry.directory } ?: 0L, currentName = entry.name) }
                    .onFailure { if (it is CancellationException) throw it; if (firstFailure == null) firstFailure = it }
            }
            withContext(Dispatchers.Main.immediate) {
                if (tab.state.path == path) updateRemoteTab(tab) {
                    it.copy(selectedPaths = it.selectedPaths - selected.map(RemoteEntry::path).toSet())
                }
                if (deleted > 0) remoteFolderChanged(tab.connection, path)
            }
            val failure = firstFailure
            if (failure != null && deleted > 0) {
                completeWithErrors(selected.size - deleted, "Ištrinta: $deleted, nepavyko ištrinti: ${selected.size - deleted}")
                message("Ištrinta: $deleted, nepavyko ištrinti: ${selected.size - deleted}", true)
            } else if (failure != null) {
                val info = RemoteErrorPresenter.present(tab.connection.profile.protocol, RemoteOperation.DELETE, failure)
                withContext(Dispatchers.Main.immediate) {
                    if (tab.state.path == path) updateRemoteTab(tab) {
                        it.copy(error = info)
                    }
                }
                throw IllegalStateException(info.title)
            }
        }.onFailure { message(it.message ?: "Trynimo pradėti nepavyko", true) }
    }

    suspend fun loadRemoteSelectionInfo(entries: Collection<RemoteEntry>): Result<FileSelectionSummary> = runCatching {
        val client = remoteClient ?: throw IllegalStateException("Server connection is not active")
        RemoteSelectionInfoScanner().scan(entries, client)
    }

    fun setSyncMode(mode: SyncMode) {
        resetRemoteSync()
        _syncState.update { it.copy(mode = mode, preview = null, error = null) }
    }

    fun setSyncConflictPolicy(policy: SyncConflictPolicy) {
        resetRemoteSync()
        _syncState.update { it.copy(conflictPolicy = policy, preview = null, error = null) }
    }

    fun previewSync() {
        val tab = remoteTabs.active ?: return
        val client = tab.connection.client
        val local = activePanelState().path
        val remote = tab.state.path
        val mode = _syncState.value.mode
        val policy = _syncState.value.conflictPolicy
        val request = ++syncPreviewRequestId
        syncPreviewJob?.cancel()
        syncPreviewJob = viewModelScope.launch {
            _syncState.update { it.copy(localRoot = local, remoteRoot = remote, running = true, preview = null, error = null) }
            runCatching { graph.sync.preview(File(local), remote, client, mode, policy) }
                .onSuccess { preview -> if (syncPreviewRequestId == request) _syncState.update { it.copy(preview = preview, running = false) } }
                .onFailure { error ->
                    if (error is CancellationException) throw error
                    if (syncPreviewRequestId == request) _syncState.update { it.copy(running = false, error = error.message) }
                }
        }
    }

    private fun resetRemoteSync() {
        ++syncPreviewRequestId
        syncPreviewJob?.cancel()
        syncPreviewJob = null
        val path = remoteTabs.active?.state?.path
        _syncState.update { state ->
            if (path == null) SyncUiState() else state.copy(remoteRoot = path, localRoot = activePanelState().path,
                running = false, preview = null, error = null)
        }
    }

    fun executeSync() {
        val tab = remoteTabs.active ?: return
        val client = tab.connection.client
        val snapshot = _syncState.value
        if (snapshot.remoteRoot != tab.state.path) return
        val preview = snapshot.preview ?: return
        graph.operationManager.submit("Sinchronizuojama") {
            val fresh = graph.sync.preview(
                File(snapshot.localRoot),
                snapshot.remoteRoot,
                client,
                snapshot.mode,
                snapshot.conflictPolicy,
            )
            require(fresh == preview) { "Turinys pasikeitė po peržiūros; atnaujinkite sinchronizavimo planą" }
            require(fresh.actions.none { it.type == SyncActionType.CONFLICT }) { "Plane liko neišspręstų konfliktų" }
            graph.sync.execute(fresh, File(snapshot.localRoot), snapshot.remoteRoot, client, this)
            withContext(Dispatchers.Main.immediate) { remoteFolderChanged(tab.connection, snapshot.remoteRoot) }
        }.onSuccess {
            _syncState.update { it.copy(preview = null) }
        }.onFailure { message(it.message ?: "Sinchronizavimo pradėti nepavyko", true) }
    }

    fun refreshSyncSchedules() {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { graph.syncSchedules.list() }
                .onSuccess { _syncSchedules.value = it }
                .onFailure { message(it.message ?: "Tvarkaraščių perskaityti nepavyko", true) }
        }
    }

    fun scheduleCurrentSync(intervalHours: Long, unmeteredOnly: Boolean) {
        val profile = _networkState.value.connectedProfile ?: return
        val state = _syncState.value
        val schedule = SyncSchedule(
            id = "",
            profileId = profile.id,
            profileName = profile.name,
            localRoot = activePanelState().path,
            remoteRoot = _networkState.value.path,
            mode = state.mode,
            conflictPolicy = state.conflictPolicy,
            intervalHours = intervalHours,
            unmeteredOnly = unmeteredOnly,
        )
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { graph.syncSchedules.save(schedule) }
                .onSuccess {
                    _syncSchedules.value = graph.syncSchedules.list()
                    message("Sinchronizavimo tvarkaraštis išsaugotas")
                }
                .onFailure { message(it.message ?: "Tvarkaraščio išsaugoti nepavyko", true) }
        }
    }

    fun removeSyncSchedule(id: String) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { graph.syncSchedules.remove(id) }
                .onSuccess { _syncSchedules.value = graph.syncSchedules.list() }
                .onFailure { message(it.message ?: "Tvarkaraščio pašalinti nepavyko", true) }
        }
    }

    fun checkForUpdates() = graph.updates.check(automatic = false)

    fun downloadUpdate(release: AppRelease) = graph.updates.download(release)

    fun installUpdate() = graph.updates.installReady()

    fun disconnectNetwork() {
        val connection = remoteTabs.active?.connection ?: return
        remoteConnectJob?.cancel()
        closeRemoteTabs(remoteTabs.all().filter { it.connection === connection })
    }

    fun cancelOperation(id: String) = graph.durableTransfers.cancel(id)
    fun pauseOperation(id: String) = graph.operationManager.pause(id)
    fun resumeOperation(id: String) = graph.operationManager.resume(id)
    fun retryOperation(id: String) {
        graph.durableTransfers.retry(id).onFailure {
            viewModelScope.launch(Dispatchers.IO) {
                runCatching { graph.workflows.retryExecution(id) }
                    .onFailure { error -> message(error.message ?: "Operacijos pakartoti nepavyko", true) }
            }
        }
    }
    fun dismissFinishedOperations() = graph.operationManager.dismissFinished()

    fun activePanelState(): PanelUiState = panelFlow(_activePanel.value).value

    override fun onCleared() {
        archivePasswords.clear()
        cancelArchiveUnlock()
        workspaceSaveRequests.trySend(currentWorkspace())
        workspaceSaveRequests.close()
        // Let queued writes finish, then release the workers' reference to this screen.
        sharePreferenceSaveRequests.close()
        searchDraftSaveRequests.close()
        recentFilesJob?.cancel()
        recentFilesJob = null
        cancelRemoteFileOpen()
        fileEditRequestId += 1
        fileEditJob?.cancel()
        val editSession = _fileEditState.value.session
        val previewTarget = _preview.value
        _fileEditState.value = FileEditUiState()
        _preview.value = null
        graph.applicationScope.launch {
            graph.editSessions.discard(editSession)
            remotePreviewCache.discard(previewTarget.remoteCachedFile())
            graph.privilegedFiles.discardPreview(previewTarget.privilegedCachedFile())
            discardArchiveMaterializations()
        }
        remoteConnectJob?.cancel()
        syncPreviewJob?.cancel()
        retireRemoteConnections(remoteTabs.remove(remoteTabs.all()))
        activeRemoteConnection = null
    }

    private fun savedThumbnailMode(directoryIdentity: String): Boolean = runCatching {
        graph.navigation.thumbnailsEnabled(directoryIdentity)
    }.onFailure {
        message(it.message ?: "Katalogo vaizdo nustatymo perskaityti nepavyko", true)
    }.getOrDefault(false)

    private fun savedDirectoryDisplaySettings(
        directoryIdentity: String,
        fallbackGrid: Boolean = false,
    ): DirectoryDisplaySettings {
        val saved = runCatching { graph.navigation.directoryDisplaySettings(directoryIdentity) }
            .onFailure { message(it.message ?: "Katalogo vaizdo nustatymo perskaityti nepavyko", true) }
            .getOrNull()
        return saved ?: DirectoryDisplaySettings(
            layoutMode = if (fallbackGrid) DirectoryLayoutMode.GRID else DirectoryLayoutMode.LIST,
            showThumbnails = savedThumbnailMode(directoryIdentity),
        )
    }

    private fun savedDirectorySortSettings(directoryIdentity: String): DirectorySortSettings = runCatching {
        graph.navigation.directorySortSettings(directoryIdentity)
    }.onFailure {
        message(it.message ?: "Katalogo rūšiavimo nustatymo perskaityti nepavyko", true)
    }.getOrDefault(DirectorySortSettings())

    private fun remoteDirectoryIdentity(profileId: String, path: String): String =
        "remote:$profileId:${RemotePath.normalize(path)}"

    private fun fileCategoryIdentity(category: FileCategory): String =
        "virtual:category/${category.name.lowercase()}"

    private fun safDirectoryIdentity(uri: String): String = "saf:$uri"

    private fun trashDirectoryIdentity(itemId: String?, relativePath: String): String = if (itemId == null) {
        "virtual:trash/root"
    } else {
        "virtual:trash/$itemId/${TrashPathRules.normalize(relativePath)}"
    }

    private fun WorkspaceTab.toPanelUiState(): PanelUiState {
        val saved = runCatching { graph.navigation.directoryDisplaySettings(path) }.getOrNull()
        val savedSort = runCatching { graph.navigation.directorySortSettingsOverride(path) }.getOrNull()
        val settings = saved ?: DirectoryDisplaySettings(
            layoutMode = if (grid) DirectoryLayoutMode.GRID else DirectoryLayoutMode.LIST,
            showThumbnails = runCatching { graph.navigation.thumbnailsEnabled(path) }.getOrDefault(false),
        )
        return PanelUiState(
            path = path,
            sortMode = savedSort?.mode ?: sortMode,
            sortDirection = savedSort?.direction ?: sortDirection,
            includeHidden = includeHidden,
            backHistory = backHistory,
            forwardHistory = forwardHistory,
            returnToHomeAtBoundary = returnToHomeAtBoundary,
        ).withDirectoryDisplaySettings(settings)
    }

    private fun PanelUiState.directoryDisplaySettings(): DirectoryDisplaySettings = DirectoryDisplaySettings(
        layoutMode = if (grid) DirectoryLayoutMode.GRID else DirectoryLayoutMode.LIST,
        iconScalePercent = iconScalePercent,
        spacingScalePercent = spacingScalePercent,
        gridColumns = gridColumns,
        gridColumnsLandscape = gridColumnsLandscape,
        gridStyle = gridStyle,
        showThumbnails = showThumbnails,
    )

    private fun FileCategoryUiState.fileCategoryDisplaySettings(): DirectoryDisplaySettings = DirectoryDisplaySettings(
        layoutMode = if (grid) DirectoryLayoutMode.GRID else DirectoryLayoutMode.LIST,
        iconScalePercent = iconScalePercent,
        spacingScalePercent = spacingScalePercent,
        gridColumns = gridColumns,
        gridColumnsLandscape = gridColumnsLandscape,
        gridStyle = gridStyle,
        showThumbnails = showThumbnails,
    )

    private fun FileCategoryUiState.withFileCategoryDisplaySettings(
        settings: DirectoryDisplaySettings,
    ): FileCategoryUiState = copy(
        grid = settings.layoutMode == DirectoryLayoutMode.GRID,
        iconScalePercent = settings.iconScalePercent,
        spacingScalePercent = settings.spacingScalePercent,
        gridColumns = settings.gridColumns,
        gridColumnsLandscape = settings.gridColumnsLandscape,
        gridStyle = settings.gridStyle,
        showThumbnails = settings.showThumbnails,
    )

    private fun TrashBrowserUiState.trashDisplaySettings(): DirectoryDisplaySettings = DirectoryDisplaySettings(
        layoutMode = if (grid) DirectoryLayoutMode.GRID else DirectoryLayoutMode.LIST,
        iconScalePercent = iconScalePercent,
        spacingScalePercent = spacingScalePercent,
        gridColumns = gridColumns,
        gridColumnsLandscape = gridColumnsLandscape,
        gridStyle = gridStyle,
        showThumbnails = showThumbnails,
    )

    private fun TrashBrowserUiState.withTrashDisplaySettings(settings: DirectoryDisplaySettings): TrashBrowserUiState = copy(
        grid = settings.layoutMode == DirectoryLayoutMode.GRID,
        iconScalePercent = settings.iconScalePercent,
        spacingScalePercent = settings.spacingScalePercent,
        gridColumns = settings.gridColumns,
        gridColumnsLandscape = settings.gridColumnsLandscape,
        gridStyle = settings.gridStyle,
        showThumbnails = settings.showThumbnails,
    )

    private fun TrashBrowserUiState.withTrashSortSettings(settings: DirectorySortSettings): TrashBrowserUiState = copy(
        sortMode = settings.mode,
        sortDirection = settings.direction,
    )

    private fun SafBrowserUiState.safDisplaySettings(): DirectoryDisplaySettings = DirectoryDisplaySettings(
        layoutMode = if (grid) DirectoryLayoutMode.GRID else DirectoryLayoutMode.LIST,
        iconScalePercent = iconScalePercent,
        spacingScalePercent = spacingScalePercent,
        gridColumns = gridColumns,
        gridColumnsLandscape = gridColumnsLandscape,
        gridStyle = gridStyle,
        showThumbnails = showThumbnails,
    )

    private fun SafBrowserUiState.withSafDisplaySettings(settings: DirectoryDisplaySettings): SafBrowserUiState = copy(
        grid = settings.layoutMode == DirectoryLayoutMode.GRID,
        iconScalePercent = settings.iconScalePercent,
        spacingScalePercent = settings.spacingScalePercent,
        gridColumns = settings.gridColumns,
        gridColumnsLandscape = settings.gridColumnsLandscape,
        gridStyle = settings.gridStyle,
        showThumbnails = settings.showThumbnails,
    )

    private fun PanelUiState.withDirectoryDisplaySettings(settings: DirectoryDisplaySettings): PanelUiState = copy(
        grid = settings.layoutMode == DirectoryLayoutMode.GRID,
        iconScalePercent = settings.iconScalePercent,
        spacingScalePercent = settings.spacingScalePercent,
        gridColumns = settings.gridColumns,
        gridColumnsLandscape = settings.gridColumnsLandscape,
        gridStyle = settings.gridStyle,
        showThumbnails = settings.showThumbnails,
    )

    private fun PanelUiState.withDirectorySortSettings(settings: DirectorySortSettings): PanelUiState = copy(
        sortMode = settings.mode,
        sortDirection = settings.direction,
    )

    private fun NetworkUiState.directoryDisplaySettings(): DirectoryDisplaySettings = DirectoryDisplaySettings(
        layoutMode = if (grid) DirectoryLayoutMode.GRID else DirectoryLayoutMode.LIST,
        iconScalePercent = iconScalePercent,
        spacingScalePercent = spacingScalePercent,
        gridColumns = gridColumns,
        gridColumnsLandscape = gridColumnsLandscape,
        gridStyle = gridStyle,
        showThumbnails = false,
    )

    private fun NetworkUiState.withDirectoryDisplaySettings(settings: DirectoryDisplaySettings): NetworkUiState = copy(
        grid = settings.layoutMode == DirectoryLayoutMode.GRID,
        iconScalePercent = settings.iconScalePercent,
        spacingScalePercent = settings.spacingScalePercent,
        gridColumns = settings.gridColumns,
        gridColumnsLandscape = settings.gridColumnsLandscape,
        gridStyle = settings.gridStyle,
    )

    private fun NetworkUiState.withDirectorySortSettings(settings: DirectorySortSettings): NetworkUiState = copy(
        sortMode = settings.mode,
        sortDirection = settings.direction,
    )

    private fun tabsFlow(panel: PanelId): MutableStateFlow<PanelWorkspace> = if (panel == PanelId.LEFT) _leftTabs else _rightTabs

    private fun PanelWorkspace.withGlobalDisplayDefaults(
        settings: DirectoryDisplaySettings,
        sortMode: SortMode,
        sortDirection: SortDirection,
    ): PanelWorkspace = copy(
        tabs = tabs.map { tab ->
            tab.copy(
                grid = settings.layoutMode == DirectoryLayoutMode.GRID,
                sortMode = sortMode,
                sortDirection = sortDirection,
            )
        },
    )

    private fun syncActiveTab(panel: PanelId, persist: Boolean = true) {
        val state = panelFlow(panel).value
        tabsFlow(panel).update { workspace ->
            workspace.copy(
                tabs = workspace.tabs.map { tab ->
                    if (tab.id == workspace.activeTabId) {
                        tab.copy(
                            path = state.path,
                            backHistory = state.backHistory.takeLast(50),
                            forwardHistory = state.forwardHistory.takeLast(50),
                            sortMode = state.sortMode,
                            sortDirection = state.sortDirection,
                            includeHidden = state.includeHidden,
                            grid = state.grid,
                            returnToHomeAtBoundary = state.returnToHomeAtBoundary,
                        )
                    } else tab
                },
            )
        }
        if (persist) persistWorkspace()
    }

    private fun currentWorkspace(): WorkspaceSession = WorkspaceSession(left = _leftTabs.value, right = _rightTabs.value)

    private fun persistWorkspace() {
        if (workspaceSaveRequests.trySend(currentWorkspace()).isFailure) {
            message("Darbo sesijos išsaugojimo eilė nepasiekiama", true)
        }
    }

    private fun panelFlow(panel: PanelId): MutableStateFlow<PanelUiState> = if (panel == PanelId.LEFT) _leftPanel else _rightPanel

    private fun panelRefreshJob(panel: PanelId): Job? = if (panel == PanelId.LEFT) leftPanelRefreshJob else rightPanelRefreshJob

    private fun setPanelRefreshJob(panel: PanelId, job: Job) {
        if (panel == PanelId.LEFT) leftPanelRefreshJob = job else rightPanelRefreshJob = job
    }

    private fun PanelUiState.matchesListingRequest(request: PanelUiState): Boolean =
        path == request.path && includeHidden == request.includeHidden && sortMode == request.sortMode && sortDirection == request.sortDirection

    private fun scheduleBatchRenamePreview(immediate: Boolean) {
        batchRenamePreviewJob?.cancel()
        val snapshot = _batchRename.value
        if (!snapshot.open) return
        batchRenamePreviewJob = viewModelScope.launch {
            if (!immediate) delay(150)
            try {
                val preview = graph.batchRename.preview(snapshot.sourcePaths, snapshot.spec)
                if (_batchRename.value.open && _batchRename.value.sourcePaths == snapshot.sourcePaths && _batchRename.value.spec == snapshot.spec) {
                    _batchRename.update { it.copy(preview = preview, running = false, error = null) }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                if (_batchRename.value.open && _batchRename.value.sourcePaths == snapshot.sourcePaths && _batchRename.value.spec == snapshot.spec) {
                    _batchRename.update { it.copy(preview = null, running = false, error = error.message) }
                }
            }
        }
    }

    private fun orderedSearchSelection(): List<String> {
        val state = _searchState.value
        return state.results.asSequence()
            .map(FileEntry::absolutePath)
            .filter { it in state.selectedPaths }
            .toList()
    }

    private fun rerunSearchIfVisible() {
        val state = _searchState.value
        if (state.roots.isNotEmpty()) search(state.filters, state.roots)
    }

    private fun message(text: String, error: Boolean = false, action: UiMessageAction? = null) {
        _messages.tryEmit(UiMessage(text, error, action))
    }

    private fun mutateSaf(operation: suspend (String) -> Result<Unit>) {
        val uri = _safBrowser.value.currentUri ?: return
        viewModelScope.launch {
            operation(uri).fold(
                onSuccess = { refreshSafBrowser() },
                onFailure = { message(it.message ?: "Veiksmas nepavyko", true) },
            )
        }
    }

    private fun visibleRemoteEntries(state: NetworkUiState): List<RemoteEntry> = RemoteBrowserRules.displayEntries(
        entries = state.entries,
        includeHidden = state.includeHidden,
        sortMode = state.sortMode,
        sortDirection = state.sortDirection,
    )

    private fun closePreviewImmediately() {
        fileEditRequestId += 1
        fileEditJob?.cancel()
        fileEditJob = null
        val session = _fileEditState.value.session
        val target = _preview.value
        _fileEditState.value = FileEditUiState()
        val returnTarget = archiveReturnTarget.takeIf { target is PreviewTarget.ArchiveEntry }
        if (returnTarget != null) {
            archiveReturnTarget = null
            _preview.value = returnTarget
            graph.applicationScope.launch {
                graph.editSessions.discard(session)
                target?.let { (it as? PreviewTarget.ArchiveEntry)?.file?.file?.delete() }
            }
            return
        }
        archiveReturnTarget = null
        _preview.value = null
        cancelArchiveUnlock()
        archivePasswords.clear()
        graph.applicationScope.launch {
            val editRemoved = graph.editSessions.discard(session)
            val previewRemoved = remotePreviewCache.discard(target.remoteCachedFile())
            val privilegedPreviewRemoved = graph.privilegedFiles.discardPreview(target.privilegedCachedFile())
            val archivePreviewRemoved = discardArchiveMaterializations()
            if (!editRemoved || !previewRemoved || !privilegedPreviewRemoved || !archivePreviewRemoved) {
                message("Laikinos redagavimo kopijos pašalinti nepavyko", true)
            }
        }
    }

    private fun PreviewTarget?.remoteCachedFile(): File? = when (this) {
        is PreviewTarget.RemoteFile -> cachedFile
        is PreviewTarget.RemoteArchive -> file.file
        else -> null
    }

    private fun PreviewTarget?.privilegedCachedFile(): File? = when (this) {
        is PreviewTarget.PrivilegedFile -> cachedFile
        else -> null
    }

    private fun PreviewTarget?.archiveFile(): File? = when (this) {
        is PreviewTarget.Archive -> file.file
        is PreviewTarget.RemoteArchive -> file.file
        else -> null
    }

    private fun PreviewTarget?.archiveEntries(): List<ArchiveEntryInfo> = when (this) {
        is PreviewTarget.Archive -> entries
        is PreviewTarget.RemoteArchive -> entries
        else -> emptyList()
    }

    private fun updateArchivePreviewEntries(expected: PreviewTarget, entries: List<ArchiveEntryInfo>) {
        _preview.update { current ->
            when {
                current !== expected -> current
                current is PreviewTarget.Archive -> current.copy(entries = entries)
                current is PreviewTarget.RemoteArchive -> current.copy(entries = entries)
                else -> current
            }
        }
    }

    private suspend fun materializeArchiveEntry(entryPath: String, maximumBytes: Long): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            archiveMaterializationMutex.withLock {
                val target = _preview.value
                val archive = target.archiveFile() ?: throw IllegalStateException("Archyvas nebeatidarytas")
                val normalizedPath = ArchiveMutationRules.normalizePath(entryPath)
                val info = target.archiveEntries().firstOrNull {
                    !it.directory && runCatching { ArchiveMutationRules.normalizePath(it.name) }.getOrNull() == normalizedPath
                } ?: throw IllegalArgumentException("Archyvo įrašas neberastas")
                require(info.sizeBytes in 0..maximumBytes) { "Archyvo įrašas per didelis greitajai peržiūrai" }
                prepareArchiveMaterializationCache(archive)
                archiveMaterializedFiles[normalizedPath]?.takeIf(File::isFile)?.let { return@withLock it }
                require(archiveMaterializedFiles.size < MAX_ARCHIVE_MATERIALIZED_ITEMS) { "Archyvo peržiūrų riba pasiekta" }
                val extension = info.name.substringAfterLast('.', "").take(10).filter(Char::isLetterOrDigit)
                val destination = File(
                    requireNotNull(archiveMaterializationRoot),
                    "${UUID.randomUUID()}${extension.takeIf(String::isNotBlank)?.let { ".$it" }.orEmpty()}",
                )
                withArchivePassword(archive) { graph.archives.extractEntry(archive, info.name, destination, password = it) }
                archiveMaterializedFiles[normalizedPath] = destination
                destination
            }
        }
    }

    private fun prepareArchiveMaterializationCache(archive: File) {
        val key = "${archive.absolutePath}:${archive.length()}:${archive.lastModified()}"
        if (archiveMaterializationKey == key && archiveMaterializationRoot?.isDirectory == true) return
        archiveMaterializationRoot?.deleteRecursively()
        archiveMaterializedFiles.clear()
        val root = File(getApplication<Application>().cacheDir, "archive-previews/${UUID.randomUUID()}")
        require(root.mkdirs()) { "Archyvo peržiūros talpyklos sukurti nepavyko" }
        archiveMaterializationKey = key
        archiveMaterializationRoot = root
    }

    private suspend fun discardArchiveMaterializations(): Boolean = archiveMaterializationMutex.withLock {
        archiveMaterializedFiles.clear()
        archiveMaterializationKey = null
        val root = archiveMaterializationRoot
        archiveMaterializationRoot = null
        root == null || !root.exists() || root.deleteRecursively()
    }

    private suspend fun saveContentOrigin(session: EditSession, forceOverwrite: Boolean): EditSaveResult {
        val origin = session.origin as? EditOrigin.Content ?: error("Edit session is not a content URI")
        val uri = origin.uri.toUri()
        val current = currentContentRevision(uri)
        if (!forceOverwrite && !session.originRevision.hasSameContent(current)) {
            return EditSaveResult.Conflict(EditConflict(origin.label, session.originRevision, current))
        }
        require(origin.canWrite) { "Originalas skirtas tik skaityti; naudokite „Išsaugoti kaip“" }
        val verified = writeContentDestination(session, uri, requireNotNull(current) { "Originalus failas pasikeitė" })
        require(session.workingRevision.hasSameContent(verified)) { "Išsaugoto failo patikra nepavyko" }
        return EditSaveResult.Saved(verified)
    }

    private fun currentContentRevision(uri: Uri): FileRevision? {
        val resolver = getApplication<Application>().contentResolver
        return try {
            graph.editSessions.revisionFromStream(modifiedAtMillis = null) {
                resolver.openInputStream(uri) ?: throw FileNotFoundException("Original content URI is unavailable")
            }
        } catch (_: FileNotFoundException) {
            null
        }
    }

    private fun contentDisplayName(uri: Uri): String? {
        val resolver = getApplication<Application>().contentResolver
        return runCatching {
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (!cursor.moveToFirst()) return@use null
                cursor.getString(cursor.getColumnIndexOrThrow(OpenableColumns.DISPLAY_NAME))
            }
        }.getOrNull()?.takeIf { it.isNotBlank() }
    }

    private suspend fun writeContentDestination(
        session: EditSession,
        destination: Uri,
        expected: FileRevision? = null,
    ): FileRevision {
        require(destination.scheme == "content") { "Pasirinkta vieta neįrašoma per Android dokumentų sistemą" }
        val resolver = getApplication<Application>().contentResolver
        val before = expected ?: requireNotNull(currentContentRevision(destination)) { "Išsaugoto failo patikrinti nepavyko" }
        return try {
            graph.editSessions.saveDocument(
                session, File(getApplication<Application>().noBackupFilesDir, "document-recovery"),
                destination.toString(), before,
                read = { resolver.openInputStream(destination) ?: throw FileNotFoundException("Išsaugoto failo patikrinti nepavyko") },
                write = { openContentOutput(resolver, destination) },
            )
        } finally {
            com.affilemanager.app.thumbnail.ThumbnailInvalidation.documents(listOf(destination.toString()))
        }
    }

    private fun openContentOutput(resolver: ContentResolver, uri: Uri): java.io.OutputStream {
        return resolver.openOutputStream(uri, "wt")
            ?: throw FileNotFoundException("Pasirinkta vieta nesuteikė įrašomo srauto")
    }

    private suspend fun saveRemoteOrigin(session: EditSession, forceOverwrite: Boolean): EditSaveResult {
        val origin = session.origin as? EditOrigin.Remote ?: error("Edit session is not remote")
        val connection = activeRemoteConnection
        require(connection?.profile?.id == origin.profileId) {
            "Prieš išsaugodami pradiniame serveryje vėl prisijunkite prie ${origin.connectionName}"
        }
        return graph.remoteEdits.saveOrigin(session, requireNotNull(connection).client, forceOverwrite)
    }

    private fun closeRemoteTabs(tabs: List<RemoteBrowserTabs.Tab>) {
        if (tabs.isEmpty()) return
        val previous = remoteTabs.active
        if (previous in tabs) cancelRemoteFileOpen()
        val retired = remoteTabs.remove(tabs)
        if (retired.any { it.profile.id == _remoteClipboard.value?.profileId }) _remoteClipboard.value = null
        retireRemoteConnections(retired)
        if (remoteTabs.active !== previous) onRemoteBrowserChanged() else publishRemoteBrowser()
    }

    private fun retireRemoteConnections(connections: Set<RemoteBrowserConnection>) {
        connections.forEach { connection ->
            if (!retiringRemoteConnections.add(connection)) return@forEach
            graph.applicationScope.launch(Dispatchers.Main.immediate) {
                try { connection.client.close() }
                catch (cancelled: CancellationException) { throw cancelled }
                catch (error: Exception) {
                    message(RemoteErrorPresenter.present(connection.profile.protocol, RemoteOperation.CONNECT, error).title, true)
                }
                finally { retiringRemoteConnections.remove(connection) }
            }
        }
    }

    private fun cancelRemoteFileOpen() {
        remoteFileOpenRequestId += 1
        remoteFileOpenJob?.cancel()
        remoteFileOpenJob = null
        updateActiveRemoteTab { state ->
            if (state.openingPath == null) state else state.copy(openingPath = null)
        }
    }

    private suspend fun openRemoteConnection(profile: NetworkProfile): RemoteClient {
        val normalized = NetworkProfileRules.normalize(profile)
        NetworkProfileRules.validate(normalized)
        return graph.networkProfiles.secret(normalized.id).getOrThrow().use { secret ->
            graph.remoteClients.connect(normalized, secret)
        }
    }
}
