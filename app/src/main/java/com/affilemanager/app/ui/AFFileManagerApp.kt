package com.affilemanager.app.ui

import androidx.core.net.toUri
import android.content.Intent
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.fragment.app.FragmentActivity
import androidx.core.content.ContextCompat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.BackHandler
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Analytics
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import com.affilemanager.app.ui.theme.AfAlertDialog as AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import com.affilemanager.app.ui.theme.AfButton as Button
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import com.affilemanager.app.data.OptionalFeature
import com.affilemanager.app.transfer.LanTransferController
import com.affilemanager.app.transfer.LanTransferStatus
import com.affilemanager.app.transfer.NearbyTransferController
import com.affilemanager.app.transfer.NearbyTransferStatus
import com.affilemanager.app.ui.components.LocalFeatureVisibility
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.window.DialogProperties
import com.affilemanager.app.ui.theme.AfDialog
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import com.affilemanager.app.operations.OperationStatus
import com.affilemanager.app.ui.components.OperationProgressDialog
import com.affilemanager.app.ui.components.OperationResultDialog
import com.affilemanager.app.ui.components.ArchiveUnlockDialog
import com.affilemanager.app.IncomingViewRequest
import com.affilemanager.app.IncomingShareRequest
import com.affilemanager.app.ui.preview.FilePreviewDialog
import com.affilemanager.app.ui.components.BatchRenameDialog
import com.affilemanager.app.ui.components.BackgroundPlaybackBar
import com.affilemanager.app.ui.localization.LText
import com.affilemanager.app.ui.localization.UiTranslator
import com.affilemanager.app.ui.screens.AnalyzeScreen
import com.affilemanager.app.ui.screens.AdvancedStorageBrowserDialog
import com.affilemanager.app.ui.screens.AfWorkflowDialog
import com.affilemanager.app.ui.screens.ConnectionsScreen
import com.affilemanager.app.ui.screens.FilesScreen
import com.affilemanager.app.ui.screens.ToolsScreen
import com.affilemanager.app.ui.screens.SharingScreen
import com.affilemanager.app.ui.screens.TrashBrowserDialog
import com.affilemanager.app.ui.screens.SafBrowserDialog
import com.affilemanager.app.ui.terminal.TerminalOverlay
import com.affilemanager.app.update.AppUpdateState
import java.io.File

private data class SectionDestination(
    val section: AppSection,
    val label: String,
    val icon: ImageVector,
)

private val destinations = listOf(
    SectionDestination(AppSection.FILES, "Failai", Icons.Rounded.Folder),
    SectionDestination(AppSection.ANALYZE, "Analizė", Icons.Rounded.Analytics),
    SectionDestination(AppSection.CONNECTIONS, "Ryšiai", Icons.Rounded.Storage),
    SectionDestination(AppSection.SHARE, "Bendrinti", Icons.Rounded.Share),
    SectionDestination(AppSection.TOOLS, "Daugiau", Icons.Rounded.MoreHoriz),
)

@Composable
fun AFFileManagerApp(
    viewModel: MainViewModel = viewModel(),
    incomingViewRequest: IncomingViewRequest? = null,
    onIncomingViewRequestConsumed: () -> Unit = {},
    incomingShareRequest: IncomingShareRequest? = null,
    onIncomingShareRequestConsumed: () -> Unit = {},
    widgetRequest: com.affilemanager.app.widgets.AfWidgetRequest? = null,
    onWidgetRequestConsumed: () -> Unit = {},
) {
    val context = LocalContext.current
    val interfaceLanguage = LocalConfiguration.current.locales[0].language
    val lifecycleOwner = LocalLifecycleOwner.current
    val section by viewModel.section.collectAsStateWithLifecycle()
    val featureVisibility by viewModel.featureVisibility.collectAsStateWithLifecycle()
    val networkState by viewModel.networkState.collectAsStateWithLifecycle()
    val sharingState by LanTransferController.state.collectAsStateWithLifecycle()
    val nearbyState by NearbyTransferController.state.collectAsStateWithLifecycle()
    val sharingActive = sharingState.status in setOf(LanTransferStatus.STARTING, LanTransferStatus.RUNNING) ||
        nearbyState.status in setOf(NearbyTransferStatus.STARTING, NearbyTransferStatus.RUNNING)
    val visibleDestinations = destinations.filter { destination ->
        val feature = when (destination.section) {
            AppSection.ANALYZE -> OptionalFeature.ANALYSIS
            AppSection.CONNECTIONS -> OptionalFeature.NETWORK
            AppSection.SHARE -> OptionalFeature.SHARING
            else -> null
        }
        feature == null || featureVisibility.isVisible(feature) || destination.section == section ||
            destination.section == AppSection.SHARE && sharingActive ||
            destination.section == AppSection.CONNECTIONS && networkState.connectedProfile != null
    }
    val filesHomeVisible by viewModel.filesHomeVisible.collectAsStateWithLifecycle()
    val homeToolPage by viewModel.homeToolPage.collectAsStateWithLifecycle()
    val operations by viewModel.operations.collectAsStateWithLifecycle()
    val operationResults by viewModel.operationResults.collectAsStateWithLifecycle()
    val archiveUnlock by viewModel.archiveUnlock.collectAsStateWithLifecycle()
    val preview by viewModel.preview.collectAsStateWithLifecycle()
    val fileEditState by viewModel.fileEditState.collectAsStateWithLifecycle()
    val signatureLibrary by viewModel.signatureLibrary.collectAsStateWithLifecycle()
    val terminalState by viewModel.terminalState.collectAsStateWithLifecycle()
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val selectSection: (AppSection) -> Unit = { destination ->
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
        viewModel.setSection(destination)
    }
    LaunchedEffect(section, filesHomeVisible, preview == null, terminalState.visible) {
        if (section == AppSection.FILES && filesHomeVisible && preview == null && !terminalState.visible) {
            focusManager.clearFocus(force = true)
            keyboardController?.hide()
        }
    }
    val activePanel by viewModel.activePanel.collectAsStateWithLifecycle()
    val leftPanel by viewModel.leftPanel.collectAsStateWithLifecycle()
    val rightPanel by viewModel.rightPanel.collectAsStateWithLifecycle()
    val storageRoots by viewModel.roots.collectAsStateWithLifecycle()
    val trashItems by viewModel.trashItems.collectAsStateWithLifecycle()
    val trashBrowser by viewModel.trashBrowser.collectAsStateWithLifecycle()
    val advancedAccess by viewModel.advancedAccess.collectAsStateWithLifecycle()
    val advancedBrowser by viewModel.advancedBrowser.collectAsStateWithLifecycle()
    val clipboard by viewModel.clipboard.collectAsStateWithLifecycle()
    val appLockEnabled by viewModel.appLockEnabled.collectAsStateWithLifecycle()
    val updateState by viewModel.updateState.collectAsStateWithLifecycle()
    val safBrowser by viewModel.safBrowser.collectAsStateWithLifecycle()
    var hasAllFilesAccess by remember { mutableStateOf(hasFullFileAccess(context)) }
    var unlocked by remember(appLockEnabled) { mutableStateOf(!appLockEnabled) }
    var appStopped by remember { mutableStateOf(false) }
    var dismissedUpdateVersion by remember { mutableStateOf<String?>(null) }
    var hiddenOperationIds by remember { mutableStateOf(emptySet<String>()) }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val activeOperations = operations.count {
        it.status == OperationStatus.RUNNING || it.status == OperationStatus.PAUSED || it.status == OperationStatus.QUEUED
    }
    val activePanelState = if (activePanel == PanelId.LEFT) leftPanel else rightPanel
    val selectionDockVisible = when (section) {
        AppSection.FILES -> activePanelState.selectedPaths.isNotEmpty()
        AppSection.CONNECTIONS -> networkState.selectedPaths.isNotEmpty()
        else -> false
    }
    val visibleOperation = operations.firstOrNull {
        it.id !in hiddenOperationIds && (it.status == OperationStatus.RUNNING || it.status == OperationStatus.PAUSED)
    } ?: operations.firstOrNull { it.id !in hiddenOperationIds && it.status == OperationStatus.QUEUED }
    LaunchedEffect(activeOperations) {
        if (activeOperations == 0) hiddenOperationIds = emptySet()
    }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    val systemBackAction = BackNavigationRules.decide(
        previewOpen = preview != null,
        section = section,
        filesHomeVisible = filesHomeVisible,
        homeToolPageOpen = homeToolPage != null,
        selectedCount = activePanelState.selectedPaths.size,
        hasBackHistory = activePanelState.backHistory.isNotEmpty(),
        returnToHomeAtBoundary = activePanelState.returnToHomeAtBoundary,
        hasParent = File(activePanelState.path).parentFile != null &&
            !sameNormalizedPath(Environment.getExternalStorageDirectory().absolutePath, activePanelState.path) &&
            storageRoots.none { root -> sameNormalizedPath(root.path, activePanelState.path) },
        remoteSelectedCount = networkState.selectedPaths.size,
        remoteConnected = networkState.connectedProfile != null,
        remoteHasBackHistory = networkState.backHistory.isNotEmpty(),
        remoteHasParent = networkState.path != "/",
    )

    BackHandler(
        enabled = (!appLockEnabled || unlocked) && !terminalState.visible && systemBackAction != SystemBackAction.DEFER_TO_SYSTEM,
    ) {
        when (systemBackAction) {
            SystemBackAction.CLOSE_PREVIEW -> viewModel.closePreview()
            SystemBackAction.CLOSE_HOME_TOOL_PAGE -> viewModel.closeHomeToolPage()
            SystemBackAction.SHOW_FILES -> viewModel.showFilesHome()
            SystemBackAction.CLEAR_REMOTE_SELECTION -> viewModel.clearRemoteSelection()
            SystemBackAction.NAVIGATE_REMOTE_BACK -> viewModel.navigateRemoteBack()
            SystemBackAction.NAVIGATE_REMOTE_UP -> viewModel.navigateRemoteUp()
            SystemBackAction.CLEAR_SELECTION -> viewModel.clearSelection(activePanel)
            SystemBackAction.NAVIGATE_BACK -> viewModel.navigateBack(activePanel)
            SystemBackAction.NAVIGATE_UP -> viewModel.navigateUp(activePanel)
            SystemBackAction.DEFER_TO_SYSTEM -> Unit
        }
    }

    val safLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) viewModel.addSafLocation(uri, uri.lastPathSegment?.substringAfterLast(':').orEmpty())
    }
    var pendingRemovableVolume by rememberSaveable { mutableStateOf<String?>(null) }
    val removableAccessLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        val requested = pendingRemovableVolume
        pendingRemovableVolume = null
        if (uri != null && requested != null) viewModel.addRemovableStorageAccess(requested, uri)
    }
    val systemFilesLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.openExternalUri(uri, context.contentResolver.getType(uri))
    }
    val legacyStorageLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        hasAllFilesAccess = hasFullFileAccess(context)
        viewModel.refreshPermissionDependentState()
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshTerminalClipboard()
                val current = hasFullFileAccess(context)
                if (current != hasAllFilesAccess) {
                    hasAllFilesAccess = current
                    viewModel.refreshPermissionDependentState()
                } else {
                    viewModel.refreshStorageRoots()
                }
                if (appStopped && appLockEnabled) unlocked = false
                appStopped = false
            } else if (event == Lifecycle.Event.ON_STOP) {
                appStopped = true
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(viewModel) {
        viewModel.messages.collect { message ->
            val result = snackbarHostState.showSnackbar(
                message = UiTranslator.translate(message.text, interfaceLanguage),
                actionLabel = when (message.action) {
                    UiMessageAction.UNDO_BATCH_RENAME -> UiTranslator.translate("Atšaukti", interfaceLanguage)
                    null -> null
                },
                duration = if (message.action != null) SnackbarDuration.Long else SnackbarDuration.Short,
            )
            if (result == SnackbarResult.ActionPerformed && message.action == UiMessageAction.UNDO_BATCH_RENAME) {
                viewModel.undoBatchRename()
            }
        }
    }

    LaunchedEffect(incomingViewRequest, unlocked) {
        if (!unlocked) return@LaunchedEffect
        incomingViewRequest?.let { request ->
            viewModel.openExternalUri(request.uri, request.mimeType)
            onIncomingViewRequestConsumed()
        }
    }
    LaunchedEffect(widgetRequest, unlocked) {
        if (unlocked && widgetRequest != null) {
            try {
                com.affilemanager.app.widgets.openAfWidget(context, viewModel, widgetRequest)
            } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled
            } catch (_: Exception) {
                snackbarHostState.showSnackbar(UiTranslator.translate("Widget content is unavailable. Open settings to choose the source again.", interfaceLanguage))
            }
            onWidgetRequestConsumed()
        }
    }

    CompositionLocalProvider(LocalFeatureVisibility provides featureVisibility) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize().semantics { testTagsAsResourceId = true }) {
        com.affilemanager.app.ui.theme.AppearanceBackground()
        val wideNavigation = maxWidth >= 900.dp
        val railLabelWidth = (80.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)).coerceAtMost(maxWidth / 4)
        // Measure all bottom items against one conservative cell width. Per-item pixel
        // rounding can otherwise put a translated word on different lines in each slot.
        Scaffold(
            containerColor = androidx.compose.ui.graphics.Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onBackground,
            snackbarHost = {
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier.padding(bottom = if (selectionDockVisible) 72.dp else 0.dp),
                )
            },
            bottomBar = {
                Column {
                    if (preview == null && (!appLockEnabled || unlocked)) BackgroundPlaybackBar()
                    if (!wideNavigation) {
                        com.affilemanager.app.ui.theme.AppearanceContentOn(MaterialTheme.colorScheme.surfaceContainer) {
                        NavigationBar {
                            AfNavigationRow(visibleDestinations.map { it.label }) { index ->
                                val destination = visibleDestinations[index]
                                NavigationBarItem(
                                    selected = section == destination.section,
                                    onClick = { selectSection(destination.section) },
                                    modifier = Modifier.testTag("nav_${destination.section.name.lowercase()}"),
                                    icon = {
                                        Box(Modifier.testTag("nav_icon_${destination.section.name.lowercase()}")) {
                                            DestinationIcon(destination.icon, activeOperations.takeIf { destination.section == AppSection.TOOLS })
                                        }
                                    },
                                    label = { NavigationLabel(destination.label) },
                                )
                            }
                        }
                        }
                    }
                }
            },
        ) { padding ->
            Row(modifier = Modifier.fillMaxSize()) {
                if (wideNavigation) {
                    com.affilemanager.app.ui.theme.AppearanceContentOn(MaterialTheme.colorScheme.surfaceContainer) {
                    NavigationRail {
                        visibleDestinations.forEach { destination ->
                            NavigationRailItem(
                                selected = section == destination.section,
                                onClick = { selectSection(destination.section) },
                                modifier = Modifier.testTag("nav_${destination.section.name.lowercase()}"),
                                icon = {
                                    Box(Modifier.testTag("nav_icon_${destination.section.name.lowercase()}")) {
                                        DestinationIcon(destination.icon, activeOperations.takeIf { destination.section == AppSection.TOOLS })
                                    }
                                },
                                label = { NavigationLabel(destination.label, Modifier.width(railLabelWidth)) },
                            )
                        }
                    }
                    }
                }
                Box(modifier = Modifier.fillMaxSize()) {
                    when (section) {
                        AppSection.FILES -> FilesScreen(
                            viewModel = viewModel,
                            contentPadding = padding,
                            hasAllFilesAccess = hasAllFilesAccess,
                            onRequestAllFilesAccess = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                                    val intent = Intent(
                                        Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                                        "package:${context.packageName}".toUri(),
                                    )
                                    context.startActivity(intent)
                                } else {
                                    legacyStorageLauncher.launch(
                                        arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE),
                                    )
                                }
                            },
                            onAddSafLocation = { safLauncher.launch(null) },
                            onGrantRemovableAccess = { root ->
                                val initial = com.affilemanager.app.data.RemovableStorageAccess.initialTree(root.id)
                                if (root.requiresDocumentAccess && initial != null) {
                                    pendingRemovableVolume = root.id
                                    removableAccessLauncher.launch(initial.toUri())
                                }
                            },
                            onOpenSystemFiles = { systemFilesLauncher.launch(arrayOf("*/*")) },
                        )
                        AppSection.ANALYZE -> AnalyzeScreen(viewModel, padding)
                        AppSection.CONNECTIONS -> ConnectionsScreen(viewModel, padding)
                        AppSection.SHARE -> SharingScreen(viewModel, padding)
                        AppSection.TOOLS -> ToolsScreen(
                            viewModel = viewModel,
                            contentPadding = padding,
                            onAddSafLocation = { safLauncher.launch(null) },
                            onToggleAppLock = { enabled ->
                                if (enabled) {
                                    authenticate(
                                        context = context,
                                        title = UiTranslator.translate("Įjungti AF File Manager užraktą", interfaceLanguage),
                                        onSuccess = { viewModel.setAppLockEnabled(true); unlocked = true },
                                        onError = { text ->
                                            scope.launch {
                                                snackbarHostState.showSnackbar(
                                                    UiTranslator.translate(text, interfaceLanguage),
                                                )
                                            }
                                        },
                                    )
                                } else {
                                    authenticate(
                                        context = context,
                                        title = UiTranslator.translate("Išjungti AF File Manager užraktą", interfaceLanguage),
                                        onSuccess = { viewModel.setAppLockEnabled(false); unlocked = true },
                                        onError = { text ->
                                            scope.launch {
                                                snackbarHostState.showSnackbar(
                                                    UiTranslator.translate(text, interfaceLanguage),
                                                )
                                            }
                                        },
                                    )
                                }
                            },
                        )
                    }
                }
            }
        }
    }

    LaunchedEffect(incomingShareRequest, unlocked) {
        if (!unlocked) return@LaunchedEffect
        incomingShareRequest?.let { request ->
            viewModel.beginIncomingShare(request.uris, request.error, request.entry)
            onIncomingShareRequestConsumed()
        }
    }

    if (trashBrowser.open) {
        TrashBrowserDialog(
            state = trashBrowser,
            itemCount = trashItems.size,
            viewModel = viewModel,
        )
    }

    if (safBrowser.location != null) {
        SafBrowserDialog(
            state = safBrowser,
            selectedLocalPath = activePanelState.selectedPaths.singleOrNull(),
            viewModel = viewModel,
            onDismiss = viewModel::closeSafBrowser,
        )
    }

    AdvancedStorageBrowserDialog(
        state = advancedBrowser,
        access = advancedAccess,
        clipboard = clipboard,
        viewModel = viewModel,
    )

    preview?.let { target ->
        val archiveDisplayDefaults = remember(target) { viewModel.currentDirectoryDisplayDefaults() }
        FilePreviewDialog(
            target = target,
            editState = fileEditState,
            currentEditState = { viewModel.fileEditState.value },
            signatureLibrary = signatureLibrary,
            archiveDisplayDefaults = archiveDisplayDefaults,
            onUpdateArchiveBrowser = viewModel::updateArchiveBrowser,
            loadArchiveScrollPosition = viewModel::fileScrollPosition,
            onSaveArchiveScrollPosition = viewModel::saveFileScrollPosition,
            onApplyArchiveDisplayToAll = viewModel::applyDirectoryDisplaySettingsToAll,
            onClose = viewModel::closePreview,
            onDelete = (viewModel::deletePreviewTarget).takeIf { viewModel.canDeletePreview(target) },
            onPrepareEdit = viewModel::prepareFileEdit,
            onPrepareAsText = viewModel::prepareFileAsText,
            onApplyPdfSignature = viewModel::applyPdfVisualSignature,
            onApplyMediaExport = viewModel::acceptMediaExport,
            onRefreshSignatureLibrary = viewModel::refreshSignatureLibrary,
            onSaveSignature = viewModel::saveSignature,
            onDeleteSavedSignature = viewModel::deleteSavedSignature,
            onEditTextChanged = viewModel::updateEditText,
            onEditEncodingChanged = viewModel::updateEditEncoding,
            onEditLineEndingChanged = viewModel::updateEditLineEnding,
            onSaveEdit = viewModel::saveFileEdit,
            onSaveEditAs = viewModel::saveFileEditAs,
            onSaveEditAsLocal = { directory, name -> viewModel.saveFileEditAsLocal(directory, name) },
            onSaveEditAsRemote = { directory, name -> viewModel.saveFileEditAsRemote(directory, name) },
            onResolveSaveAsConflict = viewModel::resolveFileEditSaveAsConflict,
            onDismissSaveAsConflict = viewModel::dismissFileEditSaveAsConflict,
            initialLocalSavePath = activePanelState.path,
            initialRemoteSavePath = networkState.path.takeIf { networkState.connectedProfile != null },
            remoteConnectionName = networkState.connectedProfile?.name,
            loadLocalSaveDirectory = viewModel::listLocalDirectoryForUpload,
            loadRemoteSaveDirectory = viewModel::listRemoteDirectoryForEdit,
            onExternalEditorReturned = viewModel::refreshFileEditAfterExternalEditor,
            onDismissEditConflict = viewModel::dismissFileEditConflict,
            onMergeEditConflict = viewModel::mergeFileEditConflict,
            onKeepEditing = viewModel::keepEditing,
            onDiscardEditAndClose = viewModel::discardFileEditAndClose,
            onCopyArchiveEntry = viewModel::copyArchiveEntryToSet,
            onCopyArchiveEntries = viewModel::copyArchiveEntriesToSet,
            onOpenArchiveEntry = viewModel::openArchiveEntry,
            onShareArchiveEntries = viewModel::shareArchiveEntries,
            onExtractArchiveEntries = viewModel::extractArchiveEntries,
            onRenameArchiveEntry = viewModel::renameArchiveEntry,
            onDeleteArchiveEntries = viewModel::deleteArchiveEntries,
            onMoveArchiveEntries = viewModel::moveArchiveEntriesOut,
            onRefreshArchive = viewModel::refreshArchivePreview,
            loadArchiveThumbnail = viewModel::materializeArchiveThumbnail,
            onExtract = { file, destination, password -> viewModel.extractArchive(file, destination, password) },
            canNavigateMedia = viewModel.canNavigatePreviewMedia(target),
            backgroundPlaylist = viewModel.backgroundMediaPlaylist(target),
            onPreviousMedia = { viewModel.navigatePreviewMedia(-1) },
            onNextMedia = { viewModel.navigatePreviewMedia(1) },
            onDecrypt = { file, password -> viewModel.decryptVault(file, password) },
        )
    }

    BatchRenameDialog(viewModel)
    archiveUnlock?.takeIf { unlocked }?.let { ArchiveUnlockDialog(it, viewModel::unlockArchive, viewModel::cancelArchiveUnlock) }

    AfWorkflowDialog(viewModel)

    TerminalOverlay(
        state = terminalState,
        onRequestClose = viewModel::requestTerminalClose,
        onConfirmClose = viewModel::confirmTerminalClose,
        onDismissCloseConfirmation = viewModel::dismissTerminalCloseConfirmation,
        onPaste = viewModel::pasteIntoTerminal,
        onMultilinePaste = viewModel::requestTerminalMultilinePaste,
        onResolveMultilinePaste = viewModel::resolveTerminalMultilinePaste,
        onDismissMultilinePaste = viewModel::dismissTerminalMultilinePaste,
        onCopyLastOutput = viewModel::copyLastTerminalOutput,
        onKey = viewModel::dispatchTerminalKey,
        onToggleCtrl = viewModel::toggleTerminalCtrl,
        onToggleAlt = viewModel::toggleTerminalAlt,
    )

    com.affilemanager.app.ui.editor.DocumentRecoveryPrompt(unlocked, fileEditState.saving)
    val operationResult = operationResults.firstOrNull().takeIf { unlocked }
    operationResult?.let { result ->
        OperationResultDialog(result, onClose = { viewModel.dismissOperationResult(result.id) })
    }
    visibleOperation?.takeIf { operationResult == null && unlocked }?.let { operation ->
        OperationProgressDialog(
            operation = operation,
            onCancel = { viewModel.cancelOperation(operation.id) },
            onPause = { viewModel.pauseOperation(operation.id) },
            onResume = { viewModel.resumeOperation(operation.id) },
            onHide = {
                hiddenOperationIds = hiddenOperationIds + operation.id
                if (Build.VERSION.SDK_INT >= 33 &&
                    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                ) notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            },
        )
    }

    val offeredRelease = when (val update = updateState) {
        is AppUpdateState.Available -> update.release
        is AppUpdateState.Ready -> update.release
        else -> null
    }
    if (offeredRelease != null && offeredRelease.version != dismissedUpdateVersion) {
        val ready = updateState as? AppUpdateState.Ready
        AlertDialog(
            onDismissRequest = { dismissedUpdateVersion = offeredRelease.version },
            title = { LText(if (ready == null) "Nauja AF File Manager versija" else "Atnaujinimas paruoštas") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    LText("Versija ${offeredRelease.version}")
                    LText(
                        when {
                            ready?.installPermissionRequired == true -> "Android nustatymuose leiskite diegti iš šios programos, tada grįžkite ir dar kartą pasirinkite „Diegti“."
                            ready != null -> "APK SHA-256 ir pasirašymo sertifikatas patikrinti. Diegimą patvirtinsite Android sistemos lange."
                            else -> offeredRelease.notes.ifBlank { "Paskelbtas naujas stabilus leidimas." }
                        },
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (ready == null) viewModel.downloadUpdate(offeredRelease) else viewModel.installUpdate()
                }) { LText(if (ready == null) "Atsisiųsti" else "Diegti") }
            },
            dismissButton = {
                TextButton(onClick = { dismissedUpdateVersion = offeredRelease.version }) { LText("Vėliau") }
            },
        )
    }

    com.affilemanager.app.ui.screens.NearbyFileConflictDialog(sharingState, unlocked)
    com.affilemanager.app.ui.screens.NearbySenderApprovalDialog(sharingState, unlocked) { sessionId, id, allow ->
        LanTransferController.decideSender(context, sessionId, id, allow)
    }

    if (appLockEnabled && !unlocked) {
        AppLockOverlay(
            onUnlock = {
                authenticate(
                    context = context,
                    title = UiTranslator.translate("Atrakinti AF File Manager", interfaceLanguage),
                    onSuccess = { unlocked = true },
                    onError = { text ->
                        scope.launch {
                            snackbarHostState.showSnackbar(
                                UiTranslator.translate(text, interfaceLanguage),
                            )
                        }
                    },
                )
            },
        )
    }
    }
}

private fun hasFullFileAccess(context: android.content.Context): Boolean =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        Environment.isExternalStorageManager()
    } else {
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
    }

private fun sameNormalizedPath(first: String, second: String): Boolean = runCatching {
    File(first).absoluteFile.toPath().normalize() == File(second).absoluteFile.toPath().normalize()
}.getOrElse {
    File(first).absolutePath == File(second).absolutePath
}

@Composable
internal fun AppLockOverlay(onUnlock: () -> Unit, onCancel: (() -> Unit)? = null, message: String? = null) {
    AfDialog(
        onDismissRequest = { onCancel?.invoke() },
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnBackPress = onCancel != null, dismissOnClickOutside = false),
    ) {
        com.affilemanager.app.ui.theme.AppearancePage(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Icon(Icons.Rounded.Fingerprint, contentDescription = null, modifier = Modifier.size(84.dp), tint = MaterialTheme.colorScheme.primary)
                LText("AF File Manager užrakinta", style = MaterialTheme.typography.headlineSmall)
                message?.let { LText(it, modifier = Modifier.padding(16.dp), color = MaterialTheme.colorScheme.error) }
                Button(onClick = onUnlock, modifier = Modifier.padding(top = 18.dp)) { LText("Atrakinti") }
                onCancel?.let { TextButton(onClick = it) { LText("Atšaukti") } }
            }
        }
    }
}

internal fun authenticate(
    context: android.content.Context,
    title: String,
    onSuccess: () -> Unit,
    onError: (String) -> Unit,
) {
    val activity = context as? FragmentActivity ?: run {
        onError("Biometrinio lango atidaryti nepavyko")
        return
    }
    val authenticators = BiometricManager.Authenticators.BIOMETRIC_STRONG or
        BiometricManager.Authenticators.DEVICE_CREDENTIAL
    val available = BiometricManager.from(context).canAuthenticate(authenticators)
    if (available != BiometricManager.BIOMETRIC_SUCCESS) {
        onError("Įrenginyje nenustatyta tinkama biometrija arba ekrano užraktas")
        return
    }
    val executor = androidx.core.content.ContextCompat.getMainExecutor(context)
    val prompt = BiometricPrompt(
        activity,
        executor,
        object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = onSuccess()
            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                if (errorCode != BiometricPrompt.ERROR_USER_CANCELED && errorCode != BiometricPrompt.ERROR_NEGATIVE_BUTTON) {
                    onError(errString.toString())
                }
            }
        },
    )
    prompt.authenticate(
        BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle(UiTranslator.translate("Patvirtinkite tapatybę Android sistemos lange", context.resources.configuration.locales[0].language))
            .setAllowedAuthenticators(authenticators)
            .build(),
    )
}

private data class NavigationLabelMetrics(
    val width: Dp,
    val height: Dp,
    val style: androidx.compose.ui.text.TextStyle,
)

private val LocalNavigationLabelMetrics = staticCompositionLocalOf<NavigationLabelMetrics?> { null }

@Composable
private fun navigationLabelStyle(language: String) = MaterialTheme.typography.labelMedium.copy(
    platformStyle = PlatformTextStyle(includeFontPadding = true),
    textAlign = TextAlign.Center,
    localeList = androidx.compose.ui.text.intl.LocaleList(language),
    letterSpacing = 0.sp,
)

@Composable
internal fun AfNavigationRow(labels: List<String>, modifier: Modifier = Modifier, content: @Composable RowScope.(Int) -> Unit) {
    require(labels.size in 1..destinations.size)
    val language = LocalConfiguration.current.locales[0].language
    val translated = remember(labels, language) { labels.map { UiTranslator.translate(it, language) } }
    val style = navigationLabelStyle(language)
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    BoxWithConstraints(modifier.fillMaxWidth()) {
        fun edgeInset(columns: Int): Dp = with(density) {
            if ((constraints.maxWidth / columns).toDp() < 64.dp) 8.dp else 0.dp
        }
        fun cellWidth(columns: Int, inset: Dp): Int = with(density) {
            ((constraints.maxWidth - 2 * inset.roundToPx()) / columns).coerceAtLeast(1)
        }
        val singleWidth = cellWidth(labels.size, edgeInset(labels.size))
        val initial = translated.map { measurer.measure(it, style, constraints = Constraints(maxWidth = singleWidth)) }
        val wrap = labels.size > 1 && (singleWidth < with(density) { 48.dp.roundToPx() } || initial.any { layout ->
            (0 until layout.lineCount).any { line ->
                layout.getLineLeft(line) < -1f || layout.getLineRight(line) > singleWidth + 1f
            }
        })
        val columns = if (wrap) (labels.size + 1) / 2 else labels.size
        val inset = edgeInset(columns)
        val width = cellWidth(columns, inset)
        val layouts = if (wrap) translated.map { measurer.measure(it, style, constraints = Constraints(maxWidth = width)) } else initial
        val metrics = with(density) { NavigationLabelMetrics(width.toDp(), layouts.maxOf { it.size.height }.toDp(), style) }
        CompositionLocalProvider(LocalNavigationLabelMetrics provides metrics) {
            val rowModifier = Modifier.fillMaxWidth().padding(horizontal = inset).testTag("navigation_rows_${if (wrap) 2 else 1}")
            // Keep the existing native tab controls. A second row is used only
            // when a shaped glyph cannot fit, never by reducing the user's font.
            if (wrap) {
                Column(rowModifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    for (first in labels.indices step columns) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            for (index in first until minOf(first + columns, labels.size)) content(index)
                        }
                    }
                }
            } else Row(rowModifier, verticalAlignment = Alignment.CenterVertically) {
                labels.indices.forEach { content(it) }
            }
        }
    }
}

@Composable
internal fun NavigationLabel(label: String, modifier: Modifier = Modifier, measurementWidth: Dp? = null) {
    val group = LocalNavigationLabelMetrics.current
    if (group != null) {
        Box(modifier.requiredWidth(group.width).height(group.height), contentAlignment = Alignment.TopCenter) {
            LText(label, Modifier.fillMaxWidth(), style = group.style)
        }
        return
    }
    val language = LocalConfiguration.current.locales[0].language
    val labels = remember(language) { destinations.map { UiTranslator.translate(it.label, language) } }
    val density = LocalDensity.current
    val style = navigationLabelStyle(language)

    val measurer = rememberTextMeasurer()
    BoxWithConstraints(modifier.then(if (measurementWidth != null) Modifier.requiredWidth(measurementWidth) else Modifier)) {
        // Material's label slot is narrower than its navigation cell. Use the safe
        // cell width for both the rendered label and its shared height measurement.
        val width = with(density) { maxWidth.roundToPx().coerceAtLeast(1) }
        // Reserve the tallest translated label for every item. Icons keep one
        // baseline even when only one label wraps; no font scaling is disabled.
        // TextMeasurer already has a bounded cache and detects resolved-font
        // changes. Do not freeze its result behind a second, stale height cache.
        val height = labels.maxOf { measurer.measure(it, style, constraints = Constraints(maxWidth = width)).size.height }
        Box(
            Modifier.fillMaxWidth().height(with(density) { height.toDp() }),
            contentAlignment = Alignment.TopCenter,
        ) {
            LText(label, modifier = Modifier.fillMaxWidth(), style = style)
        }
    }
}

@Composable
private fun DestinationIcon(icon: ImageVector, badgeCount: Int?) {
    if (badgeCount != null && badgeCount > 0) {
        BadgedBox(badge = { Badge { Text(badgeCount.coerceAtMost(99).toString()) } }) {
            Icon(icon, contentDescription = null)
        }
    } else {
        Icon(icon, contentDescription = null)
    }
}
