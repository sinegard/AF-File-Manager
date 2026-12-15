package com.affilemanager.app.security

import com.affilemanager.app.core.commitChanges
import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class AppLockRepository(private val context: Context) {
    companion object {
        private const val PREFS = "security_settings_v1"
        private const val KEY_ENABLED = "app_lock_enabled"
    }

    private val preferences = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val _enabled = MutableStateFlow(preferences.getBoolean(KEY_ENABLED, false))
    val enabled: StateFlow<Boolean> = _enabled.asStateFlow()

    fun setEnabled(enabled: Boolean) {
        check(preferences.commitChanges { putBoolean(KEY_ENABLED, enabled) }) { "Užrakto nustatymo įrašyti nepavyko" }
        _enabled.value = enabled
        if (enabled) com.affilemanager.app.widgets.AfWidgetProvider.hideLockedContent(context)
        else com.affilemanager.app.widgets.AfWidgetProvider.refresh(context)
    }
}
