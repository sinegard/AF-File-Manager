package com.affilemanager.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.Close
import com.affilemanager.app.ui.theme.AfDropdownMenu as DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Checkbox
import com.affilemanager.app.ui.theme.AfButton as Button
import com.affilemanager.app.ui.theme.AfCard as Card
import com.affilemanager.app.ui.theme.AfFilterChip as FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.affilemanager.app.cleanup.DeviceCleanupApp
import com.affilemanager.app.core.FileSystemRules
import com.affilemanager.app.ui.DeviceCleanupUiState
import com.affilemanager.app.ui.components.AfModalDialog
import com.affilemanager.app.ui.components.AfPullToRefresh
import com.affilemanager.app.ui.components.ProviderAppVisual
import com.affilemanager.app.ui.localization.LText
import com.affilemanager.app.ui.localization.rememberLocalizedDateTimeFormat
import com.affilemanager.app.ui.localization.uiText
import java.text.DateFormat
import java.util.Date

private enum class DeviceCleanupPage { UNUSED_APPS, APP_CACHE, RUNNING_APPS, HEAVY_APPS }
private enum class CleanupSort { DEFAULT, NAME, SIZE }

@Composable
internal fun DeviceCleanupDialog(
    state: DeviceCleanupUiState,
    onDismiss: () -> Unit,
    onRefresh: () -> Unit,
    onGrantUsageAccess: () -> Unit,
    onOpenAppSettings: (String) -> Unit,
    onUninstall: (String) -> Unit,
    onForceStop: (String) -> Unit,
    onReviewTemporaryFiles: (() -> Unit)? = null,
) {
    if (!state.open) return
    var page by remember { mutableStateOf(DeviceCleanupPage.UNUSED_APPS) }
    var clearCacheApp by remember { mutableStateOf<DeviceCleanupApp?>(null) }
    var forceStopApp by remember { mutableStateOf<DeviceCleanupApp?>(null) }
    var menu by remember { mutableStateOf(false) }
    var sort by remember { mutableStateOf(CleanupSort.DEFAULT) }
    var descending by remember { mutableStateOf(true) }
    var selecting by remember(page) { mutableStateOf(false) }
    var selected by remember(page) { mutableStateOf(emptySet<String>()) }
    var selectedOnly by remember(page) { mutableStateOf(false) }
    val lifecycleOwner = LocalLifecycleOwner.current
    val refresh by rememberUpdatedState(onRefresh)
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME) refresh() }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val snapshot = state.snapshot
    val pageApps = when (page) {
        DeviceCleanupPage.UNUSED_APPS -> snapshot?.unusedApps.orEmpty()
        DeviceCleanupPage.APP_CACHE -> snapshot?.cachedApps.orEmpty()
        DeviceCleanupPage.RUNNING_APPS -> snapshot?.runningApps.orEmpty()
        DeviceCleanupPage.HEAVY_APPS -> snapshot?.heavyApps.orEmpty()
    }
    val apps = remember(pageApps, sort, descending, selectedOnly, selected, page) {
        val filtered = pageApps.filter { !selectedOnly || it.packageName in selected }
        when (sort) {
            CleanupSort.DEFAULT -> filtered
            CleanupSort.NAME -> filtered.sortedWith(compareBy<DeviceCleanupApp> { it.label.lowercase(java.util.Locale.ROOT) }
                .thenBy { it.packageName }).let { if (descending) it.reversed() else it }
            CleanupSort.SIZE -> filtered.sortedWith(compareBy<DeviceCleanupApp> {
                val bytes = when (page) {
                    DeviceCleanupPage.RUNNING_APPS -> it.ramBytes
                    DeviceCleanupPage.APP_CACHE -> it.cacheBytes
                    else -> it.storageBytes
                }
                bytes == null
            }.thenComparator { a, b ->
                fun size(app: DeviceCleanupApp) = when (page) {
                    DeviceCleanupPage.RUNNING_APPS -> app.ramBytes
                    DeviceCleanupPage.APP_CACHE -> app.cacheBytes
                    else -> app.storageBytes
                } ?: 0L
                if (descending) size(b).compareTo(size(a)) else size(a).compareTo(size(b))
            }.thenBy { it.packageName })
        }
    }
    AfModalDialog(
        title = "Įrenginio valymas",
        subtitle = "Tik peržiūra — AF nieko nešalina be jūsų patvirtinimo",
        icon = Icons.Rounded.CleaningServices,
        onDismissRequest = onDismiss,
        expandedContent = true,
        modifier = Modifier.testTag("device_cleanup_dialog"),
        actions = {
            TextButton(
                onClick = onRefresh,
                enabled = !state.loading,
            ) { LText("Atnaujinti") }
            TextButton(onClick = onDismiss) { LText("Uždaryti") }
        },
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                if (!selecting && onReviewTemporaryFiles != null) {
                    TextButton(onClick = onReviewTemporaryFiles, modifier = Modifier.weight(1f).testTag("device_cleanup_temporary")) {
                        LText("Laikini failai")
                    }
                }
                if (selecting) {
                    Text("${selected.size} / ${pageApps.size}", Modifier.weight(1f))
                    IconButton(onClick = { selecting = false; selected = emptySet(); selectedOnly = false }) {
                        Icon(Icons.Rounded.Close, uiText("Atšaukti"))
                    }
                } else if (onReviewTemporaryFiles == null) Box(Modifier.weight(1f))
                Box {
                    IconButton(onClick = { menu = true }, modifier = Modifier.testTag("cleanup_overflow")) {
                        Icon(Icons.Rounded.MoreVert, uiText("Veiksmai"))
                    }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(text = { LText("Pasirinkti") }, leadingIcon = { Icon(Icons.Rounded.CheckBox, null) },
                            onClick = { selecting = true; menu = false }, modifier = Modifier.testTag("cleanup_select"))
                        DropdownMenuItem(text = { LText("Pasirinkti visus") }, enabled = pageApps.isNotEmpty(), onClick = {
                            selecting = true
                            selected = if (pageApps.all { it.packageName in selected }) emptySet() else pageApps.map { it.packageName }.toSet()
                            menu = false
                        }, modifier = Modifier.testTag("cleanup_select_all"))
                        if (selecting) DropdownMenuItem(text = { LText(if (selectedOnly) "Rodyti visus" else "Rodyti pasirinktus") },
                            enabled = selected.isNotEmpty() || selectedOnly, onClick = { selectedOnly = !selectedOnly; menu = false })
                        DropdownMenuItem(text = { LText("Pavadinimas") }, leadingIcon = { Icon(Icons.AutoMirrored.Rounded.Sort, null) },
                            onClick = { sort = CleanupSort.NAME; descending = false; menu = false }, modifier = Modifier.testTag("cleanup_sort_name"))
                        DropdownMenuItem(text = { LText("Dydis") }, leadingIcon = { Icon(Icons.AutoMirrored.Rounded.Sort, null) },
                            onClick = { sort = CleanupSort.SIZE; descending = true; menu = false }, modifier = Modifier.testTag("cleanup_sort_size"))
                        DropdownMenuItem(text = { LText(if (descending) "Didėjančiai" else "Mažėjančiai") },
                            onClick = { descending = !descending; if (sort == CleanupSort.DEFAULT) sort = CleanupSort.SIZE; menu = false })
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(
                    selected = page == DeviceCleanupPage.HEAVY_APPS,
                    onClick = { page = DeviceCleanupPage.HEAVY_APPS },
                    label = { LText("Didelės programos") },
                    modifier = Modifier.testTag("cleanup_heavy_tab"),
                )
                FilterChip(
                    selected = page == DeviceCleanupPage.UNUSED_APPS,
                    onClick = { page = DeviceCleanupPage.UNUSED_APPS },
                    label = { LText("Nenaudojamos programos") },
                    modifier = Modifier.testTag("cleanup_unused_tab"),
                )
                FilterChip(
                    selected = page == DeviceCleanupPage.APP_CACHE,
                    onClick = { page = DeviceCleanupPage.APP_CACHE },
                    label = { LText("Programų talpykla") },
                    modifier = Modifier.testTag("cleanup_cache_tab"),
                )
                FilterChip(
                    selected = page == DeviceCleanupPage.RUNNING_APPS,
                    onClick = { page = DeviceCleanupPage.RUNNING_APPS },
                    label = { LText("Veikiančios programos") },
                    modifier = Modifier.testTag("cleanup_running_tab"),
                )
            }
            if (state.loading) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            if (state.loading && snapshot == null) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    LText("Nuskaitomos programos…")
                }
            } else if (state.error != null && snapshot == null) {
                Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        LText(state.error, color = MaterialTheme.colorScheme.error)
                        OutlinedButton(onClick = onRefresh) { LText("Bandyti dar kartą") }
                    }
                }
            } else if (snapshot == null) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    OutlinedButton(onClick = onRefresh) { LText("Bandyti dar kartą") }
                }
            } else if (page != DeviceCleanupPage.RUNNING_APPS && !snapshot.usageAccessGranted) {
                Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        LText("Norint apskaičiuoti nenaudojamas programas ir teikėjo nurodytus talpyklos dydžius, reikia Android naudojimo prieigos.")
                        Button(onClick = onGrantUsageAccess) { LText("Atidaryti naudojimo prieigos nustatymus") }
                        LText("AF nevalo kitų programų talpyklos ir nešalina programų be Android patvirtinimo.", style = MaterialTheme.typography.bodySmall)
                    }
                }
            } else if (page == DeviceCleanupPage.RUNNING_APPS && !snapshot.privilegedAppAccessAvailable) {
                Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        LText("Veikiančių programų atmintį ir jų stabdymą Android leidžia tik per aktyvią Root arba Shizuku prieigą.")
                        LText("Įjunkite Root arba Shizuku skiltyje „Daugiau“, tada atnaujinkite šį sąrašą.", style = MaterialTheme.typography.bodySmall)
                    }
                }
            } else {
                state.error?.let { LText(it, modifier = Modifier.padding(16.dp), color = MaterialTheme.colorScheme.error) }
                if (page == DeviceCleanupPage.RUNNING_APPS) {
                    snapshot.privilegedAppAccessError?.let {
                        LText(it, modifier = Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.error)
                    }
                    if (snapshot.runningAppsTruncated) {
                        LText("Rodomos pirmos 500 veikiančių programų", modifier = Modifier.padding(horizontal = 16.dp))
                    }
                } else if (snapshot.appsTruncated) {
                    LText("Rodomi pirmi 500 programų įrašų", modifier = Modifier.padding(horizontal = 16.dp))
                }
                if (page == DeviceCleanupPage.UNUSED_APPS && !snapshot.usageHistoryAvailable) {
                    LText("Naudojimo statistika nepasiekiama", modifier = Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.error)
                }
                if (page == DeviceCleanupPage.APP_CACHE && snapshot.cacheSizesAvailable.not()) {
                    LText(
                        "Ši Android versija neatskleidžia kitų programų talpyklos dydžių. Peržiūrėkite juos programos sistemos nustatymuose.",
                        modifier = Modifier.padding(horizontal = 16.dp),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                AfPullToRefresh(
                    isRefreshing = state.loading,
                    onRefresh = onRefresh,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    testTag = "pull_to_refresh_device_cleanup",
                ) {
                    if (apps.isEmpty() && !state.loading) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            LText(if (page == DeviceCleanupPage.UNUSED_APPS) {
                                if (snapshot.usageHistoryAvailable) "Nė viena programa neatitinka 90 dienų taisyklės" else "Naudojimo statistika nepasiekiama"
                            } else if (page == DeviceCleanupPage.APP_CACHE) {
                                "Nėra pasiekiamų talpyklos dydžių"
                            } else if (page == DeviceCleanupPage.HEAVY_APPS) {
                                "Nėra pasiekiamų programų"
                            } else if (snapshot.privilegedAppAccessError != null) {
                                "Veikiančių programų nuskaityti nepavyko"
                            } else {
                                "Nėra veikiančių naudotojo programų"
                            })
                        }
                    } else {
                        LazyColumn(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(apps, key = DeviceCleanupApp::packageName) { app ->
                                DeviceCleanupAppRow(
                                    app = app,
                                    showCache = page == DeviceCleanupPage.APP_CACHE,
                                    showRam = page == DeviceCleanupPage.RUNNING_APPS,
                                    showStorage = page == DeviceCleanupPage.HEAVY_APPS,
                                    selected = if (selecting) app.packageName in selected else null,
                                    onSelect = { selected = if (app.packageName in selected) selected - app.packageName else selected + app.packageName },
                                    onOpenSettings = { onOpenAppSettings(app.packageName) },
                                    onUninstall = { onUninstall(app.packageName) },
                                    onClearCache = { clearCacheApp = app },
                                    onForceStop = { forceStopApp = app },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
    clearCacheApp?.let { app ->
        AfModalDialog(
            title = "Išvalyti talpyklą",
            subtitle = app.label,
            icon = Icons.Rounded.CleaningServices,
            onDismissRequest = { clearCacheApp = null },
            modifier = Modifier.testTag("cleanup_cache_instructions"),
            actions = {
                TextButton(onClick = { clearCacheApp = null }) { LText("Atšaukti") }
                TextButton(onClick = { clearCacheApp = null; onOpenAppSettings(app.packageName) }, modifier = Modifier.testTag("cleanup_cache_settings")) {
                    LText("Atidaryti nustatymus")
                }
            },
        ) {
            LText(
                "Android nustatymuose atverkite „Saugykla ir talpykla“, tada „Išvalyti talpyklą“. Nesirinkite duomenų išvalymo. AF kitų programų talpyklos tiesiogiai nevalo.",
                modifier = Modifier.padding(20.dp),
            )
        }
    }
    forceStopApp?.let { app ->
        AfModalDialog(
            title = "Sustabdyti programą?",
            subtitle = app.label,
            icon = Icons.Rounded.Stop,
            onDismissRequest = { forceStopApp = null },
            modifier = Modifier.testTag("cleanup_force_stop_confirmation"),
            actions = {
                TextButton(onClick = { forceStopApp = null }) { LText("Atšaukti") }
                TextButton(
                    onClick = {
                        forceStopApp = null
                        onForceStop(app.packageName)
                    },
                    enabled = !state.loading,
                    modifier = Modifier.testTag("cleanup_force_stop_confirm"),
                ) { LText("Sustabdyti", color = MaterialTheme.colorScheme.error) }
            },
        ) {
            LText(
                "Programa bus priverstinai sustabdyta. Neišsaugotas jos darbas gali būti prarastas.",
                modifier = Modifier.padding(20.dp),
            )
        }
    }
}

@Composable
private fun DeviceCleanupAppRow(
    app: DeviceCleanupApp,
    showCache: Boolean,
    showRam: Boolean,
    showStorage: Boolean,
    selected: Boolean?,
    onSelect: () -> Unit,
    onOpenSettings: () -> Unit,
    onUninstall: () -> Unit,
    onClearCache: () -> Unit,
    onForceStop: () -> Unit,
) {
    val dateFormat = rememberLocalizedDateTimeFormat(DateFormat.MEDIUM, DateFormat.SHORT)
    Card(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
        Row(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            if (selected != null) Checkbox(checked = selected, onCheckedChange = { onSelect() },
                modifier = Modifier.testTag("cleanup_selected_${app.packageName}"))
            ProviderAppVisual(
                packageName = app.packageName,
                fallbackIcon = Icons.Rounded.Apps,
                targetSize = 40.dp,
                modifier = Modifier.size(40.dp).testTag("cleanup_icon_${app.packageName}"),
            )
            Column(modifier = Modifier.weight(1f).padding(start = 10.dp)) {
                Text(app.label, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(app.packageName, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                LText(
                    if (showRam) {
                        app.ramBytes?.let(FileSystemRules::humanBytes) ?: "RAM dydis nepasiekiamas"
                    } else if (showStorage) {
                        app.storageBytes?.let(FileSystemRules::humanBytes) ?: "Dydis nepasiekiamas"
                    } else if (showCache) {
                        app.cacheBytes?.let(FileSystemRules::humanBytes) ?: "Talpyklos dydis nepasiekiamas"
                    } else {
                        app.lastUsedMillis?.let { dateFormat.format(Date(it)) }
                            ?: "Nėra užregistruoto naudojimo per pasiekiamą laikotarpį"
                    },
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            IconButton(onClick = onOpenSettings, modifier = Modifier.testTag("cleanup_settings_${app.packageName}")) {
                Icon(Icons.Rounded.Settings, contentDescription = uiText("Atidaryti nustatymus"))
            }
            if (showRam) {
                IconButton(onClick = onForceStop, modifier = Modifier.testTag("cleanup_force_stop_${app.packageName}")) {
                    Icon(Icons.Rounded.Stop, contentDescription = uiText("Sustabdyti programą"), tint = MaterialTheme.colorScheme.error)
                }
            } else if (!showCache) {
                IconButton(onClick = onUninstall, modifier = Modifier.testTag("cleanup_uninstall_${app.packageName}")) {
                    Icon(Icons.Rounded.DeleteForever, contentDescription = uiText("Pašalinti programą"))
                }
            } else {
                IconButton(onClick = onClearCache, modifier = Modifier.testTag("cleanup_cache_${app.packageName}")) {
                    Icon(Icons.Rounded.CleaningServices, contentDescription = uiText("Išvalyti talpyklą"))
                }
            }
        }
    }
}
