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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
    var localVolL by remember(state.ambientCustomVolL, maxVolInt) {
        mutableFloatStateOf(state.ambientCustomVolL.coerceIn(0, maxVolInt).toFloat())
    }
    var localVolR by remember(state.ambientCustomVolR, maxVolInt) {
        mutableFloatStateOf(state.ambientCustomVolR.coerceIn(0, maxVolInt).toFloat())
    }
    var localTone by remember(state.ambientCustomTone) {
        mutableFloatStateOf(state.ambientCustomTone.coerceIn(0, 4).toFloat())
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
                            viewModel.setAmbientCustom(it, localVolL.roundToInt(), localVolR.roundToInt(), localTone.roundToInt()) 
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
                            value = localVolL,
                            onValueChange = { localVolL = it },
                            onValueChangeFinished = {
                                viewModel.setAmbientCustom(state.ambientCustomEnabled, localVolL.roundToInt(), localVolR.roundToInt(), localTone.roundToInt())
                            },
                            valueRange = 0f..maxVol,
                            steps = (maxVolInt - 1).coerceAtLeast(0),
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
                            value = localVolR,
                            onValueChange = { localVolR = it },
                            onValueChangeFinished = {
                                viewModel.setAmbientCustom(state.ambientCustomEnabled, localVolL.roundToInt(), localVolR.roundToInt(), localTone.roundToInt())
                            },
                            valueRange = 0f..maxVol,
                            steps = (maxVolInt - 1).coerceAtLeast(0),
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
                            value = localTone,
                            onValueChange = { localTone = it },
                            onValueChangeFinished = {
                                viewModel.setAmbientCustom(state.ambientCustomEnabled, localVolL.roundToInt(), localVolR.roundToInt(), localTone.roundToInt())
                            },
                            valueRange = 0f..4f,
                            steps = 3,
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
