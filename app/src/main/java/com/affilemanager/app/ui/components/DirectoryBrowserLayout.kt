package com.affilemanager.app.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import com.affilemanager.app.ui.theme.LocalAppearanceSettings

@Composable
internal fun DirectoryBrowserLayout(
    modifier: Modifier = Modifier,
    leading: @Composable ColumnScope.() -> Unit = {},
    bars: @Composable ColumnScope.() -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val atBottom = LocalAppearanceSettings.current.browserBarsAtBottom
    Column(modifier) {
        leading()
        repeat(2) { position ->
            val isBarSlot = (position == 0) != atBottom
            // Move the existing slots instead of recreating list or toolbar state.
            key(isBarSlot) {
                if (isBarSlot) bars() else content()
            }
        }
    }
}
