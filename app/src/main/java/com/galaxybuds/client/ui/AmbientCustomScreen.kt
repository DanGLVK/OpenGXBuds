package com.galaxybuds.client.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberSliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.galaxybuds.client.R
import com.galaxybuds.client.device.DeviceSpecHelper
import com.galaxybuds.client.device.Features
import com.galaxybuds.client.state.DeviceViewModel
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AmbientCustomScreen(
    onBack: () -> Unit,
    viewModel: DeviceViewModel = viewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val spec = DeviceSpecHelper.findByModel(state.model)
    val supportsAmbientCustomize = spec?.supports(Features.AmbientCustomize) == true
    val maxVol = (spec?.maximumLeftRightAmbientVolume() ?: 2).toFloat()
    val maxVolInt = maxVol.toInt()

    // Local state for smooth slider movement without Bluetooth lag
    val volLState = rememberSliderState(
        value = state.ambientCustomVolL.coerceIn(0, maxVolInt).toFloat(),
        steps = (maxVolInt - 1).coerceAtLeast(0),
        trackRange = 0f..maxVol,
    )
    val volRState = rememberSliderState(
        value = state.ambientCustomVolR.coerceIn(0, maxVolInt).toFloat(),
        steps = (maxVolInt - 1).coerceAtLeast(0),
        trackRange = 0f..maxVol,
    )
    val toneState = rememberSliderState(
        value = state.ambientCustomTone.coerceIn(0, 4).toFloat(),
        steps = 3,
        trackRange = 0f..4f,
    )
    LaunchedEffect(state.ambientCustomVolL, maxVolInt) {
        volLState.value = state.ambientCustomVolL.coerceIn(0, maxVolInt).toFloat()
    }
    LaunchedEffect(state.ambientCustomVolR, maxVolInt) {
        volRState.value = state.ambientCustomVolR.coerceIn(0, maxVolInt).toFloat()
    }
    LaunchedEffect(state.ambientCustomTone) {
        toneState.value = state.ambientCustomTone.coerceIn(0, 4).toFloat()
    }

    Scaffold(
        contentWindowInsets = BodyWindowInsets,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.ambient_enhancements)) },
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
            if (supportsAmbientCustomize) {
                val slidersEnabled = state.connected && state.ambientCustomEnabled
                Spacer(Modifier.height(16.dp))
            
                SettingsGroup(enabled = state.connected) {
                    SettingRow(
                        title = stringResource(R.string.enabled),
                        hasSwitch = true,
                        checked = state.ambientCustomEnabled,
                        enabled = state.connected,
                        onCheckedChange = { 
                            viewModel.setAmbientCustom(it, volLState.value.roundToInt(), volRState.value.roundToInt(), toneState.value.roundToInt()) 
                        },
                    )
                }

                Spacer(Modifier.height(16.dp))

                SettingsGroup(enabled = slidersEnabled) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = stringResource(R.string.ambient_volume),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    
                        Spacer(Modifier.height(16.dp))
                    
                        Text(
                            text = stringResource(R.string.left), 
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Slider(
                            state = volLState,
                            onValueChange = { volLState.value = it },
                            onValueChangeFinished = {
                                viewModel.setAmbientCustom(state.ambientCustomEnabled, volLState.value.roundToInt(), volRState.value.roundToInt(), toneState.value.roundToInt())
                            },
                            enabled = slidersEnabled,
                            modifier = Modifier.fillMaxWidth()
                        )
                    
                        Spacer(Modifier.height(8.dp))
                    
                        Text(
                            text = stringResource(R.string.right), 
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Slider(
                            state = volRState,
                            onValueChange = { volRState.value = it },
                            onValueChangeFinished = {
                                viewModel.setAmbientCustom(state.ambientCustomEnabled, volLState.value.roundToInt(), volRState.value.roundToInt(), toneState.value.roundToInt())
                            },
                            enabled = slidersEnabled,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                Spacer(Modifier.height(16.dp))

                SettingsGroup(enabled = slidersEnabled) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = stringResource(R.string.ambient_tone),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(Modifier.height(16.dp))
                        Slider(
                            state = toneState,
                            onValueChange = { toneState.value = it },
                            onValueChangeFinished = {
                                viewModel.setAmbientCustom(state.ambientCustomEnabled, volLState.value.roundToInt(), volRState.value.roundToInt(), toneState.value.roundToInt())
                            },
                            enabled = slidersEnabled,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = stringResource(R.string.soft), 
                                style = MaterialTheme.typography.labelSmall, 
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = stringResource(R.string.clear), 
                                style = MaterialTheme.typography.labelSmall, 
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            } else {
                Text(
                    text = stringResource(R.string.feature_unsupported),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(24.dp),
                )
            }
            
            Spacer(Modifier.height(16.dp))
            NavigationBarSpacer()
        }
    }
}
