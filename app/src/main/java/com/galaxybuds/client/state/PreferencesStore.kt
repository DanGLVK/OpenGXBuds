package com.galaxybuds.client.state

import android.content.Context
import android.content.SharedPreferences
import java.util.Locale

/**
 * App settings, stored in SharedPreferences (settings survive reboots like the C# Settings.data).
 */
object PreferencesStore {
    private const val PREFS_NAME = "galaxy_buds_client"
    private const val KEY_POLICIES = "notification_policies"
    private const val KEY_LANGUAGES = "notification_languages"
    private const val KEY_DEVICE_ADDRESS = "device_address"
    private const val KEY_DEVICE_MODEL = "device_model"
    private const val KEY_DEVICE_DISPLAY_NAME = "device_display_name"
    private const val KEY_DEVICE_NAME = "device_name"
    private const val KEY_HAS_SELECTED_DEVICE = "device_selected"
    private const val KEY_KNOWN_DEVICES = "known_devices"

    private lateinit var prefs: SharedPreferences

    fun init(context: Context) {
        prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    var deviceAddress: String?
        get() = prefs.getString(KEY_DEVICE_ADDRESS, null)?.let(::normalizeAddress)
        set(value) {
            prefs.edit().putString(KEY_DEVICE_ADDRESS, value?.let(::normalizeAddress)).apply()
        }

    var deviceModel: String?
        get() = prefs.getString(KEY_DEVICE_MODEL, null)
        set(value) { prefs.edit().putString(KEY_DEVICE_MODEL, value).apply() }

    var deviceDisplayName: String?
        get() = prefs.getString(KEY_DEVICE_DISPLAY_NAME, null)
        set(value) { prefs.edit().putString(KEY_DEVICE_DISPLAY_NAME, value).apply() }

    var deviceName: String?
        get() = prefs.getString(KEY_DEVICE_NAME, null)
        set(value) { prefs.edit().putString(KEY_DEVICE_NAME, value).apply() }

    var hasSelectedDevice: Boolean
        get() = prefs.getBoolean(KEY_HAS_SELECTED_DEVICE, false)
        set(value) { prefs.edit().putBoolean(KEY_HAS_SELECTED_DEVICE, value).apply() }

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

    private val policiesLock = Any()
    private val languagesLock = Any()
    private val knownDevicesLock = Any()

    /**
     * Parsed policy map, cached. Re-parsing on every access cost a split(';') plus
     * a split(':') per call, and this is read once per installed package.
     */
    @Volatile
    private var cachedPolicies: Map<String, Int>? = null

    private fun policies(): Map<String, Int> {
        cachedPolicies?.let { return it }
        return synchronized(policiesLock) {
            cachedPolicies ?: parsePolicies(prefs.getString(KEY_POLICIES, "") ?: "").also {
                cachedPolicies = it
            }
        }
    }

    /** Per-app notification read-aloud policy: 0=off, 1=appName+count, 2=full. */
    fun getNotificationPolicy(packageName: String, defaultMode: Int = 1): Int =
        policies()[packageName] ?: defaultMode

    fun setNotificationPolicy(packageName: String, mode: Int) {
        setNotificationPolicies { it[packageName] = mode }
    }

    /** Applies [mutate] to the policy map and writes it back in one edit. */
    fun setNotificationPolicies(mutate: (MutableMap<String, Int>) -> Unit) {
        synchronized(policiesLock) {
            val updated = (cachedPolicies ?: parsePolicies(prefs.getString(KEY_POLICIES, "") ?: "")).toMutableMap()
            mutate(updated)
            cachedPolicies = updated
            prefs.edit()
                .putString(KEY_POLICIES, serializePolicies(updated))
                .apply()
        }
    }

    fun clearNotificationPolicies() {
        synchronized(policiesLock) {
            cachedPolicies = emptyMap()
            prefs.edit().remove(KEY_POLICIES).apply()
        }
    }

    /**
     * Parsed per-app language pins, cached like the policy map above.
     * An absent entry means "detect automatically".
     */
    @Volatile
    private var cachedLanguages: Map<String, String>? = null

    private fun languages(): Map<String, String> {
        cachedLanguages?.let { return it }
        return synchronized(languagesLock) {
            cachedLanguages ?: parseLanguages(prefs.getString(KEY_LANGUAGES, "") ?: "").also {
                cachedLanguages = it
            }
        }
    }

    /** Pinned BCP-47 language for [packageName], or null to detect per message. */
    fun getNotificationLanguageOverride(packageName: String): String? =
        languages()[packageName]

    fun setNotificationLanguageOverride(packageName: String, tag: String?) {
        synchronized(languagesLock) {
            val updated = (cachedLanguages ?: parseLanguages(prefs.getString(KEY_LANGUAGES, "") ?: "")).toMutableMap()
            if (tag.isNullOrBlank()) updated.remove(packageName) else updated[packageName] = tag
            cachedLanguages = updated
            prefs.edit().putString(KEY_LANGUAGES, serializeLanguages(updated)).apply()
        }
    }

    fun clearNotificationLanguageOverrides() {
        synchronized(languagesLock) {
            cachedLanguages = emptyMap()
            prefs.edit().remove(KEY_LANGUAGES).apply()
        }
    }

    fun getDeviceCache(address: String, key: String): String? {
        val value = prefs.getString(cacheKey(address, key), null)
        if (value != null) return value
        // Preserve data written before addresses were canonicalized.
        val rawKey = legacyCacheKey(address, key)
        return if (rawKey != cacheKey(address, key)) prefs.getString(rawKey, null) else null
    }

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
        val normalized = normalizeAddress(address)
        if (normalized.isEmpty()) return
        val scratch = HashMap<String, String?>()
        mutate(scratch)
        synchronized(knownDevicesLock) {
            val editor = prefs.edit()
            for ((key, value) in scratch) {
                if (value == null) editor.remove(cacheKey(normalized, key))
                else editor.putString(cacheKey(normalized, key), value)
            }
            editor.putStringSet(KEY_KNOWN_DEVICES, knownDevices() + normalized)
            editor.apply()
        }
    }

    /**
     * Stores a device's model/name under its own address so selecting another
     * earbud cannot reuse or overwrite this device's cached identity.
     */
    fun cacheDeviceIdentity(address: String, model: String?, name: String?) {
        val normalized = normalizeAddress(address)
        if (normalized.isEmpty()) return
        setDeviceCaches(normalized) {
            if (model != null) it["model"] = model
            if (name != null) it["name"] = name
        }
        if (this.deviceAddress == normalized) {
            val editor = prefs.edit()
            if (model != null) editor.putString(KEY_DEVICE_MODEL, model)
            if (name != null) {
                editor.putString(KEY_DEVICE_NAME, name)
                editor.putString(KEY_DEVICE_DISPLAY_NAME, name)
            }
            editor.apply()
        }
    }

    /** Makes [address] the active device and records its identity in one write. */
    fun selectDevice(address: String, model: String, name: String?) {
        val normalized = normalizeAddress(address)
        if (normalized.isEmpty()) return
        synchronized(knownDevicesLock) {
            val known = knownDevices() + normalized
            val editor = prefs.edit()
                .putString(KEY_DEVICE_ADDRESS, normalized)
                .putString(KEY_DEVICE_MODEL, model)
                .putString(KEY_DEVICE_NAME, name)
                .putString(KEY_DEVICE_DISPLAY_NAME, name)
                .putBoolean(KEY_HAS_SELECTED_DEVICE, true)
                .putString(cacheKey(normalized, "model"), model)
                .putStringSet(KEY_KNOWN_DEVICES, known)
            if (name != null) editor.putString(cacheKey(normalized, "name"), name)
            else editor.remove(cacheKey(normalized, "name"))
            editor.apply()
        }
    }

    /** Clears only the active selection; every device cache entry is retained. */
    fun clearSelectedDevice() {
        prefs.edit()
            .remove(KEY_DEVICE_ADDRESS)
            .remove(KEY_DEVICE_MODEL)
            .remove(KEY_DEVICE_NAME)
            .remove(KEY_DEVICE_DISPLAY_NAME)
            .putBoolean(KEY_HAS_SELECTED_DEVICE, false)
            .apply()
    }

    /**
     * Forgets one device: removes only that address's cache namespace and
     * clears the active selection if it pointed at that device. Other paired
     * devices keep their settings untouched.
     */
    fun forgetDevice(address: String) {
        val normalized = normalizeAddress(address)
        val prefixes = setOf(
            cachePrefix(normalized),
            legacyCachePrefix(address),
        )
        synchronized(knownDevicesLock) {
            val editor = prefs.edit()
            for (key in prefs.all.keys) {
                if (prefixes.any { key.startsWith(it) }) editor.remove(key)
            }
            val known = knownDevices().toMutableSet().apply {
                remove(normalized)
                remove(address)
            }
            editor.putStringSet(KEY_KNOWN_DEVICES, known)
            if (this.deviceAddress == normalized) {
                editor.remove(KEY_DEVICE_ADDRESS)
                    .remove(KEY_DEVICE_MODEL)
                    .remove(KEY_DEVICE_NAME)
                    .remove(KEY_DEVICE_DISPLAY_NAME)
                    .putBoolean(KEY_HAS_SELECTED_DEVICE, false)
            }
            editor.apply()
        }
    }

    fun knownDeviceAddresses(): Set<String> = knownDevices()

    private fun knownDevices(): Set<String> =
        prefs.getStringSet(KEY_KNOWN_DEVICES, emptySet()).orEmpty().toSet()

    private fun normalizeAddress(address: String): String =
        address.trim().uppercase(Locale.ROOT)

    private fun cachePrefix(address: String) = "cache_${normalizeAddress(address)}_"

    private fun cacheKey(address: String, key: String) = "${cachePrefix(address)}$key"

    private fun legacyCachePrefix(address: String) = "cache_${address}_"

    private fun legacyCacheKey(address: String, key: String) = "${legacyCachePrefix(address)}$key"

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