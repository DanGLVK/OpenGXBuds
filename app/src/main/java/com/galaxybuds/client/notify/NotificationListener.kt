package com.galaxybuds.client.notify

import android.app.Notification
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.display.DisplayManager
import android.os.SystemClock
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import android.view.Display
import com.galaxybuds.client.R
import com.galaxybuds.client.bt.BluetoothManager
import com.galaxybuds.client.log.AppLog
import com.galaxybuds.client.state.PreferencesStore
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class NotificationListener : NotificationListenerService() {

    /**
     * A failed announcement must never crash the listener: if the service dies
     * the user stops hearing anything until Android rebinds it. Both the coroutine
     * body and the callback below are guarded, and the failure lands in the
     * in-app log.
     */
    private val scope = CoroutineScope(
        SupervisorJob() + Dispatchers.IO + CoroutineExceptionHandler { _, e ->
            Log.e(TAG, "Announcement failed", e)
            AppLog.error("Listener", "announcement failed", e)
        }
    )

    /**
     * Language detection is asynchronous. Holding this mutex across detection
     * and enqueueing keeps announcements in arrival order even when a second
     * notification lands while the first one is still being identified.
     */
    private val announceOrder = Mutex()

    private lateinit var speaker: NotificationSpeaker
    private lateinit var detector: NotificationLanguageDetector

    /** Guards against apps that repost the same notification several times. */
    private val lastSpoken =
        object : LinkedHashMap<String, Pair<String, Long>>(8, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Pair<String, Long>>) =
                size > MAX_TRACKED_NOTIFICATIONS
        }

    override fun onCreate() {
        super.onCreate()
        // Idempotent: the Application installs it first, but the service must
        // not depend on that having happened (direct boot, test runners).
        AppLog.install(this)
        PreferencesStore.init(this)
        speaker = NotificationSpeaker(this)
        // The read-aloud path runs in a system service, where failures are
        // otherwise invisible without logcat. Everything lands in the in-app
        // log (About OpenGXBuds > Logs), not in toasts.
        speaker.onDiagnostic = { message -> AppLog.info("TTS", message) }
        speaker.onError = { message -> AppLog.error("TTS", message) }
        detector = NotificationLanguageDetector()
        detector.onDiagnostic = { message -> AppLog.info("Detect", message) }
        detector.onError = { message -> AppLog.error("Detect", message) }
        AppLog.info("Listener", "service created")
        // Page the model in now so the first notification is not the one that
        // pays for loading it (and times out doing so).
        scope.launch { detector.warmUp() }
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        Log.i(TAG, "Notification listener connected")
        // Proves the service is alive; a test that shows "posted" but never
        // "received" means the system is not delivering to this service.
        AppLog.info("Listener", "connected")
    }

    override fun onListenerDisconnected() {
        Log.w(TAG, "Notification listener disconnected")
        AppLog.warn("Listener", "disconnected")
        super.onListenerDisconnected()
    }

    private fun isScreenOn(): Boolean {
        val dm = getSystemService(Context.DISPLAY_SERVICE) as DisplayManager
        for (display in dm.displays) {
            if (display.state != Display.STATE_OFF) {
                return true
            }
        }
        return false
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        try {
            handlePosted(sbn)
        } catch (e: Exception) {
            // Anything unexpected here (an NPE on a malformed notification, a
            // dead binder) must be recorded and survived, not thrown at the
            // framework where it kills the service.
            Log.e(TAG, "onNotificationPosted failed", e)
            AppLog.error("Listener", "onNotificationPosted failed", e)
        }
    }

    private fun handlePosted(sbn: StatusBarNotification) {
        // The settings screen posts a tagged notification to exercise this
        // exact pipeline. It must bypass the filters that exist to ignore real
        // noise: app's own package, screen state, policies and the Bluetooth
        // gate (so it can also be tested on the phone speaker).
        val isTest = sbn.packageName == packageName && sbn.tag == NotificationTest.TAG
        if (isTest) AppLog.info("Test", "notification received")

        if (!isTest) {
            if (!BluetoothManager.isConnected) return
            if (!PreferencesStore.isNotificationListenerEnabled) return

            // Never read our own foreground-service notification.
            if (sbn.packageName == packageName) return

            // A group summary repeats the content of the child notifications.
            if (sbn.notification.flags and Notification.FLAG_GROUP_SUMMARY != 0) return

            // Media notifications are playback controls, not messages: players
            // repost them on every track/state change, and reading song titles
            // over the earbuds is pure noise.
            if (isMediaNotification(sbn.notification)) return

            // Check "Read while using phone" policy
            if (isScreenOn() && !PreferencesStore.readWhileUsingPhone) {
                return
            }
        }

        val policy = if (isTest) {
            2 // always read the full text the user typed
        } else {
            PreferencesStore.getNotificationPolicy(sbn.packageName, defaultMode = 0)
        }
        if (policy == 0) return

        val appName = appLabel(sbn.packageName) ?: run {
            if (isTest) AppLog.warn("Test", "could not resolve app label")
            return
        }
        val extras = sbn.notification.extras
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val body = NotificationText.body(extras).orEmpty()

        // Some apps put the whole message in the title and leave the text empty.
        val content = body.ifBlank { title }
        if (content.isBlank()) {
            if (isTest) AppLog.warn("Test", "no text in notification")
            return
        }

        // Test posts must not teach the cache a language from a synthetic
        // message, otherwise a short real reply could inherit it.
        val conversationKey = if (isTest) {
            null
        } else {
            NotificationText.conversationKey(extras, title)?.let { "${sbn.packageName}\u0000$it" }
        }
        val override = PreferencesStore.getNotificationLanguageOverride(sbn.packageName)
        val detectLanguage = PreferencesStore.detectNotificationLanguage
        val needsDetection = isTest || policy == 2

        // Every announcement, including summaries, goes through the same
        // ordered queue. Otherwise a fast summary from one app could overtake a
        // full notification from another while its language is being detected.
        scope.launch {
            announceOrder.withLock {
                // Cheap duplicate check first: identification is fast, but there
                // is no point running it for a notification we will not read.
                if (!isTest && isDuplicate(sbn.key, content)) return@withLock

                val languageTag = if (needsDetection) {
                    when {
                        // A test reads exactly what was typed, in its own voice.
                        // Accept short phrases too: users test with "Olá".
                        isTest -> detector.resolve(
                            content,
                            conversationKey = null,
                            overrideTag = override,
                            minimumChars = TEST_MIN_CHARS,
                            // The test is the diagnostic: log the SDK's ranked
                            // candidates, not just the winning tag.
                            diagnose = true,
                        )
                        detectLanguage -> detector.resolve(content, conversationKey, override)
                        else -> override
                    }
                } else {
                    null
                }

                val segments = when {
                    isTest -> {
                        AppLog.info(
                            "Test",
                            "lang=${languageTag ?: "default"}, ${content.length} chars",
                        )
                        listOf(SpeechSegment(content, languageTag, debug = true))
                    }
                    policy == 1 -> listOf(announcement(appName, title))
                    else -> listOf(
                        announcement(appName, title),
                        // Prompt stays in the UI locale, message in its own.
                        SpeechSegment(if (body.isBlank()) title else body, languageTag),
                    )
                }

                if (!isTest) markSpoken(sbn.key, content)
                speaker.speak(segments)
            }
        }
    }

    /**
     * True for playback notifications: transport category, a live media session
     * token, or the MediaStyle template. Checked by content rather than by
     * package, so it also catches players that do not use MediaStyle.
     */
    private fun isMediaNotification(notification: Notification): Boolean {
        if (notification.category == Notification.CATEGORY_TRANSPORT) return true
        val extras = notification.extras
        if (extras.containsKey(Notification.EXTRA_MEDIA_SESSION)) return true
        return extras.getCharSequence(Notification.EXTRA_TEMPLATE)
            ?.toString()
            ?.endsWith("MediaStyle") == true
    }

    /**
     * "WhatsApp, from Ana" in the device locale. Kept separate from the message
     * so the prompt is never read with the sender's language/accent.
     */
    private fun announcement(appName: String, title: String): SpeechSegment {
        val prompt = if (title.isBlank()) {
            getString(R.string.notification_summary, appName)
        } else {
            getString(R.string.notification_from, appName, title)
        }
        return SpeechSegment(prompt, null)
    }

    private fun isDuplicate(key: String, content: String): Boolean {
        val now = SystemClock.elapsedRealtime()
        synchronized(lastSpoken) {
            val previous = lastSpoken[key]
            return previous != null &&
                previous.first == content &&
                now - previous.second < DUPLICATE_WINDOW_MS
        }
    }

    private fun markSpoken(key: String, content: String) {
        synchronized(lastSpoken) {
            lastSpoken[key] = content to SystemClock.elapsedRealtime()
        }
    }

    private fun appLabel(packageName: String): String? = try {
        val info = packageManager.getApplicationInfo(packageName, 0)
        packageManager.getApplicationLabel(info).toString()
    } catch (e: PackageManager.NameNotFoundException) {
        Log.w(TAG, "No label for $packageName", e)
        null
    }

    override fun onDestroy() {
        // Stop accepting new announcements before tearing the engine down.
        scope.cancel()
        detector.close()
        speaker.shutdown()
        super.onDestroy()
    }

    private companion object {
        const val TAG = "GbNotificationListener"
        const val MAX_TRACKED_NOTIFICATIONS = 8
        const val DUPLICATE_WINDOW_MS = 3_000L
        const val TEST_MIN_CHARS = 3
    }
}
