package com.affilemanager.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.affilemanager.app.core.FileSystemRules.humanBytes
import com.affilemanager.app.transfer.LanTransferState
import com.affilemanager.app.transfer.LanTransferStatus
import com.affilemanager.app.transfer.NearbyFileChoice
import com.affilemanager.app.transfer.NearbyFilePrompt
import com.affilemanager.app.ui.localization.LText
import com.affilemanager.app.ui.localization.uiText
import com.affilemanager.app.ui.theme.AfAlertDialog
import com.affilemanager.app.ui.theme.AfButton

@Composable
internal fun NearbyFileConflictDialog(state: LanTransferState, unlocked: Boolean) {
    if (!unlocked || !state.phoneReceiver || state.status != LanTransferStatus.RUNNING ||
        state.pendingSenders.isNotEmpty()) return
    val queue = state.fileConflicts ?: return
    key(queue) {
        val current by queue.current.collectAsStateWithLifecycle()
        current?.let { prompt -> key(prompt) { IncomingFileDecision(prompt) } }
    }
}

@Composable
private fun IncomingFileDecision(prompt: NearbyFilePrompt) {
    var name by remember { mutableStateOf(prompt.suggestedName) }
    var confirming by remember { mutableStateOf(false) }
    val valid = prompt.validRename(name)
    val back: () -> Unit = {
        if (confirming) confirming = false else prompt.decide(NearbyFileChoice.Skip)
    }
    AfAlertDialog(
        onDismissRequest = back,
        properties = DialogProperties(dismissOnClickOutside = false),
        title = { LText(when {
            confirming -> "Perrašyti originalą"
            prompt.existingSize != null -> "Toks pavadinimas jau naudojamas"
            else -> "Pabandykite kitą pavadinimą"
        }) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                prompt.sender?.let { Text(uiText("Nuo") + ": " + it) }
                Text(prompt.name, style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.testTag("nearby_conflict_file"))
                Text(prompt.folder, style = MaterialTheme.typography.bodySmall)
                prompt.existingSize?.let { Text(uiText("Esamo failo dydis") + ": " + humanBytes(it)) }
                Text(uiText("Naujas failas") + ": " + humanBytes(prompt.incomingSize))
                if (confirming) {
                    LText("Perrašymas pakeis dabartinį originalą. „Išsaugoti kaip“ paliks abi versijas.")
                } else {
                    OutlinedTextField(
                        value = name, onValueChange = { if (it.length <= 255) name = it },
                        label = { LText("Naujas pavadinimas") }, singleLine = true,
                        isError = !valid, modifier = Modifier.fillMaxWidth().testTag("nearby_conflict_name"),
                    )
                    if (!valid) LText("Pabandykite kitą pavadinimą")
                    if (prompt.canReplace) {
                        TextButton(onClick = { confirming = true },
                            modifier = Modifier.testTag("nearby_conflict_replace")) { LText("Perrašyti originalą") }
                    }
                }
            }
        },
        confirmButton = {
            AfButton(onClick = {
                prompt.decide(if (confirming) NearbyFileChoice.Overwrite else NearbyFileChoice.Rename(name))
            }, enabled = confirming || valid,
                modifier = Modifier.testTag(if (confirming) "nearby_conflict_confirm" else "nearby_conflict_save")) {
                LText(if (confirming) "Perrašyti" else "Išsaugoti kaip")
            }
        },
        dismissButton = {
            TextButton(onClick = back, modifier = Modifier.testTag("nearby_conflict_back")) {
                LText(if (confirming) "Atšaukti" else "Praleisti")
            }
        },
    )
}
