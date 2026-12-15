package com.affilemanager.app.ui.editor

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import com.affilemanager.app.AFFileManagerApplication
import com.affilemanager.app.core.FileSystemRules
import com.affilemanager.app.editing.EditSessionStore
import com.affilemanager.app.ui.localization.LText
import com.affilemanager.app.ui.theme.AfAlertDialog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Keep recovery private until AF is unlocked, including after returning from the system picker. */
@Composable
internal fun DocumentRecoveryPrompt(unlocked: Boolean, saving: Boolean) {
    val app = LocalContext.current.applicationContext as AFFileManagerApplication
    var offered by remember { mutableStateOf<EditSessionStore.RecoveryCopy?>(null) }
    var deferred by remember { mutableStateOf(emptySet<String>()) }
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    var destination by remember { mutableStateOf<Uri?>(null) }
    var failed by remember { mutableStateOf(false) }
    val create = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) {
        destination = it
        if (it == null) selected = null
    }
    LaunchedEffect(unlocked, saving, deferred, destination) {
        offered = null
        if (!unlocked || saving) return@LaunchedEffect
        val directory = withContext(Dispatchers.IO) { File(app.noBackupFilesDir, "document-recovery") }
        val uri = destination
        try {
            offered = withContext(Dispatchers.IO) {
                if (!directory.exists()) return@withContext null
                val store = app.graph.editSessions
                if (uri != null) {
                    require(uri.scheme == "content")
                    val copy = store.recoveryCopies(directory).single { it.name.substringBefore('.') == selected }
                    store.exportRecovery(directory, copy,
                        read = { requireNotNull(app.contentResolver.openInputStream(uri)) },
                        write = { requireNotNull(app.contentResolver.openOutputStream(uri, "wt")) })
                }
                store.recoveryCopies(directory).firstOrNull { it.name !in deferred }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            failed = true
        } finally {
            if (uri != null) { destination = null; selected = null }
        }
    }
    val copy = offered ?: return
    if (!unlocked || saving || destination != null) return
    val later = { deferred = deferred + copy.name; failed = false }
    AfAlertDialog(onDismissRequest = later,
        title = { LText("Originalas atidarymo metu") },
        text = {
            Column {
                Text(copy.suggestion)
                Text(FileSystemRules.humanBytes(copy.size))
                if (failed) LText("Išsaugoto failo patikra nepavyko", color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                selected = copy.name.substringBefore('.')
                failed = false
                try { create.launch(copy.suggestion) }
                catch (_: android.content.ActivityNotFoundException) { selected = null; failed = true }
            }) { LText("Išsaugoti kaip") }
        },
        dismissButton = { TextButton(onClick = later) { LText("Vėliau") } },
    )
}
