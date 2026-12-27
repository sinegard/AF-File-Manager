package com.affilemanager.app

import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.affilemanager.app.transfer.NearbyEntry
import com.affilemanager.app.ui.AppLockOverlay
import com.affilemanager.app.ui.IncomingShareUiState
import com.affilemanager.app.ui.MainViewModel
import com.affilemanager.app.ui.authenticate
import com.affilemanager.app.ui.components.LocalFeatureVisibility
import com.affilemanager.app.ui.components.LocalStorageRoots
import com.affilemanager.app.ui.localization.AppLanguageManager
import com.affilemanager.app.ui.localization.UiTranslator
import com.affilemanager.app.ui.screens.NearbySendDialog
import com.affilemanager.app.ui.theme.AFFileManagerTheme

/** Show only the normal sender over the calling app. Sharing never grants permission to send. */
class NearbyDevicesShare : AppCompatActivity() {
    private var unlocked by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        AppLanguageManager.ensureEnglishDefault(this)
        super.onCreate(savedInstanceState)
        val request = intent.toIncomingShareRequest(this)
        if (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0 ||
            request?.entry != NearbyEntry.DISCOVER || request.error != null || request.uris.isEmpty()) {
            finish()
            return
        }
        val selection = IncomingShareUiState(System.nanoTime(), request.uris, NearbyEntry.DISCOVER)
        enableEdgeToEdge()
        val graph = (application as AFFileManagerApplication).graph
        setContent {
            val settings by graph.appearance.settings.collectAsStateWithLifecycle()
            val locked by graph.appLock.enabled.collectAsStateWithLifecycle()
            var error by remember { mutableStateOf<String?>(null) }
            AFFileManagerTheme(settings = settings) {
                if (locked && !unlocked) {
                    AppLockOverlay(onUnlock = {
                        authenticate(this@NearbyDevicesShare,
                            UiTranslator.translate("Atrakinti AF File Manager", resources.configuration.locales[0].language),
                            { unlocked = true }, { error = it })
                    }, onCancel = { finish() }, message = error)
                } else {
                    val vm: MainViewModel = viewModel()
                    val visibility by vm.featureVisibility.collectAsStateWithLifecycle()
                    val roots by vm.roots.collectAsStateWithLifecycle()
                    CompositionLocalProvider(LocalFeatureVisibility provides visibility, LocalStorageRoots provides roots) {
                        NearbySendDialog(vm, selection, onIncomingShareConsumed = {}, onDismiss = { finish() })
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if ((application as AFFileManagerApplication).graph.appLock.enabled.value) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }

    override fun onStop() {
        unlocked = false
        super.onStop()
    }
}
