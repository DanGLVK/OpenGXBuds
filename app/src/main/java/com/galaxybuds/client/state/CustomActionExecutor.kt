package com.galaxybuds.client.state

import android.Manifest
import android.app.ActivityManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.galaxybuds.client.R
import com.galaxybuds.client.bt.BluetoothManager
import com.galaxybuds.client.core.Models
import com.galaxybuds.client.core.MsgId
import com.galaxybuds.client.core.NoiseControlMode
import com.galaxybuds.client.core.SppMessage
import com.galaxybuds.client.core.TouchOption
import com.galaxybuds.client.model.CustomAction
import com.galaxybuds.client.model.CustomActionStore
import com.galaxybuds.client.model.CustomEventKind
import com.galaxybuds.client.model.label
import com.galaxybuds.client.notify.NotificationListener
import com.galaxybuds.client.protocol.EqualizerModeCodec
import com.galaxybuds.client.protocol.SppMessageReceiver
import com.galaxybuds.client.protocol.encoders.LockTouchpadEncoder
import com.galaxybuds.client.protocol.encoders.SetEqualizerEncoder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Runs the action bound to an earbud's touch-and-hold gesture.
 *
 * The firmware reports the performed long-press as an unsolicited
 * `SET_TOUCHPAD_OTHER_OPTION` (MsgId 147) message carrying the wire value of the
 * "other" slot (5 = left, 6 = right); `SetOtherOptionDecoder` maps it back to
 * [TouchOption.OtherL]/[TouchOption.OtherR] and this class looks up the stored
 * [CustomAction] for that side and executes it. This is the Android port of the
 * desktop client's `App.HandleOtherTouchOption` (App.axaml.cs).
 *
 * Registered once from [com.galaxybuds.client.GalaxyBudsClientApp.onCreate] so it
 * keeps working while a background service keeps the process and connection alive.
 */
object CustomActionExecutor {
    private const val TAG = "CustomActionExecutor"
    private const val FALLBACK_CHANNEL_ID = "custom_action_fallback"
    private const val FALLBACK_NOTIFICATION_ID = 1002

    // --- device state mirrored from incoming status messages (device-side actions) ---
    @Volatile private var noiseMode: NoiseControlMode = NoiseControlMode.Off
    @Volatile private var eqEnabled: Boolean = false
    @Volatile private var eqMode: Int = 0
    @Volatile private var touchpadLocked: Boolean = false
    @Volatile private var sideSingleTap = true
    @Volatile private var sideDoubleTap = true
    @Volatile private var sideTripleTap = true
    @Volatile private var sideTouchHold = true
    @Volatile private var sideDoubleTapForCall = true
    @Volatile private var sideTouchHoldForCall = true
    @Volatile private var searchingEarbuds: Boolean = false

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Volatile
    private var started = false

    /** Call once (Application.onCreate). */
    fun start() {
        if (started) return
        started = true
        scope.launch {
            BluetoothManager.connectionState.collect { connected ->
                if (!connected) searchingEarbuds = false
            }
        }
        SppMessageReceiver.addExtendedStatusUpdateListener { e ->
            noiseMode = e.noiseControlMode
            eqEnabled = e.equalizerEnabled
            eqMode = e.equalizerMode
            touchpadLocked = e.touchpadLock
            sideSingleTap = e.singleTapOn
            sideDoubleTap = e.doubleTapOn
            sideTripleTap = e.tripleTapOn
            sideTouchHold = e.touchHoldOn
            sideDoubleTapForCall = e.doubleTapForCallOn
            sideTouchHoldForCall = e.touchHoldOnForCallOn
        }
        SppMessageReceiver.addNoiseControlUpdateListener { noiseMode = it.mode }
        SppMessageReceiver.addFindMyGearStoppedListener { searchingEarbuds = false }
        SppMessageReceiver.addOtherOptionListener { option ->
            onOtherOption(option)
        }
    }

    private fun onOtherOption(option: TouchOption?) {
        if (option != TouchOption.OtherL && option != TouchOption.OtherR) return
        val address = PreferencesStore.deviceAddress ?: return
        val action = CustomActionStore.load(address, option == TouchOption.OtherL) ?: return
        try {
            execute(action)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to execute custom action", e)
        }
    }

    fun execute(action: CustomAction) {
        when (action) {
            is CustomAction.LaunchApp -> launchApp(action.packageName)
            is CustomAction.LaunchShortcut -> launchShortcut(action)
            is CustomAction.DeviceEvent -> runDeviceEvent(action.event)
        }
    }

    // ---------------- app + shortcut launching ----------------

    private val context: Context get() = com.galaxybuds.client.GalaxyBudsClientApp.appContext

    private fun launchApp(packageName: String) {
        val intent = context.packageManager.getLaunchIntentForPackage(packageName) ?: return
        val label = CustomAction.LaunchApp(packageName).label(context) ?: packageName
        startOrNotify(intent, label)
    }

    private fun launchShortcut(action: CustomAction.LaunchShortcut) {
        val intent = runCatching { Intent.parseUri(action.intentUri, Intent.URI_INTENT_SCHEME) }.getOrNull()
        // Stored entries can go stale: the app was uninstalled, the shortcut was
        // removed, or — common for static shortcuts — its target activity is not
        // exported, which the package manager does not report to other apps until
        // the start is attempted. Launching the app itself still does something.
        val resolvable = intent != null &&
            runCatching { context.packageManager.resolveActivity(intent, 0) }.getOrNull() != null
        if (intent != null && resolvable) {
            startOrNotify(intent, action.label(context) ?: action.packageName)
            return
        }
        Log.w(TAG, "Shortcut not launchable, opening ${action.packageName} instead")
        launchApp(action.packageName)
    }

    /**
     * Starts the activity if the app is foreground or holds the "display over
     * other apps" permission (both allow background activity starts); otherwise
     * posts a heads-up notification so the user can launch it with one tap —
     * a plain app on Android 10+ may not start activities from the background.
     */
    private fun startOrNotify(intent: Intent, title: String) {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (canStartActivitiesNow()) {
            try {
                context.startActivity(intent)
                return
            } catch (e: Exception) {
                Log.w(TAG, "startActivity failed", e)
            }
        }
        postFallbackNotification(title, intent)
    }

    private fun canStartActivitiesNow(): Boolean {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val myPid = android.os.Process.myPid()
        val foreground = am?.runningAppProcesses?.any {
            it.pid == myPid &&
                it.importance <= ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND
        } == true
        return foreground || Settings.canDrawOverlays(context)
    }

    private fun postFallbackNotification(title: String, intent: Intent) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            nm.createNotificationChannel(
                NotificationChannel(
                    FALLBACK_CHANNEL_ID,
                    context.getString(R.string.custom_action),
                    NotificationManager.IMPORTANCE_HIGH
                )
            )
        }
        val pending = PendingIntent.getActivity(
            context,
            title.hashCode(),
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val notification = NotificationCompat.Builder(context, FALLBACK_CHANNEL_ID)
            .setSmallIcon(context.applicationInfo.icon)
            .setContentTitle(context.getString(R.string.custom_action))
            .setContentText(title)
            .setContentIntent(pending)
            .setAutoCancel(true)
            .build()
        try {
            nm.notify(FALLBACK_NOTIFICATION_ID, notification)
        } catch (e: Exception) {
            Log.w(TAG, "Cannot post notification", e)
        }
    }

    // ---------------- device-side events ----------------

    private val deviceModel: Models?
        get() = PreferencesStore.deviceModel?.let { name ->
            Models.entries.firstOrNull { it.name == name }
        }

    private fun send(message: SppMessage): Boolean {
        if (BluetoothManager.isConnected) {
            return BluetoothManager.send(message.encode())
        }
        return false
    }

    private fun runDeviceEvent(event: CustomEventKind) {
        // Device commands need to know which model speaks on the socket.
        val model = deviceModel ?: return

        when (event) {
            CustomEventKind.CycleNoiseControls -> {
                val next = when (noiseMode) {
                    NoiseControlMode.Off -> NoiseControlMode.NoiseReduction
                    NoiseControlMode.NoiseReduction -> NoiseControlMode.AmbientSound
                    else -> NoiseControlMode.Off
                }
                send(SppMessage(MsgId.NOISE_CONTROLS, payload = byteArrayOf(next.v.toByte()), model = model))
            }
            CustomEventKind.NoiseAncToggle -> {
                val next = if (noiseMode == NoiseControlMode.NoiseReduction) NoiseControlMode.Off
                else NoiseControlMode.NoiseReduction
                send(SppMessage(MsgId.NOISE_CONTROLS, payload = byteArrayOf(next.v.toByte()), model = model))
            }
            CustomEventKind.NoiseAmbientToggle -> {
                val next = if (noiseMode == NoiseControlMode.AmbientSound) NoiseControlMode.Off
                else NoiseControlMode.AmbientSound
                send(SppMessage(MsgId.NOISE_CONTROLS, payload = byteArrayOf(next.v.toByte()), model = model))
            }
            CustomEventKind.EqualizerToggle -> {
                val targetMode = if (eqEnabled) {
                    EqualizerModeCodec.OFF
                } else {
                    if (eqMode == EqualizerModeCodec.OFF) EqualizerModeCodec.DEFAULT_ON_MODE else eqMode
                }
                val args = EqualizerModeCodec.encode(targetMode)
                val encoder = SetEqualizerEncoder()
                encoder.targetModel = model
                encoder.isEnabled = args.enabled
                encoder.preset = args.preset
                send(encoder.encode())
            }
            CustomEventKind.EqualizerNextPreset -> {
                val args = EqualizerModeCodec.encode(EqualizerModeCodec.nextMode(eqMode))
                val encoder = SetEqualizerEncoder()
                encoder.targetModel = model
                encoder.isEnabled = args.enabled
                encoder.preset = args.preset
                send(encoder.encode())
            }
            CustomEventKind.LockTouchpadToggle -> {
                val encoder = LockTouchpadEncoder()
                encoder.targetModel = model
                val lock = !touchpadLocked
                encoder.lockAll = lock
                // Individual gestures are set to the last known (or desired) state.
                encoder.tapOn = if (lock) false else sideSingleTap
                encoder.doubleTapOn = if (lock) false else sideDoubleTap
                encoder.tripleTapOn = if (lock) false else sideTripleTap
                encoder.holdTapOn = if (lock) false else sideTouchHold
                encoder.doubleTapCallOn = if (lock) false else sideDoubleTapForCall
                encoder.holdTapCallOn = if (lock) false else sideTouchHoldForCall
                send(encoder.encode())
            }
            CustomEventKind.FindMyEarbudsToggle -> {
                val id = if (searchingEarbuds) MsgId.FIND_MY_EARBUDS_STOP else MsgId.FIND_MY_EARBUDS_START
                if (send(SppMessage(id, model = model))) {
                    // Only flip when the command was actually queued; the
                    // audible/ring command silently no-ops while disconnected,
                    // which desynced the next toggle (STOP sent while off).
                    searchingEarbuds = !searchingEarbuds
                }
            }
            CustomEventKind.PlayPauseMedia -> toggleMediaPlayback()
        }
    }

    /**
     * Phone-side media control. Requires the notification listener binding
     * (MediaSessionManager is restricted to notification listeners); silently
     * logs when not granted.
     */
    private fun toggleMediaPlayback() {
        try {
            val msm = context.getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager
                ?: return
            val controllers = msm.getActiveSessions(ComponentName(context, NotificationListener::class.java))
            val controller = controllers.firstOrNull() ?: return
            val playing = controller.playbackState?.state == PlaybackState.STATE_PLAYING
            val transport = controller.transportControls ?: return
            if (playing) transport.pause() else transport.play()
        } catch (e: Exception) {
            Log.w(TAG, "Cannot control media playback (notification listener too?): ${e.message}")
        }
    }
}
