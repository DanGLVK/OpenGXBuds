package com.galaxybuds.client.ui

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExpandedFullScreenSearchBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SearchBarDefaults
import androidx.compose.material3.SearchBarValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.rememberSearchBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.galaxybuds.client.R
import com.galaxybuds.client.notify.NotificationLanguages
import com.galaxybuds.client.notify.NotificationTest
import com.galaxybuds.client.state.AppInfo
import com.galaxybuds.client.state.NotificationViewModel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationSettingsScreen(
    onBack: () -> Unit,
    viewModel: NotificationViewModel = viewModel(),
) {
    val context = LocalContext.current
    val apps by viewModel.filteredApps.collectAsStateWithLifecycle()
    val isLoading by viewModel.isLoading.collectAsStateWithLifecycle()
    val masterEnabled by viewModel.masterEnabled.collectAsStateWithLifecycle()
    val readWhileUsingPhone by viewModel.readWhileUsingPhone.collectAsStateWithLifecycle()
    val detectLanguage by viewModel.detectLanguage.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val icons by viewModel.icons.collectAsStateWithLifecycle()
    
    val allEnabled = remember(apps) { apps.isNotEmpty() && apps.all { it.policy > 0 } }

    var expandedPackageName by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val searchTextState = rememberTextFieldState(initialText = searchQuery)
    val searchBarState = rememberSearchBarState(initialValue = SearchBarValue.Collapsed)
    var isSearchActive by rememberSaveable { mutableStateOf(value = false) }

    LaunchedEffect(searchTextState) {
        snapshotFlow { searchTextState.text.toString() }
            .distinctUntilChanged()
            .collect { viewModel.setSearchQuery(it) }
    }

    LaunchedEffect(isSearchActive) {
        if (isSearchActive) searchBarState.animateToExpanded()
        else searchBarState.animateToCollapsed()
    }

    /** Leaving search always drops the filter, so no stale query survives. */
    fun closeSearch() {
        isSearchActive = false
        searchTextState.clearText()
        viewModel.setSearchQuery("")
        scope.launch { searchBarState.animateToCollapsed() }
    }
    
    var isPermissionEnabled by remember {
        mutableStateOf(NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName))
    }

    var showTestDialog by remember { mutableStateOf(false) }
    var pendingTestMessage by remember { mutableStateOf<String?>(null) }

    fun notificationsDisabledToast() {
        Toast.makeText(context, R.string.notifications_disabled_for_app, Toast.LENGTH_LONG).show()
    }

    fun postTestNotification(message: String) {
        val error = NotificationTest.post(context, message)
        NotificationTest.report(
            context,
            if (error == null) context.getString(R.string.test_notification_posted)
            else context.getString(R.string.test_notification_failed, error),
            error != null,
        )
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        val message = pendingTestMessage
        pendingTestMessage = null
        if (granted && message != null && NotificationManagerCompat.from(context).areNotificationsEnabled()) {
            postTestNotification(message)
        } else {
            notificationsDisabledToast()
        }
    }

    // The test reads a real notification, so it needs the same permission the
    // notification shade needs (API 33+).
    val runReadingTest: (String) -> Unit = { message ->
        val hasPermission = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED

        when {
            !hasPermission -> {
                pendingTestMessage = message
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
            NotificationManagerCompat.from(context).areNotificationsEnabled() -> {
                postTestNotification(message)
            }
            else -> notificationsDisabledToast()
        }
    }

    // Refresh permission status when app returns to foreground
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                isPermissionEnabled = NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // Leaving the screen must not leave a filter behind: the ViewModel outlives
    // this composable, so the query would still be applied on the next visit and
    // the list would look inexplicably empty. Keep it across config changes.
    DisposableEffect(viewModel) {
        onDispose {
            val changingConfig = (context as? Activity)?.isChangingConfigurations == true
            if (!changingConfig) viewModel.setSearchQuery("")
        }
    }

    // A restored "search open" flag must not outlive its query.
    LaunchedEffect(Unit) {
        if (searchQuery.isBlank()) isSearchActive = false
    }

    LaunchedEffect(isPermissionEnabled) {
        if (isPermissionEnabled) {
            viewModel.loadApps()
        }
    }

    Scaffold(
        contentWindowInsets = BodyWindowInsets,
        topBar = {
            if (!isSearchActive) {
                TopAppBar(
                    title = { Text(stringResource(R.string.notifications)) },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                        }
                    },
                    actions = {
                        if (isPermissionEnabled) {
                            IconButton(onClick = { isSearchActive = true }) {
                                Icon(Icons.Default.Search, contentDescription = stringResource(R.string.search))
                            }
                        }
                    },
                )
            }
        }
    ) { paddingValues ->
        if (!isPermissionEnabled) {
            Column(
                modifier = Modifier.padding(paddingValues).fillMaxSize().padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(Icons.Default.Notifications, contentDescription = null, modifier = Modifier.size(64.dp), tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.height(24.dp))
                Text(stringResource(R.string.notification_access_title), style = MaterialTheme.typography.headlineMedium)
                Spacer(Modifier.height(8.dp))
                Text(
                    stringResource(R.string.notification_access_desc),
                    style = MaterialTheme.typography.bodyLarge,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(32.dp))
                Button(
                    onClick = {
                        val intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                            intent.putExtra(
                                Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME,
                                android.content.ComponentName(context, "com.galaxybuds.client.notify.NotificationListener").flattenToString()
                            )
                        }
                        val _ = runCatching { context.startActivity(intent) }
                    }
                ) {
                    Text(stringResource(R.string.open_settings))
                }
            }
        } else {
            Column(modifier = Modifier.padding(paddingValues).fillMaxSize()) {
                if (isSearchActive) {
                    ExpandedFullScreenSearchBar(
                        state = searchBarState,
                        inputField = {
                            SearchBarDefaults.InputField(
                                textFieldState = searchTextState,
                                searchBarState = searchBarState,
                                onSearch = { closeSearch() },
                                placeholder = { Text(stringResource(R.string.search)) },
                                leadingIcon = {
                                    IconButton(onClick = { closeSearch() }) {
                                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                                    }
                                },
                                trailingIcon = {
                                    if (searchTextState.text.isNotEmpty()) {
                                        IconButton(onClick = {
                                            searchTextState.clearText()
                                            viewModel.setSearchQuery("")
                                        }) {
                                            Icon(Icons.Default.Close, contentDescription = stringResource(R.string.clear))
                                        }
                                    }
                                }
                            )
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        AppList(
                            apps = apps,
                            isLoading = isLoading,
                            hasQuery = searchQuery.isNotBlank(),
                            allEnabled = allEnabled,
                            masterEnabled = masterEnabled,
                            readWhileUsingPhone = readWhileUsingPhone,
                            expandedPackageName = expandedPackageName,
                            onToggleAll = viewModel::toggleAllFiltered,
                            onPolicyChange = viewModel::updateAppPolicy,
                            onLanguageChange = viewModel::updateAppLanguage,
                            onExpandToggle = { pkg -> expandedPackageName = if (expandedPackageName == pkg) null else pkg },
                            icons = icons,
                            onRequestIcon = viewModel::iconFor,
                        )
                    }
                }

                if (isLoading) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                } else if (!isSearchActive) {
                    AppList(
                        apps = apps,
                        isLoading = isLoading,
                        hasQuery = searchQuery.isNotBlank(),
                        allEnabled = allEnabled,
                        masterEnabled = masterEnabled,
                        readWhileUsingPhone = readWhileUsingPhone,
                        expandedPackageName = expandedPackageName,
                        onToggleAll = viewModel::toggleAllFiltered,
                        onPolicyChange = viewModel::updateAppPolicy,
                        onLanguageChange = viewModel::updateAppLanguage,
                        onExpandToggle = { pkg -> expandedPackageName = if (expandedPackageName == pkg) null else pkg },
                        icons = icons,
                        onRequestIcon = viewModel::iconFor,
                        header = {
                            SettingsGroup {
                                SettingRow(
                                    title = stringResource(R.string.notifications),
                                    hasSwitch = true,
                                    checked = masterEnabled,
                                    onCheckedChange = { enabled ->
                                        viewModel.setMasterEnabled(enabled)
                                    },
                                )
                                HorizontalDivider(modifier = Modifier.padding(start = 16.dp))
                                SettingRow(
                                    title = stringResource(R.string.read_while_using_phone),
                                    subtitle = stringResource(R.string.read_while_using_phone_desc),
                                    hasSwitch = true,
                                    checked = readWhileUsingPhone,
                                    enabled = masterEnabled,
                                    onCheckedChange = { viewModel.setReadWhileUsingPhone(it) },
                                )
                                HorizontalDivider(modifier = Modifier.padding(start = 16.dp))
                                SettingRow(
                                    title = stringResource(R.string.multilingual_notifications),
                                    subtitle = stringResource(R.string.multilingual_notifications_desc),
                                    hasSwitch = true,
                                    checked = detectLanguage,
                                    enabled = masterEnabled,
                                    onCheckedChange = { viewModel.setDetectLanguage(it) },
                                )
                                HorizontalDivider(modifier = Modifier.padding(start = 16.dp))
                                SettingRow(
                                    title = stringResource(R.string.test_reading),
                                    subtitle = stringResource(R.string.test_reading_desc),
                                    enabled = masterEnabled,
                                    onClick = { showTestDialog = true }
                                )
                            }
                            Spacer(Modifier.height(16.dp))
                        }
                    )
                }
            }
        }
    }

    if (showTestDialog) {
        TestReadingDialog(
            onDismiss = { showTestDialog = false },
            onRead = { message ->
                showTestDialog = false
                val trimmed = message.trim()
                if (trimmed.isNotEmpty()) runReadingTest(trimmed)
            }
        )
    }
}

@Composable
private fun TestReadingDialog(
    onDismiss: () -> Unit,
    onRead: (String) -> Unit,
) {
    val messageState = rememberTextFieldState()
    val hasMessage = messageState.text.isNotBlank()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.test_reading)) },
        text = {
            OutlinedTextField(
                state = messageState,
                label = { Text(stringResource(R.string.test_message_hint)) },
                lineLimits = TextFieldLineLimits.MultiLine(minHeightInLines = 3, maxHeightInLines = 6),
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            TextButton(
                onClick = { onRead(messageState.text.toString()) },
                enabled = hasMessage
            ) {
                Text(stringResource(R.string.read_aloud))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}

@Composable
fun AppList(
    apps: List<AppInfo>,
    isLoading: Boolean,
    hasQuery: Boolean,
    allEnabled: Boolean,
    masterEnabled: Boolean,
    readWhileUsingPhone: Boolean,
    expandedPackageName: String?,
    onToggleAll: (Boolean) -> Unit,
    onPolicyChange: (String, Int) -> Unit,
    onLanguageChange: (String, String?) -> Unit,
    onExpandToggle: (String) -> Unit,
    icons: Map<String, ImageBitmap>,
    onRequestIcon: (String) -> Unit,
    header: @Composable () -> Unit = {}
) {
    if (apps.isEmpty() && !isLoading) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                stringResource(R.string.no_apps_found),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    } else {
        LazyColumn(modifier = Modifier.fillMaxSize()) {
            item {
                Spacer(Modifier.height(16.dp))
                header()
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (hasQuery) stringResource(R.string.search_results)
                        else stringResource(R.string.all_apps),
                        style = MaterialTheme.typography.titleSmall
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.allow_all), style = MaterialTheme.typography.bodyMedium)
                        Spacer(Modifier.width(8.dp))
                        Switch(
                            checked = allEnabled,
                            onCheckedChange = { onToggleAll(it) },
                            enabled = masterEnabled && apps.isNotEmpty()
                        )
                    }
                }
            }

            items(apps, key = { it.packageName }) { app ->
                val icon = icons[app.packageName]
                LaunchedEffect(app.packageName, icon) {
                    if (icon == null) onRequestIcon(app.packageName)
                }
                AppSettingItem(
                    app = app,
                    icon = icon,
                    enabled = masterEnabled,
                    readWhileUsingPhone = readWhileUsingPhone,
                    isExpanded = expandedPackageName == app.packageName,
                    onPolicyChange = onPolicyChange,
                    onLanguageChange = onLanguageChange,
                    onExpandToggle = { onExpandToggle(app.packageName) }
                )
            }
            
            item {
                Spacer(Modifier.height(16.dp))
                // The list runs behind the transparent navigation bar.
                NavigationBarSpacer()
            }
        }
    }
}

@Composable
fun AppSettingItem(
    app: AppInfo,
    icon: ImageBitmap?,
    enabled: Boolean,
    readWhileUsingPhone: Boolean,
    isExpanded: Boolean,
    onPolicyChange: (String, Int) -> Unit,
    onLanguageChange: (String, String?) -> Unit,
    onExpandToggle: () -> Unit
) {
    
    val actualReading = (enabled && app.policy > 0)
    val suppressedByPhoneUse = (actualReading && !readWhileUsingPhone)
    var showLanguagePicker by remember { mutableStateOf(false) }
    val languageLabel = app.languageOverride?.let(NotificationLanguages::displayName)
        ?: stringResource(R.string.app_language_auto)

    SettingsGroup(
        modifier = Modifier.padding(vertical = 4.dp).animateContentSize(),
        enabled = enabled
    ) {
        ListItem(
            modifier = Modifier.clickable(enabled = enabled) { onExpandToggle() },
            leadingContent = {
                if (icon != null) {
                    Image(bitmap = icon, contentDescription = null, modifier = Modifier.size(40.dp))
                } else {
                    Box(modifier = Modifier.size(40.dp).background(Color.Gray.copy(alpha = 0.1f), CircleShape))
                }
            },
            trailingContent = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    VerticalDivider(
                        modifier = Modifier
                            .height(32.dp)
                            .padding(horizontal = 8.dp),
                        thickness = 1.dp,
                        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)
                    )
                    Switch(
                        checked = app.policy > 0,
                        onCheckedChange = { checked -> onPolicyChange(app.packageName, if (checked) 1 else 0) },
                        enabled = enabled
                    )
                }
            },
            supportingContent = {
                Column {
                    val policyText = when (app.policy) {
                        1 -> stringResource(R.string.read_summary)
                        2 -> stringResource(R.string.read_full)
                        else -> stringResource(R.string.not_reading)
                    }
                    Text(
                        text = policyText,
                        color = if (actualReading) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (suppressedByPhoneUse) {
                        Text(
                            text = stringResource(R.string.suppressed_by_phone_use),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            },
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            content = { Text(app.label) },
        )
        
        AnimatedVisibility(visible = isExpanded && enabled) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 56.dp, end = 16.dp, bottom = 16.dp)
            ) {
                Surface(
                    tonalElevation = 2.dp,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    Column {
                        SelectionRow(
                            label = stringResource(R.string.read_summary),
                            selected = app.policy == 1,
                            enabled = enabled && app.policy > 0,
                            onClick = { onPolicyChange(app.packageName, 1) }
                        )
                        HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), thickness = 0.5.dp)
                        SelectionRow(
                            label = stringResource(R.string.read_full),
                            selected = app.policy == 2,
                            enabled = enabled && app.policy > 0,
                            onClick = { onPolicyChange(app.packageName, 2) }
                        )
                        HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), thickness = 0.5.dp)
                        ListItem(
                            modifier = Modifier.clickable(enabled = enabled) { showLanguagePicker = true },
                            supportingContent = { Text(languageLabel) },
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            content = { Text(stringResource(R.string.app_language)) },
                        )
                    }
                }
            }
        }

        if (showLanguagePicker) {
            LanguagePickerDialog(
                selectedTag = app.languageOverride,
                onDismiss = { showLanguagePicker = false },
                onSelect = { tag ->
                    showLanguagePicker = false
                    onLanguageChange(app.packageName, tag)
                }
            )
        }
    }
}

@Composable
private fun LanguagePickerDialog(
    selectedTag: String?,
    onDismiss: () -> Unit,
    onSelect: (String?) -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.app_language)) },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                LanguageRow(
                    label = stringResource(R.string.app_language_auto),
                    selected = selectedTag == null,
                    onClick = { onSelect(null) }
                )
                NotificationLanguages.COMMON.forEach { option ->
                    HorizontalDivider(thickness = 0.5.dp)
                    LanguageRow(
                        label = option.label,
                        selected = option.tag == selectedTag,
                        onClick = { onSelect(option.tag) }
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}

@Composable
private fun LanguageRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    ListItem(
        modifier = Modifier.clickable(onClick = onClick),
        trailingContent = if (selected) {
            {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        } else null,
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        content = { Text(label) },
    )
}
