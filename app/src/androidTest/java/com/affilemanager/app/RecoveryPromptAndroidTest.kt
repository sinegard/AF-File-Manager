package com.affilemanager.app

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.core.app.ApplicationProvider
import com.affilemanager.app.ui.editor.DocumentRecoveryPrompt
import com.affilemanager.app.ui.theme.AFFileManagerTheme
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.util.UUID

class RecoveryPromptAndroidTest {
    @get:Rule val compose = createComposeRule()

    @Test fun recoveryIsHiddenUntilUnlockAndLaterDoesNotDiscardIt() {
        assumeTrue(android.os.Build.MODEL.contains("sdk", ignoreCase = true))
        val app = ApplicationProvider.getApplicationContext<AFFileManagerApplication>()
        val directory = File(app.noBackupFilesDir, "document-recovery")
        check(directory.isDirectory || directory.mkdirs())
        assumeTrue(directory.listFiles()?.isEmpty() == true)
        val token = UUID.randomUUID().toString().replace("-", "").repeat(2)
        val backup = File(directory, "$token.original-recovery-fixture.txt")
        assertTrue(backup.createNewFile())
        try {
            backup.writeText("test data")
            val unlocked = mutableStateOf(false)
            compose.setContent { AFFileManagerTheme { DocumentRecoveryPrompt(unlocked.value, false) } }
            val label = "AF-recovery-fixture.txt"
            compose.onNodeWithText(label).assertDoesNotExist()
            compose.runOnIdle { unlocked.value = true }
            compose.waitUntil(5_000) { compose.onAllNodesWithText(label).fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("Save as").assertIsDisplayed()
            compose.onNodeWithText("Later").performClick()
            compose.onNodeWithText(label).assertDoesNotExist()
            assertEquals("test data", backup.readText())
        } finally {
            assertTrue(backup.delete())
        }
    }
}
