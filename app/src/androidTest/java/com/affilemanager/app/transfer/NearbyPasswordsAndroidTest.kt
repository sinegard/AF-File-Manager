package com.affilemanager.app.transfer

import android.content.ContextWrapper
import androidx.test.core.app.ApplicationProvider
import com.affilemanager.app.AFFileManagerApplication
import com.affilemanager.app.transfer.NearbyPasswords.Use.*
import org.junit.Assert.*
import org.junit.Test
import java.nio.file.Files
import java.util.UUID

class NearbyPasswordsAndroidTest {
    @Test fun secretIsOptionalEncryptedBoundToOneRoleAndRemovable() {
        val app = ApplicationProvider.getApplicationContext<AFFileManagerApplication>()
        val temp = Files.createTempDirectory(app.cacheDir.toPath(), "nearby-vault-").toFile()
        val context = object : ContextWrapper(app) {
            override fun getNoBackupFilesDir() = temp
        }
        try {
            fun reopen() = NearbyPasswords(context, app.graph.credentialVault)
            val a = UUID.randomUUID().toString()
            val b = UUID.randomUUID().toString()
            val record = temp.resolve("nearby-RECEIVE.sealed")
            assertNull(reopen().read(RECEIVE))
            assertTrue(runCatching { reopen().save(RECEIVE, "") }.isFailure)
            assertFalse(record.exists())
            reopen().save(RECEIVE, a)
            assertFalse(record.readText().contains(a))
            assertNull(reopen().read(GROUP))
            reopen().save(GROUP, b)
            assertTrue(reopen().read(GROUP) == b && reopen().read(RECEIVE) == a)
            reopen().forget(RECEIVE)
            assertFalse(record.exists())
            assertNull(reopen().read(RECEIVE))
            assertTrue(reopen().read(GROUP) == b)
            temp.resolve("nearby-GROUP.sealed").copyTo(record)
            assertTrue(runCatching { reopen().read(RECEIVE) }.isFailure)
            record.writeText("damaged")
            assertTrue(runCatching { reopen().read(RECEIVE) }.isFailure)
            reopen().forget(RECEIVE)
            reopen().forget(GROUP)
            assertTrue(temp.listFiles()!!.isEmpty())
        } finally {
            check(temp.canonicalFile.parentFile == app.cacheDir.canonicalFile && temp.deleteRecursively())
        }
    }
}
