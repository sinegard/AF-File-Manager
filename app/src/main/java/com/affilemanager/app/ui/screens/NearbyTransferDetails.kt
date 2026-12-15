package com.affilemanager.app.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.widget.Toast
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import com.affilemanager.app.ui.theme.AfSurface as Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.affilemanager.app.core.FileSystemRules
import com.affilemanager.app.model.FileEntry
import com.affilemanager.app.transfer.TransferFileProgress
import com.affilemanager.app.transfer.TransferFileStatus
import com.affilemanager.app.transfer.NearbyChatMessage
import com.affilemanager.app.transfer.NearbyChatController
import com.affilemanager.app.transfer.TransferProgressEstimator
import com.affilemanager.app.ui.components.AfModalDialog
import com.affilemanager.app.ui.components.LocalFileVisual
import com.affilemanager.app.ui.components.SafFileVisual
import com.affilemanager.app.ui.localization.LText
import com.affilemanager.app.ui.localization.rememberLocalizedDateTimeFormat
import com.affilemanager.app.ui.localization.uiText
import java.text.DateFormat
import java.util.Date

@Composable
private fun NearbyReceivedVisual(entry: FileEntry, size: Int) {
    if (entry.absolutePath.startsWith("content://")) SafFileVisual(
        com.affilemanager.app.data.SafEntry(entry.absolutePath, entry.name, false, entry.sizeBytes,
            entry.modifiedAtMillis, null, entry.kind, false), size.dp, size.dp, showThumbnails = true,
        modifier = Modifier.size(size.dp))
    else LocalFileVisual(entry, size.dp, size.dp, showThumbnails = entry.absolutePath.isNotEmpty(), modifier = Modifier.size(size.dp))
}

@Composable
internal fun NearbyTransferDetails(
    files: List<TransferFileProgress>,
    transferredBytes: Long,
    totalBytes: Long,
    totalFiles: Int,
    onPreview: (FileEntry) -> Unit,
    onDismiss: () -> Unit,
    onCancel: (() -> Unit)? = null,
    onCancelFile: ((TransferFileProgress, Int) -> Unit)? = null,
    message: String? = null,
    cancelLabel: String = "Atšaukti",
    onSendMore: (() -> Unit)? = null,
    onDisconnect: (() -> Unit)? = null,
    outgoingCount: Int? = null,
    localName: String? = null,
    peerName: String? = null,
    sessionStartedAtMillis: Long? = null,
    historyPager: (@Composable () -> Unit)? = null,
    chatMessages: List<NearbyChatMessage> = emptyList(),
    chatSending: Boolean = false,
    chatError: String? = null,
    onSendMessage: ((String) -> Unit)? = null,
    bytesPerSecond: Long = 0L,
    remainingMillis: Long? = null,
    allowFolderDrilldown: Boolean = true,
    onRetryFile: ((TransferFileProgress, Int) -> Unit)? = null,
) {
    val context = LocalContext.current
    var draft by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    var scrollInitialized by remember { mutableStateOf(false) }
    var previousMessageId by remember { mutableStateOf<String?>(null) }
    var previousFileKey by remember { mutableStateOf<String?>(null) }
    var gridMode by remember { mutableStateOf(false) }
    var previousGridMode by remember { mutableStateOf(false) }
    val copiedMessage = uiText("Žinutė nukopijuota")
    val folders = remember(files, outgoingCount, allowFolderDrilldown) {
        if (!allowFolderDrilldown) emptyList() else nearbyTransferFolders(files, outgoingCount)
    }
    var openedFolder by remember { mutableStateOf<TransferFolderSummary?>(null) }
    openedFolder?.let { folder ->
        val currentIndices = files.indices.filter { index -> folder.matches(files[index], index, outgoingCount) }
        val selectedFiles = currentIndices.map(files::get)
        NearbyTransferDetails(
            files = selectedFiles,
            transferredBytes = selectedFiles.sumOf(TransferFileProgress::transferredBytes),
            totalBytes = selectedFiles.sumOf(TransferFileProgress::sizeBytes), totalFiles = selectedFiles.size,
            onPreview = onPreview, onDismiss = { openedFolder = null },
            onCancelFile = onCancelFile?.let { stop -> ({ file, index -> stop(file, currentIndices[index]) }) },
            onRetryFile = onRetryFile?.let { retry -> ({ file, index -> retry(file, currentIndices[index]) }) },
            outgoingCount = if (folder.incoming) 0 else selectedFiles.size,
            localName = localName, peerName = peerName, message = folder.path,
            allowFolderDrilldown = false,
        )
        return
    }
    val resolvedLocalName = when (localName) {
        null, "Šis telefonas", "This phone" -> uiText("Šis telefonas")
        else -> localName
    }
    val resolvedPeerName = when (peerName) {
        null, "Kitas telefonas", "Other phone" -> uiText("Kitas telefonas")
        else -> peerName
    }
    val focusFileIndex = files.indexOfFirst { it.status == TransferFileStatus.TRANSFERRING }
        .takeIf { it >= 0 }
        ?: files.indexOfLast { it.status == TransferFileStatus.WAITING }.takeIf { it >= 0 }
        ?: files.lastIndex.takeIf { it >= 0 }
    val focusFileKey = focusFileIndex?.let { index ->
        files[index].let { "${it.batchId}:${it.relativePath}:${it.status}" }
    }
    val latestMessageId = chatMessages.lastOrNull()?.id
    val outgoingFileCount = (outgoingCount ?: files.size).coerceIn(0, files.size)
    fun senderAt(index: Int): String = files[index].senderName?.takeIf(String::isNotBlank)
        ?: if (index < outgoingFileCount) resolvedLocalName else resolvedPeerName
    fun startsSender(index: Int): Boolean = index == 0 || index == outgoingFileCount || senderAt(index - 1) != senderAt(index)
    val gridRows = remember(gridMode, files, outgoingFileCount) {
        if (gridMode) nearbyGridRows(files, outgoingFileCount) else emptyList()
    }
    val fileItemCount = if (gridMode) gridRows.size else if (files.isEmpty()) 0 else files.size + 1
    val focusedListIndex = focusFileIndex?.let { index ->
        if (gridMode) gridRows.indexOfFirst { index in it } else index + 1
    }
    LaunchedEffect(latestMessageId, focusFileKey, gridMode) {
        val messageChanged = latestMessageId != null && latestMessageId != previousMessageId
        val fileChanged = focusFileKey != null && focusFileKey != previousFileKey
        val target = when {
            !scrollInitialized && focusedListIndex != null -> focusedListIndex
            !scrollInitialized && latestMessageId != null -> fileItemCount + chatMessages.size
            messageChanged -> fileItemCount + chatMessages.size
            fileChanged || gridMode != previousGridMode -> focusedListIndex
            else -> null
        }
        scrollInitialized = true
        previousMessageId = latestMessageId
        previousFileKey = focusFileKey
        previousGridMode = gridMode
        target?.let { listState.animateScrollToItem(it.coerceAtLeast(0)) }
    }
    AfModalDialog(
        title = "Perdavimas tarp telefonų", icon = Icons.Rounded.PhoneAndroid,
        onDismissRequest = onDismiss, expandedContent = true,
        modifier = Modifier.testTag("nearby_transfer_details"),
        actions = {
            onSendMore?.let { send -> TextButton(onClick = send, modifier = Modifier.testTag("nearby_send_more")) { LText("Siųsti daugiau") } }
            onCancel?.let { cancel -> TextButton(onClick = cancel) { LText(cancelLabel) } }
            onDisconnect?.let { disconnect -> TextButton(onClick = disconnect) { LText("Atsijungti") } }
            TextButton(onClick = onDismiss) { LText("Uždaryti") }
        },
    ) {
        Column(Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 8.dp)) {
            historyPager?.invoke()
            if (sessionStartedAtMillis != null) {
                val dateFormat = rememberLocalizedDateTimeFormat(DateFormat.MEDIUM, DateFormat.SHORT)
                Text(
                    "${files.lastOrNull { !it.senderName.isNullOrBlank() }?.senderName ?: chatMessages.lastOrNull { !it.outgoing }?.senderName ?: resolvedPeerName} · ${dateFormat.format(Date(sessionStartedAtMillis))}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 6.dp),
                )
            }
            if (files.isNotEmpty()) {
                val completed = files.count { it.status == TransferFileStatus.COMPLETED }
                val failed = files.count { it.status == TransferFileStatus.FAILED }
                val cancelled = files.count { it.status == TransferFileStatus.CANCELLED && !it.notAttempted }
                val notSent = files.count { it.notAttempted }
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                ) {
                    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp)) {
                        LText("Perdavimo kvitas", style = MaterialTheme.typography.titleSmall)
                        Row(modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) {
                            ReceiptMetric("Failai", totalFiles, Modifier.weight(1f))
                            ReceiptMetric("Baigta", completed, Modifier.weight(1f))
                            ReceiptMetric("Nepavyko", failed, Modifier.weight(1f))
                            ReceiptMetric("Atšaukta", cancelled, Modifier.weight(1f))
                        }
                        if (notSent > 0) Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
                            ReceiptMetric("Not sent", notSent, Modifier.weight(1f))
                        }
                    }
                }
            }
            LinearProgressIndicator(
                progress = { if (totalBytes > 0) (transferredBytes.toFloat() / totalBytes).coerceIn(0f, 1f)
                    else if (files.isNotEmpty() && files.all { it.status == TransferFileStatus.COMPLETED }) 1f else 0f },
                modifier = Modifier.fillMaxWidth(),
            )
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("${files.count { it.status == TransferFileStatus.COMPLETED }}/$totalFiles · " +
                    "${FileSystemRules.humanBytes(transferredBytes)} / ${FileSystemRules.humanBytes(totalBytes)}",
                    style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f).padding(vertical = 8.dp))
                if (files.isNotEmpty()) IconButton(
                    onClick = { gridMode = !gridMode },
                    modifier = Modifier.testTag("nearby_files_view_toggle"),
                ) {
                    Icon(
                        if (gridMode) Icons.AutoMirrored.Rounded.List else Icons.Rounded.GridView,
                        contentDescription = uiText(if (gridMode) "Rodyti sąrašą" else "Rodyti tinklelį"),
                    )
                }
            }
            TransferRateAndEta(bytesPerSecond, remainingMillis)
            message?.let { LText(it, modifier = Modifier.padding(bottom = 6.dp), style = MaterialTheme.typography.bodySmall) }
            if (folders.isNotEmpty()) LazyRow(
                modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp).testTag("nearby_transfer_folders"),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(folders, key = { "${it.incoming}:${it.batchId}:${it.path}" }) { folder ->
                    val contents = files.filterIndexed { index, file -> folder.matches(file, index, outgoingCount) }
                    val total = contents.sumOf(TransferFileProgress::sizeBytes)
                    val done = contents.sumOf(TransferFileProgress::transferredBytes)
                    Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = RoundedCornerShape(12.dp)) {
                        Column(Modifier.widthIn(min = 160.dp, max = 240.dp).padding(10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.Folder, null)
                                Text(folder.path, modifier = Modifier.padding(start = 6.dp), maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                            LinearProgressIndicator(progress = { if (total > 0) (done.toFloat() / total).coerceIn(0f, 1f) else 0f }, modifier = Modifier.fillMaxWidth())
                            Text("${contents.count { it.status == TransferFileStatus.COMPLETED }}/${contents.size}", style = MaterialTheme.typography.labelSmall)
                            TextButton(onClick = { openedFolder = folder }, modifier = Modifier.testTag("nearby_folder_open_${folder.batchId}")) { LText("Atidaryti") }
                        }
                    }
                }
            }
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxWidth().weight(1f).testTag("nearby_transfer_files"),
            ) {
                if (gridMode) {
                    itemsIndexed(gridRows, key = { _, range -> "grid_${range.first}" }) { _, range ->
                        val incoming = range.first >= outgoingFileCount
                        if (startsSender(range.first)) SenderCapsule(senderAt(range.first), outgoing = !incoming)
                        TransferGridRow(files, range.first, range.last + 1, incoming = incoming,
                            onPreview = onPreview, onCancelFile = onCancelFile, onRetryFile = onRetryFile)
                    }
                } else {
                    if (files.isNotEmpty()) item("sender_header") { SenderCapsule(senderAt(0), outgoing = outgoingFileCount > 0) }
                    itemsIndexed(files, key = { index, file ->
                        val incoming = outgoingCount?.let { index >= it } == true
                        val localIndex = if (incoming) index - requireNotNull(outgoingCount) else index
                        "$incoming:${file.batchId}:$localIndex:${file.relativePath}"
                    }) { index, file ->
                        if (index > 0 && startsSender(index)) SenderCapsule(senderAt(index), outgoing = index < outgoingFileCount)
                        TransferFileRow(
                            file,
                            index,
                            onPreview,
                            outgoingCount?.let { index >= it },
                            onCancelFile?.let { stop -> ({ stop(file, index) }) },
                            onRetry = if (outgoingCount == null || index < outgoingCount) onRetryFile?.let { retry -> ({ retry(file, index) }) } else null,
                        )
                        HorizontalDivider()
                    }
                }
                if (chatMessages.isNotEmpty()) item("message_divider") {
                    LText("Žinutės", style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.padding(top = 14.dp, bottom = 4.dp))
                }
                itemsIndexed(chatMessages, key = { _, chat -> chat.id }) { index, chat ->
                    val prior = chatMessages.getOrNull(index - 1)
                    if (prior?.senderName != chat.senderName || prior.outgoing != chat.outgoing) {
                        SenderCapsule(
                            if (chat.outgoing) resolvedLocalName else chat.senderName.ifBlank { resolvedPeerName },
                            chat.outgoing,
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = if (chat.outgoing) Arrangement.End else Arrangement.Start,
                    ) {
                        Surface(
                            color = if (chat.outgoing) MaterialTheme.colorScheme.primaryContainer
                                else MaterialTheme.colorScheme.surfaceContainerHighest,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .padding(vertical = 3.dp)
                                .widthIn(max = 360.dp)
                                .combinedClickable(
                                    onClick = {},
                                    onLongClick = {
                                        context.getSystemService(ClipboardManager::class.java)
                                            .setPrimaryClip(ClipData.newPlainText(chat.senderName, chat.body))
                                        Toast.makeText(context, copiedMessage, Toast.LENGTH_SHORT).show()
                                    },
                                )
                                .testTag("nearby_chat_message_$index"),
                        ) { Text(chat.body, modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) }
                    }
                }
            }
            chatError?.let { LText(it, color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp)) }
            if (onSendMessage != null) Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { if (it.length <= NearbyChatController.MAX_MESSAGE_CHARACTERS) draft = it },
                    label = { LText("Žinutė") }, maxLines = 3, singleLine = false,
                    modifier = Modifier.weight(1f).testTag("nearby_chat_input"),
                )
                IconButton(
                    onClick = { val text = draft.trim(); if (text.isNotEmpty()) { onSendMessage(text); draft = "" } },
                    enabled = !chatSending && draft.isNotBlank(), modifier = Modifier.testTag("nearby_chat_send"),
                ) { Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = uiText("Siųsti žinutę")) }
            }
        }
    }
}

internal data class TransferFolderSummary(val path: String, val batchId: String, val incoming: Boolean) {
    fun matches(file: TransferFileProgress, index: Int, outgoingCount: Int?): Boolean =
        file.batchId == batchId && file.relativePath.startsWith("$path/") &&
            (outgoingCount?.let { index >= it } == true) == incoming
}

internal fun nearbyTransferFolders(files: List<TransferFileProgress>, outgoingCount: Int?): List<TransferFolderSummary> =
    files.mapIndexedNotNull { index, file ->
        file.relativePath.substringBefore('/', "").takeIf(String::isNotBlank)?.let {
            TransferFolderSummary(it, file.batchId, outgoingCount?.let { count -> index >= count } == true)
        }
    }.distinct()

@Composable
private fun ReceiptMetric(label: String, value: Int, modifier: Modifier = Modifier) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value.toString(), style = MaterialTheme.typography.titleMedium)
        LText(label, style = MaterialTheme.typography.labelSmall, maxLines = 1)
    }
}

/** Never put two senders under the same grid heading. Indices stay in the original file order. */
internal fun nearbyGridRows(files: List<TransferFileProgress>, outgoing: Int): List<IntRange> = buildList {
    var start = 0
    while (start < files.size) {
        var end = start + 1
        val limit = minOf(start + 4, if (start < outgoing) outgoing else files.size)
        while (end < limit && files[start].senderName == files[end].senderName) end++
        add(start until end)
        start = end
    }
}

@Composable
private fun SenderCapsule(name: String, outgoing: Boolean) {
    Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 3.dp),
        horizontalArrangement = if (outgoing) Arrangement.End else Arrangement.Start) {
        Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = RoundedCornerShape(50)) {
            Text(name, style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp))
        }
    }
}

@Composable
private fun TransferGridRow(
    files: List<TransferFileProgress>,
    start: Int,
    endExclusive: Int,
    incoming: Boolean,
    onPreview: (FileEntry) -> Unit,
    onCancelFile: ((TransferFileProgress, Int) -> Unit)?,
    onRetryFile: ((TransferFileProgress, Int) -> Unit)?,
) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        for (index in start until endExclusive) {
            val file = files[index]
            TransferGridFileCard(file, index, incoming, onPreview,
                onCancelFile?.let { stop -> ({ stop(file, index) }) }, Modifier.weight(1f),
                onRetry = if (!incoming) onRetryFile?.let { retry -> ({ retry(file, index) }) } else null)
        }
        repeat(4 - (endExclusive - start)) { Spacer(Modifier.weight(1f)) }
    }
}

@Composable
private fun TransferGridFileCard(
    file: TransferFileProgress,
    index: Int,
    incoming: Boolean,
    onPreview: (FileEntry) -> Unit,
    onStop: (() -> Unit)?,
    modifier: Modifier,
    onRetry: (() -> Unit)? = null,
) {
    val entry = remember(file.localPath, file.name, file.sizeBytes, file.modifiedAtMillis) {
        FileEntry(file.localPath.orEmpty(), file.savedName ?: file.localPath?.takeUnless { it.startsWith("content://") }?.let { java.io.File(it).name } ?: file.name,
            FileSystemRules.detectKind(file.name, null), file.sizeBytes, file.modifiedAtMillis,
            false, true, false)
    }
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(12.dp),
        modifier = modifier.padding(vertical = 3.dp).testTag("nearby_transfer_file_$index"),
    ) {
        Column(Modifier.fillMaxWidth().padding(4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            NearbyReceivedVisual(entry, 44)
            Text(entry.name, maxLines = 2, overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.labelSmall)
            LText(if (incoming) "Gaunami failai" else "Siunčiami failai",
                maxLines = 1, style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            file.failure?.let { Text(it.code, style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error) }
            LinearProgressIndicator(
                progress = { if (file.sizeBytes > 0) (file.transferredBytes.toFloat() / file.sizeBytes).coerceIn(0f, 1f)
                    else if (file.status == TransferFileStatus.COMPLETED) 1f else 0f },
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            )
            when {
                onRetry != null && !file.retrySubmitted && file.status in setOf(TransferFileStatus.FAILED, TransferFileStatus.CANCELLED) ->
                    IconButton(onClick = onRetry, modifier = Modifier.size(36.dp).testTag("nearby_transfer_retry_$index")) {
                        Icon(Icons.Rounded.Refresh, contentDescription = uiText("Bandyti dar kartą"), modifier = Modifier.size(18.dp))
                    }
                file.status == TransferFileStatus.COMPLETED && file.localPath != null ->
                    IconButton(onClick = { onPreview(entry) }, modifier = Modifier.size(36.dp)
                        .testTag("nearby_transfer_preview_$index")) {
                        Icon(Icons.AutoMirrored.Rounded.OpenInNew,
                            contentDescription = uiText("Atidaryti"), modifier = Modifier.size(18.dp))
                    }
                file.batchId.isNotBlank() &&
                    file.status in setOf(TransferFileStatus.WAITING, TransferFileStatus.TRANSFERRING) &&
                    onStop != null ->
                    IconButton(onClick = onStop, modifier = Modifier.size(36.dp)
                        .testTag("nearby_transfer_stop_$index")) {
                        Icon(Icons.Rounded.Cancel, contentDescription = uiText("Sustabdyti siuntimą"),
                            tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                    }
            }
        }
    }
}

@Composable
private fun TransferFileRow(
    file: TransferFileProgress,
    index: Int,
    onPreview: (FileEntry) -> Unit,
    incoming: Boolean? = null,
    onStop: (() -> Unit)? = null,
    onRetry: (() -> Unit)? = null,
) {
    // Pure metadata mapping, no filesystem stat or decoding on the UI thread.
    val entry = remember(file.localPath, file.relativePath, file.sizeBytes, file.modifiedAtMillis) {
        val visibleName = file.savedName ?: file.localPath?.takeUnless { it.startsWith("content://") }?.let { java.io.File(it).name } ?: file.name
        FileEntry(file.localPath.orEmpty(), visibleName, FileSystemRules.detectKind(file.name, null),
            file.sizeBytes, file.modifiedAtMillis, false, true, false)
    }
    val visiblePath = file.relativePath.substringBeforeLast('/', "").takeIf(String::isNotEmpty)
        ?.let { "$it/${entry.name}" } ?: entry.name
    val status = if (file.notAttempted) "Not sent" else when (file.status) {
        TransferFileStatus.WAITING -> "Eilėje"
        TransferFileStatus.TRANSFERRING -> "Vykdoma"
        TransferFileStatus.COMPLETED -> "Baigta"
        TransferFileStatus.FAILED -> "Nepavyko"
        TransferFileStatus.CANCELLED -> "Atšaukta"
    }
    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp).testTag("nearby_transfer_file_$index"),
        verticalAlignment = Alignment.CenterVertically) {
        NearbyReceivedVisual(entry, 48)
        Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
            incoming?.let { LText(if (it) "Gaunami failai" else "Siunčiami failai", style = MaterialTheme.typography.labelSmall) }
            Text(entry.name, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(visiblePath, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelSmall)
            Text("${FileSystemRules.humanBytes(file.transferredBytes)} / ${FileSystemRules.humanBytes(file.sizeBytes)}",
                style = MaterialTheme.typography.bodySmall)
            LText(status, style = MaterialTheme.typography.labelSmall,
                color = if (file.status == TransferFileStatus.FAILED) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
            file.failure?.let { Text(it.code, style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error) }
            LinearProgressIndicator(
                progress = { if (file.sizeBytes > 0) (file.transferredBytes.toFloat() / file.sizeBytes).coerceIn(0f, 1f)
                    else if (file.status == TransferFileStatus.COMPLETED) 1f else 0f },
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            )
        }
        if (onRetry != null && !file.retrySubmitted && file.status in setOf(TransferFileStatus.FAILED, TransferFileStatus.CANCELLED)) {
            IconButton(onClick = onRetry, modifier = Modifier.testTag("nearby_transfer_retry_$index")) {
                Icon(Icons.Rounded.Refresh, contentDescription = uiText("Bandyti dar kartą"))
            }
        } else if (file.status == TransferFileStatus.COMPLETED && file.localPath != null) {
            TextButton(
                onClick = { onPreview(entry) },
                modifier = Modifier.testTag("nearby_transfer_preview_$index"),
            ) { LText("Atidaryti", maxLines = 1) }
        } else if (
            file.batchId.isNotBlank() &&
            file.status in setOf(TransferFileStatus.WAITING, TransferFileStatus.TRANSFERRING) &&
            onStop != null
        ) {
            IconButton(onClick = onStop, modifier = Modifier.testTag("nearby_transfer_stop_$index")) {
                Icon(Icons.Rounded.Cancel, contentDescription = uiText("Sustabdyti siuntimą"), tint = MaterialTheme.colorScheme.error)
            }
        }
    }
}

@Composable
internal fun TransferRateAndEta(bytesPerSecond: Long, remainingMillis: Long?) {
    if (bytesPerSecond <= 0L || remainingMillis == null) return
    LText(
        "${FileSystemRules.humanBytes(bytesPerSecond)}/s · liko apie ${TransferProgressEstimator.remainingSeconds(remainingMillis)}s",
        style = MaterialTheme.typography.bodySmall,
        modifier = Modifier.testTag("transfer_rate_eta"),
    )
}
