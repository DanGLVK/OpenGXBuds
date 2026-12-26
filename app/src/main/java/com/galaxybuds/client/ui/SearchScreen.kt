package com.galaxybuds.client.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Accessibility
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.ExpandedFullScreenSearchBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.statusBars
import androidx.compose.material3.SearchBarDefaults
import androidx.compose.material3.SearchBarValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSearchBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.galaxybuds.client.R
import com.galaxybuds.client.content.HelpRepository
import com.galaxybuds.client.state.DeviceViewModel
import com.galaxybuds.client.ui.navigation.NavRoute
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchScreen(
    onBack: () -> Unit,
    onNavigate: (NavRoute) -> Unit,
    viewModel: DeviceViewModel = viewModel()
) {
    val queryState = rememberTextFieldState()
    val query = queryState.text.toString()
    val searchBarState = rememberSearchBarState(initialValue = SearchBarValue.Expanded)
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(searchBarState) {
        snapshotFlow { searchBarState.targetValue }
            .collect { value ->
                if (value == SearchBarValue.Collapsed) onBack()
            }
    }

    val t0 = stringResource(R.string.sound_quality)
    val t1 = stringResource(R.string.equalizer)
    val t2 = stringResource(R.string.touch_controls)
    val t3 = stringResource(R.string.notifications)
    val t4 = stringResource(R.string.find_my_buds)
    val t5 = stringResource(R.string.fit_test)
    val t6 = stringResource(R.string.accessibility)
    val t7 = stringResource(R.string.advanced_features)
    val t8 = stringResource(R.string.manage_connections)
    val t9 = stringResource(R.string.about_earbuds)
    val t10 = stringResource(R.string.user_manual)

    // A build without generated guides and tips has nothing behind this entry.
    val context = LocalContext.current
    val showHelp by produceState(initialValue = false, context) {
        value = withContext(Dispatchers.IO) {
            HelpRepository.hasManuals(context) || HelpRepository.hasTips(context)
        }
    }

    // Keyed on the resolved titles so the index is built once, not per keystroke.
    val settingsItems = remember(t0, t1, t2, t3, t4, t5, t6, t7, t8, t9, t10, showHelp) {
        listOf(
            SearchItem(t0, NavRoute.SoundQuality, Icons.AutoMirrored.Filled.VolumeUp, listOf("equalizer", "fit", "bass", "audio")),
        SearchItem(t1, NavRoute.Equalizer, Icons.Default.Settings, listOf("sound", "bass", "treble", "dynamic")),
        SearchItem(t2, NavRoute.Touch, Icons.Default.Fingerprint, listOf("gestures", "lock", "tap")),
        SearchItem(t3, NavRoute.Notifications, Icons.Default.Notifications, listOf("read", "aloud", "apps")),
        SearchItem(t4, NavRoute.FindMyBuds, Icons.Default.Search, listOf("search", "beep", "location")),
        SearchItem(t5, NavRoute.FitTest, Icons.Default.Accessibility, listOf("ear", "sound", "adjustment")),
        SearchItem(t6, NavRoute.Accessibility, Icons.Default.Accessibility, listOf("balance", "hearing", "assist")),
        SearchItem(t7, NavRoute.Advanced, Icons.Default.Settings, listOf("labs", "calls", "sidetone")),
        SearchItem(t8, NavRoute.Connections, Icons.Default.Bluetooth, listOf("bluetooth", "seamless", "switch")),
        SearchItem(t9, NavRoute.About, Icons.Default.Info, listOf("info", "serial", "software", "version"))
        ) + if (showHelp) {
            listOf(
                SearchItem(t10, NavRoute.TipsAndManual, Icons.Default.Lightbulb, listOf("tips", "manual", "guide", "help", "dicas"))
            )
        } else {
            emptyList()
        }
    }

    val filteredItems = remember(query, settingsItems) {
        if (query.isEmpty()) emptyList()
        else settingsItems.filter { item ->
            item.title.contains(query, ignoreCase = true) || 
            item.keywords.any { it.contains(query, ignoreCase = true) }
        }
    }

    ExpandedFullScreenSearchBar(
        state = searchBarState,
        inputField = {
            SearchBarDefaults.InputField(
                textFieldState = queryState,
                searchBarState = searchBarState,
                onSearch = { /* Handled by filteredItems */ },
                placeholder = { Text(stringResource(R.string.search_settings)) },
                leadingIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { queryState.clearText() }) {
                            Icon(Icons.Default.Close, contentDescription = stringResource(R.string.clear))
                        }
                    }
                }
            )
        },
        windowInsets = { SearchBarDefaults.fullScreenWindowInsets },
        modifier = Modifier.fillMaxWidth()
    ) {
        if (query.isNotEmpty() && filteredItems.isEmpty()) {
            Text(
                text = stringResource(R.string.search_no_results),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(24.dp),
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp)
            ) {
                items(filteredItems, key = { it.route }) { item ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .clip(RoundedCornerShape(24.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f))
                    ) {
                        if (item.route == NavRoute.Touch) {
                            SettingRow(
                                icon = item.icon,
                                title = item.title,
                                hasSwitch = true,
                                checked = !state.touchpadLocked,
                                enabled = state.connected,
                                onCheckedChange = { viewModel.setTouchpadLocked(!it) },
                                showVerticalDivider = true,
                                onClick = { onNavigate(item.route) }
                            )
                        } else {
                            SettingRow(
                                icon = item.icon,
                                title = item.title,
                                onClick = { onNavigate(item.route) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Immutable
data class SearchItem(
    val title: String,
    val route: NavRoute,
    val icon: ImageVector,
    val keywords: List<String>
)
