package com.galaxybuds.client.state

import android.content.Context
import android.content.SharedPreferences

/**
 * App settings, stored in SharedPreferences (settings survive reboots like the C# Settings.data).
 */
object PreferencesStore {
    private const val PREFS_NAME = "galaxy_buds_client"
    private const val KEY_POLICIES = "notification_policies"
    private const val KEY_LANGUAGES = "notification_languages"

    private lateinit var prefs: SharedPreferences

    fun init(context: Context) {
        prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    var deviceAddress: String?
        get() = prefs.getString("device_address", null)
        set(value) { prefs.edit().putString("device_address", value).apply() }

    var deviceModel: String?
        get() = prefs.getString("device_model", null)
        set(value) { prefs.edit().putString("device_model", value).apply() }

    var deviceDisplayName: String?
        get() = prefs.getString("device_display_name", null)
        set(value) { prefs.edit().putString("device_display_name", value).apply() }

    var deviceName: String?
        get() = prefs.getString("device_name", null)
        set(value) { prefs.edit().putString("device_name", value).apply() }

    var hasSelectedDevice: Boolean
        get() = prefs.getBoolean("device_selected", false)
        set(value) { prefs.edit().putBoolean("device_selected", value).apply() }

    var isAmoledTheme: Boolean
        get() = prefs.getBoolean("amoled_theme", false)
        set(value) { prefs.edit().putBoolean("amoled_theme", value).apply() }

    var forceAdaptiveLayout: Boolean
        get() = prefs.getBoolean("force_adaptive_layout", false)
        set(value) { prefs.edit().putBoolean("force_adaptive_layout", value).apply() }

    var isAdaptiveLayoutUnlocked: Boolean
        get() = prefs.getBoolean("adaptive_layout_unlocked", false)
        set(value) { prefs.edit().putBoolean("adaptive_layout_unlocked", value).apply() }

    var isNotificationListenerEnabled: Boolean
        get() = prefs.getBoolean("noti_listener_enabled", true)
        set(value) { prefs.edit().putBoolean("noti_listener_enabled", value).apply() }

    var readWhileUsingPhone: Boolean
        get() = prefs.getBoolean("read_while_using_phone", false)
        set(value) { prefs.edit().putBoolean("read_while_using_phone", value).apply() }

    /**
     * Detect each notification's language on-device and read it with a matching
     * TTS voice. When disabled, only per-app language pins are honoured.
     */
    var detectNotificationLanguage: Boolean
        get() = prefs.getBoolean("detect_notification_language", true)
        set(value) { prefs.edit().putBoolean("detect_notification_language", value).apply() }

    /**
     * When enabled, the app runs a foreground "connected device" service that keeps
     * the earbuds SPP connection (and with it, long-press custom actions) alive
     * while the UI is closed.
     */
    var runInBackground: Boolean
        get() = prefs.getBoolean("run_in_background", false)
        set(value) { prefs.edit().putBoolean("run_in_background", value).apply() }

    /**
     * Parsed policy map, cached. Re-parsing on every access cost a split(';') plus
     * a split(':') per call, and this is read once per installed package.
     */
    private var cachedPolicies: Map<String, Int>? = null

    private fun policies(): Map<String, Int> {
        cachedPolicies?.let { return it }
        val parsed = parsePolicies(prefs.getString(KEY_POLICIES, "") ?: "")
        cachedPolicies = parsed
        return parsed
    }

    /** Per-app notification read-aloud policy: 0=off, 1=appName+count, 2=full. */
    fun getNotificationPolicy(packageName: String, defaultMode: Int = 1): Int =
        policies()[packageName] ?: defaultMode

    fun setNotificationPolicy(packageName: String, mode: Int) {
        setNotificationPolicies { it[packageName] = mode }
    }

    /** Applies [mutate] to the policy map and writes it back in one edit. */
    fun setNotificationPolicies(mutate: (MutableMap<String, Int>) -> Unit) {
        val updated = policies().toMutableMap()
        mutate(updated)
        cachedPolicies = updated
        prefs.edit()
            .putString(KEY_POLICIES, serializePolicies(updated))
            .apply()
    }

    fun clearNotificationPolicies() {
        cachedPolicies = emptyMap()
        prefs.edit().remove(KEY_POLICIES).apply()
    }

    /**
     * Parsed per-app language pins, cached like the policy map above.
     * An absent entry means "detect automatically".
     */
    private var cachedLanguages: Map<String, String>? = null

    private fun languages(): Map<String, String> {
        cachedLanguages?.let { return it }
        val parsed = parseLanguages(prefs.getString(KEY_LANGUAGES, "") ?: "")
        cachedLanguages = parsed
        return parsed
    }

    /** Pinned BCP-47 language for [packageName], or null to detect per message. */
    fun getNotificationLanguageOverride(packageName: String): String? =
        languages()[packageName]

    fun setNotificationLanguageOverride(packageName: String, tag: String?) {
        val updated = languages().toMutableMap()
        if (tag.isNullOrBlank()) updated.remove(packageName) else updated[packageName] = tag
        cachedLanguages = updated
        prefs.edit().putString(KEY_LANGUAGES, serializeLanguages(updated)).apply()
    }

    fun clearNotificationLanguageOverrides() {
        cachedLanguages = emptyMap()
        prefs.edit().remove(KEY_LANGUAGES).apply()
    }

    fun getDeviceCache(address: String, key: String): String? =
        prefs.getString(cacheKey(address, key), null)

    fun setDeviceCache(address: String, key: String, value: String?) {
        setDeviceCaches(address) { it[key] = value }
    }

    /**
     * Writes several device-cache entries in a single edit.
     *
     * The status handler used to issue 18 separate edit()/apply() calls per
     * status packet, each its own disk-backed write.
     */
    fun setDeviceCaches(address: String, mutate: (MutableMap<String, String?>) -> Unit) {
        val editor = prefs.edit()
        val scratch = HashMap<String, String?>()
        mutate(scratch)
        for ((key, value) in scratch) {
            if (value == null) editor.remove(cacheKey(address, key))
            else editor.putString(cacheKey(address, key), value)
        }
        editor.apply()
    }

    private fun cacheKey(address: String, key: String) = "cache_${address}_$key"

    private fun serializePolicies(policies: Map<String, Int>): String =
        policies.entries.joinToString(";") { "${it.key}:${it.value}" }

    private fun parsePolicies(raw: String): Map<String, Int> =
        raw.split(';')
            .filter { it.isNotBlank() }
            .mapNotNull { seg ->
                val parts = seg.split(':')
                if (parts.size == 2) parts[0] to (parts[1].toIntOrNull() ?: return@mapNotNull null) else null
            }
            .toMap()

    private fun serializeLanguages(languages: Map<String, String>): String =
        languages.entries.joinToString(";") { "${it.key}:${it.value}" }

    private fun parseLanguages(raw: String): Map<String, String> =
        raw.split(';')
            .mapNotNull { seg ->
                val separator = seg.indexOf(':')
                if (separator <= 0 || separator == seg.lastIndex) {
                    null
                } else {
                    seg.substring(0, separator) to seg.substring(separator + 1)
                }
            }
            .toMap()
}