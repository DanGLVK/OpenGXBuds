package com.galaxybuds.client.notify

import android.app.Notification
import android.os.Bundle
import java.util.Locale

/**
 * Pulls the spoken message out of a notification and prepares it for language
 * identification.
 *
 * Notification titles and texts mix sender names, counters and UI chrome with
 * the actual message ("Ana • 2 messages: Nos vemos amanhã"). Language
 * detection works much better on the message alone, so [cleanForDetection]
 * removes URLs, e-mail addresses, handles and emoji while [body] keeps the
 * original text intact for the TTS engine to read.
 */
object NotificationText {
    private const val MAX_KEY_CHARS = 80

    private val URL = Regex("""(?i)\b(?:https?://|www\.)\S+""")
    private val EMAIL = Regex("""\b[\w.+-]+@[\w-]+(?:\.[\w-]+)+\b""")
    private val HANDLE = Regex("""(?<![\p{L}\p{N}_])[@#][\p{L}\p{N}_]{1,40}""")
    private val WHITESPACE = Regex("""\s+""")

    /**
     * Best-effort plain-text body. [Notification.EXTRA_TEXT] is preferred over
     * [Notification.EXTRA_BIG_TEXT] because the latter often contains the whole
     * conversation (InboxStyle) and would be read out on every new message.
     */
    fun body(extras: Bundle): String? {
        extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim()
            ?.takeIf { it.isNotEmpty() }?.let { return it }

        extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.trim()
            ?.takeIf { it.isNotEmpty() }?.let { return it }

        val lines = extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)
            ?.mapNotNull { it?.toString()?.trim()?.takeIf(String::isNotEmpty) }
        if (!lines.isNullOrEmpty()) return lines.joinToString(" ")

        return lastMessageText(extras)
    }

    /** Latest entry of a messaging notification that only exposes [Notification.EXTRA_MESSAGES]. */
    @Suppress("DEPRECATION")
    private fun lastMessageText(extras: Bundle): String? {
        val messages = extras.getParcelableArray(Notification.EXTRA_MESSAGES) ?: return null
        for (index in messages.indices.reversed()) {
            val message = messages[index] as? Bundle ?: continue
            message.getCharSequence("text")?.toString()?.trim()
                ?.takeIf { it.isNotEmpty() }?.let { return it }
        }
        return null
    }

    /**
     * Stable key for "who is this conversation with". Used to remember the last
     * confidently detected language for short follow-up messages.
     */
    fun conversationKey(extras: Bundle, title: String): String? {
        val conversation = extras.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)
            ?.toString()?.trim()?.takeIf { it.isNotEmpty() }
        val key = conversation ?: title.trim().takeIf { it.isNotEmpty() } ?: return null
        return key.lowercase(Locale.ROOT).take(MAX_KEY_CHARS)
    }

    /** Strips text that carries no language signal but confuses the detector. */
    fun cleanForDetection(text: String): String {
        var cleaned = URL.replace(text, " ")
        cleaned = EMAIL.replace(cleaned, " ")
        cleaned = HANDLE.replace(cleaned, " ")
        cleaned = stripEmoji(cleaned)
        return WHITESPACE.replace(cleaned, " ").trim()
    }

    private fun stripEmoji(input: String): String {
        val out = StringBuilder(input.length)
        var index = 0
        while (index < input.length) {
            val codePoint = input.codePointAt(index)
            if (!isEmoji(codePoint)) out.appendCodePoint(codePoint)
            index += Character.charCount(codePoint)
        }
        return out.toString()
    }

    private fun isEmoji(codePoint: Int): Boolean =
        codePoint in 0x1F000..0x1FAFF ||   // pictographs, emoticons, symbols
            codePoint in 0x2600..0x27BF ||  // misc symbols and dingbats
            codePoint in 0x1F1E6..0x1F1FF || // regional indicators (flags)
            codePoint in 0x2190..0x21FF ||  // arrows
            codePoint in 0x2B00..0x2BFF ||  // misc symbols and arrows
            codePoint == 0xFE0F ||          // variation selector-16
            codePoint == 0x200D             // zero-width joiner
}
