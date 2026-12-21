package com.affilemanager.app.transfer

import android.content.Context
import android.util.AtomicFile
import com.affilemanager.app.security.CredentialVault
import java.io.File

/** Only a manually entered password, never a generated code, pin, invite or Wi-Fi key. */
internal class NearbyPasswords(context: Context, private val vault: CredentialVault) {
    enum class Use { RECEIVE, GROUP }

    private val directory = context.noBackupFilesDir
    private fun file(use: Use) = AtomicFile(File(directory, "nearby-${use.name}.sealed"))

    @Synchronized fun read(use: Use): String? {
        val record = file(use)
        val data = try { record.openRead() } catch (_: java.io.FileNotFoundException) {
            check(!record.baseFile.exists())
            return null
        }
        val payload = data.use {
            require(it.channel.size() in 1..2048)
            it.readBytes().decodeToString()
        }
        val clear = vault.open(payload)
        return try {
            val prefix = "AF-Nearby:${use.name}:"
            require(clear.concatToString(0, prefix.length) == prefix)
            requireNotNull(validateRequestedSecret(clear.concatToString(prefix.length)))
        } finally { clear.fill('\u0000') }
    }

    @Synchronized fun save(use: Use, manual: String) {
        requireNotNull(validateRequestedSecret(manual))
        val content = vault.seal(("AF-Nearby:${use.name}:" + manual).toCharArray()).encodeToByteArray()
        val record = file(use)
        val stream = record.startWrite()
        try {
            stream.write(content)
            record.finishWrite(stream)
        } catch (failure: Exception) {
            record.failWrite(stream)
            throw failure
        }
        check(read(use) == manual)
    }

    @Synchronized fun forget(use: Use) {
        file(use).delete()
        check(read(use) == null)
    }
}
