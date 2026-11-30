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
fun NoiseControlsOneEarbudScreen(
    onBack: () -> Unit,
    viewModel: DeviceViewModel = viewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    Scaffold(
        contentWindowInsets = BodyWindowInsets,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.noise_controls_one_earbud)) },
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
                    title = stringResource(R.string.enabled),
                    hasSwitch = true,
                    checked = state.noiseControlsOneEarbud,
                    onCheckedChange = { viewModel.setNoiseControlsOneEarbud(it) },
                    onClick = {}
                )
            }

            Spacer(Modifier.height(16.dp))

            SettingsGroup(enabled = state.noiseControlsOneEarbud) {
                SettingRow(
                    title = stringResource(R.string.noise_anc),
                    subtitle = stringResource(R.string.noise_controls_one_earbud_anc_desc),
                    hasSwitch = true,
                    checked = state.noiseControlsOneEarbud,
                    enabled = state.noiseControlsOneEarbud,
                    onCheckedChange = { viewModel.setNoiseControlsOneEarbud(it) },
                    onClick = {}
                )
                HorizontalDivider(modifier = Modifier.padding(start = 16.dp))
                SettingRow(
                    title = stringResource(R.string.noise_controls_one_earbud_ambient),
                    subtitle = stringResource(R.string.noise_controls_one_earbud_ambient_desc),
                    hasSwitch = true,
                    checked = state.ambientOneEarbud,
                    enabled = state.noiseControlsOneEarbud,
                    onCheckedChange = { viewModel.setAmbientOneEarbud(it) },
                    onClick = {}
                )
            }
            
            Spacer(Modifier.height(16.dp))
            NavigationBarSpacer()
        }
    }
}
