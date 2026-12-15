package com.affilemanager.app

import androidx.core.content.FileProvider
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class PrivateFileGrantsTest {
    @Test fun onlyExplicitPrivateHandoffsCanProduceUris() {
        val app = ApplicationProvider.getApplicationContext<AFFileManagerApplication>()
        fun uri(file: File) = FileProvider.getUriForFile(app, "${app.packageName}.files", file)
        val allowed = listOf("updates", "visual-crops").map { File(app.filesDir, it) } +
            listOf("shares", "edit-sessions", "archive-previews", "remote-previews", "privileged-previews",
                "qr-scans", "transfer-diagnostics").map { File(app.cacheDir, it) }
        allowed.forEach { directory ->
            val probe = File(directory, "fixture.txt")
            assertEquals("content", uri(probe).scheme)
            if (directory.parentFile == app.cacheDir) assertTrue(uri(probe).pathSegments.first().startsWith("app_cache"))
        }
        listOf(File(app.filesDir, "file_tags_v1.json"), File(app.filesDir, "saved-signatures/example"),
            File(app.filesDir, "transfer-diagnostics/events.log"), File(app.filesDir, "terminal-home/data"),
            File(app.cacheDir, "af-thumbnails-v1/thumbnail"), File(app.cacheDir, "other"),
            File(app.cacheDir, "shares/../private"), File(app.noBackupFilesDir, "document-recovery/fixture.original")
        ).forEach { path ->
            assertThrows(IllegalArgumentException::class.java) { uri(path) }
        }
    }
}
