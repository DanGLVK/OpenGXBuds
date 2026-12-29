package com.galaxybuds.client.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.galaxybuds.client.R
import com.galaxybuds.client.state.DeviceViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EqualizerScreen(onBack: () -> Unit, viewModel: DeviceViewModel = viewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val enabled = state.connected
    val contentAlpha by animateFloatAsState(
        targetValue = if (enabled) 1f else 0.5f,
        animationSpec = tween(durationMillis = 300),
        label = "EqualizerConnectedAlpha",
    )

    Scaffold(
        contentWindowInsets = BodyWindowInsets,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.equalizer)) },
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
            // Frequency Chart
            Box(
                modifier = Modifier
                    .padding(16.dp)
                    .fillMaxWidth()
                    .height(260.dp)
                    .graphicsLayer { alpha = contentAlpha }
                    .clip(RoundedCornerShape(24.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f))
                    .padding(24.dp)
            ) {
                EqualizerChart(preset = state.equalizerMode)
            }

            Spacer(Modifier.height(16.dp))

            // Presets Grid with Glider
            BoxWithConstraints(
                modifier = Modifier
                    .padding(horizontal = 16.dp)
                    .graphicsLayer { alpha = contentAlpha }
            ) {
                val buttonWidth = (this.maxWidth - 12.dp) / 2
                val buttonHeight = 52.dp
                val verticalSpacing = 12.dp

                val presets = listOf(
                    0 to stringResource(R.string.balanced),
                    1 to stringResource(R.string.bass_boost),
                    2 to stringResource(R.string.soft),
                    3 to stringResource(R.string.dynamic),
                    4 to stringResource(R.string.clear),
                    5 to stringResource(R.string.treble_boost)
                )

                val selectedIndex = presets.indexOfFirst { it.first == state.equalizerMode }.coerceAtLeast(0)
                val row = selectedIndex / 2
                val col = selectedIndex % 2

                val highlightOffsetX by animateDpAsState(
                    targetValue = if (col == 0) 0.dp else (buttonWidth + 12.dp),
                    animationSpec = tween(durationMillis = 300),
                    label = "EqHighlightOffsetX"
                )
                val highlightOffsetY by animateDpAsState(
                    targetValue = (buttonHeight + verticalSpacing) * row,
                    animationSpec = tween(durationMillis = 300),
                    label = "EqHighlightOffsetY"
                )
                val highlightAlpha by animateFloatAsState(
                    targetValue = if (state.equalizerEnabled) 1f else 0.45f,
                    animationSpec = tween(durationMillis = 250),
                    label = "EqHighlightAlpha",
                )

                // Animated Highlight Background (offset read in layout phase)
                Box(
                    modifier = Modifier
                        .offset { IntOffset(highlightOffsetX.roundToPx(), highlightOffsetY.roundToPx()) }
                        .size(width = buttonWidth, height = buttonHeight)
                        .graphicsLayer { alpha = highlightAlpha }
                        .clip(RoundedCornerShape(26.dp))
                        .background(MaterialTheme.colorScheme.primary)
                )

                Column {
                    for (i in 0 until 3) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            PresetButton(
                                label = presets[i * 2].second,
                                selected = state.equalizerMode == presets[i * 2].first,
                                enabled = enabled,
                                onClick = { viewModel.setEqualizer(presets[i * 2].first != 0, presets[i * 2].first) },
                                modifier = Modifier.weight(1f)
                            )
                            PresetButton(
                                label = presets[i * 2 + 1].second,
                                selected = state.equalizerMode == presets[i * 2 + 1].first,
                                enabled = enabled,
                                onClick = { viewModel.setEqualizer(presets[i * 2 + 1].first != 0, presets[i * 2 + 1].first) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            // Description
            Text(
                text = when (state.equalizerMode) {
                    0 -> stringResource(R.string.balanced_desc)
                    1 -> stringResource(R.string.bass_boost_desc)
                    2 -> stringResource(R.string.soft_desc)
                    3 -> stringResource(R.string.dynamic_desc)
                    4 -> stringResource(R.string.clear_desc)
                    5 -> stringResource(R.string.treble_boost_desc)
                    else -> ""
                },
                modifier = Modifier.padding(horizontal = 24.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            
            Spacer(Modifier.height(32.dp))
            NavigationBarSpacer()
        }
    }
}

@Composable
fun PresetButton(
    label: String,
    selected: Boolean,
    enabled: Boolean = true,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .height(52.dp)
            .clip(RoundedCornerShape(26.dp))
            .background(if (selected) Color.Transparent else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
            .selectable(
                selected = selected,
                enabled = enabled,
                role = Role.RadioButton,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Medium,
            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
fun EqualizerChart(preset: Int) {
    val primaryColor = MaterialTheme.colorScheme.primary
    val mutedColor = MaterialTheme.colorScheme.onSurfaceVariant
    val barColor = mutedColor.copy(alpha = 0.25f)
    val gridColor = mutedColor.copy(alpha = 0.12f)
    
    val targetLevels = when (preset) {
        0 -> listOf(0.5f, 0.5f, 0.5f, 0.5f, 0.5f, 0.5f, 0.5f, 0.5f, 0.5f) // Balanced
        1 -> listOf(0.7f, 0.8f, 0.6f, 0.5f, 0.4f, 0.3f, 0.3f, 0.4f, 0.4f) // Bass Boost
        2 -> listOf(0.5f, 0.7f, 0.65f, 0.55f, 0.45f, 0.35f, 0.35f, 0.3f, 0.4f) // Soft
        3 -> listOf(0.6f, 0.65f, 0.6f, 0.5f, 0.45f, 0.4f, 0.55f, 0.65f, 0.5f) // Dynamic
        4 -> listOf(0.2f, 0.3f, 0.4f, 0.5f, 0.6f, 0.55f, 0.5f, 0.75f, 0.6f) // Clear
        5 -> listOf(0.3f, 0.45f, 0.6f, 0.65f, 0.6f, 0.6f, 0.6f, 0.85f, 0.65f) // Treble Boost
        else -> listOf(0.5f, 0.5f, 0.5f, 0.5f, 0.5f, 0.5f, 0.5f, 0.5f, 0.5f)
    }

    val labels = listOf("63", "125", "250", "500", "1k", "2k", "4k", "8k", "16k")

    Box(modifier = Modifier.fillMaxSize()) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val width = size.width
            val height = size.height - 20.dp.toPx()

            // Draw horizontal grid lines
            for (i in 0..4) {
                val y = i * (height / 4)
                drawLine(
                    color = gridColor,
                    start = Offset(0f, y),
                    end = Offset(width, y),
                    strokeWidth = 1.dp.toPx()
                )
            }
        }
        
        Row(
            modifier = Modifier.fillMaxSize().padding(bottom = 20.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            targetLevels.forEach { target ->
                val animatedLevel by animateFloatAsState(
                    targetValue = target,
                    animationSpec = tween(durationMillis = 500),
                    label = "EqBarLevel"
                )
                
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .width(4.dp)
                        .background(barColor, RoundedCornerShape(2.dp)),
                    contentAlignment = Alignment.BottomCenter
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .fillMaxHeight(animatedLevel)
                            .background(primaryColor, RoundedCornerShape(2.dp))
                    )
                }
            }
        }

        // Draw labels at the bottom
        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            labels.forEach { label ->
                Text(label, style = MaterialTheme.typography.labelSmall, fontSize = 10.sp, color = mutedColor)
            }
        }
    }
}
