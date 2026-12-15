package com.affilemanager.app

import androidx.core.content.FileProvider
import androidx.test.core.app.ApplicationProvider
import com.affilemanager.app.data.TrashRepository
import com.affilemanager.app.editing.EditOrigin
import com.affilemanager.app.editing.EditSessionStore
import com.affilemanager.app.operations.OperationContext
import com.affilemanager.app.transfer.NearbyGroupInvite
import com.affilemanager.app.transfer.NearbyPairing
import com.affilemanager.app.transfer.NearbyQrCode
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.io.IOException
import java.nio.file.Files

class AuditIntegrityAndroidTest {
    private val app get() = ApplicationProvider.getApplicationContext<AFFileManagerApplication>()

    @Test fun longestUnicodeGroupInvitationWithPinSurvivesQr() {
        val code = "新".repeat(128) + "." + "A".repeat(43)
        val phone = NearbyPairing.create("192.168.100.100", 65535, code, "新".repeat(64))
        val invite = NearbyGroupInvite(phone, "本".repeat(64))
        val image = NearbyQrCode.create(invite.encoded())
        val capture = File.createTempFile("invite-", ".png", app.cacheDir)
        try {
            capture.outputStream().use { assertTrue(image.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)) }
            assertEquals(invite, NearbyGroupInvite.parse(NearbyQrCode.decode(capture)))
        } finally {
            capture.delete()
            image.recycle()
        }
    }

    @Test fun restoreDirectoryAcrossAppStorageRootsPreservesNewOccupant() = runBlocking {
        val external = requireNotNull(app.getExternalFilesDir("af-restore-test"))
        val source = Files.createTempDirectory(external.toPath(), "source-").toFile()
        val destination = Files.createTempDirectory(app.cacheDir.toPath(), "trash-").toFile()
        try {
            val folder = File(source, "folder")
            assertTrue(File(folder, "nested/empty").mkdirs())
            val bytes = ByteArray(300_000) { it.toByte() }
            File(folder, "nested/file").writeBytes(bytes)
            val trash = TrashRepository(app, configuredRoot = destination)
            trash.moveToTrash(listOf(folder.absolutePath), OperationContext.background())
            assertFalse(folder.exists())
            folder.writeText("a newer file")
            val restored = File(trash.restore(trash.list().single().id).getOrThrow())
            assertEquals("a newer file", folder.readText())
            assertTrue(File(restored, "nested/empty").isDirectory)
            assertArrayEquals(bytes, File(restored, "nested/file").readBytes())
            assertTrue(trash.list().isEmpty())
        } finally {
            source.deleteRecursively()
            destination.deleteRecursively()
        }
    }

    @Test fun providerTruncationIsReversibleAndRetryPersistsCorrectBytes() {
        val shares = File(app.cacheDir, "shares").apply { mkdirs() }
        val origin = File.createTempFile("note-", ".txt", shares)
        val work = Files.createTempDirectory(app.cacheDir.toPath(), "edit-").toFile()
        try {
            origin.writeText("old")
            val uri = FileProvider.getUriForFile(app, "${app.packageName}.files", origin)
            val store = EditSessionStore(work)
            val read = { requireNotNull(app.contentResolver.openInputStream(uri)) }
            val original = store.prepareFromStream("note", "note.txt", "text/plain", EditOrigin.Content(uri.toString(), true),
                3L, null, true, read)
            val session = store.stageText(original, "edited")
            val backups = File(work, "recovery")
            var interrupt = true
            fun save() = store.saveDocument(session, backups, uri.toString(), original.originRevision, read) {
                val out = requireNotNull(app.contentResolver.openOutputStream(uri, "wt"))
                if (interrupt) {
                    interrupt = false
                    out.use { it.write('e'.code) }
                    throw IOException("test interruption")
                }
                out
            }
            assertThrows(IOException::class.java) { save() }
            assertEquals("old", origin.readText())
            assertEquals("edited", session.workingFile.readText())
            save()
            assertEquals("edited", origin.readText())
            assertTrue(backups.listFiles()!!.isEmpty())
        } finally {
            origin.delete()
            work.deleteRecursively()
        }
    }
}
