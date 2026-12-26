package com.galaxybuds.client.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.galaxybuds.client.R
import com.galaxybuds.client.state.DeviceViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ManageConnectionsScreen(
    onBack: () -> Unit,
    viewModel: DeviceViewModel = viewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var showResetConfirm by remember { mutableStateOf(false) }

    Scaffold(
        contentWindowInsets = BodyWindowInsets,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.manage_connections)) },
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

            SettingsGroup(enabled = state.connected) {
                SettingRow(
                    title = stringResource(R.string.calls),
                    hasSwitch = true,
                    checked = state.isCallsConnected,
                    enabled = state.connected,
                    onCheckedChange = { viewModel.setCallsEnabled(it) },
                    onClick = {}
                )
                HorizontalDivider(modifier = Modifier.padding(start = 16.dp))
                SettingRow(
                    title = stringResource(R.string.audio),
                    hasSwitch = true,
                    checked = state.isAudioConnected,
                    enabled = state.connected,
                    onCheckedChange = { viewModel.setAudioEnabled(it) },
                    onClick = {}
                )
            }

            Spacer(Modifier.height(16.dp))

            SettingsGroup(enabled = state.connected) {
                SettingRow(
                    title = stringResource(R.string.seamless_connection),
                    hasSwitch = true,
                    checked = state.seamlessConnection,
                    enabled = state.connected,
                    onCheckedChange = { viewModel.setSeamlessConnection(it) },
                    onClick = {}
                )
            }

            Spacer(Modifier.height(16.dp))

            SettingsGroup(enabled = state.connected) {
                SettingRow(
                    title = stringResource(R.string.restore),
                    enabled = state.connected,
                    onClick = { showResetConfirm = true }
                )
            }
            
            Spacer(Modifier.height(16.dp))
            NavigationBarSpacer()
        }
    }

    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            title = { Text(stringResource(R.string.restore_confirm_title)) },
            text = { Text(stringResource(R.string.restore_confirm_desc)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showResetConfirm = false
                        viewModel.resetDevice()
                    },
                    enabled = state.connected,
                ) {
                    Text(
                        text = stringResource(R.string.restore),
                        color = if (state.connected) MaterialTheme.colorScheme.error
                        else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirm = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }
}
