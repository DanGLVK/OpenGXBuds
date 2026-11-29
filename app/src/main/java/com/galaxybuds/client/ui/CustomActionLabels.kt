package com.galaxybuds.client.ui

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.galaxybuds.client.model.CustomAction
import com.galaxybuds.client.model.label
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Resolves a [CustomAction] label off the main thread and caches it for the
 * lifetime of the composition's slot (until the action changes).
 *
 * [CustomAction.label] performs PackageManager and LauncherApps binder IPC;
 * the screens that show these labels used to call it synchronously inside
 * composition, so every status-packet-induced recomposition re-ran the IPC on
 * the UI thread. Returns null while resolving — callers substitute their
 * placeholder string while (or when) no action is set.
 */
@Composable
fun rememberActionLabel(context: Context, action: CustomAction?): String? {
    if (action == null) return null
    val cache = remember { mutableMapOf<CustomAction, String>() }
    var resolved by remember(action) { mutableStateOf(cache[action]) }

    LaunchedEffect(context, action) {
        if (resolved == null) {
            resolved = withContext(Dispatchers.IO) { action.label(context) }
            resolved?.let { cache[action] = it }
        }
    }
    return resolved
}
