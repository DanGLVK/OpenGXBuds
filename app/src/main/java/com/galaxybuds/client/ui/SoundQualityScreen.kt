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
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.galaxybuds.client.R
import com.galaxybuds.client.state.DeviceViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SoundQualityScreen(
    onBack: () -> Unit,
    onEqualizerClick: () -> Unit,
    onFitTestClick: () -> Unit,
    viewModel: DeviceViewModel = viewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    Scaffold(
        contentWindowInsets = BodyWindowInsets,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.sound_quality)) },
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

            SettingsGroup(enabled = state.connected) {
                SettingRow(
                    title = stringResource(R.string.equalizer),
                    subtitle = when (state.equalizerMode) {
                        0 -> stringResource(R.string.balanced)
                        1 -> stringResource(R.string.bass_boost)
                        2 -> stringResource(R.string.soft)
                        3 -> stringResource(R.string.dynamic)
                        4 -> stringResource(R.string.clear)
                        5 -> stringResource(R.string.treble_boost)
                        else -> stringResource(R.string.balanced)
                    },
                    enabled = state.connected,
                    onClick = onEqualizerClick
                )
                HorizontalDivider(modifier = Modifier.padding(start = 16.dp))
                SettingRow(
                    title = stringResource(R.string.volume_normalization),
                    subtitle = "${stringResource(R.string.volume_normalization_desc)} (${stringResource(R.string.not_implemented)})",
                    hasSwitch = true,
                    checked = false,
                    enabled = false,
                    onCheckedChange = { /* TODO: Unimplemented */ },
                    onClick = {}
                )
                HorizontalDivider(modifier = Modifier.padding(start = 16.dp))
                SettingRow(
                    title = stringResource(R.string.app_sound_config),
                    subtitle = "(${stringResource(R.string.not_implemented)})",
                    enabled = false,
                    onClick = { /* TODO: Unimplemented */ }
                )
            }

            Spacer(Modifier.height(16.dp))

            SettingsGroup(enabled = state.connected) {
                SettingRow(
                    title = stringResource(R.string.fit_test),
                    enabled = state.connected,
                    onClick = onFitTestClick
                )
            }
            
            Spacer(Modifier.height(16.dp))
            NavigationBarSpacer()
        }
    }
}
