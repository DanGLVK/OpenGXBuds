package com.galaxybuds.client.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.galaxybuds.client.state.PreferencesStore

/** Restarts the connection service after a reboot (if the user enabled it). */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        if (!PreferencesStore.runInBackground) return
        if (PreferencesStore.deviceAddress == null || PreferencesStore.deviceModel == null) return
        ContextCompat.startForegroundService(
            context,
            Intent(context, BudsConnectionService::class.java)
        )
    }
}
