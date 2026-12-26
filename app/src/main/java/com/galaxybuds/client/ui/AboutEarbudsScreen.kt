package com.galaxybuds.client.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.galaxybuds.client.R
import com.galaxybuds.client.content.HelpRepository
import com.galaxybuds.client.device.DeviceSpecHelper
import com.galaxybuds.client.device.Features
import com.galaxybuds.client.state.DeviceViewModel
import com.galaxybuds.client.state.PreferencesStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AboutEarbudsScreen(
    onBack: () -> Unit,
    onBatteryInfoClick: () -> Unit,
    onLegalInfoClick: () -> Unit,
    onTipsClick: () -> Unit,
    viewModel: DeviceViewModel = viewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val supportsTemperature = remember(state.model) {
        DeviceSpecHelper.findByModel(state.model)?.supports(Features.Temperature) == true
    }
    val context = LocalContext.current
    val hasManuals by produceState(initialValue = false, context) {
        value = withContext(Dispatchers.IO) { HelpRepository.hasManuals(context) }
    }

    // Keyed on `connected`, not Unit: the screen normally composes before the
    // Bluetooth link is up, and a Unit-keyed effect captures that first value
    // and never retries.
    LaunchedEffect(state.connected) {
        if (state.connected) {
            viewModel.refreshAboutData()
        }
    }

    Scaffold(
        contentWindowInsets = BodyWindowInsets,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.about_earbuds)) },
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
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.height(16.dp))

            EarbudArt(
                leftImage = state.leftImage,
                rightImage = state.rightImage,
                colorInt = if (state.deviceColor != 0) state.deviceColor else EarbudArtFallbackColor,
                size = 120.dp
            )

            Spacer(Modifier.height(16.dp))
            
            Text(
                text = state.deviceName ?: state.model.displayName,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold
            )
            
            Spacer(Modifier.height(32.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                InfoRow(stringResource(R.string.product_name), state.model.displayName)
                InfoRow(stringResource(R.string.model_number), state.model.fwPattern)
                
                val address = PreferencesStore.deviceAddress ?: ""
                val sL = state.serialLeft ?: PreferencesStore.getDeviceCache(address, "serialL")
                val sR = state.serialRight ?: PreferencesStore.getDeviceCache(address, "serialR")
                
                SerialInfoRow(
                    label = stringResource(R.string.serial_number),
                    left = sL,
                    right = sR
                )
            }

            Spacer(Modifier.height(32.dp))

            SettingsGroup {
                if (hasManuals) {
                    SettingRow(
                        title = stringResource(R.string.user_manual),
                        onClick = onTipsClick
                    )
                    HorizontalDivider(modifier = Modifier.padding(start = 16.dp))
                }

                 SettingRow(
                    title = stringResource(R.string.legal_info),
                    onClick = onLegalInfoClick
                )
                HorizontalDivider(modifier = Modifier.padding(start = 16.dp))
                
                val swVer = state.softwareVersion ?: PreferencesStore.getDeviceCache(PreferencesStore.deviceAddress ?: "", "swVer")
                SettingRow(
                    title = stringResource(R.string.software_info),
                    subtitle = "${stringResource(R.string.earbuds)} : ${swVer ?: "…"}"
                )
                HorizontalDivider(modifier = Modifier.padding(start = 16.dp))
                
                SettingRow(
                    title = stringResource(R.string.battery_info),
                    onClick = onBatteryInfoClick
                )
            }

            Spacer(Modifier.height(16.dp))

            SettingsGroup {
                val hwVer = state.hardwareVersion ?: PreferencesStore.getDeviceCache(PreferencesStore.deviceAddress ?: "", "hwRev")
                SettingRow(
                    title = stringResource(R.string.hardware_version),
                    subtitle = hwVer ?: "…"
                )
                if (supportsTemperature) {
                    HorizontalDivider(modifier = Modifier.padding(start = 16.dp))

                    val temps = listOfNotNull(
                        state.leftTemp?.let { "${stringResource(R.string.left)}: ${it}°C" },
                        state.rightTemp?.let { "${stringResource(R.string.right)}: ${it}°C" }
                    ).joinToString(" | ")

                    SettingRow(
                        title = stringResource(R.string.temperature),
                        subtitle = temps.ifEmpty { "…" }
                    )
                }
            }
            
            Spacer(Modifier.height(32.dp))
            NavigationBarSpacer()
        }
    }
}

@Composable
fun SerialInfoRow(label: String, left: String?, right: String?) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        if (left == null && right == null) {
            Text(
                text = "…",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.End
            )
            return@Row
        }

        // Rows must start at the same x, not end at it: the two serials rarely
        // have the same length, so right-aligning the rows moves the fixed-width
        // side label by however much the serials differ.
        Column(horizontalAlignment = Alignment.Start) {
            listOfNotNull(
                left?.let { "L" to it },
                right?.let { "R" to it }
            ).forEach { (side, serial) ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = side,
                        modifier = Modifier.width(12.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.End
                    )
                    Text(
                        text = serial,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

@Composable
fun InfoRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.End
        )
    }
}
