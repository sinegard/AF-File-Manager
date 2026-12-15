package com.affilemanager.app

import android.Manifest
import android.content.res.Configuration
import android.os.Build
import android.os.StatFs
import androidx.test.core.app.ApplicationProvider
import com.affilemanager.app.core.StorageSpace
import com.affilemanager.app.transfer.WifiDirectController
import com.affilemanager.app.ui.localization.AppLanguageManager
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.util.Locale
import java.util.UUID

class LintCompatibilityAndroidTest {
    private val app = ApplicationProvider.getApplicationContext<AFFileManagerApplication>()

    @Test fun preflightUsesTheActualVolumeAndRejectsAnUnresolvedPath() {
        val root = app.cacheDir
        val before = StatFs(root.absolutePath).availableBytes
        val reported = requireNotNull(StorageSpace.available(root))
        assertTrue(reported > 0L)
        assertTrue(kotlin.math.abs(reported - before) < 8L * 1024 * 1024)
        assertNull(StorageSpace.available(File(root, UUID.randomUUID().toString())))
    }

    @Test fun systemResourceSelectionMatchesTheOfflineLanguage() {
        for ((language, expected) in mapOf("he" to "שיתוף קבצים", "iw" to "שיתוף קבצים",
                "id" to "Bagikan file", "in" to "Bagikan file", "tl" to "Ibahagi ang file",
                "fil" to "Ibahagi ang file", "en" to "Share file")) {
            val config = Configuration(app.resources.configuration).apply {
                setLocale(Locale.forLanguageTag(AppLanguageManager.platformLanguageTag(language)))
            }
            assertEquals(language, expected, app.createConfigurationContext(config).getString(R.string.share_file_chooser_title))
        }
    }

    @Test fun wifiDirectUsesPermissionsForTheInstalledSystem() {
        val expected = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            arrayOf(Manifest.permission.NEARBY_WIFI_DEVICES)
        } else arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION)
        assertArrayEquals(expected, WifiDirectController.requiredPermissions())
    }
}
