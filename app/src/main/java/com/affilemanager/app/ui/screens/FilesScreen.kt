package com.affilemanager.app.ui.screens

import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import com.affilemanager.app.ui.components.BrowserAction
import com.affilemanager.app.ui.components.BrowserActionIconButton
import com.affilemanager.app.ui.components.BrowserActionMenuItem

import com.affilemanager.app.ui.components.CanonicalPathText
import android.text.format.DateUtils
import android.widget.Toast
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.automirrored.rounded.CompareArrows
import androidx.compose.material.icons.automirrored.rounded.Label
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.Analytics
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.SdStorage
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.Apps
import com.affilemanager.app.ui.theme.AfAlertDialog as AlertDialog
import androidx.compose.material3.AssistChip
import com.affilemanager.app.ui.theme.AfButton as Button
import com.affilemanager.app.ui.theme.AfCard as Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import com.affilemanager.app.ui.theme.AfDropdownMenu as DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import com.affilemanager.app.ui.theme.AfElevatedCard as ElevatedCard
import com.affilemanager.app.ui.theme.AfFilterChip as FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.ui.text.input.PasswordVisualTransformation
import com.affilemanager.app.ui.components.passwordKeyboardOptions
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import com.affilemanager.app.ui.theme.AfSurface as Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.affilemanager.app.archive.ArchiveFormat
import com.affilemanager.app.archive.ArchiveCompressionRules
import com.affilemanager.app.archive.ArchiveTargetSizeRules
import com.affilemanager.app.core.FileSystemRules
import com.affilemanager.app.model.ConflictPolicy
import com.affilemanager.app.model.ClipboardMode
import com.affilemanager.app.model.FileEntry
import com.affilemanager.app.model.EntryKind
import com.affilemanager.app.model.SortMode
import com.affilemanager.app.model.StorageRoot
import com.affilemanager.app.model.StorageRootKind
import com.affilemanager.app.data.PanelWorkspace
import com.affilemanager.app.data.DirectoryDisplaySettings
import com.affilemanager.app.data.DirectoryGridStyle
import com.affilemanager.app.data.DirectoryLayoutMode
import com.affilemanager.app.data.FileTagDefinition
import com.affilemanager.app.data.FileSelectionSummary
import com.affilemanager.app.data.FileTagSnapshot
import com.affilemanager.app.data.RecentItem
import com.affilemanager.app.data.RecentFileItem
import com.affilemanager.app.data.TaggedFileRecord
import com.affilemanager.app.data.HomeCustomization
import com.affilemanager.app.data.OptionalFeature
import com.affilemanager.app.ui.components.featureVisible
import com.affilemanager.app.data.HomeDisplayArea
import com.affilemanager.app.data.HomeSection
import com.affilemanager.app.data.HomeShortcut
import com.affilemanager.app.data.HomeShortcutNavigationRules
import com.affilemanager.app.data.SafLocation
import com.affilemanager.app.advanced.AdvancedAccessBackend
import com.affilemanager.app.ui.MainViewModel
import com.affilemanager.app.ui.AppSection
import com.affilemanager.app.ui.HomeToolPage
import com.affilemanager.app.ui.FileScrollKey
import com.affilemanager.app.ui.PanelId
import com.affilemanager.app.ui.PanelUiState
import com.affilemanager.app.ui.PanelComparisonStatus
import com.affilemanager.app.ui.ProgressiveScrollRules
import com.affilemanager.app.ui.components.LocalFileVisual
import com.affilemanager.app.ui.components.AfModalDialog
import com.affilemanager.app.ui.components.AfPullToRefresh
import com.affilemanager.app.ui.components.DirectoryGridItemContent
import com.affilemanager.app.ui.components.DirectoryDisplayMenuItems
import com.affilemanager.app.ui.components.DirectoryEntryFilter
import com.affilemanager.app.ui.components.DirectoryEntryFilterDialog
import com.affilemanager.app.ui.components.DirectoryEntryFilterRules
import com.affilemanager.app.ui.components.DirectoryBrowserLayout
import com.affilemanager.app.ui.components.DirectoryBrowserToolbar
import com.affilemanager.app.ui.components.DirectoryLayoutButton
import com.affilemanager.app.ui.components.DirectoryDisplaySettingsDialog
import com.affilemanager.app.ui.components.DirectoryQuickSearchField
import com.affilemanager.app.ui.components.DirectorySearchButton
import com.affilemanager.app.ui.components.FileInfoDialog
import com.affilemanager.app.ui.components.FileSizeBar
import com.affilemanager.app.ui.components.longPressDragSelect
import com.affilemanager.app.ui.components.LazyListFastScroller
import com.affilemanager.app.ui.components.LazyGridFastScroller
import com.affilemanager.app.ui.components.DeleteConfirmationDialog
import com.affilemanager.app.ui.preview.PreviewSource
import com.affilemanager.app.ui.components.SelectionActionDock
import com.affilemanager.app.ui.components.SelectionHeader
import com.affilemanager.app.ui.components.StableDirectoryHeader
import com.affilemanager.app.ui.localization.LText
import com.affilemanager.app.ui.localization.UiTranslator
import com.affilemanager.app.ui.localization.uiText
import com.affilemanager.app.ui.localization.rememberLocalizedDateTimeFormat
import com.affilemanager.app.ui.preview.openWith
import com.affilemanager.app.operations.TransferFailurePolicy
import com.affilemanager.app.operations.TransferVerification
import com.affilemanager.app.data.TransferOptions
import java.io.File
import java.text.DateFormat
import java.util.Date
import kotlin.math.roundToInt

private data class ArchiveRequest(
    val panel: PanelId,
    val sourcePaths: List<String>,
    val initialName: String,
) {
    companion object {
        fun fromSelection(panel: PanelId, paths: Collection<String>): ArchiveRequest? {
            val sources = paths.distinct()
            if (sources.isEmpty()) return null
            return ArchiveRequest(panel, sources, defaultArchiveName(sources))
        }

        fun fromEntry(panel: PanelId, entry: FileEntry): ArchiveRequest =
            ArchiveRequest(panel, listOf(entry.absolutePath), defaultArchiveName(listOf(entry.absolutePath)))
    }
}

private fun defaultArchiveName(paths: List<String>): String {
    if (paths.size != 1) return "archyvas"
    val fileName = File(paths.single()).name.ifBlank { return "archyvas" }
    val withoutArchiveSuffix = if (fileName.endsWith(".tar.gz", ignoreCase = true)) {
        fileName.dropLast(7)
    } else {
        fileName.substringBeforeLast('.', fileName)
    }
    return withoutArchiveSuffix.ifBlank { "archyvas" }
}

@Composable
fun FilesScreen(
    viewModel: MainViewModel,
    contentPadding: PaddingValues,
    hasAllFilesAccess: Boolean,
    onRequestAllFilesAccess: () -> Unit,
    onAddSafLocation: () -> Unit,
    onOpenSystemFiles: () -> Unit,
    onGrantRemovableAccess: (StorageRoot) -> Unit = {},
) {
    val left by viewModel.leftPanel.collectAsStateWithLifecycle()
    val right by viewModel.rightPanel.collectAsStateWithLifecycle()
    val leftTabs by viewModel.leftTabs.collectAsStateWithLifecycle()
    val rightTabs by viewModel.rightTabs.collectAsStateWithLifecycle()
    val roots by viewModel.roots.collectAsStateWithLifecycle()
    val recentFiles by viewModel.recentFiles.collectAsStateWithLifecycle()
    val filesHomeDisplaySettings by viewModel.filesHomeDisplaySettings.collectAsStateWithLifecycle()
    val storageHomeDisplaySettings by viewModel.storageHomeDisplaySettings.collectAsStateWithLifecycle()
    val favoritesHomeDisplaySettings by viewModel.favoritesHomeDisplaySettings.collectAsStateWithLifecycle()
    val tagsHomeDisplaySettings by viewModel.tagsHomeDisplaySettings.collectAsStateWithLifecycle()
    val homeCustomization by viewModel.homeCustomization.collectAsStateWithLifecycle()
    val filesHomeVisible by viewModel.filesHomeVisible.collectAsStateWithLifecycle()
    val homeToolPage by viewModel.homeToolPage.collectAsStateWithLifecycle()
    val activePanel by viewModel.activePanel.collectAsStateWithLifecycle()
    val clipboard by viewModel.clipboard.collectAsStateWithLifecycle()
    val remoteClipboard by viewModel.remoteClipboard.collectAsStateWithLifecycle()
    val afClipboard by viewModel.afClipboard.collectAsStateWithLifecycle()
    val transferPreferences by viewModel.transferPreferences.collectAsStateWithLifecycle()
    val renameUndo by viewModel.renameUndo.collectAsStateWithLifecycle()
    val tagSnapshot by viewModel.tagSnapshot.collectAsStateWithLifecycle()
    val panelComparison by viewModel.panelComparison.collectAsStateWithLifecycle()
    val favorites by viewModel.favorites.collectAsStateWithLifecycle()
    val trashItems by viewModel.trashItems.collectAsStateWithLifecycle()
    val advancedAccess by viewModel.advancedAccess.collectAsStateWithLifecycle()
    val fileCategory by viewModel.fileCategory.collectAsStateWithLifecycle()
    val safLocations by viewModel.safLocations.collectAsStateWithLifecycle()
    val networkState by viewModel.networkState.collectAsStateWithLifecycle()

    var createFor by remember { mutableStateOf<PanelId?>(null) }
    var renameTarget by remember { mutableStateOf<Pair<PanelId, FileEntry>?>(null) }
    var trashPanel by remember { mutableStateOf<PanelId?>(null) }
    var permanentDeletePanel by remember { mutableStateOf<PanelId?>(null) }
    var archiveRequest by remember { mutableStateOf<ArchiveRequest?>(null) }
    var pastePanel by remember { mutableStateOf<PanelId?>(null) }
    fun requestPaste(panel: PanelId) {
        if (!viewModel.pasteUsingSavedOptions(panel)) pastePanel = panel
    }
    var tagPanel by remember { mutableStateOf<PanelId?>(null) }
    var displayPanel by remember { mutableStateOf<PanelId?>(null) }
    var homeDisplayArea by remember { mutableStateOf<HomeDisplayArea?>(null) }
    var showHomeCustomization by remember { mutableStateOf(false) }
    var infoTargets by remember { mutableStateOf<List<FileEntry>?>(null) }
    var recentTrashEntries by remember { mutableStateOf<List<FileEntry>?>(null) }
    val clipboardAvailable = clipboard != null || remoteClipboard != null || afClipboard != null

    LaunchedEffect(clipboardAvailable) {
        if (!clipboardAvailable) pastePanel = null
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .padding(contentPadding)
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                if (fileCategory.open) {
                    return@onPreviewKeyEvent when {
                        event.key == Key.Escape -> {
                            viewModel.closeFileCategory(); true
                        }
                        event.key == Key.F5 -> {
                            viewModel.refreshFileCategory(); true
                        }
                        event.isCtrlPressed && event.isShiftPressed && event.key == Key.C -> {
                            viewModel.copyFileCategorySelection(move = false, append = true); true
                        }
                        event.isCtrlPressed && event.key == Key.C -> {
                            viewModel.copyFileCategorySelection(move = false); true
                        }
                        event.isCtrlPressed && event.key == Key.X -> {
                            viewModel.copyFileCategorySelection(move = true); true
                        }
                        event.isCtrlPressed && event.key == Key.A -> {
                            viewModel.toggleAllFileCategoryEntries(fileCategory.entries.mapTo(linkedSetOf(), FileEntry::absolutePath)); true
                        }
                        else -> false
                    }
                }
                val state = if (activePanel == PanelId.LEFT) left else right
                when {
                    event.isCtrlPressed && event.isShiftPressed && event.key == Key.T -> {
                        viewModel.restoreClosedTab(activePanel); true
                    }
                    event.isCtrlPressed && event.key == Key.T -> {
                        viewModel.newTab(activePanel); true
                    }
                    event.isCtrlPressed && event.key == Key.W -> {
                        viewModel.closeActiveTab(activePanel); true
                    }
                    event.isCtrlPressed && event.isShiftPressed && event.key == Key.C -> {
                        viewModel.addSelectionToClipboard(activePanel); true
                    }
                    event.isCtrlPressed && event.key == Key.C -> {
                        viewModel.copySelection(activePanel, move = false); true
                    }
                    event.isCtrlPressed && event.key == Key.X -> {
                        viewModel.copySelection(activePanel, move = true); true
                    }
                    event.isCtrlPressed && event.key == Key.V && clipboardAvailable -> {
                        requestPaste(activePanel); true
                    }
                    event.isCtrlPressed && event.key == Key.A -> {
                        viewModel.selectAll(activePanel); true
                    }
                    event.isAltPressed && event.key == Key.DirectionLeft -> viewModel.navigateBack(activePanel)
                    event.isAltPressed && event.key == Key.DirectionRight -> viewModel.navigateForward(activePanel)
                    event.key == Key.Backspace -> viewModel.navigateUp(activePanel)
                    event.key == Key.F5 -> {
                        viewModel.refreshPanel(activePanel, scrollToTop = true); true
                    }
                    event.key == Key.Delete && state.selectedPaths.isNotEmpty() -> {
                        trashPanel = activePanel; true
                    }
                    event.key == Key.F2 && state.selectedPaths.isNotEmpty() -> {
                        if (state.selectedPaths.size == 1) {
                            state.entries.firstOrNull { it.absolutePath in state.selectedPaths }?.let { renameTarget = activePanel to it }
                        } else {
                            viewModel.beginBatchRename(state.entries.filter { it.absolutePath in state.selectedPaths }.map(FileEntry::absolutePath))
                        }
                        true
                    }
                    else -> false
                }
            },
    ) {
        val appearance by viewModel.appearanceSettings.collectAsStateWithLifecycle()
        val dualPane = appearance.automaticDualPane && maxWidth >= 780.dp
        Column(modifier = Modifier.fillMaxSize()) {
            if (!hasAllFilesAccess) {
                PermissionBanner(onRequestAllFilesAccess)
            } else if (!filesHomeVisible && homeToolPage == null && !fileCategory.open) {
                val currentPath = if (activePanel == PanelId.LEFT) left.path else right.path
                val restricted = roots.firstOrNull { root -> root.requiresDocumentAccess &&
                    (currentPath == root.path || currentPath.startsWith(root.path.trimEnd('/') + "/")) }
                if (restricted != null) PermissionBanner(
                    onRequest = { onGrantRemovableAccess(restricted) },
                    modifier = Modifier.testTag("removable_write_access"),
                    title = "Pasirinkti aplanką",
                    storageTitle = restricted.title,
                )
            }
            if (homeToolPage != null) {
                val toolDisplayArea = if (homeToolPage == HomeToolPage.FAVORITES) {
                    HomeDisplayArea.FAVORITES
                } else {
                    HomeDisplayArea.TAGS
                }
                HomeToolsBrowser(
                    page = requireNotNull(homeToolPage),
                    favorites = favorites,
                    tagSnapshot = tagSnapshot,
                    displaySettings = if (toolDisplayArea == HomeDisplayArea.FAVORITES) {
                        favoritesHomeDisplaySettings
                    } else {
                        tagsHomeDisplaySettings
                    },
                    onBack = viewModel::closeHomeToolPage,
                    onOpenFavorite = { path -> viewModel.openQuickPathFromHome(path, activePanel) },
                    onOpenTag = { tag -> viewModel.closeHomeToolPage(); viewModel.openTagFromHome(tag) },
                    onToggleLayout = { viewModel.toggleHomeDisplayLayout(toolDisplayArea) },
                    onOpenDisplaySettings = { homeDisplayArea = toolDisplayArea },
                    onRefresh = {
                        viewModel.refreshNavigationState()
                        viewModel.refreshTags()
                    },
                )
            } else if (fileCategory.open) {
                PanelTabsBar(
                    panel = activePanel,
                    workspace = if (activePanel == PanelId.LEFT) leftTabs else rightTabs,
                    viewModel = viewModel,
                    onBeforeTabAction = viewModel::closeFileCategory,
                )
                FileCategoryBrowser(
                    state = fileCategory,
                    viewModel = viewModel,
                    modifier = Modifier.weight(1f),
                )
            } else if (filesHomeVisible) {
                FilesHome(
                    roots = roots,
                    safLocations = safLocations,
                    recentFiles = recentFiles.items,
                    recentAddedFiles = recentFiles.addedItems,
                    recentOpenedFiles = recentFiles.openedItems,
                    recentFilesLoading = recentFiles.loading,
                    recentFilesError = recentFiles.error,
                    storageDisplaySettings = storageHomeDisplaySettings,
                    quickLocationsDisplaySettings = filesHomeDisplaySettings,
                    customization = homeCustomization,
                    favorites = favorites,
                    tagSnapshot = tagSnapshot,
                    trashCount = trashItems.size,
                    rootStorageAvailable = advancedAccess.activeBackend in setOf(
                        AdvancedAccessBackend.ROOT,
                        AdvancedAccessBackend.SHIZUKU_ROOT,
                    ),
                    onOpen = { location -> viewModel.openHomeShortcut(location.id, location.path, activePanel) },
                    onOpenStorage = { root -> viewModel.openStorageRoot(root, activePanel) },
                    onOpenRoot = { viewModel.openRootFromHome(activePanel) },
                    onOpenRecent = { entry -> viewModel.activatePanel(activePanel); viewModel.open(entry) },
                    onRenameRecent = { entry -> renameTarget = activePanel to entry },
                    onShareRecent = { entries -> viewModel.shareEntries(entries.map(FileEntry::absolutePath)) },
                    onTrashRecent = { entries -> recentTrashEntries = entries },
                    onRevealRecent = { entry -> viewModel.revealLocalEntry(activePanel, entry.absolutePath) },
                    onCopyRecent = { entries, move -> viewModel.copyEntries(entries.map(FileEntry::absolutePath), move) },
                    onOpenTrash = viewModel::openTrashFromHome,
                    onOpenFavoritesPage = { viewModel.openHomeToolPage(HomeToolPage.FAVORITES) },
                    onOpenTagsPage = { viewModel.openHomeToolPage(HomeToolPage.TAGS) },
                    onOpenPlans = { viewModel.openAfWorkflowCenter() },
                    onOpenCleanup = viewModel::openCleanupFromHome,
                    onRefreshRecent = viewModel::refreshRecentFiles,
                    onToggleLayout = viewModel::toggleHomeDisplayLayout,
                    onConfigureLayout = { area -> homeDisplayArea = area },
                    onAddSafLocation = onAddSafLocation,
                    onAddNextcloud = viewModel::openNextcloudSetup,
                    onOpenSafLocation = viewModel::openSafLocation,
                    onRenameSafLocation = viewModel::renameSafLocation,
                    onRemoveSafLocation = viewModel::removeSafLocation,
                    onOpenSystemFiles = onOpenSystemFiles,
                    onCustomizeHome = { showHomeCustomization = true },
                    cloudProfiles = networkState.profiles.filter { it.provider == com.affilemanager.app.network.NetworkProvider.NEXTCLOUD },
                    onOpenCloudProfile = viewModel::openCloudProfile,
                    onEditCloudProfile = viewModel::openNetworkProfileEditor,
                    onRemoveCloudProfile = viewModel::removeNetworkProfile,
                )
            } else if (dualPane) {
                Row(modifier = Modifier.fillMaxSize()) {
                    FilePanel(
                        panelId = PanelId.LEFT,
                        state = left,
                        tabs = leftTabs,
                        active = activePanel == PanelId.LEFT,
                        clipboardAvailable = clipboardAvailable,
                        batchRenameUndoAvailable = renameUndo != null,
                        modifier = Modifier.weight(1f),
                        viewModel = viewModel,
                        onCreate = { createFor = PanelId.LEFT },
                        onRename = { renameTarget = PanelId.LEFT to it },
                        onTrash = { trashPanel = PanelId.LEFT },
                        onPermanentDelete = { permanentDeletePanel = PanelId.LEFT },
                        onTrashEntry = { entry -> viewModel.selectOnly(PanelId.LEFT, entry.absolutePath); trashPanel = PanelId.LEFT },
                        onInfo = { infoTargets = it },
                        onArchive = {
                            archiveRequest = ArchiveRequest.fromSelection(PanelId.LEFT, left.selectedPaths)
                        },
                        onArchiveEntry = { entry -> archiveRequest = ArchiveRequest.fromEntry(PanelId.LEFT, entry) },
                        onTag = { tagPanel = PanelId.LEFT },
                        onTagEntry = { entry ->
                            viewModel.selectOnly(PanelId.LEFT, entry.absolutePath)
                            tagPanel = PanelId.LEFT
                        },
                        onCopyToOther = { viewModel.copySelection(PanelId.LEFT, move = false); requestPaste(PanelId.RIGHT) },
                        onPaste = { requestPaste(PanelId.LEFT) },
                        onUndoBatchRename = viewModel::undoBatchRename,
                        onDisplaySettings = { displayPanel = PanelId.LEFT },
                        onChooseProvider = onAddSafLocation,
                    )
                    VerticalDivider(modifier = Modifier.fillMaxHeight().width(1.dp))
                    FilePanel(
                        panelId = PanelId.RIGHT,
                        state = right,
                        tabs = rightTabs,
                        active = activePanel == PanelId.RIGHT,
                        clipboardAvailable = clipboardAvailable,
                        batchRenameUndoAvailable = renameUndo != null,
                        modifier = Modifier.weight(1f),
                        viewModel = viewModel,
                        onCreate = { createFor = PanelId.RIGHT },
                        onRename = { renameTarget = PanelId.RIGHT to it },
                        onTrash = { trashPanel = PanelId.RIGHT },
                        onPermanentDelete = { permanentDeletePanel = PanelId.RIGHT },
                        onTrashEntry = { entry -> viewModel.selectOnly(PanelId.RIGHT, entry.absolutePath); trashPanel = PanelId.RIGHT },
                        onInfo = { infoTargets = it },
                        onArchive = {
                            archiveRequest = ArchiveRequest.fromSelection(PanelId.RIGHT, right.selectedPaths)
                        },
                        onArchiveEntry = { entry -> archiveRequest = ArchiveRequest.fromEntry(PanelId.RIGHT, entry) },
                        onTag = { tagPanel = PanelId.RIGHT },
                        onTagEntry = { entry ->
                            viewModel.selectOnly(PanelId.RIGHT, entry.absolutePath)
                            tagPanel = PanelId.RIGHT
                        },
                        onCopyToOther = { viewModel.copySelection(PanelId.RIGHT, move = false); requestPaste(PanelId.LEFT) },
                        onPaste = { requestPaste(PanelId.RIGHT) },
                        onUndoBatchRename = viewModel::undoBatchRename,
                        onDisplaySettings = { displayPanel = PanelId.RIGHT },
                        onChooseProvider = onAddSafLocation,
                    )
                }
            } else {
                val panelState = if (activePanel == PanelId.LEFT) left else right
                FilePanel(
                    panelId = activePanel,
                    state = panelState,
                    tabs = if (activePanel == PanelId.LEFT) leftTabs else rightTabs,
                    active = true,
                    clipboardAvailable = clipboardAvailable,
                    batchRenameUndoAvailable = renameUndo != null,
                    modifier = Modifier.fillMaxSize(),
                    viewModel = viewModel,
                    onCreate = { createFor = activePanel },
                    onRename = { renameTarget = activePanel to it },
                    onTrash = { trashPanel = activePanel },
                    onPermanentDelete = { permanentDeletePanel = activePanel },
                    onTrashEntry = { entry -> viewModel.selectOnly(activePanel, entry.absolutePath); trashPanel = activePanel },
                    onInfo = { infoTargets = it },
                    onArchive = {
                        archiveRequest = ArchiveRequest.fromSelection(activePanel, panelState.selectedPaths)
                    },
                    onArchiveEntry = { entry -> archiveRequest = ArchiveRequest.fromEntry(activePanel, entry) },
                    onTag = { tagPanel = activePanel },
                    onTagEntry = { entry ->
                        viewModel.selectOnly(activePanel, entry.absolutePath)
                        tagPanel = activePanel
                    },
                    onCopyToOther = {
                        viewModel.copySelection(activePanel, move = false)
                        requestPaste(if (activePanel == PanelId.LEFT) PanelId.RIGHT else PanelId.LEFT)
                    },
                    onPaste = { requestPaste(activePanel) },
                    onUndoBatchRename = viewModel::undoBatchRename,
                    onDisplaySettings = { displayPanel = activePanel },
                    onChooseProvider = onAddSafLocation,
                )
            }
        }
    }

    createFor?.let { panel ->
        CreateItemDialog(
            onDismiss = { createFor = null },
            onCreateFolder = { name -> viewModel.createDirectory(panel, name); createFor = null },
            onCreateFile = { name -> viewModel.createFile(panel, name); createFor = null },
            onCreateArchive = { name, format ->
                viewModel.createArchive(panel, name, format, sourcePaths = emptyList())
                createFor = null
            },
        )
    }
    renameTarget?.let { (panel, entry) ->
        TextInputDialog(
            title = "Pervadinti",
            initial = entry.name,
            confirmLabel = "Pervadinti",
            onDismiss = { renameTarget = null },
            onConfirm = { name -> viewModel.rename(panel, entry.absolutePath, name); renameTarget = null },
        )
    }
    trashPanel?.let { panel ->
        val selectedState = if (panel == PanelId.LEFT) left else right
        val paths = selectedState.selectedPaths.toList()
        val entries = selectedState.entries.filter { it.absolutePath in selectedState.selectedPaths }
        DeleteConfirmationDialog(
            names = entries.map(FileEntry::name).ifEmpty { paths.map { java.io.File(it).name } },
            permanent = false,
            onDismiss = { trashPanel = null },
            onConfirm = { viewModel.moveSelectionToTrash(panel); trashPanel = null },
            loadSummary = { viewModel.loadFileSelectionInfo(paths) },
        )
    }
    recentTrashEntries?.let { entries ->
        val paths = entries.map(FileEntry::absolutePath)
        DeleteConfirmationDialog(
            names = entries.map(FileEntry::name),
            permanent = false,
            onDismiss = { recentTrashEntries = null },
            onConfirm = {
                viewModel.moveLocalPathsToTrash(paths)
                recentTrashEntries = null
            },
            loadSummary = { viewModel.loadFileSelectionInfo(paths) },
        )
    }
    permanentDeletePanel?.let { panel ->
        val selectedState = if (panel == PanelId.LEFT) left else right
        val paths = selectedState.selectedPaths.toList()
        val entries = selectedState.entries.filter { it.absolutePath in selectedState.selectedPaths }
        DeleteConfirmationDialog(
            names = entries.map(FileEntry::name).ifEmpty { paths.map { java.io.File(it).name } },
            permanent = true,
            onDismiss = { permanentDeletePanel = null },
            onConfirm = { viewModel.deleteSelectionPermanently(panel); permanentDeletePanel = null },
            loadSummary = { viewModel.loadFileSelectionInfo(paths) },
        )
    }
    archiveRequest?.let { request ->
        ArchiveDialog(
            initialName = request.initialName,
            sourcePaths = request.sourcePaths,
            loadSummary = viewModel::loadFileSelectionInfo,
            onDismiss = { archiveRequest = null },
            onCreate = { name, format, password, compressionLevel, maxOutputBytes ->
                viewModel.createArchive(
                    request.panel,
                    name,
                    format,
                    password,
                    request.sourcePaths,
                    compressionLevel,
                    maxOutputBytes,
                )
                archiveRequest = null
            },
        )
    }
    pastePanel?.let { panel ->
        val remote = remoteClipboard
        if (remote != null) {
            val destination = if (panel == PanelId.LEFT) left.path else right.path
            AlertDialog(
                onDismissRequest = { pastePanel = null },
                title = { LText("Įklijuoti iš serverio") },
                text = {
                    LText(
                        "Iš serverio bus nukopijuota ${remote.entries.size} elementų į $destination. Esami vardai nebus perrašyti.",
                    )
                },
                confirmButton = {
                    Button(onClick = {
                        if (viewModel.pasteRemoteClipboard(panel)) pastePanel = null
                    }) { LText("Įklijuoti") }
                },
                dismissButton = { TextButton(onClick = { pastePanel = null }) { LText("Atšaukti") } },
            )
        } else if (clipboard != null) {
            val moving = clipboard?.mode == ClipboardMode.MOVE
            TransferOptionsDialog(
                moving = moving,
                initialOptions = transferPreferences.optionsFor(moving),
                allowSkipConfirmation = clipboard?.source == com.affilemanager.app.model.ClipboardSource.LOCAL,
                onDismiss = { pastePanel = null },
                onConfirm = { options ->
                    val saved = viewModel.saveTransferOptions(moving, options)
                    if (saved) {
                        viewModel.paste(panel, options.conflictPolicy, options.verification, options.failurePolicy)
                        pastePanel = null
                    }
                    saved
                },
            )
        } else if (afClipboard?.sources?.any { it.location.kind == com.affilemanager.app.workflow.AfLocationKind.DOCUMENT } == true) {
            val moving = afClipboard?.moveAfterVerifiedCopies == true
            TransferOptionsDialog(moving = moving, initialOptions = transferPreferences.optionsFor(moving),
                onDismiss = { pastePanel = null }, onConfirm = { options ->
                    val saved = viewModel.saveTransferOptions(moving, options)
                    if (saved) { viewModel.pasteDocumentClipboardToLocal(panel, options); pastePanel = null }
                    saved
                })
        } else if (afClipboard != null) {
            AlertDialog(
                onDismissRequest = { pastePanel = null },
                title = { LText("Mišrus kopijavimo rinkinys") },
                text = { LText("Rinkinyje yra šaltinių iš kelių vietų. Atverkite „Įklijuoti į kelias vietas“, kad prieš vykdymą matytumėte visą planą.") },
                confirmButton = {
                    Button(onClick = {
                        viewModel.startAfPlanFromClipboard(destinationPanel = panel)
                        pastePanel = null
                    }) { LText("Atverti planą") }
                },
                dismissButton = { TextButton(onClick = { pastePanel = null }) { LText("Atšaukti") } },
            )
        }
    }
    tagPanel?.let { panel ->
        val selectedPaths = if (panel == PanelId.LEFT) left.selectedPaths.toList() else right.selectedPaths.toList()
        TagDialog(
            paths = selectedPaths,
            definitions = tagSnapshot.definitions,
            records = tagSnapshot.records,
            onDismiss = { tagPanel = null },
            onApply = { tags, rating, color ->
                viewModel.applyTags(selectedPaths, tags, rating, color)
                tagPanel = null
            },
            onClear = {
                viewModel.clearTags(selectedPaths)
                tagPanel = null
            },
            onExport = { viewModel.exportTags(panel) },
            onImport = selectedPaths.singleOrNull()?.takeIf { it.endsWith(".json", ignoreCase = true) }?.let { path ->
                { viewModel.importTags(path); tagPanel = null }
            },
        )
    }
    displayPanel?.let { panel ->
        val state = if (panel == PanelId.LEFT) left else right
        DirectoryDisplaySettingsDialog(
            initialSettings = state.toDirectoryDisplaySettings(),
            thumbnailsAvailable = true,
            initialSortMode = state.sortMode,
            initialSortDirection = state.sortDirection,
            onDismiss = { displayPanel = null },
            onApply = { settings ->
                viewModel.setDirectoryDisplaySettings(panel, settings)
                displayPanel = null
            },
            onApplySort = { mode, direction -> viewModel.setSort(panel, mode, direction) },
            onApplyToAll = { settings, mode, direction ->
                viewModel.applyDirectoryDisplaySettingsToAll(settings, mode, direction)
                displayPanel = null
            },
        )
    }
    homeDisplayArea?.let { area ->
        val settings = when (area) {
            HomeDisplayArea.STORAGE -> storageHomeDisplaySettings
            HomeDisplayArea.QUICK_LOCATIONS -> filesHomeDisplaySettings
            HomeDisplayArea.FAVORITES -> favoritesHomeDisplaySettings
            HomeDisplayArea.TAGS -> tagsHomeDisplaySettings
        }
        DirectoryDisplaySettingsDialog(
            initialSettings = settings,
            thumbnailsAvailable = false,
            gridColumnRange = if (area == HomeDisplayArea.STORAGE) 1..3 else 1..6,
            onDismiss = { homeDisplayArea = null },
            onApply = { settings ->
                viewModel.setHomeDisplaySettings(area, settings)
                homeDisplayArea = null
            },
            extraContent = {
                if (area == HomeDisplayArea.STORAGE || area == HomeDisplayArea.QUICK_LOCATIONS) {
                    HorizontalDivider()
                    OutlinedButton(
                        onClick = {
                            homeDisplayArea = null
                            showHomeCustomization = true
                        },
                        modifier = Modifier.fillMaxWidth().testTag("home_customize"),
                    ) {
                        Icon(Icons.Rounded.Edit, contentDescription = null)
                        LText(
                            if (area == HomeDisplayArea.STORAGE) "Tvarkyti saugyklas ir pradžios ekraną"
                            else "Tvarkyti greitas vietas",
                            modifier = Modifier.padding(start = 8.dp),
                        )
                    }
                }
            },
        )
    }
    infoTargets?.let { entries ->
        FileInfoDialog(
            entries = entries,
            loadSummary = viewModel::loadFileSelectionInfo,
            onDismiss = { infoTargets = null },
        )
    }
    if (showHomeCustomization) {
        val currentPath = if (activePanel == PanelId.LEFT) left.path else right.path
        HomeCustomizationDialog(
            customization = homeCustomization,
            roots = roots,
            currentPath = currentPath,
            onDismiss = { showHomeCustomization = false },
            onMoveSection = viewModel::moveHomeSection,
            onMoveShortcut = viewModel::moveHomeShortcut,
            onSetShortcutVisible = viewModel::setHomeShortcutVisible,
            onSetShortcutSection = viewModel::setHomeShortcutSection,
            onSetSectionVisible = viewModel::setHomeSectionVisible,
            onMoveTool = viewModel::moveHomeTool,
            onSetToolVisible = viewModel::setHomeToolVisible,
            onMoveStorage = viewModel::moveHomeStorage,
            onSetStorageVisible = viewModel::setHomeStorageVisible,
            onRemoveShortcut = viewModel::removeHomeShortcut,
            onAddShortcut = viewModel::addHomeShortcut,
        )
    }
    if (panelComparison.open) {
        var onlyDifferences by remember(panelComparison.leftPath, panelComparison.rightPath) { mutableStateOf(true) }
        val visibleEntries = if (onlyDifferences) {
            panelComparison.entries.filter { it.status != PanelComparisonStatus.SAME }
        } else {
            panelComparison.entries
        }
        AlertDialog(
            onDismissRequest = viewModel::closePanelComparison,
            title = { LText("Skydelių aplankų palyginimas") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    LText("Greitas palyginimas pagal pavadinimą, tipą, dydį ir keitimo datą. Failai nekeičiami.", style = MaterialTheme.typography.bodySmall)
                    LText("Kairė: ${panelComparison.leftPath}", style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    LText("Dešinė: ${panelComparison.rightPath}", style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    FilterChip(
                        selected = onlyDifferences,
                        onClick = { onlyDifferences = !onlyDifferences },
                        label = { LText("Tik skirtumai · ${panelComparison.entries.count { it.status != PanelComparisonStatus.SAME }}") },
                    )
                    when {
                        panelComparison.running -> CircularProgressIndicator(modifier = Modifier.align(Alignment.CenterHorizontally))
                        panelComparison.error != null -> LText(panelComparison.error.orEmpty(), color = MaterialTheme.colorScheme.error)
                        visibleEntries.isEmpty() -> LText("Skirtumų nerasta")
                        else -> LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp)) {
                            items(visibleEntries, key = { "compare:${it.status}:${it.name}" }) { entry ->
                                Column(modifier = Modifier.fillMaxWidth().padding(vertical = 7.dp)) {
                                    Text(entry.name, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    LText(
                                        entry.detail,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (entry.status == PanelComparisonStatus.SAME) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary,
                                    )
                                }
                                HorizontalDivider()
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = viewModel::closePanelComparison) { LText("Uždaryti") } },
        )
    }
}

@Composable
private fun PermissionBanner(onRequest: () -> Unit, modifier: Modifier = Modifier,
                             title: String = "Reikia prieigos prie bendrų failų", storageTitle: String? = null) {
    ElevatedCard(
        elevation = com.affilemanager.app.ui.theme.appearanceCardElevation(),
        modifier = modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
        colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(Icons.Rounded.Storage, contentDescription = null)
                LText(title, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            }
            if (storageTitle != null) Text(storageTitle, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            else LText(
                    "Be jos programa matys tik sistemos leistas vietas. Android/data vis tiek lieka sistemos ribojamas.",
                    style = MaterialTheme.typography.bodySmall,
            )
            Button(onClick = onRequest, modifier = Modifier.align(Alignment.End)) { LText("Suteikti") }
        }
    }
}

private fun itemCountLabel(count: Int): String = if (count == 1) "1 elementas" else "$count elementų"

private fun PanelUiState.toDirectoryDisplaySettings(): DirectoryDisplaySettings = DirectoryDisplaySettings(
    layoutMode = if (grid) DirectoryLayoutMode.GRID else DirectoryLayoutMode.LIST,
    iconScalePercent = iconScalePercent,
    spacingScalePercent = spacingScalePercent,
    gridColumns = gridColumns,
    gridColumnsLandscape = gridColumnsLandscape,
    gridStyle = gridStyle,
    showThumbnails = showThumbnails,
)

@Composable
private fun FilePanel(
    panelId: PanelId,
    state: PanelUiState,
    tabs: PanelWorkspace,
    active: Boolean,
    clipboardAvailable: Boolean,
    batchRenameUndoAvailable: Boolean,
    modifier: Modifier,
    viewModel: MainViewModel,
    onCreate: () -> Unit,
    onRename: (FileEntry) -> Unit,
    onTrash: () -> Unit,
    onPermanentDelete: () -> Unit,
    onTrashEntry: (FileEntry) -> Unit,
    onInfo: (List<FileEntry>) -> Unit,
    onArchive: () -> Unit,
    onArchiveEntry: (FileEntry) -> Unit,
    onTag: () -> Unit,
    onTagEntry: (FileEntry) -> Unit,
    onCopyToOther: () -> Unit,
    onPaste: () -> Unit,
    onUndoBatchRename: () -> Unit,
    onDisplaySettings: () -> Unit,
    onChooseProvider: (() -> Unit)? = null,
) {
    var compactMenu by remember { mutableStateOf(false) }
    var showViewingHistory by remember { mutableStateOf(false) }
    var showFavoriteLocations by remember { mutableStateOf(false) }
    var searchVisible by remember(panelId) { mutableStateOf(false) }
    var searchQuery by remember(panelId) { mutableStateOf("") }
    var entryFilters by remember(tabs.activeTabId, state.path) { mutableStateOf<Set<DirectoryEntryFilter>>(emptySet()) }
    var showEntryFilter by remember(tabs.activeTabId, state.path) { mutableStateOf(false) }
    val favorites by viewModel.favorites.collectAsStateWithLifecycle()
    val favoritePaths = remember(favorites) { favorites.toSet() }
    val recents by viewModel.recents.collectAsStateWithLifecycle()
    val localClipboard by viewModel.clipboard.collectAsStateWithLifecycle()
    val tagSnapshot by viewModel.tagSnapshot.collectAsStateWithLifecycle()
    val tagsByPath = remember(tagSnapshot.records) { tagSnapshot.records.associateBy(TaggedFileRecord::path) }
    LaunchedEffect(state.path) {
        searchVisible = false
        searchQuery = ""
    }
    val displayedEntries = remember(state.entries, searchQuery, entryFilters) {
        DirectoryEntryFilterRules.visibleEntries(state.entries, searchQuery, entryFilters)
    }
    val displayedState = state.copy(entries = displayedEntries)
    val allEntriesSelected = displayedEntries.isNotEmpty() && displayedEntries.all { it.absolutePath in state.selectedPaths }
    val scrollKey = remember(tabs.activeTabId, state.path, state.grid) {
        FileScrollKey(tabId = tabs.activeTabId, path = state.path, grid = state.grid)
    }
    DirectoryBrowserLayout(modifier.fillMaxHeight(), leading = { PanelTabsBar(panelId, tabs, viewModel) }, bars = {
        StableDirectoryHeader(state.selectedPaths.isNotEmpty()) {
        if (state.selectedPaths.isNotEmpty()) {
            SelectionHeader(
                count = state.selectedPaths.size,
                allSelected = allEntriesSelected,
                onClose = { viewModel.clearSelection(panelId) },
                onToggleSelectAll = {
                    if (allEntriesSelected) viewModel.clearSelection(panelId)
                    else viewModel.selectPaths(panelId, displayedEntries.map(FileEntry::absolutePath))
                },
            )
        } else {
            DirectoryBrowserToolbar(
                title = File(state.path).name.ifBlank { state.path },
                path = state.path,
                backEnabled = state.backHistory.isNotEmpty(),
                forwardEnabled = state.forwardHistory.isNotEmpty(),
                upEnabled = File(state.path).parentFile != null,
                searchActive = searchVisible,
                grid = state.grid,
                testTagPrefix = "local_$panelId",
                onOpenPath = { viewModel.openLocalAddress(panelId, it) },
                onChooseProvider = onChooseProvider,
                onBack = { viewModel.navigateBack(panelId) },
                onForward = { viewModel.navigateForward(panelId) },
                onUp = { viewModel.navigateUp(panelId) },
                onToggleSearch = {
                    searchVisible = !searchVisible
                    if (!searchVisible) searchQuery = ""
                },
                onToggleLayout = { viewModel.toggleGrid(panelId) },
                onOpenSettings = onDisplaySettings,
            ) {
                CompactPanelActions(
                    expanded = compactMenu,
                    onExpandedChange = { compactMenu = it },
                    panelId = panelId,
                    state = state,
                    favorites = favorites,
                    clipboardAvailable = clipboardAvailable,
                    batchRenameUndoAvailable = batchRenameUndoAvailable,
                    viewModel = viewModel,
                    onPaste = onPaste,
                    onUndoBatchRename = onUndoBatchRename,
                    onDisplaySettings = onDisplaySettings,
                    onShowFavorites = { showFavoriteLocations = true },
                    onShowViewingHistory = { showViewingHistory = true },
                    filterActive = entryFilters.isNotEmpty(),
                    onOpenFilter = { showEntryFilter = true },
                )
            }
        }
        }

        if (searchVisible) {
            DirectoryQuickSearchField(
                query = searchQuery,
                onQueryChange = { searchQuery = it },
                onClose = { searchVisible = false; searchQuery = "" },
                filterActive = entryFilters.isNotEmpty(),
                onOpenFilter = { showEntryFilter = true },
                modifier = Modifier.testTag("directory_search_field_local_$panelId"),
            )
        }

        Breadcrumbs(state.path) { path -> viewModel.navigate(panelId, path) }
    }) {
        if (state.loading) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            LText(
                "Rasta ${state.entries.size} · metaduomenys ${state.listingMetadataEntries}/${state.entries.size}",
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (state.listingTruncated) {
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)) {
                LText(
                    "Rodomi pirmi ${state.entries.size} elementų. Sąrašas sutrumpintas, failai nepakeisti.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                )
                if (state.path == "/") {
                    LText(
                        "Įjunkite Root arba Shizuku root prieigą skiltyje Daugiau",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        AfPullToRefresh(
            isRefreshing = state.loading,
            onRefresh = { viewModel.refreshPanel(panelId, scrollToTop = true) },
            modifier = Modifier.weight(1f).fillMaxWidth(),
            testTag = "pull_to_refresh_local_$panelId",
        ) {
            when {
                state.error != null -> EmptyPanel("Aplankas nepasiekiamas", state.error)
                state.loading && state.entries.isEmpty() -> CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                state.entries.isEmpty() -> EmptyPanel("Aplankas tuščias", "Čia dar nėra failų")
                displayedEntries.isEmpty() -> EmptyPanel("Atitikmenų nerasta", "Pabandykite kitą pavadinimą")
                state.grid -> FileGrid(panelId, displayedState, tagsByPath, favoritePaths, scrollKey, viewModel, onRename, { onInfo(listOf(it)) }, onTrashEntry, onArchiveEntry, onTagEntry)
                else -> FileList(panelId, displayedState, tagsByPath, favoritePaths, scrollKey, viewModel, onRename, { onInfo(listOf(it)) }, onTrashEntry, onArchiveEntry, onTagEntry)
            }
            if (state.selectedPaths.isNotEmpty()) {
                SelectionActionDock(modifier = Modifier.align(Alignment.BottomCenter).padding(16.dp),
                    primaryActions = {
                        BrowserActionIconButton(BrowserAction.SHARE,
                            onClick = { viewModel.shareSelection(panelId) },
                            modifier = Modifier.testTag("selection_share_local"),
                        ) { Icon(Icons.Rounded.Share, contentDescription = uiText("Bendrinti")) }
                    },
                ) {
                    com.affilemanager.app.ui.components.CopyPathAction(state.entries.filter { it.absolutePath in state.selectedPaths }.map(FileEntry::absolutePath))
                    BrowserActionIconButton(BrowserAction.COPY, onClick = { viewModel.copySelection(panelId, move = false) }) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = uiText("Kopijuoti"))
                    }
                    if (localClipboard?.mode == ClipboardMode.COPY) {
                        BrowserActionIconButton(BrowserAction.COPY,
                            onClick = { viewModel.addSelectionToClipboard(panelId) },
                            modifier = Modifier.testTag("copy-more-local"),
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, contentDescription = uiText("Kopijuoti daugiau"))
                        }
                    }
                    if (featureVisible(OptionalFeature.FAVORITES)) BrowserActionIconButton(BrowserAction.FAVORITE,
                        onClick = { viewModel.addSelectionToFavorites(panelId) },
                        modifier = Modifier.testTag("selection_favorite_local"),
                    ) {
                        Icon(Icons.Rounded.Star, contentDescription = uiText("Pridėti prie mėgstamų"))
                    }
                    BrowserActionIconButton(BrowserAction.BOOKMARK,
                        onClick = { viewModel.bookmarkSelection(panelId) },
                        modifier = Modifier.testTag("selection_bookmark_local"),
                    ) {
                        Icon(Icons.Rounded.BookmarkAdd, contentDescription = uiText("Pridėti žymelę"))
                    }
                    BrowserActionIconButton(BrowserAction.INFO,
                        onClick = {
                            onInfo(state.entries.filter { it.absolutePath in state.selectedPaths })
                        },
                        modifier = Modifier.testTag("selection_info_local"),
                    ) {
                        Icon(Icons.Rounded.Info, contentDescription = uiText("Informacija"))
                    }
                    BrowserActionIconButton(BrowserAction.MOVE, onClick = { viewModel.copySelection(panelId, move = true) }) {
                        Icon(Icons.Rounded.ContentCut, contentDescription = uiText("Perkelti"))
                    }
                    BrowserActionIconButton(BrowserAction.COPY, onClick = onCopyToOther) {
                        Icon(Icons.AutoMirrored.Rounded.CompareArrows, contentDescription = uiText("Kopijuoti į kitą skydelį"))
                    }
                    if (state.selectedPaths.size == 1 || featureVisible(OptionalFeature.BATCH_RENAME)) BrowserActionIconButton(BrowserAction.RENAME, onClick = {
                        val selectedEntries = state.entries.filter { it.absolutePath in state.selectedPaths }
                        if (selectedEntries.size == 1) selectedEntries.firstOrNull()?.let(onRename)
                        else viewModel.beginBatchRename(selectedEntries.map(FileEntry::absolutePath))
                    }) {
                        Icon(
                            Icons.Rounded.Edit,
                            contentDescription = uiText(if (state.selectedPaths.size == 1) "Pervadinti" else "Masinis pervadinimas"),
                        )
                    }
                    BrowserActionIconButton(BrowserAction.ARCHIVE, onClick = onArchive) { Icon(Icons.Rounded.Archive, contentDescription = uiText("Archyvuoti")) }
                    val selectedEntries = state.entries.filter { it.absolutePath in state.selectedPaths }
                    if (featureVisible(OptionalFeature.ANALYSIS)) IconButton(
                        onClick = { viewModel.analyzeEntries(selectedEntries.map(FileEntry::absolutePath)) },
                        enabled = selectedEntries.isNotEmpty(),
                        modifier = Modifier.testTag("analyze_selection_local"),
                    ) {
                        Icon(Icons.Rounded.Analytics, contentDescription = uiText("Analizuoti pasirinktus"))
                    }
                    if (featureVisible(OptionalFeature.TAGS)) IconButton(onClick = onTag) { Icon(Icons.AutoMirrored.Rounded.Label, contentDescription = uiText("Žymos ir įvertinimas")) }
                    BrowserActionIconButton(BrowserAction.DELETE, onClick = onTrash) {
                        Icon(Icons.Rounded.Delete, contentDescription = uiText("Į šiukšlinę"), tint = MaterialTheme.colorScheme.error)
                    }
                    BrowserActionIconButton(BrowserAction.DELETE, onClick = onPermanentDelete, modifier = Modifier.testTag("delete_permanently_local")) {
                        Icon(
                            Icons.Rounded.DeleteForever,
                            contentDescription = uiText("Ištrinti visam laikui"),
                            tint = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            } else {
                FloatingActionButton(
                    onClick = { viewModel.activatePanel(panelId); onCreate() },
                    modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp).testTag("create_local_item"),
                ) {
                    Icon(Icons.Rounded.CreateNewFolder, contentDescription = uiText("Sukurti"))
                }
            }
        }
    }
    if (showViewingHistory) {
        ViewingHistoryDialog(
            recents = recents,
            onDismiss = { showViewingHistory = false },
            onOpen = { recent ->
                showViewingHistory = false
                viewModel.openQuickPath(recent.path, panelId)
            },
            onClear = viewModel::clearRecents,
        )
    }
    if (showFavoriteLocations) {
        FavoriteLocationsDialog(
            favorites = favorites,
            onDismiss = { showFavoriteLocations = false },
            onOpen = { path ->
                showFavoriteLocations = false
                viewModel.openQuickPath(path, panelId)
            },
            onRefresh = viewModel::refreshNavigationState,
        )
    }
    if (showEntryFilter) {
        DirectoryEntryFilterDialog(
            selected = entryFilters,
            onSelectedChange = { entryFilters = it },
            onDismiss = { showEntryFilter = false },
        )
    }
}

@Composable
private fun CompactPanelActions(
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    panelId: PanelId,
    state: PanelUiState,
    favorites: List<String>,
    clipboardAvailable: Boolean,
    batchRenameUndoAvailable: Boolean,
    viewModel: MainViewModel,
    onPaste: () -> Unit,
    onUndoBatchRename: () -> Unit,
    onDisplaySettings: () -> Unit,
    onShowFavorites: () -> Unit,
    onShowViewingHistory: () -> Unit,
    filterActive: Boolean,
    onOpenFilter: () -> Unit,
) {
    Box {
        com.affilemanager.app.ui.components.DirectoryActionsButton(onClick = { onExpandedChange(true) })
        DropdownMenu(expanded = expanded, onDismissRequest = { onExpandedChange(false) }) {
            if (clipboardAvailable) {
                DropdownMenuItem(
                    text = { LText("Įklijuoti") },
                    leadingIcon = { Icon(Icons.Rounded.ContentPaste, contentDescription = null) },
                    onClick = { onExpandedChange(false); onPaste() },
                )
                if (featureVisible(OptionalFeature.PLANS)) BrowserActionMenuItem(BrowserAction.COPY,
                    text = { LText("Įklijuoti į kelias vietas") },
                    leadingIcon = { Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, contentDescription = null) },
                    onClick = {
                        onExpandedChange(false)
                        viewModel.startAfPlanFromClipboard(destinationPanel = panelId)
                    },
                    modifier = Modifier.testTag("paste_to_many_$panelId"),
                )
            }
            if (batchRenameUndoAvailable) {
                DropdownMenuItem(
                    text = { LText("Atšaukti paskutinį masinį pervadinimą") },
                    leadingIcon = { Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = null) },
                    onClick = { onExpandedChange(false); onUndoBatchRename() },
                )
            }
            if (featureVisible(OptionalFeature.FAVORITES)) BrowserActionMenuItem(BrowserAction.FAVORITE,
                text = { LText(if (state.path in favorites) "Pašalinti iš mėgstamų" else "Pridėti prie mėgstamų") },
                leadingIcon = {
                    Icon(if (state.path in favorites) Icons.Rounded.Star else Icons.Rounded.StarBorder, contentDescription = null)
                },
                onClick = { viewModel.toggleFavorite(state.path); onExpandedChange(false) },
            )
            if (featureVisible(OptionalFeature.FAVORITES)) BrowserActionMenuItem(BrowserAction.FAVORITE,
                text = {
                    Column {
                        LText("Mėgstami")
                        LText(
                            itemCountLabel(favorites.count { File(it).exists() }),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                leadingIcon = { Icon(Icons.Rounded.Star, contentDescription = null) },
                modifier = Modifier.testTag("open_favorites_$panelId"),
                onClick = { onExpandedChange(false); onShowFavorites() },
            )
            if (featureVisible(OptionalFeature.RECENT)) DropdownMenuItem(
                text = { LText("Peržiūrų istorija") },
                leadingIcon = { Icon(Icons.Rounded.History, contentDescription = null) },
                onClick = { onExpandedChange(false); onShowViewingHistory() },
            )
            DropdownMenuItem(
                text = { LText("Operacijų centras") },
                leadingIcon = { Icon(Icons.Rounded.SwapHoriz, contentDescription = null) },
                modifier = Modifier.testTag("open_operations_$panelId"),
                onClick = {
                    onExpandedChange(false)
                    viewModel.setSection(AppSection.TOOLS)
                },
            )
            HorizontalDivider()
            DirectoryDisplayMenuItems(
                grid = state.grid,
                includeHidden = state.includeHidden,
                showThumbnails = state.showThumbnails,
                thumbnailsAvailable = true,
                sortMode = state.sortMode,
                sortDirection = state.sortDirection,
                displaySettingsTestTag = "display_settings_$panelId",
                onToggleHidden = { viewModel.toggleHidden(panelId) },
                onToggleLayout = { viewModel.toggleGrid(panelId) },
                onToggleThumbnails = { viewModel.toggleThumbnails(panelId) },
                onOpenSettings = onDisplaySettings,
                onSort = { viewModel.setSort(panelId, it) },
                onDismissMenu = { onExpandedChange(false) },
                filterActive = filterActive,
                onOpenFilter = onOpenFilter,
            )
            HorizontalDivider()
            if (featureVisible(OptionalFeature.TERMINAL)) DropdownMenuItem(
                text = { LText("Atidaryti terminalą šiame aplanke") },
                leadingIcon = { Icon(Icons.Rounded.Terminal, contentDescription = null) },
                onClick = { viewModel.openLocalTerminal(panelId); onExpandedChange(false) },
            )
            DropdownMenuItem(
                text = { LText("Atnaujinti") },
                leadingIcon = { Icon(Icons.Rounded.Refresh, contentDescription = null) },
                onClick = { viewModel.refreshPanel(panelId, scrollToTop = false); onExpandedChange(false) },
            )
        }
    }
}

@Composable
private fun ViewingHistoryDialog(
    recents: List<RecentItem>,
    onDismiss: () -> Unit,
    onOpen: (RecentItem) -> Unit,
    onClear: () -> Unit,
) {
    val dateFormat = rememberLocalizedDateTimeFormat(DateFormat.SHORT, DateFormat.SHORT)
    AfModalDialog(
        title = "Peržiūrų istorija",
        icon = Icons.Rounded.History,
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("viewing_history_dialog"),
        showFooter = recents.isNotEmpty(),
        expandedContent = true,
        actions = {
            if (recents.isNotEmpty()) TextButton(onClick = onClear) { LText("Išvalyti istoriją") }
        },
    ) {
        if (recents.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                LText("Peržiūrėtų failų istorija tuščia")
            }
        } else {
            LazyColumn(modifier = Modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 12.dp)) {
                items(recents, key = { "history:${it.path}" }) { recent ->
                    Row(
                        modifier = Modifier.fillMaxWidth().combinedClickable(onClick = { onOpen(recent) }).padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.History, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Column(modifier = Modifier.weight(1f).padding(start = 10.dp)) {
                            Text(File(recent.path).name.ifBlank { recent.path }, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            CanonicalPathText(recent.path, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(dateFormat.format(Date(recent.openedAtMillis)), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    HorizontalDivider()
                }
            }
        }
    }
}

@Composable
private fun PanelTabsBar(
    panel: PanelId,
    workspace: PanelWorkspace,
    viewModel: MainViewModel,
    onBeforeTabAction: () -> Unit = {},
) {
    var menu by remember { mutableStateOf(false) }
    com.affilemanager.app.ui.theme.AppearanceContentOn(MaterialTheme.colorScheme.surfaceContainerLow) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("panel_tabs_$panel")
            .padding(horizontal = 6.dp, vertical = 3.dp)
            .background(MaterialTheme.colorScheme.surfaceContainerLow, RoundedCornerShape(22.dp))
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 6.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        workspace.tabs.forEach { tab ->
            FilterChip(
                selected = tab.id == workspace.activeTabId,
                onClick = { onBeforeTabAction(); viewModel.activateTab(panel, tab.id) },
                label = { Text(File(tab.path).name.ifBlank { tab.path }, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                leadingIcon = if (tab.locked) {
                    { Icon(Icons.Rounded.Lock, contentDescription = uiText("Užrakinta"), modifier = Modifier.size(16.dp)) }
                } else null,
            )
        }
        IconButton(onClick = { onBeforeTabAction(); viewModel.newTab(panel) }) {
            Icon(Icons.Rounded.Add, contentDescription = uiText("Nauja kortelė"))
        }
        Box {
            IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, contentDescription = uiText("Kortelės veiksmai")) }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(
                    text = { LText("Dubliuoti kortelę") },
                    leadingIcon = { Icon(Icons.Rounded.ContentCopy, contentDescription = null) },
                    onClick = { onBeforeTabAction(); viewModel.duplicateTab(panel); menu = false },
                )
                DropdownMenuItem(
                    text = { LText(if (workspace.activeTab.locked) "Atrakinti kortelę" else "Užrakinti kortelę") },
                    leadingIcon = {
                        Icon(if (workspace.activeTab.locked) Icons.Rounded.LockOpen else Icons.Rounded.Lock, contentDescription = null)
                    },
                    onClick = { onBeforeTabAction(); viewModel.toggleTabLock(panel); menu = false },
                )
                DropdownMenuItem(
                    text = { LText("Uždaryti kortelę") },
                    leadingIcon = { Icon(Icons.Rounded.Close, contentDescription = null) },
                    enabled = workspace.tabs.size > 1 && !workspace.activeTab.locked,
                    onClick = { onBeforeTabAction(); viewModel.closeActiveTab(panel); menu = false },
                )
                DropdownMenuItem(
                    text = { LText("Atkurti uždarytą kortelę") },
                    leadingIcon = { Icon(Icons.Rounded.Restore, contentDescription = null) },
                    enabled = workspace.closedTabs.isNotEmpty(),
                    onClick = { onBeforeTabAction(); viewModel.restoreClosedTab(panel); menu = false },
                )
                HorizontalDivider()
                DropdownMenuItem(
                    text = { LText("Sukeisti skydelius") },
                    leadingIcon = { Icon(Icons.Rounded.SwapHoriz, contentDescription = null) },
                    onClick = { onBeforeTabAction(); viewModel.swapPanels(); menu = false },
                )
                if (featureVisible(OptionalFeature.COMPARE)) DropdownMenuItem(
                    text = { LText("Palyginti skydelių aplankus") },
                    leadingIcon = { Icon(Icons.AutoMirrored.Rounded.CompareArrows, contentDescription = null) },
                    onClick = { onBeforeTabAction(); viewModel.comparePanels(); menu = false },
                )
            }
        }
    }
}

}

@Composable
private fun Breadcrumbs(path: String, onNavigate: (String) -> Unit) {
    val file = remember(path) { runCatching { File(path).canonicalFile }.getOrElse { File(path).absoluteFile } }
    val chain = remember(path) {
        generateSequence(file) { it.parentFile }.toList().asReversed()
    }
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 10.dp, vertical = 3.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        chain.forEach { part ->
            AssistChip(
                onClick = { onNavigate(part.absolutePath) },
                label = { Text(part.name.ifBlank { part.absolutePath }, maxLines = 1) },
            )
        }
    }
}

@Composable
internal fun FileList(
    panel: PanelId,
    state: PanelUiState,
    tagsByPath: Map<String, TaggedFileRecord>,
    favoritePaths: Set<String>,
    scrollKey: FileScrollKey,
    viewModel: MainViewModel,
    onRename: (FileEntry) -> Unit,
    onInfo: (FileEntry) -> Unit,
    onTrash: (FileEntry) -> Unit,
    onArchive: (FileEntry) -> Unit,
    onTag: (FileEntry) -> Unit,
) {
    val context = LocalContext.current
    val interfaceLanguage = LocalConfiguration.current.locales[0].language
    val chooserError = uiText("Programų pasirinkiklio atidaryti nepavyko")
    val dateFormat = rememberLocalizedDateTimeFormat(DateFormat.SHORT, DateFormat.SHORT)
    val largestSizeBytes = remember(state.entries, state.sortMode) {
        state.entries.takeIf { state.sortMode == SortMode.SIZE }
            ?.asSequence()
            ?.filter(FileEntry::metadataComplete)
            ?.maxOfOrNull(FileEntry::sizeBytes)
    }
    val initialPosition = remember(scrollKey) { viewModel.fileScrollPosition(scrollKey) }
    var restoringPosition by remember(scrollKey) {
        mutableStateOf(initialPosition.firstVisibleItemIndex > 0 || initialPosition.firstVisibleItemScrollOffset > 0)
    }

    var pinInitialTop by remember(scrollKey) {
        mutableStateOf(ProgressiveScrollRules.startsPinnedToTop(initialPosition))
    }
    val listState = key(scrollKey) {
        rememberLazyListState()
    }
    var handledTopRequest by remember(scrollKey) { mutableLongStateOf(state.scrollToTopRequest) }
    LaunchedEffect(scrollKey, state.scrollToTopRequest) {
        if (state.scrollToTopRequest != handledTopRequest) {
            handledTopRequest = state.scrollToTopRequest
            restoringPosition = false
            pinInitialTop = true
            listState.requestScrollToItem(0)
        }
    }
    val userDragging by listState.interactionSource.collectIsDraggedAsState()
    LaunchedEffect(scrollKey, userDragging) {
        if (userDragging) pinInitialTop = false
    }
    LaunchedEffect(scrollKey, state.entries.size, state.entries.firstOrNull()?.absolutePath, state.loading, pinInitialTop) {
        if (pinInitialTop && state.entries.isNotEmpty()) {
            // Apply at the next measure so stable item keys cannot anchor an
            // early partial result (such as Android) above the final first item.
            listState.requestScrollToItem(0)
            if (!state.loading) pinInitialTop = false
        } else if (restoringPosition && state.entries.isNotEmpty() &&
            (state.entries.size > initialPosition.firstVisibleItemIndex || !state.loading)
        ) {
            val index = initialPosition.firstVisibleItemIndex.coerceAtMost(state.entries.lastIndex)
            val offset = initialPosition.firstVisibleItemScrollOffset.takeIf {
                index == initialPosition.firstVisibleItemIndex
            } ?: 0
            listState.scrollToItem(index, offset)
            restoringPosition = false
        }
    }
    LaunchedEffect(scrollKey, listState) {
        snapshotFlow {
            val position = ProgressiveScrollRules.positionToPersist(
                pinnedToTop = pinInitialTop,
                firstVisibleItemIndex = listState.firstVisibleItemIndex,
                firstVisibleItemScrollOffset = listState.firstVisibleItemScrollOffset,
            )
            Triple(restoringPosition, position.firstVisibleItemIndex, position.firstVisibleItemScrollOffset)
        }.collect { (restoring, index, offset) ->
            if (!restoring) viewModel.saveFileScrollPosition(scrollKey, index, offset)
        }
    }
    DisposableEffect(scrollKey, listState, pinInitialTop) {
        onDispose {
            if (!restoringPosition) {
                val position = ProgressiveScrollRules.positionToPersist(
                    pinnedToTop = pinInitialTop,
                    firstVisibleItemIndex = listState.firstVisibleItemIndex,
                    firstVisibleItemScrollOffset = listState.firstVisibleItemScrollOffset,
                )
                viewModel.saveFileScrollPosition(
                    scrollKey,
                    position.firstVisibleItemIndex,
                    position.firstVisibleItemScrollOffset,
                )
            }
        }
    }
    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .longPressDragSelect(
                    state = listState,
                    itemCount = state.entries.size,
                    isSelected = { index -> state.entries.getOrNull(index)?.absolutePath in state.selectedPaths },
                    onSelectionChange = { indices, selected ->
                        viewModel.setSelection(
                            panel,
                            indices.mapNotNull { index -> state.entries.getOrNull(index)?.absolutePath },
                            selected,
                        )
                    },
                )
                .testTag("file_list_$panel"),
            contentPadding = PaddingValues(bottom = 88.dp),
        ) {
            items(state.entries, key = FileEntry::absolutePath, contentType = FileEntry::kind) { entry ->
                val tagRecord = tagsByPath[entry.absolutePath]
                val metadata = remember(entry, state.sortMode) {
                    entryMeta(entry, dateFormat, showDirectorySize = state.sortMode == SortMode.SIZE)
                }
                val tagText = remember(entry, tagRecord) { tagSummary(entry, tagRecord) }
                FileRow(
                    entry = entry,
                    metadata = metadata,
                    tagText = tagText,
                    selected = entry.absolutePath in state.selectedPaths,
                    selectionActive = state.selectedPaths.isNotEmpty(),
                    showThumbnails = state.showThumbnails,
                    iconScalePercent = state.iconScalePercent,
                    spacingScalePercent = state.spacingScalePercent,
                    largestSizeBytes = largestSizeBytes,
                    onClick = { handleEntryClick(panel, state, entry, viewModel) },
                    onLongClick = { viewModel.toggleSelection(panel, entry.absolutePath) },
                    onPreview = { viewModel.activatePanel(panel); viewModel.open(entry) },
                    onOpenWith = {
                        runCatching { openWith(context, PreviewSource.Local(entry)) }
                            .onFailure {
                                Toast.makeText(
                                    context,
                                    it.message?.let { message -> UiTranslator.translate(message, interfaceLanguage) } ?: chooserError,
                                    Toast.LENGTH_LONG,
                                ).show()
                            }
                    },
                    onSelect = { viewModel.toggleSelection(panel, entry.absolutePath) },
                    onRename = { onRename(entry) },
                    onInfo = { onInfo(entry) },
                    onTrash = { onTrash(entry) },
                    onArchive = { onArchive(entry) },
                    onAnalyze = { viewModel.analyzeEntries(listOf(entry.absolutePath)) },
                    onTag = { onTag(entry) },
                    favorite = entry.absolutePath in favoritePaths,
                    onCopy = { viewModel.copyEntry(panel, entry.absolutePath, move = false) },
                    onMove = { viewModel.copyEntry(panel, entry.absolutePath, move = true) },
                    onToggleFavorite = { viewModel.toggleFavorite(entry.absolutePath) },
                    onBookmark = { viewModel.bookmarkPath(entry.absolutePath) },
                    onShare = { viewModel.shareEntry(entry.absolutePath) },
                )
            }
        }
        if (state.entries.isNotEmpty()) Spacer(Modifier.size(1.dp).testTag("file_list_content_$panel"))
        LazyListFastScroller(listState)
        if (!state.loading) Spacer(Modifier.size(1.dp).testTag("file_list_ready_$panel"))
    }
}

@Composable
internal fun FileGrid(
    panel: PanelId,
    state: PanelUiState,
    tagsByPath: Map<String, TaggedFileRecord>,
    favoritePaths: Set<String>,
    scrollKey: FileScrollKey,
    viewModel: MainViewModel,
    onRename: (FileEntry) -> Unit,
    onInfo: (FileEntry) -> Unit,
    onTrash: (FileEntry) -> Unit,
    onArchive: (FileEntry) -> Unit,
    onTag: (FileEntry) -> Unit,
) {
    val context = LocalContext.current
    val interfaceLanguage = LocalConfiguration.current.locales[0].language
    val chooserError = uiText("Programų pasirinkiklio atidaryti nepavyko")
    val largestSizeBytes = remember(state.entries, state.sortMode) {
        state.entries.takeIf { state.sortMode == SortMode.SIZE }
            ?.asSequence()
            ?.filter(FileEntry::metadataComplete)
            ?.maxOfOrNull(FileEntry::sizeBytes)
    }
    val reserveTagSpace = remember(state.entries, tagsByPath) {
        state.entries.any { entry -> tagSummary(entry, tagsByPath[entry.absolutePath]) != null }
    }
    val initialPosition = remember(scrollKey) { viewModel.fileScrollPosition(scrollKey) }
    var restoringPosition by remember(scrollKey) {
        mutableStateOf(initialPosition.firstVisibleItemIndex > 0 || initialPosition.firstVisibleItemScrollOffset > 0)
    }
    var pinInitialTop by remember(scrollKey) {
        mutableStateOf(ProgressiveScrollRules.startsPinnedToTop(initialPosition))
    }
    val gridState = key(scrollKey) {
        rememberLazyGridState()
    }
    var handledTopRequest by remember(scrollKey) { mutableLongStateOf(state.scrollToTopRequest) }
    LaunchedEffect(scrollKey, state.scrollToTopRequest) {
        if (state.scrollToTopRequest != handledTopRequest) {
            handledTopRequest = state.scrollToTopRequest
            restoringPosition = false
            pinInitialTop = true
            gridState.requestScrollToItem(0)
        }
    }
    val userDragging by gridState.interactionSource.collectIsDraggedAsState()
    LaunchedEffect(scrollKey, userDragging) {
        if (userDragging) pinInitialTop = false
    }
    LaunchedEffect(scrollKey, state.entries.size, state.entries.firstOrNull()?.absolutePath, state.loading, pinInitialTop) {
        if (pinInitialTop && state.entries.isNotEmpty()) {
            // Apply at the next measure so stable item keys cannot anchor an
            // early partial result (such as Android) above the final first item.
            gridState.requestScrollToItem(0)
            if (!state.loading) pinInitialTop = false
        } else if (restoringPosition && state.entries.isNotEmpty() &&
            (state.entries.size > initialPosition.firstVisibleItemIndex || !state.loading)
        ) {
            val index = initialPosition.firstVisibleItemIndex.coerceAtMost(state.entries.lastIndex)
            val offset = initialPosition.firstVisibleItemScrollOffset.takeIf {
                index == initialPosition.firstVisibleItemIndex
            } ?: 0
            gridState.scrollToItem(index, offset)
            restoringPosition = false
        }
    }
    LaunchedEffect(scrollKey, gridState) {
        snapshotFlow {
            val position = ProgressiveScrollRules.positionToPersist(
                pinnedToTop = pinInitialTop,
                firstVisibleItemIndex = gridState.firstVisibleItemIndex,
                firstVisibleItemScrollOffset = gridState.firstVisibleItemScrollOffset,
            )
            Triple(restoringPosition, position.firstVisibleItemIndex, position.firstVisibleItemScrollOffset)
        }.collect { (restoring, index, offset) ->
            if (!restoring) viewModel.saveFileScrollPosition(scrollKey, index, offset)
        }
    }
    DisposableEffect(scrollKey, gridState, pinInitialTop) {
        onDispose {
            if (!restoringPosition) {
                val position = ProgressiveScrollRules.positionToPersist(
                    pinnedToTop = pinInitialTop,
                    firstVisibleItemIndex = gridState.firstVisibleItemIndex,
                    firstVisibleItemScrollOffset = gridState.firstVisibleItemScrollOffset,
                )
                viewModel.saveFileScrollPosition(
                    scrollKey,
                    position.firstVisibleItemIndex,
                    position.firstVisibleItemScrollOffset,
                )
            }
        }
    }
    Box(modifier = Modifier.fillMaxSize()) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(com.affilemanager.app.ui.components.directoryGridColumns(state.gridColumns, state.gridColumnsLandscape)),
            state = gridState,
            modifier = Modifier
                .fillMaxSize()
                .longPressDragSelect(
                    state = gridState,
                    itemCount = state.entries.size,
                    isSelected = { index -> state.entries.getOrNull(index)?.absolutePath in state.selectedPaths },
                    onSelectionChange = { indices, selected ->
                        viewModel.setSelection(
                            panel,
                            indices.mapNotNull { index -> state.entries.getOrNull(index)?.absolutePath },
                            selected,
                        )
                    },
                )
                .testTag("file_grid_$panel"),
            contentPadding = PaddingValues(8.dp, 6.dp, 8.dp, 88.dp),
            horizontalArrangement = Arrangement.spacedBy((5f * state.spacingScalePercent / 100f).dp),
            verticalArrangement = Arrangement.spacedBy((5f * state.spacingScalePercent / 100f).dp),
        ) {
            items(state.entries, key = FileEntry::absolutePath, contentType = FileEntry::kind) { entry ->
                val tagRecord = tagsByPath[entry.absolutePath]
                val tagText = remember(entry, tagRecord) { tagSummary(entry, tagRecord) }
                FileTile(
                    entry = entry,
                    tagText = tagText,
                    selected = entry.absolutePath in state.selectedPaths,
                    selectionActive = state.selectedPaths.isNotEmpty(),
                    showThumbnails = state.showThumbnails,
                    iconScalePercent = state.iconScalePercent,
                    spacingScalePercent = state.spacingScalePercent,
                    gridStyle = state.gridStyle,
                    largestSizeBytes = largestSizeBytes,
                    reserveTagSpace = reserveTagSpace,
                    onClick = { handleEntryClick(panel, state, entry, viewModel) },
                    onLongClick = { viewModel.toggleSelection(panel, entry.absolutePath) },
                    onPreview = { viewModel.activatePanel(panel); viewModel.open(entry) },
                    onOpenWith = {
                        runCatching { openWith(context, PreviewSource.Local(entry)) }
                            .onFailure {
                                Toast.makeText(
                                    context,
                                    it.message?.let { message -> UiTranslator.translate(message, interfaceLanguage) } ?: chooserError,
                                    Toast.LENGTH_LONG,
                                ).show()
                            }
                    },
                    onSelect = { viewModel.toggleSelection(panel, entry.absolutePath) },
                    onRename = { onRename(entry) },
                    onInfo = { onInfo(entry) },
                    onTrash = { onTrash(entry) },
                    onArchive = { onArchive(entry) },
                    onAnalyze = { viewModel.analyzeEntries(listOf(entry.absolutePath)) },
                    onTag = { onTag(entry) },
                    favorite = entry.absolutePath in favoritePaths,
                    onCopy = { viewModel.copyEntry(panel, entry.absolutePath, move = false) },
                    onMove = { viewModel.copyEntry(panel, entry.absolutePath, move = true) },
                    onToggleFavorite = { viewModel.toggleFavorite(entry.absolutePath) },
                    onBookmark = { viewModel.bookmarkPath(entry.absolutePath) },
                    onShare = { viewModel.shareEntry(entry.absolutePath) },
                )
            }
        }
        if (state.entries.isNotEmpty()) Spacer(Modifier.size(1.dp).testTag("file_grid_content_$panel"))
        LazyGridFastScroller(gridState)
        if (!state.loading) Spacer(Modifier.size(1.dp).testTag("file_grid_ready_$panel"))
    }
}

private fun handleEntryClick(panel: PanelId, state: PanelUiState, entry: FileEntry, viewModel: MainViewModel) {
    viewModel.activatePanel(panel)
    if (state.selectedPaths.isNotEmpty()) viewModel.toggleSelection(panel, entry.absolutePath) else viewModel.open(entry)
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FileRow(
    entry: FileEntry,
    metadata: String,
    tagText: String?,
    selected: Boolean,
    selectionActive: Boolean,
    showThumbnails: Boolean,
    iconScalePercent: Int,
    spacingScalePercent: Int,
    largestSizeBytes: Long?,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onPreview: () -> Unit,
    onOpenWith: () -> Unit,
    onSelect: () -> Unit,
    onRename: () -> Unit,
    onInfo: () -> Unit,
    onTrash: () -> Unit,
    onArchive: () -> Unit,
    onAnalyze: () -> Unit,
    onTag: () -> Unit,
    favorite: Boolean,
    onCopy: () -> Unit,
    onMove: () -> Unit,
    onToggleFavorite: () -> Unit,
    onBookmark: () -> Unit,
    onShare: () -> Unit,
) {
    val selectionShape = RoundedCornerShape(8.dp)
    val iconSize = (42f * iconScalePercent / 100f).dp
    val verticalPadding = (9f * spacingScalePercent / 100f).dp
    val itemSpacing = (12f * spacingScalePercent / 100f).dp
    val itemAlpha = if (entry.isHidden && !selected) 0.64f else 1f
    com.affilemanager.app.ui.theme.AppearanceContentOn(if (selected) MaterialTheme.colorScheme.primaryContainer else androidx.compose.ui.graphics.Color.Transparent) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("local_entry_${entry.absolutePath}")
            .then(
                if (selected) {
                    Modifier
                        .background(MaterialTheme.colorScheme.primaryContainer, selectionShape)
                        .border(1.5.dp, MaterialTheme.colorScheme.primary, selectionShape)
                } else {
                    Modifier
                },
            )
            .alpha(itemAlpha)
            .semantics { onLongClick { onLongClick(); true } }
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = verticalPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(itemSpacing),
    ) {
        LocalFileVisual(
            entry = entry,
            targetWidth = iconSize,
            targetHeight = iconSize,
            showThumbnails = showThumbnails,
            modifier = Modifier.size(iconSize),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(entry.name, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = if (entry.isDirectory) FontWeight.SemiBold else FontWeight.Normal)
            LText(metadata, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (largestSizeBytes != null && entry.metadataComplete) {
                FileSizeBar(
                    sizeBytes = entry.sizeBytes,
                    largestSizeBytes = largestSizeBytes,
                    identity = entry.absolutePath,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            tagText?.let { summary ->
                Text(summary, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (!entry.isReadable) LText("Neprieinama", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
        if (!selectionActive) EntryActionsButton(entry, onPreview, onOpenWith, onSelect, onRename, onInfo, onTrash, onArchive, onAnalyze, onTag, favorite, onCopy, onMove, onToggleFavorite, onBookmark, onShare)
    }
    }
    HorizontalDivider(
        modifier = Modifier.padding(start = iconSize + itemSpacing + 12.dp),
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FileTile(
    entry: FileEntry,
    tagText: String?,
    selected: Boolean,
    selectionActive: Boolean,
    showThumbnails: Boolean,
    iconScalePercent: Int,
    spacingScalePercent: Int,
    gridStyle: DirectoryGridStyle,
    largestSizeBytes: Long?,
    reserveTagSpace: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onPreview: () -> Unit,
    onOpenWith: () -> Unit,
    onSelect: () -> Unit,
    onRename: () -> Unit,
    onInfo: () -> Unit,
    onTrash: () -> Unit,
    onArchive: () -> Unit,
    onAnalyze: () -> Unit,
    onTag: () -> Unit,
    favorite: Boolean,
    onCopy: () -> Unit,
    onMove: () -> Unit,
    onToggleFavorite: () -> Unit,
    onBookmark: () -> Unit,
    onShare: () -> Unit,
) {
    val selectionShape = RoundedCornerShape(12.dp)
    val visualHeight = (76f * iconScalePercent / 100f).dp
    val innerPadding = (9f * spacingScalePercent / 100f).dp
    val sizeBarSlotHeight = if (largestSizeBytes != null) 10.dp else 0.dp
    val tagSlotHeight = if (reserveTagSpace) 18.dp else 0.dp
    val extraContentHeight = sizeBarSlotHeight + tagSlotHeight
    val metadata = if (!entry.isDirectory || largestSizeBytes != null && entry.metadataComplete) {
        FileSystemRules.humanBytes(entry.sizeBytes)
    } else {
        null
    }
    val itemAlpha = if (entry.isHidden && !selected) 0.64f else 1f
    Card(
        modifier = Modifier
            .testTag("local_entry_${entry.absolutePath}")
            .then(if (selected) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, selectionShape) else Modifier)
            .alpha(itemAlpha)
            .semantics { onLongClick { onLongClick(); true } }
            .clickable(onClick = onClick),
        shape = if (gridStyle == DirectoryGridStyle.CLASSIC) RoundedCornerShape(4.dp) else selectionShape,
        colors = CardDefaults.cardColors(
            containerColor = when {
                selected -> MaterialTheme.colorScheme.primaryContainer
                gridStyle == DirectoryGridStyle.CLASSIC -> MaterialTheme.colorScheme.surface.copy(alpha = 0f)
                else -> MaterialTheme.colorScheme.surfaceContainer
            },
        ),
    ) {
        DirectoryGridItemContent(
            title = entry.name,
            metadata = metadata,
            visualHeight = visualHeight,
            innerPadding = innerPadding,
            extraContentHeight = extraContentHeight,
            visual = {
                LocalFileVisual(
                    entry = entry,
                    targetWidth = (96f * iconScalePercent / 100f).dp,
                    targetHeight = visualHeight,
                    showThumbnails = showThumbnails,
                    modifier = Modifier.fillMaxSize(),
                )
            },
            actions = {
                if (!selectionActive) EntryActionsButton(entry, onPreview, onOpenWith, onSelect, onRename, onInfo, onTrash, onArchive, onAnalyze, onTag, favorite, onCopy, onMove, onToggleFavorite, onBookmark, onShare)
            },
            extraContent = {
                if (largestSizeBytes != null && entry.metadataComplete) {
                    Box(modifier = Modifier.fillMaxWidth().height(sizeBarSlotHeight)) {
                        FileSizeBar(
                            sizeBytes = entry.sizeBytes,
                            largestSizeBytes = largestSizeBytes,
                            identity = entry.absolutePath,
                            modifier = Modifier.padding(top = 3.dp),
                        )
                    }
                } else if (sizeBarSlotHeight > 0.dp) {
                    Spacer(Modifier.height(sizeBarSlotHeight))
                }
                if (reserveTagSpace) {
                    Box(
                        modifier = Modifier.fillMaxWidth().height(tagSlotHeight),
                        contentAlignment = Alignment.TopStart,
                    ) {
                        tagText?.let { summary ->
                            Text(
                                summary,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            },
        )
    }
}

private fun tagSummary(entry: FileEntry, record: TaggedFileRecord?): String? {
    record ?: return null
    val current = entry.isDirectory || (entry.sizeBytes == record.sizeBytes && entry.modifiedAtMillis == record.modifiedAtMillis)
    val parts = buildList {
        if (record.rating > 0) add("★".repeat(record.rating))
        if (record.tags.isNotEmpty()) add(record.tags.sorted().joinToString(" · "))
        if (!current) add("pasenęs įrašas")
    }
    return parts.takeIf { it.isNotEmpty() }?.joinToString("  ")
}

@Composable
private fun TagDialog(
    paths: List<String>,
    definitions: List<FileTagDefinition>,
    records: List<TaggedFileRecord>,
    onDismiss: () -> Unit,
    onApply: (Set<String>, Int?, Int) -> Unit,
    onClear: () -> Unit,
    onExport: () -> Unit,
    onImport: (() -> Unit)?,
) {
    val currentRecords = remember(paths, records) { records.filter { it.path in paths.toSet() } }
    val currentTags = remember(currentRecords) { currentRecords.flatMap(TaggedFileRecord::tags).toSortedSet() }
    var selectedTags by remember(paths) { mutableStateOf(emptySet<String>()) }
    var typedTags by remember(paths) { mutableStateOf("") }
    var rating by remember(paths) { mutableStateOf<Int?>(null) }
    val colors = remember { listOf(0xff1976d2, 0xff2e7d32, 0xffed6c02, 0xff9c27b0, 0xffc62828).map(Long::toInt) }
    var selectedColor by remember(paths) { mutableIntStateOf(colors.first()) }
    val parsedTags = remember(typedTags, selectedTags) {
        selectedTags + typedTags.split(',', '\n').map(String::trim).filter(String::isNotEmpty)
    }
    AfModalDialog(
        title = "Žymos ir įvertinimas",
        icon = Icons.AutoMirrored.Rounded.Label,
        modifier = Modifier.testTag("tag_dialog"),
        onDismissRequest = onDismiss,
        actions = {
            TextButton(onClick = onDismiss) { LText("Atšaukti") }
            Button(onClick = { onApply(parsedTags, rating, selectedColor) }, enabled = parsedTags.isNotEmpty() || rating != null) {
                LText("Taikyti")
            }
        },
    ) {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).testTag("tag_dialog_content").padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                LText("Pasirinkta: ${paths.size}. Naujos žymos pridedamos prie esamų; viską pašalina atskiras mygtukas.", style = MaterialTheme.typography.bodySmall)
                if (currentTags.isNotEmpty()) {
                    LText("Dabartinės: ${currentTags.joinToString(" · ")}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                }
                if (definitions.isNotEmpty()) {
                    LText("Esamos žymos", style = MaterialTheme.typography.labelLarge)
                    Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        definitions.take(40).forEach { definition ->
                            FilterChip(
                                selected = definition.name in selectedTags,
                                onClick = {
                                    selectedTags = if (definition.name in selectedTags) selectedTags - definition.name else selectedTags + definition.name
                                },
                                label = { Text(definition.name) },
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = typedTags,
                    onValueChange = { typedTags = it.take(500) },
                    label = { LText("Naujos žymos, atskirtos kableliais") },
                    supportingText = { LText("Hierarchija: Projektas/Dokumentai") },
                    modifier = Modifier.fillMaxWidth(),
                )
                LText("Naujų žymų spalva", style = MaterialTheme.typography.labelLarge)
                com.affilemanager.app.ui.components.AfActionRow {
                    colors.forEachIndexed { index, color ->
                        FilterChip(
                            selected = color == selectedColor,
                            onClick = { selectedColor = color },
                            modifier = Modifier.testTag("tag_color_$index"),
                            label = { LText("●", color = Color(color)) },
                        )
                    }
                }
                LText("Įvertinimas (nepasirinkus nekeičiamas)", style = MaterialTheme.typography.labelLarge)
                Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    listOf<Int?>(null, 1, 2, 3, 4, 5).forEach { value ->
                        FilterChip(
                            selected = rating == value,
                            onClick = { rating = value },
                            label = { Text(value?.let { "★".repeat(it) } ?: uiText("Nekeisti")) },
                        )
                    }
                }
                Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(onClick = onClear, enabled = currentRecords.isNotEmpty()) { LText("Pašalinti visas") }
                    OutlinedButton(onClick = onExport) { LText("Eksportuoti") }
                    onImport?.let { importAction -> OutlinedButton(onClick = importAction) { LText("Importuoti JSON") } }
                }
            }
    }
}

@Composable
private fun EntryActionsButton(
    entry: FileEntry,
    onPreview: () -> Unit,
    onOpenWith: () -> Unit,
    onSelect: () -> Unit,
    onRename: () -> Unit,
    onInfo: () -> Unit,
    onTrash: () -> Unit,
    onArchive: () -> Unit,
    onAnalyze: () -> Unit,
    onTag: () -> Unit,
    favorite: Boolean,
    onCopy: () -> Unit,
    onMove: () -> Unit,
    onToggleFavorite: () -> Unit,
    onBookmark: () -> Unit,
    onShare: () -> Unit,
) {
    var expanded by remember(entry.absolutePath) { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }) {
            Icon(Icons.Rounded.MoreVert, contentDescription = uiText("Failo veiksmai: ${entry.name}"))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            com.affilemanager.app.ui.components.CopyPathAction(listOf(entry.absolutePath), menu = true, onCopied = { expanded = false })
            DropdownMenuItem(
                text = {
                    LText(
                        when {
                            entry.isDirectory -> "Atidaryti aplanką"
                            entry.kind == EntryKind.ARCHIVE -> "Atidaryti archyvą"
                            else -> "Peržiūrėti čia"
                        },
                    )
                },
                leadingIcon = {
                    Icon(
                        when {
                            entry.isDirectory -> Icons.Rounded.Folder
                            entry.kind == EntryKind.ARCHIVE -> Icons.Rounded.Archive
                            else -> Icons.Rounded.Visibility
                        },
                        contentDescription = null,
                    )
                },
                onClick = { expanded = false; onPreview() },
                enabled = entry.isReadable,
            )
            if (!entry.isDirectory) {
                DropdownMenuItem(
                    text = { LText("Atidaryti su kita programa") },
                    leadingIcon = { Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null) },
                    onClick = { expanded = false; onOpenWith() },
                    enabled = entry.isReadable,
                )
            }
            DropdownMenuItem(
                text = { LText("Pasirinkti") },
                leadingIcon = { Icon(Icons.Rounded.CheckCircle, contentDescription = null) },
                onClick = { expanded = false; onSelect() },
            )
            BrowserActionMenuItem(BrowserAction.COPY,
                text = { LText("Kopijuoti") },
                leadingIcon = { Icon(Icons.Rounded.ContentCopy, contentDescription = null) },
                onClick = { expanded = false; onCopy() },
                enabled = entry.isReadable,
                modifier = Modifier.testTag("copy_entry_action"),
            )
            BrowserActionMenuItem(BrowserAction.MOVE,
                text = { LText("Perkelti") },
                leadingIcon = { Icon(Icons.Rounded.ContentCut, contentDescription = null) },
                onClick = { expanded = false; onMove() },
                enabled = entry.isReadable,
                modifier = Modifier.testTag("move_entry_action"),
            )
            BrowserActionMenuItem(BrowserAction.ARCHIVE,
                text = { LText("Archyvuoti") },
                leadingIcon = { Icon(Icons.Rounded.Archive, contentDescription = null) },
                onClick = { expanded = false; onArchive() },
                enabled = entry.isReadable,
                modifier = Modifier.testTag("archive_entry_action"),
            )
            if (entry.isDirectory && featureVisible(OptionalFeature.ANALYSIS)) {
                DropdownMenuItem(
                    text = { LText("Analizuoti dabartinį aplanką") },
                    leadingIcon = { Icon(Icons.Rounded.Analytics, contentDescription = null) },
                    onClick = { expanded = false; onAnalyze() },
                    enabled = entry.isReadable,
                    modifier = Modifier.testTag("analyze_entry_action"),
                )
            }
            HorizontalDivider()
            BrowserActionMenuItem(BrowserAction.RENAME,
                text = { LText("Pervadinti") },
                leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                onClick = { expanded = false; onRename() },
            )
            BrowserActionMenuItem(BrowserAction.INFO,
                text = { LText("Informacija") },
                leadingIcon = { Icon(Icons.Rounded.Info, contentDescription = null) },
                onClick = { expanded = false; onInfo() },
            )
            if (featureVisible(OptionalFeature.TAGS)) DropdownMenuItem(
                text = { LText("Žymos ir įvertinimas") },
                leadingIcon = { Icon(Icons.AutoMirrored.Rounded.Label, contentDescription = null) },
                onClick = { expanded = false; onTag() },
                modifier = Modifier.testTag("tag_entry_action"),
            )
            if (featureVisible(OptionalFeature.FAVORITES)) BrowserActionMenuItem(BrowserAction.FAVORITE,
                text = { LText(if (favorite) "Pašalinti iš mėgstamų" else "Pridėti prie mėgstamų") },
                leadingIcon = {
                    Icon(if (favorite) Icons.Rounded.Star else Icons.Rounded.StarBorder, contentDescription = null)
                },
                onClick = { expanded = false; onToggleFavorite() },
                modifier = Modifier.testTag("favorite_entry_action"),
            )
            BrowserActionMenuItem(BrowserAction.BOOKMARK,
                text = { LText("Pridėti žymelę") },
                leadingIcon = { Icon(Icons.Rounded.BookmarkAdd, contentDescription = null) },
                onClick = { expanded = false; onBookmark() },
                modifier = Modifier.testTag("bookmark_entry_action"),
            )
            BrowserActionMenuItem(BrowserAction.SHARE,
                text = { LText("Bendrinti") },
                leadingIcon = { Icon(Icons.Rounded.Share, contentDescription = null) },
                onClick = { expanded = false; onShare() },
                enabled = entry.isReadable,
                modifier = Modifier.testTag("share_entry_action"),
            )
            BrowserActionMenuItem(BrowserAction.DELETE,
                text = { LText("Į šiukšlinę") },
                leadingIcon = { Icon(Icons.Rounded.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                onClick = { expanded = false; onTrash() },
            )
        }
    }
}

@Composable
private fun EmptyPanel(title: String, description: String) {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(Icons.Rounded.Folder, contentDescription = null, modifier = Modifier.size(48.dp), tint = MaterialTheme.colorScheme.outline)
        Spacer(Modifier.height(10.dp))
        LText(title, style = MaterialTheme.typography.titleMedium)
        LText(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private enum class CreateItemType { FOLDER, FILE, ARCHIVE }

@Composable
internal fun CreateItemDialog(
    onDismiss: () -> Unit,
    onCreateFolder: (String) -> Unit,
    onCreateFile: (String) -> Unit,
    onCreateArchive: ((String, ArchiveFormat) -> Unit)? = null,
) {
    var name by remember { mutableStateOf("") }
    var itemType by remember { mutableStateOf(CreateItemType.FOLDER) }
    var archiveFormat by remember { mutableStateOf(ArchiveFormat.ZIP) }
    val title = when (itemType) {
        CreateItemType.FOLDER -> "Naujas aplankas"
        CreateItemType.FILE -> "Naujas failas"
        CreateItemType.ARCHIVE -> "Naujas archyvas"
    }
    val icon = when (itemType) {
        CreateItemType.FOLDER -> Icons.Rounded.CreateNewFolder
        CreateItemType.FILE -> Icons.Rounded.Description
        CreateItemType.ARCHIVE -> Icons.Rounded.Archive
    }
    AfModalDialog(
        title = title,
        icon = icon,
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("create_item_dialog"),
        actions = {
            TextButton(onClick = onDismiss) { LText("Atšaukti") }
            Button(
                onClick = {
                    when (itemType) {
                        CreateItemType.FOLDER -> onCreateFolder(name)
                        CreateItemType.FILE -> onCreateFile(name)
                        CreateItemType.ARCHIVE -> onCreateArchive?.invoke(name, archiveFormat)
                    }
                },
                enabled = name.isNotBlank(),
            ) { LText("Sukurti") }
        },
    ) {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChip(
                        selected = itemType == CreateItemType.FOLDER,
                        onClick = { itemType = CreateItemType.FOLDER },
                        label = { LText("Aplankas") },
                        modifier = Modifier.testTag("create_type_folder"),
                    )
                    FilterChip(
                        selected = itemType == CreateItemType.FILE,
                        onClick = { itemType = CreateItemType.FILE },
                        label = { LText("Failas") },
                        modifier = Modifier.testTag("create_type_file"),
                    )
                    if (onCreateArchive != null) {
                        FilterChip(
                            selected = itemType == CreateItemType.ARCHIVE,
                            onClick = { itemType = CreateItemType.ARCHIVE },
                            label = { LText("Archyvas") },
                            modifier = Modifier.testTag("create_type_archive"),
                        )
                    }
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { LText("Pavadinimas") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("create_item_name"),
                )
                if (itemType == CreateItemType.ARCHIVE) {
                    LText("Formatas", style = MaterialTheme.typography.labelLarge)
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        listOf(ArchiveFormat.ZIP, ArchiveFormat.SEVEN_Z, ArchiveFormat.TAR, ArchiveFormat.TAR_GZ).forEach { candidate ->
                            FilterChip(
                                selected = archiveFormat == candidate,
                                onClick = { archiveFormat = candidate },
                                label = { Text(candidate.name) },
                                modifier = Modifier.testTag("create_archive_format_${candidate.name}"),
                            )
                        }
                    }
                }
            }
    }
}

@Composable
private fun TextInputDialog(
    title: String,
    initial: String,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var value by remember(initial) { mutableStateOf(initial) }
    AfModalDialog(
        title = title,
        icon = Icons.Rounded.Edit,
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("text_input_dialog"),
        actions = {
            TextButton(onClick = onDismiss) { LText("Atšaukti") }
            Button(onClick = { onConfirm(value) }, enabled = value.isNotBlank()) { LText(confirmLabel) }
        },
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(18.dp)) {
            OutlinedTextField(
                value = value,
                onValueChange = { value = it },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun ArchiveDialog(
    initialName: String,
    sourcePaths: List<String>,
    loadSummary: suspend (Collection<String>) -> Result<FileSelectionSummary>,
    onDismiss: () -> Unit,
    onCreate: (String, ArchiveFormat, CharArray?, Int, Long?) -> Unit,
) {
    var name by remember(initialName) { mutableStateOf(initialName) }
    var format by remember { mutableStateOf(ArchiveFormat.ZIP) }
    var password by remember { mutableStateOf("") }
    var compressionLevel by remember { mutableIntStateOf(ArchiveCompressionRules.DEFAULT_LEVEL) }
    var maximumSizeMib by remember { mutableStateOf("") }
    val adjustableCompression = format == ArchiveFormat.ZIP || format == ArchiveFormat.TAR_GZ
    val maximumBytes = if (adjustableCompression) {
        runCatching { ArchiveTargetSizeRules.parseMib(maximumSizeMib) }.getOrNull()
    } else null
    val maximumSizeValid = !adjustableCompression || maximumSizeMib.isBlank() || maximumBytes != null
    val selectionSummary by produceState<FileSelectionSummary?>(initialValue = null, sourcePaths) {
        value = loadSummary(sourcePaths).getOrNull()
    }
    AfModalDialog(
        title = "Sukurti archyvą",
        icon = Icons.Rounded.Archive,
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("archive_dialog"),
        actions = {
            TextButton(onClick = onDismiss) { LText("Atšaukti") }
            Button(
                onClick = {
                    onCreate(
                        name,
                        format,
                        password.takeIf { format == ArchiveFormat.ZIP && it.isNotBlank() }?.toCharArray(),
                        compressionLevel,
                        maximumBytes,
                    )
                },
                enabled = name.isNotBlank() && maximumSizeValid,
            ) {
                LText("Kurti")
            }
        },
    ) {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { LText("Pavadinimas") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("archive_name"),
                )
                LText("Formatas", style = MaterialTheme.typography.labelLarge)
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf(ArchiveFormat.ZIP, ArchiveFormat.SEVEN_Z, ArchiveFormat.TAR, ArchiveFormat.TAR_GZ).forEach { candidate ->
                        FilterChip(
                            selected = format == candidate,
                            onClick = { format = candidate },
                            label = { Text(candidate.name) },
                            modifier = Modifier.testTag("archive_format_${candidate.name}"),
                        )
                    }
                }
                if (format == ArchiveFormat.ZIP) {
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { LText("Slaptažodis (nebūtinas, AES-256)") },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = passwordKeyboardOptions,
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                LText(
                    if (adjustableCompression && maximumBytes != null) "Bus naudojamas stipriausias suspaudimas"
                    else if (adjustableCompression) "Suspaudimo lygis: $compressionLevel iš 9"
                    else "Šiam formatui naudojamas numatytasis suspaudimas",
                    style = MaterialTheme.typography.labelLarge,
                )
                Slider(
                    value = compressionLevel.toFloat(),
                    onValueChange = { compressionLevel = it.roundToInt().coerceIn(0, 9) },
                    valueRange = 0f..9f,
                    steps = 8,
                    enabled = adjustableCompression && maximumBytes == null,
                    modifier = Modifier.fillMaxWidth().testTag("archive_compression_level"),
                )
                if (adjustableCompression) {
                    OutlinedTextField(
                        value = maximumSizeMib,
                        onValueChange = { value -> maximumSizeMib = value.filter(Char::isDigit).take(4) },
                        label = { LText("Didžiausias archyvo dydis MiB (nebūtinas)") },
                        supportingText = {
                            if (!maximumSizeValid) LText("Įveskite skaičių nuo 1 iki 8192")
                            else LText("Jei ribos pasiekti nepavyks, archyvas nebus paliktas")
                        },
                        isError = !maximumSizeValid,
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("archive_maximum_size_mib"),
                    )
                }
                selectionSummary?.let { summary ->
                    LText(
                        "Šaltinio dydis: ${FileSystemRules.humanBytes(summary.totalBytes)} · failų: ${summary.fileCount}",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    if (!summary.complete) {
                        LText("Dydis dalinis, nes pasiekta saugaus skenavimo riba", style = MaterialTheme.typography.bodySmall)
                    }
                }
                LText(
                    "Galutinis archyvo dydis priklauso nuo duomenų ir bus žinomas baigus kurti.",
                    style = MaterialTheme.typography.bodySmall,
                )
                LText("Pasirinkta: ${format.name}", style = MaterialTheme.typography.bodySmall)
            }
    }
}

@Composable
internal fun TransferOptionsDialog(
    moving: Boolean,
    initialOptions: TransferOptions,
    settingsOnly: Boolean = false,
    allowSkipConfirmation: Boolean = true,
    onDismiss: () -> Unit,
    onConfirm: (TransferOptions) -> Boolean,
) {
    var policy by androidx.compose.runtime.saveable.rememberSaveable(moving) { mutableStateOf(initialOptions.conflictPolicy) }
    var verifySha256 by androidx.compose.runtime.saveable.rememberSaveable(moving) { mutableStateOf(initialOptions.verification == TransferVerification.SHA256) }
    var skipErrors by androidx.compose.runtime.saveable.rememberSaveable(moving) { mutableStateOf(initialOptions.failurePolicy == TransferFailurePolicy.SKIP_AND_CONTINUE) }
    var askBeforeTransfer by androidx.compose.runtime.saveable.rememberSaveable(moving) { mutableStateOf(initialOptions.askBeforeTransfer) }
    var saveFailed by androidx.compose.runtime.saveable.rememberSaveable(moving) { mutableStateOf(false) }
    val draft = TransferOptions(
        policy,
        if (verifySha256) TransferVerification.SHA256 else TransferVerification.SIZE,
        if (!moving && skipErrors) TransferFailurePolicy.SKIP_AND_CONTINUE else TransferFailurePolicy.STOP,
        askBeforeTransfer,
    ).normalized(moving)
    val choices = listOf(
        ConflictPolicy.KEEP_BOTH to "Palikti abu",
        ConflictPolicy.REPLACE to "Pakeisti esamą",
        ConflictPolicy.SKIP to "Praleisti sutampančius",
        ConflictPolicy.MERGE to "Sujungti aplankus",
    )
    AfModalDialog(
        title = if (moving) "Patikimai perkelti" else "Patikimai kopijuoti",
        icon = if (moving) Icons.Rounded.ContentCut else Icons.Rounded.ContentCopy,
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("transfer_options_dialog"),
        actions = {
            if (saveFailed) {
                LText("Nustatymų įrašyti nepavyko", color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.fillMaxWidth().testTag("transfer_options_error"))
            }
            TextButton(onClick = onDismiss) { LText("Atšaukti") }
            Button(
                onClick = {
                    saveFailed = !onConfirm(draft)
                },
                modifier = Modifier.testTag("transfer_options_confirm"),
            ) { LText(if (settingsOnly) "Išsaugoti" else "Išsaugoti planą ir pradėti") }
        },
    ) {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                LText("Planas bus išsaugotas prieš vykdymą. Ši taisyklė bus taikoma visiems sutampantiems vardams.")
                choices.forEach { (candidate, label) ->
                    Row(
                        modifier = Modifier.fillMaxWidth().combinedClickable(onClick = { policy = candidate }, onLongClick = {}),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = policy == candidate, onClick = { policy = candidate })
                        LText(label)
                    }
                }
                HorizontalDivider()
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        LText("Patikrinti SHA-256", fontWeight = FontWeight.SemiBold)
                        LText(
                            if (moving) "Rekomenduojama: šaltinis šalinamas tik patvirtinus kopiją" else "Lėčiau, bet patvirtina failo turinį",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    Switch(checked = verifySha256, onCheckedChange = { verifySha256 = it }, modifier = Modifier.testTag("transfer_options_sha256"))
                }
                if (!moving) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            LText("Praleisti klaidingą failą ir tęsti", fontWeight = FontWeight.SemiBold)
                            LText("Iki 100 klaidų bus palikta galutinėje ataskaitoje", style = MaterialTheme.typography.bodySmall)
                        }
                        Switch(checked = skipErrors, onCheckedChange = { skipErrors = it }, modifier = Modifier.testTag("transfer_options_skip_errors"))
                    }
                } else {
                    LText("Perkėlimas klaidos atveju visada sustoja; nepatikrintas šaltinis nešalinamas.", style = MaterialTheme.typography.bodySmall)
                }
                if (allowSkipConfirmation) {
                    HorizontalDivider()
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        LText("Klausti", modifier = Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                        Switch(
                            checked = draft.askBeforeTransfer,
                            onCheckedChange = { askBeforeTransfer = it },
                            enabled = draft.canSkipConfirmation,
                            modifier = Modifier.testTag("transfer_options_ask"),
                        )
                    }
                }
            }
    }
}

internal fun sortLabel(mode: SortMode): String = when (mode) {
    SortMode.NAME -> "Pagal pavadinimą"
    SortMode.SIZE -> "Pagal dydį"
    SortMode.MODIFIED -> "Pagal datą"
    SortMode.TYPE -> "Pagal tipą"
}

private fun entryMeta(entry: FileEntry, dateFormat: DateFormat, showDirectorySize: Boolean = false): String {
    if (!entry.metadataComplete) return if (entry.isDirectory) "Aplankas · kraunami duomenys…" else "Kraunami duomenys…"
    val date = entry.modifiedAtMillis.takeIf { it > 0 }?.let { dateFormat.format(Date(it)) }
    val size = when {
        entry.isDirectory && showDirectorySize -> "Aplankas · ${FileSystemRules.humanBytes(entry.sizeBytes)}"
        entry.isDirectory -> "Aplankas"
        else -> FileSystemRules.humanBytes(entry.sizeBytes)
    }
    return listOfNotNull(size, date).joinToString(" · ")
}
