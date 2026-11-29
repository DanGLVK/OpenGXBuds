package com.galaxybuds.client.notify

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import android.util.Log
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong

/**
 * One queued utterance. [languageTag] null means the device's default locale.
 * [debug] surfaces on-screen diagnostics; only the settings test sets it.
 */
data class SpeechSegment(
    val text: String,
    val languageTag: String?,
    val debug: Boolean = false,
)

/**
 * Serialises TTS playback and binds a voice per utterance.
 *
 * Two rules drive the implementation:
 *
 * 1. **Thread affinity.** [TextToSpeech] is a binder client with no documented
 *    thread-safety guarantees, so the engine is created, configured and driven
 *    from the main looper only. [onInit] is documented to run "immediately,
 *    before the TextToSpeech instance is fully constructed" on failure, so the
 *    init result is always applied on a later main-loop turn.
 *
 * 2. **Local voices only.** Since API 21 the selected [Voice] alone decides
 *    embedded vs network synthesis (`Voice.isNetworkConnectionRequired`).
 *    Letting the engine fall back to its default voice can silently select a
 *    network voice and fail with `ERROR_NETWORK_TIMEOUT` (-7), leaving the
 *    notification unread. A voice that is not installed locally is never used:
 *    the segment falls back to a local voice of the device locale instead.
 */
class NotificationSpeaker(context: Context) : TextToSpeech.OnInitListener {
    private data class Item(
        val id: String,
        val text: String,
        val languageTag: String?,
        val debug: Boolean,
        /** 0 = first attempt; 1 = already retried in the device voice. */
        val attempts: Int = 0,
    )

    private val appContext = context.applicationContext

    /** Optional reporter for routine traces (used by the settings test). */
    @Volatile
    var onDiagnostic: ((String) -> Unit)? = null

    /** Failures, including full stack traces. */
    @Volatile
    var onError: ((String) -> Unit)? = null

    // All of the state below is main-thread confined by construction.
    private val main = Looper.getMainLooper()
    private val handler = Handler(main)
    private val queue = ArrayDeque<Item>()
    private val nextId = AtomicLong()
    private val defaultLocale: Locale = Locale.getDefault()

    private var tts: TextToSpeech? = null
    private var ready = false
    private var active: Item? = null
    private var released = false

    /**
     * Voice actually bound for the active utterance. Logged with any synthesis
     * error so the log says *which* voice failed, and used to skip a pointless
     * "retry in device voice" when that would bind the same language again.
     */
    private var boundLanguage: String? = null
    private var boundVoiceName: String? = null

    /** Voices per language code, local-and-installed first, built on init. */
    private var voicesByLanguage: Map<String, List<Voice>>? = null
    private var lastVoiceRefresh = 0L

    private var watchdog: Runnable? = null

    // --- initialisation -----------------------------------------------------

    /** Set before constructing the engine, consumed by [applyInit]. */
    private var initHandled = true
    private var initStatus: Int? = null

    init {
        runOnMain { createEngine() }
    }

    private fun createEngine() {
        if (released) return
        ready = false
        voicesByLanguage = null
        initHandled = false
        initStatus = null
        try {
            tts = TextToSpeech(appContext, this)
        } catch (e: Exception) {
            Log.e(TAG, "Unable to create TextToSpeech", e)
            error("TTS unavailable: ${e.stackTraceToString()}")
        }
    }

    override fun onInit(status: Int) {
        initStatus = status
        // Always defer: on failure the listener can fire from inside the
        // TextToSpeech constructor, before the field above is assigned.
        handler.post { applyInit() }
    }

    private fun applyInit() {
        if (initHandled) return
        initHandled = true
        val engine = tts ?: return
        val status = initStatus ?: TextToSpeech.ERROR
        if (status != TextToSpeech.SUCCESS) {
            Log.w(TAG, "TTS initialisation failed with status $status")
            error("TTS init failed (status $status)")
            return
        }
        try {
            engine.setOnUtteranceProgressListener(progressListener)
        } catch (e: Exception) {
            Log.w(TAG, "setOnUtteranceProgressListener failed", e)
            error("TTS progress listener failed: ${e.stackTraceToString()}")
        }
        voicesByLanguage = buildVoiceMap(engine).also { map ->
            // An empty map right after init usually means the engine has not
            // published its voices yet; allow the next utterance to rebuild
            // instead of reporting "no offline voice" for half a minute.
            lastVoiceRefresh =
                if (map.isEmpty()) 0L else SystemClock.elapsedRealtime()
        }
        ready = true
        diag("TTS ready (${voicesByLanguage?.values?.sumOf { it.size } ?: 0} voices)")
        pump()
    }

    // --- public API --------------------------------------------------------

    /** Queues [segments] in order; playback starts as soon as the engine is free. */
    fun speak(segments: List<SpeechSegment>) {
        if (segments.isEmpty()) return
        runOnMain {
            if (released) return@runOnMain
            var debug = false
            segments.forEach { segment ->
                debug = debug or segment.debug
                // Bound the backlog: a burst of notifications should never build
                // up minutes of speech the user cannot cancel from the earbuds.
                if (queue.size >= MAX_QUEUE_SIZE) queue.removeFirst()
                queue.addLast(
                    Item(
                        "gb-${nextId.incrementAndGet()}",
                        segment.text,
                        segment.languageTag,
                        segment.debug,
                    )
                )
            }
            if (debug) diag("queued ${segments.size}, ready=$ready busy=${active != null}")
            pump()
        }
    }

    fun stop() = runOnMain {
        queue.clear()
        active = null
        clearWatchdog()
        try {
            tts?.stop()
        } catch (e: Exception) {
            Log.w(TAG, "stop() failed", e)
        }
    }

    fun shutdown() = runOnMain {
        released = true
        ready = false
        queue.clear()
        active = null
        clearWatchdog()
        handler.removeCallbacksAndMessages(null)
        try {
            tts?.stop()
        } catch (e: Exception) {
            Log.w(TAG, "stop() failed during shutdown", e)
        }
        try {
            tts?.shutdown()
        } catch (e: Exception) {
            Log.w(TAG, "shutdown() failed", e)
        }
        tts = null
        voicesByLanguage = null
    }

    // --- queue -------------------------------------------------------------

    private fun pump() {
        if (released || !ready) return
        while (active == null) {
            val item = queue.removeFirstOrNull() ?: return
            // No offline voice for this language: skip rather than hand it to
            // the engine's network voice and log a timeout with no explanation.
            if (!applyLanguage(item)) continue
            val result = speakNow(item)
            if (result == TextToSpeech.SUCCESS) {
                active = item
                if (item.debug) diag("speak() accepted")
                armWatchdog(item)
                return
            }
            Log.w(TAG, "Engine rejected utterance ${item.id} (code $result)")
            if (item.debug) diag("speak() rejected (code $result)")
            // A rejected segment was never played: retry once in the device
            // voice rather than dropping the notification silently.
            if (item.languageTag != null && item.attempts == 0) {
                queue.addFirst(item.copy(languageTag = null, attempts = 1))
            }
        }
    }

    private fun speakNow(item: Item): Int = try {
        tts?.speak(item.text, TextToSpeech.QUEUE_ADD, null, item.id) ?: TextToSpeech.ERROR
    } catch (e: Exception) {
        Log.w(TAG, "speak() failed", e)
        TextToSpeech.ERROR
    }

    /**
     * @param errorCode null for a normal completion (`onDone`/`onStop`).
     */
    private fun finish(utteranceId: String, errorCode: Int?) {
        val item = active ?: return
        // Engines occasionally emit both onError and onDone for one utterance;
        // only the segment that is actually active may advance.
        if (utteranceId != item.id) return
        active = null
        clearWatchdog()
        if (errorCode != null) {
            Log.w(TAG, "Utterance ${item.id} failed with error $errorCode")
            // Synthesis failures are real errors, not test-only noise: the
            // user hears silence otherwise. Name the voice: without it, "-7"
            // says nothing about *why* the offline path was not taken.
            error(
                "TTS error $errorCode (voice=${boundVoiceName ?: "none"}, " +
                    "lang=${boundLanguage ?: "none"})",
            )
            if (isVoiceError(errorCode) && isRetryUseful(item)) {
                // The bound voice could not synthesize (network-only voice,
                // missing data...). Read it in the device voice instead — but
                // only when that actually changes the language, otherwise the
                // retry fails exactly the same way.
                queue.addFirst(item.copy(languageTag = null, attempts = 1))
                if (item.debug) diag("retrying in device voice")
            }
        }
        pump()
    }

    private fun isRetryUseful(item: Item): Boolean =
        item.languageTag != null &&
            item.attempts == 0 &&
            boundLanguage != null &&
            boundLanguage != defaultLocale.language

    // --- voice selection ---------------------------------------------------

    /**
     * Binds a local voice for [item]'s language.
     *
     * A network voice is never bound: on a phone that is offline, or whose
     * engine simply times out, that turns every utterance into
     * `ERROR_NETWORK_TIMEOUT` (-7) and the notification is silently lost. When
     * the requested language has no installed offline voice, the device
     * language is used explicitly instead — and if that has no offline voice
     * either, the utterance is dropped with an actionable log entry rather than
     * attempted over the network.
     *
     * @return false when no local voice could be bound; the caller skips [item].
     */
    private fun applyLanguage(item: Item): Boolean {
        val engine = tts ?: return false
        val locale = localeFor(item.languageTag)
        val tag = locale.toLanguageTag()
        boundLanguage = null
        boundVoiceName = null

        pickLocalVoice(engine, locale)?.let { voice ->
            if (setVoice(engine, voice)) {
                bind(voice)
                if (item.debug) diag("voice ${voice.name} ($tag, local)")
                return true
            }
        }

        // Only a *different* language is a useful fallback. Substituting the
        // device language when it is the same language is what used to end in
        // setLanguage() picking a network voice and timing out.
        if (locale.language != defaultLocale.language) {
            pickLocalVoice(engine, defaultLocale)?.let { voice ->
                if (setVoice(engine, voice)) {
                    bind(voice)
                    if (item.debug) {
                        diag("no local $tag voice, using ${voice.name} (device language)")
                    }
                    return true
                }
            }
        }

        error(
            "no offline voice for $tag; install voice data in the system TTS settings. " +
                "available: ${describeVoices(engine, locale)}",
        )
        return false
    }

    private fun bind(voice: Voice) {
        boundLanguage = voice.locale?.language
        boundVoiceName = voice.name
    }

    /** Names of the voices the engine offers for [locale], for the error log. */    private fun describeVoices(engine: TextToSpeech, locale: Locale): String {
        val voices = voicesFor(engine, locale.language) ?: return "none"
        if (voices.isEmpty()) return "none"
        return voices.take(4).joinToString(", ") { voice ->
            "${voice.name}${if (voice.isNetworkConnectionRequired) " [network]" else " [local]"}"
        }
    }

    /**
     * Best local voice for [locale].
     *
     * Regions disambiguate: detection reports `pt`, and `pt` and `pt-BR` are the
     * same language. A Brazilian phone must therefore get the pt-BR voice, not
     * pt-PT, so when the requested tag carries no region the device's region is
     * used — and any local voice of that language is still better than a
     * network voice.
     */
    private fun pickLocalVoice(engine: TextToSpeech, locale: Locale): Voice? {
        val voices = voicesFor(engine, locale.language) ?: return null
        val preferredCountry = locale.country.ifEmpty {
            if (defaultLocale.language == locale.language) defaultLocale.country else ""
        }
        var firstLocal: Voice? = null
        for (voice in voices) {
            if (voice.isNetworkConnectionRequired) continue
            if (preferredCountry.isNotEmpty() &&
                voice.locale.country.equals(preferredCountry, ignoreCase = true)
            ) {
                return voice
            }
            if (firstLocal == null) firstLocal = voice
        }
        return firstLocal
    }

    private fun localeFor(tag: String?): Locale {
        if (tag == null) return defaultLocale
        val locale = Locale.forLanguageTag(tag)
        if (locale.language.isEmpty() || locale.language == "und") return defaultLocale
        // Detection and the pin picker report plain "pt". Brazilian Portuguese
        // is what this app means by it, so resolve to pt-BR and never fall to a
        // pt-PT voice just because both share the language code.
        if (locale.language == "pt" && locale.country.isEmpty()) {
            return Locale.forLanguageTag("pt-BR")
        }
        return locale
    }

    private fun voicesFor(engine: TextToSpeech, language: String): List<Voice>? {
        voicesByLanguage?.get(language)?.let { return it }

        // Refreshing on every miss would query the engine once per utterance for
        // languages it does not have; rate-limit the rebuild instead so a newly
        // installed language is still picked up within half a minute.
        val now = SystemClock.elapsedRealtime()
        if (now - lastVoiceRefresh < VOICE_REFRESH_INTERVAL_MS) return null

        val rebuilt = buildVoiceMap(engine)
        voicesByLanguage = rebuilt
        // An empty list usually means the engine had not published its voices
        // yet (right after boot). Retry on the next utterance instead of
        // waiting out the refresh interval.
        lastVoiceRefresh = if (rebuilt.isEmpty()) 0L else now
        return rebuilt[language]
    }

    private fun buildVoiceMap(engine: TextToSpeech): Map<String, List<Voice>> {
        val voices = try {
            engine.voices
        } catch (e: Exception) {
            Log.w(TAG, "Unable to query installed voices", e)
            null
        } ?: return emptyMap()

        val grouped = HashMap<String, MutableList<Voice>>()
        for (voice in voices) {
            val voiceLocale = voice.locale ?: continue
            if (voice.features?.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED) == true) continue
            grouped.getOrPut(voiceLocale.language) { ArrayList(2) }.add(voice)
        }
        // Local first, then highest quality. Rebuilt rarely, so the sort here is
        // not a hot path.
        for (list in grouped.values) list.sortWith(VOICE_PREFERENCE)
        return grouped
    }

    /** A misbehaving third-party engine must never crash the listener service. */
    private fun setVoice(engine: TextToSpeech, voice: Voice): Boolean = try {
        engine.setVoice(voice) == TextToSpeech.SUCCESS
    } catch (e: Exception) {
        Log.w(TAG, "setVoice failed for ${voice.name}", e)
        false
    }

    // --- progress / watchdog ----------------------------------------------

    private val progressListener = object : UtteranceProgressListener() {
        override fun onStart(utteranceId: String) {
            handler.post {
                val item = active ?: return@post
                if (item.id == utteranceId && item.debug) diag("TTS playback started")
            }
        }

        override fun onDone(utteranceId: String) {
            handler.post { finish(utteranceId, null) }
        }

        // Legacy callback: still required for engines that do not report the
        // error-code overload.
        @Suppress("OVERRIDE_DEPRECATION")
        override fun onError(utteranceId: String) {
            handler.post { finish(utteranceId, TextToSpeech.ERROR) }
        }

        override fun onError(utteranceId: String, errorCode: Int) {
            handler.post { finish(utteranceId, errorCode) }
        }

        override fun onStop(utteranceId: String, interrupted: Boolean) {
            handler.post { finish(utteranceId, null) }
        }
    }

    /**
     * Engines are not required to report failures. Without this, one silent
     * utterance would wedge the queue forever and nothing would ever be read
     * again for the lifetime of the service.
     */
    private fun armWatchdog(item: Item) {
        clearWatchdog()
        val timeout = (WATCHDOG_BASE_MS + item.text.length * WATCHDOG_MS_PER_CHAR)
            .coerceIn(WATCHDOG_MIN_MS, WATCHDOG_MAX_MS)
        val runnable = Runnable {
            if (active?.id != item.id) return@Runnable
            Log.w(TAG, "No progress for ${item.id}; advancing queue")
            active = null
            clearWatchdog()
            pump()
        }
        watchdog = runnable
        handler.postDelayed(runnable, timeout)
    }

    private fun clearWatchdog() {
        watchdog?.let { handler.removeCallbacks(it) }
        watchdog = null
    }

    // --- helpers -----------------------------------------------------------

    private fun isVoiceError(code: Int): Boolean = when (code) {
        TextToSpeech.ERROR_NETWORK,
        TextToSpeech.ERROR_NETWORK_TIMEOUT,
        TextToSpeech.ERROR_NOT_INSTALLED_YET,
        TextToSpeech.ERROR_SYNTHESIS -> true
        else -> false
    }

    private fun diag(message: String) {
        onDiagnostic?.invoke(message)
    }

    private fun error(message: String) {
        (onError ?: onDiagnostic)?.invoke(message)
    }

    private inline fun runOnMain(crossinline block: () -> Unit) {
        if (Looper.myLooper() == main) block() else handler.post { block() }
    }

    private companion object {
        const val TAG = "GbNotificationSpeaker"
        const val MAX_QUEUE_SIZE = 12
        const val VOICE_REFRESH_INTERVAL_MS = 30_000L

        /** Generous per-utterance budget before the queue is advanced. */
        const val WATCHDOG_BASE_MS = 8_000L
        const val WATCHDOG_MS_PER_CHAR = 120L
        const val WATCHDOG_MIN_MS = 10_000L
        const val WATCHDOG_MAX_MS = 90_000L

        val VOICE_PREFERENCE: Comparator<Voice> = compareBy<Voice> { it.isNetworkConnectionRequired }
            .thenByDescending { it.quality }
    }
}
