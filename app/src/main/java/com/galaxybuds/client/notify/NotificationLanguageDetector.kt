package com.galaxybuds.client.notify

import android.os.SystemClock
import android.util.Log
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.nl.languageid.LanguageIdentification
import com.google.mlkit.nl.languageid.LanguageIdentificationOptions
import com.google.mlkit.nl.languageid.LanguageIdentifier
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

/**
 * On-device language identification for notification text.
 *
 * Uses ML Kit's bundled model, so no message text leaves the device and
 * detection works without Play Services or a network connection.
 *
 * The decision comes from `identifyLanguage()`, which applies the confidence
 * threshold *inside* the SDK (documented behaviour: a low-confidence answer is
 * reported as "und"). Re-implementing that gate on top of
 * `identifyPossibleLanguages()` — whose default cutoff is 0.01 — wrongly
 * rejected plenty of correct, clear results.
 *
 * Short notifications ("Ok", "Sim", "On my way") are the hard case: no detector
 * can be confident there, so the last confident language of the same
 * conversation is reused before falling back to the system locale (null).
 */
class NotificationLanguageDetector(
    private val confidenceThreshold: Float = CLIENT_CONFIDENCE_THRESHOLD,
    private val minChars: Int = MIN_DETECTION_CHARS,
) {
    /** Routine traces (what was detected, which voice was picked). */
    @Volatile
    var onDiagnostic: ((String) -> Unit)? = null

    /** Failures, including full stack traces (e.g. an NPE inside ML Kit). */
    @Volatile
    var onError: ((String) -> Unit)? = null

    private var client: LanguageIdentifier? = null

    /**
     * Conversation key -> last confidently detected language tag. Memory-only:
     * it is a session hint, not something worth persisting (or backing up).
     */
    private val conversationLanguages =
        object : LinkedHashMap<String, String>(16, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>?) =
                size > MAX_CACHED_CONVERSATIONS
        }

    @Volatile
    private var lastFailureDiag = 0L
    @Volatile
    private var lastExceptionDiag = 0L

    /**
     * Loads the model before the first notification arrives. The first inference
     * has to page in the native model and can exceed the per-utterance timeout,
     * which would otherwise look exactly like "this message has no language".
     */
    fun warmUp() {
        try {
            // Quiet on success: this only exists so the first notification does
            // not pay for loading the native model.
            val tag = detect(WARM_UP_TEXT, diagnose = false)
            if (tag == null) {
                error("detect self-check: no language for English")
            }
        } catch (e: Exception) {
            Log.w(TAG, "Language identification warm-up failed", e)
            error("detect self-check crashed: ${describe(e)}\n${e.stackTraceToString()}")
        }
    }

    /**
     * Returns a BCP-47 language tag to speak [text] in, or null to use the
     * device's default TTS language.
     *
     * Order: per-app override -> confident detection -> conversation cache ->
     * system default.
     */
    fun resolve(
        text: String,
        conversationKey: String?,
        overrideTag: String?,
        minimumChars: Int = minChars,
        diagnose: Boolean = false,
    ): String? {
        overrideTag?.takeIf { it.isNotBlank() }?.let { tag ->
            if (diagnose) diag("detect: pinned $tag")
            return tag
        }

        val cached =
            conversationKey?.let { synchronized(conversationLanguages) { conversationLanguages[it] } }

        val cleaned = NotificationText.cleanForDetection(text)
        if (cleaned.length < minimumChars || cleaned.none(Char::isLetter)) {
            if (diagnose) {
                // Length only: the message text never reaches the log file.
                diag("detect: too short (${cleaned.length} chars), fallback ${cached ?: "device"}")
            }
            return cached
        }

        val detected = detect(cleaned, diagnose)
        if (detected == null) {
            if (diagnose) diag("detect: inconclusive, fallback ${cached ?: "device"}")
            return cached
        }
        if (conversationKey != null) {
            synchronized(conversationLanguages) { conversationLanguages[conversationKey] = detected }
        }
        return detected
    }

    private fun detect(text: String, diagnose: Boolean): String? = try {
        val identifier = ensureClient()
        // identifyLanguage() is the documented entry point, but its result is a
        // platform String that the SDK can hand back as null (model not ready,
        // internal failure). Treating that as "no answer" instead of letting it
        // reach Locale.forLanguageTag() is the difference between the device
        // locale and a NullPointerException.
        val direct = awaitTag(identifier, text)
        val tag = direct ?: awaitTopTag(identifier, text, diagnose)
        val detail = if (diagnose) topCandidates(identifier, text) else ""
        val normalized = normalize(tag)
        if (normalized == null) {
            failureDiag("detect: ${tag ?: "null"} (no language)$detail", diagnose)
            null
        } else {
            if (diagnose) diag("detect: $normalized$detail")
            normalized
        }
    } catch (e: Exception) {
        Log.w(TAG, "Language identification failed", e)
        exceptionDiag(
            "detect failed: ${describe(e)}\n${e.stackTraceToString()}",
            diagnose,
        )
        null
    }

    private fun awaitTag(identifier: LanguageIdentifier, text: String): String? = try {
        Tasks.await(identifier.identifyLanguage(text), TIMEOUT_MS, TimeUnit.MILLISECONDS)
    } catch (e: TimeoutException) {
        // Second chance: the model may still be paging in.
        Tasks.await(identifier.identifyLanguage(text), RETRY_TIMEOUT_MS, TimeUnit.MILLISECONDS)
    }

    /** Fallback when [awaitTag] hands back nothing usable. */
    private fun awaitTopTag(
        identifier: LanguageIdentifier,
        text: String,
        diagnose: Boolean,
    ): String? = try {
        Tasks.await(
            identifier.identifyPossibleLanguages(text),
            TIMEOUT_MS,
            TimeUnit.MILLISECONDS,
        )?.asSequence()
            ?.filterNotNull()
            // Any real answer beats "device locale": a wrong guess only picks a
            // different voice, while no answer means the message is read in the
            // wrong language entirely.
            ?.filter { !it.languageTag.isNullOrBlank() && it.languageTag != "und" }
            ?.maxByOrNull { it.confidence }
            ?.languageTag
    } catch (e: Exception) {
        Log.w(TAG, "identifyPossibleLanguages failed", e)
        exceptionDiag(
            "identifyPossibleLanguages failed: ${describe(e)}\n${e.stackTraceToString()}",
            diagnose,
        )
        null
    }

    /** Diagnostic only: the ranked alternatives behind the SDK's decision. */
    private fun topCandidates(identifier: LanguageIdentifier, text: String): String = try {
        val candidates = Tasks.await(
            identifier.identifyPossibleLanguages(text),
            TIMEOUT_MS,
            TimeUnit.MILLISECONDS,
        )
        if (candidates == null) {
            " [candidates: null]"
        } else {
            " [" + candidates
                .filterNotNull()
                .sortedByDescending { it.confidence }
                .take(3)
                .joinToString(", ") { "${it.languageTag}=${format(it.confidence)}" } + "]"
        }
    } catch (e: Exception) {
        " [candidates failed: ${e.javaClass.simpleName}]"
    }

    private fun ensureClient(): LanguageIdentifier = synchronized(this) {
        client ?: LanguageIdentification.getClient(
            LanguageIdentificationOptions.Builder()
                .setConfidenceThreshold(confidenceThreshold)
                .build()
        ).also { client = it }
    }

    /** Reduces a detected tag to a plain language code, normalising legacy codes. */
    private fun normalize(tag: String?): String? {
        if (tag.isNullOrBlank()) return null
        val language = Locale.forLanguageTag(tag).language
        return when (language) {
            "", "und" -> null
            "iw" -> "he"
            "in" -> "id"
            "ji" -> "yi"
            else -> language
        }
    }

    /** `NullPointerException @ ThickLanguageIdentifier.zzb` is worth knowing. */
    private fun describe(e: Exception): String {
        val frame = e.stackTrace.firstOrNull()
            ?.let { " at ${it.className.substringAfterLast('.')}.${it.methodName}" }
            .orEmpty()
        val cause = e.cause?.let { " (cause: ${it.javaClass.simpleName}: ${it.message})" }.orEmpty()
        return "${e.javaClass.simpleName}: ${e.message}$frame$cause"
    }

    /** Reports a failure, but never more than once a minute outside tests. */
    private fun failureDiag(message: String, diagnose: Boolean) {
        val now = SystemClock.elapsedRealtime()
        if (diagnose || now - lastFailureDiag > FAILURE_DIAG_INTERVAL_MS) {
            lastFailureDiag = now
            // Failures are logged at ERROR level so "Copy errors" always
            // carries the reason reading did not work.
            error(message)
        }
    }

    /**
     * Exceptions (an NPE inside ML Kit, a dead service) get their own, much
     * shorter window: they are the lines worth reading, and routing them through
     * the "no language" throttle above could hide one for a whole minute.
     */
    private fun exceptionDiag(message: String, diagnose: Boolean) {
        val now = SystemClock.elapsedRealtime()
        if (diagnose || now - lastExceptionDiag > EXCEPTION_DIAG_INTERVAL_MS) {
            lastExceptionDiag = now
            error(message)
        }
    }

    private fun format(confidence: Float): String =
        String.format(Locale.ROOT, "%.2f", confidence)

    private fun diag(message: String) {
        onDiagnostic?.invoke(message)
    }

    private fun error(message: String) {
        (onError ?: onDiagnostic)?.invoke(message)
    }

    fun close() {
        synchronized(this) {
            runCatching { client?.close() }
                .onFailure { Log.w(TAG, "close() failed", it) }
            client = null
        }
    }

    private companion object {
        const val TAG = "GbLanguageDetector"

        /**
         * ML Kit's default is 0.5. Chat messages carry names, counters and
         * punctuation, so a slightly permissive cut keeps clear English from
         * being reported as "und" without turning every short reply into a
         * guess — the conversation cache settles those.
         */
        const val CLIENT_CONFIDENCE_THRESHOLD = 0.40f

        /**
         * Chat messages are short. Anything that can carry a language signal is
         * submitted; the SDK threshold (and then the conversation cache)
         * decides whether the answer is trustworthy.
         */
        const val MIN_DETECTION_CHARS = 4

        const val MAX_CACHED_CONVERSATIONS = 64
        const val TIMEOUT_MS = 1_500L
        const val RETRY_TIMEOUT_MS = 3_000L
        const val FAILURE_DIAG_INTERVAL_MS = 60_000L
        const val EXCEPTION_DIAG_INTERVAL_MS = 10_000L
        const val WARM_UP_TEXT = "This is a warm up sentence for the language model."
    }
}
