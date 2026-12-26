package com.galaxybuds.client.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeMute
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.galaxybuds.client.R
import com.galaxybuds.client.core.PlacementState
import com.galaxybuds.client.state.DeviceViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FindMyBudsScreen(onBack: () -> Unit, viewModel: DeviceViewModel = viewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var showConfirmation by remember { mutableStateOf(false) }

    LaunchedEffect(state.connected) {
        if (!state.connected) showConfirmation = false
    }

    if (showConfirmation) {
        AlertDialog(
            onDismissRequest = { showConfirmation = false },
            title = { Text(stringResource(R.string.find_my_buds_dialog_title)) },
            text = { Text(stringResource(R.string.find_my_buds_dialog_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.setSearching(true)
                        showConfirmation = false
                    },
                    enabled = state.connected,
                ) {
                    Text(stringResource(R.string.play_sound))
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmation = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    Scaffold(
        contentWindowInsets = BodyWindowInsets,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.find_my_buds)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                }
            )
        },
        bottomBar = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    // The button stays clear of the transparent navigation bar.
                    .navigationBarsPadding()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Button(
                    onClick = {
                        if (state.isSearching) {
                            viewModel.setSearching(false)
                        } else {
                            showConfirmation = true
                        }
                    },
                    enabled = state.connected || state.isSearching,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp),
                    shape = CircleShape,
                    colors = if (state.isSearching) 
                        androidx.compose.material3.ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                        ) else androidx.compose.material3.ButtonDefaults.buttonColors()
                ) {
                    Text(
                        text = if (state.isSearching) stringResource(R.string.stop) else stringResource(R.string.start),
                        style = MaterialTheme.typography.titleMedium
                    )
                }
            }
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .padding(paddingValues)
                .fillMaxSize()
                .padding(horizontal = 24.dp)
                .verticalScroll(rememberScrollState())
                .alpha(if (state.connected) 1f else 0.5f),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.height(48.dp))

            // Music Note Icon
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(
                        if (state.isSearching) MaterialTheme.colorScheme.primary 
                        else MaterialTheme.colorScheme.primaryContainer
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.MusicNote,
                    contentDescription = null,
                    tint = if (state.isSearching) MaterialTheme.colorScheme.onPrimary 
                           else MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(32.dp)
                )
            }

            Spacer(Modifier.height(32.dp))

            Text(
                text = if (state.isSearching) 
                    stringResource(R.string.stop_searching_hint, state.model.displayName)
                    else stringResource(R.string.find_my_buds_hint),
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurface
            )

            Spacer(Modifier.height(64.dp))
            HorizontalDivider(modifier = Modifier.padding(horizontal = 32.dp), thickness = 0.5.dp, color = Color.Gray.copy(alpha = 0.3f))
            Spacer(Modifier.height(48.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                BudStatusItem(
                    label = stringResource(R.string.left),
                    side = EarSide.LEFT,
                    image = state.leftImage,
                    deviceColor = state.deviceColor,
                    placement = state.placementL,
                    isMuted = state.isLeftMuted,
                    isSearching = state.isSearching,
                    enabled = state.connected,
                    onMuteToggle = { viewModel.setMuted(!state.isLeftMuted, state.isRightMuted) }
                )
                BudStatusItem(
                    label = stringResource(R.string.right),
                    side = EarSide.RIGHT,
                    image = state.rightImage,
                    deviceColor = state.deviceColor,
                    placement = state.placementR,
                    isMuted = state.isRightMuted,
                    isSearching = state.isSearching,
                    enabled = state.connected,
                    onMuteToggle = { viewModel.setMuted(state.isLeftMuted, !state.isRightMuted) }
                )
            }
            
            Spacer(Modifier.height(32.dp))
        }
    }
}

@Composable
fun BudStatusItem(
    label: String,
    side: EarSide,
    image: String?,
    deviceColor: Int = 0,
    placement: PlacementState,
    isMuted: Boolean,
    isSearching: Boolean,
    enabled: Boolean,
    onMuteToggle: () -> Unit
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        
        Spacer(Modifier.height(16.dp))

        Box(contentAlignment = Alignment.BottomEnd) {
            EarbudArt(
                leftImage = if (side == EarSide.LEFT) image else null,
                rightImage = if (side == EarSide.RIGHT) image else null,
                colorInt = if (deviceColor != 0) deviceColor else EarbudArtFallbackColor,
                size = 130.dp
            )
            
            if (isSearching && placement != PlacementState.Disconnected && enabled) {
                IconButton(
                    onClick = onMuteToggle,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surface)
                ) {
                    Icon(
                        imageVector = if (isMuted) Icons.AutoMirrored.Filled.VolumeMute else Icons.AutoMirrored.Filled.VolumeUp,
                        contentDescription = stringResource(if (isMuted) R.string.unmute_earbud else R.string.mute_earbud),
                        modifier = Modifier.size(24.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        Spacer(Modifier.height(16.dp))

        val isConnected = placement != PlacementState.Disconnected
        Text(
            text = if (isConnected) stringResource(R.string.connected) else stringResource(R.string.disconnected),
            style = MaterialTheme.typography.bodyMedium,
            color = if (isConnected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
        )
    }
}
