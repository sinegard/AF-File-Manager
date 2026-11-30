package com.affilemanager.app

import android.content.Intent
import android.content.pm.PackageManager
import android.content.ClipboardManager
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.hardware.usb.UsbManager
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.printToString
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.pinch
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.text.AnnotatedString
import androidx.core.graphics.createBitmap
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.exifinterface.media.ExifInterface
import com.affilemanager.app.data.LocalFileRepository
import com.affilemanager.app.ui.MainViewModel
import com.affilemanager.app.ui.localization.AppLanguageManager
import com.affilemanager.app.ui.preview.PdfSignaturePlacementSemanticsKey
import com.affilemanager.app.ui.preview.PdfTextRules
import com.affilemanager.app.ui.preview.PdfTextSelectionSemanticsKey
import com.affilemanager.app.ui.preview.PdfViewportSemanticsKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(AndroidJUnit4::class)
class FilePreviewLifecycleTest {
    @Test fun readableSystemAudioOutsideTheProviderPlaysWithoutRootAndKeepsItsOriginal() {
        val app = ApplicationProvider.getApplicationContext<AFFileManagerApplication>()
        val vm = ViewModelProvider(compose.activity)[MainViewModel::class.java]
        val access = app.graph.advancedAccess
        val previousMode = access.state.value.selectedMode
        val systemAudio = listOf("/product/media/audio/alarms", "/system/media/audio/alarms")
            .asSequence().flatMap { File(it).listFiles().orEmpty().asSequence() }
            .first { it.extension == "ogg" && it.isFile && it.canRead() }
        assertTrue(runCatching { FileProvider.getUriForFile(app, "${app.packageName}.files", systemAudio) }.isFailure)
        val originalSize = systemAudio.length()
        val originalModified = systemAudio.lastModified()
        try {
            compose.runOnUiThread { access.setMode(com.affilemanager.app.advanced.AdvancedAccessMode.OFF) }
            repeat(2) { route ->
                val entry = LocalFileRepository(app).toEntry(systemAudio)
                compose.runOnUiThread { if (route == 0) vm.open(entry) else vm.openAdvancedEntry(entry) }
                compose.waitUntil(15_000) { vm.preview.value is com.affilemanager.app.ui.PreviewTarget.PrivilegedFile }
                val target = vm.preview.value as com.affilemanager.app.ui.PreviewTarget.PrivilegedFile
                assertTrue(target.localOrigin)
                assertEquals(originalSize, target.cachedFile.length())
                assertTrue(target.cachedFile.canonicalPath.startsWith(app.cacheDir.canonicalPath + File.separator))
                compose.waitUntil(15_000) {
                    runCatching { compose.onNodeWithTag("audio_play_pause").performScrollTo().assertIsEnabled(); true }.getOrDefault(false)
                }
                compose.onNodeWithTag("audio_play_pause").performClick()
                compose.onNodeWithTag("audio_player").assertIsDisplayed()
                compose.runOnUiThread { vm.closePreview() }
                compose.waitUntil(5_000) { !target.cachedFile.exists() }
                assertEquals(originalSize, systemAudio.length())
                assertEquals(originalModified, systemAudio.lastModified())
            }
        } finally {
            compose.runOnUiThread { vm.closePreview(); access.setMode(previousMode) }
        }
    }

    @Test fun actualShizukuOnlyAudioIsStagedPrivatelyPlayedAndCleanedOnClose() {
        check(android.os.Build.MODEL.contains("sdk")) { "This Shizuku fixture is emulator-only" }
        val app = ApplicationProvider.getApplicationContext<AFFileManagerApplication>()
        val vm = ViewModelProvider(compose.activity)[MainViewModel::class.java]
        val access = app.graph.advancedAccess
        val previousMode = access.state.value.selectedMode
        val fixture = File(app.getExternalFilesDir("shizuku-validation"), "shizuku-fixture-${System.nanoTime()}.wav").also(::createWaveAudio)
        val remoteRoot = "/storage/emulated/0/Android/data/moe.shizuku.privileged.api/files/af-preview-validation"
        val remote = "$remoteRoot/${fixture.name}"
        var staged: File? = null
        try {
            fun shell(command: String): String = android.os.ParcelFileDescriptor.AutoCloseInputStream(
                androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand(command),
            ).bufferedReader().use { it.readText().trim() }
            check(fixture.path.none(Char::isWhitespace) && remote.none(Char::isWhitespace))
            shell("mkdir -p $remoteRoot")
            shell("cp ${fixture.path} $remote")
            assertTrue("Shell fixture copy was not created", shell("ls -l $remote").contains(fixture.name))
            assertTrue("Fixture must be unreadable without the privileged backend", !File(remote).canRead())
            compose.runOnUiThread {
                access.setMode(com.affilemanager.app.advanced.AdvancedAccessMode.SHIZUKU)
                access.requestShizukuAccess()
            }
            compose.waitUntil(60_000) { access.state.value.connected || access.state.value.error != null }
            assertTrue(access.state.value.error ?: "Shizuku backend not connected", access.state.value.connected)
            assertEquals(com.affilemanager.app.advanced.AdvancedAccessBackend.SHIZUKU_SHELL, access.state.value.activeBackend)
            assertEquals(2_000, access.state.value.serviceUid)
            val entry = com.affilemanager.app.model.FileEntry(remote, fixture.name, com.affilemanager.app.model.EntryKind.AUDIO,
                fixture.length(), 1L, false, true, false)
            compose.runOnUiThread { vm.openAdvancedEntry(entry) }
            compose.waitUntil(15_000) { vm.preview.value is com.affilemanager.app.ui.PreviewTarget.PrivilegedFile }
            staged = (vm.preview.value as com.affilemanager.app.ui.PreviewTarget.PrivilegedFile).cachedFile
            assertTrue(requireNotNull(staged).canonicalPath.startsWith(app.cacheDir.canonicalPath + File.separator))
            compose.waitUntil(15_000) {
                runCatching { compose.onNodeWithTag("audio_play_pause").performScrollTo().assertIsEnabled(); true }.getOrDefault(false)
            }
            compose.onNodeWithTag("audio_play_pause").performClick()
            compose.onNodeWithTag("audio_player").assertIsDisplayed()
            compose.runOnUiThread { vm.closePreview() }
            compose.waitUntil(5_000) { !requireNotNull(staged).exists() }
            assertTrue(fixture.exists())
        } finally {
            compose.runOnUiThread { vm.closePreview(); access.setMode(previousMode) }
            android.os.ParcelFileDescriptor.AutoCloseInputStream(
                androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand("rm $remote"),
            ).use { it.readBytes() }
            fixture.delete()
        }
    }
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    @Test fun imageSwipeNavigatesAtFitButZoomedDragOnlyPans() {
        val app = ApplicationProvider.getApplicationContext<AFFileManagerApplication>()
        val root = File(app.getExternalFilesDir("preview-gestures"), "images").apply { mkdirs() }
        val model = ViewModelProvider(compose.activity)[MainViewModel::class.java]
        try {
            val first = File(root, "a.png").also(::createImage)
            val second = File(root, "b.png").also(::createImage)
            val entry = LocalFileRepository(app).toEntry(first)
            compose.runOnUiThread { model.navigate(com.affilemanager.app.ui.PanelId.LEFT, root.path) }
            compose.waitUntil(10_000) { model.leftPanel.value.entries.size == 2 && !model.leftPanel.value.loading }
            compose.runOnUiThread { model.open(entry) }
            compose.waitUntil(10_000) { compose.onAllNodesWithTag("image-zoom-viewport").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithTag("image-zoom-viewport").performTouchInput { swipeLeft() }
            compose.waitUntil(5_000) { (model.preview.value as? com.affilemanager.app.ui.PreviewTarget.LocalFile)?.entry?.name == second.name }
            compose.onNodeWithTag("image-zoom-viewport").performTouchInput { swipeRight() }
            compose.waitUntil(5_000) { (model.preview.value as? com.affilemanager.app.ui.PreviewTarget.LocalFile)?.entry?.name == first.name }
            compose.onNodeWithTag("image-zoom-viewport").performTouchInput { doubleClick() }
            compose.onNodeWithText("200 %").assertIsDisplayed()
            compose.onNodeWithTag("image-zoom-viewport").performTouchInput { swipeLeft() }
            compose.runOnIdle { assertEquals(first.name, (model.preview.value as com.affilemanager.app.ui.PreviewTarget.LocalFile).entry.name) }
        } finally {
            compose.runOnUiThread { model.closePreview() }
            root.deleteRecursively()
        }
    }

    @Test fun downwardArtworkGestureMinimizesOnlyAfterRealBackgroundPlayerStarts() {
        val app = ApplicationProvider.getApplicationContext<AFFileManagerApplication>()
        val root = File(app.getExternalFilesDir("preview-gestures"), "audio").apply { mkdirs() }
        val model = ViewModelProvider(compose.activity)[MainViewModel::class.java]
        try {
            val audio = File(root, "gesture.wav").also(::createWaveAudio)
            compose.runOnUiThread { model.open(LocalFileRepository(app).toEntry(audio)) }
            compose.waitUntil(10_000) { compose.onAllNodesWithTag("audio_artwork").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithTag("audio_artwork").performTouchInput { swipeDown() }
            compose.waitUntil(8_000) { model.preview.value == null &&
                com.affilemanager.app.media.BackgroundPlaybackService.state.value?.phase == com.affilemanager.app.media.BackgroundPlaybackPhase.PLAYING }
            compose.onNodeWithTag("background_stop").assertIsDisplayed().performClick()
            compose.waitUntil(5_000) { com.affilemanager.app.media.BackgroundPlaybackService.state.value == null }
        } finally {
            compose.runOnUiThread { model.closePreview(); com.affilemanager.app.media.BackgroundPlaybackService.stop(app) }
            root.deleteRecursively()
        }
    }

    @Test fun appPrivateCachedAudioUsesAContentDescriptorForPlayback() {
        val app = ApplicationProvider.getApplicationContext<AFFileManagerApplication>()
        val root = File(app.cacheDir, "privileged-media-test").apply {
            deleteRecursively()
            require(mkdirs())
        }
        val model = ViewModelProvider(compose.activity)[MainViewModel::class.java]
        try {
            val audio = File(root, "staged.wav").also(::createWaveAudio)
            compose.runOnUiThread { model.open(LocalFileRepository(app).toEntry(audio)) }
            compose.waitUntil(10_000) {
                runCatching {
                    compose.onNodeWithTag("audio_play_pause").performScrollTo().assertIsEnabled()
                    true
                }.getOrDefault(false)
            }
            compose.onNodeWithTag("audio_play_pause").performClick()
            compose.onNodeWithTag("audio_player").assertIsDisplayed()
        } finally {
            compose.runOnUiThread { model.closePreview() }
            root.deleteRecursively()
        }
    }

    @Test fun videoControlsHideAfterSevenSecondsAndTapRestoresWithoutRestartingPlayback() {
        val app = ApplicationProvider.getApplicationContext<AFFileManagerApplication>()
        val video = File(app.getExternalFilesDir("validation"), "video-gesture.mp4")
        check(video.isFile) { "Push the documented platform MP4 test fixture to the disposable emulator first" }
        val model = ViewModelProvider(compose.activity)[MainViewModel::class.java]
        try {
            compose.runOnUiThread { model.open(LocalFileRepository(app).toEntry(video)) }
            compose.waitUntil(10_000) { compose.onAllNodesWithTag("video_play_pause").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithTag("video_play_pause").performScrollTo().assertIsEnabled().performClick()
            compose.onNodeWithContentDescription("Pause").assertIsDisplayed()
            // The Compose dispatcher owns this timer; native MediaPlayer uses real time.
            compose.mainClock.advanceTimeBy(6_000)
            compose.onNodeWithTag("video_play_pause").assertIsDisplayed()
            compose.mainClock.advanceTimeBy(1_100)
            compose.onNodeWithTag("video_play_pause").assertDoesNotExist()
            compose.onNodeWithTag("video_gesture_surface").performTouchInput { click() }
            compose.onNodeWithTag("video_play_pause").assertIsDisplayed()
            compose.onNodeWithContentDescription("Pause").assertIsDisplayed()
        } finally { compose.runOnUiThread { model.closePreview() } }
    }

    @Test
    fun pngAndPdfCanBeOpenedAndClosedRepeatedlyWithoutRecycledBitmapCrash() {
        val application = ApplicationProvider.getApplicationContext<AFFileManagerApplication>()
        val fixtureRoot = File(requireNotNull(application.getExternalFilesDir("preview-lifecycle")), "current")
        fixtureRoot.deleteRecursively()
        require(fixtureRoot.mkdirs())
        try {
            val image = File(fixtureRoot, "preview-lifecycle.png").also(::createImage)
            val pdf = File(fixtureRoot, "preview-lifecycle.pdf").also(::createPdf)
            val validationRoot = requireNotNull(application.getExternalFilesDir("validation"))
            val repository = LocalFileRepository(application)
            val viewModel = ViewModelProvider(compose.activity)[MainViewModel::class.java]

            repeat(3) { iteration ->
                openAndClose(
                    viewModel,
                    repository.toEntry(image),
                    image.name,
                    File(validationRoot, "preview-png.png").takeIf { iteration == 0 },
                )
                openAndClose(
                    viewModel,
                    repository.toEntry(pdf),
                    "PDF page 1",
                    File(validationRoot, "preview-pdf.png").takeIf { iteration == 0 },
                )
            }
        } finally {
            fixtureRoot.deleteRecursively()
        }
    }

    @Test
    fun exifDateAndMetadataFollowTheSelectedLanguageWithoutRawColonDate() {
        val application = ApplicationProvider.getApplicationContext<AFFileManagerApplication>()
        val fixtureBase = requireNotNull(application.getExternalFilesDir("preview-exif"))
        val fixtureRoot = File(fixtureBase, "current")
        fixtureRoot.deleteRecursively()
        require(fixtureRoot.mkdirs())
        val image = File(fixtureRoot, "camera-metadata.jpg")
        try {
            createExifImage(image)
            compose.onNodeWithText("Files").fetchSemanticsNode()

            val viewModel = ViewModelProvider(compose.activity)[MainViewModel::class.java]
            val entry = LocalFileRepository(application).toEntry(image)
            compose.runOnUiThread { viewModel.open(entry) }
            compose.waitUntil(10_000) { compose.onAllNodesWithTag("preview_actions_menu").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("Manufacturer").assertDoesNotExist()
            compose.onNodeWithTag("preview_actions_menu").performClick()
            compose.onNodeWithTag("preview_details_action").performClick()
            compose.waitUntil(timeoutMillis = 10_000) {
                compose.onAllNodesWithText("Manufacturer").fetchSemanticsNodes().isNotEmpty() &&
                    compose.onAllNodesWithText("Taken").fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithText("Manufacturer").assertIsDisplayed()
            compose.onNodeWithText("Taken").assertIsDisplayed()
            compose.onNodeWithText("2025", substring = true).assertIsDisplayed()
            assertTrue(compose.onAllNodesWithText("2025:08:09", substring = true).fetchSemanticsNodes().isEmpty())
            assertTrue(compose.onAllNodesWithText("Gamintojas").fetchSemanticsNodes().isEmpty())

            compose.runOnUiThread {
                AppLanguageManager.setLanguage(compose.activity, AppLanguageManager.LITHUANIAN)
            }
            compose.waitUntil(10_000) { compose.onAllNodesWithTag("preview_actions_menu").fetchSemanticsNodes().isNotEmpty() }
            if (compose.onAllNodesWithTag("preview_details_dialog").fetchSemanticsNodes().isEmpty()) {
                compose.onNodeWithTag("preview_actions_menu").performClick()
                compose.onNodeWithTag("preview_details_action").performClick()
            }
            compose.waitUntil(timeoutMillis = 10_000) {
                compose.onAllNodesWithText("Gamintojas").fetchSemanticsNodes().isNotEmpty() &&
                    compose.onAllNodesWithText("Fotografuota").fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithText("Gamintojas").assertIsDisplayed()
            compose.onNodeWithText("Fotografuota").assertIsDisplayed()
            compose.onNodeWithText("2025", substring = true).assertIsDisplayed()
            assertTrue(compose.onAllNodesWithText("2025:08:09", substring = true).fetchSemanticsNodes().isEmpty())
            assertTrue(compose.onAllNodesWithText("Manufacturer").fetchSemanticsNodes().isEmpty())
        } finally {
            compose.runOnUiThread {
                AppLanguageManager.setLanguage(compose.activity, AppLanguageManager.ENGLISH)
            }
            compose.waitUntil(10_000) {
                AppLanguageManager.normalizeLanguageTag(
                    compose.activity.resources.configuration.locales[0].language,
                ) == AppLanguageManager.ENGLISH &&
                    compose.onAllNodesWithTag("nav_files").fetchSemanticsNodes().isNotEmpty()
            }
            compose.runOnUiThread {
                ViewModelProvider(compose.activity)[MainViewModel::class.java].closePreview()
            }
            compose.waitUntil(5_000) {
                ViewModelProvider(compose.activity)[MainViewModel::class.java].preview.value == null
            }
            fixtureBase.deleteRecursively()
        }
    }

    @Test
    fun imageZoomControlsAndContinuousPdfPagesAreInteractive() {
        val application = ApplicationProvider.getApplicationContext<AFFileManagerApplication>()
        val fixtureRoot = File(requireNotNull(application.getExternalFilesDir("preview-interaction")), "current")
        fixtureRoot.deleteRecursively()
        require(fixtureRoot.mkdirs())
        try {
            val image = File(fixtureRoot, "zoom.png").also(::createImage)
            val pdf = File(fixtureRoot, "continuous.pdf").also(::createPdf)
            val validationRoot = requireNotNull(application.getExternalFilesDir("validation"))
            pdf.copyTo(File(validationRoot, "continuous-test.pdf"), overwrite = true)
            val repository = LocalFileRepository(application)
            val viewModel = ViewModelProvider(compose.activity)[MainViewModel::class.java]

            compose.runOnUiThread { viewModel.open(repository.toEntry(image)) }
            compose.waitUntil(timeoutMillis = 10_000) {
                compose.onAllNodesWithContentDescription(image.name, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithTag("open-with-action").assertDoesNotExist()
            compose.onNodeWithTag("preview_actions_menu").performClick()
            compose.onNodeWithText("Open with another app").assertIsDisplayed()
            androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()?.let { bitmap ->
                File(validationRoot, "preview-header-menu.png").outputStream().use {
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
                }
                bitmap.recycle()
            }
            androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().uiAutomation
                .performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_BACK)
            compose.onNodeWithTag("image-zoom-viewport").performTouchInput { doubleClick() }
            compose.onNodeWithText("200 %").fetchSemanticsNode()
            compose.onNodeWithTag("image-zoom-viewport").performTouchInput { doubleClick() }
            compose.onNodeWithText("100 %").fetchSemanticsNode()
            compose.onNodeWithContentDescription("Zoom in").performClick()
            compose.onNodeWithText("125 %").fetchSemanticsNode()
            captureRoot(File(validationRoot, "preview-image-zoomed.png"))
            compose.onNodeWithText("Reset").performClick()
            compose.onNodeWithText("100 %").fetchSemanticsNode()
            compose.runOnUiThread { viewModel.closePreview() }

            compose.runOnUiThread { viewModel.open(repository.toEntry(pdf)) }
            compose.waitUntil(timeoutMillis = 10_000) {
                compose.onAllNodesWithContentDescription("PDF page 1", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
            }
            assertTrue(compose.onAllNodesWithText("Ryškus PDF", substring = true).fetchSemanticsNodes().isEmpty())
            assertTrue(compose.onAllNodesWithText("1 / 3").fetchSemanticsNodes().isEmpty())
            val viewport = compose.onNodeWithTag("pdf-zoom-viewport")
            val beforeOneFingerScroll = viewport.fetchSemanticsNode().config[PdfViewportSemanticsKey]
            viewport.performTouchInput { swipeUp() }
            compose.waitUntil(timeoutMillis = 5_000) {
                val afterScroll = viewport.fetchSemanticsNode().config[PdfViewportSemanticsKey]
                afterScroll.pageIndex > beforeOneFingerScroll.pageIndex ||
                    afterScroll.verticalScroll > beforeOneFingerScroll.verticalScroll
            }
            compose.onNodeWithTag("pdf-continuous-pages").performScrollToIndex(2)
            compose.waitUntil(timeoutMillis = 10_000) {
                compose.onAllNodesWithContentDescription("PDF page 3", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithContentDescription("PDF page 3", useUnmergedTree = true).assertIsDisplayed()
            val beforePinch = viewport.fetchSemanticsNode().config[PdfViewportSemanticsKey]
            val viewportBounds = viewport.fetchSemanticsNode().boundsInRoot
            var pinchFocus = Offset(viewportBounds.width * 0.72f, viewportBounds.height * 0.40f)
            val pinchPageBefore = PdfTextRules.pageAtViewportPosition(beforePinch.visiblePages, pinchFocus.y)
            viewport.performTouchInput {
                pinch(
                    start0 = pinchFocus + Offset(-40f, 0f),
                    start1 = pinchFocus + Offset(40f, 0f),
                    end0 = pinchFocus + Offset(-100f, 0f),
                    end1 = pinchFocus + Offset(100f, 0f),
                    durationMillis = 500,
                )
            }
            compose.waitForIdle()
            val afterPinch = viewport.fetchSemanticsNode().config[PdfViewportSemanticsKey]
            val pinchPageAfter = afterPinch.visiblePages.single { it.index == pinchPageBefore.index }
            assertTrue("PDF pinch did not zoom: ${afterPinch.scale}", afterPinch.scale >= 1.5f)
            assertEquals(
                (beforePinch.horizontalScroll + pinchFocus.x) / beforePinch.scale,
                (afterPinch.horizontalScroll + pinchFocus.x) / afterPinch.scale,
                8f,
            )
            assertEquals(
                pinchFocus.y,
                pinchPageAfter.offset +
                    (pinchFocus.y - pinchPageBefore.offset) / beforePinch.scale * afterPinch.scale,
                40f,
            )
            compose.waitUntil(timeoutMillis = 10_000) {
                compose.onAllNodesWithContentDescription("PDF page 3", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
            }
            compose.waitForIdle()
            captureRoot(File(validationRoot, "preview-pdf-continuous-page3.png"))
            assertTrue(compose.onAllNodesWithTag("pdf-selection-highlight-2").fetchSemanticsNodes().isEmpty())
            val beforeZoomOut = viewport.fetchSemanticsNode().config[PdfViewportSemanticsKey]
            val zoomOutViewportBounds = viewport.fetchSemanticsNode().boundsInRoot
            pinchFocus = Offset(zoomOutViewportBounds.width * 0.72f, zoomOutViewportBounds.height * 0.40f)
            val zoomOutPageBefore = PdfTextRules.pageAtViewportPosition(beforeZoomOut.visiblePages, pinchFocus.y)
            viewport.performTouchInput {
                pinch(
                    start0 = pinchFocus + Offset(-100f, 0f),
                    start1 = pinchFocus + Offset(100f, 0f),
                    end0 = pinchFocus + Offset(-60f, 0f),
                    end1 = pinchFocus + Offset(60f, 0f),
                    durationMillis = 500,
                )
            }
            compose.waitForIdle()
            val afterZoomOut = viewport.fetchSemanticsNode().config[PdfViewportSemanticsKey]
            val zoomOutPageAfter = afterZoomOut.visiblePages.single { it.index == zoomOutPageBefore.index }
            assertTrue(afterZoomOut.scale < beforeZoomOut.scale)
            assertEquals(
                (beforeZoomOut.horizontalScroll + pinchFocus.x) / beforeZoomOut.scale,
                (afterZoomOut.horizontalScroll + pinchFocus.x) / afterZoomOut.scale,
                8f,
            )
            val zoomOutFocusedY = zoomOutPageAfter.offset +
                (pinchFocus.y - zoomOutPageBefore.offset) / beforeZoomOut.scale * afterZoomOut.scale
            val lastVisiblePage = afterZoomOut.visiblePages.maxBy { it.index }
            val reachedDocumentEnd = lastVisiblePage.index == 2 && kotlin.math.abs(
                lastVisiblePage.offset + lastVisiblePage.size - zoomOutViewportBounds.height,
            ) <= 40f
            assertTrue(
                "PDF zoom-out moved its focus without reaching the document end: " +
                    "$zoomOutFocusedY / ${pinchFocus.y}; pages=${afterZoomOut.visiblePages}",
                kotlin.math.abs(zoomOutFocusedY - pinchFocus.y) <= 40f || reachedDocumentEnd,
            )
            compose.onNodeWithText("Reset").performClick()
            compose.onNodeWithText("100 %").assertIsDisplayed()
            compose.onNodeWithTag("pdf-continuous-pages").performScrollToIndex(2)
            compose.waitUntil(timeoutMillis = 10_000) {
                compose.onAllNodesWithTag("pdf-page-2", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
            }
            if (android.os.Build.VERSION.SDK_INT >= 35) {
                val pdfPage = compose.onNodeWithTag("pdf-page-2", useUnmergedTree = true)
                val pdfPageSize = pdfPage.fetchSemanticsNode().size
                pdfPage.performTouchInput {
                    longClick(
                        position = Offset(
                            pdfPageSize.width * (62f / 595f),
                            pdfPageSize.height * (108f / 842f),
                        ),
                    )
                }
                try {
                    compose.waitUntil(timeoutMillis = 10_000) {
                        runCatching {
                            pdfPage.fetchSemanticsNode().config[PdfTextSelectionSemanticsKey].text == "AF"
                        }.getOrDefault(false)
                    }
                } catch (failure: Throwable) {
                    runCatching {
                        captureRoot(File(validationRoot, "preview-pdf-selection-failure.png"))
                        File(validationRoot, "preview-pdf-selection-failure.json").writeText(org.json.JSONObject()
                            .put("pageSize", pdfPageSize.toString())
                            .put("pageBounds", pdfPage.fetchSemanticsNode().boundsInWindow.toString())
                            .put("selection", runCatching { pdfPage.fetchSemanticsNode().config[PdfTextSelectionSemanticsKey].toString() }.getOrDefault("absent"))
                            .put("viewport", viewport.fetchSemanticsNode().config[PdfViewportSemanticsKey].toString().take(16000))
                            .put("visibleUi", compose.onNodeWithTag("file-preview-dialog", useUnmergedTree = true).printToString().take(16000))
                            .toString())
                    }.exceptionOrNull()?.let(failure::addSuppressed)
                    throw failure
                }
                val initialSelection = pdfPage.fetchSemanticsNode().config[PdfTextSelectionSemanticsKey]
                assertEquals("AF", initialSelection.text)
                pdfPage.performTouchInput {
                    val destination = Offset(
                        pdfPageSize.width * (285f / 595f),
                        pdfPageSize.height * (108f / 842f),
                    )
                    down(Offset(initialSelection.stopHandle.x, initialSelection.stopHandle.y))
                    moveTo(destination, delayMillis = 450)
                    up()
                }
                compose.waitUntil(timeoutMillis = 10_000) {
                    runCatching {
                        pdfPage.fetchSemanticsNode().config[PdfTextSelectionSemanticsKey].text.length > initialSelection.text.length
                    }.getOrDefault(false)
                }
                val extendedSelection = pdfPage.fetchSemanticsNode().config[PdfTextSelectionSemanticsKey]
                assertTrue(extendedSelection.text.startsWith("AF File Manager"))
                compose.onNodeWithTag("pdf-copy-selection").assertIsDisplayed().performClick()
                lateinit var clipboard: ClipboardManager
                compose.runOnUiThread { clipboard = application.getSystemService(ClipboardManager::class.java) }
                compose.waitUntil(timeoutMillis = 5_000) {
                    clipboard.primaryClip?.getItemAt(0)?.coerceToText(application)?.toString() == extendedSelection.text
                }
                captureRoot(File(validationRoot, "preview-pdf-direct-selection-full.png"))
                captureTaggedNode("pdf-page-2", File(validationRoot, "preview-pdf-direct-selection.png"))
                compose.onNodeWithTag("pdf-clear-selection").assertIsDisplayed().performClick()
                assertTrue(compose.onAllNodesWithTag("pdf-selection-highlight-2").fetchSemanticsNodes().isEmpty())
            } else {
                verifyLegacyPdfTextCopy(application, validationRoot)
            }
            compose.runOnUiThread { viewModel.closePreview() }
        } finally {
            fixtureRoot.deleteRecursively()
        }
    }

    @Test
    fun pdfSignatureUsesAPrivateCopyUntilExplicitSave() {
        val application = ApplicationProvider.getApplicationContext<AFFileManagerApplication>()
        val fixtureRoot = File(requireNotNull(application.getExternalFilesDir("pdf-signature")), "current")
        fixtureRoot.deleteRecursively()
        require(fixtureRoot.mkdirs())
        val pdf = File(fixtureRoot, "sign-me.pdf").also(::createPdf)
        val originalHash = fileDigest(pdf)
        val validationRoot = requireNotNull(application.getExternalFilesDir("validation"))
        val viewModel = ViewModelProvider(compose.activity)[MainViewModel::class.java]
        try {
            compose.runOnUiThread {
                AppLanguageManager.setLanguage(compose.activity, AppLanguageManager.ENGLISH)
                viewModel.open(LocalFileRepository(application).toEntry(pdf))
            }
            compose.waitUntil(timeoutMillis = 10_000) {
                compose.onAllNodesWithTag("preview_actions_menu", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithTag("preview_actions_menu").performClick()
            compose.onNodeWithTag("sign-pdf-action").performClick()
            compose.waitUntil(timeoutMillis = 15_000) {
                compose.onAllNodesWithTag("signature-pad", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
            }
            val padBounds = compose.onNodeWithTag("signature-pad").fetchSemanticsNode().boundsInRoot
            assertEquals(2f, padBounds.width / padBounds.height, 0.05f)
            compose.onNodeWithTag("signature-pad").performTouchInput {
                val start = Offset(visibleSize.width * 0.12f, visibleSize.height * 0.70f)
                val middle = Offset(visibleSize.width * 0.48f, visibleSize.height * 0.25f)
                val end = Offset(visibleSize.width * 0.88f, visibleSize.height * 0.65f)
                down(start)
                moveTo(middle, delayMillis = 180)
                moveTo(end, delayMillis = 180)
                up()
            }
            captureTaggedNode("pdf-signature-dialog", File(validationRoot, "pdf-signature-drawing.png"))
            compose.onNodeWithTag("signature-save-open").performClick()
            compose.onNodeWithTag("signature-save-name").performTextInput("Reusable test signature")
            compose.onNodeWithTag("signature-save-confirm").performClick()
            compose.waitUntil(timeoutMillis = 10_000) { viewModel.signatureLibrary.value.items.size == 1 }

            compose.onNodeWithTag("signature-clear").performClick()
            compose.onNodeWithTag("signature-next").assertIsNotEnabled()
            compose.onNodeWithTag("signature-library-open").performClick()
            compose.waitUntil(timeoutMillis = 10_000) {
                compose.onAllNodesWithTag("saved-signature-select", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
            }
            captureTaggedNode("saved-signatures-dialog", File(validationRoot, "pdf-signature-library.png"))
            compose.onNodeWithTag("saved-signature-select").performClick()
            compose.onNodeWithTag("signature-next").assertIsEnabled()

            compose.onNodeWithTag("signature-library-open").performClick()
            compose.onNodeWithTag("saved-signature-delete").performClick()
            compose.onNodeWithTag("saved-signature-delete-confirm").performClick()
            compose.waitUntil(timeoutMillis = 10_000) {
                viewModel.signatureLibrary.value.items.isEmpty() &&
                    compose.onAllNodesWithTag("saved-signatures-empty", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithText("Close").performClick()
            compose.onNodeWithTag("signature-next").assertIsEnabled().performClick()
            compose.waitUntil(timeoutMillis = 15_000) {
                compose.onAllNodesWithTag("signature-page-preview", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithContentDescription("Next page").performClick()
            compose.waitUntil(timeoutMillis = 15_000) {
                compose.onAllNodesWithContentDescription("PDF page 2", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
            }
            val initialPlacement = compose.onNodeWithTag("signature-overlay")
                .fetchSemanticsNode().config[PdfSignaturePlacementSemanticsKey]
            compose.onNodeWithTag("signature-overlay").performTouchInput {
                val handle = Offset(visibleSize.width * 0.775f, visibleSize.height * 0.86f)
                down(handle)
                moveTo(Offset(visibleSize.width * 0.895f, visibleSize.height * 0.90f), delayMillis = 180)
                up()
            }
            compose.waitForIdle()
            val resizedPlacement = compose.onNodeWithTag("signature-overlay")
                .fetchSemanticsNode().config[PdfSignaturePlacementSemanticsKey]
            assertTrue(resizedPlacement.width > initialPlacement.width)
            compose.onNodeWithTag("signature-overlay").performTouchInput {
                val center = Offset(visibleSize.width * 0.56f, visibleSize.height * 0.81f)
                down(center)
                moveTo(Offset(visibleSize.width * 0.42f, visibleSize.height * 0.66f), delayMillis = 180)
                up()
            }
            compose.waitForIdle()
            val movedPlacement = compose.onNodeWithTag("signature-overlay")
                .fetchSemanticsNode().config[PdfSignaturePlacementSemanticsKey]
            assertEquals(1, movedPlacement.pageIndex)
            assertTrue(movedPlacement.left < resizedPlacement.left)
            assertTrue(movedPlacement.top < resizedPlacement.top)
            captureTaggedNode("pdf-signature-dialog", File(validationRoot, "pdf-signature-placement.png"))
            compose.onNodeWithTag("signature-apply").assertIsEnabled().performClick()
            compose.waitUntil(timeoutMillis = 20_000) {
                !viewModel.fileEditState.value.modifyingPdf &&
                    viewModel.fileEditState.value.hasUnsavedChanges &&
                    compose.onAllNodesWithTag("pdf-signature-dialog", useUnmergedTree = true).fetchSemanticsNodes().isEmpty()
            }
            compose.runOnIdle { assertEquals(originalHash, fileDigest(pdf)) }
            captureRoot(File(validationRoot, "pdf-signature-working-copy.png"))

            compose.onNodeWithTag("save-edit-original").assertIsEnabled().performClick()
            compose.waitUntil(timeoutMillis = 20_000) {
                !viewModel.fileEditState.value.saving && fileDigest(pdf) != originalHash
            }
            compose.onNodeWithContentDescription("PDF page 1", useUnmergedTree = true).assertIsDisplayed()
        } finally {
            compose.runOnUiThread { viewModel.closePreview() }
            compose.waitUntil(timeoutMillis = 10_000) {
                compose.onAllNodesWithTag("file-preview-dialog", useUnmergedTree = true).fetchSemanticsNodes().isEmpty()
            }
            fixtureRoot.deleteRecursively()
        }
    }

    @Test
    fun audioPreviewUsesAfSeekAndPlaybackControls() {
        val application = ApplicationProvider.getApplicationContext<AFFileManagerApplication>()
        val fixtureRoot = File(requireNotNull(application.getExternalFilesDir("preview-audio")), "current")
        fixtureRoot.deleteRecursively()
        require(fixtureRoot.mkdirs())
        val audio = File(fixtureRoot, "controls.wav")
        val viewModel = ViewModelProvider(compose.activity)[MainViewModel::class.java]
        try {
            createWaveAudio(audio)
            compose.runOnUiThread { viewModel.open(LocalFileRepository(application).toEntry(audio)) }
            compose.waitUntil(timeoutMillis = 10_000) {
                compose.onAllNodesWithTag("audio_seek").fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithTag("audio_seek").performScrollTo().assertIsDisplayed()
            compose.waitUntil(timeoutMillis = 10_000) {
                runCatching {
                    compose.onNodeWithTag("audio_play_pause").performScrollTo().assertIsEnabled()
                    true
                }.getOrDefault(false)
            }
            compose.onNodeWithTag("audio_play_pause").performClick()
            compose.onNodeWithTag("audio_play_pause").assertIsDisplayed()
        } finally {
            compose.runOnUiThread { viewModel.closePreview() }
            fixtureRoot.deleteRecursively()
        }
    }

    @Test
    fun backgroundPlaybackCanBeStoppedInsideTheAppAfterClosingPreview() {
        val application = ApplicationProvider.getApplicationContext<AFFileManagerApplication>()
        val fixtureRoot = File(application.cacheDir, "background-stop-regression").apply { mkdirs() }
        val audio = File(fixtureRoot, "stop-me.wav")
        val viewModel = ViewModelProvider(compose.activity)[MainViewModel::class.java]
        try {
            createWaveAudio(audio)
            compose.runOnUiThread { viewModel.open(LocalFileRepository(application).toEntry(audio)) }
            compose.waitUntil(timeoutMillis = 10_000) {
                runCatching { compose.onNodeWithTag("audio_play_pause").assertIsEnabled(); true }.getOrDefault(false)
            }
            compose.onNodeWithText("Play in background").performScrollTo().performClick()
            compose.runOnUiThread { viewModel.closePreview() }
            compose.waitUntil(timeoutMillis = 5_000) {
                compose.onAllNodesWithTag("background_stop").fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithTag("background_stop").assertIsDisplayed().performClick()
            compose.waitUntil(timeoutMillis = 5_000) {
                compose.onAllNodesWithTag("background_stop").fetchSemanticsNodes().isEmpty()
            }
        } finally {
            compose.runOnUiThread {
                com.affilemanager.app.media.BackgroundPlaybackService.stop(application)
                viewModel.closePreview()
            }
            fixtureRoot.deleteRecursively()
        }
    }

    @Test
    fun archivePreviewNavigatesFoldersWithoutShowingDescendantPathsAtRoot() {
        val application = ApplicationProvider.getApplicationContext<AFFileManagerApplication>()
        val fixtureRoot = File(requireNotNull(application.getExternalFilesDir("archive-navigation")), "current")
        fixtureRoot.deleteRecursively()
        require(fixtureRoot.mkdirs())
        try {
            val archive = File(fixtureRoot, "archyvo-medis.zip").also(::createArchive)
            val validationRoot = requireNotNull(application.getExternalFilesDir("validation"))
            archive.copyTo(File(validationRoot, "archive-navigation-test.zip"), overwrite = true)
            val repository = LocalFileRepository(application)
            val viewModel = ViewModelProvider(compose.activity)[MainViewModel::class.java]

            compose.runOnUiThread { viewModel.open(repository.toEntry(archive)) }
            compose.waitUntil(timeoutMillis = 10_000) {
                compose.onAllNodesWithText("Archive root").fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithText("Archive root").assertIsDisplayed()
            compose.onNodeWithTag("directory_toolbar_archive").assertIsDisplayed()
            compose.onNodeWithTag("directory_search_archive").assertIsDisplayed()
            compose.onNodeWithTag("directory_layout_archive").assertIsDisplayed()
            compose.onNodeWithText("Aplankas").assertIsDisplayed()
            compose.onNodeWithText("šaknis.txt").assertIsDisplayed()
            assertTrue(compose.onAllNodesWithText("viduje.txt").fetchSemanticsNodes().isEmpty())
            assertTrue(compose.onAllNodesWithText("Aplankas/viduje.txt").fetchSemanticsNodes().isEmpty())
            compose.waitForIdle()
            captureRoot(File(validationRoot, "preview-archive-root.png"))

            compose.onNodeWithText("Aplankas").performClick()
            compose.waitUntil(timeoutMillis = 10_000) {
                compose.onAllNodesWithText("viduje.txt").fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithText("viduje.txt").assertIsDisplayed()
            compose.onNodeWithText("Giliau").assertIsDisplayed()
            assertTrue(compose.onAllNodesWithText("gilus.txt").fetchSemanticsNodes().isEmpty())
            compose.waitForIdle()
            captureRoot(File(validationRoot, "preview-archive-folder.png"))

            compose.onNodeWithText("viduje.txt").performClick()
            compose.waitUntil(10_000) { viewModel.preview.value is com.affilemanager.app.ui.PreviewTarget.ArchiveEntry }
            compose.waitUntil(10_000) {
                compose.onAllNodesWithTag("directory_toolbar_archive").fetchSemanticsNodes().isEmpty()
            }
            compose.waitForIdle()
            compose.runOnUiThread { viewModel.closePreview() }
            compose.waitUntil(10_000) { viewModel.preview.value is com.affilemanager.app.ui.PreviewTarget.Archive }
            compose.onNodeWithText("viduje.txt").assertIsDisplayed()
            compose.onNodeWithText("Giliau").assertIsDisplayed()
            assertTrue(compose.onAllNodesWithText("šaknis.txt").fetchSemanticsNodes().isEmpty())

            compose.onNodeWithText("Giliau").performClick()
            compose.waitUntil(timeoutMillis = 10_000) {
                compose.onAllNodesWithText("gilus.txt").fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithText("gilus.txt").assertIsDisplayed()
            compose.onNodeWithContentDescription("Return to the previous archive folder").performClick()
            compose.onNodeWithText("viduje.txt").assertIsDisplayed()
            assertTrue(compose.onAllNodesWithText("gilus.txt").fetchSemanticsNodes().isEmpty())
            compose.runOnUiThread { viewModel.closePreview() }
        } finally {
            fixtureRoot.deleteRecursively()
        }
    }

    @Test fun archiveChildReturnRestoresBothLayoutsAndRecreationButNewArchiveStartsAtTop() {
        val app = ApplicationProvider.getApplicationContext<AFFileManagerApplication>()
        val fixture = File(app.cacheDir, "archive-scroll-${System.nanoTime()}.zip")
        val vm = ViewModelProvider(compose.activity)[MainViewModel::class.java]
        try {
            ZipOutputStream(fixture.outputStream()).use { zip ->
                repeat(80) { index ->
                    zip.putNextEntry(ZipEntry("Folder/entry-${index.toString().padStart(3, '0')}.txt"))
                    zip.write("Private archive fixture $index".toByteArray())
                    zip.closeEntry()
                }
            }
            val original = MessageDigest.getInstance("SHA-256").digest(fixture.readBytes())
            for (grid in listOf(false, true)) {
                compose.runOnUiThread { vm.open(LocalFileRepository(app).toEntry(fixture)) }
                compose.waitUntil(10_000) { vm.preview.value is com.affilemanager.app.ui.PreviewTarget.Archive }
                val target = vm.preview.value as com.affilemanager.app.ui.PreviewTarget.Archive
                compose.runOnUiThread { vm.updateArchiveBrowser(target.browser.id) {
                    it.copy(display = com.affilemanager.app.data.DirectoryDisplayDefaults(
                        com.affilemanager.app.data.DirectoryDisplaySettings(layoutMode = if (grid) com.affilemanager.app.data.DirectoryLayoutMode.GRID else com.affilemanager.app.data.DirectoryLayoutMode.LIST),
                        com.affilemanager.app.model.SortMode.NAME, com.affilemanager.app.model.SortDirection.ASCENDING))
                } }
                compose.onNodeWithText("Folder").performClick()
                val tag = if (grid) "archive_entries_grid" else "archive_entries_list"
                compose.waitUntil(10_000) { compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty() }
                compose.onNodeWithTag(tag).performScrollToIndex(20)
                compose.onNodeWithText("entry-020.txt").assertIsDisplayed()
                compose.waitForIdle()
                val key = com.affilemanager.app.ui.FileScrollKey(target.browser.id, "Folder", grid)
                val position = vm.fileScrollPosition(key)
                assertTrue("Scroll was not recorded for $grid", position.firstVisibleItemIndex > 0)
                compose.onNodeWithText("entry-020.txt").performClick()
                compose.waitUntil(10_000) { vm.preview.value is com.affilemanager.app.ui.PreviewTarget.ArchiveEntry }
                compose.waitUntil(10_000) { compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isEmpty() }
                assertTrue(androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().uiAutomation
                    .performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_BACK))
                compose.waitUntil(10_000) { compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty() }
                compose.onNodeWithText("entry-020.txt").assertIsDisplayed()
                assertEquals(position, vm.fileScrollPosition(key))
                compose.activityRule.scenario.recreate()
                compose.onNodeWithText("entry-020.txt").assertIsDisplayed()
                assertEquals(position, vm.fileScrollPosition(key))
                compose.runOnUiThread { vm.closePreview(); vm.open(LocalFileRepository(app).toEntry(fixture)) }
                compose.waitUntil(10_000) { (vm.preview.value as? com.affilemanager.app.ui.PreviewTarget.Archive)?.let { it.browser.id != target.browser.id } == true }
                compose.onNodeWithText("Folder").assertIsDisplayed().performClick()
                compose.onNodeWithText("entry-000.txt").assertIsDisplayed()
                compose.runOnUiThread { vm.closePreview() }
                org.junit.Assert.assertArrayEquals(original, MessageDigest.getInstance("SHA-256").digest(fixture.readBytes()))
            }
        } finally { compose.runOnUiThread { vm.closePreview() }; fixture.delete() }
    }

    @Test
    fun actionViewContentUriOpensInternallyAndManifestAdvertisesFileTypes() {
        val application = ApplicationProvider.getApplicationContext<AFFileManagerApplication>()
        val activity = compose.activity
        val launchIntent = Intent(activity.intent)
        val fixture = File(requireNotNull(application.getExternalFilesDir("incoming-view")), "incoming.png")
        try {
            fixture.parentFile?.mkdirs()
            createImage(fixture)
            val uri = FileProvider.getUriForFile(application, "${application.packageName}.files", fixture)
            val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "image/png")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }

            @Suppress("DEPRECATION")
            val handlers = application.packageManager.queryIntentActivities(viewIntent, PackageManager.MATCH_DEFAULT_ONLY)
            assertTrue(handlers.any { it.activityInfo.packageName == application.packageName })

            val editIntent = Intent(Intent.ACTION_EDIT).apply {
                setDataAndType(uri, "text/plain")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            }
            @Suppress("DEPRECATION")
            val editHandlers = application.packageManager.queryIntentActivities(editIntent, PackageManager.MATCH_DEFAULT_ONLY)
            assertTrue(editHandlers.any { it.activityInfo.packageName == application.packageName })

            compose.runOnUiThread { compose.activity.onNewIntent(viewIntent) }
            compose.waitUntil(timeoutMillis = 10_000) {
                compose.onAllNodesWithContentDescription(fixture.name, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithText("image/png", substring = true).fetchSemanticsNode()
            compose.runOnUiThread { ViewModelProvider(compose.activity)[MainViewModel::class.java].closePreview() }
        } finally {
            // ACTION_VIEW deliberately changes the singleTask Activity's intent.
            // Restore the test launch identity so ActivityScenario can track its destruction.
            compose.runOnUiThread { activity.intent = launchIntent }
            fixture.delete()
        }
    }

    @Test
    fun removableStoragePathsCanBeSharedAndUsbAttachmentCanLaunchAf() {
        val application = ApplicationProvider.getApplicationContext<AFFileManagerApplication>()
        listOf(
            File("/storage/AF_REMOVABLE_TEST/example.mp4"),
            File("/mnt/media_rw/AF_REMOVABLE_TEST/example.mp4"),
        ).forEach { removableFile ->
            val uri = FileProvider.getUriForFile(application, "${application.packageName}.files", removableFile)
            assertEquals("content", uri.scheme)
        }

        @Suppress("DEPRECATION")
        val handlers = application.packageManager.queryIntentActivities(Intent(UsbManager.ACTION_USB_DEVICE_ATTACHED), 0)
        assertTrue(handlers.any { it.activityInfo.packageName == application.packageName })
    }

    @Test
    fun malformedPngShowsAnErrorInsteadOfCrashingTheProcess() {
        val application = ApplicationProvider.getApplicationContext<AFFileManagerApplication>()
        val fixture = File(requireNotNull(application.getExternalFilesDir("preview-lifecycle")), "broken-${System.nanoTime()}.png")
        try {
            fixture.parentFile?.mkdirs()
            fixture.writeText("tai nėra PNG")
            val entry = LocalFileRepository(application).toEntry(fixture)
            val viewModel = ViewModelProvider(compose.activity)[MainViewModel::class.java]

            compose.runOnUiThread { viewModel.open(entry) }
            compose.waitUntil(timeoutMillis = 10_000) {
                compose.onAllNodesWithText("Could not create the file preview").fetchSemanticsNodes().isNotEmpty()
            }
            compose.runOnUiThread { viewModel.closePreview() }
            compose.waitForIdle()
        } finally {
            fixture.delete()
        }
    }

    @Test
    fun textEditorUsesWorkingCopyAndRequiresExplicitConflictResolution() {
        val application = ApplicationProvider.getApplicationContext<AFFileManagerApplication>()
        val fixtureRoot = File(requireNotNull(application.getExternalFilesDir("edit-session")), "current")
        fixtureRoot.deleteRecursively()
        require(fixtureRoot.mkdirs())
        val source = File(fixtureRoot, "editable.txt").apply { writeText("original") }
        val validationRoot = requireNotNull(application.getExternalFilesDir("validation"))
        val viewModel = ViewModelProvider(compose.activity)[MainViewModel::class.java]
        try {
            compose.runOnUiThread { viewModel.open(LocalFileRepository(application).toEntry(source)) }
            compose.waitUntil(timeoutMillis = 10_000) {
                compose.onAllNodesWithTag("full-text-editor", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
            }
            replaceEditorText("edited in AF")
            compose.waitUntil(timeoutMillis = 10_000) { viewModel.fileEditState.value.text == "edited in AF" }
            compose.runOnIdle { assertEquals("original", source.readText()) }
            compose.waitForIdle()
            captureRoot(File(validationRoot, "preview-text-editor.png"))

            source.writeText("changed by another app")
            compose.onNodeWithTag("save-edit-original").assertIsEnabled().performClick()
            compose.onNodeWithText("The original file changed").assertIsDisplayed()
            compose.runOnIdle { assertEquals("changed by another app", source.readText()) }
            captureRoot(File(validationRoot, "preview-edit-conflict.png"))
            compose.onNodeWithTag("overwrite-edit-conflict").performClick()
            compose.waitUntil(timeoutMillis = 10_000) { source.readText() == "edited in AF" }
            compose.runOnUiThread { viewModel.closePreview() }
            compose.waitUntil(timeoutMillis = 10_000) {
                compose.onAllNodesWithTag("file-preview-dialog", useUnmergedTree = true).fetchSemanticsNodes().isEmpty()
            }
        } finally {
            fixtureRoot.deleteRecursively()
        }
    }

    @Test
    fun unknownLocalTextUsesTheSameExplicitEditorAndDoesNotWriteUntilSaved() {
        val application = ApplicationProvider.getApplicationContext<AFFileManagerApplication>()
        val directory = requireNotNull(application.getExternalFilesDir("editor-unknown"))
        val source = File.createTempFile("rules-", ".localtype", directory).apply { writeText("original\r\n") }
        val viewModel = ViewModelProvider(compose.activity)[MainViewModel::class.java]
        try {
            compose.runOnUiThread { viewModel.open(LocalFileRepository(application).toEntry(source)) }
            compose.onNodeWithTag("full-text-editor").assertDoesNotExist()
            compose.onNodeWithTag("preview_actions_menu").performClick()
            compose.onNodeWithTag("preview_edit_as_text").assertIsDisplayed().performClick()
            compose.waitUntil(10_000) { viewModel.fileEditState.value.text == "original\n" }

            replaceEditorText("edited\n")
            compose.waitUntil(10_000) { viewModel.fileEditState.value.text == "edited\n" }
            assertEquals("original\r\n", source.readText())
            compose.onNodeWithTag("save-edit-original").assertIsEnabled().performClick()
            compose.waitUntil(10_000) { !viewModel.fileEditState.value.saving && source.readText() == "edited\r\n" }
        } finally {
            compose.runOnUiThread { viewModel.discardFileEditAndClose() }
            source.delete()
        }
    }

    @Test
    fun textEditorSaveAsRebasesSubsequentSavesToTheChosenPhoneFile() {
        val application = ApplicationProvider.getApplicationContext<AFFileManagerApplication>()
        val fixtureRoot = File(requireNotNull(application.getExternalFilesDir("edit-save-as")), "current")
        fixtureRoot.deleteRecursively()
        val sourceDirectory = File(fixtureRoot, "source").apply { mkdirs() }
        val destinationDirectory = File(
            android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOWNLOADS),
            "AFSaveAs-${java.util.UUID.randomUUID()}",
        ).apply { check(mkdirs()) }
        val source = File(sourceDirectory, "original.txt").apply { writeText("original") }
        val destination = File(destinationDirectory, "renamed.txt")
        val viewModel = ViewModelProvider(compose.activity)[MainViewModel::class.java]
        try {
            compose.runOnUiThread { viewModel.open(LocalFileRepository(application).toEntry(source)) }
            compose.waitUntil(timeoutMillis = 10_000) {
                compose.onAllNodesWithTag("full-text-editor", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
            }
            replaceEditorText("first saved version")
            compose.runOnUiThread { viewModel.saveFileEditAsLocal(destinationDirectory.absolutePath, destination.name) }
            compose.waitUntil(timeoutMillis = 10_000) {
                destination.isFile && destination.readText() == "first saved version" &&
                    !viewModel.fileEditState.value.saving &&
                    (viewModel.fileEditState.value.session?.origin as? com.affilemanager.app.editing.EditOrigin.Local)?.path ==
                    destination.absolutePath
            }
            compose.runOnIdle {
                assertEquals("original", source.readText())
                assertEquals(destination.absolutePath, (viewModel.fileEditState.value.session?.origin as? com.affilemanager.app.editing.EditOrigin.Local)?.path)
            }
            application.contentResolver.query(
                android.provider.MediaStore.Files.getContentUri("external"),
                arrayOf(android.provider.MediaStore.MediaColumns.DISPLAY_NAME),
                "${android.provider.MediaStore.MediaColumns.DATA} = ?", arrayOf(destination.path), null,
            )!!.use { cursor ->
                assertTrue("Save as must publish the real saved file to Android's index", cursor.moveToFirst())
                assertEquals(destination.name, cursor.getString(0))
            }

            replaceEditorText("second saved version")
            compose.waitUntil(timeoutMillis = 10_000) { viewModel.fileEditState.value.text == "second saved version" }
            compose.runOnUiThread { viewModel.saveFileEdit() }
            compose.waitUntil(timeoutMillis = 10_000) { destination.readText() == "second saved version" }
            compose.runOnIdle { assertEquals("original", source.readText()) }
        } finally {
            compose.runOnUiThread { viewModel.closePreview() }
            compose.waitUntil(timeoutMillis = 10_000) {
                compose.onAllNodesWithTag("file-preview-dialog", useUnmergedTree = true).fetchSemanticsNodes().isEmpty()
            }
            fixtureRoot.deleteRecursively()
            check(destinationDirectory.deleteRecursively())
            kotlinx.coroutines.runBlocking { application.graph.sharedStorageIndex.changed(listOf(destinationDirectory)) }
        }
    }

    @Test
    fun fullTextEditorRendersItsPrimaryControls() {
        val application = ApplicationProvider.getApplicationContext<AFFileManagerApplication>()
        val fixtureRoot = File(requireNotNull(application.getExternalFilesDir("editor-smoke")), "current")
        fixtureRoot.deleteRecursively()
        require(fixtureRoot.mkdirs())
        val source = File(fixtureRoot, "sample.kt").apply { writeText("val answer = 42\n") }
        val viewModel = ViewModelProvider(compose.activity)[MainViewModel::class.java]
        try {
            compose.runOnUiThread { viewModel.open(LocalFileRepository(application).toEntry(source)) }
            compose.waitUntil(timeoutMillis = 10_000) {
                compose.onAllNodesWithTag("full-text-editor", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithContentDescription("Find and replace").assertIsDisplayed()
            compose.onNodeWithContentDescription("Go to line").assertIsDisplayed()
            compose.onNodeWithText("UTF-8").assertIsDisplayed()
        } finally {
            compose.runOnUiThread { viewModel.closePreview() }
            compose.waitUntil(timeoutMillis = 10_000) {
                compose.onAllNodesWithTag("file-preview-dialog", useUnmergedTree = true).fetchSemanticsNodes().isEmpty()
            }
            compose.waitForIdle()
            fixtureRoot.deleteRecursively()
        }
    }

    @Test
    fun closingEditorRemovesItsPrivateWorkingCopy() {
        val application = ApplicationProvider.getApplicationContext<AFFileManagerApplication>()
        val fixtureRoot = File(requireNotNull(application.getExternalFilesDir("editor-cleanup")), "current")
        fixtureRoot.deleteRecursively()
        require(fixtureRoot.mkdirs())
        val source = File(fixtureRoot, "temporary.txt").apply { writeText("temporary edit source") }
        val viewModel = ViewModelProvider(compose.activity)[MainViewModel::class.java]
        var workingCopy: File? = null
        try {
            compose.runOnUiThread { viewModel.open(LocalFileRepository(application).toEntry(source)) }
            compose.waitUntil(timeoutMillis = 10_000) {
                viewModel.fileEditState.value.session?.workingFile?.isFile == true
            }
            compose.runOnIdle {
                workingCopy = requireNotNull(viewModel.fileEditState.value.session).workingFile
                assertTrue(requireNotNull(workingCopy).isFile)
            }

            compose.runOnUiThread { viewModel.closePreview() }
            compose.waitUntil(timeoutMillis = 10_000) {
                compose.onAllNodesWithTag("file-preview-dialog", useUnmergedTree = true).fetchSemanticsNodes().isEmpty()
            }
            compose.waitUntil(timeoutMillis = 10_000) { requireNotNull(workingCopy).exists().not() }
            assertTrue(source.isFile)
            assertEquals("temporary edit source", source.readText())
        } finally {
            if (viewModel.preview.value != null) compose.runOnUiThread { viewModel.closePreview() }
            fixtureRoot.deleteRecursively()
        }
    }

    private fun openAndClose(
        viewModel: MainViewModel,
        entry: com.affilemanager.app.model.FileEntry,
        contentDescription: String,
        artifact: File?,
    ) {
        compose.runOnUiThread { viewModel.open(entry) }
        compose.waitUntil(timeoutMillis = 10_000) {
            compose.onAllNodesWithContentDescription(contentDescription, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        }
        compose.waitForIdle()
        artifact?.let { target ->
            target.parentFile?.mkdirs()
            target.outputStream().use { output ->
                assertTrue(
                    compose.onNodeWithContentDescription(contentDescription, useUnmergedTree = true)
                        .captureToImage()
                        .asAndroidBitmap()
                        .compress(Bitmap.CompressFormat.PNG, 100, output),
                )
            }
            assertTrue(target.isFile && target.length() > 0)
        }

        compose.runOnUiThread { viewModel.closePreview() }
        compose.waitUntil(timeoutMillis = 10_000) {
            compose.onAllNodesWithContentDescription(contentDescription, useUnmergedTree = true).fetchSemanticsNodes().isEmpty()
        }
        compose.waitForIdle()
    }

    private fun captureRoot(target: File) {
        captureTaggedNode("file-preview-dialog", target)
    }

    private fun verifyLegacyPdfTextCopy(application: AFFileManagerApplication, output: File) {
        compose.onNodeWithTag("pdf-select-text").assertIsDisplayed().performClick()
        val automation = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().uiAutomation
        fun findText(): android.view.accessibility.AccessibilityNodeInfo? {
            val root = automation.rootInActiveWindow ?: return null
            val queue = java.util.ArrayDeque<android.view.accessibility.AccessibilityNodeInfo>().apply { add(root) }
            var visited = 0
            try {
                while (queue.isNotEmpty()) {
                    check(++visited <= 4096)
                    val node = queue.removeFirst()
                    if (node.className == "android.widget.TextView" && node.text?.toString()?.startsWith("AF File Manager") == true) return node
                    for (index in 0 until node.childCount) node.getChild(index)?.let(queue::add)
                    node.recycle()
                }
            } finally { queue.forEach { it.recycle() } }
            return null
        }
        compose.waitUntil(10_000) { findText()?.also { it.recycle() } != null }
        val text = requireNotNull(findText())
        try {
            val fullText = text.text.toString()
            assertTrue(fullText.startsWith("AF File Manager"))
            assertTrue(text.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_FOCUS))
            lateinit var clipboard: ClipboardManager
            compose.runOnUiThread { clipboard = application.getSystemService(ClipboardManager::class.java) }
            for (length in listOf(2, fullText.length)) {
                val range = android.os.Bundle().apply {
                    putInt(android.view.accessibility.AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, 0)
                    putInt(android.view.accessibility.AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, length)
                }
                assertTrue(text.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_SET_SELECTION, range))
                assertTrue(text.refresh())
                assertEquals(0, text.textSelectionStart)
                assertEquals(length, text.textSelectionEnd)
                assertTrue(text.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_COPY))
                compose.waitUntil(5000) {
                    clipboard.primaryClip?.getItemAt(0)?.coerceToText(application)?.toString() == fullText.take(length)
                }
            }
            captureTaggedNode("pdf-text-selection-dialog", File(output, "preview-pdf-legacy-text.png"))
        } finally { text.recycle() }
        compose.onNodeWithTag("pdf-text-close").assertIsDisplayed().performClick()
        compose.onNodeWithTag("pdf-select-text").assertIsDisplayed()
    }

    private fun captureTaggedNode(tag: String, target: File) {
        target.parentFile?.mkdirs()
        if (android.os.Build.VERSION.SDK_INT < 28) {
            // Compose cannot capture Dialog windows on API26/27. Keep real
            // rendered evidence through public window/node bounds and pixels.
            compose.waitForIdle()
            val automation = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().uiAutomation
            automation.waitForIdle(250, 3000)
            val nodeBounds = compose.onNodeWithTag(tag, useUnmergedTree = true)
                .assertIsDisplayed().fetchSemanticsNode().boundsInWindow
            val nativeRoot = requireNotNull(automation.rootInActiveWindow)
            val window = android.graphics.Rect().also(nativeRoot::getBoundsInScreen)
            nativeRoot.recycle()
            val requested = android.graphics.Rect(
                window.left + kotlin.math.floor(nodeBounds.left).toInt(),
                window.top + kotlin.math.floor(nodeBounds.top).toInt(),
                window.left + kotlin.math.ceil(nodeBounds.right).toInt(),
                window.top + kotlin.math.ceil(nodeBounds.bottom).toInt(),
            )
            val screen = requireNotNull(automation.takeScreenshot()) { "Native preview pixels unavailable" }
            try {
                val visible = android.graphics.Rect(requested)
                check(visible.intersect(window) && visible.intersect(0, 0, screen.width, screen.height) && !visible.isEmpty)
                val crop = Bitmap.createBitmap(screen, visible.left, visible.top, visible.width(), visible.height())
                try { target.outputStream().use { assertTrue(crop.compress(Bitmap.CompressFormat.PNG, 100, it)) } }
                finally { crop.recycle() }
                File(target.path + ".capture.json").writeText(org.json.JSONObject()
                    .put("source", "actual UiAutomation pixels on API26/27")
                    .put("nodeBoundsInWindow", nodeBounds.toString()).put("nativeWindowBounds", window.flattenToString())
                    .put("tag", tag).put("requestedBounds", requested.flattenToString())
                    .put("visibleBounds", visible.flattenToString())
                    .put("screenWidth", screen.width).put("screenHeight", screen.height)
                    .put("clippedToScreen", requested != visible).toString())
            } finally { screen.recycle() }
            assertTrue(target.isFile && target.length() > 0)
            return
        }
        target.outputStream().use { output ->
            assertTrue(
                compose.onNodeWithTag(tag, useUnmergedTree = true)
                    .captureToImage()
                    .asAndroidBitmap()
                    .compress(Bitmap.CompressFormat.PNG, 100, output),
            )
        }
        assertTrue(target.isFile && target.length() > 0)
    }

    private fun replaceEditorText(value: String) {
        compose.onNodeWithTag("full-text-editor").performSemanticsAction(SemanticsActions.SetText) { action ->
            assertTrue(action(AnnotatedString(value)))
        }
    }

    private fun createImage(file: File) {
        val bitmap = createBitmap(960, 640, Bitmap.Config.ARGB_8888)
        try {
            val canvas = android.graphics.Canvas(bitmap)
            canvas.drawColor(Color.rgb(0, 121, 107))
            canvas.drawCircle(480f, 320f, 210f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(255, 193, 7) })
            file.outputStream().use { output -> assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)) }
        } finally {
            bitmap.recycle()
        }
    }

    private fun createWaveAudio(file: File) {
        val sampleRate = 8_000
        val sampleCount = sampleRate
        val dataBytes = sampleCount * 2
        val buffer = ByteBuffer.allocate(44 + dataBytes).order(ByteOrder.LITTLE_ENDIAN)
        buffer.put("RIFF".toByteArray(Charsets.US_ASCII))
        buffer.putInt(36 + dataBytes)
        buffer.put("WAVE".toByteArray(Charsets.US_ASCII))
        buffer.put("fmt ".toByteArray(Charsets.US_ASCII))
        buffer.putInt(16)
        buffer.putShort(1.toShort())
        buffer.putShort(1.toShort())
        buffer.putInt(sampleRate)
        buffer.putInt(sampleRate * 2)
        buffer.putShort(2.toShort())
        buffer.putShort(16.toShort())
        buffer.put("data".toByteArray(Charsets.US_ASCII))
        buffer.putInt(dataBytes)
        repeat(sampleCount) { buffer.putShort(0.toShort()) }
        file.writeBytes(buffer.array())
    }

    private fun createExifImage(file: File) {
        val bitmap = createBitmap(960, 640, Bitmap.Config.ARGB_8888)
        try {
            val canvas = android.graphics.Canvas(bitmap)
            canvas.drawColor(Color.rgb(37, 99, 235))
            file.outputStream().use { output -> assertTrue(bitmap.compress(Bitmap.CompressFormat.JPEG, 92, output)) }
        } finally {
            bitmap.recycle()
        }
        ExifInterface(file).apply {
            setAttribute(ExifInterface.TAG_MAKE, "AF Test Camera")
            setAttribute(ExifInterface.TAG_MODEL, "Metadata Fixture")
            setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL, "2025:08:09 13:05:06")
            setAttribute(ExifInterface.TAG_OFFSET_TIME_ORIGINAL, "+02:00")
            saveAttributes()
        }
    }

    private fun createPdf(file: File) {
        val document = PdfDocument()
        try {
            repeat(3) { index ->
                val page = document.startPage(PdfDocument.PageInfo.Builder(595, 842, index + 1).create())
                page.canvas.drawColor(Color.WHITE)
                page.canvas.drawText(
                    "AF File Manager PDF page ${index + 1}",
                    48f,
                    120f,
                    Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(0, 96, 100); textSize = 32f },
                )
                document.finishPage(page)
            }
            file.outputStream().use(document::writeTo)
        } finally {
            document.close()
        }
    }

    private fun createArchive(file: File) {
        ZipOutputStream(file.outputStream().buffered()).use { output ->
            listOf(
                "šaknis.txt" to "šaknis",
                "Aplankas/viduje.txt" to "viduje",
                "Aplankas/Giliau/gilus.txt" to "gilus",
            ).forEach { (name, content) ->
                output.putNextEntry(ZipEntry(name))
                output.write(content.toByteArray())
                output.closeEntry()
            }
        }
    }

    private fun fileDigest(file: File): String = MessageDigest.getInstance("SHA-256")
        .digest(file.readBytes())
        .joinToString("") { "%02x".format(it) }
}
