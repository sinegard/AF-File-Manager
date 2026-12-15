package com.affilemanager.app.ui.components

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.MaterialTheme
import com.affilemanager.app.ui.theme.AfSurface as Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import com.affilemanager.app.ui.theme.AfDialog
import com.affilemanager.app.ui.theme.dialogDecorFitsSystemWindows
import com.affilemanager.app.ui.localization.LText
import com.affilemanager.app.ui.localization.uiText

/**
 * AF's adaptive dialog structure. Short forms wrap their content while long lists and forms use
 * the available height, keeping actions predictable without imitating another product.
 */
@Composable
fun AfModalDialog(
    title: String,
    icon: ImageVector,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    onClose: () -> Unit = onDismissRequest,
    subtitle: String? = null,
    translateTitle: Boolean = true,
    showFooter: Boolean = true,
    expandedContent: Boolean = false,
    decorFitsSystemWindows: Boolean = true,
    compactHeightThreshold: Dp = 300.dp,
    minimumContentHeight: Dp = 0.dp,
    actions: @Composable () -> Unit,
    content: @Composable BoxScope.() -> Unit,
) {
    val fitsSystemWindows = dialogDecorFitsSystemWindows(decorFitsSystemWindows)
    AfDialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = fitsSystemWindows),
    ) {
        // As in AfAlertDialog, pre-R must not remeasure a wrap-content window
        // from the insets produced by its own last resize.
        val legacyWindow = android.os.Build.VERSION.SDK_INT < 30
        BoxWithConstraints(
            modifier = (if (legacyWindow) Modifier.fillMaxSize() else Modifier)
                .then(if (fitsSystemWindows) Modifier else Modifier.systemBarsPadding())
                .imePadding().semantics { testTagsAsResourceId = true },
            contentAlignment = Alignment.Center,
        ) {
            if (legacyWindow) {
                Box(Modifier.matchParentSize().pointerInput(onDismissRequest) {
                    detectTapGestures { onDismissRequest() }
                })
            }
            val maximumDialogHeight = maxHeight * 0.92f
            val density = LocalDensity.current
            val localeKey = LocalConfiguration.current.locales.toLanguageTags()
            var headerPixels by remember(title, subtitle, localeKey, maxWidth, density.density, density.fontScale) { mutableIntStateOf(0) }
            var footerPixels by remember(showFooter, localeKey, maxWidth, density.density, density.fontScale) { mutableIntStateOf(0) }
            val chromeMeasured = headerPixels > 0 && (!showFooter || footerPixels > 0)
            // A selector may have fixed search/help around its list. Other expanded
            // forms retain their existing, independently scrollable content contract.
            val usefulBodyHeight = minimumContentHeight.coerceAtLeast(50.dp)
            val compactHeight = if (chromeMeasured) {
                with(density) { maximumDialogHeight.toPx() < headerPixels + (if (showFooter) footerPixels else 0) + usefulBodyHeight.toPx() }
            } else maximumDialogHeight < compactHeightThreshold
            Surface(
                modifier = Modifier
                    .widthIn(max = 760.dp)
                    .fillMaxWidth(0.94f)
                    .then(
                        if (expandedContent) Modifier.height(maximumDialogHeight)
                        else Modifier.heightIn(max = maximumDialogHeight),
                    )
                    .then(modifier),
                shape = MaterialTheme.shapes.extraLarge,
                color = com.affilemanager.app.ui.theme.popupColor(),
                tonalElevation = 0.dp,
            ) {
                com.affilemanager.app.ui.theme.PopupContent {
                // A landscape keyboard can leave less room than the header and footer
                // together. Let the whole short dialog scroll instead of clipping actions.
                // Keep the content slot bounded so nested lists still receive finite height.
                Column(modifier = if (compactHeight) Modifier.verticalScroll(rememberScrollState()) else Modifier) {
                    Row(
                        modifier = Modifier.fillMaxWidth().wrapContentHeight(unbounded = true)
                            .onSizeChanged { headerPixels = it.height }
                            .padding(horizontal = 18.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(icon, contentDescription = null)
                        Column(modifier = Modifier.weight(1f)) {
                            if (translateTitle) {
                                LText(
                                    title,
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                )
                            } else {
                                Text(
                                    title,
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            subtitle?.let {
                                LText(
                                    it,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        IconButton(onClick = onClose) {
                            Icon(Icons.Rounded.Close, contentDescription = uiText("Uždaryti"))
                        }
                    }
                    HorizontalDivider()
                    Box(
                        modifier = Modifier.fillMaxWidth().then(
                            if (compactHeight && minimumContentHeight > 0.dp) Modifier.height(
                                (300.dp * density.fontScale.coerceAtLeast(1f)).coerceAtLeast(minimumContentHeight),
                            )
                            else if (compactHeight) Modifier.heightIn(max = 300.dp)
                            else Modifier.weight(1f, fill = expandedContent),
                        ),
                        content = content,
                    )
                    if (showFooter) {
                        HorizontalDivider()
                        FlowRow(
                            modifier = Modifier.fillMaxWidth().wrapContentHeight(unbounded = true)
                                .onSizeChanged { footerPixels = it.height }.padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                            itemVerticalAlignment = Alignment.CenterVertically,
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) { actions() }
                    }
                }
            }
            }
        }
    }
}
