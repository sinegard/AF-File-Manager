package com.affilemanager.app.ui.screens

import androidx.core.net.toUri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.History
import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.clickable
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.affilemanager.app.transfer.NearbyHistoryAvatar
import com.affilemanager.app.transfer.NearbyHistoryStore
import com.affilemanager.app.transfer.NearbyTransferHistoryController
import com.affilemanager.app.ui.localization.uiText
import kotlinx.coroutines.launch
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.affilemanager.app.core.FileSystemRules
import com.affilemanager.app.model.FileEntry
import com.affilemanager.app.transfer.NearbyTransferHistorySession
import com.affilemanager.app.transfer.TransferFileProgress
import com.affilemanager.app.ui.components.AfModalDialog
import com.affilemanager.app.ui.localization.LText
import com.affilemanager.app.ui.localization.rememberLocalizedDateTimeFormat
import com.affilemanager.app.ui.theme.AfAlertDialog as AlertDialog
import com.affilemanager.app.ui.theme.AfButton as Button
import com.affilemanager.app.ui.theme.AfCard as Card
import com.affilemanager.app.ui.theme.AfDropdownMenu as DropdownMenu
import com.affilemanager.app.ui.theme.AfSurface as Surface
import java.text.DateFormat
import java.util.Date
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun NearbyTransferHistoryDialog(
    sessions: List<NearbyTransferHistorySession>?,
    error: String?,
    onDismiss: () -> Unit,
    onClear: () -> Unit,
    onPreview: (FileEntry) -> Unit,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var selectedId by remember { mutableStateOf<String?>(null) }
    var confirmClear by remember { mutableStateOf(false) }
    val history = NearbyTransferHistoryController
    val revision by history.revision.collectAsStateWithLifecycle()
    var listPage by remember { mutableIntStateOf(0) }
    var detailPage by remember { mutableIntStateOf(0) }
    val sessionId = selectedId
    val page = if (sessionId == null) listPage else detailPage
    val loaded by key(sessionId, page) {
        produceState(sessions, sessions, revision) {
            value = sessions ?: history.page(sessionId, page)
        }
    }
    val rows = loaded.orEmpty()
    val visible = rows.take(NearbyHistoryStore.PAGE_SIZE)
    val selected = rows.firstOrNull { it.id == sessionId }
    LaunchedEffect(loaded, sessionId) {
        if (loaded == null) return@LaunchedEffect
        if (sessionId != null && selected == null) selectedId = null
        else if (sessionId == null && listPage > 0 && rows.isEmpty()) listPage = 0
    }

    var avatarId by rememberSaveable { mutableStateOf<String?>(null) }
    var avatarError by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        val id = avatarId
        avatarId = null
        if (id != null && uri != null) scope.launch {
            val small = withContext(Dispatchers.IO) {
                decodeReceiverAvatar(context, uri.toString(), 144)?.let { image ->
                    try { NearbyHistoryAvatar.thumbnail(image) } finally { image.recycle() }
                }
            }
            avatarError = small == null
            if (small != null) history.setAvatar(id, small)
        }
    }
    if (loaded == null) {
        AfModalDialog(title = "Perdavimų istorija", icon = Icons.Rounded.History, onDismissRequest = {
            if (sessionId == null) onDismiss() else selectedId = null
        }, actions = {}) { LinearProgressIndicator(Modifier.fillMaxWidth()) }
        return
    }
    if (selected != null) {
        val availablePaths by produceState<Map<String, String>>(
            initialValue = emptyMap(),
            key1 = selected.id,
            key2 = selected.files,
        ) {
            value = withContext(Dispatchers.IO) {
                selected.files.mapNotNull { historyFile ->
                    val path = historyFile.localPath ?: return@mapNotNull null
                    if (path.startsWith("content://")) return@mapNotNull runCatching {
                        context.contentResolver.openFileDescriptor(path.toUri(), "r")?.use { historyFile.id to path }
                    }.getOrNull()
                    val local = runCatching { File(path).canonicalFile }.getOrNull() ?: return@mapNotNull null
                    if (local.isFile && local.canRead()) historyFile.id to local.absolutePath else null
                }.toMap()
            }
        }
        val outgoing = selected.files.filter { it.outgoing }
        val incoming = selected.files.filterNot { it.outgoing }
        val files = (outgoing + incoming).map { file ->
            TransferFileProgress(
                relativePath = file.relativePath,
                sizeBytes = file.sizeBytes,
                transferredBytes = file.transferredBytes,
                status = file.status,
                localPath = availablePaths[file.id],
                batchId = file.id,
                notAttempted = file.notAttempted,
                savedName = file.savedName,
                senderName = file.senderName,
            )
        }
        val canGoOlder = (detailPage + 1) * NearbyHistoryStore.PAGE_SIZE < selected.storedFileCount + selected.messageCount
        val paged = detailPage > 0 || canGoOlder
        NearbyTransferDetails(
            files = files,
            transferredBytes = files.sumOf(TransferFileProgress::transferredBytes),
            totalBytes = if (paged) files.sumOf(TransferFileProgress::sizeBytes) else selected.totalBytes,
            totalFiles = if (paged) files.size else selected.totalFileCount,
            onPreview = onPreview,
            onDismiss = { selectedId = null },
            message = if (selected.filesTruncated) {
                "Istorijoje išsaugota ${selected.storedFileCount} iš ${selected.totalFileCount} failų įrašų"
            } else null,
            outgoingCount = outgoing.size,
            peerName = selected.peerName.takeIf { selected.groupName == null },
            historyPager = if (!paged) null else ({
                NearbyPickerPagination(detailPage + 1, detailPage > 0, canGoOlder, { detailPage-- }, { detailPage++ })
            }),
            sessionStartedAtMillis = selected.startedAtMillis,
            chatMessages = selected.messages,
            localName = selected.messages.lastOrNull { it.outgoing }?.senderName,
        )
    } else {
        val dateFormat = rememberLocalizedDateTimeFormat(DateFormat.MEDIUM, DateFormat.SHORT)
        AfModalDialog(
            title = "Perdavimų istorija",
            subtitle = "Duomenys saugomi tik šios programos privačioje saugykloje.",
            icon = Icons.Rounded.History,
            onDismissRequest = onDismiss,
            expandedContent = true,
            modifier = Modifier.testTag("nearby_history_dialog"),
            actions = {
                TextButton(
                    onClick = { confirmClear = true },
                    enabled = visible.isNotEmpty(),
                    modifier = Modifier.testTag("nearby_history_clear"),
                ) {
                    Icon(Icons.Rounded.DeleteSweep, contentDescription = null)
                    LText("Išvalyti istoriją", modifier = Modifier.padding(start = 6.dp))
                }
                TextButton(onClick = onDismiss) { LText("Uždaryti") }
            },
        ) {
            Column(Modifier.fillMaxSize()) {
                if (listPage > 0 || rows.size > NearbyHistoryStore.PAGE_SIZE) {
                    NearbyPickerPagination(listPage + 1, listPage > 0, rows.size > NearbyHistoryStore.PAGE_SIZE,
                        { listPage-- }, { listPage++ })
                }
                (error ?: "Paveikslėlio atidaryti nepavyko".takeIf { avatarError })?.let {
                    LText(it, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), color = MaterialTheme.colorScheme.error)
                }
                if (visible.isEmpty()) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        LText("Perdavimų istorija tuščia")
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(visible, key = NearbyTransferHistorySession::id) { session ->
                            Card(onClick = { detailPage = 0; selectedId = session.id }, modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    HistoryAvatar(session,
                                        onChoose = { avatarId = session.id; picker.launch("image/*") },
                                        onRemove = { history.setAvatar(session.id, null) },
                                    )
                                    Column(modifier = Modifier.weight(1f).padding(start = 12.dp)) {
                                        if (session.peerName in setOf("Kitas telefonas", "Other phone")) {
                                            LText("Kitas telefonas", fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        } else {
                                            Text(session.peerName, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                        Text(dateFormat.format(Date(session.startedAtMillis)), style = MaterialTheme.typography.bodySmall)
                                        Text(
                                            "${session.totalFileCount} · ${FileSystemRules.humanBytes(session.totalBytes)} · ${session.messageCount}",
                                            style = MaterialTheme.typography.labelSmall,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { LText("Išvalyti perdavimų istoriją?") },
            text = { LText("Bus pašalinti tik vietiniai istorijos įrašai. Išsiųsti ir gauti failai nebus trinami.") },
            confirmButton = {
                Button(
                    onClick = {
                        confirmClear = false
                        selectedId = null
                        onClear()
                    },
                    modifier = Modifier.testTag("nearby_history_confirm_clear"),
                ) { LText("Išvalyti") }
            },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { LText("Atšaukti") } },
        )
    }
}

@Composable
private fun HistoryAvatar(session: NearbyTransferHistorySession, onChoose: () -> Unit, onRemove: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    val bytes = session.avatar
    val thumbnail by produceState<android.graphics.Bitmap?>(null, bytes) {
        value = bytes?.let { withContext(Dispatchers.Default) { BitmapFactory.decodeByteArray(it, 0, it.size) } }
    }
    val bitmap = thumbnail
    Box {
        Surface(
            modifier = Modifier.size(48.dp).testTag("nearby_history_avatar_${session.id}")
                .clip(CircleShape)
                .clickable(role = Role.Button) { if (bytes == null) onChoose() else menu = true },
            color = MaterialTheme.colorScheme.secondaryContainer, shape = CircleShape,
        ) {
            val label = uiText("Pasirinkti")
            if (bitmap != null) Image(bitmap.asImageBitmap(), contentDescription = label, modifier = Modifier.fillMaxSize())
            else Box(contentAlignment = Alignment.Center, modifier = Modifier.semantics { contentDescription = label }) {
                val name = if (session.peerName in setOf("Kitas telefonas", "Other phone")) uiText("Kitas telefonas") else session.peerName
                Text(NearbyHistoryAvatar.initials(name), style = MaterialTheme.typography.labelLarge, maxLines = 1)
            }
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            DropdownMenuItem(text = { LText("Pasirinkti") }, onClick = { menu = false; onChoose() })
            DropdownMenuItem(text = { LText("Pašalinti") }, onClick = { menu = false; onRemove() })
        }
    }
}
