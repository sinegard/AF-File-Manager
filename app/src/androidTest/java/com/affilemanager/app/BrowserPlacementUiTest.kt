package com.affilemanager.app

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.lifecycle.ViewModelProvider
import com.affilemanager.app.ui.MainViewModel
import com.affilemanager.app.ui.PanelId
import com.affilemanager.app.ui.theme.AppearanceRepository
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.io.File

class BrowserPlacementUiTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun appearanceSwitchesHideOnlyTheHeadingAndMoveTheLiveDirectoryControls() {
        val activity = compose.activity
        val app = activity.application as AFFileManagerApplication
        val previous = app.graph.appearance.settings.value
        val vm = ViewModelProvider(activity)[MainViewModel::class.java]
        val root = File(app.getExternalFilesDir("validation"), "issue-296-${System.nanoTime()}").apply { check(mkdirs()) }
        val child = File(root, "first folder").apply { check(mkdir()) }
        repeat(72) { File(root, "item-%03d.txt".format(java.util.Locale.ROOT, it)).writeText("owned fixture") }
        try {
            compose.runOnUiThread {
                vm.setShowFileLocationsHeader(true)
                vm.setBrowserBarsAtBottom(false)
                vm.activatePanel(PanelId.LEFT)
                vm.showFilesHome()
            }
            compose.onNodeWithTag("home_locations_heading").assertIsDisplayed()
            compose.onNodeWithTag("nav_tools").performClick()
            compose.onNodeWithTag("settings_section_appearance").performClick()
            compose.onNodeWithTag("tools_list").performScrollToNode(hasTestTag("show_file_locations_header"))
            compose.onNodeWithTag("show_file_locations_header").assertIsOn().performClick().assertIsOff()
            compose.onNodeWithTag("browser_bars_at_bottom").assertIsOff().performClick().assertIsOn()
            val saved = AppearanceRepository(app).settings.value
            assertFalse(saved.showFileLocationsHeader)
            assertTrue(saved.browserBarsAtBottom)
            capture("296-settings")

            compose.onNodeWithTag("nav_files").performClick()
            compose.onNodeWithTag("home_locations_heading").assertDoesNotExist()
            compose.onNodeWithTag("home_storage_heading").assertIsDisplayed()
            capture("296-home-without-heading")
            compose.onNodeWithTag("home_customize_direct").performScrollTo().assertIsDisplayed()
            compose.onNodeWithTag("open_system_files").assertIsDisplayed()

            compose.runOnUiThread { vm.navigate(PanelId.LEFT, root.path) }
            compose.waitUntil(10_000) { !vm.leftPanel.value.loading && vm.leftPanel.value.entries.size == 73 }
            compose.runOnUiThread { if (vm.leftPanel.value.grid) vm.toggleGrid(PanelId.LEFT) }
            assertPosition(atBottom = true)
            capture("296-local-bottom")
            compose.onNodeWithTag("file_list_LEFT").performScrollToIndex(46)
            compose.onNodeWithText("item-045.txt").assertIsDisplayed()
            compose.runOnUiThread { vm.setBrowserBarsAtBottom(false) }
            assertPosition(atBottom = false)
            compose.onNodeWithText("item-045.txt").assertIsDisplayed()
            capture("296-local-top")

            compose.runOnUiThread { vm.setBrowserBarsAtBottom(true) }
            compose.onNodeWithTag("file_list_LEFT").performScrollToIndex(0)
            compose.onNodeWithText(child.name).performClick()
            compose.waitUntil(10_000) { vm.leftPanel.value.path == child.canonicalPath }
            compose.onNodeWithContentDescription("Up").performClick()
            compose.waitUntil(10_000) { vm.leftPanel.value.path == root.canonicalPath }
            compose.onNodeWithTag("directory_search_local_LEFT").performClick()
            compose.onNodeWithTag("directory_search_field_local_LEFT").performTextReplacement("item-071")
            compose.onNodeWithText("item-071.txt").assertIsDisplayed()
            compose.onNodeWithText("item-000.txt").assertDoesNotExist()

            compose.runOnUiThread {
                vm.setShowFileLocationsHeader(true)
                vm.showFilesHome()
            }
            compose.onNodeWithTag("home_locations_heading").assertIsDisplayed()
            val restored = AppearanceRepository(app).settings.value
            assertTrue(restored.showFileLocationsHeader)
            assertTrue("Header visibility does not reset browser placement", restored.browserBarsAtBottom)
        } finally {
            compose.runOnUiThread {
                vm.setShowFileLocationsHeader(previous.showFileLocationsHeader)
                vm.setBrowserBarsAtBottom(previous.browserBarsAtBottom)
                vm.navigate(PanelId.LEFT, root.parentFile!!.path)
            }
            check(root.deleteRecursively())
        }
    }

    private fun assertPosition(atBottom: Boolean) {
        val files = compose.onNodeWithTag("file_list_LEFT").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val toolbar = compose.onNodeWithTag("directory_toolbar_local_LEFT").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        if (atBottom) assertTrue(files.bottom <= toolbar.top + 1f)
        else assertTrue(toolbar.bottom <= files.top + 1f)
    }

    private fun capture(name: String) {
        val image = compose.onRoot(useUnmergedTree = true).captureToImage().asAndroidBitmap()
        try {
            File(uiAuditDirectory(compose.activity), "$name.png").outputStream().use {
                check(image.compress(Bitmap.CompressFormat.PNG, 100, it))
            }
        } finally {
            image.recycle()
        }
    }
}
