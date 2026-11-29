package com.galaxybuds.client.state

import android.app.Application
import android.content.ComponentName
import android.content.pm.ApplicationInfo
import android.service.notification.NotificationListenerService
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

@Immutable
data class AppInfo(
    val packageName: String,
    val label: String,
    val policy: Int,
    val isSystem: Boolean,
    /** Pinned BCP-47 language, or null to detect each message. */
    val languageOverride: String? = null,
)

class NotificationViewModel(application: Application) : AndroidViewModel(application) {
    private val pm = application.packageManager
    
    private val _allApps = MutableStateFlow<List<AppInfo>>(emptyList())
    private val _searchQuery = MutableStateFlow("")
    private val _isLoading = MutableStateFlow(value = false)
    private val _masterEnabled = MutableStateFlow(PreferencesStore.isNotificationListenerEnabled)
    private val _readWhileUsingPhone = MutableStateFlow(PreferencesStore.readWhileUsingPhone)
    private val _detectLanguage = MutableStateFlow(PreferencesStore.detectNotificationLanguage)
    
    val isLoading: StateFlow<Boolean> = _isLoading
    val masterEnabled: StateFlow<Boolean> = _masterEnabled
    val readWhileUsingPhone: StateFlow<Boolean> = _readWhileUsingPhone
    val detectLanguage: StateFlow<Boolean> = _detectLanguage
    val searchQuery: StateFlow<String> = _searchQuery
    
    val filteredApps: StateFlow<List<AppInfo>> = combine(_allApps, _searchQuery) { apps, query ->
        if (query.isBlank()) {
            apps
        } else {
            apps.filter { it.label.contains(query, ignoreCase = true) || it.packageName.contains(query, ignoreCase = true) }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun loadApps() {
        if (_isLoading.value) return
        
        viewModelScope.launch {
            _isLoading.value = true
            val apps = withContext(Dispatchers.IO) {
                pm.getInstalledApplications(0) // No GET_META_DATA
                    .asSequence()
                    .filter { ((it.flags and ApplicationInfo.FLAG_SYSTEM) == 0) || it.packageName == "com.google.android.gm" }
                    .map {
                        AppInfo(
                            it.packageName,
                            pm.getApplicationLabel(it).toString(),
                            PreferencesStore.getNotificationPolicy(it.packageName, 0),
                            ((it.flags and ApplicationInfo.FLAG_SYSTEM) != 0),
                            PreferencesStore.getNotificationLanguageOverride(it.packageName),
                        )
                    }
                    .sortedBy { it.label }
                    .toList()
            }
            _allApps.value = apps
            _isLoading.value = false
        }
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun setMasterEnabled(enabled: Boolean) {
        _masterEnabled.value = enabled
        PreferencesStore.isNotificationListenerEnabled = enabled
        
        if (enabled) {
            // Re-bind the service if possible
            try {
                NotificationListenerService.requestRebind(
                    ComponentName(getApplication(), "com.galaxybuds.client.notify.NotificationListener")
                )
            } catch (_: Exception) {
                // ignore
            }
        }
    }

    fun setReadWhileUsingPhone(enabled: Boolean) {
        _readWhileUsingPhone.value = enabled
        PreferencesStore.readWhileUsingPhone = enabled
    }

    fun setDetectLanguage(enabled: Boolean) {
        _detectLanguage.value = enabled
        PreferencesStore.detectNotificationLanguage = enabled
    }

    fun updateAppPolicy(packageName: String, newPolicy: Int) {
        PreferencesStore.setNotificationPolicy(packageName, newPolicy)
        _allApps.value = _allApps.value.map {
            if (it.packageName == packageName) it.copy(policy = newPolicy) else it
        }
    }

    /** Pass null to clear the pin and go back to automatic detection. */
    fun updateAppLanguage(packageName: String, languageTag: String?) {
        PreferencesStore.setNotificationLanguageOverride(packageName, languageTag)
        _allApps.value = _allApps.value.map {
            if (it.packageName == packageName) it.copy(languageOverride = languageTag) else it
        }
    }

    fun toggleAllFiltered(enable: Boolean) {
        val filtered = filteredApps.value
        val newPolicy = if (enable) 1 else 0
        val targets = filtered.map { it.packageName }.toSet()
        // One write for the whole batch rather than one per matched app.
        PreferencesStore.setNotificationPolicies { it.putAll(targets.associateWith { newPolicy }) }
        _allApps.value = _allApps.value.map { app ->
            if (app.packageName in targets) app.copy(policy = newPolicy) else app
        }
    }

    private val _icons = MutableStateFlow<Map<String, ImageBitmap>>(emptyMap())
    val icons: StateFlow<Map<String, ImageBitmap>> = _icons.asStateFlow()

    private val _loadingIcons = ConcurrentHashMap.newKeySet<String>()

    /** Packages the PackageManager has no icon for; never retried. */
    private val _unavailableIcons = ConcurrentHashMap.newKeySet<String>()

    /** Rows draw icons at 40dp; rasterising at that size avoids huge bitmaps. */
    private val iconSizePx =
        (ICON_DP * getApplication<Application>().resources.displayMetrics.density).toInt()
            .coerceAtLeast(48)

    /**
     * Returns the cached icon, kicking off a load on first request.
     *
     * The result lands in [icons], which the screen collects, so the row that
     * asked for it recomposes as soon as it arrives. The previous version kept
     * icons in this map only, so nothing invalidated composition and an icon
     * stayed blank until an unrelated scroll recycled the row.
     */
    fun iconFor(packageName: String): ImageBitmap? {
        _icons.value[packageName]?.let { return it }
        if (packageName in _unavailableIcons) return null
        if (_loadingIcons.add(packageName)) {
            viewModelScope.launch(Dispatchers.IO) {
                val icon = try {
                    pm.getApplicationIcon(packageName)
                        .toBitmap(width = iconSizePx, height = iconSizePx)
                        .asImageBitmap()
                } catch (_: Exception) {
                    null
                } finally {
                    _loadingIcons.remove(packageName)
                }
                if (icon != null) {
                    // Atomic update: several icons finish loading concurrently.
                    _icons.update { it + (packageName to icon) }
                } else {
                    _unavailableIcons.add(packageName)
                }
            }
        }
        return null
    }

    private companion object {
        const val ICON_DP = 40
    }
}
