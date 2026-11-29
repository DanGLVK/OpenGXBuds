package com.galaxybuds.client.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Hearing
import androidx.compose.material.icons.filled.NoiseControlOff
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.galaxybuds.client.R
import com.galaxybuds.client.model.CustomAction
import com.galaxybuds.client.model.CustomActionLister
import com.galaxybuds.client.model.CustomEventKind
import com.galaxybuds.client.model.LaunchableApp
import com.galaxybuds.client.model.ShortcutItem
import com.galaxybuds.client.model.label
import com.galaxybuds.client.state.DeviceViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Picker for the custom touch-and-hold action of one earbud. Lets the user bind
 * launching an app, launching an app shortcut, or a built-in device action to the
 * long-press gesture, replacing the desktop client's editor dialog.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomActionScreen(
    isLeft: Boolean,
    onBack: () -> Unit,
    viewModel: DeviceViewModel = viewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    val current = if (isLeft) state.customActionL else state.customActionR

    // Step state: null = root picker; non-null = listing the shortcuts of that app.
    var shortcutsApp by rememberSaveable { mutableStateOf<String?>(null) }
    var shortcutsAppLabel by rememberSaveable { mutableStateOf("") }

    var apps by remember { mutableStateOf<List<LaunchableApp>>(emptyList()) }
    var appsLoaded by remember { mutableStateOf(false) }
    var shortcuts: List<ShortcutItem>? by remember { mutableStateOf(null) }
    var shortcutsLoaded by remember { mutableStateOf(false) }

    // Long app lists would push the device actions far off-screen; both app
    // sections start as a short preview with a toggle for the rest.
    var showAllApps by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        apps = withContext(Dispatchers.IO) { CustomActionLister.launchableApps(context) }
        appsLoaded = true
    }

    LaunchedEffect(shortcutsApp) {
        val pkg = shortcutsApp ?: return@LaunchedEffect
        shortcuts = null
        shortcutsLoaded = false
        shortcuts = withContext(Dispatchers.IO) { CustomActionLister.shortcutsOf(context, pkg) }
        shortcutsLoaded = true
    }

    fun save(action: CustomAction) {
        viewModel.setCustomAction(isLeft, action)
        onBack()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    val side = if (isLeft) stringResource(R.string.left) else stringResource(R.string.right)
                    Text("${stringResource(R.string.custom_action)} · $side")
                },
                navigationIcon = {
                    IconButton(onClick = {
                        if (shortcutsApp != null) shortcutsApp = null else onBack()
                    }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                }
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .verticalScroll(rememberScrollState())
        ) {
            Spacer(Modifier.height(16.dp))

            if (current != null) {
                SettingsGroup {
                    SettingRow(
                        icon = Icons.Default.Clear,
                        title = stringResource(R.string.custom_action_clear),
                        subtitle = rememberActionLabel(context, current)
                            ?: stringResource(R.string.custom_action),
                        onClick = { viewModel.setCustomAction(isLeft, null); onBack() }
                    )
                }
                Spacer(Modifier.height(24.dp))
            }

            if (shortcutsApp == null) {
                SectionLabel(stringResource(R.string.custom_action_launch_app))
                SettingsGroup {
                    if (!appsLoaded) {
                        Text(
                            text = stringResource(R.string.loading),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    } else {
                        // The list is label-sorted, so the preview rows are stable.
                        val previewed = if (showAllApps) apps else apps.take(APP_PREVIEW_COUNT)
                        previewed.forEachIndexed { index, app ->
                            AppRow(title = app.label, icon = app.icon) {
                                save(CustomAction.LaunchApp(app.packageName))
                            }
                            if (index < previewed.lastIndex) {
                                HorizontalDivider(modifier = Modifier.padding(start = 56.dp))
                            }
                        }
                        AppListToggle(count = apps.size, expanded = showAllApps) {
                            showAllApps = !showAllApps
                        }
                    }
                }
                Spacer(Modifier.height(24.dp))

                SectionLabel(stringResource(R.string.custom_action_launch_shortcut))
                SettingsGroup {
                    if (!appsLoaded) {
                        Text(
                            text = stringResource(R.string.loading),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    } else {
                        val previewed = if (showAllApps) apps else apps.take(APP_PREVIEW_COUNT)
                        previewed.forEachIndexed { index, app ->
                            AppRow(
                                title = app.label,
                                icon = app.icon,
                                subtitle = stringResource(R.string.custom_action_choose_app)
                            ) {
                                shortcutsApp = app.packageName
                                shortcutsAppLabel = app.label
                            }
                            if (index < previewed.lastIndex) {
                                HorizontalDivider(modifier = Modifier.padding(start = 56.dp))
                            }
                        }
                        AppListToggle(count = apps.size, expanded = showAllApps) {
                            showAllApps = !showAllApps
                        }
                    }
                }
                Spacer(Modifier.height(24.dp))
            } else {
                SectionLabel(
                    "${stringResource(R.string.custom_action_launch_shortcut)} · $shortcutsAppLabel"
                )
                SettingsGroup {
                    if (!shortcutsLoaded) {
                        Text(
                            text = stringResource(R.string.loading),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    } else {
                        val list = shortcuts
                        when {
                            list == null -> Text(
                                text = stringResource(R.string.custom_action_shortcuts_denied),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(16.dp)
                            )
                            list.isEmpty() -> Text(
                                text = stringResource(R.string.custom_action_no_shortcuts),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(16.dp)
                            )
                            else -> list.forEachIndexed { index, item ->
                                AppRow(title = item.label, icon = item.icon) {
                                    save(CustomAction.LaunchShortcut(item.packageName, item.id))
                                }
                                if (index < list.lastIndex) {
                                    HorizontalDivider(modifier = Modifier.padding(start = 56.dp))
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(24.dp))
            }

            SectionLabel(stringResource(R.string.custom_action_device_action))
            SettingsGroup {
                CustomEventKind.entries.forEachIndexed { index, event ->
                    SettingRow(
                        icon = event.icon(),
                        title = stringResource(event.titleRes),
                        onClick = { save(CustomAction.DeviceEvent(event)) }
                    )
                    if (index < CustomEventKind.entries.lastIndex) {
                        HorizontalDivider(modifier = Modifier.padding(start = 56.dp))
                    }
                }
            }

            Spacer(Modifier.height(32.dp))
        }
    }
}

/** Apps shown before the "show all" toggle; keeps device actions on-screen. */
private const val APP_PREVIEW_COUNT = 8

@Composable
private fun AppListToggle(count: Int, expanded: Boolean, onClick: () -> Unit) {
    if (count <= APP_PREVIEW_COUNT) return
    HorizontalDivider(modifier = Modifier.padding(start = 56.dp))
    SettingRow(
        icon = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
        title = if (expanded) stringResource(R.string.custom_action_show_fewer_apps)
                else stringResource(R.string.custom_action_show_all_apps, count),
        onClick = onClick
    )
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(start = 24.dp, bottom = 8.dp),
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
private fun AppRow(
    title: String,
    icon: android.graphics.drawable.Drawable?,
    subtitle: String? = null,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            val sizePx = with(LocalDensity.current) { 24.dp.roundToPx() }
            val bitmap = remember(icon) { icon.toBitmap(sizePx, sizePx) }
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = null,
                modifier = Modifier.size(24.dp)
            )
        } else {
            Icon(
                imageVector = Icons.Default.Apps,
                contentDescription = null,
                modifier = Modifier.size(24.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Column(modifier = Modifier.weight(1f).padding(start = 16.dp)) {
            Text(text = title, style = MaterialTheme.typography.bodyLarge)
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

private fun CustomEventKind.icon(): ImageVector = when (this) {
    CustomEventKind.CycleNoiseControls -> Icons.Default.GraphicEq
    CustomEventKind.NoiseAncToggle -> Icons.Default.NoiseControlOff
    CustomEventKind.NoiseAmbientToggle -> Icons.Default.Hearing
    CustomEventKind.EqualizerToggle -> Icons.Default.Equalizer
    CustomEventKind.EqualizerNextPreset -> Icons.Default.Equalizer
    CustomEventKind.LockTouchpadToggle -> Icons.Default.Fingerprint
    CustomEventKind.FindMyEarbudsToggle -> Icons.Default.Search
    CustomEventKind.PlayPauseMedia -> Icons.Default.PlayArrow
}
