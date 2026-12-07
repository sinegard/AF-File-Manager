package com.affilemanager.app.ui.theme

import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.affilemanager.app.AFFileManagerApplication
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AppearanceRepositoryTest {
    @Test fun browserOptionsKeepLegacyDefaultsAndPersistIndependently() {
        val app = ApplicationProvider.getApplicationContext<AFFileManagerApplication>()
        val prefix = "issue296-${System.nanoTime()}-"
        val fixture = object : ContextWrapper(app) {
            override fun getSharedPreferences(name: String, mode: Int): SharedPreferences =
                super.getSharedPreferences(prefix + name, mode)
        }
        val legacy = fixture.getSharedPreferences("appearance_v1", Context.MODE_PRIVATE)
        check(legacy.edit().putString("theme_mode", "DARK").putBoolean("automatic_dual_pane", false).commit())
        try {
            val repository = AppearanceRepository(fixture)
            assertEquals(AppearanceSettings(themeMode = AppThemeMode.DARK, automaticDualPane = false), repository.settings.value)
            repository.setBrowserBarsAtBottom(true)
            assertEquals(true, AppearanceRepository(fixture).settings.value.browserBarsAtBottom)
            assertEquals(true, AppearanceRepository(fixture).settings.value.showFileLocationsHeader)
            repository.setShowFileLocationsHeader(false)
            assertEquals(false, AppearanceRepository(fixture).settings.value.showFileLocationsHeader)
            repository.setBrowserBarsAtBottom(false)
            assertEquals(
                AppearanceSettings(themeMode = AppThemeMode.DARK, automaticDualPane = false, showFileLocationsHeader = false),
                AppearanceRepository(fixture).settings.value,
            )
        } finally {
            check(app.deleteSharedPreferences(prefix + "appearance_v1"))
        }
    }

    @Test fun automaticDualPaneIsOptionalAndPersistsAcrossInstances() {
        val application = ApplicationProvider.getApplicationContext<AFFileManagerApplication>()
        val repository = AppearanceRepository(application)
        val before = repository.settings.value.automaticDualPane
        try {
            repository.setAutomaticDualPane(false)
            assertEquals(false, AppearanceRepository(application).settings.value.automaticDualPane)
            repository.setAutomaticDualPane(true)
            assertEquals(true, AppearanceRepository(application).settings.value.automaticDualPane)
        } finally { repository.setAutomaticDualPane(before) }
    }
    @Test
    fun customPalettePersistsAndInvalidWritesLeavePreviousSettingsIntact() {
        val application = ApplicationProvider.getApplicationContext<AFFileManagerApplication>()
        val repository = AppearanceRepository(application)
        val before = repository.settings.value
        try {
            val custom = CustomThemeColors(primary = 0xFFAB1428.toInt(), background = 0xFF111111.toInt(), surface = 0xFF171717.toInt(),
                popup = 0xff663311.toInt(), controls = 0xfffada11.toInt())
            repository.setCustomColors(custom)
            repository.setWallpaperShading(38)
            repository.setTransparentMenus(true)
            assertEquals(38, AppearanceRepository(application).settings.value.wallpaperShading)
            assertEquals(true, AppearanceRepository(application).settings.value.transparentMenus)
            assertEquals(AppColorPalette.CUSTOM, AppearanceRepository(application).settings.value.colorPalette)
            assertEquals(custom, AppearanceRepository(application).settings.value.customColors)
            org.junit.Assert.assertThrows(IllegalArgumentException::class.java) { repository.setCustomColors(custom.copy(primary = 0x00123456)) }
            assertEquals(custom, AppearanceRepository(application).settings.value.customColors)
            repository.setColorPalette(AppColorPalette.RED)
            assertEquals(custom, AppearanceRepository(application).settings.value.customColors)
            assertEquals(AppColorPalette.RED, AppearanceRepository(application).settings.value.colorPalette)
        } finally {
            repository.setCustomColors(before.customColors)
            repository.setColorPalette(before.colorPalette)
            repository.setWallpaperShading(before.wallpaperShading)
            repository.setTransparentMenus(before.transparentMenus)
        }
    }

    @Test
    fun appearanceSettingsPersistAcrossRepositoryInstances() {
        val application = ApplicationProvider.getApplicationContext<AFFileManagerApplication>()
        val repository = AppearanceRepository(application)
        try {
            repository.setThemeMode(AppThemeMode.DARK)
            repository.setColorPalette(AppColorPalette.MATERIAL_BLUE)
            repository.setAmoledBlack(true)
            repository.setInterfaceScalePercent(117)

            assertEquals(
                AppearanceSettings(
                    AppThemeMode.DARK,
                    AppColorPalette.MATERIAL_BLUE,
                    amoledBlack = true,
                    interfaceScalePercent = 115,
                ),
                AppearanceRepository(application).settings.value,
            )
        } finally {
            repository.setThemeMode(AppThemeMode.SYSTEM)
            repository.setColorPalette(AppColorPalette.DEFAULT)
            repository.setAmoledBlack(false)
            repository.setInterfaceScalePercent(AppearanceRules.DEFAULT_INTERFACE_SCALE_PERCENT)
        }
    }
}
