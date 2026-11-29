package com.galaxybuds.client.model

import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.graphics.drawable.Drawable
import android.os.Process
import android.util.Log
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
     */
    @Serializable
    @SerialName("shortcut")
    data class LaunchShortcut(val packageName: String, val shortcutId: String) : CustomAction()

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
    is CustomAction.LaunchApp ->
        runCatching {
            context.packageManager.getApplicationLabel(
                context.packageManager.getApplicationInfo(packageName, 0)
            ).toString()
        }.getOrNull()
    is CustomAction.LaunchShortcut ->
        runCatching { shortcutLabel(context, this) }.getOrNull()
    is CustomAction.DeviceEvent ->
        context.getString(event.titleRes)
}

private fun shortcutLabel(context: Context, action: CustomAction.LaunchShortcut): String? {
    val la = context.getSystemService(Context.LAUNCHER_APPS_SERVICE) as? LauncherApps
        ?: return null
    val info = runCatching {
        val query = LauncherApps.ShortcutQuery().apply {
            setPackage(action.packageName)
            setShortcutIds(listOf(action.shortcutId))
            setQueryFlags(
                LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC or
                    LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST or
                    LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED
            )
        }
        la.getShortcuts(query, Process.myUserHandle())
    }.getOrNull()?.firstOrNull()
    val short = info?.getShortLabel()?.toString()
    val long = info?.getLongLabel()?.toString()
    return short?.takeIf { it.isNotBlank() } ?: long?.takeIf { it.isNotBlank() }
        ?: context.packageManager.getApplicationLabel(
            context.packageManager.getApplicationInfo(action.packageName, 0)
        ).toString()
}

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

data class ShortcutItem(
    val packageName: String,
    val id: String,
    val label: String,
    val icon: Drawable?
)

object CustomActionLister {
    private const val TAG = "CustomActionLister"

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
                    label = info.loadLabel(pm)?.toString() ?: info.activityInfo.packageName,
                    icon = runCatching { info.activityInfo.loadIcon(pm) }.getOrNull()
                )
            }
            .sortedBy { it.label.lowercase() }
            .toList()
    }

    /**
     * Launcher shortcuts published by [packageName]. Returns `null` when the
     * system denied listing another app's shortcuts (some launchers/OEMs gate
     * `LauncherApps.getShortcuts` behind the launcher role), and an empty list
     * when the app simply publishes none.
     */
    fun shortcutsOf(context: Context, packageName: String): List<ShortcutItem>? {
        val la = context.getSystemService(Context.LAUNCHER_APPS_SERVICE) as? LauncherApps
            ?: return null
        val query = LauncherApps.ShortcutQuery().apply {
            setPackage(packageName)
            setQueryFlags(
                LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC or
                    LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST or
                    LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED
            )
        }
        val density = context.resources.displayMetrics.densityDpi
        return try {
            la.getShortcuts(query, Process.myUserHandle()).orEmpty().map { si ->
                ShortcutItem(
                    packageName = si.getPackage(),
                    id = si.id,
                    label = si.getShortLabel()?.toString()?.takeIf { it.isNotBlank() }
                        ?: si.getLongLabel()?.toString()?.takeIf { it.isNotBlank() }
                        ?: si.id,
                    icon = runCatching { la.getShortcutIconDrawable(si, density) }.getOrNull()
                )
            }.sortedBy { it.label.lowercase() }
        } catch (e: Exception) {
            Log.w(TAG, "Cannot list shortcuts of $packageName", e)
            null
        }
    }
}
