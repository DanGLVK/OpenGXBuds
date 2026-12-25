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
import androidx.compose.material3.HorizontalDivider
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
fun AccessibilityScreen(
    onBack: () -> Unit,
    onAmbientEnhancementsClick: () -> Unit,
    onNoiseControlsOneEarbudClick: () -> Unit,
    viewModel: DeviceViewModel = viewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val spec = DeviceSpecHelper.findByModel(state.model)
    val supportsAmbientCustomize = spec?.supports(Features.AmbientCustomize) == true
    val supportsAmbientSound = spec?.supports(Features.AmbientSound) == true
    
    // Local state for smooth movement
    var localBalance by remember(state.soundBalance) { mutableFloatStateOf(state.soundBalance.toFloat()) }

    Scaffold(
        contentWindowInsets = BodyWindowInsets,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.accessibility)) },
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
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = stringResource(R.string.sound_balance),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(16.dp))
                    
                    // Value range for Buds hardware is 0..32, middle is 16
                    Slider(
                        value = localBalance,
                        onValueChange = { localBalance = it },
                        onValueChangeFinished = {
                            viewModel.setSoundBalance(localBalance.roundToInt())
                        },
                        valueRange = 0f..32f,
                        steps = 31,
                        modifier = Modifier.fillMaxWidth()
                    )
                    
                    val displayBalance = localBalance.roundToInt()
                    val leftPercent = ((32 - displayBalance) / 32f * 100).roundToInt()
                    val rightPercent = (displayBalance / 32f * 100).roundToInt()
                    
                    Row(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "${stringResource(R.string.left)} $leftPercent%", 
                            style = MaterialTheme.typography.labelSmall, 
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "${stringResource(R.string.right)} $rightPercent%", 
                            style = MaterialTheme.typography.labelSmall, 
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            SettingsGroup {
                SettingRow(
                    title = stringResource(R.string.noise_controls_one_earbud),
                    hasSwitch = true,
                    checked = state.noiseControlsOneEarbud,
                    onCheckedChange = { viewModel.setNoiseControlsOneEarbud(it) },
                    onClick = onNoiseControlsOneEarbudClick,
                    showVerticalDivider = true
                )
                if (supportsAmbientCustomize) {
                    HorizontalDivider(modifier = Modifier.padding(start = 16.dp))
                    SettingRow(
                        title = stringResource(R.string.ambient_enhancements),
                        hasSwitch = true,
                        checked = state.ambientCustomEnabled,
                        onCheckedChange = { 
                            viewModel.setAmbientCustom(it, state.ambientCustomVolL, state.ambientCustomVolR, state.ambientCustomTone) 
                        },
                        onClick = onAmbientEnhancementsClick,
                        showVerticalDivider = true
                    )
                } else if (supportsAmbientSound && (spec?.maximumAmbientVolume ?: 0) > 0) {
                    HorizontalDivider(modifier = Modifier.padding(start = 16.dp))
                    SettingRow(
                        title = stringResource(R.string.ambient_volume),
                        onClick = onAmbientEnhancementsClick,
                        showVerticalDivider = true
                    )
                }
            }
            
            Spacer(Modifier.height(16.dp))
            NavigationBarSpacer()
        }
    }
}
