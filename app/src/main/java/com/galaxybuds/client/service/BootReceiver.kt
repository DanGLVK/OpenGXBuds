package com.galaxybuds.client.service

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat
import com.galaxybuds.client.state.PreferencesStore

/** Restarts the connection service after a reboot (if the user enabled it). */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        if (!PreferencesStore.runInBackground) return
        if (PreferencesStore.deviceAddress == null || PreferencesStore.deviceModel == null) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.BLUETOOTH_CONNECT
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            Log.w("BootReceiver", "Skipping BudsConnectionService start: missing BLUETOOTH_CONNECT")
            return
        }
        runCatching {
            ContextCompat.startForegroundService(
                context,
                Intent(context, BudsConnectionService::class.java)
            )
        }.onFailure { e ->
            Log.w("BootReceiver", "Could not start BudsConnectionService on boot: ${e.message}")
        }
    }
}
