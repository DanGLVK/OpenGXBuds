package com.galaxybuds.client.service

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.bluetooth.BluetoothA2dp
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothHeadset
import android.bluetooth.BluetoothProfile
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.galaxybuds.client.MainActivity
import com.galaxybuds.client.R
import com.galaxybuds.client.bt.BluetoothManager
import com.galaxybuds.client.bt.SmepRenameSession
import com.galaxybuds.client.core.Models
import com.galaxybuds.client.core.Uuids
import com.galaxybuds.client.device.DeviceSpecHelper
import com.galaxybuds.client.state.PreferencesStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Foreground service that keeps the app process and the SPP earbuds connection
 * alive while the UI is closed, so touch-and-hold custom actions keep working
 * (long-press reporting requires an open socket).
 *
 * The connection logic itself stays in [BluetoothManager]; the service only
 * starts it and, while disconnected, retries periodically until the earbuds are
 * reachable. Permissions `FOREGROUND_SERVICE(_CONNECTED_DEVICE)` are declared in
 * the manifest.
 */
class BudsConnectionService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private var eventsJob: Job? = null
    private var monitorJob: Job? = null

    private var a2dpProxy: BluetoothA2dp? = null
    private var headsetProxy: BluetoothHeadset? = null

    /**
     * The earbuds are "owned" by this phone only while an audio profile (A2DP
     * or headset) is connected to it. If they are paired or playing on another
     * host (a PC, for example), opening RFCOMM from here would be the very
     * thing that pulls them away from that host.
     */
    private val profileListener = object : BluetoothProfile.ServiceListener {
        override fun onServiceConnected(profile: Int, proxy: BluetoothProfile?) {
            when (profile) {
                BluetoothProfile.A2DP -> a2dpProxy = proxy as? BluetoothA2dp
                BluetoothProfile.HEADSET -> headsetProxy = proxy as? BluetoothHeadset
            }
            maybeConnect()
        }

        override fun onServiceDisconnected(profile: Int) {
            when (profile) {
                BluetoothProfile.A2DP -> a2dpProxy = null
                BluetoothProfile.HEADSET -> headsetProxy = null
            }
        }
    }

    private val profileReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val device = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
            } ?: return
            if (!device.address.equals(PreferencesStore.deviceAddress, ignoreCase = true)) return

            val state = intent.getIntExtra(
                BluetoothProfile.EXTRA_STATE,
                BluetoothProfile.STATE_DISCONNECTED
            )
            if (state == BluetoothProfile.STATE_CONNECTED) maybeConnect()
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createChannel()
        val filter = IntentFilter().apply {
            addAction(BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED)
            addAction(BluetoothHeadset.ACTION_CONNECTION_STATE_CHANGED)
        }
        ContextCompat.registerReceiver(
            this,
            profileReceiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        requestProfileProxies()
    }

    @SuppressLint("MissingPermission")
    private fun requestProfileProxies() {
        if (!hasConnectPermission()) return
        val adapter = (getSystemService(BLUETOOTH_SERVICE) as android.bluetooth.BluetoothManager).adapter
            ?: return
        adapter.getProfileProxy(this, profileListener, BluetoothProfile.A2DP)
        adapter.getProfileProxy(this, profileListener, BluetoothProfile.HEADSET)
    }

    private fun hasConnectPermission(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            checkSelfPermission(android.Manifest.permission.BLUETOOTH_CONNECT) ==
            PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission")
    private fun isConnectedToThisPhone(address: String): Boolean {
        if (!hasConnectPermission()) return false
        val a2dp = a2dpProxy?.connectedDevices?.any { it.address.equals(address, ignoreCase = true) } == true
        val headset = headsetProxy?.connectedDevices?.any { it.address.equals(address, ignoreCase = true) } == true
        return a2dp || headset
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Must be called within ~5 s of startForegroundService().
        startForegroundCompat(waiting = !BluetoothManager.isConnected)

        // onCreate + onStartCommand can fire from several starters (app start,
        // BOOT_COMPLETED, START_STICKY restart, the settings toggle); each one
        // used to add another collector and another reconnect loop.
        if (eventsJob?.isActive != true) {
            // Mirror connection events into the notification text.
            eventsJob = scope.launch {
                BluetoothManager.events.collect { event ->
                    when (event) {
                        is BluetoothManager.Event.Connected ->
                            updateNotification(waiting = false)
                        is BluetoothManager.Event.Connecting -> {}
                        else -> updateNotification(waiting = true)
                    }
                }
            }
        }

        if (monitorJob?.isActive != true) {
            monitorJob = scope.launch { monitorLoop() }
        }
        return START_STICKY
    }

    /**
     * Retries while disconnected, backing off after each failed attempt.
     *
     * Only retries while the earbuds are connected to this phone's audio
     * profile. Without that guard the periodic RFCOMM attempt (backing off to
     * every five minutes) pulled the earbuds away from whichever other host
     * was using them, such as a PC. When the phone does connect, the profile
     * receiver retries immediately instead of waiting for the next tick.
     */
    private suspend fun monitorLoop() {
        var backoff = FIRST_RETRY_MS
        while (scope.isActive) {
            maybeConnect()
            delay(backoff)
            backoff = if (BluetoothManager.isConnected) FIRST_RETRY_MS
            else (backoff * 2).coerceAtMost(MAX_RETRY_MS)
        }
    }

    private fun maybeConnect() {
        if (BluetoothManager.isConnected || SmepRenameSession.isActive) return

        val address = PreferencesStore.deviceAddress
        val modelName = PreferencesStore.deviceModel
        if (address == null || modelName == null) {
            stopSelf() // no configured device — nothing to keep connected
            return
        }

        if (!hasConnectPermission()) {
            return // permission is typically granted after opening the app again
        }

        // Passive connection rule: never open RFCOMM while the earbuds are
        // connected to another host. Wait until this phone owns an audio link.
        if (!isConnectedToThisPhone(address)) return

        val model = Models.entries.firstOrNull { it.name == modelName } ?: return
        BluetoothManager.connect(
            address,
            DeviceSpecHelper.findByModel(model)?.serviceUuid ?: Uuids.SPP_STANDARD,
            model
        )
    }

    private fun startForegroundCompat(waiting: Boolean) {
        runCatching {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                buildNotification(waiting),
                ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
            )
        }.onFailure { e ->
            android.util.Log.w("BudsConnectionService", "startForeground failed: ${e.message}")
            stopSelf()
        }
    }

    /** Updates the ongoing foreground notification in place. */
    private fun updateNotification(waiting: Boolean) {
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        try {
            nm.notify(NOTIFICATION_ID, buildNotification(waiting))
        } catch (_: Exception) {
        }
    }

    private fun buildNotification(waiting: Boolean): android.app.Notification {
        val openApp = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val title = if (waiting) {
            getString(R.string.app_name)
        } else {
            PreferencesStore.deviceDisplayName
                ?: PreferencesStore.deviceName
                ?: getString(R.string.app_name)
        }
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(applicationInfo.icon)
            .setContentTitle(title)
            .setContentText(
                if (waiting) getString(R.string.waiting_for_buds)
                else getString(R.string.connected_to_buds)
            )
            .setContentIntent(openApp)
            .setOngoing(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .build()
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            (getSystemService(NOTIFICATION_SERVICE) as NotificationManager).createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    getString(R.string.service_channel_name),
                    NotificationManager.IMPORTANCE_LOW
                )
            )
        }
    }

    @SuppressLint("MissingPermission")
    override fun onDestroy() {
        scope.cancel()
        try {
            unregisterReceiver(profileReceiver)
        } catch (_: IllegalArgumentException) {
        }
        if (hasConnectPermission()) {
            val adapter = (getSystemService(BLUETOOTH_SERVICE) as android.bluetooth.BluetoothManager).adapter
            a2dpProxy?.let { adapter?.closeProfileProxy(BluetoothProfile.A2DP, it) }
            headsetProxy?.let { adapter?.closeProfileProxy(BluetoothProfile.HEADSET, it) }
        }
        a2dpProxy = null
        headsetProxy = null
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL_ID = "buds_connection"
        private const val NOTIFICATION_ID = 1001

        private const val FIRST_RETRY_MS = 30_000L
        private const val MAX_RETRY_MS = 300_000L

        fun start(context: Context) {
            runCatching {
                ContextCompat.startForegroundService(
                    context,
                    Intent(context, BudsConnectionService::class.java)
                )
            }.onFailure { e ->
                android.util.Log.w("BudsConnectionService", "startForegroundService failed: ${e.message}")
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, BudsConnectionService::class.java))
        }
    }
}
