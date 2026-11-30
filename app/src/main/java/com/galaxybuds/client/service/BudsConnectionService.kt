package com.galaxybuds.client.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.galaxybuds.client.MainActivity
import com.galaxybuds.client.R
import com.galaxybuds.client.bt.BluetoothManager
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

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createChannel()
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
     * A fixed 30 s interval paged the earbuds even while they sat asleep in
     * their case: every round woke them, woke the phone's radio, and could
     * collide with the phone's own auto-connect. Each failed round doubles the
     * wait up to five minutes, and a successful connection resets it.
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
        if (BluetoothManager.isConnected) return

        val address = PreferencesStore.deviceAddress
        val modelName = PreferencesStore.deviceModel
        if (address == null || modelName == null) {
            stopSelf() // no configured device — nothing to keep connected
            return
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            checkSelfPermission(android.Manifest.permission.BLUETOOTH_CONNECT) !=
            android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            return // permission is typically granted after opening the app again
        }

        val model = Models.entries.firstOrNull { it.name == modelName } ?: return
        BluetoothManager.connect(
            address,
            DeviceSpecHelper.findByModel(model)?.serviceUuid ?: Uuids.SPP_STANDARD,
            model
        )
    }

    private fun startForegroundCompat(waiting: Boolean) {
        ServiceCompat.startForeground(
            this,
            NOTIFICATION_ID,
            buildNotification(waiting),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
        )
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

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL_ID = "buds_connection"
        private const val NOTIFICATION_ID = 1001

        private const val FIRST_RETRY_MS = 30_000L
        private const val MAX_RETRY_MS = 300_000L

        fun start(context: Context) {
            ContextCompat.startForegroundService(
                context,
                Intent(context, BudsConnectionService::class.java)
            )
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, BudsConnectionService::class.java))
        }
    }
}
