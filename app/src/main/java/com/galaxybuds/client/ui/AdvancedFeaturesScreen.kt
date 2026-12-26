package com.galaxybuds.client.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.galaxybuds.client.R
import com.galaxybuds.client.device.DeviceSpecHelper
import com.galaxybuds.client.device.Features
import com.galaxybuds.client.device.PlatformCapabilities
import com.galaxybuds.client.state.DeviceViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdvancedFeaturesScreen(
    onBack: () -> Unit,
    onNotificationsClick: () -> Unit,
    onLabsClick: () -> Unit,
    viewModel: DeviceViewModel = viewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val modelSupportsGaming = remember(state.model) {
        DeviceSpecHelper.findByModel(state.model)?.supports(Features.GamingMode) == true
    }
    val phoneSupportsLatencyApi = PlatformCapabilities.hasSamsungA2dpLatencyApi
    val controllerSupportsLatency = PlatformCapabilities.controllerSupportsLatencyMode
    val hasLabsFeatures = modelSupportsGaming && phoneSupportsLatencyApi && controllerSupportsLatency
    val unavailableNote = when {
        !phoneSupportsLatencyApi -> R.string.labs_unavailable_phone
        !modelSupportsGaming -> R.string.labs_unavailable_model
        !controllerSupportsLatency -> R.string.labs_unavailable_hardware
        else -> null
    }

    Scaffold(
        contentWindowInsets = BodyWindowInsets,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.advanced_features)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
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

            SettingsGroup {
                SettingRow(
                    title = stringResource(R.string.notifications),
                    onClick = onNotificationsClick
                )
            }

            Spacer(Modifier.height(16.dp))

            SettingsGroup(enabled = state.connected) {
                SettingRow(
                    title = stringResource(R.string.ambient_during_calls),
                    subtitle = stringResource(R.string.ambient_during_calls_desc),
                    hasSwitch = true,
                    checked = state.sideToneEnabled,
                    enabled = state.connected,
                    onCheckedChange = { viewModel.setSidetoneEnabled(it) },
                    onClick = { }
                )
                HorizontalDivider(modifier = Modifier.padding(start = 16.dp))
                SettingRow(
                    title = stringResource(R.string.earbud_detection_calls),
                    subtitle = stringResource(R.string.earbud_detection_calls_desc),
                    hasSwitch = true,
                    checked = state.callPathControl,
                    enabled = state.connected,
                    onCheckedChange = { viewModel.setCallPathControl(it) },
                    onClick = { }
                )
            }

            Spacer(Modifier.height(16.dp))

            if (hasLabsFeatures) {
                SettingsGroup {
                    SettingRow(
                        title = stringResource(R.string.labs),
                        onClick = onLabsClick
                    )
                }
            } else if (unavailableNote != null) {
                Text(
                    text = stringResource(unavailableNote),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }

            Spacer(Modifier.height(16.dp))
            NavigationBarSpacer()
        }
    }
}
