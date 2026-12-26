package com.galaxybuds.client.ui

import android.app.Activity
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.galaxybuds.client.R
import com.galaxybuds.client.core.PlacementState
import com.galaxybuds.client.protocol.decoders.FitTestDecoder
import com.galaxybuds.client.state.DeviceViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FitTestScreen(onBack: () -> Unit, viewModel: DeviceViewModel = viewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    // Ensure test is stopped when actually leaving the screen (not on rotation)
    DisposableEffect(Unit) {
        onDispose {
            val changingConfig = (context as? Activity)?.isChangingConfigurations == true
            if (!changingConfig && viewModel.uiState.value.fitTestActive) {
                viewModel.setFitTestActive(false)
            }
        }
    }

    Scaffold(
        contentWindowInsets = BodyWindowInsets,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.fit_test)) },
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
                .padding(paddingValues)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .alpha(if (state.connected) 1f else 0.5f),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.height(32.dp))

            // Pulsating Speaker Icon - only animates while test is active
            Box(modifier = Modifier.heightIn(min = 100.dp), contentAlignment = Alignment.Center) {
                if (state.fitTestActive) {
                    FitTestPulseRing()
                }
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(
                            if (state.fitTestActive) MaterialTheme.colorScheme.primary 
                            else MaterialTheme.colorScheme.primaryContainer
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.MusicNote,
                        contentDescription = null,
                        tint = if (state.fitTestActive) MaterialTheme.colorScheme.onPrimary 
                               else MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(32.dp)
                    )
                }
            }
            
            // Description area - flexible minimum height for large fonts/localization
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 120.dp)
                    .padding(horizontal = 24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = if (state.fitTestActive) stringResource(R.string.testing) 
                               else stringResource(R.string.fit_test_desc_full),
                        style = MaterialTheme.typography.bodyLarge,
                        textAlign = TextAlign.Center
                    )
                }
            }
            
            // Warning area - Reserved minimum height for localized text
            Box(
                modifier = Modifier.heightIn(min = 48.dp).fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                // Less strict check: allow if wearing OR idle (to help if sensors are glitchy)
                val isBothInEar = (state.placementL == PlacementState.Wearing || state.placementL == PlacementState.Idle) && 
                                 (state.placementR == PlacementState.Wearing || state.placementR == PlacementState.Idle)
                
                if (!state.fitTestActive && !isBothInEar && state.connected) {
                    Text(
                        text = stringResource(R.string.fit_test_warning),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.labelMedium,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }
            }
            
            Spacer(Modifier.height(16.dp))

            // Button area - Fixed height
            Box(modifier = Modifier.height(64.dp), contentAlignment = Alignment.Center) {
                val isBothInEar = (state.placementL == PlacementState.Wearing || state.placementL == PlacementState.Idle) && 
                                 (state.placementR == PlacementState.Wearing || state.placementR == PlacementState.Idle)
                
                if (!state.fitTestActive) {
                    Button(
                        onClick = { viewModel.setFitTestActive(true) },
                        enabled = state.connected && isBothInEar
                    ) {
                        Text(stringResource(R.string.start))
                    }
                } else {
                    Button(
                        onClick = { viewModel.setFitTestActive(false) },
                        colors = androidx.compose.material3.ButtonDefaults.filledTonalButtonColors()
                    ) {
                        Text(stringResource(R.string.stop))
                    }
                }
            }

            Spacer(Modifier.height(48.dp))

            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 32.dp),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                FitBudItem(
                    label = stringResource(R.string.left),
                    side = EarSide.LEFT,
                    image = state.leftImage,
                    deviceColor = state.deviceColor,
                    connected = state.connected,
                    placement = state.placementL,
                    result = state.fitTestLeft
                )
                FitBudItem(
                    label = stringResource(R.string.right),
                    side = EarSide.RIGHT,
                    image = state.rightImage,
                    deviceColor = state.deviceColor,
                    connected = state.connected,
                    placement = state.placementR,
                    result = state.fitTestRight
                )
            }
            
            Spacer(Modifier.height(48.dp))
            NavigationBarSpacer()
        }
    }
}

@Composable
private fun FitTestPulseRing() {
    val infiniteTransition = rememberInfiniteTransition(label = "FitTestPulsator")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.2f,
        animationSpec = infiniteRepeatable(
            animation = tween(1000),
            repeatMode = RepeatMode.Reverse
        ),
        label = "PulseScale"
    )
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = 0.5f,
        animationSpec = infiniteRepeatable(
            animation = tween(1000),
            repeatMode = RepeatMode.Reverse
        ),
        label = "PulseAlpha"
    )
    Box(
        modifier = Modifier
            .size(64.dp)
            .graphicsLayer {
                scaleX = pulseScale
                scaleY = pulseScale
                alpha = pulseAlpha
            }
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.3f))
    )
}

@Composable
fun FitBudItem(
    label: String,
    side: EarSide,
    image: String?,
    deviceColor: Int = 0,
    connected: Boolean = true,
    placement: PlacementState,
    result: FitTestDecoder.Result?
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        EarbudArt(
            leftImage = if (side == EarSide.LEFT) image else null,
            rightImage = if (side == EarSide.RIGHT) image else null,
            colorInt = if (deviceColor != 0) deviceColor else EarbudArtFallbackColor,
            size = 120.dp
        )
        Spacer(Modifier.height(12.dp))
        Text(label, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        
        // Status area - Reserved minimum height
        Box(modifier = Modifier.heightIn(min = 24.dp), contentAlignment = Alignment.Center) {
            val isInEar = placement == PlacementState.Wearing || placement == PlacementState.Idle
            val (statusRes, statusColor) = when {
                !connected -> R.string.disconnected to MaterialTheme.colorScheme.onSurfaceVariant
                isInEar -> R.string.in_ear to MaterialTheme.colorScheme.primary
                else -> R.string.out_of_ear to MaterialTheme.colorScheme.error
            }
            Text(
                text = stringResource(statusRes),
                style = MaterialTheme.typography.labelSmall,
                color = statusColor,
            )
        }

        // Result area - Reserved minimum height
        Box(
            modifier = Modifier.heightIn(min = 60.dp).padding(top = 12.dp),
            contentAlignment = Alignment.TopCenter
        ) {
            if (result != null) {
                Text(
                    text = when (result) {
                        FitTestDecoder.Result.Bad -> stringResource(R.string.fit_bad)
                        FitTestDecoder.Result.Good -> stringResource(R.string.fit_good)
                        FitTestDecoder.Result.TestFailed -> stringResource(R.string.fit_failed)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (result == FitTestDecoder.Result.Good) MaterialTheme.colorScheme.primary 
                            else MaterialTheme.colorScheme.error,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}
