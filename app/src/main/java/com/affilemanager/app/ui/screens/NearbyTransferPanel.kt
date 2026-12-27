package com.affilemanager.app.ui.screens
import androidx.compose.runtime.mutableIntStateOf
import androidx.core.net.toUri
import androidx.compose.material.icons.rounded.Add
import com.affilemanager.app.ui.components.AfActionRow

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.FilterAlt
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.VideoFile
import androidx.compose.material.icons.rounded.WifiTethering
import com.affilemanager.app.ui.theme.AfButton as Button
import com.affilemanager.app.ui.theme.AfCard as Card
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import com.affilemanager.app.ui.theme.AfAlertDialog as AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import com.affilemanager.app.ui.theme.AfFilterChip as FilterChip
import com.affilemanager.app.ui.theme.AfDropdownMenu as DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.Switch
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import com.affilemanager.app.ui.components.passwordKeyboardOptions
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.core.content.FileProvider
import androidx.core.content.ContextCompat
import com.affilemanager.app.core.FileSystemRules
import com.affilemanager.app.data.FileCategory
import com.affilemanager.app.data.FileCategoryPagingRules
import com.affilemanager.app.data.SafEntry
import com.affilemanager.app.model.EntryKind
import com.affilemanager.app.model.FileEntry
import com.affilemanager.app.model.SortDirection
import com.affilemanager.app.model.SortMode
import com.affilemanager.app.transfer.LanTransferController
import com.affilemanager.app.transfer.LanTransferOptions
import com.affilemanager.app.transfer.LanTransferProtocol
import com.affilemanager.app.transfer.LanSessionDuration
import com.affilemanager.app.transfer.LanTransferState
import com.affilemanager.app.transfer.LanTransferStatus
import com.affilemanager.app.transfer.NearbyPairing
import com.affilemanager.app.transfer.NearbyScan
import com.affilemanager.app.transfer.NearbyReturnRoute
import com.affilemanager.app.transfer.retryListener
import com.affilemanager.app.transfer.NearbyGroupController
import com.affilemanager.app.transfer.NearbyGroupInvite
import com.affilemanager.app.transfer.NearbyGroupMember
import com.affilemanager.app.transfer.NearbyGroupStatus
import com.affilemanager.app.transfer.groupPairingConfirmed
import com.affilemanager.app.transfer.NearbyContact
import com.affilemanager.app.transfer.NearbyDeviceAdvertiser
import com.affilemanager.app.transfer.NearbyDeviceDiscovery
import com.affilemanager.app.transfer.NearbyQrCode
import com.affilemanager.app.transfer.NearbySourcePreparer
import com.affilemanager.app.transfer.NearbyTransferController
import com.affilemanager.app.transfer.NearbyTransferHistoryController
import com.affilemanager.app.transfer.NearbyChatController
import com.affilemanager.app.transfer.NearbyTransferState
import com.affilemanager.app.transfer.NearbyTransferStatus
import com.affilemanager.app.transfer.PreparedNearbyTransfer
import com.affilemanager.app.transfer.TransferFileProgress
import com.affilemanager.app.transfer.WifiDirectAttempt
import com.affilemanager.app.transfer.WifiDirectController
import com.affilemanager.app.transfer.WifiDirectPeer
import com.affilemanager.app.transfer.WifiDirectStatus
import com.affilemanager.app.transfer.NearbyEntry
import com.affilemanager.app.ui.MainViewModel
import com.affilemanager.app.ui.IncomingShareUiState
import com.affilemanager.app.ui.components.AfModalDialog
import com.affilemanager.app.ui.components.AfPullToRefresh
import com.affilemanager.app.ui.components.LocalFileVisual
import com.affilemanager.app.ui.components.FileInfoDialog
import com.affilemanager.app.ui.components.rememberDialogInitialFocusTarget
import com.affilemanager.app.ui.components.SafFileVisual
import com.affilemanager.app.ui.localization.LText
import com.affilemanager.app.ui.localization.UiTranslator
import com.affilemanager.app.ui.localization.uiText
import com.affilemanager.app.data.OptionalFeature
import com.affilemanager.app.ui.components.featureVisible
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.net.URI
import java.util.UUID
import kotlin.math.roundToInt

private enum class NearbySendStep { PICK, PAIR }

private const val NEARBY_GROUP_GUIDANCE =
    "Organizatorius valdo tik iki 10 dalyvių sąrašą. Failai siunčiami tiesiai pasirinktam telefonui."

@Composable
internal fun NearbyMainActionButtons(
    sendingEnabled: Boolean,
    onSend: () -> Unit,
    onReceive: () -> Unit,
    onGroup: (() -> Unit)? = null,
    groupLabel: String = "Grupė",
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        NearbyShareActionButton(NearbyShareAction("Siųsti", Icons.AutoMirrored.Rounded.Send, onSend, "nearby_main_send",
            enabled = sendingEnabled, primary = true))
        val receive = NearbyShareAction("Gauti", Icons.Rounded.QrCode2, onReceive, "nearby_main_receive")
        if (onGroup == null) NearbyShareActionButton(receive)
        else NearbyShareActionPair(receive, NearbyShareAction(groupLabel, Icons.Rounded.Contacts, onGroup, "nearby_group_button"))
    }
}

@Composable
internal fun NearbyPairingActionButtons(
    onScanQr: () -> Unit,
    onFindDevices: () -> Unit,
    onWifiDirect: () -> Unit,
    scanTag: String = "nearby_scan_qr",
    findTag: String = "nearby_find_devices",
    wifiTag: String = "nearby_join_wifi_direct",
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        NearbyShareActionButton(NearbyShareAction("Nuskaityti QR kodą", Icons.Rounded.QrCodeScanner, onScanQr, scanTag, primary = true))
        NearbyShareActionPair(
            NearbyShareAction("Rasti artimus AF įrenginius", Icons.Rounded.PhoneAndroid, onFindDevices, findTag),
            NearbyShareAction("Prisijungti per Wi-Fi Direct", Icons.Rounded.WifiTethering, onWifiDirect, wifiTag),
        )
    }
}

@Composable
private fun NearbyReceiveModeButtons(
    onNetwork: () -> Unit,
    onWifiDirect: () -> Unit,
    enabled: Boolean,
    networkTag: String,
    wifiTag: String,
) {
    NearbyShareActionPair(
        NearbyShareAction("Paleisti gavimą", Icons.Rounded.PhoneAndroid, onNetwork, networkTag, enabled = enabled, primary = true),
        NearbyShareAction("Paleisti gavimą per Wi-Fi Direct", Icons.Rounded.WifiTethering, onWifiDirect, wifiTag, enabled = enabled),
    )
}

@Composable
private fun NearbySessionActionButtons(
    copyLabel: String,
    stopLabel: String,
    copyEnabled: Boolean,
    onCopy: () -> Unit,
    onStop: () -> Unit,
    copyTag: String,
    stopTag: String,
) {
    NearbyShareActionPair(
        NearbyShareAction(copyLabel, Icons.Rounded.ContentCopy, onCopy, copyTag, enabled = copyEnabled),
        NearbyShareAction(stopLabel, Icons.Rounded.LinkOff, onStop, stopTag),
    )
}

@Composable
private fun NearbyQrCard(bitmap: android.graphics.Bitmap, description: String, tag: String) {
    Box(Modifier.widthIn(max = 320.dp).fillMaxWidth().clip(RoundedCornerShape(24.dp))
        .background(androidx.compose.ui.graphics.Color.White).padding(16.dp)) {
        Image(bitmap.asImageBitmap(), contentDescription = uiText(description),
            modifier = Modifier.fillMaxWidth().aspectRatio(1f).testTag(tag))
    }
}

@Composable
private fun NearbyDurationControl(minutes: Int, onChange: (Int) -> Unit, tag: String) {
    LText(if (minutes == LanSessionDuration.MANUAL_MINUTES) "Sesijos trukmė · rankinis sustabdymas" else "Sesijos trukmė · $minutes min.")
    Slider(value = if (minutes == LanSessionDuration.MANUAL_MINUTES) 0f else (minutes / LanSessionDuration.STEP_MINUTES).toFloat(),
        onValueChange = { value ->
            val index = value.roundToInt().coerceIn(0, LanSessionDuration.MAX_TIMED_MINUTES / LanSessionDuration.STEP_MINUTES)
            onChange(if (index == 0) LanSessionDuration.MANUAL_MINUTES else index * LanSessionDuration.STEP_MINUTES)
        }, valueRange = 0f..(LanSessionDuration.MAX_TIMED_MINUTES / LanSessionDuration.STEP_MINUTES).toFloat(),
        steps = LanSessionDuration.MAX_TIMED_MINUTES / LanSessionDuration.STEP_MINUTES - 1,
        modifier = Modifier.fillMaxWidth().testTag(tag))
}

@Composable
private fun NearbySetupCloseButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val initialFocus = rememberDialogInitialFocusTarget()
    TextButton(onClick = onClick, modifier = modifier.focusProperties { canFocus = true }.focusRequester(initialFocus)) {
        LText("Uždaryti")
    }
}

@Composable
internal fun NearbyPhoneTransferCard(
    viewModel: MainViewModel,
    receiveDirectory: String,
    lanState: LanTransferState,
    incomingShare: IncomingShareUiState? = null,
    onIncomingShareConsumed: (Long) -> Unit = {},
    receiverAvatarUri: String = "",
    onReceiverAvatarChange: (String) -> Unit = {},
    receiverName: String,
    onReceiverNameChange: (String) -> Unit,
    groupName: String = "AF group",
    onGroupNameChange: (String) -> Unit = {},
    groupAvatarUri: String = "",
    onGroupAvatarChange: (String) -> Unit = {},
    durationMinutes: Int,
    onDurationMinutesChange: (Int) -> Unit,
) {
    val context = LocalContext.current
    val interfaceLanguage = LocalConfiguration.current.locales[0].language
    LaunchedEffect(Unit) { NearbyTransferHistoryController.initialize(context) }
    val nearbyState by NearbyTransferController.state.collectAsStateWithLifecycle()
    val peer by NearbyTransferController.connection.state.collectAsStateWithLifecycle()
    val groupState by NearbyGroupController.state.collectAsStateWithLifecycle()
    var previousPairingFeedbackState by remember { mutableStateOf(groupState) }
    val chatState by NearbyChatController.state.collectAsStateWithLifecycle()
    val historyError by NearbyTransferHistoryController.error.collectAsStateWithLifecycle()
    val chatSendError = uiText("Žinutės išsiųsti nepavyko")
    // Only window visibility is saved. Pairing codes/cookies stay process-local.
    var showSender by rememberSaveable { mutableStateOf(false) }
    var showReceiver by rememberSaveable { mutableStateOf(false) }
    var showDetails by rememberSaveable { mutableStateOf(false) }
    var showHistory by rememberSaveable { mutableStateOf(false) }
    var showDiagnostics by rememberSaveable { mutableStateOf(false) }
    var showGroup by rememberSaveable { mutableStateOf(false) }
    var groupTarget by remember { mutableStateOf<NearbyPairing?>(null) }
    var groupRecipients by remember { mutableStateOf(emptyList<NearbyPairing>()) }
    var confirmDisconnect by remember { mutableStateOf(false) }
    var hadPeer by remember { mutableStateOf(peer != null) }
    var sessionStartedAtMillis by remember { mutableStateOf(if (peer != null) System.currentTimeMillis() else null) }
    var receivedDetailsShown by remember(lanState.url) { mutableStateOf(false) }
    val incoming = lanState.incomingUpload?.files.orEmpty()
    val allFiles = remember(nearbyState.files, incoming) { nearbyState.files + incoming }
    val incomingProgress = lanState.incomingUpload
    val activeBytesPerSecond = if (nearbyState.isActive()) nearbyState.bytesPerSecond
        else incomingProgress?.bytesPerSecond ?: 0L
    val activeRemainingMillis = if (nearbyState.isActive()) nearbyState.remainingMillis
        else incomingProgress?.remainingMillis
    val hasCurrentSessionDetails = allFiles.isNotEmpty() || chatState.messages.isNotEmpty()
    val receiving = incoming.any { it.status in setOf(com.affilemanager.app.transfer.TransferFileStatus.WAITING,
        com.affilemanager.app.transfer.TransferFileStatus.TRANSFERRING) }
    fun disconnect() { NearbyTransferController.disconnect(context); confirmDisconnect = false; showDetails = false }
    fun requestDisconnect() { if (nearbyState.isActive() || receiving) confirmDisconnect = true else disconnect() }

    LaunchedEffect(groupState.status, groupState.members) {
        if (groupPairingConfirmed(previousPairingFeedbackState, groupState)) vibrateForGroupPairing(context)
        previousPairingFeedbackState = groupState
    }

    LaunchedEffect(peer) {
        if (peer != null) {
            if (!hadPeer) sessionStartedAtMillis = System.currentTimeMillis()
            hadPeer = true
        }
        else if (hadPeer) {
            showDetails = false; showReceiver = false; confirmDisconnect = false; hadPeer = false
            // Keep progress/errors and the reopenable file history on the session card.
            // A locally prepared, unsent selection is not discarded by a peer disconnect.
        }
    }

    LaunchedEffect(lanState.status, incoming.isNotEmpty(), showReceiver) {
        // Finished files still belong in Details, but must not reopen it over a new Receive action.
        if (lanState.status == LanTransferStatus.RUNNING && showReceiver && !receivedDetailsShown && incoming.isNotEmpty()) {
            receivedDetailsShown = true; showReceiver = false; showDetails = true
        }
    }
    val receiveShortcut = incomingShare?.takeIf { it.entry == NearbyEntry.RECEIVE }
    LaunchedEffect(incomingShare?.requestId) {
        if (incomingShare != null) {
            showDetails = false
            showReceiver = receiveShortcut != null
            showSender = !showReceiver
        }
    }

    Card(modifier = Modifier.fillMaxWidth().testTag("nearby_phone_transfer")) {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(Icons.Rounded.PhoneAndroid, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Column(modifier = Modifier.weight(1f)) {
                    LText("Perdavimas tarp telefonų", fontWeight = FontWeight.SemiBold)
                    if (peer != null) {
                        LText("Prisijungta", style = MaterialTheme.typography.labelSmall)
                        Text(peer!!.receiverName, style = MaterialTheme.typography.bodySmall)
                    } else LText("Tiesiogiai tame pačiame privačiame Wi-Fi arba telefono prieigos taško tinkle.", style = MaterialTheme.typography.bodySmall)
                }
            }
            Text(com.affilemanager.app.transfer.NearbyTls.PROTOCOL_LABEL,
                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            val groupLabel = if (groupState.status in setOf(NearbyGroupStatus.HOSTING, NearbyGroupStatus.JOINED))
                "Grupė (${groupState.members.size})" else "Grupė"
            if (peer == null) {
                NearbyMainActionButtons(!nearbyState.isActive(), { showSender = true }, { showReceiver = true },
                    onGroup = { showGroup = true }, groupLabel = groupLabel)
            } else {
                NearbyShareActionPair(
                    NearbyShareAction("Siųsti daugiau", Icons.Rounded.Add, { showSender = true }, "nearby_add_files"),
                    NearbyShareAction("Atsijungti", Icons.Rounded.LinkOff, ::requestDisconnect, "nearby_disconnect"),
                )
                NearbyShareActionButton(NearbyShareAction(groupLabel, Icons.Rounded.Contacts, { showGroup = true }, "nearby_group_button"))
            }
            val historyOnly = peer == null && !hasCurrentSessionDetails
            if (!historyOnly) {
                val messagesOnly = allFiles.isEmpty() && chatState.messages.isNotEmpty()
                NearbyShareActionButton(NearbyShareAction(
                    if (messagesOnly) "Žinutės" else "Failai",
                    if (messagesOnly) Icons.Rounded.ChatBubbleOutline else Icons.AutoMirrored.Rounded.FormatListBulleted,
                    { showDetails = true }, "nearby_send_details",
                ))
            }
            NearbyShareActionButton(NearbyShareAction("Istorija", Icons.Rounded.History, { showHistory = true },
                if (historyOnly) "nearby_send_details" else "nearby_session_history"))
            NearbyShareActionButton(NearbyShareAction("Perdavimo diagnostika", Icons.Rounded.Info, { showDiagnostics = true },
                "nearby_diagnostics"))
            NearbyNetworkSettingsButton()
            NearbyProgress(state = nearbyState, onCancel = { NearbyTransferController.cancel(context) },
                onOpenDetails = { showDetails = true })
        }
    }
    if (showDiagnostics) TransferDiagnosticsDialog(onDismiss = { showDiagnostics = false })
    if (showSender && receiveShortcut == null) NearbySendDialog(viewModel, incomingShare, onIncomingShareConsumed,
        onDismiss = { showSender = false; groupTarget = null; groupRecipients = emptyList() }, onTransferStarted = { showDetails = true },
        connectedPairing = groupTarget ?: groupRecipients.firstOrNull() ?: peer, groupRecipients = groupRecipients)
    if (showReceiver) NearbyReceiveDialog(receiveDirectory, lanState, receiverName, onReceiverNameChange,
        shortcutId = receiveShortcut?.requestId, onShortcutConsumed = onIncomingShareConsumed,
        durationMinutes = durationMinutes, onDurationMinutesChange = onDurationMinutesChange,
        receiverAvatarUri = receiverAvatarUri, onReceiverAvatarChange = onReceiverAvatarChange,
        onDismiss = { showReceiver = false; receiveShortcut?.let { onIncomingShareConsumed(it.requestId) } },
        onOpenDetails = { showReceiver = false; showDetails = true }, viewModel = viewModel)
    if (showDetails) NearbyTransferDetails(
        files = allFiles, transferredBytes = allFiles.sumOf { it.transferredBytes }, totalBytes = allFiles.sumOf { it.sizeBytes },
        totalFiles = allFiles.size, onPreview = viewModel::openNearbyTransferEntry, onDismiss = { showDetails = false },
        onCancel = when {
            nearbyState.isActive() -> ({ NearbyTransferController.cancel(context) })
            peer == null && lanState.status == LanTransferStatus.RUNNING -> ({ LanTransferController.stop(context) })
            else -> null
        },
        onCancelFile = { file, combinedIndex ->
            if (combinedIndex < nearbyState.files.size) {
                val fileIndexInBatch = nearbyFileIndexInBatch(nearbyState.files, combinedIndex)
                if (file.batchId.isNotBlank() && fileIndexInBatch > 0) {
                    NearbyTransferController.cancelFile(context, file.batchId, fileIndexInBatch)
                }
            } else {
                val incomingIndex = combinedIndex - nearbyState.files.size
                val fileIndexInBatch = nearbyFileIndexInBatch(incoming, incomingIndex)
                if (file.batchId.isNotBlank() && fileIndexInBatch > 0) {
                    LanTransferController.cancelIncomingFile(context, file.batchId, fileIndexInBatch)
                }
            }
        },
        cancelLabel = if (nearbyState.isActive()) "Sustabdyti siuntimą" else "Sustabdyti gavimą",
        onRetryFile = { file, index ->
            if (index < nearbyState.files.size) runCatching {
                NearbyTransferController.retryFile(context, file.batchId, nearbyFileIndexInBatch(nearbyState.files, index))
            }.onFailure { failure ->
                android.widget.Toast.makeText(context, UiTranslator.translate(failure.message ?: "Could not retry the file", interfaceLanguage), android.widget.Toast.LENGTH_LONG).show()
            }
        },
        message = nearbyState.message, outgoingCount = nearbyState.files.size,
        onSendMore = if (peer != null) ({ showDetails = false; showSender = true }) else null,
        onDisconnect = if (peer != null) ::requestDisconnect else null,
        localName = receiverName,
        peerName = peer?.receiverName ?: nearbyState.receiverName ?: uiText("Kitas telefonas"),
        sessionStartedAtMillis = sessionStartedAtMillis,
        chatMessages = chatState.messages,
        chatSending = chatState.sending,
        chatError = chatState.error,
        bytesPerSecond = activeBytesPerSecond,
        remainingMillis = activeRemainingMillis,
        onSendMessage = if (peer != null) ({ text ->
            runCatching { NearbyTransferController.sendMessage(context, text, receiverName) }
                .onFailure { failure ->
                    val message = nearbyFriendlyError(failure, "Žinutės išsiųsti nepavyko")
                    Toast.makeText(
                        context,
                        UiTranslator.translate(message, interfaceLanguage).ifBlank { chatSendError },
                        Toast.LENGTH_LONG,
                    ).show()
                }
        }) else null,
    )
    if (showHistory) NearbyTransferHistoryDialog(
        sessions = null,
        error = historyError,
        onDismiss = { showHistory = false },
        onClear = NearbyTransferHistoryController::clear,
        onPreview = viewModel::openNearbyTransferEntry,
    )
    if (showGroup) NearbyGroupDialog(
        viewModel = viewModel,
        receiveDirectory = receiveDirectory,
        receiverName = receiverName,
        groupName = groupName,
        onGroupNameChange = onGroupNameChange,
        groupAvatarUri = groupAvatarUri,
        onGroupAvatarChange = onGroupAvatarChange,
        durationMinutes = durationMinutes,
        onDurationMinutesChange = onDurationMinutesChange,
        lanState = lanState,
        onDismiss = { showGroup = false },
        onSendTo = { pairing ->
            groupTarget = pairing
            showGroup = false
            showSender = true
        },
        onSendToMany = { recipients ->
            groupRecipients = recipients
            showGroup = false
            showSender = true
        },
    )
    if (confirmDisconnect) com.affilemanager.app.ui.theme.AfAlertDialog(
        onDismissRequest = { confirmDisconnect = false },
        title = { LText("Atsijungti") },
        text = { LText("Atsijungus nebaigti siuntimai bus atšaukti. Jau gauti failai liks.") },
        confirmButton = { TextButton(onClick = ::disconnect, modifier = Modifier.testTag("nearby_confirm_disconnect")) { LText("Atsijungti") } },
        dismissButton = { TextButton(onClick = { confirmDisconnect = false }) { LText("Atšaukti") } },
    )
}

@Composable
private fun NearbyProgress(state: NearbyTransferState, onCancel: () -> Unit, onOpenDetails: () -> Unit) {
    if (state.status == NearbyTransferStatus.IDLE) return
    val activeFolder = state.files.firstOrNull { it.status == com.affilemanager.app.transfer.TransferFileStatus.TRANSFERRING }
        ?.relativePath?.takeIf { '/' in it }?.substringBefore('/')
        ?: state.files.firstOrNull { it.status == com.affilemanager.app.transfer.TransferFileStatus.WAITING && '/' in it.relativePath }
            ?.relativePath?.substringBefore('/')
    val folderFiles = activeFolder?.let { folder -> state.files.filter { it.relativePath.startsWith("$folder/") } }.orEmpty()
    val folderTotalBytes = folderFiles.sumOf(TransferFileProgress::sizeBytes)
    val folderTransferredBytes = folderFiles.sumOf(TransferFileProgress::transferredBytes)
    val folderCompleted = folderFiles.isNotEmpty() && folderFiles.all {
        it.status == com.affilemanager.app.transfer.TransferFileStatus.COMPLETED
    }
    HorizontalDivider()
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        LText(
            when (state.status) {
                NearbyTransferStatus.STARTING -> "Ruošiamas siuntimas"
                NearbyTransferStatus.RUNNING -> "Siunčiama į ${state.receiverName.orEmpty()}"
                NearbyTransferStatus.COMPLETED -> "Siuntimas baigtas"
                NearbyTransferStatus.CANCELLED -> "Siuntimas atšauktas"
                NearbyTransferStatus.ERROR -> "Siuntimas nepavyko"
                NearbyTransferStatus.IDLE -> ""
            },
            fontWeight = FontWeight.SemiBold,
        )
        if (state.totalBytes > 0) {
            LinearProgressIndicator(
                progress = { (state.sentBytes.toFloat() / state.totalBytes.toFloat()).coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth(),
            )
            LText(
                "${state.completedFiles}/${state.fileCount} · ${FileSystemRules.humanBytes(state.sentBytes)} / ${FileSystemRules.humanBytes(state.totalBytes)}",
                style = MaterialTheme.typography.bodySmall,
            )
            TransferRateAndEta(state.bytesPerSecond, state.remainingMillis)
        } else if (state.isActive()) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }
        state.currentFile?.let { Text(it, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall) }
        if (state.isActive() && folderFiles.isNotEmpty()) {
            LText("Aplankas", style = MaterialTheme.typography.labelSmall)
            Text(activeFolder.orEmpty(), maxLines = 1, overflow = TextOverflow.Ellipsis)
            LinearProgressIndicator(
                progress = {
                    if (folderTotalBytes > 0L) (folderTransferredBytes.toFloat() / folderTotalBytes).coerceIn(0f, 1f)
                    else if (folderCompleted) 1f else 0f
                },
                modifier = Modifier.fillMaxWidth().testTag("nearby_folder_progress"),
            )
        }
        state.message?.let { LText(it, style = MaterialTheme.typography.bodySmall, color = if (state.status == NearbyTransferStatus.ERROR) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant) }
        if (state.isActive()) {
            AfActionRow {
                if (folderFiles.isNotEmpty()) TextButton(onClick = onOpenDetails, modifier = Modifier.testTag("nearby_open_folder_progress")) {
                    Icon(Icons.Rounded.Info, contentDescription = null)
                    LText("Informacija", modifier = Modifier.padding(start = 6.dp))
                }
                TextButton(onClick = onCancel) {
                    Icon(Icons.Rounded.Cancel, contentDescription = null)
                    LText("Atšaukti siuntimą", modifier = Modifier.padding(start = 6.dp))
                }
            }
        } else {
            TextButton(onClick = NearbyTransferController::clearFinished) { LText("Uždaryti būseną") }
        }
    }
}

@Composable
private fun rememberDirectAttempt(): WifiDirectAttempt {
    val context = LocalContext.current
    val owner = remember(context) { WifiDirectAttempt(context) }
    DisposableEffect(owner) { onDispose { owner.cancel() } }
    return owner
}

@Composable
@OptIn(ExperimentalFoundationApi::class)
private fun NearbyGroupDialog(
    receiveDirectory: String,
    receiverName: String,
    groupName: String,
    onGroupNameChange: (String) -> Unit,
    groupAvatarUri: String,
    onGroupAvatarChange: (String) -> Unit,
    durationMinutes: Int,
    onDurationMinutesChange: (Int) -> Unit,
    lanState: LanTransferState,
    onDismiss: () -> Unit,
    onSendTo: (NearbyPairing) -> Unit,
    onSendToMany: (List<NearbyPairing>) -> Unit,
    viewModel: MainViewModel,
    joining: Boolean = false,
    scannedGroup: NearbyScan? = null,
    clearScan: () -> Unit = {},
    attempt: WifiDirectAttempt = rememberDirectAttempt(),
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val passwordField = rememberNearbyPassword(com.affilemanager.app.transfer.NearbyPasswords.Use.GROUP)
    var password by passwordField.input
    var showDiscovery by remember { mutableStateOf(false) }
    var showWifiDiscovery by remember { mutableStateOf(false) }
    var wifiReceiveName by remember { mutableStateOf<String?>(null) }
    val wifiState by WifiDirectController.state.collectAsStateWithLifecycle()
    val groupAvatar by key(groupAvatarUri) {
        produceState<android.graphics.Bitmap?>(null) {
            value = groupAvatarUri.takeIf(String::isNotBlank)?.let { withContext(Dispatchers.IO) { decodeReceiverAvatar(context, it, 1024) } }
        }
    }
    val groupState by NearbyGroupController.state.collectAsStateWithLifecycle()
    val sharingPreferences by viewModel.shareScreenPreferences.collectAsStateWithLifecycle()
    LaunchedEffect(groupAvatar, groupState.status, lanState.receiveSessionId) {
        // A newly opened dialog has not decoded the selected photo yet.
        // Do not clear the live banner or its history thumbnail while waiting.
        if (groupState.status == NearbyGroupStatus.HOSTING && (groupAvatar != null || groupAvatarUri.isBlank())) {
            val sessionId = lanState.receiveSessionId ?: return@LaunchedEffect
            val images = withContext(Dispatchers.Default) {
                com.affilemanager.app.transfer.NearbyGroupBanner.encode(groupAvatar) to com.affilemanager.app.transfer.NearbyGroupBanner.encode(groupAvatar, true)
            }
            LanTransferController.updateGroupBanner(context, sessionId, images.first, images.second)
        }
    }
    val remoteBannerResult by produceState<Result<android.graphics.Bitmap>?>(null, groupState.banner) {
        value = groupState.banner?.let { bytes -> withContext(Dispatchers.IO) { runCatching { com.affilemanager.app.transfer.NearbyGroupBanner.decode(bytes, true) }
        } }
    }
    val membersAtOpen = remember { groupState.members.size }
    var firstMemberOpened by remember { mutableStateOf(false) }
    var showManageDevices by remember { mutableStateOf(false) }
    var selectedRecipients by remember { mutableStateOf(emptySet<NearbyPairing>()) }
    var showInvite by remember { mutableStateOf(false) }
    var pendingRemoval by remember { mutableStateOf<NearbyGroupMember?>(null) }
    var invitePayload by remember { mutableStateOf("") }
    var pendingJoin by remember { mutableStateOf(false) }
    var localScan by remember { mutableStateOf<NearbyScan?>(null) }
    var discoveredGroup by remember { mutableStateOf<com.affilemanager.app.transfer.NearbyDiscoveredDevice?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var chooseAvatarCrop by remember { mutableStateOf(false) }
    var cropAvatarUri by remember { mutableStateOf<android.net.Uri?>(null) }
    val avatarPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) runCatching {
            context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (chooseAvatarCrop) cropAvatarUri = uri else onGroupAvatarChange(uri.toString())
        }.onFailure { error = nearbyFriendlyError(it, "Paveikslėlio atidaryti nepavyko") }
    }
    var qrCaptureFile by remember { mutableStateOf<File?>(null) }
    val active = groupState.status in setOf(NearbyGroupStatus.HOSTING, NearbyGroupStatus.JOINED, NearbyGroupStatus.JOINING)
    val shareInvite = remember(groupState.organizer, groupState.groupName) {
        groupState.organizer?.let { NearbyGroupInvite(it, groupState.groupName.ifBlank { "AF group" }) }
    }
    val groupLink = if (wifiState.isGroupOwner && groupState.status == NearbyGroupStatus.HOSTING)
        shareInvite?.let { WifiDirectController.hostLink(it.organizer.host) } else null
    val qrBitmap by produceState<android.graphics.Bitmap?>(null, shareInvite, groupLink, showInvite) {
        value = null
        if (showInvite) value = shareInvite?.let { withContext(Dispatchers.Default) {
            NearbyQrCode.create(groupLink?.displayPayload(it.encoded()) ?: it.encoded())
        } }
    }
    val parsedInvite = remember(invitePayload) {
        invitePayload.takeIf(String::isNotBlank)?.let { runCatching { NearbyGroupInvite.parse(it) } }
    }
    LaunchedEffect(groupState.status, groupState.members) {
        if (!joining && groupState.status == NearbyGroupStatus.HOSTING && membersAtOpen <= 1 && !firstMemberOpened) {
            val firstPeer = groupState.members.firstOrNull { !it.organizer }
            if (firstPeer != null) {
                firstMemberOpened = true
                onSendTo(firstPeer.pairing)
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose { qrCaptureFile?.delete() }
    }

    val qrCaptureLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { captured ->
        val capture = qrCaptureFile
        qrCaptureFile = null
        if (!captured || capture == null) {
            capture?.delete()
            return@rememberLauncherForActivityResult
        }
        scope.launch {
            error = null
            try {
                withContext(Dispatchers.IO) { runCatching { NearbyScan.parse(NearbyQrCode.decode(capture)) } }
                    .onSuccess { if (it.group != null) localScan = it else error = "Tai nėra AF grupės kodas" }
                    .onFailure { error = "QR kodo nuskaityti nepavyko" }
            } finally { capture.delete() }
        }
    }

    val scanQr: () -> Unit = {
        runCatching {
            val directory = File(context.cacheDir, "qr-scans").apply {
                require(isDirectory || mkdirs()) { "QR nuotraukos vietos sukurti nepavyko" }
            }
            val capture = File(directory, "group-${UUID.randomUUID()}.jpg")
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", capture)
            qrCaptureFile = capture
            qrCaptureLauncher.launch(uri)
        }.onFailure { failure ->
            qrCaptureFile?.delete()
            qrCaptureFile = null
            error = nearbyFriendlyError(failure, "QR skaitytuvas šiame telefone nepasiekiamas")
        }
    }

    fun startOwnGroupReceiver(name: String, bindAddress: String? = null, invitation: NearbyGroupInvite? = null) {
        require(LanTransferController.state.value.status !in setOf(LanTransferStatus.STARTING, LanTransferStatus.RUNNING)) {
            "Pirmiausia sustabdykite kitą bendrinimo sesiją"
        }
        LanTransferController.start(
            context = context,
            rootPath = receiveDirectory,
            durationMinutes = durationMinutes,
            protocol = LanTransferProtocol.WEB,
            groupMode = true,
            receiverName = receiverName,
            groupName = name,
            options = LanTransferOptions(password = if (invitation == null) password else "").validated(LanTransferProtocol.WEB),
            phoneReceiver = true,
            bindAddress = bindAddress,
            joinInvite = invitation,
            receiveConfiguration = com.affilemanager.app.transfer.NearbyReceiveConfiguration.from(viewModel.shareScreenPreferences.value, viewModel.roots.value.map { it.path }),
            groupBanner = if (invitation == null) com.affilemanager.app.transfer.NearbyGroupBanner.encode(groupAvatar) else null,
        )
        if (!passwordField.saved) password = ""
    }

    fun beginGroup() {
        if (!attempt.start()) {
            wifiReceiveName = null
            error = "Wi-Fi Direct šiuo metu užimtas"
        }
    }
    val wifiPermissions = remember { WifiDirectController.requiredPermissions() }
    var permissionAction by remember { mutableStateOf("") }
    val wifiPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { _ ->
        if (WifiDirectController.hasPermission(context)) {
            if (permissionAction == "receive") beginGroup() else showWifiDiscovery = true
        } else { wifiReceiveName = null; error = "Wi-Fi Direct leidimas nesuteiktas" }
    }
    val discoveryPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) showDiscovery = true else error = "Artimų įrenginių leidimas nesuteiktas. Galite nuskaityti QR kodą arba įklijuoti susiejimo kodą."
    }
    LaunchedEffect(wifiReceiveName, wifiState.status, wifiState.groupOwnerAddress) {
        val name = wifiReceiveName ?: return@LaunchedEffect
        if (wifiState.status == WifiDirectStatus.CONNECTED) {
            wifiReceiveName = null
            val address = wifiState.groupOwnerAddress
            if (!wifiState.isGroupOwner || address == null) error = "Wi-Fi Direct gavimo grupės sukurti nepavyko"
            else if (!attempt.current) error = "Wi-Fi Direct šiuo metu užimtas"
            else runCatching {
                startOwnGroupReceiver(name, address)
                attempt.handOff()
            }.onFailure {
                attempt.cancel()
                error = nearbyFriendlyError(it, "Grupės sukurti nepavyko")
            }
        } else if (wifiState.status == WifiDirectStatus.ERROR) {
            wifiReceiveName = null
            error = wifiState.message ?: "Wi-Fi Direct gavimo paleisti nepavyko"
        }
    }

    val retry = groupState.retryListener(lanState, receiveDirectory)
    val canJoin = !pendingJoin && (retry != null || lanState.status !in
        setOf(LanTransferStatus.STARTING, LanTransferStatus.RUNNING))
    fun join(invite: NearbyGroupInvite) {
        if (pendingJoin) return
        error = null
        pendingJoin = true
        scope.launch {
            try {
                val address = NearbyReturnRoute.address(invite.organizer)
                val previous = NearbyGroupController.state.value
                val own = previous.retryListener(LanTransferController.state.value, receiveDirectory)
                if (own != null && own.host == address && previous.organizer?.host == invite.organizer.host &&
                    previous.organizer.port == invite.organizer.port) {
                    NearbyGroupController.join(invite, own)
                } else startOwnGroupReceiver(invite.groupName, address, invite)
                attempt.handOff()
            } catch (failure: Exception) {
                if (failure is kotlinx.coroutines.CancellationException) throw failure
                error = nearbyFriendlyError(failure, "Prisijungti prie grupės nepavyko")
            } finally { pendingJoin = false }
        }
    }
    (localScan ?: scannedGroup)?.let { scan ->
        fun dismissScan() { localScan = null; clearScan() }
        NearbyScanDialog(scan, "Prisijungti", canJoin, ::dismissScan, attempt) {
            dismissScan()
            join(requireNotNull(scan.group))
        }
    }

    if (showDiscovery) NearbyDiscoveryDialog(groupOnly = true, onDismiss = { attempt.cancel(); showDiscovery = false }, onSelect = { device ->
        discoveredGroup = device
        showDiscovery = false
    })
    discoveredGroup?.let { device -> NearbyPrivateCodeDialog(device, onDismiss = { attempt.cancel(); discoveredGroup = null }, onConnect = { peer ->
        device.groupName?.let {
            val invitation = NearbyGroupInvite(peer, it)
            invitePayload = invitation.encoded()
            if (canJoin) join(invitation)
        }
        discoveredGroup = null
    }) }
    if (showWifiDiscovery) WifiDirectDiscoveryDialog(attempt, onDismiss = { showWifiDiscovery = false }, onConnected = {
        showWifiDiscovery = false
        showDiscovery = true
    })
    val groupContent: @Composable () -> Unit = {
        val scrollState = key(active) { rememberScrollState() }
        Column(
            modifier = if (joining) Modifier.fillMaxWidth().testTag("nearby_group_join_form")
                else Modifier.fillMaxSize().verticalScroll(scrollState).padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val memberCount = "${groupState.members.size}/${com.affilemanager.app.transfer.NearbyGroupDirectory.MAX_MEMBERS} dalyvių"
            if (active) {
                remoteBannerResult?.exceptionOrNull()?.let { LText("Grupės paveikslėlio perskaityti nepavyko", color = MaterialTheme.colorScheme.error) }
                (if (groupState.status == NearbyGroupStatus.HOSTING) groupAvatar else remoteBannerResult?.getOrNull())?.let { Image(it.asImageBitmap(), contentDescription = null, contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(MaterialTheme.shapes.large).combinedClickable(
                        onClick = { chooseAvatarCrop = false; avatarPicker.launch(arrayOf("image/*")) },
                        onLongClick = { chooseAvatarCrop = true; avatarPicker.launch(arrayOf("image/*")) })) }
                Text(groupState.groupName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                if (groupState.status == NearbyGroupStatus.HOSTING && lanState.manualPassword) {
                    shareInvite?.organizer?.let { NearbyComparisonLabel(it.code.substringAfterLast('.')) }
                }
                NearbySessionActionButtons("Kopijuoti kvietimą",
                    if (groupState.status == NearbyGroupStatus.HOSTING) "Uždaryti grupę" else "Palikti grupę",
                    copyEnabled = shareInvite != null,
                    onCopy = { shareInvite?.let { invite -> context.getSystemService(ClipboardManager::class.java)
                        .setPrimaryClip(ClipData.newPlainText("AF File Manager group", invite.encoded())) } },
                    onStop = { NearbyGroupController.leave(); LanTransferController.stop(context) },
                    copyTag = "nearby_group_copy", stopTag = "nearby_group_leave")
                NearbyShareActionButton(NearbyShareAction(if (showInvite) "Slėpti" else "Grupės QR kodas",
                    Icons.Rounded.QrCode2, { showInvite = !showInvite }, "nearby_group_add_phone"))
                if (showInvite) qrBitmap?.let { NearbyQrCard(it, "Grupės QR kodas", "nearby_group_qr") }
                if (groupState.status == NearbyGroupStatus.HOSTING) {
                    NearbyShareActionButton(
                        NearbyShareAction("Tvarkyti įrenginius", Icons.Rounded.PhoneAndroid,
                            { showManageDevices = true }, "nearby_group_manage_devices"),
                        supportingLabel = memberCount,
                    )
                }
            } else if (!joining) {
                LText(NEARBY_GROUP_GUIDANCE, style = MaterialTheme.typography.bodySmall)
            }
            if (!joining) NearbyReceiveLocation(viewModel, lanState, showHeading = !active)
            if (!active) {
                if (!joining) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(modifier = Modifier.size(72.dp).clip(CircleShape).combinedClickable(
                        onClick = { chooseAvatarCrop = false; avatarPicker.launch(arrayOf("image/*")) },
                        onLongClickLabel = uiText("Apkirpti paveikslėlį"),
                        onLongClick = { chooseAvatarCrop = true; avatarPicker.launch(arrayOf("image/*")) }).testTag("nearby_group_avatar"), contentAlignment = Alignment.Center) {
                        if (groupAvatar != null) Image(requireNotNull(groupAvatar).asImageBitmap(), contentDescription = uiText("Pasirinkti"),
                            modifier = Modifier.size(64.dp).clip(CircleShape), contentScale = ContentScale.Crop)
                        else Icon(Icons.Rounded.Contacts, contentDescription = uiText("Pasirinkti"), modifier = Modifier.size(42.dp))
                    }
                OutlinedTextField(
                    value = groupName,
                    onValueChange = { onGroupNameChange(it.filterNot(Char::isISOControl).take(NearbyGroupInvite.MAX_GROUP_NAME_LENGTH)) },
                    label = { LText("Grupės pavadinimas") },
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("nearby_group_name"),
                )
                }
                OutlinedTextField(value = password, onValueChange = { password = it.filterNot(Char::isISOControl).take(LanTransferOptions.MAX_PASSWORD_LENGTH) },
                    label = { LText("Laikinas slaptažodis (tuščias = sugeneruotas)") }, visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = passwordKeyboardOptions,
                    enabled = !passwordField.busy, readOnly = passwordField.saved,
                    trailingIcon = { NearbyRememberPassword(passwordField) },
                    singleLine = true, modifier = Modifier.fillMaxWidth().testTag("nearby_group_password"))
                NearbyPasswordFailure(passwordField)
                NearbyDurationControl(durationMinutes, onDurationMinutesChange, "nearby_group_duration")
                NearbyReceiveConcurrency(viewModel, lanState.status !in setOf(LanTransferStatus.STARTING, LanTransferStatus.RUNNING))
                NearbyReceiveModeButtons(
                    onNetwork = {
                        runCatching { startOwnGroupReceiver(groupName.trim().ifBlank { "AF group" }) }
                            .onFailure { error = nearbyFriendlyError(it, "Grupės sukurti nepavyko") }
                    },
                    onWifiDirect = {
                        wifiReceiveName = groupName.trim().ifBlank { "AF group" }
                        permissionAction = "receive"
                        if (WifiDirectController.hasPermission(context)) {
                            runCatching { beginGroup() }.onFailure {
                                wifiReceiveName = null; error = nearbyFriendlyError(it, "Wi-Fi Direct gavimo paleisti nepavyko")
                            }
                        } else wifiPermissionLauncher.launch(wifiPermissions)
                    },
                    enabled = !passwordField.busy && !passwordField.failed &&
                        lanState.status !in setOf(LanTransferStatus.STARTING, LanTransferStatus.RUNNING),
                    networkTag = "nearby_group_host", wifiTag = "nearby_group_receive_wifi_direct",
                )
                NearbyNetworkSettingsButton()
                }
                if (joining) {
                HorizontalDivider()
                LText("Prisijungti prie grupės", fontWeight = FontWeight.SemiBold)
                OutlinedTextField(
                    value = invitePayload,
                    onValueChange = { invitePayload = it.take(NearbyPairing.MAX_PAYLOAD_LENGTH) },
                    label = { LText("Grupės kodas") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth().testTag("nearby_group_pairing_input"),
                    isError = invitePayload.isNotBlank() && parsedInvite?.isFailure == true,
                )
                NearbyPairingActionButtons(
                    onScanQr = scanQr,
                    onFindDevices = {
                        if (Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(context, Manifest.permission.NEARBY_WIFI_DEVICES) == android.content.pm.PackageManager.PERMISSION_GRANTED)
                            showDiscovery = true
                        else discoveryPermissionLauncher.launch(Manifest.permission.NEARBY_WIFI_DEVICES)
                    },
                    onWifiDirect = {
                        permissionAction = "send"
                        if (WifiDirectController.hasPermission(context)) showWifiDiscovery = true else wifiPermissionLauncher.launch(wifiPermissions)
                    },
                    scanTag = "nearby_group_scan_qr", findTag = "nearby_group_find_devices", wifiTag = "nearby_group_find_wifi_direct",
                )
                Button(
                    onClick = { parsedInvite?.getOrNull()?.let(::join) },
                    enabled = parsedInvite?.isSuccess == true && canJoin,
                    modifier = Modifier.fillMaxWidth().testTag("nearby_group_join"),
                ) { LText("Prisijungti") }
                }
            } else {
                when (groupState.status) {
                    NearbyGroupStatus.JOINING -> {
                        CircularProgressIndicator()
                        LText("Jungiamasi prie grupės")
                    }
                    NearbyGroupStatus.JOINED -> LText(memberCount)
                    else -> Unit
                }
                groupState.memberNotice?.let { notice ->
                    LaunchedEffect(notice) {
                        kotlinx.coroutines.delay(4_000)
                        NearbyGroupController.clearMemberNotice(notice)
                    }
                    LText(
                        notice,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Medium,
                    )
                }
                HorizontalDivider()
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    LText("Slėpti savo telefoną šiame sąraše", modifier = Modifier.weight(1f))
                    Switch(sharingPreferences.hideOwnGroupRow, onCheckedChange = { hide -> viewModel.updateShareScreenPreferences { it.copy(hideOwnGroupRow = hide) } },
                        modifier = Modifier.testTag("group_hide_own_row"))
                }
                groupState.members.forEach { member ->
                    val own = member.pairing.host == groupState.ownPairing?.host && member.pairing.port == groupState.ownPairing?.port
                    if (own && sharingPreferences.hideOwnGroupRow) return@forEach
                    Card(modifier = Modifier.fillMaxWidth().testTag("group_member_${member.pairing.host}_${member.pairing.port}")) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(Icons.Rounded.PhoneAndroid, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(member.pairing.receiverName, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                LText(
                                    when {
                                        own -> "Šis telefonas"
                                        member.organizer -> "Organizatorius"
                                        else -> "Dalyvis"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                )
                            }
                            if (!own) Checkbox(
                                checked = member.pairing in selectedRecipients,
                                onCheckedChange = { checked -> selectedRecipients = if (checked) selectedRecipients + member.pairing else selectedRecipients - member.pairing },
                                modifier = Modifier.testTag("group_recipient_${member.pairing.host}"),
                            )
                        }
                    }
                }
                val recipients = groupState.members.map { it.pairing }.filter { it in selectedRecipients && it != groupState.ownPairing }
                Button(onClick = { onSendToMany(recipients) }, enabled = recipients.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth().testTag("nearby_group_send_selected")) {
                    Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = null, modifier = Modifier.padding(end = 6.dp))
                    LText("Siųsti pasirinktiems")
                    Text(" (${recipients.size})")
                }
            }
            if (lanState.status == LanTransferStatus.STARTING || pendingJoin) CircularProgressIndicator()
            if (!active && !pendingJoin && lanState.status == LanTransferStatus.RUNNING) {
                if (retry == null) LText("Pirmiausia sustabdykite kitą bendrinimo sesiją")
                if (lanState.groupMode && groupState.status == NearbyGroupStatus.ERROR) {
                    TextButton(onClick = { LanTransferController.stop(context) },
                        modifier = Modifier.testTag("nearby_group_stop_failed")) { LText("Palikti grupę") }
                }
            }
            if (!active && lanState.status == LanTransferStatus.ERROR) lanState.message?.let {
                LText(it, color = MaterialTheme.colorScheme.error)
            }
            groupState.error?.let { LText(it, color = MaterialTheme.colorScheme.error) }
            error?.let { LText(it, color = MaterialTheme.colorScheme.error) }
            lanState.discoveryError?.let { LText(it, color = MaterialTheme.colorScheme.error) }
        }
    }
    if (!showDiscovery && !showWifiDiscovery) {
        if (joining) groupContent() else AfModalDialog(
            title = "Telefonų grupė", icon = Icons.Rounded.Contacts,
            onDismissRequest = onDismiss, expandedContent = true,
            modifier = Modifier.testTag("nearby_group_dialog"),
            actions = { NearbySetupCloseButton(onDismiss) },
        ) { groupContent() }
    }
    if (showManageDevices && groupState.status == NearbyGroupStatus.HOSTING) {
        AfModalDialog(
            title = "Tvarkyti įrenginius",
            icon = Icons.Rounded.PhoneAndroid,
            onDismissRequest = { showManageDevices = false },
            modifier = Modifier.testTag("nearby_group_devices_dialog"),
            actions = { TextButton(onClick = { showManageDevices = false }) { LText("Uždaryti") } },
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                groupState.members.filterNot(NearbyGroupMember::organizer).forEach { member ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Rounded.PhoneAndroid, contentDescription = null)
                        Text(member.pairing.receiverName, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Switch(
                            checked = !member.messagesBlocked,
                            onCheckedChange = { allowed -> LanTransferController.setGroupMessagesBlocked(context, member.pairing, !allowed) },
                            modifier = Modifier.testTag("nearby_group_messages_${member.pairing.host}"),
                        )
                        IconButton(
                            onClick = { pendingRemoval = member },
                            modifier = Modifier.testTag("nearby_group_remove_${member.pairing.host}"),
                        ) { Icon(Icons.Rounded.DeleteForever, contentDescription = uiText("Pašalinti iš grupės")) }
                    }
                }
                if (groupState.members.size <= 1) LText("Kitų įrenginių dar nėra")
                LText("Jungiklis leidžia arba blokuoja šio telefono žinutes organizatoriui.", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
    pendingRemoval?.let { member ->
        AlertDialog(
            onDismissRequest = { pendingRemoval = null },
            title = { LText("Pašalinti iš grupės?") },
            text = {
                Column {
                    Text(member.pairing.receiverName, fontWeight = FontWeight.SemiBold)
                    LText("Šis ryšys bus pašalintas iš dabartinės grupės sesijos.")
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    LanTransferController.removeGroupMember(context, member.pairing)
                    pendingRemoval = null
                }) { LText("Pašalinti") }
            },
            dismissButton = { TextButton(onClick = { pendingRemoval = null }) { LText("Atšaukti") } },
        )
    }
    cropAvatarUri?.let { com.affilemanager.app.ui.components.ImageCropDialog(it, "group", 16f / 9f,
        onDismiss = { cropAvatarUri = null }, onCropped = { cropped -> cropAvatarUri = null; onGroupAvatarChange(cropped.toString()) }) }
}

@Composable
@OptIn(ExperimentalFoundationApi::class)
private fun NearbyReceiveDialog(
    receiveDirectory: String,
    lanState: LanTransferState,
    receiverName: String,
    onReceiverNameChange: (String) -> Unit,
    shortcutId: Long?,
    onShortcutConsumed: (Long) -> Unit,
    durationMinutes: Int,
    onDurationMinutesChange: (Int) -> Unit,
    receiverAvatarUri: String,
    onReceiverAvatarChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onOpenDetails: () -> Unit,
    viewModel: MainViewModel,
) {
    val context = LocalContext.current
    val pairingCopiedMessage = uiText("Susiejimo kodas nukopijuotas")
    val passwordField = rememberNearbyPassword(com.affilemanager.app.transfer.NearbyPasswords.Use.RECEIVE)
    var password by passwordField.input
    var error by remember { mutableStateOf<String?>(null) }
    var advertisementError by remember { mutableStateOf<String?>(null) }
    val attempt = rememberDirectAttempt()
    var wifiDirectPending by remember { mutableStateOf(false) }
    var chooseAvatarCrop by remember { mutableStateOf(false) }
    var cropAvatarUri by remember { mutableStateOf<android.net.Uri?>(null) }
    val preferences by viewModel.shareScreenPreferences.collectAsStateWithLifecycle()
    val avatar by key(receiverAvatarUri) {
        produceState<android.graphics.Bitmap?>(null) {
            value = receiverAvatarUri.takeIf(String::isNotBlank)?.let { stored ->
                withContext(Dispatchers.IO) { decodeReceiverAvatar(context, stored) }
            }
        }
    }
    val avatarPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) runCatching {
            context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (chooseAvatarCrop) cropAvatarUri = uri else onReceiverAvatarChange(uri.toString())
        }.onFailure { failure -> error = nearbyFriendlyError(failure, "Paveikslėlio atidaryti nepavyko") }
    }
    val wifiDirectState by WifiDirectController.state.collectAsStateWithLifecycle()
    val wifiDirectPermissions = remember { WifiDirectController.requiredPermissions() }
    var wifiDirectPermissionGranted by remember {
        mutableStateOf(WifiDirectController.hasPermission(context))
    }
    var nearbyPermissionGranted by remember {
        mutableStateOf(
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.NEARBY_WIFI_DEVICES) ==
                android.content.pm.PackageManager.PERMISSION_GRANTED,
        )
    }
    val activeWebReceiver = lanState.status == LanTransferStatus.RUNNING &&
        lanState.protocol == LanTransferProtocol.WEB && lanState.phoneReceiver && !lanState.readOnly
    val pairing = remember(lanState.url, lanState.code, receiverName, activeWebReceiver) {
        if (!activeWebReceiver) null else runCatching {
            val uri = URI(lanState.url.orEmpty())
            NearbyPairing.create(uri.host.orEmpty(), uri.port, lanState.code.orEmpty(), receiverName)
        }.getOrNull()
    }
    val receiveLink = if (wifiDirectState.isGroupOwner) pairing?.let { WifiDirectController.hostLink(it.host) } else null
    val qrBitmap by produceState<android.graphics.Bitmap?>(null, pairing, receiveLink) {
        value = null
        value = pairing?.let { withContext(Dispatchers.Default) {
            NearbyQrCode.create(receiveLink?.displayPayload(it.encoded()) ?: it.encoded())
        } }
    }
    val startReceiver: () -> Unit = {
        runCatching {
            val options = LanTransferOptions(password = password, readOnly = false).validated(LanTransferProtocol.WEB)
            LanTransferController.start(context, receiveDirectory, durationMinutes, LanTransferProtocol.WEB, options,
                phoneReceiver = true,
                receiverName = receiverName,
                receiveConfiguration = com.affilemanager.app.transfer.NearbyReceiveConfiguration.from(viewModel.shareScreenPreferences.value, viewModel.roots.value.map { it.path }))
            if (!passwordField.saved) password = ""
            error = null
        }.onFailure { failure ->
            error = nearbyFriendlyError(failure, "Gavimo sesijos paleisti nepavyko")
        }
    }
    val nearbyPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        nearbyPermissionGranted = granted
        if (!granted) advertisementError = "Artimų įrenginių paieška išjungta. QR kodas ir rankinis susiejimas vis tiek veikia."
        startReceiver()
    }
    val startWifiDirectReceiver: () -> Unit = {
        runCatching {
            error = null
            wifiDirectPending = attempt.start()
            if (!wifiDirectPending) error = "Wi-Fi Direct šiuo metu užimtas"
        }.onFailure { failure ->
            wifiDirectPending = false
            error = nearbyFriendlyError(failure, "Wi-Fi Direct gavimo paleisti nepavyko")
        }
    }
    val wifiDirectPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { _ ->
        val granted = WifiDirectController.hasPermission(context)
        wifiDirectPermissionGranted = granted
        if (granted) startWifiDirectReceiver()
        else error = "Wi-Fi Direct leidimas nesuteiktas"
    }
    LaunchedEffect(shortcutId, passwordField.busy) {
        val id = shortcutId ?: return@LaunchedEffect
        if (passwordField.busy) return@LaunchedEffect
        onShortcutConsumed(id)
        if (!passwordField.failed && !wifiDirectPending && wifiDirectState.status in setOf(WifiDirectStatus.IDLE, WifiDirectStatus.ERROR) &&
            lanState.status !in setOf(LanTransferStatus.STARTING, LanTransferStatus.RUNNING) &&
            NearbyTransferController.connection.state.value == null && !NearbyTransferController.state.value.isActive()) {
            if (WifiDirectController.hasPermission(context)) startWifiDirectReceiver()
            else wifiDirectPermissionLauncher.launch(wifiDirectPermissions)
        }
    }
    LaunchedEffect(wifiDirectPending, wifiDirectState.status, wifiDirectState.groupOwnerAddress) {
        if (!wifiDirectPending) return@LaunchedEffect
        when (wifiDirectState.status) {
            WifiDirectStatus.CONNECTED -> {
                val address = wifiDirectState.groupOwnerAddress
                if (!attempt.current || !wifiDirectState.isGroupOwner || address.isNullOrBlank()) {
                    wifiDirectPending = false
                    error = "Wi-Fi Direct gavimo grupės sukurti nepavyko"
                } else {
                    runCatching {
                        val options = LanTransferOptions(password = password, readOnly = false)
                            .validated(LanTransferProtocol.WEB)
                        LanTransferController.start(
                            context,
                            receiveDirectory,
                            durationMinutes,
                            LanTransferProtocol.WEB,
                            options,
                            bindAddress = address,
                            receiveConfiguration = com.affilemanager.app.transfer.NearbyReceiveConfiguration.from(viewModel.shareScreenPreferences.value, viewModel.roots.value.map { it.path }),
                            phoneReceiver = true,
                            receiverName = receiverName,
                        )
                        attempt.handOff()
                        if (!passwordField.saved) password = ""
                        error = null
                        wifiDirectPending = false
                    }.onFailure { failure ->
                        wifiDirectPending = false
                        attempt.cancel()
                        error = nearbyFriendlyError(failure, "Wi-Fi Direct gavimo paleisti nepavyko")
                    }
                }
            }
            WifiDirectStatus.ERROR -> {
                wifiDirectPending = false
                error = wifiDirectState.message ?: "Wi-Fi Direct gavimo paleisti nepavyko"
            }
            else -> Unit
        }
    }
    fun dismissReceiver() {
        attempt.cancel()
        onDismiss()
    }
    val receiverScrollState = key(activeWebReceiver) { rememberScrollState() }

    AfModalDialog(
        title = "Gauti iš kito telefono",
        icon = Icons.Rounded.QrCode2,
        onDismissRequest = ::dismissReceiver,
        expandedContent = true,
        modifier = Modifier.testTag("nearby_receive_dialog"),
        actions = {
            if (lanState.incomingUpload?.files?.isNotEmpty() == true) TextButton(onClick = onOpenDetails) { LText("Failai") }
            NearbySetupCloseButton(::dismissReceiver, Modifier.testTag("nearby_receive_close"))
        },
    ) {
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(receiverScrollState).padding(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (activeWebReceiver) {
                NearbySessionActionButtons("Kopijuoti susiejimo kodą", "Sustabdyti gavimą", pairing != null,
                    onCopy = {
                        pairing?.encoded()?.let { payload ->
                            context.getSystemService(ClipboardManager::class.java)
                                .setPrimaryClip(ClipData.newPlainText("AF File Manager pairing", payload))
                            Toast.makeText(context, pairingCopiedMessage, Toast.LENGTH_SHORT).show()
                        }
                    }, onStop = { LanTransferController.stop(context) },
                    copyTag = "nearby_receive_copy", stopTag = "nearby_receive_stop")
            } else LText("Pirmiausia abu telefonai turi būti tame pačiame privačiame tinkle.")
            NearbyReceiveLocation(viewModel, lanState, showHeading = !activeWebReceiver)
            if (!activeWebReceiver) {
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(modifier = Modifier.size(72.dp).clip(CircleShape).combinedClickable(
                        onClick = { chooseAvatarCrop = false; avatarPicker.launch(arrayOf("image/*")) },
                        onLongClickLabel = uiText("Apkirpti paveikslėlį"),
                        onLongClick = { chooseAvatarCrop = true; avatarPicker.launch(arrayOf("image/*")) }).testTag("nearby_receiver_avatar"), contentAlignment = Alignment.Center) {
                        if (avatar != null) Image(
                            bitmap = requireNotNull(avatar).asImageBitmap(),
                            contentDescription = uiText("Keisti telefono paveikslėlį"),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(64.dp).clip(CircleShape),
                        ) else Icon(Icons.Rounded.PhoneAndroid,
                            contentDescription = uiText("Keisti telefono paveikslėlį"),
                            modifier = Modifier.size(40.dp))
                    }
                    OutlinedTextField(
                        value = receiverName,
                        onValueChange = { value ->
                            onReceiverNameChange(value.filterNot(Char::isISOControl).take(NearbyPairing.MAX_NAME_LENGTH))
                        },
                        label = { LText("Šio telefono vardas") },
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("nearby_receiver_name"),
                    )
                }
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it.filterNot(Char::isISOControl).take(LanTransferOptions.MAX_PASSWORD_LENGTH) },
                    label = { LText("Laikinas kodas (tuščias = sugeneruotas)") },
                    supportingText = { LText("Jei įvedate patys, naudokite bent 8 ženklus.") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = passwordKeyboardOptions,
                    enabled = !passwordField.busy, readOnly = passwordField.saved,
                    singleLine = true,
                    trailingIcon = { NearbyRememberPassword(passwordField) },
                    modifier = Modifier.fillMaxWidth().testTag("nearby_receive_password"),
                )
                NearbyPasswordFailure(passwordField)
                NearbyDurationControl(durationMinutes, onDurationMinutesChange, "nearby_receive_duration")
                NearbyReceiveConcurrency(viewModel, !activeWebReceiver)
                if (avatar != null || preferences.publicPhoto != null) {
                    NearbyProfileConsent(avatar, preferences.publicPhoto != null) { photo ->
                        viewModel.updateShareScreenPreferences {
                            if (it.receiverAvatarUri == receiverAvatarUri) it.copy(publicPhoto = photo) else it
                        }
                    }
                }
                NearbyReceiveModeButtons(
                        onNetwork = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !nearbyPermissionGranted) {
                                nearbyPermissionLauncher.launch(Manifest.permission.NEARBY_WIFI_DEVICES)
                            } else startReceiver()
                        },
                        onWifiDirect = {
                            if (wifiDirectPermissionGranted) startWifiDirectReceiver()
                            else wifiDirectPermissionLauncher.launch(wifiDirectPermissions)
                        },
                        enabled = !passwordField.busy && !passwordField.failed && !wifiDirectPending &&
                            lanState.status !in setOf(LanTransferStatus.STARTING, LanTransferStatus.RUNNING),
                        networkTag = "nearby_receive_network", wifiTag = "nearby_receive_wifi_direct",
                )
                NearbyManufacturerSharingButton(enabled = !wifiDirectPending &&
                    lanState.status !in setOf(LanTransferStatus.STARTING, LanTransferStatus.RUNNING))
                NearbyNetworkSettingsButton()
                LText("5 GHz dažnį galima pasirinkti sistemos nustatymuose tik tada, kai jį palaiko abu telefonai.", style = MaterialTheme.typography.bodySmall)
                LText("Wi-Fi Direct nereikia interneto ar prieigos taško, tačiau naudojamas telefono Wi-Fi ryšys.",
                    style = MaterialTheme.typography.bodySmall)
                error?.let { LText(it, color = MaterialTheme.colorScheme.error) }
                advertisementError?.let { LText(it, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall) }
                lanState.discoveryError?.let { LText(it, color = MaterialTheme.colorScheme.error) }
                if (lanState.status == LanTransferStatus.ERROR) lanState.message?.let { LText(it, color = MaterialTheme.colorScheme.error) }
                if (lanState.status == LanTransferStatus.RUNNING && !activeWebReceiver) {
                    LText("Šiuo metu veikia kita bendrinimo sesija. Ją sustabdykite prieš paleisdami gavimą.", color = MaterialTheme.colorScheme.error)
                }
            } else {
                lanState.discoveryError?.let { LText(it, color = MaterialTheme.colorScheme.error) }
                Text(receiverName, fontWeight = FontWeight.SemiBold, modifier = Modifier.testTag("nearby_receive_session_info"))
                Text(lanState.url.orEmpty(), style = MaterialTheme.typography.bodySmall)
                lanState.code?.let {
                    if (lanState.manualPassword) NearbyComparisonLabel(it.substringAfterLast('.'))
                    else LText("Kodas: $it", fontWeight = FontWeight.Bold)
                }
                lanState.incomingUpload?.let { progress ->
                    LinearProgressIndicator(
                        progress = {
                            if (progress.totalBytes <= 0L) 0f
                            else (progress.receivedBytes.toFloat() / progress.totalBytes.toFloat()).coerceIn(0f, 1f)
                        },
                        modifier = Modifier.fillMaxWidth().testTag("nearby_receive_progress"),
                    )
                    LText(
                        "${progress.currentFileIndex}/${progress.totalFiles} · ${FileSystemRules.humanBytes(progress.receivedBytes)} / ${FileSystemRules.humanBytes(progress.totalBytes)}",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    TransferRateAndEta(progress.bytesPerSecond, progress.remainingMillis)
                    Text(
                        "${progress.currentFile} · ${FileSystemRules.humanBytes(progress.currentFileBytes)} / ${FileSystemRules.humanBytes(progress.currentFileSize)}",
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                qrBitmap?.let { bitmap ->
                    NearbyQrCard(bitmap, "Telefono perdavimo QR kodas", "nearby_receive_qr")
                } ?: CircularProgressIndicator()
            }
        }
    }
    cropAvatarUri?.let { com.affilemanager.app.ui.components.ImageCropDialog(it, "receiver", 1f,
        onDismiss = { cropAvatarUri = null }, onCropped = { cropped -> cropAvatarUri = null; onReceiverAvatarChange(cropped.toString()) }) }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun NearbySendDialog(
    viewModel: MainViewModel,
    incomingShare: IncomingShareUiState?,
    onIncomingShareConsumed: (Long) -> Unit,
    onDismiss: () -> Unit,
    onTransferStarted: () -> Unit = {},
    connectedPairing: NearbyPairing? = null,
    groupRecipients: List<NearbyPairing> = emptyList(),
) {
    val context = LocalContext.current
    val pickerLanguage = LocalConfiguration.current.locales[0].language
    var discoveredReceiver by remember { mutableStateOf<com.affilemanager.app.transfer.NearbyDiscoveredDevice?>(null) }
    val scope = rememberCoroutineScope()
    var step by remember { mutableStateOf(if (incomingShare != null) NearbySendStep.PAIR else NearbySendStep.PICK) }
    var category by remember { mutableStateOf<FileCategory?>(null) }
    var storageScope by remember { mutableStateOf(com.affilemanager.app.data.CategoryStorageScope.ALL) }
    var categoryView by remember { mutableStateOf(com.affilemanager.app.data.CategoryViewMode.FILES) }
    var contactsMode by remember { mutableStateOf(false) }
    val selectedContacts = remember { androidx.compose.runtime.mutableStateMapOf<String, NearbyContact>() }
    var contactsPermissionGranted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) == android.content.pm.PackageManager.PERMISSION_GRANTED)
    }
    var contactsPermissionDenied by remember { mutableStateOf(false) }
    var contactRetryToken by remember { mutableIntStateOf(0) }
    var loading by remember { mutableStateOf(false) }
    var refreshToken by remember { mutableIntStateOf(0) }
    var query by remember { mutableStateOf("") }
    var sortMode by remember { mutableStateOf(SortMode.NAME) }
    var sortDirection by remember { mutableStateOf(SortDirection.ASCENDING) }
    var contacts by remember(query, sortDirection) { mutableStateOf<List<NearbyContact>>(emptyList()) }
    var contactPageIndex by remember(query, sortDirection) { mutableIntStateOf(0) }
    var contactOffsets by remember(query, sortDirection) { mutableStateOf(listOf(0)) }
    var contactNextOffset by remember(query, sortDirection, contactPageIndex) { mutableStateOf<Int?>(null) }
    val contactListState = rememberLazyListState()
    var searchVisible by remember { mutableStateOf(false) }
    var sortMenu by remember { mutableStateOf(false) }
    var pickerMenu by remember { mutableStateOf(false) }
    var filtersVisible by remember { mutableStateOf(true) }
    var includeHidden by remember { mutableStateOf(false) }
    var showSystemApps by remember { mutableStateOf(false) }
    var pickerPreview by remember { mutableStateOf<FileEntry?>(null) }
    var infoTarget by remember { mutableStateOf<FileEntry?>(null) }
    var pageOffset by remember(category, query, sortMode, sortDirection, refreshToken, storageScope, categoryView, showSystemApps) { mutableIntStateOf(0) }
    var nextOffset by remember(category, query, sortMode, sortDirection, refreshToken, storageScope, categoryView, showSystemApps, pageOffset) { mutableStateOf<Int?>(null) }
    // Refresh revalidates this page without blanking its already available rows.
    // A different category/query/order/page still starts with a distinct list.
    var entries by remember(category, query, sortMode, sortDirection, storageScope, categoryView, showSystemApps, pageOffset) { mutableStateOf<List<FileEntry>>(emptyList()) }
    var pageLoading by remember { mutableStateOf(false) }
    var retryToken by remember { mutableIntStateOf(0) }
    // The transfer basket belongs to this dialog, not to its currently visible category or order.
    var selectedEntries by remember { mutableStateOf<Map<String, FileEntry>>(emptyMap()) }
    val selectedPaths = selectedEntries.keys
    val pageListState = rememberLazyListState()
    var openStorage by remember { mutableStateOf(false) }
    var storageStartPath by remember { mutableStateOf<String?>(null) }
    var showNearbyDiscovery by remember { mutableStateOf(false) }
    var showWifiDirectDiscovery by remember { mutableStateOf(false) }
    var pendingDiscovery by remember { mutableStateOf(false) }
    val directAttempt = rememberDirectAttempt()
    var wifiDirectConnected by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var pairingPayload by remember { mutableStateOf(connectedPairing?.encoded().orEmpty()) }
    var scanned by remember { mutableStateOf<NearbyScan?>(null) }
    var prepared by remember { mutableStateOf<PreparedNearbyTransfer?>(null) }
    var startAfterPreparation by remember { mutableStateOf(false) }
    var qrCaptureFile by remember { mutableStateOf<File?>(null) }
    val latestPrepared by rememberUpdatedState(prepared)
    val latestCapture by rememberUpdatedState(qrCaptureFile)
    val transferredOwnership = remember { java.util.concurrent.atomic.AtomicBoolean(false) }
    DisposableEffect(viewModel) {
        onDispose {
            if (!transferredOwnership.get()) latestPrepared?.let(viewModel::discardNearbyTransferSources)
            latestCapture?.delete()
        }
    }

    LaunchedEffect(incomingShare?.requestId) {
        val request = incomingShare ?: return@LaunchedEffect
        startAfterPreparation = false
        pendingDiscovery = false
        prepared?.let(viewModel::discardNearbyTransferSources)
        prepared = null
        step = NearbySendStep.PAIR
        loading = true
        error = null
        try {
            viewModel.prepareNearbyTransferDocuments(request.uris).fold(
                onSuccess = { result ->
                    prepared = result
                    pendingDiscovery = request.entry == NearbyEntry.DISCOVER
                },
                onFailure = { failure -> error = nearbyFriendlyError(failure, "Failų paruošti nepavyko") },
            )
        } finally {
            loading = false
        }
        // Consuming changes this effect's key in the parent. Acknowledge only
        // after the suspension and ownership handoff, otherwise we cancel ourselves.
        onIncomingShareConsumed(request.requestId)
    }

    fun discardAndDismiss() {
        qrCaptureFile?.delete()
        qrCaptureFile = null
        prepared?.let(viewModel::discardNearbyTransferSources)
        prepared = null
        directAttempt.cancel()
        incomingShare?.let { onIncomingShareConsumed(it.requestId) }
        onDismiss()
    }

    val documentsLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        scope.launch {
            loading = true
            error = null
            // ACTION_OPEN_DOCUMENT grants the app direct read access; avoid duplicating a
            // multi-gigabyte video in cache before the actual transfer starts.
            viewModel.prepareNearbyTransferDocuments(uris, copyToPrivateStage = false).fold(
                onSuccess = { result -> prepared = result; step = NearbySendStep.PAIR },
                onFailure = { failure -> error = nearbyFriendlyError(failure, "Failų paruošti nepavyko") },
            )
            loading = false
        }
    }
    val contactPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        contactsPermissionGranted = granted
        contactsPermissionDenied = !granted
        if (granted) contactRetryToken += 1
    }
    val nearbyPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) showNearbyDiscovery = true
        else error = "Artimų įrenginių leidimas nesuteiktas. Galite nuskaityti QR kodą arba įklijuoti susiejimo kodą."
    }
    val wifiDirectPermissions = remember { WifiDirectController.requiredPermissions() }
    val wifiDirectPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { _ ->
        val granted = WifiDirectController.hasPermission(context)
        if (granted) showWifiDirectDiscovery = true
        else error = "Wi-Fi Direct leidimas nesuteiktas"
    }

    LaunchedEffect(pendingDiscovery) {
        if (!pendingDiscovery) return@LaunchedEffect
        pendingDiscovery = false
        if (connectedPairing == null && !NearbyTransferController.state.value.isActive() &&
            LanTransferController.state.value.status !in setOf(LanTransferStatus.STARTING, LanTransferStatus.RUNNING) &&
            WifiDirectController.state.value.status in setOf(WifiDirectStatus.IDLE, WifiDirectStatus.ERROR)) {
            if (WifiDirectController.hasPermission(context)) showWifiDirectDiscovery = true
            else wifiDirectPermissionLauncher.launch(wifiDirectPermissions)
        }
    }

    LaunchedEffect(contactsMode, contactsPermissionGranted, contactRetryToken, contactPageIndex, query, sortDirection) {
        if (!contactsMode || !contactsPermissionGranted) return@LaunchedEffect
        loading = true
        error = null
        try {
            contactListState.requestScrollToItem(0)
            if (query.isNotBlank()) kotlinx.coroutines.delay(180)
            viewModel.loadNearbyContacts(contactOffsets[contactPageIndex], query, sortDirection == SortDirection.DESCENDING).fold(
                onSuccess = { page ->
                    contacts = page.contacts
                    contactNextOffset = page.nextOffset
                },
                onFailure = { failure -> error = nearbyFriendlyError(failure, "Kontaktų sąrašo perskaityti nepavyko") },
            )
        } finally {
            // Changing category cancels this effect; never leave the shared action row disabled.
            loading = false
        }
    }
    val qrCaptureLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { captured ->
        val capture = qrCaptureFile
        qrCaptureFile = null
        if (!captured || capture == null) {
            capture?.delete()
            return@rememberLauncherForActivityResult
        }
        scope.launch {
            loading = true
            error = null
            try {
                withContext(Dispatchers.IO) { runCatching { NearbyScan.parse(NearbyQrCode.decode(capture)) } }
                    .onSuccess { scanned = it }
                    .onFailure { error = "QR kodo nuskaityti nepavyko" }
            } finally { capture.delete(); loading = false }
        }
    }

    LaunchedEffect(category, refreshToken, sortMode, sortDirection, query, pageOffset, retryToken, includeHidden, storageScope, categoryView, showSystemApps) {
        val selectedCategory = category
        if (selectedCategory == null) { pageLoading = false; return@LaunchedEffect }
        pageLoading = true
        error = null
        // The list is not composed while its first page is loading. Do not wait
        // for that layout before requesting the data that makes it visible.
        pageListState.requestScrollToItem(0)
        if (query.isNotBlank()) kotlinx.coroutines.delay(180)
        viewModel.loadNearbyTransferCategoryPage(selectedCategory, pageOffset, sortMode, sortDirection, query,
            forceRefresh = pageOffset == 0, includeHidden = includeHidden,
            storageScope = if (selectedCategory == FileCategory.INSTALLED_APPS) com.affilemanager.app.data.CategoryStorageScope.ALL else storageScope,
            viewMode = if (selectedCategory == FileCategory.INSTALLED_APPS) com.affilemanager.app.data.CategoryViewMode.FILES else categoryView,
            appScope = if (showSystemApps) com.affilemanager.app.data.InstalledAppScope.ALL else com.affilemanager.app.data.InstalledAppScope.USER).fold(
            onSuccess = { entries = it.entries; nextOffset = it.nextOffset },
            onFailure = { failure -> error = nearbyFriendlyError(failure, "Failų sąrašo įkelti nepavyko") },
        )
        pageLoading = false
    }

    val parsedPairing = remember(pairingPayload) {
        pairingPayload.takeIf(String::isNotBlank)?.let { runCatching { NearbyPairing.parse(it) } }
    }
    suspend fun startPreparedTransfer(pairing: NearbyPairing, sources: PreparedNearbyTransfer, recipients: List<NearbyPairing> = groupRecipients) {
        loading = true
        try {
            val preferences = viewModel.shareScreenPreferences.value
            val returnPairing = NearbyTransferController.prepareReturnPairing(
                context = context,
                root = preferences.nearbyReceivePath,
                name = preferences.receiverName,
                peer = pairing,
                durationMinutes = preferences.durationMinutes,
                receiveConfiguration = com.affilemanager.app.transfer.NearbyReceiveConfiguration.from(preferences, viewModel.roots.value.map { it.path }),
            )
            if (recipients.isEmpty()) NearbyTransferController.start(context, pairing, sources, returnPairing)
            else NearbyTransferController.startGroup(context, recipients, sources, returnPairing)
            transferredOwnership.set(true)
            prepared = null
            directAttempt.handOff()
            onTransferStarted()
            onDismiss()
        } catch (failure: Exception) {
            if (failure is kotlinx.coroutines.CancellationException) throw failure
            error = nearbyFriendlyError(failure, "Siuntimo pradėti nepavyko")
        } finally { loading = false }
    }
    LaunchedEffect(prepared, connectedPairing, loading) {
        val pairing = connectedPairing ?: return@LaunchedEffect
        val sources = prepared ?: return@LaunchedEffect
        if (startAfterPreparation && !loading && error == null) {
            startAfterPreparation = false
            // Only an explicit Start action on the picker submits another batch.
            scope.launch { startPreparedTransfer(pairing, sources) }
        }
    }
    val visibleEntries = entries
    val selectablePaths = remember(visibleEntries) {
        visibleEntries.mapTo(linkedSetOf(), FileEntry::absolutePath)
    }
    val allSelectableSelected = selectablePaths.isNotEmpty() && selectablePaths.all(selectedPaths::contains)
    val visibleContacts = contacts
    val visibleContactKeys = remember(visibleContacts) { visibleContacts.mapTo(linkedSetOf(), NearbyContact::lookupKey) }
    val allVisibleContactsSelected = visibleContactKeys.isNotEmpty() && visibleContactKeys.all(selectedContacts::containsKey)
    val selectAllDescription = uiText(
        if (if (contactsMode) allVisibleContactsSelected else allSelectableSelected) "Atžymėti visus" else "Pasirinkti visus",
    )
    val sortDescription = uiText("Rūšiuoti")
    val reverseSortDescription = uiText("Atvirkštinė rūšiavimo tvarka")
    val scanQr: () -> Unit = {
        runCatching {
            val directory = File(context.cacheDir, "qr-scans").apply {
                require(isDirectory || mkdirs()) { "QR nuotraukos vietos sukurti nepavyko" }
            }
            directory.listFiles().orEmpty().asSequence()
                .filter { it.isFile && it.name.startsWith("capture-") && it.extension.equals("jpg", ignoreCase = true) }
                .take(32)
                .forEach(File::delete)
            val capture = File(directory, "capture-${UUID.randomUUID()}.jpg")
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", capture)
            qrCaptureFile = capture
            qrCaptureLauncher.launch(uri)
        }.onFailure { failure ->
            qrCaptureFile?.delete()
            qrCaptureFile = null
            error = nearbyFriendlyError(failure, "QR skaitytuvas šiame telefone nepasiekiamas")
        }
    }

    // Each step is a new form. Retaining the picker window also retains its
    // search focus and compact keyboard scroll offset in the pairing form.
    // The selection and prepared source ownership stay in this outer scope.
    if (!openStorage && !showNearbyDiscovery && !showWifiDirectDiscovery) androidx.compose.runtime.key(step) { AfModalDialog(
        title = if (step == NearbySendStep.PICK) "Pasirinkti siunčiamus failus" else "Susieti gaunantį telefoną",
        subtitle = if (step == NearbySendStep.PAIR) prepared?.let { "Paruošta siųsti: ${it.paths.size}" } else null,
        icon = if (step == NearbySendStep.PICK) Icons.AutoMirrored.Rounded.Send else Icons.Rounded.QrCodeScanner,
        onDismissRequest = ::discardAndDismiss,
        expandedContent = true,
        modifier = Modifier.testTag("nearby_send_dialog"),
        // Resize this keyboard-heavy form on older Android instead of letting
        // the platform pan the entire header and footer outside the display.
        decorFitsSystemWindows = false,
        actions = {
            val formFocus = androidx.compose.ui.platform.LocalFocusManager.current
            val formKeyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
            val backFocus = if (step == NearbySendStep.PAIR)
                rememberDialogInitialFocusTarget()
                else remember { androidx.compose.ui.focus.FocusRequester() }
            fun finishFormInput() {
                // Release the input session through this still-live dialog's
                // token before replacing its window. A new window cannot close
                // the old search field's keyboard reliably on Android 8.
                formFocus.clearFocus(force = true)
                formKeyboard?.hide()
            }
            TextButton(onClick = {
                finishFormInput()
                if (step == NearbySendStep.PAIR && !loading) {
                    prepared?.let(viewModel::discardNearbyTransferSources)
                    prepared = null
                    step = NearbySendStep.PICK
                } else discardAndDismiss()
            }, modifier = Modifier.testTag("nearby_back_or_cancel")
                // Buttons normally decline focus in touch mode. This form's
                // initial non-editing target must accept it in both input modes.
                .focusProperties { canFocus = true }.focusRequester(backFocus)) {
                LText(if (step == NearbySendStep.PAIR && !loading) "Grįžti" else "Atšaukti")
            }
            if (step == NearbySendStep.PICK) {
                Button(
                    onClick = {
                        finishFormInput()
                        startAfterPreparation = connectedPairing != null
                        scope.launch {
                            loading = true
                            error = null
                            val result = when {
                                contactsMode && selectedContacts.isNotEmpty() ->
                                    viewModel.prepareNearbyTransferContacts(selectedContacts.values.toList())
                                !contactsMode && selectedEntries.isNotEmpty() -> viewModel.prepareNearbyTransferEntries(selectedEntries.values)
                                else -> Result.success(PreparedNearbyTransfer.empty())
                            }
                            result.fold(
                                onSuccess = { sources -> prepared = sources; step = NearbySendStep.PAIR },
                                onFailure = { failure -> error = nearbyFriendlyError(failure, "Failų paruošti nepavyko") },
                            )
                            loading = false
                        }
                    },
                    enabled = !loading && !pageLoading,
                    modifier = Modifier.testTag("nearby_continue"),
                ) {
                    val count = if (contactsMode) selectedContacts.size else selectedPaths.size
                    if (connectedPairing != null && count > 0) { LText("Pradėti siuntimą"); Text(" ($count)") }
                    else if (count > 0) LText("Toliau ($count)")
                    else LText("Toliau")
                }
            }
        },
    ) {
        if (step == NearbySendStep.PICK) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                // A keyboard plus wrapped actions can leave less space than
                // the filters and pager alone. Keep the lazy list finite and
                // scroll the compact body instead of giving the results zero height.
                val compactPicker = maxHeight < 240.dp
                val compactScroll = rememberScrollState()
                val controlsHeight = if (compactPicker) 120.dp else (maxHeight - 180.dp).coerceIn(80.dp, 280.dp)
                Column(modifier = Modifier.fillMaxSize()
                    .then(if (compactPicker) Modifier.verticalScroll(compactScroll) else Modifier)
                    .testTag("nearby_picker_body")
                    .padding(horizontal = 14.dp, vertical = 10.dp)) {
                    Column(modifier = Modifier.fillMaxWidth().heightIn(max = controlsHeight).verticalScroll(rememberScrollState())) {
                        if (filtersVisible) {
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            NearbyCategoryChip("Failai", Icons.Rounded.FolderOpen, selected = category == null && !contactsMode) {
                                contactsMode = false
                                category = null
                                storageStartPath = null
                                openStorage = true
                            }
                            NearbyCategoryChip("Nuotraukos", Icons.Rounded.Image, selected = category == FileCategory.IMAGES) { contactsMode = false; category = FileCategory.IMAGES }
                            NearbyCategoryChip("Vaizdo įrašai", Icons.Rounded.VideoFile, selected = category == FileCategory.VIDEOS) { contactsMode = false; category = FileCategory.VIDEOS }
                            NearbyCategoryChip("Muzika", Icons.Rounded.AudioFile, selected = category == FileCategory.AUDIO) { contactsMode = false; category = FileCategory.AUDIO }
                            NearbyCategoryChip("Dokumentai", Icons.Rounded.Description, selected = category == FileCategory.DOCUMENTS) { contactsMode = false; category = FileCategory.DOCUMENTS }
                            NearbyCategoryChip("Archyvai", Icons.Rounded.Archive, selected = category == FileCategory.ARCHIVES) { contactsMode = false; category = FileCategory.ARCHIVES }
                            NearbyCategoryChip("APK", Icons.Rounded.Android, selected = category == FileCategory.APPS) { contactsMode = false; category = FileCategory.APPS }
                            NearbyCategoryChip("Programos", Icons.Rounded.Apps, selected = category == FileCategory.INSTALLED_APPS) { contactsMode = false; category = FileCategory.INSTALLED_APPS }
                            NearbyCategoryChip("Kontaktai", Icons.Rounded.Contacts, selected = contactsMode) {
                                contactsMode = true
                                category = null
                                query = ""
                                error = null
                                if (!contactsPermissionGranted) contactPermissionLauncher.launch(Manifest.permission.READ_CONTACTS)
                            }
                        }
                        }
                        NearbyOpenStorageButton(enabled = !loading,
                            onClick = { storageStartPath = null; openStorage = true },
                            onAndroidPicker = { documentsLauncher.launch(arrayOf("*/*")) })
                        Row(modifier = Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (!contactsMode && category != null && category != FileCategory.INSTALLED_APPS) {
                                CategoryViewScopeSelector(categoryView, storageScope,
                                    onSelect = { scope, mode -> storageScope = scope; categoryView = mode },
                                    modifier = Modifier.weight(1f), tagPrefix = "nearby", compactWhenNarrow = true)
                            } else {
                            LText(
                                if (contactsMode) "Kontaktai" else when (sortMode) {
                                    SortMode.NAME -> "Pavadinimas"
                                    SortMode.MODIFIED -> "Pakeista"
                                    SortMode.SIZE -> "Dydis"
                                    SortMode.TYPE -> "Tipas"
                                },
                                modifier = Modifier.weight(1f),
                                style = MaterialTheme.typography.bodySmall,
                            )
                            }
                            if (searchVisible || featureVisible(OptionalFeature.TOOLBAR_SEARCH)) IconButton(
                                onClick = {
                                    searchVisible = !searchVisible
                                    if (!searchVisible) query = ""
                                },
                                enabled = category != null || contactsMode,
                                modifier = Modifier.testTag("nearby_search_toggle"),
                            ) {
                                Icon(Icons.Rounded.Search, contentDescription = uiText(if (searchVisible) "Slėpti paiešką" else "Ieškoti"))
                            }
                            Box {
                                IconButton(onClick = { pickerMenu = true }, modifier = Modifier.testTag("nearby_picker_menu")) {
                                    Icon(Icons.Rounded.MoreVert, contentDescription = uiText("Daugiau veiksmų"))
                                }
                                DropdownMenu(expanded = pickerMenu, onDismissRequest = { pickerMenu = false }) {
                                    if (!contactsMode && category == FileCategory.INSTALLED_APPS) DropdownMenuItem(
                                        text = { LText("Rodyti sistemines programas") },
                                        leadingIcon = { Checkbox(showSystemApps, onCheckedChange = null) },
                                        onClick = { showSystemApps = !showSystemApps; pickerMenu = false },
                                        modifier = Modifier.testTag("nearby_system_apps"))
                                    if (!contactsMode) DropdownMenuItem(text = { LText("Rodyti paslėptus") },
                                        leadingIcon = { Checkbox(includeHidden, onCheckedChange = null) },
                                        onClick = { includeHidden = !includeHidden; pageOffset = 0; pickerMenu = false }, modifier = Modifier.testTag("nearby_hidden"))
                                    DropdownMenuItem(text = { LText(if (filtersVisible) "Slėpti filtrus" else "Rodyti filtrus") }, leadingIcon = { Icon(Icons.Rounded.FilterAlt, null) }, onClick = {
                                        filtersVisible = !filtersVisible
                                        pickerMenu = false
                                    })
                                    DropdownMenuItem(text = { LText("Rūšiuoti") }, leadingIcon = { Icon(Icons.AutoMirrored.Rounded.Sort, null) }, onClick = {
                                        pickerMenu = false
                                        sortMenu = true
                                    })
                                }
                            }
                            Box {
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .combinedClickable(
                                            onClick = {
                                                sortDirection = if (sortDirection == SortDirection.ASCENDING) {
                                                    SortDirection.DESCENDING
                                                } else SortDirection.ASCENDING
                                            },
                                            onLongClickLabel = sortDescription,
                                            onLongClick = { sortMenu = true },
                                        )
                                        .semantics { contentDescription = reverseSortDescription }
                                        .testTag("nearby_sort_direction"),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(Icons.Rounded.SwapVert, contentDescription = null)
                                }
                                DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                                    (if (contactsMode) listOf(SortMode.NAME to "Pavadinimas") else listOf(
                                        SortMode.NAME to "Pavadinimas",
                                        SortMode.MODIFIED to "Pakeista",
                                        SortMode.SIZE to "Dydis",
                                        SortMode.TYPE to "Tipas",
                                    )).forEach { (mode, label) ->
                                        DropdownMenuItem(
                                            text = { LText(label) },
                                            onClick = { sortMode = mode; sortMenu = false },
                                            leadingIcon = {
                                                if (sortMode == mode) Icon(Icons.Rounded.SwapVert, contentDescription = null)
                                            },
                                            modifier = Modifier.testTag("nearby_sort_$mode"),
                                        )
                                    }
                                }
                            }
                            Checkbox(
                                checked = if (contactsMode) allVisibleContactsSelected else allSelectableSelected,
                                enabled = if (contactsMode) {
                                    contactsPermissionGranted && visibleContactKeys.isNotEmpty() && !loading
                                } else category != null && selectablePaths.isNotEmpty() && !pageLoading,
                                onCheckedChange = {
                                    if (contactsMode) {
                                        if (allVisibleContactsSelected) {
                                            visibleContactKeys.forEach { selectedContacts.remove(it) }
                                        } else if (selectedContacts.size + visibleContactKeys.count { it !in selectedContacts } <= NearbySourcePreparer.MAX_CONTACTS) {
                                            selectedContacts.putAll(visibleContacts.associateBy(NearbyContact::lookupKey))
                                        } else {
                                            error = "Vienu kartu galima siųsti iki ${NearbySourcePreparer.MAX_CONTACTS} kontaktų"
                                        }
                                    } else {
                                        val updated = NearbyPickerSelection.togglePage(selectedEntries, visibleEntries)
                                        if (updated == null) {
                                            error = "Vienu kartu galima siųsti iki ${NearbySourcePreparer.MAX_FILES} failų"
                                        } else {
                                            selectedEntries = updated
                                            error = null
                                        }
                                    }
                                },
                                modifier = Modifier.testTag("nearby_select_all").semantics {
                                    contentDescription = selectAllDescription
                                },
                            )
                        }
                        if (searchVisible) {
                            OutlinedTextField(
                                value = query,
                                onValueChange = { query = it.take(200) },
                                label = { LText(if (contactsMode) "Ieškoti kontaktų" else "Ieškoti šioje kategorijoje") },
                                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().padding(top = 8.dp).testTag("nearby_search"),
                                enabled = category != null || contactsMode,
                            )
                        }
                        LText(
                            if (contactsMode) "Vienu kartu galima siųsti iki ${NearbySourcePreparer.MAX_CONTACTS} kontaktų"
                            else "Vienu kartu galima siųsti iki ${NearbySourcePreparer.MAX_FILES} failų",
                            modifier = Modifier.padding(vertical = 8.dp),
                            style = MaterialTheme.typography.bodySmall,
                        )
                        error?.let {
                            LText(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(vertical = 6.dp))
                            if ((category != null || contactsMode) && !loading && !pageLoading) {
                                TextButton(onClick = {
                                    if (contactsMode) contactRetryToken += 1 else retryToken += 1
                                }) { LText("Bandyti dar kartą") }
                            }
                        }
                    }
                    AfPullToRefresh(
                        isRefreshing = if (contactsMode) loading && contacts.isNotEmpty()
                            else (loading || pageLoading) && visibleEntries.isNotEmpty(),
                        onRefresh = { if (contactsMode) contactRetryToken += 1 else refreshToken += 1 },
                        modifier = Modifier.fillMaxWidth().then(if (compactPicker) Modifier.height(180.dp) else Modifier.weight(1f)),
                        testTag = "pull_to_refresh_nearby_picker",
                    ) {
                        when {
                            contactsMode && !contactsPermissionGranted -> Column(
                                modifier = Modifier.align(Alignment.Center).padding(18.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(Icons.Rounded.Contacts, contentDescription = null, modifier = Modifier.size(60.dp))
                                LText(
                                    if (contactsPermissionDenied) "Kontaktų leidimas nesuteiktas. Failus vis tiek galite siųsti be šio leidimo."
                                    else "Kontaktų leidimas reikalingas tik pasirinktiems kontaktams parodyti ir išsiųsti.",
                                )
                                Button(onClick = { contactPermissionLauncher.launch(Manifest.permission.READ_CONTACTS) }) {
                                    LText("Leisti pasiekti kontaktus")
                                }
                            }
                            contactsMode && visibleContacts.isEmpty() && loading ->
                                CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                            contactsMode && visibleContacts.isEmpty() && error != null -> Unit
                            contactsMode && visibleContacts.isEmpty() ->
                                LText("Atitinkančių kontaktų nerasta", modifier = Modifier.align(Alignment.Center))
                            contactsMode -> LazyColumn(
                                state = contactListState, modifier = Modifier.fillMaxSize().testTag("nearby_contacts"),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                items(visibleContacts, key = NearbyContact::lookupKey) { contact ->
                                    NearbyContactRow(
                                        contact = contact,
                                        selected = contact.lookupKey in selectedContacts,
                                        onToggle = {
                                            if (contact.lookupKey !in selectedContacts && selectedContacts.size >= NearbySourcePreparer.MAX_CONTACTS) {
                                                error = "Vienu kartu galima siųsti iki ${NearbySourcePreparer.MAX_CONTACTS} kontaktų"
                                            } else if (contact.lookupKey in selectedContacts) {
                                                selectedContacts.remove(contact.lookupKey)
                                            } else selectedContacts[contact.lookupKey] = contact
                                        },
                                    )
                                }
                            }
                            category == null && !loading -> Column(
                                modifier = Modifier.align(Alignment.Center),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(Icons.Rounded.Android, contentDescription = null, modifier = Modifier.size(60.dp))
                                LText("Pasirinkite kategoriją arba atverkite Android failų pasirinkimą.")
                                Button(onClick = { documentsLauncher.launch(arrayOf("*/*")) }) { LText("Rinktis failus") }
                            }
                            visibleEntries.isEmpty() && (loading || pageLoading) -> CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                            visibleEntries.isEmpty() && error != null -> Unit
                            visibleEntries.isEmpty() -> LText("Šioje kategorijoje atitinkančių failų nerasta", modifier = Modifier.align(Alignment.Center))
                            else -> LazyColumn(
                                state = pageListState, modifier = Modifier.fillMaxSize().testTag("nearby_page_entries"),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                itemsIndexed(visibleEntries, key = { _, entry -> entry.absolutePath }) { entryIndex, entry ->
                                    val selected = entry.absolutePath in selectedPaths
                                    var entryMenu by remember(entry.absolutePath) { mutableStateOf(false) }
                                    NearbyChoiceRow(
                                        selected = selected,
                                        tag = "nearby_entry_${entry.absolutePath}",
                                        onClick = {
                                            if (entry.isDirectory) {
                                                storageStartPath = entry.absolutePath
                                                openStorage = true
                                            } else if (!selected && selectedPaths.size >= NearbySourcePreparer.MAX_FILES) {
                                                error = "Vienu kartu galima siųsti iki ${NearbySourcePreparer.MAX_FILES} failų"
                                            } else {
                                                selectedEntries = NearbyPickerSelection.toggle(selectedEntries, entry)
                                            }
                                        },
                                        onLongClick = {
                                            if (!selected && selectedPaths.size >= NearbySourcePreparer.MAX_FILES) {
                                                error = "Vienu kartu galima siųsti iki ${NearbySourcePreparer.MAX_FILES} failų"
                                            } else {
                                                selectedEntries = NearbyPickerSelection.toggle(selectedEntries, entry)
                                            }
                                        },
                                    ) {
                                        LocalFileVisual(entry, 46.dp, 46.dp, showThumbnails = true, modifier = Modifier.size(46.dp))
                                        Column(modifier = Modifier.weight(1f).padding(start = 10.dp)) {
                                            Text(
                                                entry.name,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.then(
                                                    if (entryIndex == 0) Modifier.testTag("nearby_first_entry") else Modifier,
                                                ),
                                            )
                                            if (!entry.isDirectory) Text(FileSystemRules.humanBytes(entry.sizeBytes), style = MaterialTheme.typography.bodySmall)
                                        }
                                        if (entry.isDirectory) Checkbox(checked = selected, onCheckedChange = {
                                            if (!selected && selectedPaths.size >= NearbySourcePreparer.MAX_FILES) {
                                                error = "Vienu kartu galima siųsti iki ${NearbySourcePreparer.MAX_FILES} failų"
                                            } else selectedEntries = NearbyPickerSelection.toggle(selectedEntries, entry)
                                        }, modifier = Modifier.testTag("nearby_folder_select_${entry.absolutePath}"))
                                        Box {
                                            IconButton(onClick = { entryMenu = true }) {
                                                Icon(Icons.Rounded.MoreVert, contentDescription = uiText("Daugiau veiksmų"))
                                            }
                                            DropdownMenu(expanded = entryMenu, onDismissRequest = { entryMenu = false }) {
                                                if (!entry.isDirectory) DropdownMenuItem(text = { LText("Peržiūra") }, leadingIcon = { Icon(Icons.Rounded.Visibility, null) }, onClick = { entryMenu = false; pickerPreview = entry })
                                                DropdownMenuItem(text = { LText("Atidaryti aplanką") }, leadingIcon = { Icon(Icons.Rounded.FolderOpen, null) }, onClick = {
                                                    entryMenu = false
                                                    discardAndDismiss()
                                                    viewModel.revealLocalEntry(viewModel.activePanel.value, entry.absolutePath)
                                                })
                                                DropdownMenuItem(text = { LText("Informacija") }, leadingIcon = { Icon(Icons.Rounded.Info, null) }, onClick = { entryMenu = false; infoTarget = entry })
                                                DropdownMenuItem(text = { LText("Bendrinti") }, leadingIcon = { Icon(Icons.Rounded.Share, null) }, onClick = { entryMenu = false; viewModel.shareEntry(entry.absolutePath) })
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    if (contactsMode && contactsPermissionGranted) {
                        NearbyPickerPagination(
                            page = contactPageIndex + 1,
                            previousEnabled = contactPageIndex > 0 && !loading,
                            nextEnabled = contactNextOffset != null && !loading,
                            onPrevious = { contactPageIndex-- },
                            onNext = { contactNextOffset?.let {
                                contactOffsets = contactOffsets.take(contactPageIndex + 1) + it
                                contactPageIndex++
                            } },
                        )
                    } else if (category != null) {
                        NearbyPickerPagination(
                            page = pageOffset / FileCategoryPagingRules.BROWSE_PAGE_ROWS + 1,
                            previousEnabled = pageOffset > 0 && !loading && !pageLoading,
                            nextEnabled = nextOffset != null && !loading && !pageLoading,
                            onPrevious = { pageOffset = (pageOffset - FileCategoryPagingRules.BROWSE_PAGE_ROWS).coerceAtLeast(0) },
                            onNext = { nextOffset?.let { pageOffset = it } },
                        )
                    }
                }
            }
        } else {
            Column(
                modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (loading) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth().testTag("nearby_preparing"))
                    LText("Ruošiamas siuntimas")
                }
                if (connectedPairing == null) {
                    Column(
                        modifier = Modifier.fillMaxWidth().testTag("nearby_pairing_intro"),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        LText("Gaunančiame telefone atverkite „Gauti“, tada nuskaitykite rodomą QR kodą.")
                        LText("Gavimas atgal į pasirinktą aplanką veiks 15 minučių. Atsijungti galima bendrinimo lange.",
                            style = MaterialTheme.typography.bodySmall)
                        LText(NEARBY_GROUP_GUIDANCE, style = MaterialTheme.typography.bodySmall)
                    }
                    OutlinedTextField(
                        value = pairingPayload,
                        onValueChange = { pairingPayload = it.take(NearbyPairing.MAX_PAYLOAD_LENGTH) },
                        label = { LText("Arba įklijuokite susiejimo kodą") },
                        minLines = 2,
                        maxLines = 5,
                        modifier = Modifier.fillMaxWidth().testTag("nearby_pairing_input"),
                        isError = pairingPayload.isNotBlank() && parsedPairing?.isFailure == true,
                    )
                    NearbyPairingActionButtons(
                        onScanQr = scanQr,
                        onFindDevices = {
                            val granted = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                                ContextCompat.checkSelfPermission(context, Manifest.permission.NEARBY_WIFI_DEVICES) ==
                                android.content.pm.PackageManager.PERMISSION_GRANTED
                            if (granted) showNearbyDiscovery = true
                            else nearbyPermissionLauncher.launch(Manifest.permission.NEARBY_WIFI_DEVICES)
                        },
                        onWifiDirect = {
                            if (WifiDirectController.hasPermission(context)) showWifiDirectDiscovery = true
                            else wifiDirectPermissionLauncher.launch(wifiDirectPermissions)
                        },
                    )
                    if (wifiDirectConnected) {
                        LText(
                            "Prisijungta",
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    parsedPairing?.exceptionOrNull()?.message?.let { LText(it, color = MaterialTheme.colorScheme.error) }
                }
                parsedPairing?.getOrNull()?.let { pairing ->
                    LText("Gavėjas: ${pairing.receiverName}", fontWeight = FontWeight.SemiBold)
                    LText("Privatus adresas: ${pairing.host}:${pairing.port}", style = MaterialTheme.typography.bodySmall)
                }
                error?.let { LText(it, color = MaterialTheme.colorScheme.error) }
                Button(
                    onClick = {
                        val pairing = parsedPairing?.getOrNull() ?: return@Button
                        val sources = prepared ?: return@Button
                        scope.launch { startPreparedTransfer(pairing, sources) }
                    },
                    enabled = parsedPairing?.isSuccess == true && prepared != null && !loading,
                    modifier = Modifier.fillMaxWidth().testTag("nearby_start_transfer"),
                ) {
                    LText(
                        if (prepared?.paths?.isEmpty() == true && prepared?.directories?.isEmpty() == true) "Susieti telefonus"
                        else "Pradėti siuntimą",
                    )
                }
                if (connectedPairing == null) {
                    val groupPreferences by viewModel.shareScreenPreferences.collectAsStateWithLifecycle()
                    val groupLanState by LanTransferController.state.collectAsStateWithLifecycle()
                    NearbyGroupDialog(
                        viewModel = viewModel, joining = true, attempt = directAttempt,
                        scannedGroup = scanned?.takeIf { it.group != null }, clearScan = { scanned = null },
                        receiveDirectory = groupPreferences.nearbyReceivePath, receiverName = groupPreferences.receiverName,
                        groupName = groupPreferences.groupName,
                        onGroupNameChange = { name -> viewModel.updateShareScreenPreferences { it.copy(groupName = name) } },
                        groupAvatarUri = groupPreferences.groupAvatarUri,
                        onGroupAvatarChange = { uri -> viewModel.updateShareScreenPreferences { it.copy(groupAvatarUri = uri) } },
                        durationMinutes = groupPreferences.durationMinutes,
                        onDurationMinutesChange = { minutes -> viewModel.updateShareScreenPreferences { it.copy(durationMinutes = minutes) } },
                        lanState = groupLanState, onDismiss = {},
                        onSendTo = { target -> prepared?.takeIf { !loading }?.let { sources -> scope.launch { startPreparedTransfer(target, sources) } } },
                        onSendToMany = { recipients -> prepared?.takeIf { !loading && recipients.isNotEmpty() }?.let { sources ->
                            scope.launch { startPreparedTransfer(recipients.first(), sources, recipients) }
                        } },
                    )
                    NearbyNetworkSettingsButton("Atidaryti Wi-Fi nustatymus")
                }
            }
        }
    }
    }
    infoTarget?.let { entry -> FileInfoDialog(entry = entry, onDismiss = { infoTarget = null }) }
    pickerPreview?.let { com.affilemanager.app.ui.preview.PickerPreviewDialog(it, onClose = { pickerPreview = null }) }

    if (openStorage) {
        val pickerJobs = rememberCoroutineScope()
        var storageFailure by remember { mutableStateOf<String?>(null) }
        LocalUploadDialog(
            initialDirectoryPath = storageStartPath ?: viewModel.activePanelState().path,
            remotePath = "",
            initialEntries = emptyList(),
            initiallySelected = emptySet(),
            loadDirectory = { viewModel.listNearbyPickerDirectory(it) },
            onDismiss = { openStorage = false },
            message = storageFailure,
            confirming = loading,
            onCopy = { paths ->
                startAfterPreparation = connectedPairing != null
                pickerJobs.launch {
                    if (loading) return@launch
                    try {
                        loading = true
                        error = null
                        storageFailure = null
                        viewModel.prepareNearbyTransferPaths(paths, selectedEntries.values).fold(
                            onSuccess = { result ->
                                prepared = result
                                step = NearbySendStep.PAIR
                                openStorage = false
                            },
                            onFailure = { failure -> storageFailure = nearbyFriendlyError(failure, "Failų paruošti nepavyko") },
                        )
                    } finally { loading = false }
                }
            },
            title = "Pasirinkti siunčiamus failus ir aplankus",
            confirmLabel = if (connectedPairing != null) "Pradėti siuntimą" else "Paruošti",
            selectionLimit = NearbySourcePreparer.MAX_FILES,
            storageRoots = viewModel.roots.collectAsStateWithLifecycle().value,
            loadWithHidden = viewModel::listNearbyPickerDirectory,
            loadCategory = viewModel::loadLocalPickerCategory,
            loadRoots = { viewModel.listNearbyPickerDirectory("").map { roots -> roots.map { entry ->
                // OS/provider folder names are data. Translate only AF's own storage labels.
                if (entry.absolutePath.startsWith("content://")) entry
                else entry.copy(name = UiTranslator.translate(entry.name, pickerLanguage))
            } } },
            parentDirectory = viewModel::nearbyPickerParent,
        )
    }
    if (showNearbyDiscovery) {
        NearbyDiscoveryDialog(
            onDismiss = { directAttempt.cancel(); wifiDirectConnected = false; showNearbyDiscovery = false },
            onSelect = { device ->
                discoveredReceiver = device
                error = null
                showNearbyDiscovery = false
            },
        )
    }
    scanned?.takeIf { it.group == null }?.let { scan ->
        val sources = prepared
        val label = if (sources?.paths.isNullOrEmpty() && sources?.directories.isNullOrEmpty()) "Prisijungti"
            else "Pradėti siuntimą"
        NearbyScanDialog(scan, label, sources != null && !loading, { scanned = null }, directAttempt) {
            if (sources != null && !loading) {
                scanned = null
                pairingPayload = scan.pairing.encoded()
                wifiDirectConnected = wifiDirectConnected || scan.link != null
                scope.launch { startPreparedTransfer(scan.pairing, sources) }
            }
        }
    }
    discoveredReceiver?.let { device -> NearbyPrivateCodeDialog(device, onDismiss = {
        directAttempt.cancel(); wifiDirectConnected = false; discoveredReceiver = null
    }, onConnect = { peer ->
        discoveredReceiver = null
        if (device.groupName != null) {
            scanned = NearbyScan(peer, NearbyGroupInvite(peer, device.groupName), null)
        } else {
            pairingPayload = peer.encoded()
            val sources = prepared
            if (sources != null && !loading) { loading = true; scope.launch { startPreparedTransfer(peer, sources) } }
        }
    }) }
    if (showWifiDirectDiscovery) {
        WifiDirectDiscoveryDialog(
            directAttempt,
            onDismiss = { showWifiDirectDiscovery = false },
            onConnected = {
                showWifiDirectDiscovery = false
                wifiDirectConnected = true
                showNearbyDiscovery = true
                error = null
            },
        )
    }
}

/** Narrow/large-text screens keep whole pager labels rather than squeezing the last button. */
@Composable
internal fun NearbyPickerPagination(page: Int, previousEnabled: Boolean, nextEnabled: Boolean,
                                    onPrevious: () -> Unit, onNext: () -> Unit) {
    val previous: @Composable (Modifier) -> Unit = { modifier ->
        TextButton(onClick = onPrevious, enabled = previousEnabled, modifier = modifier.testTag("nearby_previous_page")) {
            LText("Ankstesnis puslapis")
        }
    }
    val next: @Composable (Modifier) -> Unit = { modifier ->
        TextButton(onClick = onNext, enabled = nextEnabled, modifier = modifier.testTag("nearby_next_page")) {
            LText("Kitas puslapis")
        }
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if (maxWidth < 360.dp * LocalDensity.current.fontScale) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    LText("Puslapis", style = MaterialTheme.typography.labelSmall)
                    Text(page.toString())
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    previous(Modifier.weight(1f))
                    next(Modifier.weight(1f))
                }
            }
        } else {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween) {
                previous(Modifier)
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    LText("Puslapis", style = MaterialTheme.typography.labelSmall)
                    Text(page.toString())
                }
                next(Modifier)
            }
        }
    }
}

/** A scan is an invitation, not consent to send. Never store it in saved state, logs or text fields. */
@Composable
internal fun NearbyScanDialog(scan: NearbyScan, action: String, enabled: Boolean,
                              onDismiss: () -> Unit, attempt: WifiDirectAttempt = rememberDirectAttempt(),
                              onReady: () -> Unit) {
    val context = LocalContext.current
    val wifi by WifiDirectController.state.collectAsStateWithLifecycle()
    val link = scan.link
    var waiting by remember(scan) { mutableStateOf(false) }
    var permissionDenied by remember(scan) { mutableStateOf(false) }
    val connected = link == null || WifiDirectController.connectedTo(link, scan.pairing.host)
    val supported = Build.VERSION.SDK_INT >= 29
    val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        permissionDenied = !WifiDirectController.hasPermission(context)
        if (!permissionDenied && link != null && enabled && waiting) waiting = attempt.start { WifiDirectController.connectFromQr(it, link) }
        else waiting = false
    }
    val ready by rememberUpdatedState(onReady)
    LaunchedEffect(wifi.status, waiting, connected, enabled) {
        if (waiting && connected && enabled) {
            waiting = false
            ready()
        } else if (waiting && (wifi.status == WifiDirectStatus.ERROR || !enabled)) waiting = false
    }
    fun cancel() {
        if (waiting) attempt.cancel()
        waiting = false
        onDismiss()
    }
    AlertDialog(
        modifier = Modifier.testTag("nearby_scanned_invite"),
        onDismissRequest = ::cancel,
        title = { LText(if (scan.group != null) "Prisijungti prie grupės" else "Prisijungti") },
        text = {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(scan.group?.groupName ?: scan.pairing.receiverName, maxLines = 2, overflow = TextOverflow.Ellipsis)
                LText("Privatus adresas: ${scan.pairing.host}:${scan.pairing.port}")
                if (link != null) LText("Prisijungti per Wi-Fi Direct")
                if (waiting) LinearProgressIndicator(Modifier.fillMaxWidth())
                val issue = when {
                    !enabled -> "Pirmiausia sustabdykite kitą bendrinimo sesiją"
                    connected -> null
                    permissionDenied -> "Wi-Fi Direct leidimas nesuteiktas"
                    !supported -> "Gaunančiame telefone paleiskite Wi-Fi Direct gavimą, tada pasirinkite jį šiame sąraše."
                    wifi.status == WifiDirectStatus.CONNECTED -> "Wi-Fi Direct šiuo metu užimtas"
                    else -> wifi.message
                }
                issue?.let { LText(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(
                enabled = enabled && !waiting && (connected || (supported && wifi.status in
                    setOf(WifiDirectStatus.IDLE, WifiDirectStatus.ERROR))),
                modifier = Modifier.testTag("nearby_qr_connect"),
                onClick = {
                    if (connected) onReady()
                    else {
                        permissionDenied = false
                        waiting = true
                        if (WifiDirectController.hasPermission(context)) waiting = attempt.start { WifiDirectController.connectFromQr(it, link) }
                        else permissions.launch(WifiDirectController.requiredPermissions())
                    }
                },
            ) { LText(action) }
        },
        dismissButton = { TextButton(onClick = ::cancel) { LText("Atšaukti") } },
    )
}

@Composable
private fun WifiDirectDiscoveryDialog(
    attempt: WifiDirectAttempt,
    onDismiss: () -> Unit,
    onConnected: () -> Unit,
) {
    val context = LocalContext.current
    val state by WifiDirectController.state.collectAsStateWithLifecycle()
    var connectionForwarded by remember { mutableStateOf(false) }

    DisposableEffect(context, attempt) {
        attempt.start(WifiDirectController::discover)
        onDispose { if (!connectionForwarded) attempt.cancel() }
    }
    LaunchedEffect(state.status, state.isGroupOwner) {
        if (!connectionForwarded && attempt.current && state.status == WifiDirectStatus.CONNECTED && !state.isGroupOwner) {
            connectionForwarded = true
            onConnected()
        }
    }

    fun close() {
        attempt.cancel()
        onDismiss()
    }

    AfModalDialog(
        title = "Wi-Fi Direct įrenginiai",
        icon = Icons.Rounded.WifiTethering,
        onDismissRequest = ::close,
        expandedContent = true,
        modifier = Modifier.testTag("wifi_direct_discovery_dialog"),
        actions = {
            TextButton(enabled = state.status != WifiDirectStatus.CONNECTING,
                onClick = { attempt.start(WifiDirectController::discover) }) { LText("Ieškoti dar kartą") }
            TextButton(onClick = ::close) { LText("Uždaryti") }
        },
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (state.status in setOf(WifiDirectStatus.DISCOVERING, WifiDirectStatus.CONNECTING)) {
                item { LinearProgressIndicator(modifier = Modifier.fillMaxWidth()) }
            }
            state.message?.let { message -> item { LText(message, color = MaterialTheme.colorScheme.error) } }
            if (state.message == WifiDirectController.LOCATION_REQUIRED) item {
                TextButton(onClick = {
                    runCatching { context.startActivity(Intent(android.provider.Settings.ACTION_LOCATION_SOURCE_SETTINGS)) }
                }, modifier = Modifier.testTag("wifi_direct_location_settings")) { LText("Nustatymai") }
            }
            if (state.peers.isEmpty() && state.status == WifiDirectStatus.DISCOVERING) {
                item {
                    LText("Gaunančiame telefone paleiskite Wi-Fi Direct gavimą, tada pasirinkite jį šiame sąraše.")
                }
            }
            items(state.peers, key = WifiDirectPeer::address) { peer ->
                Card(
                    onClick = { attempt.start { WifiDirectController.connect(it, peer) } },
                    modifier = Modifier.fillMaxWidth().testTag("wifi_direct_peer"),
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Text(peer.name, fontWeight = FontWeight.SemiBold)
                        LText("Prisijungti", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

@Composable
private fun NearbyDiscoveryDialog(
    onDismiss: () -> Unit,
    onSelect: (com.affilemanager.app.transfer.NearbyDiscoveredDevice) -> Unit,
    groupOnly: Boolean = false,
) {
    val context = LocalContext.current
    val discovery = remember(context) { NearbyDeviceDiscovery(context) }
    val state by discovery.state.collectAsStateWithLifecycle()
    DisposableEffect(discovery) {
        discovery.start()
        onDispose { discovery.close() }
    }
    AfModalDialog(
        title = "Artimi AF įrenginiai",
        icon = Icons.Rounded.PhoneAndroid,
        onDismissRequest = onDismiss,
        expandedContent = true,
        modifier = Modifier.testTag("nearby_discovery_dialog"),
        actions = {
            TextButton(onClick = {
                discovery.stop()
                discovery.start()
            }) { LText("Ieškoti dar kartą") }
            TextButton(onClick = onDismiss) { LText("Uždaryti") }
        },
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (state.searching) item { LinearProgressIndicator(modifier = Modifier.fillMaxWidth()) }
            state.message?.let { message -> item { LText(message, color = MaterialTheme.colorScheme.error) } }
            if (!state.searching && state.devices.isEmpty() && state.message == null) {
                item { LText("Artimų AF įrenginių nerasta. Abiejuose telefonuose įjunkite Wi-Fi ir gavėjo telefone palikite atvertą gavimo langą.") }
            }
            items(state.devices.filter { !groupOnly || it.groupName != null }, key = { it.serviceName }) { device ->
                Card(
                    onClick = { onSelect(device) },
                    modifier = Modifier.fillMaxWidth().testTag("nearby_discovered_device"),
                ) {
                    Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(device.groupName ?: device.receiverName, fontWeight = FontWeight.SemiBold)
                        Text(device.deviceName, style = MaterialTheme.typography.bodySmall)
                        Text("${device.host}:${device.port}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun NearbyComparisonLabel(pin: String) {
    val label = remember(pin) { com.affilemanager.app.transfer.NearbyTls.comparisonLabel(pin) }
    Text("TLS   $label", fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
        style = MaterialTheme.typography.titleMedium.copy(textDirection = androidx.compose.ui.text.style.TextDirection.Ltr),
        modifier = Modifier.testTag("nearby_tls_label"))
}

@Composable
internal fun NearbyPrivateCodeDialog(device: com.affilemanager.app.transfer.NearbyDiscoveredDevice,
                                     onDismiss: () -> Unit, onConnect: (NearbyPairing) -> Unit) {
    var code by remember(device) { mutableStateOf("") }
    val pin = device.certificatePin
    var usePassword by remember(device) { mutableStateOf(pin != null) }
    var confirmedPin by remember(device) { mutableStateOf<String?>(null) }
    val pairing = remember(device, code, usePassword, confirmedPin) {
        runCatching {
            if (usePassword) device.withPassword(code, confirmedPin) else device.withPrivateCode(code)
        }.getOrNull()
    }
    AlertDialog(onDismissRequest = onDismiss, title = { LText("Prisijungti") }, text = {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(device.groupName ?: device.receiverName, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text("${device.host}:${device.port}", style = MaterialTheme.typography.bodySmall)
            OutlinedTextField(value = code, onValueChange = { if (it.length <= NearbyPairing.MAX_PAYLOAD_LENGTH) code = it }, singleLine = true,
                visualTransformation = PasswordVisualTransformation(), keyboardOptions = passwordKeyboardOptions,
                label = { if (usePassword) LText("Slaptažodis") else LText("Prisijungimo kodas") },
                modifier = Modifier.fillMaxWidth().testTag("nearby_private_code"))
            if (pin != null) {
                if (usePassword) {
                    NearbyComparisonLabel(pin)
                    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("nearby_tls_confirm")
                        .toggleable(confirmedPin == pin, role = androidx.compose.ui.semantics.Role.Checkbox) {
                            confirmedPin = if (it) pin else null
                        }, verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = confirmedPin == pin, onCheckedChange = null)
                        Text(com.affilemanager.app.ui.localization.interfaceString(
                            com.affilemanager.app.R.string.nearby_confirm_match), modifier = Modifier.padding(start = 12.dp))
                    }
                }
                TextButton(onClick = { code = ""; confirmedPin = null; usePassword = !usePassword },
                    modifier = Modifier.testTag("nearby_switch_code")) {
                    if (usePassword) LText("Prisijungimo kodas") else LText("Slaptažodis")
                }
            }
        }
    }, confirmButton = { TextButton(enabled = pairing != null, onClick = { pairing?.let(onConnect) },
        modifier = Modifier.testTag("nearby_private_code_connect")) { LText("Prisijungti") } },
        dismissButton = { TextButton(onClick = onDismiss) { LText("Atšaukti") } })
}

@Composable
private fun NearbyCategoryChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        modifier = Modifier.testTag("nearby_category_$label"),
        label = { LText(label) },
        leadingIcon = { Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp)) },
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun NearbyChoiceRow(
    selected: Boolean,
    tag: String,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    androidx.compose.material3.Surface(
        shape = MaterialTheme.shapes.medium,
        color = if (selected) colors.tertiaryContainer else colors.surfaceContainerHighest,
        contentColor = if (selected) colors.onTertiaryContainer else colors.onSurface,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().testTag(tag).semantics { this.selected = selected }
                .combinedClickable(onClick = onClick, onLongClick = onLongClick)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            content = content,
        )
    }
}

@Composable
internal fun NearbyContactRow(
    contact: NearbyContact,
    selected: Boolean,
    onToggle: () -> Unit,
) {
    NearbyChoiceRow(
        selected = selected,
        tag = "nearby_contact_${contact.lookupKey.hashCode()}",
        onClick = onToggle,
        onLongClick = onToggle,
    ) {
        val photo = contact.photoUri
        if (photo == null) {
            Box(modifier = Modifier.size(46.dp), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Contacts, contentDescription = null, modifier = Modifier.size(32.dp))
            }
        } else {
            SafFileVisual(
                entry = SafEntry(
                    uri = photo,
                    name = contact.displayName.ifBlank { "contact" },
                    directory = false,
                    sizeBytes = 0L,
                    modifiedAtMillis = 0L,
                    mimeType = "image/*",
                    kind = EntryKind.IMAGE,
                    canWrite = false,
                ),
                targetWidth = 46.dp,
                targetHeight = 46.dp,
                showThumbnails = true,
                modifier = Modifier.size(46.dp),
            )
        }
        val nameModifier = Modifier.weight(1f).padding(start = 10.dp)
        if (contact.displayName.isBlank()) {
            LText("Kontaktas be vardo", modifier = nameModifier, maxLines = 2, overflow = TextOverflow.Ellipsis)
        } else {
            Text(contact.displayName, modifier = nameModifier, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        if (selected) Icon(Icons.Rounded.Check, contentDescription = null)
    }
}

private fun NearbyTransferState.isActive(): Boolean =
    status == NearbyTransferStatus.STARTING || status == NearbyTransferStatus.RUNNING

internal fun nearbyFileIndexInBatch(files: List<TransferFileProgress>, combinedIndex: Int): Int {
    val selected = files.getOrNull(combinedIndex) ?: return 0
    if (selected.batchId.isBlank()) return 0
    return files.take(combinedIndex + 1).count { it.batchId == selected.batchId }
}

private fun nearbyFriendlyError(failure: Throwable, fallback: String): String = when (failure) {
    is SecurityException -> "Leidimas nesuteiktas"
    // Provider and socket messages are platform/vendor text and cannot be translated reliably.
    // Keep the localized operation context instead of leaking a second interface language.
    is java.io.IOException -> fallback
    is IllegalArgumentException, is IllegalStateException -> failure.message
        ?.takeIf { message ->
            !message.contains("Permission Denial", ignoreCase = true) &&
                !message.contains("requires android.permission", ignoreCase = true)
        }
        ?.take(240)
        ?: fallback
    else -> fallback
}

@Composable
internal fun NearbyProfileConsent(
    avatar: android.graphics.Bitmap?,
    shared: Boolean,
    onChange: (com.affilemanager.app.transfer.NearbyProfilePhoto?) -> Unit,
) {
    val snapshot by key(avatar) {
        produceState<com.affilemanager.app.transfer.NearbyProfilePhoto?>(null) {
            value = avatar?.let { withContext(Dispatchers.Default) { com.affilemanager.app.transfer.NearbyProfilePhoto.share(it) } }
        }
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        val label = uiText("Bendrinti mano nuotrauką su susietais telefonais")
        Text(label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Switch(
            checked = shared, enabled = shared || snapshot != null,
            onCheckedChange = { onChange(if (it) snapshot else null) },
            modifier = Modifier.testTag("nearby_share_profile").semantics { contentDescription = label },
        )
    }
}

internal fun decodeReceiverAvatar(context: Context, storedUri: String, maximumEdge: Int = 256): android.graphics.Bitmap? = runCatching {
    val uri = storedUri.toUri()
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / sample > maximumEdge) sample *= 2
    val options = BitmapFactory.Options().apply { inSampleSize = sample }
    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
}.getOrNull()

private fun vibrateForGroupPairing(context: Context) {
    try {
        val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else context.getSystemService(Vibrator::class.java)
        if (vibrator?.hasVibrator() == true) {
            vibrator.vibrate(VibrationEffect.createOneShot(75L, VibrationEffect.DEFAULT_AMPLITUDE))
        }
    } catch (_: SecurityException) {
        // Devices may disable vibration; pairing itself must remain usable.
    }
}
