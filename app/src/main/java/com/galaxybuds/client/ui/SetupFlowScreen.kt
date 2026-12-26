package com.galaxybuds.client.ui

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.content.Context
import android.content.IntentFilter
import android.content.Intent
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.BluetoothDisabled
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Error
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.core.content.ContextCompat
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import com.galaxybuds.client.R
import com.galaxybuds.client.bt.DeviceDiscovery
import com.galaxybuds.client.bt.DiscoveredDevice
import com.galaxybuds.client.state.DeviceViewModel
import kotlinx.coroutines.delay

enum class SetupStep {
    Welcome,
    Bluetooth,
    Selection,
    Connecting,
    Result
}

@OptIn(ExperimentalAnimationApi::class)
@Composable
fun SetupFlowScreen(
    onFinished: (DiscoveredDevice) -> Unit,
    viewModel: DeviceViewModel = viewModel()
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var currentStep by remember { mutableStateOf(SetupStep.Welcome) }
    var selectedDevice by remember { mutableStateOf<DiscoveredDevice?>(null) }
    var devices by remember { mutableStateOf(emptyList<DiscoveredDevice>()) }
    var loading by remember { mutableStateOf(true) }
    var permissionDenied by remember { mutableStateOf(false) }
    var connectTimedOut by remember { mutableStateOf(false) }
    
    val bluetoothAdapter: BluetoothAdapter? = remember {
        val manager = context.getSystemService(android.content.Context.BLUETOOTH_SERVICE) as? android.bluetooth.BluetoothManager
        manager?.adapter
    }
    var isBluetoothEnabled by remember { mutableStateOf(bluetoothAdapter?.isEnabled == true) }

    val bluetoothLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { _ ->
        isBluetoothEnabled = bluetoothAdapter?.isEnabled == true
    }

    // Use a BroadcastReceiver to listen for Bluetooth state changes instead of polling
    val btReceiver = remember {
        object : android.content.BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                isBluetoothEnabled = bluetoothAdapter?.isEnabled == true
            }
        }
    }

    // Registration is not a coroutine: it must be paired with an unregister in
    // onDispose, or the receiver (and its Context) leaks for the Activity's life.
    DisposableEffect(btReceiver) {
        val filter = IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED)
        ContextCompat.registerReceiver(context, btReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        onDispose { context.unregisterReceiver(btReceiver) }
    }

    val permissionScope = rememberCoroutineScope()

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val hasPermission = result.values.all { it }
            if (hasPermission) {
                permissionDenied = false
                // The result callback is not a suspend context, so the binder
                // call to bondedDevices needs its own coroutine.
                permissionScope.launch {
                    loading = true
                    devices = withContext(Dispatchers.IO) { DeviceDiscovery.getBondedDevices(context) }
                    loading = false
                }
            } else {
                permissionDenied = true
                loading = false
            }
        }
    }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                permissionLauncher.launch(arrayOf(Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_SCAN))
            } else {
                permissionDenied = false
                loading = true
                devices = withContext(Dispatchers.IO) { DeviceDiscovery.getBondedDevices(context) }
                loading = false
            }
        } else {
            permissionDenied = false
            loading = true
            devices = withContext(Dispatchers.IO) { DeviceDiscovery.getBondedDevices(context) }
            loading = false
        }
    }

    Scaffold(
        bottomBar = {
            if (currentStep == SetupStep.Welcome || currentStep == SetupStep.Bluetooth) {
                SetupNavigation(
                    onNext = {
                        currentStep = when (currentStep) {
                            SetupStep.Welcome -> SetupStep.Bluetooth
                            SetupStep.Bluetooth -> SetupStep.Selection
                            else -> currentStep
                        }
                    },
                    showNext = when (currentStep) {
                        SetupStep.Welcome -> true
                        SetupStep.Bluetooth -> isBluetoothEnabled
                        else -> false
                    }
                )
            }
        }
    ) { paddingValues ->
        AnimatedContent(
            targetState = currentStep,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            modifier = Modifier.padding(paddingValues),
            label = "Setup"
        ) { step ->
            when (step) {
                SetupStep.Welcome -> WelcomeStep(state = state)
                SetupStep.Bluetooth -> BluetoothStep(
                    isBluetoothEnabled = isBluetoothEnabled,
                    onEnableRequest = {
                        val enableBtIntent = Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)
                        try {
                            bluetoothLauncher.launch(enableBtIntent)
                        } catch (e: Exception) {
                            // Fallback
                        }
                    }
                )
                SetupStep.Selection -> SelectionStep(
                    devices = devices,
                    loading = loading,
                    permissionDenied = permissionDenied,
                    onRequestPermission = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            permissionLauncher.launch(
                                arrayOf(
                                    Manifest.permission.BLUETOOTH_CONNECT,
                                    Manifest.permission.BLUETOOTH_SCAN,
                                )
                            )
                        }
                    },
                    onDeviceSelected = { device ->
                        selectedDevice = device
                        connectTimedOut = false
                        viewModel.connectToDevice(device.address, device.model, device.name)
                        currentStep = SetupStep.Connecting
                    }
                )
                SetupStep.Connecting -> ConnectingStep(
                    state = state,
                    onSuccess = {
                        connectTimedOut = false
                        currentStep = SetupStep.Result
                    },
                    onError = { timedOut ->
                        connectTimedOut = timedOut
                        currentStep = SetupStep.Result
                    }
                )
                SetupStep.Result -> ResultStep(
                    state = state,
                    timedOut = connectTimedOut,
                    onFinish = { selectedDevice?.let { onFinished(it) } },
                    onRetry = {
                        connectTimedOut = false
                        currentStep = SetupStep.Selection
                    }
                )
            }
        }
    }
}

@Composable
fun WelcomeStep(state: DeviceViewModel.UiState) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        EarbudArt(
            leftImage = state.leftImage ?: "left_pro",
            rightImage = state.rightImage ?: "right_pro",
            colorInt = if (state.deviceColor != 0) state.deviceColor else EarbudArtFallbackColor,
            size = 200.dp
        )
        Spacer(Modifier.height(48.dp))
        Text(
            text = stringResource(R.string.setup_welcome_title),
            style = MaterialTheme.typography.displaySmall,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(16.dp))
        Text(
            text = stringResource(R.string.setup_welcome_desc),
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
fun BluetoothStep(
    isBluetoothEnabled: Boolean,
    onEnableRequest: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(120.dp)
                .clip(CircleShape)
                .background(if (isBluetoothEnabled) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.errorContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (isBluetoothEnabled) Icons.Default.Bluetooth else Icons.Default.BluetoothDisabled,
                contentDescription = null,
                modifier = Modifier.size(64.dp),
                tint = if (isBluetoothEnabled) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onErrorContainer
            )
        }
        Spacer(Modifier.height(48.dp))
        Text(
            text = stringResource(R.string.setup_bluetooth_title),
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(16.dp))
        Text(
            text = stringResource(R.string.setup_bluetooth_desc),
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(32.dp))
        if (!isBluetoothEnabled) {
            Button(onClick = onEnableRequest) {
                Text(stringResource(R.string.enable_bluetooth))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SelectionStep(
    devices: List<DiscoveredDevice>,
    loading: Boolean,
    permissionDenied: Boolean = false,
    onRequestPermission: () -> Unit = {},
    onDeviceSelected: (DiscoveredDevice) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.height(48.dp))
        Text(
            text = stringResource(R.string.setup_select_title),
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.setup_select_desc),
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(32.dp))

        when {
            loading -> CircularProgressIndicator()
            permissionDenied -> Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(top = 24.dp),
            ) {
                Text(
                    text = stringResource(R.string.bluetooth_permission_desc),
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Button(onClick = onRequestPermission) {
                    Text(stringResource(R.string.grant_permission))
                }
            }
            devices.isEmpty() -> Text(
                text = stringResource(R.string.setup_no_devices),
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 24.dp),
            )
            else -> LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(24.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f))
            ) {
                items(devices, key = { it.address }) { device ->
                    DeviceRow(device = device, onClick = { onDeviceSelected(device) })
                    HorizontalDivider(modifier = Modifier.padding(start = 56.dp))
                }
            }
        }
    }
}

@Composable
fun DeviceRow(device: DiscoveredDevice, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Default.Bluetooth, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(device.name, style = MaterialTheme.typography.titleMedium)
            Text(device.model.displayName, style = MaterialTheme.typography.bodySmall)
        }
        Icon(Icons.Default.ChevronRight, contentDescription = null)
    }
}

@Composable
fun ConnectingStep(
    state: DeviceViewModel.UiState,
    onSuccess: () -> Unit,
    onError: (timedOut: Boolean) -> Unit
) {
    LaunchedEffect(state.connected, state.error) {
        if (state.connected) {
            delay(1000)
            onSuccess()
        } else if (state.error != null) {
            onError(false)
        } else {
            delay(15_000)
            onError(true)
        }
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        CircularProgressIndicator(modifier = Modifier.size(64.dp))
        Spacer(Modifier.height(32.dp))
        Text(stringResource(R.string.connecting), style = MaterialTheme.typography.headlineSmall)
    }
}

@Composable
fun ResultStep(
    state: DeviceViewModel.UiState,
    timedOut: Boolean = false,
    onFinish: () -> Unit,
    onRetry: () -> Unit
) {
    val isSuccess = state.connected
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = if (isSuccess) Icons.Default.CheckCircle else Icons.Default.Error,
            contentDescription = null,
            modifier = Modifier.size(120.dp),
            tint = if (isSuccess) Color(0xFF4CAF50) else MaterialTheme.colorScheme.error
        )
        Spacer(Modifier.height(48.dp))
        Text(
            text = if (isSuccess) stringResource(R.string.setup_success_title) else stringResource(R.string.setup_error_title),
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(16.dp))
        Text(
            text = when {
                isSuccess -> stringResource(R.string.setup_success_desc)
                state.error != null -> state.error
                timedOut -> stringResource(R.string.setup_error_timeout)
                else -> stringResource(R.string.setup_unknown_error)
            },
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(48.dp))
        Button(
            onClick = if (isSuccess) onFinish else onRetry,
            modifier = Modifier.fillMaxWidth().height(56.dp),
            shape = CircleShape
        ) {
            Text(if (isSuccess) stringResource(R.string.finish) else stringResource(R.string.refresh))
        }
    }
}

@Composable
fun SetupNavigation(
    onNext: () -> Unit,
    showNext: Boolean
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            // The button stays clear of the transparent navigation bar.
            .navigationBarsPadding()
            .padding(24.dp),
        contentAlignment = Alignment.CenterEnd
    ) {
        if (showNext) {
            Surface(
                onClick = onNext,
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(64.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = stringResource(R.string.next),
                        tint = MaterialTheme.colorScheme.onPrimary
                    )
                }
            }
        }
    }
}
