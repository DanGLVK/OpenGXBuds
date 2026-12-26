package com.galaxybuds.client.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeDown
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.InterpreterMode
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.SettingsInputAntenna
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.galaxybuds.client.R
import com.galaxybuds.client.core.Models
import com.galaxybuds.client.core.NoiseControlCycleMode
import com.galaxybuds.client.core.TouchOption
import com.galaxybuds.client.state.DeviceViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TouchHoldScreen(
    onBack: () -> Unit,
    onCustomActionClick: (isLeft: Boolean) -> Unit = {},
    viewModel: DeviceViewModel = viewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    Scaffold(
        contentWindowInsets = BodyWindowInsets,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.touch_hold)) },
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
            
            TouchHoldSection(
                title = stringResource(R.string.left),
                selected = state.touchpadOptionL ?: TouchOption.NoiseControl,
                isLeft = true,
                state = state,
                viewModel = viewModel,
                onSelect = { viewModel.setTouchOption(true, it) },
                onCustomActionClick = onCustomActionClick
            )
            
            Spacer(Modifier.height(24.dp))

            TouchHoldSection(
                title = stringResource(R.string.right),
                selected = state.touchpadOptionR ?: TouchOption.Volume,
                isLeft = false,
                state = state,
                viewModel = viewModel,
                onSelect = { viewModel.setTouchOption(false, it) },
                onCustomActionClick = onCustomActionClick
            )
            
            Spacer(Modifier.height(32.dp))
            NavigationBarSpacer()
        }
    }
}

@Composable
fun TouchHoldSection(
    title: String,
    selected: TouchOption,
    isLeft: Boolean,
    state: DeviceViewModel.UiState,
    viewModel: DeviceViewModel,
    onSelect: (TouchOption) -> Unit,
    onCustomActionClick: (Boolean) -> Unit
) {
    val enabled = state.connected
    val context = LocalContext.current
    Column {
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = 24.dp, bottom = 8.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        
        SettingsGroup(enabled = enabled) {
            TouchOptionRow(
                icon = Icons.Default.SettingsInputAntenna,
                label = TouchOption.NoiseControl.toLocalizedName(isLeft, state.model),
                subLabel = stringResource(R.string.toggle_noise_controls_desc),
                selected = selected == TouchOption.NoiseControl,
                enabled = enabled,
                onClick = { onSelect(TouchOption.NoiseControl) }
            )
            
            AnimatedVisibility(
                visible = selected == TouchOption.NoiseControl && enabled,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column(modifier = Modifier.padding(bottom = 16.dp)) {
                    val anc = if (isLeft) state.noiseControlTouchLeftAnc else state.noiseControlTouchAnc
                    val amb = if (isLeft) state.noiseControlTouchLeftAmbient else state.noiseControlTouchAmbient
                    val off = if (isLeft) state.noiseControlTouchLeftOff else state.noiseControlTouchOff

                    val currentCycle = when {
                        anc && off && !amb -> NoiseControlCycleMode.AncOff
                        amb && off && !anc -> NoiseControlCycleMode.AmbOff
                        else -> NoiseControlCycleMode.AncAmb
                    }

                    CycleOptionRow(
                        label = "${stringResource(R.string.noise_anc)} / ${stringResource(R.string.noise_ambient)}",
                        selected = currentCycle == NoiseControlCycleMode.AncAmb,
                        enabled = enabled,
                    ) {
                        viewModel.setNoiseControlCycle(isLeft, NoiseControlCycleMode.AncAmb)
                    }
                    CycleOptionRow(
                        label = "${stringResource(R.string.noise_anc)} / ${stringResource(R.string.noise_off)}",
                        selected = currentCycle == NoiseControlCycleMode.AncOff,
                        enabled = enabled,
                    ) {
                        viewModel.setNoiseControlCycle(isLeft, NoiseControlCycleMode.AncOff)
                    }
                    CycleOptionRow(
                        label = "${stringResource(R.string.noise_ambient)} / ${stringResource(R.string.noise_off)}",
                        selected = currentCycle == NoiseControlCycleMode.AmbOff,
                        enabled = enabled,
                    ) {
                        viewModel.setNoiseControlCycle(isLeft, NoiseControlCycleMode.AmbOff)
                    }
                }
            }

            HorizontalDivider(modifier = Modifier.padding(start = 56.dp))
            TouchOptionRow(
                icon = Icons.Default.Mic,
                label = TouchOption.VoiceAssistant.toLocalizedName(isLeft, state.model),
                selected = selected == TouchOption.VoiceAssistant,
                enabled = enabled,
                onClick = { onSelect(TouchOption.VoiceAssistant) }
            )
            HorizontalDivider(modifier = Modifier.padding(start = 56.dp))
            TouchOptionRow(
                icon = if (isLeft) Icons.AutoMirrored.Filled.VolumeDown else Icons.AutoMirrored.Filled.VolumeUp,
                label = TouchOption.Volume.toLocalizedName(isLeft, state.model),
                selected = selected == TouchOption.Volume,
                enabled = enabled,
                onClick = { onSelect(TouchOption.Volume) }
            )
            HorizontalDivider(modifier = Modifier.padding(start = 56.dp))
            
            val isSpotifyModel = state.model == Models.BudsFe || state.model == Models.Buds2 || state.model == Models.Buds2Pro
            val otherOption = if (isLeft) TouchOption.OtherL else TouchOption.OtherR
            val customAction = if (isLeft) state.customActionL else state.customActionR

            if (!isSpotifyModel) {
                // Native meaning of the "other" slot on older models (wire bytes 5/6).
                TouchOptionRow(
                    icon = Icons.Default.InterpreterMode,
                    label = otherOption.toLocalizedName(isLeft, state.model),
                    selected = selected == otherOption && customAction == null,
                    enabled = enabled,
                    onClick = {
                        // Native and custom actions share the same earbud slot:
                        // picking one clears any stored custom binding.
                        viewModel.setCustomAction(isLeft, null)
                        onSelect(otherOption)
                    }
                )
                HorizontalDivider(modifier = Modifier.padding(start = 56.dp))
            } else {
                TouchOptionRow(
                    icon = Icons.Default.MusicNote,
                    label = stringResource(R.string.spotify),
                    selected = selected == TouchOption.SpotifySpotOn ||
                        (selected == otherOption && customAction == null),
                    enabled = enabled,
                    onClick = { onSelect(TouchOption.SpotifySpotOn) }
                )
                HorizontalDivider(modifier = Modifier.padding(start = 56.dp))
            }

            // Custom action: programs the "other" slot so the firmware reports the
            // long-press to the app (SET_TOUCHPAD_OTHER_OPTION / MsgId 147), which
            // then launches the configured app / app shortcut / device event.
            // DeviceViewModel.setCustomAction() switches the bud to otherOption
            // once an action is actually saved, avoiding unintended changes if
            // the user backs out without picking one.
            TouchOptionRow(
                icon = Icons.Default.TouchApp,
                label = stringResource(R.string.custom_action),
                subLabel = rememberActionLabel(context, customAction)
                    ?: stringResource(R.string.custom_action_none),
                selected = selected == otherOption && customAction != null,
                enabled = enabled,
                onClick = { onCustomActionClick(isLeft) }
            )
        }
    }
}

@Composable
fun CycleOptionRow(
    label: String,
    selected: Boolean,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectable(
                selected = selected,
                enabled = enabled,
                role = androidx.compose.ui.semantics.Role.RadioButton,
                onClick = onClick,
            )
            .padding(start = 56.dp, end = 16.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f),
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
        )
        RadioButton(
            selected = selected,
            enabled = enabled,
            onClick = null,
            // Keep the 48dp minimum touch target; only the visual is shrunk by
            // the parent Row's own sizing.
            modifier = Modifier.size(48.dp)
        )
    }
}

@Composable
fun TouchOptionRow(
    icon: ImageVector,
    label: String,
    subLabel: String? = null,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectable(
                selected = selected,
                enabled = enabled,
                role = androidx.compose.ui.semantics.Role.RadioButton,
                onClick = onClick,
            )
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(24.dp),
            tint = if (selected && enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
        )
        Column(modifier = Modifier.weight(1f).padding(start = 16.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (subLabel != null) {
                Text(
                    text = subLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
        RadioButton(
            selected = selected,
            enabled = enabled,
            onClick = null,
        )
    }
}
