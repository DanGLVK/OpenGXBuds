package com.galaxybuds.client.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.util.Log
import com.galaxybuds.client.core.NoiseControlMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Standard mobile AppWidgetProvider for the experimental Remote Compose widget.
 * RemoteViews.DrawInstructions output is attempted first on Android 16+ supported
 * protocol versions; unsupported devices or render failures are isolated to the
 * classic Glance 1.2.0 fallback inside ExperimentalWidgetRenderer.
 */
class EarbudsControlWidgetReceiver : AppWidgetProvider() {
    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        val appContext = context.applicationContext
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                for (widgetId in appWidgetIds) {
                    ExperimentalWidgetRenderer.updateWidget(appContext, appWidgetManager, widgetId)
                }
            } catch (t: Throwable) {
                Log.w(TAG, "Widget update failed", t)
            } finally {
                pendingResult.finish()
            }
        }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: android.os.Bundle,
    ) {
        val appContext = context.applicationContext
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                ExperimentalWidgetRenderer.updateWidget(appContext, appWidgetManager, appWidgetId)
            } catch (t: Throwable) {
                Log.w(TAG, "Widget resize update failed", t)
            } finally {
                pendingResult.finish()
            }
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        val debuggable = (context.applicationInfo.flags and
            android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0
        if (debuggable && intent.action == ACTION_SIMULATE_CONNECTION) {
            val appContext = context.applicationContext
            val connected = intent.getBooleanExtra(EXTRA_SIMULATED_CONNECTED, true)
            appContext.getSharedPreferences("widget_debug", Context.MODE_PRIVATE)
                .edit()
                .putBoolean("simulate_disconnect", !connected)
                .apply()
            val pendingResult = goAsync()
            CoroutineScope(Dispatchers.Default).launch {
                try {
                    ExperimentalWidgetRenderer.updateAll(appContext)
                } finally {
                    pendingResult.finish()
                }
            }
            return
        }
        if (intent.action == ACTION_SET_NOISE_MODE || intent.action == ACTION_CYCLE_NOISE_MODE) {
            val appContext = context.applicationContext
            val pendingResult = goAsync()
            CoroutineScope(Dispatchers.Default).launch {
                try {
                    handleNoiseAction(appContext, intent)
                } catch (t: Throwable) {
                    Log.w(TAG, "Widget noise action failed", t)
                } finally {
                    pendingResult.finish()
                }
            }
            return
        }
        super.onReceive(context, intent)
    }

    private suspend fun handleNoiseAction(appContext: Context, intent: Intent) {
        val mode = if (intent.action == ACTION_CYCLE_NOISE_MODE) {
            when (WidgetSnapshot.read(appContext).noiseMode) {
                NoiseControlMode.Off -> NoiseControlMode.AmbientSound
                NoiseControlMode.AmbientSound -> NoiseControlMode.NoiseReduction
                else -> NoiseControlMode.Off
            }
        } else {
            val ordinal = intent.getIntExtra(EXTRA_NOISE_MODE_ORDINAL, -1)
            NoiseControlMode.entries.getOrNull(ordinal)
        }
        Log.i(
            TAG,
            "Noise action mode=$mode before=${WidgetSnapshot.read(appContext).noiseMode}",
        )
        val manager = AppWidgetManager.getInstance(appContext)
        val requestedId = intent.getIntExtra(EXTRA_WIDGET_ID, -1)
        val ids = if (requestedId >= 0) {
            intArrayOf(requestedId)
        } else {
            manager.getAppWidgetIds(ComponentName(appContext, EarbudsControlWidgetReceiver::class.java))
        }
        if (mode != null) {
            val applied = WidgetActions.setNoiseMode(appContext, mode)
            Log.i(
                TAG,
                "Noise action applied=$applied after=${WidgetSnapshot.read(appContext).noiseMode}",
            )
            if (applied) {
                // The RemoteViews state layout already animates the selected mode
                // locally. Update the seed so later refreshes don't replay the fade,
                // and avoid immediately replacing the document with a reset copy.
                for (widgetId in ids) {
                    ExperimentalWidgetRenderer.updateModeSeed(appContext, widgetId, mode)
                }
                return
            }
        }
        for (widgetId in ids) {
            ExperimentalWidgetRenderer.updateWidget(appContext, manager, widgetId)
        }
    }

    companion object {
        private const val TAG = "EarbudsWidgetProvider"
        const val ACTION_SET_NOISE_MODE = "com.galaxybuds.client.widget.ACTION_SET_NOISE_MODE"
        const val ACTION_CYCLE_NOISE_MODE = "com.galaxybuds.client.widget.ACTION_CYCLE_NOISE_MODE"
        const val EXTRA_WIDGET_ID = "widget_id"
        const val EXTRA_NOISE_MODE_ORDINAL = "noise_mode_ordinal"
        const val ACTION_SIMULATE_CONNECTION = "com.galaxybuds.client.widget.ACTION_SIMULATE_CONNECTION"
        const val EXTRA_SIMULATED_CONNECTED = "simulated_connected"
    }
}
