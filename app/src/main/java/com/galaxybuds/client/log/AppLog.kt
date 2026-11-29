package com.galaxybuds.client.log

import android.content.Context
import android.content.pm.ApplicationInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class LogLevel { INFO, WARN, ERROR }

/** One line of the built-in diagnostic log. */
data class LogEntry(
    val timestamp: Long,
    val level: LogLevel,
    val tag: String,
    val message: String,
)

/**
 * In-memory diagnostic log for the read-aloud pipeline, which runs inside a
 * notification listener service where a failure has no visible surface at all.
 *
 * Memory only, by design: nothing is written to disk, so no diagnostic text
 * survives the process and nothing can be left behind on the device. The About
 * screen opens the list while the app is running, and the copy button hands the
 * text over without logcat, adb or a computer.
 *
 * Debug builds only: [install] enables it only when the running build is
 * debuggable, and release builds therefore record nothing (the Logs entry in
 * the About screen is hidden as well).
 */
object AppLog {
    private const val MAX_ENTRIES = 400

    /** Written by earlier builds; deleted so no diagnostic text lingers. */
    private const val LEGACY_FILE_NAME = "diagnostics.log"

    /** Keeps one pathological message from crowding the ring. */
    private const val MAX_MESSAGE_CHARS = 4_000
    private const val TIME_PATTERN = "MM-dd HH:mm:ss.SSS"

    private val _entries = MutableStateFlow<List<LogEntry>>(emptyList())
    val entries: StateFlow<List<LogEntry>> = _entries.asStateFlow()

    private val lock = Any()

    @Volatile
    private var installed = false

    @Volatile
    private var enabled = false

    val isEnabled: Boolean get() = enabled

    /** Enables logging when (and only when) this is a debuggable build. */
    fun install(context: Context) {
        val debuggable =
            (context.applicationContext.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
        synchronized(lock) {
            if (installed) return
            installed = true
            if (!debuggable) {
                // Nothing is recorded in release builds; also drop the file an
                // earlier debug build may have left behind.
                val legacy = File(context.applicationContext.filesDir, LEGACY_FILE_NAME)
                try {
                    legacy.delete()
                } catch (_: Exception) {
                }
                return
            }
            enabled = true
        }
    }

    fun info(tag: String, message: String) = append(LogLevel.INFO, tag, message)

    fun warn(tag: String, message: String) = append(LogLevel.WARN, tag, message)

    fun error(tag: String, message: String) = append(LogLevel.ERROR, tag, message)

    /** Logs an exception with its full stack trace, not just its message. */
    fun error(tag: String, message: String, throwable: Throwable) =
        error(tag, "$message\n${throwable.stackTraceToString()}")

    fun clear() {
        if (!enabled) return
        synchronized(lock) { _entries.value = emptyList() }
    }

    /** Log text for the clipboard. [errorsOnly] copies just the failures. */
    fun exportText(errorsOnly: Boolean = false): String {
        if (!enabled) return ""
        val snapshot = _entries.value
        val entries = if (errorsOnly) snapshot.filter { it.level == LogLevel.ERROR } else snapshot
        if (entries.isEmpty()) return ""
        val time = SimpleDateFormat(TIME_PATTERN, Locale.ROOT)
        return buildString(entries.size * 96) {
            entries.forEach { entry ->
                append(time.format(Date(entry.timestamp)))
                append(' ')
                append(levelLetter(entry.level))
                append(' ')
                append(entry.tag)
                append(": ")
                append(entry.message)
                append('\n')
            }
        }
    }

    // --- writing -----------------------------------------------------------

    private fun append(level: LogLevel, tag: String, message: String) {
        if (!enabled) return
        val bounded = if (message.length > MAX_MESSAGE_CHARS) {
            message.take(MAX_MESSAGE_CHARS) + " …(truncated)"
        } else {
            message
        }
        val entry = LogEntry(System.currentTimeMillis(), level, tag, bounded)
        synchronized(lock) {
            val current = _entries.value
            val next = ArrayList<LogEntry>(minOf(current.size + 1, MAX_ENTRIES))
            if (current.size >= MAX_ENTRIES) {
                next.addAll(current.subList(current.size - MAX_ENTRIES + 1, current.size))
            } else {
                next.addAll(current)
            }
            next.add(entry)
            _entries.value = next
        }
    }

    private fun levelLetter(level: LogLevel): Char = when (level) {
        LogLevel.INFO -> 'I'
        LogLevel.WARN -> 'W'
        LogLevel.ERROR -> 'E'
    }
}
