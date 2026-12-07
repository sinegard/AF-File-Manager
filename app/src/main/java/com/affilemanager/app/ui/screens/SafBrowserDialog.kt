package com.affilemanager.app.ui.screens

import com.affilemanager.app.ui.components.BrowserAction
import com.affilemanager.app.ui.components.BrowserActionIconButton
import com.affilemanager.app.ui.components.BrowserActionMenuItem

import com.affilemanager.app.ui.localization.LText
import com.affilemanager.app.ui.localization.uiText
import com.affilemanager.app.ui.localization.rememberLocalizedDateTimeFormat

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import com.affilemanager.app.ui.theme.AfButton as Button
import com.affilemanager.app.ui.theme.AfCard as Card
import androidx.compose.material3.CircularProgressIndicator
import com.affilemanager.app.ui.theme.AfDropdownMenu as DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import com.affilemanager.app.ui.theme.AfSurface as Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.affilemanager.app.ui.theme.AfDialog
import com.affilemanager.app.core.FileSystemRules
import com.affilemanager.app.data.SafEntry
import com.affilemanager.app.data.DirectoryDisplaySettings
import com.affilemanager.app.data.DirectoryGridStyle
import com.affilemanager.app.data.DirectoryLayoutMode
import com.affilemanager.app.model.SortDirection
import com.affilemanager.app.model.SortMode
import com.affilemanager.app.ui.MainViewModel
import com.affilemanager.app.ui.SafBrowserUiState
import com.affilemanager.app.ui.components.DirectoryBrowserLayout
import com.affilemanager.app.ui.components.DirectoryBrowserToolbar
import com.affilemanager.app.ui.components.DirectoryGridItemContent
import com.affilemanager.app.ui.components.DirectoryDisplayMenuItems
import com.affilemanager.app.ui.components.DirectoryEntryFilter
import com.affilemanager.app.ui.components.DirectoryEntryFilterDialog
import com.affilemanager.app.ui.components.DirectoryEntryFilterRules
import com.affilemanager.app.ui.components.DirectoryDisplaySettingsDialog
import com.affilemanager.app.ui.components.SafFileVisual
import com.affilemanager.app.ui.components.DirectoryQuickSearchField
import com.affilemanager.app.ui.components.DirectorySearchButton
import com.affilemanager.app.ui.components.AfPullToRefresh
import com.affilemanager.app.ui.components.AfModalDialog
import com.affilemanager.app.ui.components.LazyListFastScroller
import com.affilemanager.app.ui.components.LazyGridFastScroller
import com.affilemanager.app.ui.components.DeleteConfirmationDialog
import com.affilemanager.app.ui.components.SelectionHeader
import com.affilemanager.app.ui.components.SelectionActionDock
import com.affilemanager.app.ui.components.longPressDragSelect
import java.text.DateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun SafBrowserDialog(
    state: SafBrowserUiState,
    selectedLocalPath: String?,
    viewModel: MainViewModel,
    onDismiss: () -> Unit,
) {
    val clipboard by viewModel.afClipboard.collectAsStateWithLifecycle()
    val transferPreferences by viewModel.transferPreferences.collectAsStateWithLifecycle()
    var pasteOptions by remember { mutableStateOf(false) }
    var create by remember { mutableStateOf(false) }
    var rename by remember { mutableStateOf<SafEntry?>(null) }
    var delete by remember { mutableStateOf<SafEntry?>(null) }
    var info by remember { mutableStateOf<SafEntry?>(null) }
    var menu by remember(state.currentUri) { mutableStateOf(false) }
    var showDisplaySettings by remember(state.currentUri) { mutableStateOf(false) }
    var searchVisible by remember(state.location?.uri) { mutableStateOf(false) }
    var searchQuery by remember(state.location?.uri) { mutableStateOf("") }
    var entryFilters by remember(state.currentUri) { mutableStateOf<Set<DirectoryEntryFilter>>(emptySet()) }
    var showEntryFilter by remember(state.currentUri) { mutableStateOf(false) }
    val listState = androidx.compose.runtime.key(state.currentUri) { rememberLazyListState() }
    val gridState = androidx.compose.runtime.key(state.currentUri) { rememberLazyGridState() }
    LaunchedEffect(state.currentUri) {
        searchVisible = false
        searchQuery = ""
    }
    var displayedEntries by remember(state.currentUri) { mutableStateOf<List<SafEntry>>(emptyList()) }
    var transforming by remember(state.currentUri) { mutableStateOf(false) }
    LaunchedEffect(state.entries, searchQuery, entryFilters, state.sortMode, state.sortDirection) {
        val entries = state.entries
        val query = searchQuery.trim()
        transforming = true
        displayedEntries = withContext(Dispatchers.Default) {
            val ordered = orderSafEntries(entries, state.sortMode, state.sortDirection)
            ordered.filter { entry ->
                (query.isEmpty() || entry.name.contains(query, ignoreCase = true)) &&
                    DirectoryEntryFilterRules.matches(entry.kind, entryFilters)
            }
        }
        transforming = false
    }

    val navigateBack: () -> Unit = { if (!viewModel.navigateSafBack()) onDismiss() }
    AfDialog(onDismissRequest = navigateBack, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        com.affilemanager.app.ui.theme.AppearancePage(modifier = Modifier.fillMaxSize()) {
            DirectoryBrowserLayout(Modifier.fillMaxSize().padding(WindowInsets.safeDrawing.asPaddingValues()), bars = {
                DirectoryBrowserToolbar(
                    title = state.title,
                    path = safLocationLabel(state),
                    backEnabled = true,
                    forwardEnabled = false,
                    upEnabled = state.backStack.isNotEmpty(),
                    searchActive = searchVisible,
                    grid = state.grid,
                    testTagPrefix = "saf",
                    addressPath = state.currentUri.orEmpty(),
                    onOpenPath = viewModel::openSafAddress,
                    onBack = navigateBack,
                    onForward = {},
                    onUp = { viewModel.navigateSafBack() },
                    onToggleSearch = {
                        searchVisible = !searchVisible
                        if (!searchVisible) searchQuery = ""
                    },
                    onToggleLayout = viewModel::toggleSafLayout,
                    onOpenSettings = { showDisplaySettings = true },
                ) {
                    Box {
                        com.affilemanager.app.ui.components.DirectoryActionsButton(onClick = { menu = true })
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            if (clipboard != null) {
                                BrowserActionMenuItem(BrowserAction.COPY,
                                    text = { LText("Įklijuoti") },
                                    leadingIcon = { Icon(Icons.Rounded.ContentPaste, contentDescription = null) },
                                    modifier = Modifier.testTag("saf_paste"),
                                    onClick = { menu = false; if (!viewModel.pasteIntoSafUsingSavedOptions()) pasteOptions = true },
                                )
                                HorizontalDivider()
                            } else if (selectedLocalPath != null) {
                                DropdownMenuItem(
                                    text = { LText("Kopijuoti pasirinktą vietinį elementą čia") },
                                    leadingIcon = { Icon(Icons.Rounded.FileUpload, contentDescription = null) },
                                    onClick = { menu = false; viewModel.copyLocalToSaf(selectedLocalPath) },
                                )
                                HorizontalDivider()
                            }
                            DirectoryDisplayMenuItems(
                                grid = state.grid,
                                includeHidden = false,
                                hiddenFilesAvailable = false,
                                showThumbnails = state.showThumbnails,
                                thumbnailsAvailable = true,
                                sortMode = state.sortMode,
                                sortDirection = state.sortDirection,
                                displaySettingsTestTag = "saf_display_settings",
                                onToggleHidden = {},
                                onToggleLayout = viewModel::toggleSafLayout,
                                onToggleThumbnails = viewModel::toggleSafThumbnails,
                                onOpenSettings = { showDisplaySettings = true },
                                onSort = { mode -> viewModel.setSafSort(mode, state.sortDirection) },
                                onDismissMenu = { menu = false },
                                filterActive = entryFilters.isNotEmpty(),
                                onOpenFilter = { showEntryFilter = true },
                            )
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = { LText("Atnaujinti") },
                                leadingIcon = { Icon(Icons.Rounded.Refresh, contentDescription = null) },
                                enabled = !state.loading,
                                onClick = { menu = false; viewModel.refreshSafBrowser() },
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
                    )
                }
                HorizontalDivider()
                if (state.selectedUris.isNotEmpty()) SelectionHeader(
                    count = state.selectedUris.size,
                    allSelected = displayedEntries.isNotEmpty() && displayedEntries.all { it.uri in state.selectedUris },
                    onClose = viewModel::clearSafSelection,
                    onToggleSelectAll = { viewModel.toggleAllSafSelection(displayedEntries.map(SafEntry::uri)) },
                    modifier = Modifier.testTag("saf_selection_header"),
                )
            }) {
                state.error?.let { error ->
                    Card(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
                        LText(error, modifier = Modifier.padding(14.dp), color = MaterialTheme.colorScheme.error)
                    }
                }
                AfPullToRefresh(
                    isRefreshing = state.loading,
                    onRefresh = viewModel::refreshSafBrowser,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    testTag = "pull_to_refresh_saf",
                ) {
                    if (state.loading && state.entries.isEmpty()) {
                        CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                    } else if (transforming && displayedEntries.isEmpty()) {
                        CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                    } else if (state.entries.isEmpty() && state.error == null) {
                        Column(modifier = Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Rounded.Folder, contentDescription = null, modifier = Modifier.size(56.dp))
                            LText("Aplankas tuščias", style = MaterialTheme.typography.titleMedium)
                        }
                    } else if (displayedEntries.isEmpty()) {
                        Column(modifier = Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Rounded.Folder, contentDescription = null, modifier = Modifier.size(56.dp))
                            LText("Atitikmenų nerasta", style = MaterialTheme.typography.titleMedium)
                            LText("Pabandykite kitą pavadinimą", style = MaterialTheme.typography.bodySmall)
                        }
                    } else if (state.grid) {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(com.affilemanager.app.ui.components.directoryGridColumns(state.gridColumns, state.gridColumnsLandscape)),
                            state = gridState,
                            modifier = Modifier.fillMaxSize().longPressDragSelect(
                                state = gridState, itemCount = displayedEntries.size,
                                isSelected = { index -> displayedEntries.getOrNull(index)?.uri in state.selectedUris },
                                onSelectionChange = { indices, selected -> viewModel.setSafSelection(indices.mapNotNull { displayedEntries.getOrNull(it)?.uri }, selected) },
                            ),
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(10.dp, 8.dp, 10.dp, 92.dp),
                            horizontalArrangement = Arrangement.spacedBy((8f * state.spacingScalePercent / 100f).dp),
                            verticalArrangement = Arrangement.spacedBy((8f * state.spacingScalePercent / 100f).dp),
                        ) {
                            gridItems(displayedEntries, key = SafEntry::uri) { entry ->
                                SafEntryGridItem(
                                    entry = entry,
                                    showThumbnails = state.showThumbnails,
                                    iconScalePercent = state.iconScalePercent,
                                    gridStyle = state.gridStyle,
                                    selected = entry.uri in state.selectedUris,
                                    selectionActive = state.selectedUris.isNotEmpty(),
                                    onSelect = { viewModel.toggleSafSelection(entry.uri) },
                                    onOpen = { if (state.selectedUris.isNotEmpty()) viewModel.toggleSafSelection(entry.uri) else viewModel.openSafEntry(entry) },
                                    onCopy = { viewModel.copySafEntries(listOf(entry)) },
                                    onMove = { viewModel.copySafEntries(listOf(entry), move = true) },
                                    onCopyMore = if (clipboard != null) ({ viewModel.copySafEntries(listOf(entry), append = true) }) else null,
                                    onRename = { rename = entry },
                                    onInfo = { info = entry },
                                    onDelete = { delete = entry },
                                    onDownload = { viewModel.copySafToLocal(entry) },
                                )
                            }
                        }
                    } else {
                        LazyColumn(state = listState, modifier = Modifier.fillMaxSize().longPressDragSelect(
                            state = listState, itemCount = displayedEntries.size,
                            isSelected = { index -> displayedEntries.getOrNull(index)?.uri in state.selectedUris },
                            onSelectionChange = { indices, selected -> viewModel.setSafSelection(indices.mapNotNull { displayedEntries.getOrNull(it)?.uri }, selected) },
                        ), contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 92.dp)) {
                            items(displayedEntries, key = SafEntry::uri) { entry ->
                                SafEntryRow(
                                    entry = entry,
                                    showThumbnails = state.showThumbnails,
                                    iconScalePercent = state.iconScalePercent,
                                    spacingScalePercent = state.spacingScalePercent,
                                    selected = entry.uri in state.selectedUris,
                                    selectionActive = state.selectedUris.isNotEmpty(),
                                    onSelect = { viewModel.toggleSafSelection(entry.uri) },
                                    onOpen = { if (state.selectedUris.isNotEmpty()) viewModel.toggleSafSelection(entry.uri) else viewModel.openSafEntry(entry) },
                                    onCopy = { viewModel.copySafEntries(listOf(entry)) },
                                    onMove = { viewModel.copySafEntries(listOf(entry), move = true) },
                                    onCopyMore = if (clipboard != null) ({ viewModel.copySafEntries(listOf(entry), append = true) }) else null,
                                    onRename = { rename = entry },
                                    onInfo = { info = entry },
                                    onDelete = { delete = entry },
                                    onDownload = { viewModel.copySafToLocal(entry) },
                                )
                            }
                        }
                    }
                    if (displayedEntries.isNotEmpty()) {
                        if (state.grid) LazyGridFastScroller(gridState) else LazyListFastScroller(listState)
                    }
                    if (state.selectedUris.isNotEmpty()) SelectionActionDock(modifier = Modifier.align(Alignment.BottomCenter).padding(12.dp)) {
                        BrowserActionIconButton(BrowserAction.COPY, onClick = { viewModel.copySafSelection() }) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = uiText("Kopijuoti"))
                        }
                        BrowserActionIconButton(BrowserAction.MOVE, onClick = { viewModel.copySafSelection(move = true) }) {
                            Icon(Icons.Rounded.ContentCut, contentDescription = uiText("Perkelti"))
                        }
                        if (clipboard != null) BrowserActionIconButton(BrowserAction.COPY, onClick = { viewModel.copySafSelection(append = true) }) {
                            Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, contentDescription = uiText("Kopijuoti daugiau"))
                        }
                    } else FloatingActionButton(onClick = { create = true }, modifier = Modifier.align(Alignment.BottomEnd).padding(18.dp)) {
                        Icon(Icons.Rounded.Add, contentDescription = uiText("Sukurti"))
                    }
                }
            }
        }
    }

    if (create) {
        SafCreateDialog(
            onDismiss = { create = false },
            onFolder = { name -> viewModel.createSafDirectory(name); create = false },
            onFile = { name -> viewModel.createSafFile(name); create = false },
        )
    }
    if (pasteOptions && clipboard != null) {
        val moving = clipboard?.moveAfterVerifiedCopies == true
        TransferOptionsDialog(moving = moving, initialOptions = transferPreferences.optionsFor(moving),
            onDismiss = { pasteOptions = false }, onConfirm = { options ->
                val saved = viewModel.saveTransferOptions(moving, options)
                if (saved) { viewModel.pasteIntoSaf(options); pasteOptions = false }
                saved
            })
    }
    rename?.let { entry ->
        SafNameDialog(
            title = "Pervadinti",
            initial = entry.name,
            confirm = "Pervadinti",
            onDismiss = { rename = null },
            onConfirm = { name -> viewModel.renameSafEntry(entry, name); rename = null },
        )
    }
    info?.let { entry ->
        SafInfoDialog(entry = entry, onDismiss = { info = null })
    }
    delete?.let { entry ->
        DeleteConfirmationDialog(
            names = listOf(entry.name), permanent = true,
            onDismiss = { delete = null },
            onConfirm = { viewModel.deleteSafEntry(entry); delete = null },
            loadSummary = { viewModel.loadSafSelectionInfo(listOf(entry.uri)) },
            confirmLabel = "Ištrinti",
            explanation = "Elementas bus trinamas per Android dokumentų teikėją ir nepateks į AF File Manager šiukšlinę.",
        )
    }
    if (showDisplaySettings) {
        DirectoryDisplaySettingsDialog(
            initialSettings = DirectoryDisplaySettings(
                layoutMode = if (state.grid) DirectoryLayoutMode.GRID else DirectoryLayoutMode.LIST,
                iconScalePercent = state.iconScalePercent,
                spacingScalePercent = state.spacingScalePercent,
                gridColumns = state.gridColumns,
                gridColumnsLandscape = state.gridColumnsLandscape,
                gridStyle = state.gridStyle,
                showThumbnails = state.showThumbnails,
            ),
            thumbnailsAvailable = true,
            initialSortMode = state.sortMode,
            initialSortDirection = state.sortDirection,
            onDismiss = { showDisplaySettings = false },
            onApply = {
                viewModel.setSafDisplaySettings(it)
                showDisplaySettings = false
            },
            onApplySort = viewModel::setSafSort,
            onApplyToAll = { settings, mode, direction ->
                viewModel.applyDirectoryDisplaySettingsToAll(settings, mode, direction)
                showDisplaySettings = false
            },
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
private fun SafEntryRow(
    entry: SafEntry,
    showThumbnails: Boolean,
    iconScalePercent: Int,
    spacingScalePercent: Int,
    selected: Boolean,
    selectionActive: Boolean,
    onSelect: () -> Unit,
    onCopy: () -> Unit,
    onMove: () -> Unit,
    onCopyMore: (() -> Unit)?,
    onOpen: () -> Unit,
    onRename: () -> Unit,
    onInfo: () -> Unit,
    onDelete: () -> Unit,
    onDownload: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    val iconSize = (42f * iconScalePercent / 100f).dp
    val verticalPadding = (4f * spacingScalePercent / 100f).dp
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = verticalPadding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Card(modifier = Modifier.weight(1f).testTag("saf_entry_${entry.name}")
            .then(if (selected) Modifier.border(1.5.dp, MaterialTheme.colorScheme.primary, androidx.compose.foundation.shape.RoundedCornerShape(12.dp)) else Modifier)
            .semantics { onLongClick { onSelect(); true } }.clickable(onClick = onOpen),
            colors = androidx.compose.material3.CardDefaults.cardColors(containerColor = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer)) {
            Row(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                SafFileVisual(
                    entry = entry,
                    targetWidth = iconSize,
                    targetHeight = iconSize,
                    showThumbnails = showThumbnails,
                    modifier = Modifier.size(iconSize),
                )
                Column(modifier = Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text(entry.name, fontWeight = if (entry.directory) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (!entry.directory) Text(FileSystemRules.humanBytes(entry.sizeBytes), style = MaterialTheme.typography.labelSmall)
                }
            }
        }
        if (!selectionActive) Box {
            IconButton(onClick = { menu = true }, modifier = Modifier.testTag("saf_actions_${entry.name}")) { Icon(Icons.Rounded.MoreVert, contentDescription = uiText("Failo veiksmai: ${entry.name}")) }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                SafEntryMenuItems(
                    entry = entry,
                    dismiss = { menu = false },
                    onOpen = onOpen,
                    onRename = onRename,
                    onInfo = onInfo,
                    onDelete = onDelete,
                    onDownload = onDownload,
                    onSelect = onSelect, onCopy = onCopy, onMove = onMove, onCopyMore = onCopyMore,
                )
            }
        }
    }
}

@Composable
private fun SafEntryGridItem(
    entry: SafEntry,
    showThumbnails: Boolean,
    iconScalePercent: Int,
    gridStyle: DirectoryGridStyle,
    selected: Boolean,
    selectionActive: Boolean,
    onSelect: () -> Unit,
    onCopy: () -> Unit,
    onMove: () -> Unit,
    onCopyMore: (() -> Unit)?,
    onOpen: () -> Unit,
    onRename: () -> Unit,
    onInfo: () -> Unit,
    onDelete: () -> Unit,
    onDownload: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    val iconSize = (72f * iconScalePercent / 100f).dp
    Card(
        modifier = Modifier.fillMaxWidth().testTag("saf_entry_${entry.name}")
            .then(if (selected) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, androidx.compose.foundation.shape.RoundedCornerShape(12.dp)) else Modifier)
            .semantics { onLongClick { onSelect(); true } }.clickable(onClick = onOpen),
        shape = if (gridStyle == DirectoryGridStyle.CLASSIC) androidx.compose.foundation.shape.RoundedCornerShape(4.dp) else androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
        colors = androidx.compose.material3.CardDefaults.cardColors(
            containerColor = if (selected) MaterialTheme.colorScheme.primaryContainer else if (gridStyle == DirectoryGridStyle.CLASSIC) MaterialTheme.colorScheme.surface.copy(alpha = 0f) else MaterialTheme.colorScheme.surfaceContainer,
        ),
    ) {
        DirectoryGridItemContent(
            title = entry.name,
            metadata = if (entry.directory) null else FileSystemRules.humanBytes(entry.sizeBytes),
            visualHeight = iconSize,
            innerPadding = 8.dp,
            visual = {
                SafFileVisual(
                    entry = entry,
                    targetWidth = iconSize,
                    targetHeight = iconSize,
                    showThumbnails = showThumbnails,
                    modifier = Modifier.fillMaxSize(),
                )
            },
            actions = {
                if (!selectionActive) {
                IconButton(onClick = { menu = true }, modifier = Modifier.align(Alignment.TopEnd).testTag("saf_actions_${entry.name}")) {
                    Icon(Icons.Rounded.MoreVert, contentDescription = uiText("Failo veiksmai: ${entry.name}"))
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    SafEntryMenuItems(
                        entry = entry,
                        dismiss = { menu = false },
                        onOpen = onOpen,
                        onRename = onRename,
                        onInfo = onInfo,
                        onDelete = onDelete,
                        onDownload = onDownload,
                        onSelect = onSelect, onCopy = onCopy, onMove = onMove, onCopyMore = onCopyMore,
                    )
                }
                }
            },
        )
    }
}

@Composable
private fun SafEntryMenuItems(
    entry: SafEntry,
    dismiss: () -> Unit,
    onOpen: () -> Unit,
    onRename: () -> Unit,
    onInfo: () -> Unit,
    onDelete: () -> Unit,
    onDownload: () -> Unit,
    onSelect: () -> Unit,
    onCopy: () -> Unit,
    onMove: () -> Unit,
    onCopyMore: (() -> Unit)?,
) {
    com.affilemanager.app.ui.components.CopyPathAction(listOf(entry.uri), menu = true, onCopied = dismiss)
    DropdownMenuItem(text = { LText("Pasirinkti") }, onClick = { dismiss(); onSelect() })
    BrowserActionMenuItem(BrowserAction.COPY, text = { LText("Kopijuoti") },
        leadingIcon = { Icon(Icons.Rounded.ContentCopy, contentDescription = null) }, onClick = { dismiss(); onCopy() })
    BrowserActionMenuItem(BrowserAction.MOVE, text = { LText("Perkelti") }, enabled = entry.canWrite,
        leadingIcon = { Icon(Icons.Rounded.ContentCut, contentDescription = null) }, onClick = { dismiss(); onMove() })
    onCopyMore?.let { more -> BrowserActionMenuItem(BrowserAction.COPY, text = { LText("Kopijuoti daugiau") },
        leadingIcon = { Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, contentDescription = null) }, onClick = { dismiss(); more() }) }
    DropdownMenuItem(
        text = { LText(if (entry.directory) "Atidaryti aplanką" else "Peržiūrėti čia") },
        leadingIcon = { Icon(if (entry.directory) Icons.Rounded.Folder else Icons.Rounded.Visibility, contentDescription = null) },
        onClick = { dismiss(); onOpen() },
    )
    BrowserActionMenuItem(BrowserAction.COPY,
        text = { LText("Kopijuoti į aktyvų langą") },
        leadingIcon = { Icon(Icons.Rounded.FileDownload, contentDescription = null) },
        onClick = { dismiss(); onDownload() },
    )
    HorizontalDivider()
    BrowserActionMenuItem(BrowserAction.RENAME,
        text = { LText("Pervadinti") },
        leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
        enabled = entry.canWrite,
        onClick = { dismiss(); onRename() },
    )
    BrowserActionMenuItem(BrowserAction.INFO,
        text = { LText("Informacija") },
        leadingIcon = { Icon(Icons.Rounded.Info, contentDescription = null) },
        onClick = { dismiss(); onInfo() },
    )
    BrowserActionMenuItem(BrowserAction.DELETE,
        text = { LText("Ištrinti") },
        leadingIcon = { Icon(Icons.Rounded.Delete, contentDescription = null) },
        enabled = entry.canWrite,
        onClick = { dismiss(); onDelete() },
    )
}

private fun safLocationLabel(state: SafBrowserUiState): String = buildString {
    append(state.location?.title ?: state.title)
    state.backStack.drop(1).forEach { (_, title) -> append(" / ").append(title) }
    if (state.backStack.isNotEmpty()) append(" / ").append(state.title)
}

private fun orderSafEntries(
    entries: List<SafEntry>,
    mode: SortMode,
    direction: SortDirection,
): List<SafEntry> {
    val ascending = when (mode) {
        SortMode.NAME -> compareBy<SafEntry> { it.name.lowercase(Locale.ROOT) }
        SortMode.SIZE -> compareBy<SafEntry> { it.sizeBytes }.thenBy { it.name.lowercase(Locale.ROOT) }
        SortMode.MODIFIED -> compareBy<SafEntry> { it.modifiedAtMillis }.thenBy { it.name.lowercase(Locale.ROOT) }
        SortMode.TYPE -> compareBy<SafEntry> { it.kind }.thenBy { it.name.lowercase(Locale.ROOT) }
    }
    val comparator = if (direction == SortDirection.ASCENDING) ascending else ascending.reversed()
    val (directories, files) = entries.partition(SafEntry::directory)
    return directories.sortedWith(comparator) + files.sortedWith(comparator)
}

@Composable
internal fun SafInfoDialog(entry: SafEntry, onDismiss: () -> Unit) {
    val dateFormat = rememberLocalizedDateTimeFormat(DateFormat.MEDIUM, DateFormat.SHORT)
    AfModalDialog(
        onDismissRequest = onDismiss,
        icon = Icons.Rounded.Info,
        title = entry.name,
        translateTitle = false,
        showFooter = false,
        modifier = Modifier.testTag("saf_info_dialog"),
        actions = {},
    ) {
        Column(modifier = Modifier.verticalScroll(rememberScrollState()).padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            LText(if (entry.directory) "Aplankas" else entry.mimeType ?: "Failas")
            if (!entry.directory) SafInfoLine("Dydis", FileSystemRules.humanBytes(entry.sizeBytes))
            entry.modifiedAtMillis.takeIf { it > 0L }?.let { SafInfoLine("Pakeista", dateFormat.format(Date(it))) }
            Text(entry.uri, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun SafInfoLine(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        LText(label, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
        Text(value, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
internal fun SafCreateDialog(onDismiss: () -> Unit, onFolder: (String) -> Unit, onFile: (String) -> Unit) {
    var name by remember { mutableStateOf("") }
    AfModalDialog(
        onDismissRequest = onDismiss,
        icon = Icons.Rounded.CreateNewFolder,
        title = "Sukurti",
        modifier = Modifier.testTag("saf_create_dialog"),
        actions = {
            TextButton(onClick = onDismiss) { LText("Atšaukti") }
            OutlinedButton(onClick = { onFile(name) }, enabled = name.isNotBlank()) { LText("Failą") }
            Button(onClick = { onFolder(name) }, enabled = name.isNotBlank()) { LText("Aplanką") }
        },
    ) {
        OutlinedTextField(
            value = name, onValueChange = { name = it }, label = { LText("Pavadinimas") }, singleLine = true,
            modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(18.dp),
        )
    }
}

@Composable
internal fun SafNameDialog(
    title: String,
    initial: String,
    confirm: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var name by remember(initial) { mutableStateOf(initial) }
    AfModalDialog(
        onDismissRequest = onDismiss,
        title = title,
        icon = Icons.Rounded.Edit,
        modifier = Modifier.testTag("saf_name_dialog"),
        actions = {
            TextButton(onClick = onDismiss) { LText("Atšaukti") }
            Button(onClick = { onConfirm(name) }, enabled = name.isNotBlank()) { LText(confirm) }
        },
    ) {
        OutlinedTextField(
            value = name, onValueChange = { name = it }, label = { LText("Pavadinimas") }, singleLine = true,
            modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(18.dp),
        )
    }
}
