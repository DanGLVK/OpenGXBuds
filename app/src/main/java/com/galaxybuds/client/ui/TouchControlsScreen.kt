package com.galaxybuds.client.ui

import androidx.compose.foundation.clickable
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
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.galaxybuds.client.R
import com.galaxybuds.client.core.Models
import com.galaxybuds.client.core.TouchOption
import com.galaxybuds.client.model.label
import com.galaxybuds.client.state.DeviceViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TouchControlsScreen(
    onBack: () -> Unit,
    onTouchHoldClick: () -> Unit,
    viewModel: DeviceViewModel = viewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    Scaffold(
        contentWindowInsets = BodyWindowInsets,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.touch_controls)) },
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
                    checked = !state.touchpadLocked,
                    onCheckedChange = { viewModel.setTouchpadLocked(!it) },
                    onClick = {}
                )
            }

            TouchSection(
                title = stringResource(R.string.media_controls),
                items = listOf(
                    TouchItem(stringResource(R.string.play_pause), stringResource(R.string.single_tap), state.sideSingleTap) {
                        viewModel.setTouchAction(tap = it)
                    },
                    TouchItem(stringResource(R.string.next_track), stringResource(R.string.double_tap), state.sideDoubleTap) {
                        viewModel.setTouchAction(double = it)
                    },
                    TouchItem(stringResource(R.string.previous_track), stringResource(R.string.triple_tap), state.sideTripleTap) {
                        viewModel.setTouchAction(triple = it)
                    }
                ),
                enabled = !state.touchpadLocked
            )

            Spacer(Modifier.height(24.dp))

            Text(
                text = stringResource(R.string.touch_hold),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                modifier = Modifier.padding(start = 24.dp, bottom = 8.dp),
                color = if (!state.touchpadLocked) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f)
            )

            SettingsGroup(enabled = !state.touchpadLocked) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clickable(enabled = !state.touchpadLocked) { onTouchHoldClick() }
                        .padding(16.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        val customL = state.customActionL
                        val customR = state.customActionR
                        val leftLabel = rememberActionLabel(
                            LocalContext.current,
                            customL.takeIf { state.touchpadOptionL == TouchOption.OtherL },
                        ) ?: if (state.touchpadOptionL == TouchOption.OtherL)
                            stringResource(R.string.custom_action)
                        else state.touchpadOptionL?.toLocalizedName(isLeft = true, model = state.model)
                            ?: stringResource(R.string.toggle_noise_controls)
                        val rightLabel = rememberActionLabel(
                            LocalContext.current,
                            customR.takeIf { state.touchpadOptionR == TouchOption.OtherR },
                        ) ?: if (state.touchpadOptionR == TouchOption.OtherR)
                            stringResource(R.string.custom_action)
                        else state.touchpadOptionR?.toLocalizedName(isLeft = false, model = state.model)
                            ?: if (state.model == Models.Buds || state.model == Models.BudsPlus) stringResource(R.string.noise_ambient) else stringResource(R.string.increase_volume)
                        
                        Text(
                            text = "${stringResource(R.string.left)}: $leftLabel",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "${stringResource(R.string.right)}: $rightLabel",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        VerticalDivider(
                            modifier = Modifier
                                .height(32.dp)
                                .padding(horizontal = 12.dp),
                            thickness = 1.dp,
                            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
                        )
                        Switch(
                            checked = state.sideTouchHold,
                            onCheckedChange = { viewModel.setTouchAction(hold = it) },
                            enabled = !state.touchpadLocked
                        )
                    }
                }
            }

            TouchSection(
                title = stringResource(R.string.call_controls),
                items = listOf(
                    TouchItem(stringResource(R.string.answer_end_call), stringResource(R.string.double_tap), state.sideDoubleTapForCallOn) {
                        viewModel.setTouchAction(doubleCall = it)
                    },
                    TouchItem(stringResource(R.string.decline_call), stringResource(R.string.touch_hold), state.sideTouchHoldForCallOn) {
                        viewModel.setTouchAction(holdCall = it)
                    }
                ),
                enabled = !state.touchpadLocked
            )
            
            Spacer(Modifier.height(32.dp))
            NavigationBarSpacer()
        }
    }
}

data class TouchItem(val title: String, val subtitle: String, val checked: Boolean, val onToggle: (Boolean) -> Unit)

@Composable
fun TouchSection(title: String, items: List<TouchItem>, enabled: Boolean) {
    Column(modifier = Modifier.padding(top = 16.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
            modifier = Modifier.padding(start = 24.dp, bottom = 8.dp),
            color = if (enabled) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f)
        )
        
        SettingsGroup(enabled = enabled) {
            items.forEachIndexed { index, item ->
                SettingRow(
                    title = item.title,
                    subtitle = item.subtitle,
                    hasSwitch = true,
                    checked = item.checked,
                    enabled = enabled,
                    onCheckedChange = item.onToggle,
                    onClick = {}
                )
                if (index < items.size - 1) {
                    HorizontalDivider(modifier = Modifier.padding(start = 16.dp))
                }
            }
        }
    }
}
