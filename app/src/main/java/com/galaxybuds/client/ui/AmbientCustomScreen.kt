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
    val supportsAmbientSound = spec?.supports(Features.AmbientSound) == true
    val maxVol = (spec?.maximumLeftRightAmbientVolume() ?: 2).toFloat()
    val maxVolInt = maxVol.toInt()
    val maxAmbientInt = spec?.maximumAmbientVolume ?: 0

    var localAmbientVolume by remember(state.ambientSoundVolume, maxAmbientInt) {
        mutableFloatStateOf(state.ambientSoundVolume.coerceIn(0, maxAmbientInt).toFloat())
    }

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
            if (!supportsAmbientCustomize && supportsAmbientSound && maxAmbientInt > 0) {
                Spacer(Modifier.height(16.dp))

                SettingsGroup {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = stringResource(R.string.ambient_volume),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(Modifier.height(16.dp))
                        Slider(
                            value = localAmbientVolume,
                            onValueChange = { localAmbientVolume = it },
                            onValueChangeFinished = {
                                viewModel.setAmbientVolume(localAmbientVolume.roundToInt())
                            },
                            valueRange = 0f..maxAmbientInt.toFloat(),
                            steps = (maxAmbientInt - 1).coerceAtLeast(0),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text(
                            text = localAmbientVolume.roundToInt().toString(),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            } else if (supportsAmbientCustomize) {
                Spacer(Modifier.height(16.dp))
            
                SettingsGroup {
                    SettingRow(
                        title = stringResource(R.string.enabled),
                        hasSwitch = true,
                        checked = state.ambientCustomEnabled,
                        onCheckedChange = { 
                            viewModel.setAmbientCustom(it, localVolL.roundToInt(), localVolR.roundToInt(), localTone.roundToInt()) 
                        },
                        onClick = {}
                    )
                }

                Spacer(Modifier.height(16.dp))

                SettingsGroup(enabled = state.ambientCustomEnabled) {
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
                            enabled = state.ambientCustomEnabled,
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
                            enabled = state.ambientCustomEnabled,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                Spacer(Modifier.height(16.dp))

                SettingsGroup(enabled = state.ambientCustomEnabled) {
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
                            enabled = state.ambientCustomEnabled,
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
            }
            
            Spacer(Modifier.height(16.dp))
            NavigationBarSpacer()
        }
    }
}
