package com.affilemanager.app.ui.screens

import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import com.affilemanager.app.ui.localization.interfaceString
import androidx.compose.ui.unit.dp
import com.affilemanager.app.AFFileManagerApplication
import com.affilemanager.app.R
import com.affilemanager.app.transfer.NearbyPasswords
import com.affilemanager.app.transfer.validateRequestedSecret
import com.affilemanager.app.ui.localization.LText
import kotlinx.coroutines.*

internal class NearbyPasswordField(
    private val store: NearbyPasswords,
    val use: NearbyPasswords.Use,
    private val scope: CoroutineScope,
) {
    // Never use saved instance state for either the input or the decrypted value.
    val input = mutableStateOf("")
    var busy by mutableStateOf(true)
        private set
    var saved by mutableStateOf(false)
        private set
    var failed by mutableStateOf(false)
        private set

    suspend fun load() = update { store.read(use) }

    fun toggle(remember: Boolean) {
        if (busy) return
        val manual = input.value
        busy = true
        scope.launch {
            update {
                if (remember) {
                    store.save(use, manual)
                    manual
                } else {
                    store.forget(use)
                    null
                }
            }
        }
    }

    private suspend fun update(operation: () -> String?) {
        try {
            val value = withContext(Dispatchers.IO) { operation() }
            input.value = value.orEmpty()
            saved = value != null
            failed = false
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // An unreadable record must be explicitly forgotten, not silently replaced.
            input.value = ""
            saved = true
            failed = true
        } finally {
            busy = false
        }
    }
}

@Composable
internal fun rememberNearbyPassword(use: NearbyPasswords.Use): NearbyPasswordField {
    val app = LocalContext.current.applicationContext as AFFileManagerApplication
    val scope = rememberCoroutineScope()
    val field = remember(app, use) { NearbyPasswordField(app.graph.nearbyPasswords, use, scope) }
    LaunchedEffect(field) { field.load() }
    return field
}

@Composable
internal fun NearbyRememberPassword(field: NearbyPasswordField) {
    val label = interfaceString(R.string.nearby_remember_password)
    val valid = runCatching { validateRequestedSecret(field.input.value) }.getOrNull() != null
    val enabled = !field.busy && (field.saved || valid)
    IconToggleButton(
        checked = field.saved,
        onCheckedChange = field::toggle,
        enabled = enabled,
        modifier = Modifier.size(48.dp).testTag("nearby_remember_" + field.use.name.lowercase()),
    ) {
        Icon(if (field.saved) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder, contentDescription = label)
    }
}

@Composable
internal fun NearbyPasswordFailure(field: NearbyPasswordField) {
    if (field.failed) LText("Veiksmas nepavyko", color = MaterialTheme.colorScheme.error,
        modifier = Modifier.testTag("nearby_password_error"))
}
