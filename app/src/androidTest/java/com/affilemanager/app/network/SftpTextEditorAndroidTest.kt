package com.affilemanager.app.network

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.AnnotatedString
import androidx.lifecycle.ViewModelProvider
import androidx.test.platform.app.InstrumentationRegistry
import com.affilemanager.app.MainActivity
import com.affilemanager.app.ui.MainViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test

/** Opt-in UI verification using the owned loopback SFTP fixture. */
class SftpTextEditorAndroidTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun savesKnownAndExplicitUnknownTextAtOriginButNotBinaryOrDiscardedChanges() {
        val args = InstrumentationRegistry.getArguments()
        assumeTrue(args.getString("afSftpAudit") == "true")
        val port = requireNotNull(args.getString("afSftpAuditPort")).toInt()
        val password = requireNotNull(args.getString("afSftpAuditPassword")).toCharArray()
        val profile = NetworkProfile(
            id = "",
            name = "Owned editor fixture",
            protocol = NetworkProtocol.SFTP,
            host = "127.0.0.1",
            port = port,
            username = "audit",
            basePath = "/",
            allowFirstUseTrust = true,
        )
        val viewModel = ViewModelProvider(compose.activity)[MainViewModel::class.java]
        compose.runOnUiThread { viewModel.saveNetworkProfile(profile, password) }
        val savedProfile = try {
            compose.waitUntil(timeoutMillis = 10_000) {
                viewModel.networkState.value.profiles.any { it.name == profile.name }
            }
            viewModel.networkState.value.profiles.single { it.name == profile.name }
        } finally {
            password.fill('\u0000')
        }
        try {
            compose.onNodeWithText("Network").performClick()
            compose.onNodeWithTag("profile_connect_${savedProfile.id}").performClick()
            compose.waitUntil(timeoutMillis = 20_000) {
                viewModel.networkState.value.entries.any { it.name == ".stignore" }
            }
            if (!viewModel.networkState.value.includeHidden) {
                compose.runOnUiThread { viewModel.toggleRemoteHidden() }
            }

            fun open(name: String) {
                compose.onNodeWithTag("remote_entry_/$name").performClick()
                compose.waitUntil(timeoutMillis = 10_000) { viewModel.preview.value != null }
                compose.onNodeWithTag("file-preview-dialog").assertIsDisplayed()
            }
            fun close() {
                compose.runOnUiThread { viewModel.closePreview() }
                compose.waitUntil(timeoutMillis = 5_000) { viewModel.preview.value == null }
            }
            fun chooseTextEditor() {
                compose.onNodeWithTag("preview_actions_menu").performClick()
                compose.onNodeWithTag("preview_edit_as_text").assertIsDisplayed().performClick()
            }
            fun expectText(text: String) {
                compose.waitUntil(timeoutMillis = 10_000) { viewModel.fileEditState.value.text == text }
                compose.onNodeWithTag("full-text-editor").assertIsDisplayed()
            }
            fun replaceText(text: String) {
                compose.onNodeWithTag("full-text-editor").performSemanticsAction(SemanticsActions.SetText) { setText ->
                    assertTrue(setText(AnnotatedString(text)))
                }
            }
            fun editAndSave(name: String, before: String, after: String, chooseEditor: Boolean) {
                open(name)
                if (chooseEditor) {
                    compose.onNodeWithTag("full-text-editor").assertDoesNotExist()
                    chooseTextEditor()
                }
                expectText(before)
                val workingFile = requireNotNull(viewModel.fileEditState.value.session).workingFile
                replaceText(after)
                compose.waitUntil(timeoutMillis = 5_000) { viewModel.fileEditState.value.hasOriginChanges }
                compose.onNodeWithTag("save-edit-original").performClick()
                compose.waitUntil(timeoutMillis = 15_000) {
                    val state = viewModel.fileEditState.value
                    viewModel.preview.value == null || state.error != null || state.conflict != null
                }
                assertEquals("Remote save must close the temporary edit: ${viewModel.fileEditState.value.error}",
                    null, viewModel.preview.value)
                compose.waitUntil(timeoutMillis = 5_000) { !workingFile.exists() }
                open(name)
                if (chooseEditor) chooseTextEditor()
                expectText(after)
                close()
            }

            editAndSave(".stignore", "old rule\n", "new rule\n", chooseEditor = false)
            editAndSave(".stingnore", "old unknown rule\n", "new unknown rule\n", chooseEditor = true)

            open("opaque.unknown")
            chooseTextEditor()
            compose.waitUntil(timeoutMillis = 10_000) { viewModel.fileEditState.value.error != null }
            compose.onNodeWithTag("full-text-editor").assertDoesNotExist()
            compose.onNodeWithTag("save-edit-original").assertIsNotEnabled()
            compose.onNodeWithText("Text could not be decoded using the selected encoding").assertIsDisplayed()
            close()

            open("discard.localtype")
            chooseTextEditor()
            expectText("not saved\n")
            replaceText("discard this change")
            compose.waitUntil(timeoutMillis = 5_000) { viewModel.fileEditState.value.hasUnsavedChanges }
            compose.runOnUiThread { viewModel.closePreview() }
            compose.onNodeWithText("Discard changes").performClick()
            compose.waitUntil(timeoutMillis = 5_000) { viewModel.preview.value == null }
            open("discard.localtype")
            chooseTextEditor()
            expectText("not saved\n")
            close()
            assertEquals(null, viewModel.fileEditState.value.session)
        } finally {
            compose.runOnUiThread {
                viewModel.discardFileEditAndClose()
                viewModel.disconnectNetwork()
                viewModel.removeNetworkProfile(savedProfile.id)
            }
        }
    }
}
