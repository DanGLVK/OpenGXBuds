package com.galaxybuds.client

import android.app.Activity
import android.content.pm.ActivityInfo
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.core.view.WindowCompat
import androidx.activity.viewModels
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.galaxybuds.client.service.BudsConnectionService
import com.galaxybuds.client.state.PreferencesStore
import com.galaxybuds.client.state.DeviceViewModel
import com.galaxybuds.client.ui.MainScreen

class MainActivity : ComponentActivity() {

    private val deviceViewModel: DeviceViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        WindowCompat.enableEdgeToEdge(window)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }

        // The application class can only start the connection service when the
        // process is genuinely foregrounded (Android 12+ forbids background FGS
        // starts). Opening the app is a safe moment to (re)start it, and doing
        // it here revives a service that may have been killed or skipped while
        // the process was recreated in the background.
        if (PreferencesStore.runInBackground &&
            PreferencesStore.deviceAddress != null &&
            PreferencesStore.deviceModel != null
        ) {
            BudsConnectionService.start(this)
        }

        setContent {
            val context = LocalContext.current
            val activity = context as? Activity

            // The 12 s status poll is only useful while the UI is visible; in the
            // background it merely woke the earbuds (and the CPU) for nothing.
            val lifecycleOwner = LocalLifecycleOwner.current
            DisposableEffect(lifecycleOwner) {
                val observer = LifecycleEventObserver { _, event ->
                    when (event) {
                        Lifecycle.Event.ON_START -> deviceViewModel.setUiVisible(true)
                        Lifecycle.Event.ON_STOP -> deviceViewModel.setUiVisible(false)
                        else -> Unit
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
            }

            // Observed from a StateFlow rather than via snapshotFlow over
            // SharedPreferences: a snapshotFlow over a non-snapshot property has
            // nothing to invalidate, so it emitted once and never again and the
            // forced-landscape toggle had no effect at runtime.
            val forceAdaptive by deviceViewModel.forceAdaptive.collectAsStateWithLifecycle()

            // requestedOrientation is a side effect, so it runs here rather than
            // in the composition body.
            LaunchedEffect(activity, forceAdaptive) {
                activity?.requestedOrientation = if (forceAdaptive) {
                    ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
                } else {
                    ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                }
            }

            // MainScreen owns the MaterialTheme (it carries the live AMOLED flag).
            MainScreen()
        }
    }
}