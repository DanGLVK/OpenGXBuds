package com.galaxybuds.client.ui

import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Accessibility
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.BluetoothDisabled
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Hearing
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.material3.adaptive.layout.AnimatedPane
import androidx.compose.material3.adaptive.layout.ListDetailPaneScaffoldRole
import androidx.compose.material3.adaptive.layout.ThreePaneScaffoldRole
import androidx.compose.material3.adaptive.layout.ThreePaneScaffoldValue
import androidx.compose.material3.adaptive.layout.calculatePaneScaffoldDirective
import androidx.compose.material3.adaptive.navigation3.ListDetailSceneStrategy
import androidx.compose.material3.adaptive.navigation3.rememberListDetailSceneStrategy
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.ui.NavDisplay
import com.galaxybuds.client.R
import com.galaxybuds.client.content.HelpRepository
import com.galaxybuds.client.core.NoiseControlMode
import com.galaxybuds.client.state.DeviceViewModel
import com.galaxybuds.client.state.PreferencesStore
import com.galaxybuds.client.ui.navigation.NavRoute
import com.galaxybuds.client.ui.navigation.Navigator
import com.galaxybuds.client.ui.navigation.rememberNavigationState
import com.galaxybuds.client.ui.navigation.toEntries
import kotlinx.coroutines.launch


@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3AdaptiveApi::class)
@Composable
fun MainScreen(viewModel: DeviceViewModel = viewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    val navigationState = rememberNavigationState(
        // Pinned once: a live read of the preference would swap the entire
        // back stack mid-session the next time the flag changed.
        startRoute = remember(Unit) { if (PreferencesStore.hasSelectedDevice) NavRoute.Main else NavRoute.Setup },
        topLevelRoutes = setOf(NavRoute.Setup, NavRoute.Main)
    )
    val navigator = remember { Navigator(navigationState) }

    val amoledTheme by viewModel.amoledTheme.collectAsStateWithLifecycle()
    val forceAdaptive by viewModel.forceAdaptive.collectAsStateWithLifecycle()
    val runInBackground by viewModel.keepInBackground.collectAsStateWithLifecycle()
    val renameState by viewModel.renameState.collectAsStateWithLifecycle()

    val windowAdaptiveInfo = currentWindowAdaptiveInfoV2()
    val directive = remember(windowAdaptiveInfo, forceAdaptive) {
        val base = calculatePaneScaffoldDirective(windowAdaptiveInfo)
        if (forceAdaptive) {
            base.copy(
                maxHorizontalPartitions = 2,
                horizontalPartitionSpacerSize = 0.dp,
                defaultPanePreferredWidth = 360.dp
            )
        } else {
            base.copy(horizontalPartitionSpacerSize = 0.dp)
        }
    }

    val isSinglePane = directive.maxHorizontalPartitions == 1
    val listDetailStrategy = rememberListDetailSceneStrategy<NavKey>(directive = directive)
    val sceneStrategies = remember(listDetailStrategy) { listOf(listDetailStrategy) }

    // Hoisted so the TweenSpec objects are not rebuilt on every recomposition.
    // The transition lambdas themselves stay inline: they are receiver-scoped to
    // AnimatedContentTransitionScope and cannot be stored as plain values.
    val fadeThrough = remember { tween<Float>(durationMillis = 400) }

    // In a split layout the list-detail scene renders every entry as a pane, so
    // NavDisplay's own back handling never fires there and the system finished
    // the activity instead of closing the open menu. Popping the stack here
    // covers both layouts; in a single pane NavDisplay is registered last and
    // still receives the event first, so this is only a fallback.
    val canGoBack = navigationState.backStacks[navigationState.topLevelRoute]
        ?.let { it.size > 1 } == true
    BackHandler(enabled = canGoBack) { navigator.goBack() }

    // Built once instead of on every status emission: rebuilding this provider
    // (and everything NavDisplay derives from it) churned decorated entries per
    // packet. The content lambdas read delegated state live — `state`,
    // `amoledTheme`, `forceAdaptive` and `runInBackground` are all `by`
    // delegates — while `isSinglePane` is a plain value, so it keys the remember.
    val entryProvider = remember(isSinglePane) {
        entryProvider<NavKey> {
        entry<NavRoute.Setup> {
            SetupFlowScreen(
                onFinished = { device ->
                    PreferencesStore.selectDevice(device.address, device.model.name, device.name)
                    navigator.navigate(NavRoute.Main)
                }
            )
        }

        entry<NavRoute.Main>(
            metadata = ListDetailSceneStrategy.listPane(
                // The split layout's detail pane is the settings list, shown as
                // a placeholder instead of a pushed entry. Pushing it put a
                // route in the back stack that only made sense while the window
                // was wide: shrinking to one pane left it there, and popping
                // back to it rendered a bare full-width list with no app bar,
                // cut off at the top of the window.
                detailPlaceholder = {
                    MainSettingsPane(
                        connected = state.connected,
                        touchpadLocked = state.touchpadLocked,
                        onTouchpadLockChange = { viewModel.setTouchpadLocked(it) },
                        navigator = navigator,
                        amoled = amoledTheme,
                        runInBackground = runInBackground,
                        onRunInBackgroundChange = { viewModel.setKeepInBackground(it) }
                    )
                }
            )
        ) {
            if (isSinglePane) {
                MainCombinedContent(
                    state = state,
                    viewModel = viewModel,
                    navigator = navigator,
                    amoledTheme = amoledTheme,
                    onAmoledThemeChange = { viewModel.setAmoledTheme(it) },
                    forceAdaptive = forceAdaptive,
                    onForceAdaptiveChange = { viewModel.setForceAdaptive(it) },
                    runInBackground = runInBackground,
                    onRunInBackgroundChange = { viewModel.setKeepInBackground(it) }
                )
            } else {
                MainHeader(
                    connected = state.connected,
                    deviceName = state.deviceName ?: state.model.displayName,
                    model = state.model,
                    deviceColor = state.deviceColor,
                    leftImage = state.leftImage,
                    rightImage = state.rightImage,
                    batteryL = state.batteryL,
                    batteryR = state.batteryR,
                    batteryCase = state.batteryCase,
                    batteryStale = state.batteryStale,
                    isLeftCharging = state.isLeftCharging,
                    isRightCharging = state.isRightCharging,
                    isCaseCharging = state.isCaseCharging,
                    noiseControlMode = state.noiseControlMode,
                    placementL = state.placementL,
                    placementR = state.placementR,
                    noiseControlsOneEarbud = state.noiseControlsOneEarbud,
                    ambientOneEarbud = state.ambientOneEarbud,
                    onNoiseControlModeChange = { viewModel.setNoiseControlMode(it) },
                    onRename = { viewModel.openRenameDialog() },
                    onDisconnect = { viewModel.disconnect() },
                    onConnect = { address, model, name -> viewModel.connectFull(address, model, name) },
                    navigator = navigator,
                    amoledTheme = amoledTheme,
                    onAmoledThemeChange = { viewModel.setAmoledTheme(it) },
                    forceAdaptive = forceAdaptive,
                    onForceAdaptiveChange = { viewModel.setForceAdaptive(it) },
                )
            }
        }

        entry<NavRoute.MainSettings>(
            metadata = ListDetailSceneStrategy.detailPane()
        ) {
            // Kept so a back stack restored from an older build still resolves;
            // nothing pushes this route any more (see the list pane placeholder).
            MainSettingsPane(
                connected = state.connected,
                touchpadLocked = state.touchpadLocked,
                onTouchpadLockChange = { viewModel.setTouchpadLocked(it) },
                navigator = navigator,
                amoled = amoledTheme,
                runInBackground = runInBackground,
                onRunInBackgroundChange = { viewModel.setKeepInBackground(it) }
            )
        }

        entry<NavRoute.SoundQuality>(metadata = ListDetailSceneStrategy.detailPane()) {
            SoundQualityScreen(
                onBack = { navigator.goBack() },
                onEqualizerClick = { navigator.navigate(NavRoute.Equalizer) },
                onFitTestClick = { navigator.navigate(NavRoute.FitTest) },
                viewModel = viewModel
            )
        }
        entry<NavRoute.Equalizer>(metadata = ListDetailSceneStrategy.detailPane()) {
            EqualizerScreen(onBack = { navigator.goBack() }, viewModel = viewModel)
        }
        entry<NavRoute.Touch>(metadata = ListDetailSceneStrategy.detailPane()) {
            TouchControlsScreen(
                onBack = { navigator.goBack() },
                onTouchHoldClick = { navigator.navigate(NavRoute.TouchDetail) },
                viewModel = viewModel
            )
        }
        entry<NavRoute.Advanced>(metadata = ListDetailSceneStrategy.detailPane()) {
            AdvancedFeaturesScreen(
                onBack = { navigator.goBack() },
                onNotificationsClick = { navigator.navigate(NavRoute.Notifications) },
                onLabsClick = { navigator.navigate(NavRoute.Labs) },
                viewModel = viewModel
            )
        }
        entry<NavRoute.Labs>(metadata = ListDetailSceneStrategy.detailPane()) {
            LabsScreen(onBack = { navigator.goBack() }, viewModel = viewModel)
        }
        entry<NavRoute.Notifications>(metadata = ListDetailSceneStrategy.detailPane()) {
            NotificationSettingsScreen(onBack = { navigator.goBack() })
        }
        entry<NavRoute.FindMyBuds>(metadata = ListDetailSceneStrategy.detailPane()) {
            FindMyBudsScreen(onBack = { navigator.goBack() }, viewModel = viewModel)
        }
        entry<NavRoute.FitTest>(metadata = ListDetailSceneStrategy.detailPane()) {
            FitTestScreen(onBack = { navigator.goBack() }, viewModel = viewModel)
        }
        entry<NavRoute.Connections>(metadata = ListDetailSceneStrategy.detailPane()) {
            ManageConnectionsScreen(onBack = { navigator.goBack() }, viewModel = viewModel)
        }
        entry<NavRoute.Accessibility>(metadata = ListDetailSceneStrategy.detailPane()) {
            AccessibilityScreen(
                onBack = { navigator.goBack() },
                onAmbientEnhancementsClick = { navigator.navigate(NavRoute.AmbientCustom) },
                onNoiseControlsOneEarbudClick = { navigator.navigate(NavRoute.NoiseControlsOneEarbud) },
                viewModel = viewModel
            )
        }
        entry<NavRoute.NoiseControlsOneEarbud>(metadata = ListDetailSceneStrategy.detailPane()) {
            NoiseControlsOneEarbudScreen(onBack = { navigator.goBack() }, viewModel = viewModel)
        }
        entry<NavRoute.AmbientCustom>(metadata = ListDetailSceneStrategy.detailPane()) {
            AmbientCustomScreen(onBack = { navigator.goBack() }, viewModel = viewModel)
        }
        entry<NavRoute.TouchDetail>(metadata = ListDetailSceneStrategy.detailPane()) {
            TouchHoldScreen(
                onBack = { navigator.goBack() },
                onCustomActionClick = { isLeft -> navigator.navigate(NavRoute.CustomAction(isLeft)) },
                viewModel = viewModel
            )
        }
        entry<NavRoute.CustomAction>(metadata = ListDetailSceneStrategy.detailPane()) { key ->
            CustomActionScreen(isLeft = key.isLeft, onBack = { navigator.goBack() }, viewModel = viewModel)
        }
        entry<NavRoute.About>(metadata = ListDetailSceneStrategy.detailPane()) {
            AboutEarbudsScreen(
                onBack = { navigator.goBack() },
                onBatteryInfoClick = { navigator.navigate(NavRoute.BatteryInfo) },
                onLegalInfoClick = { navigator.navigate(NavRoute.LegalInfo) },
                onTipsClick = { navigator.navigate(NavRoute.TipsAndManual) },
                viewModel = viewModel,
            )
        }
        entry<NavRoute.AboutApp>(metadata = ListDetailSceneStrategy.detailPane()) {
            AboutAppScreen(
                onBack = { navigator.goBack() },
                onLegalInfoClick = { navigator.navigate(NavRoute.LegalInfo) },
                onLogsClick = { navigator.navigate(NavRoute.Logs) },
            )
        }
        entry<NavRoute.Logs>(metadata = ListDetailSceneStrategy.detailPane()) {
            LogsScreen(onBack = { navigator.goBack() })
        }
        entry<NavRoute.LegalInfo>(metadata = ListDetailSceneStrategy.detailPane()) {
            LegalInfoScreen(onBack = { navigator.goBack() })
        }
        entry<NavRoute.BatteryInfo>(metadata = ListDetailSceneStrategy.detailPane()) {
            BatteryInfoScreen(onBack = { navigator.goBack() }, viewModel = viewModel)
        }
        entry<NavRoute.TipsAndManual>(metadata = ListDetailSceneStrategy.detailPane()) {
            TipsAndManualScreen(
                onBack = { navigator.goBack() },
                onChapterClick = { index -> navigator.navigate(NavRoute.ManualChapter(index)) },
                viewModel = viewModel,
            )
        }
        entry<NavRoute.ManualChapter>(metadata = ListDetailSceneStrategy.detailPane()) { key ->
            ManualChapterScreen(
                chapterIndex = key.index,
                onBack = { navigator.goBack() },
                viewModel = viewModel,
            )
        }
        entry<NavRoute.Search>(metadata = ListDetailSceneStrategy.detailPane()) {
            SearchScreen(
                onBack = { navigator.goBack() },
                onNavigate = { route -> navigator.navigate(route) },
                viewModel = viewModel
            )
        }
        }
    }

    com.galaxybuds.client.ui.theme.GalaxyBudsTheme(amoled = amoledTheme) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = if (amoledTheme) Color.Black else MaterialTheme.colorScheme.surface
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                NavDisplay(
                    entries = navigationState.toEntries(entryProvider),
                    onBack = { navigator.goBack() },
                    sceneStrategies = sceneStrategies,
                    transitionSpec = {
                        fadeIn(animationSpec = fadeThrough) togetherWith fadeOut(animationSpec = fadeThrough)
                    },
                    popTransitionSpec = {
                        fadeIn(animationSpec = fadeThrough) togetherWith fadeOut(animationSpec = fadeThrough)
                    },
                    predictivePopTransitionSpec = {
                        fadeIn(animationSpec = fadeThrough) togetherWith fadeOut(animationSpec = fadeThrough)
                    },
                )
                if (renameState.visible) {
                    RenameDialog(
                        state = renameState,
                        onSubmit = viewModel::submitRename,
                        onCancel = { viewModel.cancelRename() },
                        onSuccessDismiss = { viewModel.cancelRename(completed = true) },
                    )
                }
            }
        }
    }
}

/**
 * Cross-fade for the hero content that would otherwise slide behind the
 * transparent app bar.
 *
 * The app bar draws nothing, so anything reaching it has to get out of the way
 * on its own: the device name fades out as the bar's title fades in (which reads
 * as the name moving into the header), and the battery row fades out as it
 * approaches the bar. Element positions are measured instead of derived from a
 * fixed scroll offset, so this works in both the LazyColumn and the plain
 * scrolling Column, at any device size.
 */
@Stable
private class HeaderFade(private val windowPx: Float) {
    /** Hero element tops in window coordinates; NaN until measured. */
    val nameTop = mutableFloatStateOf(Float.NaN)
    val batteryTop = mutableFloatStateOf(Float.NaN)

    /** App bar bottom in window coordinates; NaN until it has been measured. */
    val barBottom = mutableFloatStateOf(Float.NaN)

    /** 0 while [top] is clear of the bar, 1 once it is under it. */
    fun progress(top: Float): Float {
        val bar = barBottom.floatValue
        if (top.isNaN() || bar.isNaN()) return 0f
        return ((windowPx - (top - bar)) / windowPx).coerceIn(0f, 1f)
    }

    fun nameProgress(): Float = progress(nameTop.floatValue)

    fun batteryProgress(): Float = progress(batteryTop.floatValue)
}

/** Shared duration for connected/disconnected UI transitions. */
private const val CONNECTION_TRANSITION_MS = 300

/** How far above the bar a fade starts, in dp. */
private val HEADER_FADE_WINDOW = 72.dp

/** Progress at which the hero title has completely faded out. */
private const val HERO_FADE_OUT_END = 0.7f

/** Progress at which the app bar title starts to appear. */
private const val HERO_FADE_IN_START = 0.35f

private fun Modifier.trackNameTop(fade: HeaderFade): Modifier =
    onGloballyPositioned { fade.nameTop.floatValue = it.positionInRoot().y }

private fun Modifier.trackBatteryTop(fade: HeaderFade): Modifier =
    onGloballyPositioned { fade.batteryTop.floatValue = it.positionInRoot().y }

private fun Modifier.trackAppBarBottom(fade: HeaderFade): Modifier =
    onGloballyPositioned {
        fade.barBottom.floatValue = it.positionInRoot().y + it.size.height
    }

/**
 * Fades the hero title out just before it slides under the app bar. The value is
 * read inside the draw block, so scrolling only invalidates drawing — it does not
 * recompose the list.
 */
private fun Modifier.heroTitleFade(fade: HeaderFade): Modifier =
    graphicsLayer {
        alpha = 1f - (fade.nameProgress() / HERO_FADE_OUT_END).coerceIn(0f, 1f)
    }

/** Fades the battery row out as it reaches the bar: the bar is see-through. */
private fun Modifier.batteryFade(fade: HeaderFade): Modifier =
    graphicsLayer {
        alpha = 1f - fade.batteryProgress()
    }

/** Fades the app bar title in as the hero one leaves, rising a few dp into place. */
private fun Modifier.appBarTitleFade(fade: HeaderFade): Modifier =
    graphicsLayer {
        val shown = ((fade.nameProgress() - HERO_FADE_IN_START) / (1f - HERO_FADE_IN_START))
            .coerceIn(0f, 1f)
        alpha = shown
        translationY = (1f - shown) * 6.dp.toPx()
    }

/**
 * Device name for the app bar. [collapse] is null when the hero does not show the
 * name at all (landscape), in which case the title is always visible.
 */
@Composable
private fun AppBarDeviceTitle(text: String, collapse: HeaderFade?) {
    val style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
    if (collapse == null) {
        AutoSizeText(text = text, style = style)
        return
    }

    // Only flips twice per scroll. Alpha alone would leave the hidden title in
    // the semantics tree, so a screen reader would read the name twice.
    val announced by remember(collapse) {
        derivedStateOf { collapse.nameProgress() > HERO_FADE_IN_START }
    }
    Box(
        modifier = Modifier
            .appBarTitleFade(collapse)
            .then(if (announced) Modifier else Modifier.clearAndSetSemantics {})
    ) {
        AutoSizeText(text = text, style = style)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainHeader(
    connected: Boolean,
    deviceName: String,
    model: com.galaxybuds.client.core.Models,
    deviceColor: Int,
    leftImage: String?,
    rightImage: String?,
    batteryL: Int?,
    batteryR: Int?,
    batteryCase: Int?,
    batteryStale: Boolean,
    isLeftCharging: Boolean,
    isRightCharging: Boolean,
    isCaseCharging: Boolean,
    noiseControlMode: NoiseControlMode,
    placementL: com.galaxybuds.client.core.PlacementState,
    placementR: com.galaxybuds.client.core.PlacementState,
    noiseControlsOneEarbud: Boolean,
    ambientOneEarbud: Boolean,
    onNoiseControlModeChange: (NoiseControlMode) -> Unit,
    onRename: () -> Unit,
    onDisconnect: () -> Unit,
    onConnect: (String, com.galaxybuds.client.core.Models, String?) -> Unit,
    navigator: Navigator,
    amoledTheme: Boolean,
    onAmoledThemeChange: (Boolean) -> Unit,
    forceAdaptive: Boolean,
    onForceAdaptiveChange: (Boolean) -> Unit,
) {
    var showMenu by remember { mutableStateOf(false) }
    val sheetState = rememberModalBottomSheetState()
    val scope = rememberCoroutineScope()
    
    val headerColor = if (amoledTheme) Color.Black else MaterialTheme.colorScheme.surface

    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val density = LocalDensity.current
    val fade = remember(density) { HeaderFade(with(density) { HEADER_FADE_WINDOW.toPx() }) }
    // Landscape has no hero name, so the bar must keep its title.
    val collapse = if (isLandscape) null else fade
    val connectedAlpha by animateFloatAsState(
        targetValue = if (connected) 1f else 0.5f,
        animationSpec = tween(durationMillis = CONNECTION_TRANSITION_MS),
        label = "HeaderConnectedAlpha",
    )

    Scaffold(
        topBar = {
            TopAppBar(
                modifier = if (collapse != null) Modifier.trackAppBarBottom(collapse) else Modifier,
                title = { AppBarDeviceTitle(deviceName, collapse) },
                actions = {
                    IconButton(onClick = { navigator.navigate(NavRoute.Search) }) {
                        Icon(Icons.Default.Search, contentDescription = stringResource(R.string.search))
                    }
                    IconButton(onClick = { navigator.navigate(NavRoute.Setup) }) {
                        Icon(Icons.Default.Bluetooth, contentDescription = stringResource(R.string.select_device))
                    }
                    IconButton(onClick = { showMenu = true }) {
                        Icon(Icons.Default.MoreVert, contentDescription = stringResource(R.string.more_options))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    // The bar floats over the page: the background comes from the
                    // Scaffold, so the hero can travel into the header without a
                    // hard edge appearing behind it.
                    containerColor = Color.Transparent,
                    scrolledContainerColor = Color.Transparent,
                    titleContentColor = MaterialTheme.colorScheme.onSurface,
                )
            )
        },
        bottomBar = {
            BottomActionBar(
                onRename = onRename,
                onDisconnect = {
                    if (connected) onDisconnect()
                    else {
                        val address = PreferencesStore.deviceAddress
                        val modelName = PreferencesStore.deviceModel
                        val name = PreferencesStore.deviceName
                        if (address != null && modelName != null) {
                            val modelObj = com.galaxybuds.client.core.Models.entries.firstOrNull { it.name == modelName } ?: com.galaxybuds.client.core.Models.NULL
                            onConnect(address, modelObj, name)
                        }
                    }
                },
                onUnpair = {
                    val address = PreferencesStore.deviceAddress
                    onDisconnect()
                    if (address != null) PreferencesStore.forgetDevice(address)
                    else PreferencesStore.clearSelectedDevice()
                    navigator.navigate(NavRoute.Setup)
                },
                connected = connected
            )
        },
        containerColor = headerColor
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.height(16.dp))

            if (isLandscape) {
                // Landscape: art (left 40%) + battery (right 60%), name already in TopAppBar
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier.weight(0.4f),
                        contentAlignment = Alignment.Center
                    ) {
                        EarbudArt(
                            leftImage = leftImage,
                            rightImage = rightImage,
                            colorInt = if (deviceColor != 0) deviceColor else EarbudArtFallbackColor,
                            size = 80.dp,
                            modifier = Modifier.graphicsLayer { alpha = connectedAlpha },
                        )
                    }

                    Box(
                        modifier = Modifier.weight(0.6f),
                        contentAlignment = Alignment.Center
                    ) {
                        BatteryRow(
                            batteryL = batteryL,
                            batteryR = batteryR,
                            batteryCase = batteryCase,
                            stale = batteryStale,
                            isLeftCharging = isLeftCharging,
                            isRightCharging = isRightCharging,
                            isCaseCharging = isCaseCharging,
                            model = model,
                            connected = connected,
                            size = 60.dp,
                            maxItemsInEachRow = 2,
                            modifier = Modifier
                                .trackBatteryTop(fade)
                                .batteryFade(fade)
                        )
                    }
                }
            } else {
                // Portrait: large art on top, name below, battery unconstrained (L+R+Case flow in one row)
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    EarbudArt(
                        leftImage = leftImage,
                        rightImage = rightImage,
                        colorInt = if (deviceColor != 0) deviceColor else EarbudArtFallbackColor,
                        size = 200.dp,
                        modifier = Modifier.graphicsLayer { alpha = connectedAlpha },
                    )

                    Spacer(Modifier.height(16.dp))

                    Text(
                        text = deviceName,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(
                                if (collapse != null) {
                                    Modifier.trackNameTop(fade).heroTitleFade(fade)
                                } else {
                                    Modifier
                                }
                            ),
                        textAlign = TextAlign.Center
                    )

                    Spacer(Modifier.height(8.dp))

                    BatteryRow(
                        batteryL = batteryL,
                        batteryR = batteryR,
                        batteryCase = batteryCase,
                        stale = batteryStale,
                        isLeftCharging = isLeftCharging,
                        isRightCharging = isRightCharging,
                        isCaseCharging = isCaseCharging,
                        model = model,
                        connected = connected,
                        size = 80.dp,
                        modifier = Modifier
                            .trackBatteryTop(fade)
                            .batteryFade(fade)
                    )
                }
            }

            Spacer(Modifier.height(24.dp))

            val isBothBudsWorn = placementL == com.galaxybuds.client.core.PlacementState.Wearing && 
                                placementR == com.galaxybuds.client.core.PlacementState.Wearing

            NoiseControlCard(
                current = noiseControlMode,
                ancEnabled = connected && (isBothBudsWorn || noiseControlsOneEarbud),
                ambientEnabled = connected && (isBothBudsWorn || ambientOneEarbud),
                offEnabled = connected,
                onToggle = onNoiseControlModeChange,
                modifier = Modifier.graphicsLayer { alpha = connectedAlpha }
            )

            Spacer(Modifier.height(32.dp))
        }

        if (showMenu) {
            ModalBottomSheet(
                onDismissRequest = { showMenu = false },
                sheetState = sheetState,
                dragHandle = {
                    Box(
                        modifier = Modifier
                            .padding(vertical = 12.dp)
                            .size(32.dp, 4.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f))
                    )
                }
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 32.dp)
                ) {
                    if (PreferencesStore.isAdaptiveLayoutUnlocked) {
                        SettingRow(
                            icon = Icons.Default.Settings,
                            title = stringResource(R.string.force_adaptive_layout),
                            subtitle = stringResource(R.string.force_adaptive_layout_desc),
                            hasSwitch = true,
                            checked = forceAdaptive,
                            onCheckedChange = onForceAdaptiveChange,
                            onClick = { onForceAdaptiveChange(!forceAdaptive) }
                        )
                    }
                    SettingRow(
                        icon = Icons.Default.Lightbulb,
                        title = stringResource(R.string.amoled_theme),
                        hasSwitch = true,
                        checked = amoledTheme,
                        onCheckedChange = {
                            onAmoledThemeChange(it)
                            scope.launch {
                                sheetState.hide()
                                if (!sheetState.isVisible) showMenu = false
                            }
                        },
                        onClick = {
                            onAmoledThemeChange(!amoledTheme)
                            scope.launch {
                                sheetState.hide()
                                if (!sheetState.isVisible) showMenu = false
                            }
                        }
                    )
                    SettingRow(
                        icon = Icons.Default.Info,
                        title = stringResource(R.string.about_app),
                        onClick = {
                            showMenu = false
                            navigator.navigate(NavRoute.AboutApp)
                        }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainCombinedContent(
    state: DeviceViewModel.UiState,
    viewModel: DeviceViewModel,
    navigator: Navigator,
    amoledTheme: Boolean,
    onAmoledThemeChange: (Boolean) -> Unit,
    forceAdaptive: Boolean,
    onForceAdaptiveChange: (Boolean) -> Unit,
    runInBackground: Boolean,
    onRunInBackgroundChange: (Boolean) -> Unit
) {
    val scrollState = rememberLazyListState()
    var showMenu by remember { mutableStateOf(false) }
    val sheetState = rememberModalBottomSheetState()
    val scope = rememberCoroutineScope()
    
    val headerColor = if (amoledTheme) Color.Black else MaterialTheme.colorScheme.surface

    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val density = LocalDensity.current
    val fade = remember(density) { HeaderFade(with(density) { HEADER_FADE_WINDOW.toPx() }) }
    // Landscape has no hero name, so the bar must keep its title.
    val collapse = if (isLandscape) null else fade
    val connectedAlpha by animateFloatAsState(
        targetValue = if (state.connected) 1f else 0.5f,
        animationSpec = tween(durationMillis = CONNECTION_TRANSITION_MS),
        label = "CombinedConnectedAlpha",
    )

    Scaffold(
        topBar = {
            TopAppBar(
                modifier = if (collapse != null) Modifier.trackAppBarBottom(collapse) else Modifier,
                title = { AppBarDeviceTitle(state.deviceName ?: state.model.displayName, collapse) },
                actions = {
                    IconButton(onClick = { navigator.navigate(NavRoute.Search) }) {
                        Icon(Icons.Default.Search, contentDescription = stringResource(R.string.search))
                    }
                    IconButton(onClick = { navigator.navigate(NavRoute.Setup) }) {
                        Icon(Icons.Default.Bluetooth, contentDescription = stringResource(R.string.select_device))
                    }
                    IconButton(onClick = { showMenu = true }) {
                        Icon(Icons.Default.MoreVert, contentDescription = stringResource(R.string.more_options))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    // The bar floats over the page: the background comes from the
                    // Scaffold, so the hero can travel into the header without a
                    // hard edge appearing behind it.
                    containerColor = Color.Transparent,
                    scrolledContainerColor = Color.Transparent,
                    titleContentColor = MaterialTheme.colorScheme.onSurface,
                )
            )
        },
        bottomBar = {
            BottomActionBar(
                onRename = { viewModel.openRenameDialog() },
                onDisconnect = {
                    if (state.connected) viewModel.disconnect()
                    else {
                        val address = PreferencesStore.deviceAddress
                        val modelName = PreferencesStore.deviceModel
                        val name = PreferencesStore.deviceName
                        if (address != null && modelName != null) {
                            val model = com.galaxybuds.client.core.Models.entries.firstOrNull { it.name == modelName } ?: com.galaxybuds.client.core.Models.NULL
                            viewModel.connectFull(address, model, name)
                        }
                    }
                },
                onUnpair = {
                    val address = PreferencesStore.deviceAddress
                    viewModel.disconnect()
                    if (address != null) PreferencesStore.forgetDevice(address)
                    else PreferencesStore.clearSelectedDevice()
                    navigator.navigate(NavRoute.Setup)
                },
                connected = state.connected
            )
        },
        containerColor = headerColor
    ) { paddingValues ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            state = scrollState,
            horizontalAlignment = Alignment.CenterHorizontally,
            contentPadding = PaddingValues(
                top = paddingValues.calculateTopPadding(),
                bottom = paddingValues.calculateBottomPadding()
            )
        ) {
            item {
                Spacer(Modifier.height(16.dp))

                if (isLandscape) {
                    // Landscape: art (left 40%) + battery (right 60%), name already in TopAppBar
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier.weight(0.4f),
                            contentAlignment = Alignment.Center
                        ) {
                            EarbudArt(
                                state.leftImage,
                                state.rightImage,
                                colorInt = if (state.deviceColor != 0) state.deviceColor else EarbudArtFallbackColor,
                                size = 80.dp,
                                modifier = Modifier.graphicsLayer { alpha = connectedAlpha },
                            )
                        }

                        Box(
                            modifier = Modifier.weight(0.6f),
                            contentAlignment = Alignment.Center
                        ) {
                            BatteryRow(
                                batteryL = state.batteryL,
                                batteryR = state.batteryR,
                                batteryCase = state.batteryCase,
                                stale = state.batteryStale,
                                isLeftCharging = state.isLeftCharging,
                                isRightCharging = state.isRightCharging,
                                isCaseCharging = state.isCaseCharging,
                                model = state.model,
                                connected = state.connected,
                                size = 60.dp,
                                maxItemsInEachRow = 2,
                                modifier = Modifier
                                    .trackBatteryTop(fade)
                                    .batteryFade(fade)
                            )
                        }
                    }
                } else {
                    // Portrait: large art on top, name below, battery unconstrained (L+R+Case flow in one row)
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        EarbudArt(
                            state.leftImage,
                            state.rightImage,
                            colorInt = if (state.deviceColor != 0) state.deviceColor else EarbudArtFallbackColor,
                            size = 200.dp,
                            modifier = Modifier.graphicsLayer { alpha = connectedAlpha },
                        )

                        Spacer(Modifier.height(16.dp))

                        Text(
                            text = state.deviceName ?: state.model.displayName,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(
                                    if (collapse != null) {
                                        Modifier.trackNameTop(fade).heroTitleFade(fade)
                                    } else {
                                        Modifier
                                    }
                                ),
                            textAlign = TextAlign.Center
                        )

                        Spacer(Modifier.height(8.dp))

                        BatteryRow(
                            batteryL = state.batteryL,
                            batteryR = state.batteryR,
                            batteryCase = state.batteryCase,
                            stale = state.batteryStale,
                            isLeftCharging = state.isLeftCharging,
                            isRightCharging = state.isRightCharging,
                            isCaseCharging = state.isCaseCharging,
                            model = state.model,
                            connected = state.connected,
                            size = 80.dp,
                            modifier = Modifier
                                .trackBatteryTop(fade)
                                .batteryFade(fade)
                        )
                    }
                }
            }

            item {
                Spacer(Modifier.height(24.dp))

                val isBothBudsWorn = state.placementL == com.galaxybuds.client.core.PlacementState.Wearing && 
                                    state.placementR == com.galaxybuds.client.core.PlacementState.Wearing

                NoiseControlCard(
                    current = state.noiseControlMode,
                    ancEnabled = state.connected && (isBothBudsWorn || state.noiseControlsOneEarbud),
                    ambientEnabled = state.connected && (isBothBudsWorn || state.ambientOneEarbud),
                    offEnabled = state.connected,
                    onToggle = { viewModel.setNoiseControlMode(it) },
                    modifier = Modifier.graphicsLayer { alpha = connectedAlpha }
                )

                Spacer(Modifier.height(16.dp))

                MainSettingsList(
                    connected = state.connected,
                    touchpadLocked = state.touchpadLocked,
                    onTouchpadLockChange = { viewModel.setTouchpadLocked(it) },
                    navigator = navigator,
                    amoled = amoledTheme,
                    isScrollable = false, // Parent LazyColumn handles scrolling
                    runInBackground = runInBackground,
                    onRunInBackgroundChange = onRunInBackgroundChange
                )
            }
            item { Spacer(Modifier.height(32.dp)) }
        }

        if (state.connecting && !PreferencesStore.hasSelectedDevice) {
            Box(modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.5f)), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        }

        if (showMenu) {
            ModalBottomSheet(
                onDismissRequest = { showMenu = false },
                sheetState = sheetState,
                dragHandle = {
                    Box(
                        modifier = Modifier
                            .padding(vertical = 12.dp)
                            .size(32.dp, 4.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f))
                    )
                }
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 32.dp)
                ) {
                    if (PreferencesStore.isAdaptiveLayoutUnlocked) {
                        SettingRow(
                            icon = Icons.Default.Settings,
                            title = stringResource(R.string.force_adaptive_layout),
                            subtitle = stringResource(R.string.force_adaptive_layout_desc),
                            hasSwitch = true,
                            checked = forceAdaptive,
                            onCheckedChange = onForceAdaptiveChange,
                            onClick = { onForceAdaptiveChange(!forceAdaptive) }
                        )
                    }
                    SettingRow(
                        icon = Icons.Default.Lightbulb,
                        title = stringResource(R.string.amoled_theme),
                        hasSwitch = true,
                        checked = amoledTheme,
                        onCheckedChange = {
                            onAmoledThemeChange(it)
                            scope.launch {
                                sheetState.hide()
                                if (!sheetState.isVisible) showMenu = false
                            }
                        },
                        onClick = {
                            onAmoledThemeChange(!amoledTheme)
                            scope.launch {
                                sheetState.hide()
                                if (!sheetState.isVisible) showMenu = false
                            }
                        }
                    )
                    SettingRow(
                        icon = Icons.Default.Info,
                        title = stringResource(R.string.about_app),
                        onClick = {
                            showMenu = false
                            navigator.navigate(NavRoute.AboutApp)
                        }
                    )
                }
            }
        }
    }
}

private class RetainedValue<T>(var value: T?)

@Composable
private fun AnimatedBatterySlot(
    label: String,
    side: EarSide,
    value: Int?,
    isCharging: Boolean,
    model: com.galaxybuds.client.core.Models,
    size: androidx.compose.ui.unit.Dp,
) {
    // Keep the last non-null reading during the exit animation so the circle
    // fades out with its real percentage instead of flashing "—".
    val retained = remember { RetainedValue(value) }
    if (value != null) retained.value = value

    AnimatedVisibility(
        visible = value != null,
        enter = fadeIn(tween(CONNECTION_TRANSITION_MS)) +
            scaleIn(tween(CONNECTION_TRANSITION_MS), initialScale = 0.85f) +
            expandHorizontally(tween(CONNECTION_TRANSITION_MS), expandFrom = Alignment.CenterHorizontally),
        exit = fadeOut(tween(CONNECTION_TRANSITION_MS)) +
            scaleOut(tween(CONNECTION_TRANSITION_MS), targetScale = 0.85f) +
            shrinkHorizontally(tween(CONNECTION_TRANSITION_MS), shrinkTowards = Alignment.CenterHorizontally),
    ) {
        // Horizontal padding lives inside the animated slot rather than via
        // FlowRow spacedBy so the gap collapses smoothly with the circle.
        Box(modifier = Modifier.padding(horizontal = 8.dp)) {
            com.galaxybuds.client.ui.components.CircularBatteryIndicator(
                label = label,
                side = side,
                value = retained.value,
                isCharging = isCharging,
                model = model,
                size = size,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BatteryRow(
    batteryL: Int?,
    batteryR: Int?,
    batteryCase: Int?,
    isLeftCharging: Boolean,
    isRightCharging: Boolean,
    isCaseCharging: Boolean,
    model: com.galaxybuds.client.core.Models,
    connected: Boolean,
    size: androidx.compose.ui.unit.Dp,
    maxItemsInEachRow: Int = 3,
    /** True while the levels are the previous session's, not a fresh packet. */
    stale: Boolean = false,
    modifier: Modifier = Modifier
) {
    val rowAlpha by animateFloatAsState(
        targetValue = if (connected) (if (stale) 0.55f else 1f) else 0.4f,
        animationSpec = tween(durationMillis = CONNECTION_TRANSITION_MS),
        label = "BatteryRowAlpha",
    )
    FlowRow(
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize(animationSpec = tween(durationMillis = CONNECTION_TRANSITION_MS))
            .graphicsLayer { alpha = rowAlpha },
        horizontalArrangement = Arrangement.Center,
        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
        maxItemsInEachRow = maxItemsInEachRow
    ) {
        AnimatedBatterySlot(
            label = stringResource(R.string.left),
            side = EarSide.LEFT,
            value = batteryL,
            isCharging = isLeftCharging,
            model = model,
            size = size,
        )

        AnimatedBatterySlot(
            label = stringResource(R.string.right),
            side = EarSide.RIGHT,
            value = batteryR,
            isCharging = isRightCharging,
            model = model,
            size = size,
        )

        AnimatedBatterySlot(
            label = stringResource(R.string.case_label),
            side = EarSide.CASE,
            value = batteryCase,
            isCharging = isCaseCharging,
            model = model,
            size = size,
        )
    }
}

/**
 * The settings list as the split layout's detail pane.
 *
 * The pane has no app bar of its own (the list pane owns the header), so it has
 * to stay out of the system bars itself. Without the inset padding it began at
 * the very top of the window and its first row sat under the status bar.
 */
@Composable
private fun MainSettingsPane(
    connected: Boolean,
    touchpadLocked: Boolean,
    onTouchpadLockChange: (Boolean) -> Unit,
    navigator: Navigator,
    amoled: Boolean,
    runInBackground: Boolean,
    onRunInBackgroundChange: (Boolean) -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            // Top and bottom only: the pane is in the middle of the window in a
            // split layout, so the side cutout insets belong to the list pane.
            .windowInsetsPadding(
                WindowInsets.systemBars.only(WindowInsetsSides.Top + WindowInsetsSides.Bottom)
            )
    ) {
        MainSettingsList(
            connected = connected,
            touchpadLocked = touchpadLocked,
            onTouchpadLockChange = onTouchpadLockChange,
            navigator = navigator,
            amoled = amoled,
            isScrollable = true,
            runInBackground = runInBackground,
            onRunInBackgroundChange = onRunInBackgroundChange
        )
    }
}

@Composable
fun MainSettingsList(
    connected: Boolean,
    touchpadLocked: Boolean,
    onTouchpadLockChange: (Boolean) -> Unit,
    navigator: Navigator,
    amoled: Boolean = false,
    isScrollable: Boolean = true,
    runInBackground: Boolean = false,
    onRunInBackgroundChange: (Boolean) -> Unit = {}
) {
    val context = LocalContext.current
    // Guides are generated, not committed, so a clone built without them has
    // none and the entry would open an empty screen.
    val hasManuals = remember(context) { HelpRepository.hasManuals(context) }

    val modifier = (if (isScrollable) Modifier.fillMaxSize() else Modifier.fillMaxWidth())
        .background(if (amoled) Color.Black else Color.Transparent)

    val content = @Composable {
        Column(
            modifier = if (isScrollable) Modifier.fillMaxSize() else Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            SettingsGroup(enabled = connected) {
                SettingRow(
                    icon = Icons.AutoMirrored.Filled.VolumeUp,
                    title = stringResource(R.string.sound_quality),
                    enabled = connected,
                    onClick = { navigator.navigate(NavRoute.SoundQuality) }
                )
                HorizontalDivider(modifier = Modifier.padding(start = 56.dp))
                SettingRow(
                    icon = Icons.Default.Fingerprint,
                    title = stringResource(R.string.touch_controls),
                    hasSwitch = true,
                    checked = !touchpadLocked,
                    enabled = connected,
                    onCheckedChange = { onTouchpadLockChange(!it) },
                    onClick = { navigator.navigate(NavRoute.Touch) },
                    showVerticalDivider = true
                )
            }

            Spacer(Modifier.height(16.dp))

            SettingsGroup(enabled = connected) {
                SettingRow(
                    icon = Icons.Default.Refresh,
                    title = stringResource(R.string.manage_connections),
                    enabled = connected,
                    onClick = { navigator.navigate(NavRoute.Connections) }
                )
                HorizontalDivider(modifier = Modifier.padding(start = 56.dp))
                SettingRow(
                    icon = Icons.Default.Settings,
                    title = stringResource(R.string.advanced_features),
                    enabled = connected,
                    onClick = { navigator.navigate(NavRoute.Advanced) }
                )
            }

            Spacer(Modifier.height(16.dp))

            SettingsGroup(enabled = connected) {
                SettingRow(
                    icon = Icons.Default.Accessibility,
                    title = stringResource(R.string.accessibility),
                    enabled = connected,
                    onClick = { navigator.navigate(NavRoute.Accessibility) }
                )
            }

            Spacer(Modifier.height(16.dp))

            SettingsGroup(enabled = connected) {
                SettingRow(
                    icon = Icons.Default.Search,
                    title = stringResource(R.string.find_my_buds),
                    enabled = connected,
                    onClick = { navigator.navigate(NavRoute.FindMyBuds) }
                )
            }

            Spacer(Modifier.height(16.dp))

            SettingsGroup {
                SettingRow(
                    icon = Icons.Default.Bluetooth,
                    title = stringResource(R.string.run_in_background),
                    subtitle = stringResource(R.string.run_in_background_desc),
                    hasSwitch = true,
                    checked = runInBackground,
                    onCheckedChange = onRunInBackgroundChange,
                    onClick = { onRunInBackgroundChange(!runInBackground) }
                )
                HorizontalDivider(modifier = Modifier.padding(start = 56.dp))
                SettingRow(
                    icon = Icons.Default.Refresh,
                    title = stringResource(R.string.software_update),
                    subtitle = "(${stringResource(R.string.not_implemented)})",
                    enabled = false,
                    onClick = { /* TODO */ }
                )
                HorizontalDivider(modifier = Modifier.padding(start = 56.dp))
                if (hasManuals) {
                    SettingRow(
                        icon = Icons.Default.Lightbulb,
                        title = stringResource(R.string.user_manual),
                        onClick = { navigator.navigate(NavRoute.TipsAndManual) }
                    )
                    HorizontalDivider(modifier = Modifier.padding(start = 56.dp))
                }
                SettingRow(
                    icon = Icons.Default.Info,
                    title = stringResource(R.string.about_earbuds),
                    onClick = { navigator.navigate(NavRoute.About) }
                )
            }
            Spacer(Modifier.height(32.dp))
        }
    }

    if (isScrollable) {
        Box(modifier = modifier.verticalScroll(rememberScrollState())) {
            content()
        }
    } else {
        Box(modifier = modifier) {
            content()
        }
    }
}

@Composable
fun NoiseControlCard(
    current: NoiseControlMode,
    ancEnabled: Boolean,
    ambientEnabled: Boolean,
    offEnabled: Boolean,
    onToggle: (NoiseControlMode) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        horizontalAlignment = Alignment.Start
    ) {
        BoxWithConstraints(
            modifier = Modifier.fillMaxWidth()
        ) {
            val buttonWidth = (maxWidth - 16.dp) / 3

            // No fixed height here: each button draws its label under the tile,
            // and a 64 dp box clipped that label away completely. The track and
            // the highlight keep their own 64 dp, so the pill stays aligned with
            // the icons and the labels sit underneath.
            Box(modifier = Modifier.fillMaxWidth()) {
                // Adaptive has no button in this control, so it gets no highlight.
                // Mapping it to a negative offset previously slid the pill off the
                // left edge of the card.
                val selectedIndex = when (current) {
                    NoiseControlMode.Off -> 0
                    NoiseControlMode.AmbientSound -> 1
                    NoiseControlMode.NoiseReduction -> 2
                    NoiseControlMode.Adaptive -> -1
                }

                val highlightOffset by animateDpAsState(
                    targetValue = (buttonWidth + 8.dp) * selectedIndex.coerceAtLeast(0),
                    animationSpec = tween(durationMillis = 300),
                    label = "AncHighlightOffset",
                )
                val highlightAlpha by animateFloatAsState(
                    targetValue = if (selectedIndex >= 0) 1f else 0f,
                    animationSpec = tween(durationMillis = 300),
                    label = "AncHighlightAlpha",
                )

                Box(
                    modifier = Modifier
                        .offset { IntOffset(highlightOffset.roundToPx(), 0) }
                        .size(width = buttonWidth, height = 64.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.9f * highlightAlpha))
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    NoiseButton(
                        label = stringResource(R.string.noise_off),
                        icon = Icons.Default.BluetoothDisabled,
                        selected = current == NoiseControlMode.Off,
                        enabled = offEnabled,
                        onClick = { onToggle(NoiseControlMode.Off) },
                        modifier = Modifier.weight(1f)
                    )
                    NoiseButton(
                        label = stringResource(R.string.noise_ambient),
                        icon = Icons.AutoMirrored.Filled.VolumeUp,
                        selected = current == NoiseControlMode.AmbientSound,
                        enabled = ambientEnabled,
                        onClick = { onToggle(NoiseControlMode.AmbientSound) },
                        modifier = Modifier.weight(1f)
                    )
                    NoiseButton(
                        label = stringResource(R.string.noise_anc),
                        icon = Icons.Default.Hearing,
                        selected = current == NoiseControlMode.NoiseReduction,
                        enabled = ancEnabled,
                        onClick = { onToggle(NoiseControlMode.NoiseReduction) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
fun NoiseButton(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val buttonAlpha by animateFloatAsState(
        targetValue = if (enabled || selected) 1f else 0.4f,
        animationSpec = tween(durationMillis = CONNECTION_TRANSITION_MS),
        label = "NoiseButtonAlpha",
    )
    val tileBackground by animateColorAsState(
        targetValue = if (selected) Color.Transparent
        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.1f),
        animationSpec = tween(durationMillis = CONNECTION_TRANSITION_MS),
        label = "NoiseButtonBg",
    )
    val iconTint by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.onPrimary
        else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f),
        animationSpec = tween(durationMillis = CONNECTION_TRANSITION_MS),
        label = "NoiseButtonIconTint",
    )
    // One selectable node carrying the label, so TalkBack announces e.g.
    // "ANC, radio button, selected" instead of an unlabelled clickable.
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .graphicsLayer { alpha = buttonAlpha }
            // Bottom only: the tile must start flush with the highlight pill,
            // which is drawn at the row's top. A top inset pushed the 64 dp tile
            // 4 dp down and left every icon sitting low in the selected pill.
            .padding(bottom = 4.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
                .clip(RoundedCornerShape(12.dp))
                .drawBehind { drawRect(tileBackground) }
                // Keep the selectable ripple inside the tile: applying it to the
                // whole column highlighted the label text underneath as well.
                .selectable(
                    selected = selected,
                    enabled = enabled,
                    role = Role.RadioButton,
                    onClick = onClick,
                )
                .semantics { contentDescription = label },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(24.dp),
                tint = iconTint
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            textAlign = TextAlign.Center,
            maxLines = 2,
            lineHeight = 14.sp,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
