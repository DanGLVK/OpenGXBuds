package com.galaxybuds.client.state

import android.Manifest
import android.annotation.SuppressLint
import android.app.Application
import android.bluetooth.BluetoothA2dp
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothHeadset
import android.bluetooth.BluetoothManager as AndroidBluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.galaxybuds.client.bt.BluetoothManager
import com.galaxybuds.client.bt.DeviceDiscovery
import com.galaxybuds.client.bt.SmepRenameSession
import com.galaxybuds.client.core.SmepProtocol
import com.galaxybuds.client.core.MsgId
import com.galaxybuds.client.core.Models
import com.galaxybuds.client.core.NoiseControlMode
import com.galaxybuds.client.core.SppMessage
import com.galaxybuds.client.core.Uuids
import com.galaxybuds.client.protocol.EqualizerModeCodec
import com.galaxybuds.client.protocol.ExtendedStatusUpdateEvent
import com.galaxybuds.client.protocol.SppMessageReceiver
import com.galaxybuds.client.protocol.StatusUpdateEvent
import com.galaxybuds.client.protocol.decoders.DebugGetAllDataDecoder
import com.galaxybuds.client.protocol.decoders.DebugSerialNumberDecoder
import com.galaxybuds.client.protocol.decoders.FitTestDecoder
import com.galaxybuds.client.protocol.decoders.MuteUpdateDecoder
import com.galaxybuds.client.protocol.decoders.NoiseControlUpdateDecoder
import com.galaxybuds.client.protocol.encoders.LockTouchpadEncoder
import com.galaxybuds.client.protocol.encoders.ManagerInfoEncoder
import com.galaxybuds.client.protocol.encoders.SetEqualizerEncoder
import com.galaxybuds.client.core.TouchOption
import com.galaxybuds.client.core.PlacementState
import com.galaxybuds.client.core.NoiseControlCycleMode
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

import com.galaxybuds.client.model.database.AppDatabase
import com.galaxybuds.client.model.database.HistoryRecord

import com.galaxybuds.client.model.CustomAction
import com.galaxybuds.client.model.CustomActionStore
import com.galaxybuds.client.service.BudsConnectionService
import com.galaxybuds.client.widget.EarbudsWidgetUpdater

import com.galaxybuds.client.device.Features
import com.galaxybuds.client.device.PlatformCapabilities
import com.galaxybuds.client.protocol.encoders.FmgMuteEarbudEncoder

import com.galaxybuds.client.core.DeviceId

enum class RenameError { Unsupported, ConnectionFailed, InvalidName, WriteFailed }

@Immutable
data class RenameUiState(
    val visible: Boolean = false,
    val loading: Boolean = false,
    val submitting: Boolean = false,
    val currentName: String = "",
    val maxBytes: Int? = null,
    val error: RenameError? = null,
    val success: Boolean = false,
)

/**
 * Central device state. Consumes SppMessageReceiver events and exposes Compose-ready flows.
 * Strictly passive connection logic: only connects SPP if A2DP is already established.
 */
class DeviceViewModel(application: Application) : AndroidViewModel(application) {

    private val db = AppDatabase.getDatabase(application)
    private val historyDao = db.historyDao()
    private var currentAddress: String? = null
    private var lastSessionAddress: String? = PreferencesStore.deviceAddress
    
    private var a2dpProxy: BluetoothA2dp? = null
    private var headsetProxy: BluetoothHeadset? = null

    private val bluetoothReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val action = intent.action
            if (action == BluetoothDevice.ACTION_NAME_CHANGED || action == ACTION_ALIAS_CHANGED) {
                refreshSelectedDeviceName()
                return
            }
            val device = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
            }

            val storedAddress = PreferencesStore.deviceAddress
            if (device != null && device.address == storedAddress) {
                val state = intent.getIntExtra(BluetoothProfile.EXTRA_STATE, BluetoothProfile.STATE_DISCONNECTED)
                
                when (action) {
                    BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED -> {
                        _uiState.value = _uiState.value.copy(isAudioConnected = state == BluetoothProfile.STATE_CONNECTED)
                        if (state == BluetoothProfile.STATE_CONNECTED && !BluetoothManager.isConnected) {
                            val modelName = PreferencesStore.deviceModel
                            val model = Models.entries.firstOrNull { it.name == modelName } ?: Models.NULL
                            connectToDevice(device.address, model, PreferencesStore.deviceName)
                        }
                    }
                    BluetoothHeadset.ACTION_CONNECTION_STATE_CHANGED -> {
                        _uiState.value = _uiState.value.copy(isCallsConnected = state == BluetoothProfile.STATE_CONNECTED)
                    }
                }
            }
        }
    }

    /**
     * Re-reads the selected earbuds' current system name (alias first) and
     * updates the stored name, device cache and UI if it was renamed.
     */
    @SuppressLint("MissingPermission")
    fun refreshSelectedDeviceName() {
        val address = PreferencesStore.deviceAddress ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            ContextCompat.checkSelfPermission(
                getApplication(),
                Manifest.permission.BLUETOOTH_CONNECT
            ) != PackageManager.PERMISSION_GRANTED
        ) return

        val liveName = try {
            val adapter = (getApplication<Application>().getSystemService(Context.BLUETOOTH_SERVICE)
                as AndroidBluetoothManager).adapter
            adapter?.getRemoteDevice(address)?.let { DeviceDiscovery.displayName(it) }
        } catch (_: SecurityException) {
            null
        } ?: return

        if (PreferencesStore.deviceName != liveName) {
            PreferencesStore.deviceName = liveName
            PreferencesStore.setDeviceCache(address, "name", liveName)
        }
        if (_uiState.value.deviceName != liveName) {
            _uiState.value = _uiState.value.copy(deviceName = liveName)
        }
    }

    private val profileListener = object : BluetoothProfile.ServiceListener {
        @SuppressLint("MissingPermission")
        override fun onServiceConnected(profile: Int, proxy: BluetoothProfile?) {
            val storedAddress = PreferencesStore.deviceAddress
            
            when (profile) {
                BluetoothProfile.A2DP -> {
                    a2dpProxy = proxy as? BluetoothA2dp
                    if (storedAddress != null) {
                        val isConnected = a2dpProxy?.connectedDevices?.any { it.address == storedAddress } == true
                        _uiState.value = _uiState.value.copy(isAudioConnected = isConnected)

                        if (isConnected && !BluetoothManager.isConnected) {
                            val modelName = PreferencesStore.deviceModel
                            val model = Models.entries.firstOrNull { it.name == modelName } ?: Models.NULL
                            connectToDevice(storedAddress, model, PreferencesStore.deviceName)
                        }
                    }
                }
                BluetoothProfile.HEADSET -> {
                    headsetProxy = proxy as? BluetoothHeadset
                    if (storedAddress != null) {
                        val isConnected = headsetProxy?.connectedDevices?.any { it.address == storedAddress } == true
                        _uiState.value = _uiState.value.copy(isCallsConnected = isConnected)
                    }
                }
            }
        }
        override fun onServiceDisconnected(profile: Int) {
            when (profile) {
                BluetoothProfile.A2DP -> a2dpProxy = null
                BluetoothProfile.HEADSET -> headsetProxy = null
            }
        }
    }

    // Every field is a primitive, enum, String? or another immutable type, so the
    // compiler-visible stability contract holds and Compose can skip consumers
    // whose fields did not actually change.
    @Immutable
    data class UiState(
        val connected: Boolean = false,
        val model: Models = Models.NULL,
        val deviceName: String? = null,
        val batteryL: Int? = null,
        val batteryR: Int? = null,
        val batteryCase: Int? = null,
        /**
         * True while the levels came from the last session's cache and no status
         * packet has arrived yet; the indicators render dimmed until then.
         */
        val batteryStale: Boolean = true,
        val isLeftCharging: Boolean = false,
        val isRightCharging: Boolean = false,
        val isCaseCharging: Boolean = false,
        val placementL: PlacementState = PlacementState.Disconnected,
        val placementR: PlacementState = PlacementState.Disconnected,
        val serialLeft: String? = null,
        val serialRight: String? = null,
        val buildInfo: String? = null,
        val hardwareVersion: String? = null,
        val softwareVersion: String? = null,
        val noiseControlMode: NoiseControlMode = NoiseControlMode.Off,
        val noiseControlTouchOff: Boolean = false,
        val noiseControlTouchAnc: Boolean = false,
        val noiseControlTouchAmbient: Boolean = false,
        val noiseControlTouchAdaptive: Boolean = false,
        val noiseControlTouchLeftOff: Boolean = false,
        val noiseControlTouchLeftAnc: Boolean = false,
        val noiseControlTouchLeftAmbient: Boolean = false,
        val noiseControlTouchLeftAdaptive: Boolean = false,
        val equalizerEnabled: Boolean = false,
        val equalizerMode: Int = 0,
        val touchpadLocked: Boolean = false,
        val sideSingleTap: Boolean = true,
        val sideDoubleTap: Boolean = true,
        val sideTripleTap: Boolean = true,
        val sideTouchHold: Boolean = true,
        val sideDoubleTapForCallOn: Boolean = true,
        val sideTouchHoldForCallOn: Boolean = true,
        val touchpadOptionL: TouchOption? = null,
        val touchpadOptionR: TouchOption? = null,
        val customActionL: CustomAction? = null,
        val customActionR: CustomAction? = null,
        val deviceColor: Int = 0,
        val leftImage: String? = null,
        val rightImage: String? = null,
        val sideToneEnabled: Boolean = false,
        val callPathControl: Boolean = false,
        val seamlessConnection: Boolean = false,
        val isAudioConnected: Boolean = false,
        val isCallsConnected: Boolean = false,
        val soundBalance: Int = 16,
        val noiseControlsOneEarbud: Boolean = false,
        val ambientOneEarbud: Boolean = false,
        val gamingMode: Boolean = false,
        val ambientCustomEnabled: Boolean = false,
        val ambientCustomVolL: Int = 0,
        val ambientCustomVolR: Int = 0,
        val ambientCustomTone: Int = 0,
        val ambientCustomVoiceBoost: Boolean = false,
        val ambientCustomNoiseReductionLevel: Int = 0,
        val isSearching: Boolean = false,
        val isLeftMuted: Boolean = false,
        val isRightMuted: Boolean = false,
        val fitTestActive: Boolean = false,
        val fitTestLeft: FitTestDecoder.Result? = null,
        val fitTestRight: FitTestDecoder.Result? = null,
        val leftTemp: Double? = null,
        val rightTemp: Double? = null,
        val error: String? = null,
        val connecting: Boolean = false,
    )

    private val _uiState = MutableStateFlow(loadInitialState())
    val uiState: StateFlow<UiState> = _uiState.asStateFlow()

    private val _renameState = MutableStateFlow(RenameUiState())
    val renameState: StateFlow<RenameUiState> = _renameState.asStateFlow()
    private var renameSession: SmepRenameSession? = null
    private var renameJob: Job? = null

    // Persisted display preferences, exposed as observable state rather than read
    // from SharedPreferences inside composition (which never recomposed) or held
    // as local remember state in the root composable (lost on rotation).
    private val _amoledTheme = MutableStateFlow(PreferencesStore.isAmoledTheme)
    val amoledTheme: StateFlow<Boolean> = _amoledTheme.asStateFlow()

    private val _forceAdaptive = MutableStateFlow(PreferencesStore.forceAdaptiveLayout)
    val forceAdaptive: StateFlow<Boolean> = _forceAdaptive.asStateFlow()

    private val _keepInBackground = MutableStateFlow(PreferencesStore.runInBackground)
    val keepInBackground: StateFlow<Boolean> = _keepInBackground.asStateFlow()

    fun setAmoledTheme(enabled: Boolean) {
        _amoledTheme.value = enabled
        PreferencesStore.isAmoledTheme = enabled
    }

    fun setForceAdaptive(enabled: Boolean) {
        _forceAdaptive.value = enabled
        PreferencesStore.forceAdaptiveLayout = enabled
    }

    /**
     * Toggles the foreground connection service. Physical long-press handling
     * requires the app process and its socket to stay alive, so this is exposed
     * to the user in the settings list.
     */
    fun setKeepInBackground(enabled: Boolean) {
        _keepInBackground.value = enabled
        PreferencesStore.runInBackground = enabled
        if (enabled) BudsConnectionService.start(getApplication())
        else BudsConnectionService.stop(getApplication())
    }

    /**
     * True while the UI is at least started.
     *
     * A slow refresh runs only while the screen is visible. It is not there for
     * the battery — that arrives in status packets, which are requested
     * explicitly — but as the connection's heartbeat: an SPP link that goes
     * completely quiet is eventually closed, and the earbuds do not reliably
     * answer the manager's own keep-alive. One small frame every 40 s costs
     * nothing on an already-open radio and keeps the socket alive.
     */
    private var uiVisible = false

    /** Wall clock of the last status packet, used to retry a request exactly once. */
    private var lastStatusAt = 0L

    private var refreshJob: Job? = null

    /** Called from the activity lifecycle (ON_START / ON_STOP). */
    fun setUiVisible(visible: Boolean) {
        if (uiVisible == visible) return
        uiVisible = visible
        // Tells the manager whether a quiet link is idle or actually unruly.
        BluetoothManager.setExpectingData(visible)
        if (visible) {
            refreshSelectedDeviceName()
            requestStatus()
            startRefreshLoop()
        } else {
            refreshJob?.cancel()
            refreshJob = null
        }
    }

    /** One debug request every 40 s while the screen is up; see [uiVisible]. */
    private fun startRefreshLoop() {
        if (refreshJob?.isActive == true) return
        refreshJob = viewModelScope.launch {
            while (uiVisible && BluetoothManager.isConnected) {
                delay(40_000)
                if (!uiVisible) break
                send(SppMessage(MsgId.DEBUG_GET_ALL_DATA, model = _uiState.value.model))
            }
        }
    }

    /**
     * Asks the earbuds for one status packet.
     *
     * This is the only thing that makes battery levels appear: nothing else in
     * the protocol carries them. It is a single frame, so it is cheap enough to
     * send on every foreground transition.
     */
    fun requestStatus() {
        if (!BluetoothManager.isConnected) return
        send(SppMessage(MsgId.EXTENDED_STATUS_UPDATED, model = _uiState.value.model))
    }

    /**
     * Opens the rename dialog and prepares a temporary SMEP session. The normal
     * SPP link is restored after submit, failure, or cancellation.
     */
    fun openRenameDialog() {
        if (_renameState.value.visible) return
        val model = _uiState.value.model
        val spec = com.galaxybuds.client.device.DeviceSpecHelper.findByModel(model)
        val address = targetAddress()
        if (spec?.supports(Features.Rename) != true || !BluetoothManager.isConnected ||
            address == null || model == Models.NULL
        ) {
            _renameState.value = RenameUiState(visible = true, error = RenameError.Unsupported)
            return
        }
        _renameState.value = RenameUiState(visible = true, loading = true)
        renameJob?.cancel()
        renameJob = viewModelScope.launch {
            try {
                closeRenameSession()
                val session = SmepRenameSession.open(address, model) {
                    BluetoothManager.disconnectForAlternative()
                }
                if (!_renameState.value.visible) {
                    session.close()
                    restoreNormalConnection()
                    return@launch
                }
                renameSession = session
                val info = session.readRenameInfo()
                if (!_renameState.value.visible) {
                    closeRenameSession()
                    restoreNormalConnection()
                    return@launch
                }
                _renameState.value = _renameState.value.copy(
                    loading = false,
                    currentName = info.currentName,
                    maxBytes = info.maxBytes,
                )
            } catch (e: Exception) {
                Log.w("DeviceViewModel", "Rename session failed", e)
                closeRenameSession()
                if (_renameState.value.visible) {
                    _renameState.value = _renameState.value.copy(
                        loading = false,
                        error = RenameError.ConnectionFailed,
                    )
                    restoreNormalConnection()
                }
            }
        }
    }

    fun submitRename(name: String) {
        val current = _renameState.value
        if (current.loading || current.submitting || current.success) return
        val limit = current.maxBytes
        if (name.isEmpty() || (limit != null && !SmepProtocol.isValidName(name, limit))) {
            _renameState.value = current.copy(error = RenameError.InvalidName)
            return
        }
        val session = renameSession
        if (session == null) {
            _renameState.value = current.copy(error = RenameError.ConnectionFailed)
            return
        }
        _renameState.value = current.copy(submitting = true, error = null)
        viewModelScope.launch {
            try {
                // Samsung's Bluetooth APEX sends Unix milliseconds as an 8-byte big-endian value.
                session.writeRename(name, System.currentTimeMillis())
                val address = targetAddress()
                val model = _uiState.value.model
                if (address != null) {
                    PreferencesStore.cacheDeviceIdentity(address, model.name, name)
                }
                _uiState.value = _uiState.value.copy(deviceName = name)
                _renameState.value = _renameState.value.copy(
                    submitting = false,
                    success = true,
                    currentName = name,
                )
            } catch (e: Exception) {
                Log.w("DeviceViewModel", "Rename write failed", e)
                _renameState.value = _renameState.value.copy(
                    submitting = false,
                    error = RenameError.WriteFailed,
                )
            } finally {
                closeRenameSession()
                restoreNormalConnection()
            }
        }
    }

    /** Closes the dialog, aborts any pending SMEP connect, and restores SPP. */
    fun cancelRename(completed: Boolean = false) {
        if (_renameState.value.submitting) return
        if (!completed) {
            renameJob?.cancel()
            closeRenameSession()
            SmepRenameSession.abortPending()
            restoreNormalConnection()
        }
        _renameState.value = RenameUiState()
    }

    private fun closeRenameSession() {
        renameSession?.close()
        renameSession = null
    }

    private fun restoreNormalConnection() {
        val address = targetAddress() ?: return
        val model = _uiState.value.model
        if (model == Models.NULL) return
        connectToDevice(address, model, _uiState.value.deviceName ?: PreferencesStore.deviceName)
    }

    /** Serializes history compare-and-insert (see [persistHistory]). */
    private val historyMutex = Mutex()

    /** The trim query scans the whole table, so it runs every N inserts. */
    private var historyInsertsSinceTrim = 0

    /** Address actually being written to: session address or the persisted selection. */
    private fun targetAddress(): String? = currentAddress ?: PreferencesStore.deviceAddress

    /** Last extended-status cache payload written, for change detection (see updateStatus). */
    private var lastCacheSnapshot: Map<String, String?>? = null
    private var lastCacheAddress: String? = null
    private var gamingReportSent: Boolean = false

    /**
     * A level byte is only believed when it looks like a percentage and the
     * earbud is not reported as disconnected. A disconnected earbud keeps its
     * last known level: hiding it made the UI look broken long after the user
     * had seen a value there.
     */
    private fun Int.validLevel(placement: PlacementState, previous: Int?): Int? =
        if (this in 0..100 && (placement != PlacementState.Disconnected || previous == null)) this
        else previous

    private companion object {
        /** Retention cap for the history table. */
        const val HISTORY_ROW_LIMIT = 2000

        /** Fired when the user renames a bonded device in system settings. */
        const val ACTION_ALIAS_CHANGED = "android.bluetooth.device.action.ALIAS_CHANGED"
    }

    /**
     * Buds Core previously shared Buds FE's drawables. If an old install
     * cached FE icon names (or none at all), resolve the Core default now
     * instead of showing FE art until the next status packet arrives. Real
     * Core color choices such as buds_core_white_* are kept.
     */
    private fun resolveInitialIcon(model: Models, cached: String?, side: Int): String? {
        val spec = com.galaxybuds.client.device.DeviceSpecHelper.findByModel(model) ?: return cached
        val key = spec.iconResourceKey
        if (key == "buds_core_onyx" && cached?.startsWith("buds_core_") != true) {
            return "${key}_$side"
        }
        return cached
    }

    private fun loadInitialState(): UiState {
        val address = PreferencesStore.deviceAddress
        // Prefer the per-address profile so a stale global cannot attribute one
        // device's model/name to another device's cached state.
        val modelName = address?.let { PreferencesStore.getDeviceCache(it, "model") } ?: PreferencesStore.deviceModel
        if (address != null && modelName != null) {
            val model = Models.entries.firstOrNull { it.name == modelName } ?: Models.NULL
            val cachedEqMode = EqualizerModeCodec.coerceCachedMode(
                PreferencesStore.getDeviceCache(address, "eqMode")?.toIntOrNull()
            )
            return UiState(
                connected = BluetoothManager.isConnected,
                model = model,
                deviceName = PreferencesStore.getDeviceCache(address, "name") ?: PreferencesStore.deviceName,
                serialLeft = PreferencesStore.getDeviceCache(address, "serialL"),
                serialRight = PreferencesStore.getDeviceCache(address, "serialR"),
                hardwareVersion = PreferencesStore.getDeviceCache(address, "hwRev"),
                softwareVersion = PreferencesStore.getDeviceCache(address, "swVer"),
                leftImage = resolveInitialIcon(model, PreferencesStore.getDeviceCache(address, "leftImg"), 0),
                rightImage = resolveInitialIcon(model, PreferencesStore.getDeviceCache(address, "rightImg"), 1),
                batteryL = PreferencesStore.getDeviceCache(address, "battL")?.toIntOrNull(),
                batteryR = PreferencesStore.getDeviceCache(address, "battR")?.toIntOrNull(),
                batteryCase = PreferencesStore.getDeviceCache(address, "battCase")?.toIntOrNull(),
                noiseControlMode = NoiseControlMode.entries.getOrNull(
                    PreferencesStore.getDeviceCache(address, "ncMode")?.toIntOrNull() ?: -1
                ) ?: NoiseControlMode.Off,
                equalizerEnabled = cachedEqMode != EqualizerModeCodec.OFF,
                equalizerMode = cachedEqMode,
                sideToneEnabled = PreferencesStore.getDeviceCache(address, "sideTone")?.toBoolean() ?: false,
                callPathControl = PreferencesStore.getDeviceCache(address, "callPath")?.toBoolean() ?: false,
                soundBalance = PreferencesStore.getDeviceCache(address, "soundBalance")?.toIntOrNull() ?: 16,
                noiseControlsOneEarbud = PreferencesStore.getDeviceCache(address, "oneEarbud")?.toBoolean() ?: false,
                ambientOneEarbud = PreferencesStore.getDeviceCache(address, "ambientOneEarbud")?.toBoolean() ?: false,
                gamingMode = PlatformCapabilities.supportsGamingMode(model) &&
                    (PreferencesStore.getDeviceCache(address, "gamingMode")?.toBoolean() ?: false),
                ambientCustomEnabled = PreferencesStore.getDeviceCache(address, "ambCustEnabled")?.toBoolean() ?: false,
                ambientCustomVolL = PreferencesStore.getDeviceCache(address, "ambCustVolL")?.toIntOrNull() ?: 0,
                ambientCustomVolR = PreferencesStore.getDeviceCache(address, "ambCustVolR")?.toIntOrNull() ?: 0,
                ambientCustomTone = PreferencesStore.getDeviceCache(address, "ambCustTone")?.toIntOrNull() ?: 0,
                ambientCustomVoiceBoost = PreferencesStore.getDeviceCache(address, "ambCustVoiceBoost")?.toBoolean() ?: false,
                ambientCustomNoiseReductionLevel = PreferencesStore.getDeviceCache(address, "ambCustNoiseRedLevel")?.toIntOrNull() ?: 0,
                touchpadOptionL = TouchOption.entries.firstOrNull { it.name == PreferencesStore.getDeviceCache(address, "touchL") },
                touchpadOptionR = TouchOption.entries.firstOrNull { it.name == PreferencesStore.getDeviceCache(address, "touchR") },
                customActionL = CustomActionStore.load(address, true),
                customActionR = CustomActionStore.load(address, false),
                sideSingleTap = PreferencesStore.getDeviceCache(address, "tapOn")?.toBoolean() ?: true,
                sideDoubleTap = PreferencesStore.getDeviceCache(address, "dtapOn")?.toBoolean() ?: true,
                sideTripleTap = PreferencesStore.getDeviceCache(address, "ttapOn")?.toBoolean() ?: true,
                sideTouchHold = PreferencesStore.getDeviceCache(address, "holdOn")?.toBoolean() ?: true,
                sideDoubleTapForCallOn = PreferencesStore.getDeviceCache(address, "dtapCall")?.toBoolean() ?: true,
                sideTouchHoldForCallOn = PreferencesStore.getDeviceCache(address, "holdCall")?.toBoolean() ?: true
            )
        }
        return UiState()
    }

    // ---- protocol listeners (unregistered in onCleared) ----
    // The SppMessageReceiver object lives for the whole process. Registering
    // anonymous lambdas in init and never unregistering leaked every recreated
    // ViewModel and made every incoming packet processed twice.
    // Decoder callbacks arrive on the socket IO thread; all StateFlow
    // read-modify-write goes through viewModelScope (main dispatcher) so it
    // cannot race updateStatus() running on the same thread.
    private val extendedStatusListener: (ExtendedStatusUpdateEvent) -> Unit = { updateStatus(it) }
    private val statusListener: (StatusUpdateEvent) -> Unit = { updateStatus(it) }
    private val getAllDataListener: (DebugGetAllDataDecoder) -> Unit = { data ->
        viewModelScope.launch {
            val hw = data.hardwareVersion
            val sw = data.softwareVersion

            // Buds Core (and occasionally other models) returns 0 for the
            // thermistor fields when it has no temperature reading; keep the
            // last real value instead of displaying a bogus 0 °C.
            val tempL = data.leftThermistor.takeIf { it > 0.0 } ?: _uiState.value.leftTemp
            val tempR = data.rightThermistor.takeIf { it > 0.0 } ?: _uiState.value.rightTemp
            _uiState.value = _uiState.value.copy(
                leftTemp = tempL,
                rightTemp = tempR,
                hardwareVersion = hw ?: _uiState.value.hardwareVersion,
                softwareVersion = sw ?: _uiState.value.softwareVersion
            )

            // Update cache
            targetAddress()?.let { addr ->
                PreferencesStore.setDeviceCaches(addr) { c ->
                    if (hw != null) c["hwRev"] = hw
                    if (sw != null) c["swVer"] = sw
                }
            }
        }
    }
    private val serialNumberListener: (DebugSerialNumberDecoder) -> Unit = { data ->
        viewModelScope.launch {
            val sL = data.leftSerialNumber?.trim('\u0000', ' ')?.takeIf { s -> s.isNotEmpty() }
            val sR = data.rightSerialNumber?.trim('\u0000', ' ')?.takeIf { s -> s.isNotEmpty() }

            _uiState.value = _uiState.value.copy(
                serialLeft = sL ?: _uiState.value.serialLeft,
                serialRight = sR ?: _uiState.value.serialRight
            )

            // Update cache
            targetAddress()?.let { addr ->
                PreferencesStore.setDeviceCaches(addr) { c ->
                    if (sL != null) c["serialL"] = sL
                    if (sR != null) c["serialR"] = sR
                }
            }
        }
    }
    private val buildStringListener: (String) -> Unit = { value ->
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(buildInfo = value)
        }
    }
    private val findMyGearStoppedListener: () -> Unit = {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isSearching = false)
        }
    }
    private val muteUpdateListener: (MuteUpdateDecoder) -> Unit = { data ->
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLeftMuted = data.leftMuted, isRightMuted = data.rightMuted)
        }
    }
    private val noiseControlUpdateListener: (NoiseControlUpdateDecoder) -> Unit = { data ->
        viewModelScope.launch {
            // Hardware changed mode, trust it directly
            _uiState.value = _uiState.value.copy(noiseControlMode = data.mode)
            val addr = targetAddress()
            if (addr != null) {
                PreferencesStore.setDeviceCache(addr, "ncMode", data.mode.ordinal.toString())
            }
            EarbudsWidgetUpdater.requestUpdate(getApplication())
        }
    }
    private val ambientEnabledListener: (Boolean) -> Unit = { enabled ->
        viewModelScope.launch {
            val currentMode = _uiState.value.noiseControlMode
            val newMode = if (enabled) {
                NoiseControlMode.AmbientSound
            } else if (currentMode == NoiseControlMode.AmbientSound) {
                NoiseControlMode.Off
            } else {
                currentMode
            }
            _uiState.value = _uiState.value.copy(noiseControlMode = newMode)
            val addr = targetAddress()
            if (addr != null) {
                PreferencesStore.setDeviceCache(addr, "ncMode", newMode.ordinal.toString())
            }
            EarbudsWidgetUpdater.requestUpdate(getApplication())
        }
    }
    private val ancEnabledListener: (Boolean) -> Unit = { enabled ->
        viewModelScope.launch {
            val currentMode = _uiState.value.noiseControlMode
            val newMode = if (enabled) {
                NoiseControlMode.NoiseReduction
            } else if (currentMode == NoiseControlMode.NoiseReduction) {
                NoiseControlMode.Off
            } else {
                currentMode
            }
            _uiState.value = _uiState.value.copy(noiseControlMode = newMode)
            val addr = targetAddress()
            if (addr != null) {
                PreferencesStore.setDeviceCache(addr, "ncMode", newMode.ordinal.toString())
            }
            EarbudsWidgetUpdater.requestUpdate(getApplication())
        }
    }
    private val fitTestListener: (FitTestDecoder) -> Unit = { data ->
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                fitTestActive = false,
                fitTestLeft = data.left,
                fitTestRight = data.right
            )
        }
    }

    init {
        // Register passive profile connection monitors
        val filter = IntentFilter().apply {
            addAction(BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED)
            addAction(BluetoothHeadset.ACTION_CONNECTION_STATE_CHANGED)
            addAction(BluetoothDevice.ACTION_NAME_CHANGED)
            addAction(ACTION_ALIAS_CHANGED)
        }
        application.registerReceiver(bluetoothReceiver, filter)

        // Initialize profile proxies
        val adapter = (application.getSystemService(Context.BLUETOOTH_SERVICE) as AndroidBluetoothManager).adapter
        adapter?.getProfileProxy(application, profileListener, BluetoothProfile.A2DP)
        adapter?.getProfileProxy(application, profileListener, BluetoothProfile.HEADSET)

        viewModelScope.launch {
            BluetoothManager.events.collect { event ->
                when (event) {
                    is BluetoothManager.Event.Connecting -> {
                        _uiState.value = _uiState.value.copy(connecting = true, error = null)
                    }
                    is BluetoothManager.Event.Connected -> {
                        gamingReportSent = false
                        _uiState.value = _uiState.value.copy(connected = true, connecting = false, error = null)
                        EarbudsWidgetUpdater.requestUpdate(getApplication())
                        
                        // The socket is up before the earbuds are listening. They
                        // used to get a second to settle; sending immediately made
                        // them close the link, which looked like the app dropping
                        // the connection moments after connecting.
                        delay(1000)
                        val requestedAt = System.currentTimeMillis()
                        requestStatus()
                        viewModelScope.launch {
                            delay(1500)
                            if (lastStatusAt < requestedAt) requestStatus()
                        }

                        send(SppMessage(MsgId.DEBUG_GET_ALL_DATA, model = _uiState.value.model))
                        send(SppMessage(MsgId.DEBUG_SERIAL_NUMBER, model = _uiState.value.model))
                        // If the earbud switch was left on, report a running game
                        // again for this session so low-latency mode actually engages.
                        if (_uiState.value.gamingMode && PlatformCapabilities.supportsGamingMode(_uiState.value.model)) {
                            sendGameModeState(true)
                            setA2dpLatency(true)
                        }
                        startRefreshLoop()
                    }
                    is BluetoothManager.Event.Disconnected -> {
                        currentAddress = null
                        gamingReportSent = false
                        // The heartbeat must not outlive its socket.
                        refreshJob?.cancel()
                        refreshJob = null
                        _uiState.value = _uiState.value.copy(
                            connected = false,
                            connecting = false,
                            // Keep the last known levels dimmed as stale so live
                            // disconnect matches the cached cold-start state and
                            // the battery row doesn't abruptly collapse.
                            batteryStale = true,
                            isLeftCharging = false,
                            isRightCharging = false,
                            isCaseCharging = false,
                            placementL = PlacementState.Disconnected,
                            placementR = PlacementState.Disconnected,
                            // Interaction state must not outlive the link: stale
                            // rows showed wrong UI until the next ESP packet.
                            isSearching = false,
                            isLeftMuted = false,
                            isRightMuted = false,
                            fitTestActive = false
                        )
                        EarbudsWidgetUpdater.requestUpdate(getApplication())
                    }
                    is BluetoothManager.Event.Error -> {
                        // Not every error means the link is down: a malformed
                        // frame is reported here while the socket is still fine.
                        // Taking `connected` from the manager keeps a decode
                        // hiccup from painting the whole UI as disconnected,
                        // which looked exactly like the earbuds dropping.
                        _uiState.value = _uiState.value.copy(
                            connecting = false,
                            connected = BluetoothManager.isConnected,
                            error = event.message
                        )
                    }
                }
            }
        }

        SppMessageReceiver.addExtendedStatusUpdateListener(extendedStatusListener)
        SppMessageReceiver.addStatusUpdateListener(statusListener)
        SppMessageReceiver.addGetAllDataListener(getAllDataListener)
        SppMessageReceiver.addSerialNumberListener(serialNumberListener)
        SppMessageReceiver.addBuildStringListener(buildStringListener)
        SppMessageReceiver.addFindMyGearStoppedListener(findMyGearStoppedListener)
        SppMessageReceiver.addMuteUpdateListener(muteUpdateListener)
        SppMessageReceiver.addNoiseControlUpdateListener(noiseControlUpdateListener)
        SppMessageReceiver.addAmbientEnabledUpdateListener(ambientEnabledListener)
        SppMessageReceiver.addAncEnabledUpdateListener(ancEnabledListener)
        SppMessageReceiver.addFitTestListener(fitTestListener)
    }

    override fun onCleared() {
        super.onCleared()
        renameJob?.cancel()
        closeRenameSession()
        SmepRenameSession.abortPending()
        with(SppMessageReceiver) {
            removeExtendedStatusUpdateListener(extendedStatusListener)
            removeStatusUpdateListener(statusListener)
            removeGetAllDataListener(getAllDataListener)
            removeSerialNumberListener(serialNumberListener)
            removeBuildStringListener(buildStringListener)
            removeFindMyGearStoppedListener(findMyGearStoppedListener)
            removeMuteUpdateListener(muteUpdateListener)
            removeNoiseControlUpdateListener(noiseControlUpdateListener)
            removeAmbientEnabledUpdateListener(ambientEnabledListener)
            removeAncEnabledUpdateListener(ancEnabledListener)
            removeFitTestListener(fitTestListener)
        }
        getApplication<Application>().unregisterReceiver(bluetoothReceiver)
        val adapter = (getApplication<Application>().getSystemService(Context.BLUETOOTH_SERVICE) as AndroidBluetoothManager).adapter
        a2dpProxy?.let { adapter?.closeProfileProxy(BluetoothProfile.A2DP, it) }
        headsetProxy?.let { adapter?.closeProfileProxy(BluetoothProfile.HEADSET, it) }
    }

    private fun updateStatus(event: StatusUpdateEvent) {
        viewModelScope.launch {
            val detectedModel = DeviceId.from(event.earType).let { DeviceId.associatedModel(it) } ?: event.targetModel
            val iconKey = com.galaxybuds.client.device.DeviceSpecHelper.findByModel(detectedModel)?.iconResourceKey ?: "pro"
            
            fun getFallback(side: Int): String {
                return if (iconKey.startsWith("buds")) "${iconKey}_$side" else if (side == 0) "left_$iconKey" else "right_$iconKey"
            }

            // A packet only replaces a level when it actually carries one. The
            // first status after connecting often arrives before the earbuds
            // report placement, and nulling the value there made the display
            // blink out just as it became useful.
            val previous = _uiState.value
            val battL = event.batteryL.validLevel(event.placementL, previous.batteryL)
            val battR = event.batteryR.validLevel(event.placementR, previous.batteryR)
            // 255 means the packet has no case field; 0 means the case is not
            // connected. Only the first is "keep what we had" — a zero from a
            // disconnected case must hide the indicator rather than show 0%.
            val caseBatt = when {
                event.batteryCase in 1..100 -> event.batteryCase
                event.batteryCase == 0 -> null
                else -> previous.batteryCase
            }
            lastStatusAt = System.currentTimeMillis()
            
            val leftImg = DeviceId.from(event.earType).toResourceName(0) ?: getFallback(0)
            val rightImg = DeviceId.from(event.earType).toResourceName(1) ?: getFallback(1)
            val noiseMode = event.noiseControlMode ?: previous.noiseControlMode

            val newState = previous.copy(
                connected = true,
                model = detectedModel,
                batteryL = battL,
                batteryR = battR,
                batteryCase = caseBatt,
                batteryStale = false,
                placementL = event.placementL,
                placementR = event.placementR,
                isLeftCharging = event.isLeftCharging,
                isRightCharging = event.isRightCharging,
                isCaseCharging = event.isCaseCharging,
                leftImage = leftImg,
                rightImage = rightImg,
                noiseControlMode = noiseMode
            )
            
            // 0x60 arrives far more often than the levels change, so the write is
            // gated on an actual difference instead of touching SharedPreferences
            // for every packet.
            if (previous.batteryL != newState.batteryL ||
                previous.batteryR != newState.batteryR ||
                previous.batteryCase != newState.batteryCase ||
                previous.isLeftCharging != newState.isLeftCharging ||
                previous.isRightCharging != newState.isRightCharging ||
                previous.isCaseCharging != newState.isCaseCharging ||
                previous.noiseControlMode != newState.noiseControlMode ||
                previous.placementL != newState.placementL ||
                previous.placementR != newState.placementR ||
                previous.leftImage != leftImg ||
                previous.rightImage != rightImg
            ) {
                targetAddress()?.let { addr ->
                    PreferencesStore.setDeviceCaches(addr) {
                        it["battL"] = newState.batteryL?.toString()
                        it["battR"] = newState.batteryR?.toString()
                        it["battCase"] = newState.batteryCase?.toString()
                        it["chgL"] = newState.isLeftCharging.toString()
                        it["chgR"] = newState.isRightCharging.toString()
                        it["caseCharging"] = newState.isCaseCharging.toString()
                        it["ncMode"] = newState.noiseControlMode.ordinal.toString()
                        it["caseClosed"] = (
                            newState.placementL == PlacementState.ClosedCase ||
                                newState.placementR == PlacementState.ClosedCase
                            ).toString()
                        it["leftImg"] = leftImg
                        it["rightImg"] = rightImg
                    }
                }
            }

            _uiState.value = newState
            EarbudsWidgetUpdater.requestUpdate(getApplication())
            recordHistory(event)
        }
    }

    private fun updateStatus(event: ExtendedStatusUpdateEvent) {
        viewModelScope.launch {
            val detectedModel = DeviceId.from(event.earType).let { DeviceId.associatedModel(it) } ?: event.targetModel
            val iconKey = com.galaxybuds.client.device.DeviceSpecHelper.findByModel(detectedModel)?.iconResourceKey ?: "pro"

            fun getFallback(side: Int): String {
                return if (iconKey.startsWith("buds")) "${iconKey}_$side" else if (side == 0) "left_$iconKey" else "right_$iconKey"
            }

            // A packet only replaces a level when it actually carries one. The
            // first status after connecting often arrives before the earbuds
            // report placement, and nulling the value there made the display
            // blink out just as it became useful.
            val previous = _uiState.value
            val battL = event.batteryL.validLevel(event.placementL, previous.batteryL)
            val battR = event.batteryR.validLevel(event.placementR, previous.batteryR)
            // 255 means the packet has no case field; 0 means the case is not
            // connected. Only the first is "keep what we had" — a zero from a
            // disconnected case must hide the indicator rather than show 0%.
            val caseBatt = when {
                event.batteryCase in 1..100 -> event.batteryCase
                event.batteryCase == 0 -> null
                else -> previous.batteryCase
            }
            lastStatusAt = System.currentTimeMillis()

            val leftImg = DeviceId.from(event.deviceColorL).toResourceName(0) 
                ?: DeviceId.from(event.earType).toResourceName(0)
                ?: getFallback(0)
            val rightImg = DeviceId.from(event.deviceColorR).toResourceName(1)
                ?: DeviceId.from(event.earType).toResourceName(1)
                ?: getFallback(1)

            val newState = _uiState.value.copy(
                connected = true,
                model = detectedModel,
                batteryL = battL,
                batteryR = battR,
                batteryCase = caseBatt,
                batteryStale = false,
                placementL = event.placementL,
                placementR = event.placementR,
                isLeftCharging = event.isLeftCharging,
                isRightCharging = event.isRightCharging,
                isCaseCharging = event.isCaseCharging,
                noiseControlMode = event.noiseControlMode,
                noiseControlTouchOff = event.noiseControlTouchOff,
                noiseControlTouchAnc = event.noiseControlTouchAnc,
                noiseControlTouchAmbient = event.noiseControlTouchAmbient,
                noiseControlTouchAdaptive = event.noiseControlTouchAdaptive,
                noiseControlTouchLeftOff = event.noiseControlTouchLeftOff,
                noiseControlTouchLeftAnc = event.noiseControlTouchLeftAnc,
                noiseControlTouchLeftAmbient = event.noiseControlTouchLeftAmbient,
                noiseControlTouchLeftAdaptive = event.noiseControlTouchLeftAdaptive,
                equalizerEnabled = event.equalizerEnabled,
                equalizerMode = event.equalizerMode,
                touchpadLocked = event.touchpadLock,
                sideSingleTap = event.singleTapOn,
                sideDoubleTap = event.doubleTapOn,
                sideTripleTap = event.tripleTapOn,
                sideTouchHold = event.touchHoldOn,
                sideDoubleTapForCallOn = event.doubleTapForCallOn,
                sideTouchHoldForCallOn = event.touchHoldOnForCallOn,
                touchpadOptionL = event.touchpadOptionL,
                touchpadOptionR = event.touchpadOptionR,
                deviceColor = event.deviceColor,
                sideToneEnabled = event.sideToneEnabled,
                callPathControl = event.callPathControl,
                seamlessConnection = event.seamlessConnectionEnabled,
                soundBalance = event.hearingEnhancements,
                noiseControlsOneEarbud = event.noiseControlsWithOneEarbud,
                ambientCustomEnabled = event.ambientCustomVolumeOn,
                ambientCustomVolL = event.ambientCustomVolumeLeft,
                ambientCustomVolR = event.ambientCustomVolumeRight,
                ambientCustomTone = event.ambientCustomSoundTone,
                ambientCustomVoiceBoost = event.customizeConversationBoost,
                ambientCustomNoiseReductionLevel = event.customizeNoiseReductionLevel,
                gamingMode = event.adjustSoundSync,
                leftImage = leftImg,
                rightImage = rightImg,
            )
            
            // Sync cache with real data. One edit() for the whole batch: this ran
            // on every status packet and previously issued 18 separate writes.
            targetAddress()?.let { addr ->
                val candidate = linkedMapOf<String, String?>()
                candidate["leftImg"] = newState.leftImage
                candidate["rightImg"] = newState.rightImage
                candidate["battL"] = newState.batteryL?.toString()
                candidate["battR"] = newState.batteryR?.toString()
                candidate["battCase"] = newState.batteryCase?.toString()
                candidate["ncMode"] = event.noiseControlMode.ordinal.toString()
                candidate["eqEnabled"] = event.equalizerEnabled.toString()
                    candidate["eqMode"] = event.equalizerMode.toString()
                    candidate["sideTone"] = event.sideToneEnabled.toString()
                    candidate["callPath"] = event.callPathControl.toString()
                    candidate["soundBalance"] = event.hearingEnhancements.toString()
                    candidate["oneEarbud"] = event.noiseControlsWithOneEarbud.toString()
                    candidate["ambCustEnabled"] = event.ambientCustomVolumeOn.toString()
                    candidate["ambCustVolL"] = event.ambientCustomVolumeLeft.toString()
                    candidate["ambCustVolR"] = event.ambientCustomVolumeRight.toString()
                    candidate["ambCustTone"] = event.ambientCustomSoundTone.toString()
                    candidate["ambCustVoiceBoost"] = event.customizeConversationBoost.toString()
                    candidate["ambCustNoiseRedLevel"] = event.customizeNoiseReductionLevel.toString()
                    candidate["gamingMode"] = event.adjustSoundSync.toString()
                    candidate["chgL"] = event.isLeftCharging.toString()
                    candidate["chgR"] = event.isRightCharging.toString()
                    candidate["caseCharging"] = event.isCaseCharging.toString()
                    candidate["caseClosed"] = (
                        event.placementL == PlacementState.ClosedCase ||
                            event.placementR == PlacementState.ClosedCase
                        ).toString()
                    candidate["touchpadLocked"] = event.touchpadLock.toString()
                    event.touchpadOptionL?.let { candidate["touchL"] = it.name }
                    event.touchpadOptionR?.let { candidate["touchR"] = it.name }
                    candidate["tapOn"] = event.singleTapOn.toString()
                    candidate["dtapOn"] = event.doubleTapOn.toString()
                    candidate["ttapOn"] = event.tripleTapOn.toString()
                    candidate["holdOn"] = event.touchHoldOn.toString()
                    candidate["dtapCall"] = event.doubleTapForCallOn.toString()
                    candidate["holdCall"] = event.touchHoldOnForCallOn.toString()

                if (lastCacheSnapshot != candidate || lastCacheAddress != addr) {
                    lastCacheSnapshot = candidate
                    lastCacheAddress = addr
                    PreferencesStore.setDeviceCaches(addr) { c -> c.putAll(candidate) }
                }
            }
            _uiState.value = newState
            EarbudsWidgetUpdater.requestUpdate(getApplication())
            if (event.adjustSoundSync) {
                if (PlatformCapabilities.supportsGamingMode(detectedModel)) {
                    if (!gamingReportSent) sendGameModeState(true)
                    if (!previous.gamingMode) setA2dpLatency(true)
                }
            } else {
                gamingReportSent = false
                if (previous.gamingMode) setA2dpLatency(false)
            }
            recordHistory(event)
            // Reply to EXTENDED_STATUS_UPDATED with MANAGER_INFO (0x88), as
            // both Samsung's Core manager and upstream GalaxyBudsClient do.
            // Without this handshake some firmware (observed with Buds Core)
            // ignores later DEBUG_GET_ALL_DATA requests, leaving temperatures
            // blank.
            sendManagerInfo(detectedModel)
        }
    }

    private fun sendManagerInfo(model: Models) {
        val encoder = ManagerInfoEncoder()
        encoder.targetModel = model
        send(encoder.encode())
    }

    /**
     * Persists a history row, but only when something actually changed.
     *
     * Status packets arrive every few seconds and were all written verbatim,
     * producing near-duplicate rows indefinitely.
     */
    private fun recordHistory(event: StatusUpdateEvent) = viewModelScope.launch {
        val snapshot = HistoryRecord(
            placementL = event.placementL.v,
            placementR = event.placementR.v,
            batteryL = event.batteryL,
            batteryR = event.batteryR,
            batteryCase = event.batteryCase,
            isChargingL = event.isLeftCharging,
            isChargingR = event.isRightCharging,
            isChargingCase = event.isCaseCharging,
            hostDevice = event.mainConnection.v,
            noiseControlMode = event.noiseControlMode?.v
        )
        persistHistory(snapshot)
    }

    private fun recordHistory(event: ExtendedStatusUpdateEvent) = viewModelScope.launch {
        val snapshot = HistoryRecord(
            placementL = event.placementL.v,
            placementR = event.placementR.v,
            batteryL = event.batteryL,
            batteryR = event.batteryR,
            batteryCase = event.batteryCase,
            isChargingL = event.isLeftCharging,
            isChargingR = event.isRightCharging,
            isChargingCase = event.isCaseCharging,
            hostDevice = event.mainConnection.v,
            noiseControlMode = event.noiseControlMode.v
        )
        persistHistory(snapshot)
    }

    /**
     * The compare-and-insert must be atomic: a StatusUpdateEvent and an
     * ExtendedStatusUpdateEvent can arrive back-to-back and both pass the
     * "differs from latest" check before either inserts.
     */
    private suspend fun persistHistory(snapshot: HistoryRecord) {
        historyMutex.withLock {
            if (!shouldRecordHistory(snapshot)) return@withLock
            historyDao.insert(snapshot)
            historyInsertsSinceTrim++
            if (historyInsertsSinceTrim >= 32) {
                historyInsertsSinceTrim = 0
                trimHistory()
            }
        }
    }

    private suspend fun trimHistory() {
        historyDao.trimTo(HISTORY_ROW_LIMIT)
    }

    /** True when [candidate] differs from the most recent stored row. */
    private suspend fun shouldRecordHistory(candidate: HistoryRecord): Boolean {
        val latest = historyDao.getLatest() ?: return true
        return latest.placementL != candidate.placementL ||
            latest.placementR != candidate.placementR ||
            latest.batteryL != candidate.batteryL ||
            latest.batteryR != candidate.batteryR ||
            latest.batteryCase != candidate.batteryCase ||
            latest.isChargingL != candidate.isChargingL ||
            latest.isChargingR != candidate.isChargingR ||
            latest.isChargingCase != candidate.isChargingCase ||
            latest.hostDevice != candidate.hostDevice ||
            latest.noiseControlMode != candidate.noiseControlMode
    }

    fun connectToDevice(address: String, model: Models, name: String?) {
        prepareDeviceSession(address, model, name)
        val spec = com.galaxybuds.client.device.DeviceSpecHelper.findByModel(model)
        BluetoothManager.connect(address, spec?.serviceUuid ?: Uuids.SPP_STANDARD, model)
    }

    /**
     * User-initiated Connect: restore the audio link first when the earbuds are
     * fully disconnected. The A2DP connection broadcast then starts SPP through
     * the normal passive path. If only SPP is missing, connect it directly.
     */
    fun connectFull(address: String, model: Models, name: String?) {
        prepareDeviceSession(address, model, name)
        val spec = com.galaxybuds.client.device.DeviceSpecHelper.findByModel(model)
        val audioConnected = runCatching {
            a2dpProxy?.connectedDevices?.any { it.address.equals(address, ignoreCase = true) } == true
        }.getOrNull() ?: _uiState.value.isAudioConnected

        if (audioConnected) {
            BluetoothManager.connect(address, spec?.serviceUuid ?: Uuids.SPP_STANDARD, model)
            return
        }

        _uiState.value = _uiState.value.copy(connecting = true, error = null)
        val requestedAudio = setProfileConnection(BluetoothProfile.A2DP, true, address)
        setProfileConnection(BluetoothProfile.HEADSET, true, address)
        if (!requestedAudio) {
            // Profile proxy not ready (or hidden API unavailable): fall back to
            // the old SPP-only path instead of leaving the button dead.
            BluetoothManager.connect(address, spec?.serviceUuid ?: Uuids.SPP_STANDARD, model)
        }
    }

    private fun prepareDeviceSession(address: String, model: Models, name: String?) {
        val switchingDevice = !address.equals(lastSessionAddress, ignoreCase = true)
        currentAddress = address
        lastSessionAddress = address
        // Prefer the live system name; a rename after setup used to stay stuck
        // on the old cached name passed in here.
        val liveName = runCatching {
            val adapter = (getApplication<Application>().getSystemService(Context.BLUETOOTH_SERVICE)
                as AndroidBluetoothManager).adapter
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                ContextCompat.checkSelfPermission(
                    getApplication(),
                    Manifest.permission.BLUETOOTH_CONNECT
                ) != PackageManager.PERMISSION_GRANTED
            ) null
            else adapter?.getRemoteDevice(address)?.let { DeviceDiscovery.displayName(it) }
        }.getOrNull()
        val resolvedName = liveName ?: name
        // Cache this device's identity under its own address so switching
        // between paired earbuds keeps model and name separate.
        PreferencesStore.cacheDeviceIdentity(address, model.name, resolvedName)

        // Load cached device info
        val previous = _uiState.value
        val cachedEqMode = EqualizerModeCodec.coerceCachedMode(
            PreferencesStore.getDeviceCache(address, "eqMode")?.toIntOrNull()
        )
        _uiState.value = previous.copy(
            model = model,
            deviceName = resolvedName ?: PreferencesStore.getDeviceCache(address, "name"),
            batteryL = if (switchingDevice) PreferencesStore.getDeviceCache(address, "battL")?.toIntOrNull() else previous.batteryL,
            batteryR = if (switchingDevice) PreferencesStore.getDeviceCache(address, "battR")?.toIntOrNull() else previous.batteryR,
            batteryCase = if (switchingDevice) PreferencesStore.getDeviceCache(address, "battCase")?.toIntOrNull() else previous.batteryCase,
            batteryStale = if (switchingDevice) true else previous.batteryStale,
            isLeftCharging = if (switchingDevice) false else previous.isLeftCharging,
            isRightCharging = if (switchingDevice) false else previous.isRightCharging,
            isCaseCharging = if (switchingDevice) false else previous.isCaseCharging,
            serialLeft = PreferencesStore.getDeviceCache(address, "serialL"),
            serialRight = PreferencesStore.getDeviceCache(address, "serialR"),
            hardwareVersion = PreferencesStore.getDeviceCache(address, "hwRev"),
            softwareVersion = PreferencesStore.getDeviceCache(address, "swVer"),
            leftImage = resolveInitialIcon(model, PreferencesStore.getDeviceCache(address, "leftImg"), 0),
            rightImage = resolveInitialIcon(model, PreferencesStore.getDeviceCache(address, "rightImg"), 1),
            noiseControlMode = NoiseControlMode.entries.getOrNull(
                PreferencesStore.getDeviceCache(address, "ncMode")?.toIntOrNull() ?: -1
            ) ?: NoiseControlMode.Off,
            equalizerEnabled = cachedEqMode != EqualizerModeCodec.OFF,
            equalizerMode = cachedEqMode,
            sideToneEnabled = PreferencesStore.getDeviceCache(address, "sideTone")?.toBoolean() ?: false,
            callPathControl = PreferencesStore.getDeviceCache(address, "callPath")?.toBoolean() ?: false,
            soundBalance = PreferencesStore.getDeviceCache(address, "soundBalance")?.toIntOrNull() ?: 16,
            noiseControlsOneEarbud = PreferencesStore.getDeviceCache(address, "oneEarbud")?.toBoolean() ?: false,
            ambientOneEarbud = PreferencesStore.getDeviceCache(address, "ambientOneEarbud")?.toBoolean() ?: false,
            gamingMode = PreferencesStore.getDeviceCache(address, "gamingMode")?.toBoolean() ?: false,
            ambientCustomEnabled = PreferencesStore.getDeviceCache(address, "ambCustEnabled")?.toBoolean() ?: false,
            ambientCustomVolL = PreferencesStore.getDeviceCache(address, "ambCustVolL")?.toIntOrNull() ?: 0,
            ambientCustomVolR = PreferencesStore.getDeviceCache(address, "ambCustVolR")?.toIntOrNull() ?: 0,
            ambientCustomTone = PreferencesStore.getDeviceCache(address, "ambCustTone")?.toIntOrNull() ?: 0,
            ambientCustomVoiceBoost = PreferencesStore.getDeviceCache(address, "ambCustVoiceBoost")?.toBoolean() ?: false,
            ambientCustomNoiseReductionLevel = PreferencesStore.getDeviceCache(address, "ambCustNoiseRedLevel")?.toIntOrNull() ?: 0,
            touchpadOptionL = TouchOption.entries.firstOrNull { it.name == PreferencesStore.getDeviceCache(address, "touchL") },
            touchpadOptionR = TouchOption.entries.firstOrNull { it.name == PreferencesStore.getDeviceCache(address, "touchR") },
            customActionL = CustomActionStore.load(address, true),
            customActionR = CustomActionStore.load(address, false),
            sideSingleTap = PreferencesStore.getDeviceCache(address, "tapOn")?.toBoolean() ?: true,
            sideDoubleTap = PreferencesStore.getDeviceCache(address, "dtapOn")?.toBoolean() ?: true,
            sideTripleTap = PreferencesStore.getDeviceCache(address, "ttapOn")?.toBoolean() ?: true,
            sideTouchHold = PreferencesStore.getDeviceCache(address, "holdOn")?.toBoolean() ?: true,
            sideDoubleTapForCallOn = PreferencesStore.getDeviceCache(address, "dtapCall")?.toBoolean() ?: true,
            sideTouchHoldForCallOn = PreferencesStore.getDeviceCache(address, "holdCall")?.toBoolean() ?: true
        )
    }

    fun disconnect() {
        BluetoothManager.disconnect()
    }

    fun send(message: SppMessage): Boolean {
        return BluetoothManager.isConnected && BluetoothManager.send(message.encode())
    }

    fun setNoiseControlMode(mode: NoiseControlMode) {
        // Main 3-button toggle: NOISE_CONTROLS (0x78), payload is the NoiseControlMode value
        if (!send(SppMessage(MsgId.NOISE_CONTROLS, payload = byteArrayOf(mode.v.toByte()), model = _uiState.value.model))) return
        _uiState.value = _uiState.value.copy(noiseControlMode = mode)
        val addr = targetAddress()
        if (addr != null) {
            PreferencesStore.setDeviceCache(addr, "ncMode", mode.ordinal.toString())
        }
        EarbudsWidgetUpdater.requestUpdate(getApplication())
    }

    fun setEqualizer(enabled: Boolean, preset: Int) {
        val mode = if (enabled && preset in EqualizerModeCodec.FIRST_PRESET..EqualizerModeCodec.LAST_PRESET) {
            preset
        } else {
            EqualizerModeCodec.OFF
        }
        val args = EqualizerModeCodec.encode(mode)
        val encoder = SetEqualizerEncoder()
        encoder.targetModel = _uiState.value.model
        encoder.isEnabled = args.enabled
        encoder.preset = args.preset
        if (!send(encoder.encode())) return
        _uiState.value = _uiState.value.copy(equalizerEnabled = args.enabled, equalizerMode = mode)
        val addr = targetAddress()
        if (addr != null) {
            PreferencesStore.setDeviceCache(addr, "eqEnabled", args.enabled.toString())
            PreferencesStore.setDeviceCache(addr, "eqMode", mode.toString())
        }
    }

    fun setTouchpadLocked(locked: Boolean) {
        val encoder = LockTouchpadEncoder()
        encoder.targetModel = _uiState.value.model
        encoder.lockAll = locked
        // Restore individual states from state
        encoder.tapOn = _uiState.value.sideSingleTap
        encoder.doubleTapOn = _uiState.value.sideDoubleTap
        encoder.tripleTapOn = _uiState.value.sideTripleTap
        encoder.holdTapOn = _uiState.value.sideTouchHold
        encoder.doubleTapCallOn = _uiState.value.sideDoubleTapForCallOn
        encoder.holdTapCallOn = _uiState.value.sideTouchHoldForCallOn

        if (!send(encoder.encode())) return
        _uiState.value = _uiState.value.copy(touchpadLocked = locked)
        targetAddress()?.let {
            PreferencesStore.setDeviceCache(it, "touchpadLocked", locked.toString())
            EarbudsWidgetUpdater.requestUpdate(getApplication())
        }
    }

    fun setTouchAction(
        tap: Boolean = _uiState.value.sideSingleTap,
        double: Boolean = _uiState.value.sideDoubleTap,
        triple: Boolean = _uiState.value.sideTripleTap,
        hold: Boolean = _uiState.value.sideTouchHold,
        doubleCall: Boolean = _uiState.value.sideDoubleTapForCallOn,
        holdCall: Boolean = _uiState.value.sideTouchHoldForCallOn
    ) {
        val encoder = LockTouchpadEncoder()
        encoder.targetModel = _uiState.value.model
        encoder.lockAll = _uiState.value.touchpadLocked
        encoder.tapOn = tap
        encoder.doubleTapOn = double
        encoder.tripleTapOn = triple
        encoder.holdTapOn = hold
        encoder.doubleTapCallOn = doubleCall
        encoder.holdTapCallOn = holdCall

        if (!send(encoder.encode())) return
        _uiState.value = _uiState.value.copy(
            sideSingleTap = tap,
            sideDoubleTap = double,
            sideTripleTap = triple,
            sideTouchHold = hold,
            sideDoubleTapForCallOn = doubleCall,
            sideTouchHoldForCallOn = holdCall
        )
        
        targetAddress()?.let { addr ->
            PreferencesStore.setDeviceCaches(addr) {
                it["tapOn"] = tap.toString()
                it["dtapOn"] = double.toString()
                it["ttapOn"] = triple.toString()
                it["holdOn"] = hold.toString()
                it["dtapCall"] = doubleCall.toString()
                it["holdCall"] = holdCall.toString()
            }
        }
    }

    fun setSidetoneEnabled(enabled: Boolean) {
        if (!send(SppMessage(MsgId.SET_SIDETONE, payload = byteArrayOf(if (enabled) 1 else 0), model = _uiState.value.model))) return
        _uiState.value = _uiState.value.copy(sideToneEnabled = enabled)
        targetAddress()?.let { PreferencesStore.setDeviceCache(it, "sideTone", enabled.toString()) }
    }

    fun setCallPathControl(enabled: Boolean) {
        // Boolean value has to be inverted: 0 for enabled, 1 for disabled
        if (!send(SppMessage(MsgId.SET_CALL_PATH_CONTROL, payload = byteArrayOf(if (enabled) 0 else 1), model = _uiState.value.model))) return
        _uiState.value = _uiState.value.copy(callPathControl = enabled)
        targetAddress()?.let { PreferencesStore.setDeviceCache(it, "callPath", enabled.toString()) }
    }

    fun setSeamlessConnection(enabled: Boolean) {
        // Boolean value has to be inverted: 0 for enabled, 1 for disabled
        if (!send(SppMessage(MsgId.SET_SEAMLESS_CONNECTION, payload = byteArrayOf(if (enabled) 0 else 1), model = _uiState.value.model))) return
        _uiState.value = _uiState.value.copy(seamlessConnection = enabled)
    }

    /**
     * Samsung's Gaming mode is two messages: 0x85 persists the "minimize audio
     * delay" switch (ADJUST_SOUND_SYNC), while 0x87 reports whether a game is
     * currently running (bit 4) and whether the phone is in use (bit 0). The
     * earbuds only engage low latency when both agree.
     */
    fun setGamingMode(enabled: Boolean) {
        val model = _uiState.value.model
        if (!PlatformCapabilities.supportsGamingMode(model) || !_uiState.value.connected) return
        setA2dpLatency(enabled)
        if (enabled) {
            send(SppMessage(MsgId.ADJUST_SOUND_SYNC, payload = byteArrayOf(1), model = model))
            sendGameModeState(true)
        } else {
            send(SppMessage(MsgId.GAME_MODE, payload = byteArrayOf(0x01), model = model))
            send(SppMessage(MsgId.ADJUST_SOUND_SYNC, payload = byteArrayOf(0), model = model))
            gamingReportSent = false
        }
        _uiState.value = _uiState.value.copy(gamingMode = enabled)
        targetAddress()?.let { PreferencesStore.setDeviceCache(it, "gamingMode", enabled.toString()) }
    }

    /**
     * Samsung's Bluetooth stack exposes a hidden A2DP latency profile switch.
     * Its boolean return is not a capability signal (the JNI path reports
     * success even when the vendor capability is missing).
     */
    private fun setA2dpLatency(enabled: Boolean) {
        val proxy = a2dpProxy ?: return
        val address = targetAddress() ?: return
        val adapter = (getApplication<Application>().getSystemService(Context.BLUETOOTH_SERVICE)
            as AndroidBluetoothManager).adapter
        val device = adapter?.getRemoteDevice(address) ?: return
        try {
            val method = BluetoothA2dp::class.java.getMethod(
                "semSetLatency",
                BluetoothDevice::class.java,
                Int::class.javaPrimitiveType,
            )
            method.invoke(proxy, device, if (enabled) 1 else 0)
        } catch (e: Exception) {
            Log.d("DeviceViewModel", "A2DP latency control unavailable: ${e.message}")
        }
    }

    private fun sendGameModeState(gameRunning: Boolean) {
        val model = _uiState.value.model
        // Bit 0 = phone in use, bit 4 = game in foreground.
        val state = if (gameRunning) 0x11 else 0x01
        send(SppMessage(MsgId.GAME_MODE, payload = byteArrayOf(state.toByte()), model = model))
        gamingReportSent = gameRunning
    }

    fun setAudioEnabled(enabled: Boolean) {
        setProfileConnection(BluetoothProfile.A2DP, enabled)
    }

    fun setCallsEnabled(enabled: Boolean) {
        setProfileConnection(BluetoothProfile.HEADSET, enabled)
    }

    private fun setProfileConnection(
        profile: Int,
        connected: Boolean,
        address: String? = targetAddress(),
    ): Boolean {
        val proxy = when (profile) {
            BluetoothProfile.A2DP -> a2dpProxy
            BluetoothProfile.HEADSET -> headsetProxy
            else -> null
        }
        val adapter = (getApplication<Application>().getSystemService(Context.BLUETOOTH_SERVICE) as AndroidBluetoothManager).adapter
        val device = if (address != null) adapter?.getRemoteDevice(address) else null

        if (proxy != null && device != null) {
            return try {
                val methodName = if (connected) "connect" else "disconnect"
                val method = proxy.javaClass.getMethod(methodName, BluetoothDevice::class.java)
                method.isAccessible = true
                method.invoke(proxy, device)
                true
            } catch (e: Exception) {
                Log.e("DeviceViewModel", "Failed to ${if (connected) "connect" else "disconnect"} profile $profile: ${e.message}")
                false
            }
        }
        return false
    }

    fun resetDevice() {
        send(SppMessage(MsgId.RESET, model = _uiState.value.model))
    }

    fun setSoundBalance(balance: Int) {
        if (!send(SppMessage(MsgId.SET_HEARING_ENHANCEMENTS, payload = byteArrayOf(balance.toByte()), model = _uiState.value.model))) return
        _uiState.value = _uiState.value.copy(soundBalance = balance)
        targetAddress()?.let { PreferencesStore.setDeviceCache(it, "soundBalance", balance.toString()) }
    }

    fun setNoiseControlsOneEarbud(enabled: Boolean) {
        if (!send(SppMessage(MsgId.SET_ANC_WITH_ONE_EARBUD, payload = byteArrayOf(if (enabled) 1 else 0), model = _uiState.value.model))) return
        _uiState.value = _uiState.value.copy(noiseControlsOneEarbud = enabled)
        targetAddress()?.let { PreferencesStore.setDeviceCache(it, "oneEarbud", enabled.toString()) }
    }

    fun setAmbientOneEarbud(enabled: Boolean) {
        _uiState.value = _uiState.value.copy(ambientOneEarbud = enabled)
        targetAddress()?.let { PreferencesStore.setDeviceCache(it, "ambientOneEarbud", enabled.toString()) }
    }

    fun setAmbientCustom(enabled: Boolean, volL: Int, volR: Int, tone: Int) {
        val spec = com.galaxybuds.client.device.DeviceSpecHelper.findByModel(_uiState.value.model)
        if (spec?.supports(Features.AmbientCustomize) != true) return
        val maxVol = spec.maximumLeftRightAmbientVolume()
        val clampedL = volL.coerceIn(0, maxVol)
        val clampedR = volR.coerceIn(0, maxVol)
        val clampedTone = tone.coerceIn(0, 4)
        val encoder = com.galaxybuds.client.protocol.encoders.CustomizeAmbientEncoder()
        encoder.targetModel = _uiState.value.model
        encoder.isEnabled = enabled
        encoder.ambientVolumeLeft = clampedL.toByte()
        encoder.ambientVolumeRight = clampedR.toByte()
        encoder.ambientTone = clampedTone.toByte()
        val current = _uiState.value
        encoder.voiceBoost = if (current.ambientCustomVoiceBoost) 1 else 0
        encoder.noiseReductionLevel = current.ambientCustomNoiseReductionLevel.toByte()
        if (!send(encoder.encode())) return
        _uiState.value = _uiState.value.copy(
            ambientCustomEnabled = enabled,
            ambientCustomVolL = clampedL,
            ambientCustomVolR = clampedR,
            ambientCustomTone = clampedTone
        )
        targetAddress()?.let { addr ->
            PreferencesStore.setDeviceCaches(addr) {
                it["ambCustEnabled"] = enabled.toString()
                it["ambCustVolL"] = clampedL.toString()
                it["ambCustVolR"] = clampedR.toString()
                it["ambCustTone"] = clampedTone.toString()
            }
        }
    }

    fun setTouchOption(isLeft: Boolean, option: TouchOption) {
        val spec = com.galaxybuds.client.device.DeviceSpecHelper.findByModel(_uiState.value.model)
        val touchMap = spec?.touchMap ?: com.galaxybuds.client.device.StandardTouchMap

        // The SET_TOUCHPAD_OPTION payload always carries both sides, so the
        // byte of the *unchanged* bud must be known too. The previous fallbacks
        // (NoiseControl/Volume) are kept for when that side's state is not yet
        // cached, but TouchMap used to substitute byte 0 for options the
        // connected model has no mapping for — which silently reprogrammed the
        // other bud (e.g. "Voice assistant" on the original Buds). Refuse to
        // send instead.
        val byteL = touchMap.toByte(if (isLeft) option else _uiState.value.touchpadOptionL ?: TouchOption.NoiseControl) ?: return
        val byteR = touchMap.toByte(if (!isLeft) option else _uiState.value.touchpadOptionR ?: TouchOption.Volume) ?: return

        if (!send(SppMessage(MsgId.SET_TOUCHPAD_OPTION, payload = byteArrayOf(byteL.toByte(), byteR.toByte()), model = _uiState.value.model))) return
        
        _uiState.value = if (isLeft) {
            _uiState.value.copy(touchpadOptionL = option)
        } else {
            _uiState.value.copy(touchpadOptionR = option)
        }
        
        targetAddress()?.let { 
            PreferencesStore.setDeviceCache(it, if (isLeft) "touchL" else "touchR", option.name)
        }
    }

    /**
     * Stores (or clears) the custom action bound to one bud's touch-and-hold and
     * makes sure the corresponding earbud slot is programmed to the "other"
     * option, which makes the firmware report long-presses via message 147.
     */
    fun setCustomAction(isLeft: Boolean, action: CustomAction?) {
        _uiState.value = if (isLeft) {
            _uiState.value.copy(customActionL = action)
        } else {
            _uiState.value.copy(customActionR = action)
        }
        targetAddress()?.let { CustomActionStore.save(it, isLeft, action) }

        if (action != null) {
            val slot = if (isLeft) TouchOption.OtherL else TouchOption.OtherR
            val selected = if (isLeft) _uiState.value.touchpadOptionL else _uiState.value.touchpadOptionR
            if (selected != slot) setTouchOption(isLeft, slot)
        }
    }

    fun setNoiseControlCycle(isLeft: Boolean, mode: NoiseControlCycleMode) {
        val encoder = com.galaxybuds.client.protocol.encoders.TouchAndHoldNoiseControls()
        encoder.targetModel = _uiState.value.model
        
        // Determine current cycle modes for both sides
        fun getCycleMode(anc: Boolean, amb: Boolean, off: Boolean): NoiseControlCycleMode {
            return when {
                anc && off && !amb -> NoiseControlCycleMode.AncOff
                amb && off && !anc -> NoiseControlCycleMode.AmbOff
                anc && amb && !off -> NoiseControlCycleMode.AncAmb
                else -> NoiseControlCycleMode.AncAmb // Default
            }
        }
        
        val currentL = getCycleMode(
            _uiState.value.noiseControlTouchLeftAnc, 
            _uiState.value.noiseControlTouchLeftAmbient, 
            _uiState.value.noiseControlTouchLeftOff
        )
        val currentR = getCycleMode(
            _uiState.value.noiseControlTouchAnc, 
            _uiState.value.noiseControlTouchAmbient, 
            _uiState.value.noiseControlTouchOff
        )
        
        encoder.cycleMode = if (isLeft) mode else currentL
        encoder.cycleModeRight = if (!isLeft) mode else currentR
        
        if (!send(encoder.encode())) return

        // Optimistically update UI booleans based on the selected enum
        fun updateBooleans(m: NoiseControlCycleMode, isL: Boolean) {
            val anc = m == NoiseControlCycleMode.AncAmb || m == NoiseControlCycleMode.AncOff
            val amb = m == NoiseControlCycleMode.AncAmb || m == NoiseControlCycleMode.AmbOff
            val off = m == NoiseControlCycleMode.AncOff || m == NoiseControlCycleMode.AmbOff
            
            _uiState.value = if (isL) {
                _uiState.value.copy(
                    noiseControlTouchLeftAnc = anc,
                    noiseControlTouchLeftAmbient = amb,
                    noiseControlTouchLeftOff = off
                )
            } else {
                _uiState.value.copy(
                    noiseControlTouchAnc = anc,
                    noiseControlTouchAmbient = amb,
                    noiseControlTouchOff = off
                )
            }
        }
        
        updateBooleans(mode, isLeft)
    }

    fun setSearching(active: Boolean) {
        val spec = com.galaxybuds.client.device.DeviceSpecHelper.findByModel(_uiState.value.model)
        val msgId = if (active) {
            if (spec?.supports(Features.FmgRingWhileWearing) == true)
                MsgId.FIND_MY_EARBUDS_ON_WEARING_START
            else
                MsgId.FIND_MY_EARBUDS_START
        } else {
            MsgId.FIND_MY_EARBUDS_STOP
        }
        val sent = send(SppMessage(msgId, model = _uiState.value.model))
        // Always allow clearing local searching state so the user cannot get
        // stranded after a disconnect.
        if (sent || !active) {
            _uiState.value = _uiState.value.copy(isSearching = active)
        }
    }

    fun setMuted(left: Boolean, right: Boolean) {
        val encoder = FmgMuteEarbudEncoder()
        encoder.targetModel = _uiState.value.model
        encoder.isLeftMuted = left
        encoder.isRightMuted = right
        if (!send(encoder.encode())) return
        _uiState.value = _uiState.value.copy(isLeftMuted = left, isRightMuted = right)
    }

    fun setFitTestActive(active: Boolean) {
        val sent = send(SppMessage(MsgId.CHECK_THE_FIT_OF_EARBUDS, payload = byteArrayOf(if (active) 1 else 0), model = _uiState.value.model))
        if (active && sent) {
            _uiState.value = _uiState.value.copy(fitTestLeft = null, fitTestRight = null, fitTestActive = true)
        } else if (!active) {
            _uiState.value = _uiState.value.copy(fitTestActive = false)
        }
    }

    fun refreshAboutData() {
        val model = _uiState.value.model
        sendManagerInfo(model)
        send(SppMessage(MsgId.DEBUG_GET_ALL_DATA, model = model))
        send(SppMessage(MsgId.DEBUG_SERIAL_NUMBER, model = model))
    }
}
