package com.galaxybuds.client.model

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Drawable
import android.util.Log
import androidx.core.content.IntentCompat
import com.galaxybuds.client.R
import com.galaxybuds.client.core.TouchOption
import com.galaxybuds.client.state.PreferencesStore
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * An action the user can bind to an earbud's touch-and-hold gesture. This is the
 * Android equivalent of the desktop client's `CustomAction(CustomActions, string)`
 * pair: the earbud firmware reports which bud long-press was performed
 * ([TouchOption.OtherL]/[TouchOption.OtherR], SPP message 147) and the app looks
 * the stored action up and runs it.
 *
 * The desktop client supported `Event`, `RunExternalProgram` and `TriggerHotkey`
 * modes; on Android, "run external program" becomes launching an app or an app
 * shortcut, and hotkeys have no equivalent. `DeviceAction` covers the desktop's
 * `Event` mode (the subset that is re-implementable without the OS media key API).
 */
@Serializable
sealed class CustomAction {

    /** Launch an installed app by package name. */
    @Serializable
    @SerialName("app")
    data class LaunchApp(val packageName: String) : CustomAction()

    /**
     * Launch one launcher shortcut (an "app shortcut": the entries shown when
     * long-pressing an app icon on the home screen).
     *
     * The intent is stored as a URI instead of a shortcut id because a normal
     * app cannot read the shortcut list: `LauncherApps.getShortcuts` is gated
     * behind `hasShortcutHostPermission()`, which only the current launcher and
     * the active voice interaction service hold. The shortcut is captured once
     * through the owning app's `ACTION_CREATE_SHORTCUT` picker, which any app may
     * invoke, and replayed from [intentUri] afterwards.
     */
    @Serializable
    @SerialName("shortcut")
    data class LaunchShortcut(
        val packageName: String,
        /** [Intent.toUri] of the shortcut, empty for entries stored before this. */
        val intentUri: String = "",
        /** Label the picker returned, e.g. "New incognito tab". */
        val label: String? = null,
    ) : CustomAction()

    /** Trigger a built-in behaviour on the buds or the phone. */
    @Serializable
    @SerialName("event")
    data class DeviceEvent(val event: CustomEventKind) : CustomAction()
}

/** Built-in actions assignable to a long-press. */
enum class CustomEventKind(val titleRes: Int) {
    /** Off -> ANC -> Ambient -> Off. */
    CycleNoiseControls(R.string.ev_cycle_noise_controls),
    NoiseAncToggle(R.string.ev_toggle_anc),
    NoiseAmbientToggle(R.string.ev_toggle_ambient),
    EqualizerToggle(R.string.ev_toggle_equalizer),
    EqualizerNextPreset(R.string.ev_next_equalizer_preset),
    LockTouchpadToggle(R.string.ev_toggle_touchpad_lock),
    FindMyEarbudsToggle(R.string.ev_find_my_earbuds),
    PlayPauseMedia(R.string.ev_play_pause_media),
}

/** Human-readable description of this action for pickers and summary rows. */
fun CustomAction.label(context: Context): String? = when (this) {
    is CustomAction.LaunchApp -> appLabel(context, packageName)
    is CustomAction.LaunchShortcut -> label ?: appLabel(context, packageName)
    is CustomAction.DeviceEvent -> context.getString(event.titleRes)
}

private fun appLabel(context: Context, packageName: String): String? = runCatching {
    context.packageManager.getApplicationLabel(
        context.packageManager.getApplicationInfo(packageName, 0)
    ).toString()
}.getOrNull()

// --------------------------------------------------------------------------
// Persistence: per-device SharedPreferences cache, following the touchL/touchR
// enum-name pattern used by DeviceViewModel elsewhere.
// --------------------------------------------------------------------------

object CustomActionStore {
    private const val TAG = "CustomActionStore"

    private val json = Json { ignoreUnknownKeys = true }

    private fun cacheKey(isLeft: Boolean) =
        if (isLeft) "customActionL" else "customActionR"

    fun load(address: String, isLeft: Boolean): CustomAction? {
        val raw = PreferencesStore.getDeviceCache(address, cacheKey(isLeft)) ?: return null
        return try {
            json.decodeFromString<CustomAction>(raw)
        } catch (e: Exception) {
            Log.w(TAG, "Cannot decode stored custom action", e)
            null
        }
    }

    fun save(address: String, isLeft: Boolean, action: CustomAction?) {
        val raw = action?.let {
            try { json.encodeToString<CustomAction>(CustomAction.serializer(), it) } catch (e: Exception) {
                Log.w(TAG, "Cannot encode custom action", e); null
            }
        }
        PreferencesStore.setDeviceCache(address, cacheKey(isLeft), raw)
    }
}

// --------------------------------------------------------------------------
// pickers data (app list + shortcut list), used by ui/CustomActionScreen.kt
// --------------------------------------------------------------------------

data class LaunchableApp(
    val packageName: String,
    val label: String,
    val icon: Drawable?
)

/**
 * An installed app that can hand back one of its shortcuts through
 * `ACTION_CREATE_SHORTCUT`.
 *
 * That picker is the only way a non-launcher app can obtain a shortcut: reading
 * them with [android.content.pm.LauncherApps.getShortcuts] needs the launcher
 * role, so listing another app's shortcuts is simply not possible from here.
 */
data class ShortcutPicker(
    val packageName: String,
    val component: ComponentName,
    val label: String,
    val icon: Drawable?
)

object CustomActionLister {

    /** All launchable apps, excluding this app itself. Must be called off the UI thread. */
    fun launchableApps(context: Context): List<LaunchableApp> {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return runCatching {
            pm.queryIntentActivities(intent, 0)
        }.getOrElse { emptyList() }
            .asSequence()
            .filter { it.activityInfo != null && it.activityInfo.packageName != context.packageName }
            .map { info ->
                LaunchableApp(
                    packageName = info.activityInfo.packageName,
                    label = info.loadLabel(pm).toString(),
                    icon = runCatching { info.activityInfo.loadIcon(pm) }.getOrNull()
                )
            }
            .sortedBy { it.label.lowercase() }
            .toList()
    }

    /**
     * Apps that provide a shortcut picker, i.e. an activity handling
     * `ACTION_CREATE_SHORTCUT`.
     *
     * Apps built on `ShortcutManager` often still ship one because it predates
     * that API, but apps that only publish dynamic shortcuts have no way to hand
     * one to another app, so they do not appear here. Must be called off the UI
     * thread.
     */
    fun shortcutPickers(context: Context): List<ShortcutPicker> {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_CREATE_SHORTCUT)
        return runCatching { pm.queryIntentActivities(intent, 0) }
            .getOrElse { emptyList() }
            .asSequence()
            .mapNotNull { it.activityInfo }
            .filter { it.packageName != context.packageName }
            .map { info ->
                ShortcutPicker(
                    packageName = info.packageName,
                    component = ComponentName(info.packageName, info.name),
                    label = runCatching { info.loadLabel(pm).toString() }.getOrNull() ?: info.packageName,
                    icon = runCatching { info.loadIcon(pm) }.getOrNull()
                )
            }
            // One row per picker activity: an app can publish several, each
            // offering a different kind of shortcut (Maps has five).
            .sortedBy { it.label.lowercase() }
            .toList()
    }

    /** Intent that opens [picker]'s shortcut chooser; start it for result. */
    fun pickShortcutIntent(picker: ShortcutPicker): Intent =
        Intent(Intent.ACTION_CREATE_SHORTCUT).setComponent(picker.component)

    /**
     * Turns the `RESULT_OK` data of an `ACTION_CREATE_SHORTCUT` activity into a
     * storable action, or null when the picker returned nothing usable.
     */
    @Suppress("DEPRECATION") // ACTION_CREATE_SHORTCUT is pre-ShortcutManager only.
    fun shortcutFromResult(packageName: String, data: Intent?): CustomAction.LaunchShortcut? {
        if (data == null) return null
        val shortcutIntent = runCatching {
            IntentCompat.getParcelableExtra(data, Intent.EXTRA_SHORTCUT_INTENT, Intent::class.java)
        }.getOrNull() ?: return null
        val label = runCatching {
            data.getCharSequenceExtra(Intent.EXTRA_SHORTCUT_NAME)?.toString()
        }.getOrNull()?.takeIf { it.isNotBlank() }
        val uri = runCatching { shortcutIntent.toUri(Intent.URI_INTENT_SCHEME) }.getOrNull()
            ?: return null
        return CustomAction.LaunchShortcut(packageName = packageName, intentUri = uri, label = label)
    }
}
