package com.galaxybuds.client

import android.app.Application
import android.content.Context
import com.galaxybuds.client.log.AppLog
import com.galaxybuds.client.service.BudsConnectionService
import com.galaxybuds.client.state.CustomActionExecutor
import com.galaxybuds.client.state.PreferencesStore
import com.galaxybuds.client.widget.EarbudsWidgetUpdater

class GalaxyBudsClientApp : Application() {
    override fun onCreate() {
        super.onCreate()
        instance = this

        // The in-app log has to exist before anything worth reporting runs.
        // Debug builds only; a no-op in release.
        AppLog.install(this)
        AppLog.info("App", "Process started")

        PreferencesStore.init(this)

        // Listens for earbud long-press reports (MsgId 147) for the whole process
        // lifetime; keeps working while the background service holds a connection.
        CustomActionExecutor.start()

        // Service-driven connects/disconnects must refresh home-screen widgets
        // even when no DeviceViewModel is alive.
        EarbudsWidgetUpdater.start(this)

        // Restart the connection service after a settings change or process
        // restore. Only when the process is genuinely foregrounded: Android 12+
        // throws ForegroundServiceStartNotAllowedException for background
        // starts, and this onCreate also runs on listener rebinds and other
        // system-triggered process begins — each one used to crash the app.
        // MainActivity starts the service whenever the app is opened instead.
        if (PreferencesStore.runInBackground &&
            PreferencesStore.deviceAddress != null &&
            PreferencesStore.deviceModel != null &&
            isAppInForeground()
        ) {
            BudsConnectionService.start(this)
        }
    }

    private fun isAppInForeground(): Boolean {
        val am = getSystemService(ACTIVITY_SERVICE) as android.app.ActivityManager
        return am.runningAppProcesses?.any {
            it.pid == android.os.Process.myPid() &&
                it.importance <= android.app.ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND
        } == true
    }

    companion object {
        lateinit var instance: GalaxyBudsClientApp
            private set

        val appContext: Context get() = instance.applicationContext
    }
}