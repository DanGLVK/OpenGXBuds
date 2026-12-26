package com.galaxybuds.client.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.util.Log
import android.widget.RemoteViews
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.action.actionStartActivity
import androidx.glance.currentState
import androidx.glance.state.GlanceStateDefinition
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.glance.background
import androidx.glance.unit.ColorProvider
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.appwidget.cornerRadius
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import com.galaxybuds.client.MainActivity
import com.galaxybuds.client.R
import com.galaxybuds.client.bt.BluetoothManager
import com.galaxybuds.client.core.MsgId
import com.galaxybuds.client.core.Models
import com.galaxybuds.client.core.NoiseControlMode
import com.galaxybuds.client.core.SppMessage
import com.galaxybuds.client.protocol.encoders.LockTouchpadEncoder
import com.galaxybuds.client.state.PreferencesStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private val BUCKETS = setOf(
    DpSize(130.dp, 102.dp),
    DpSize(130.dp, 220.dp),
    DpSize(203.dp, 102.dp),
    DpSize(276.dp, 102.dp),
    DpSize(276.dp, 220.dp),
)

internal val WIDGET_MODES = listOf(
    NoiseControlMode.Off,
    NoiseControlMode.AmbientSound,
    NoiseControlMode.NoiseReduction,
)

internal val KEY_NOISE_MODE = ActionParameters.Key<String>("widget_noise_mode")
internal val WIDGET_REVISION_KEY = intPreferencesKey("widget_revision")

data class WidgetSnapshot(
    val connected: Boolean,
    val deviceName: String,
    val leftPct: Int,
    val rightPct: Int,
    val casePct: Int,
    val caseCharging: Boolean,
    val caseClosed: Boolean,
    val noiseMode: NoiseControlMode,
    val touchpadLocked: Boolean,
) {
    companion object {
        fun read(context: Context): WidgetSnapshot {
            val address = PreferencesStore.deviceAddress
            val connected = address != null && BluetoothManager.isConnected
            val model = PreferencesStore.deviceModel
                ?.let { name -> Models.entries.firstOrNull { it.name == name } }
                ?: Models.NULL
            val name = address?.let { PreferencesStore.getDeviceCache(it, "name") }
                ?: PreferencesStore.deviceName
                ?: model.displayName.takeIf { it.isNotBlank() && it != "Unknown" }
                ?: context.getString(R.string.app_name)
            if (address == null) {
                return WidgetSnapshot(false, name, 0, 0, 0, false, false, NoiseControlMode.Off, false)
            }
            val cache = { key: String -> PreferencesStore.getDeviceCache(address, key) }
            val mode = cache("ncMode")?.toIntOrNull()
                ?.let { ordinal -> NoiseControlMode.entries.getOrNull(ordinal) }
                ?: NoiseControlMode.Off
            return WidgetSnapshot(
                connected = connected,
                deviceName = name,
                leftPct = cache("battL")?.toIntOrNull()?.coerceIn(0, 100) ?: 0,
                rightPct = cache("battR")?.toIntOrNull()?.coerceIn(0, 100) ?: 0,
                casePct = cache("battCase")?.toIntOrNull()?.coerceIn(0, 100) ?: 0,
                caseCharging = cache("caseCharging")?.toBoolean() ?: false,
                caseClosed = cache("caseClosed")?.toBoolean() ?: false,
                noiseMode = mode,
                touchpadLocked = cache("touchpadLocked")?.toBoolean() ?: false,
            )
        }
    }
}

internal data class WidgetLabels(
    val left: String,
    val right: String,
    val case: String,
    val caseClosed: String,
    val connected: String,
    val disconnected: String,
    val tapConnect: String,
    val tapPair: String,
    val idle: String,
    val off: String,
    val ambient: String,
    val anc: String,
    val settings: String,
    val settingsLabel: String,
) {
    companion object {
        fun from(context: Context) = WidgetLabels(
            left = context.getString(R.string.left),
            right = context.getString(R.string.right),
            case = context.getString(R.string.widget_case),
            caseClosed = context.getString(R.string.widget_case_closed),
            connected = context.getString(R.string.connected),
            disconnected = context.getString(R.string.disconnected),
            tapConnect = context.getString(R.string.widget_tap_connect),
            tapPair = context.getString(R.string.widget_tap_pair),
            idle = context.getString(R.string.widget_idle),
            off = context.getString(R.string.noise_off),
            ambient = context.getString(R.string.noise_ambient),
            anc = context.getString(R.string.noise_anc),
            settings = context.getString(R.string.advanced_features),
            settingsLabel = context.getString(R.string.widget_settings_label),
        )
    }
}

class EarbudsControlWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = EarbudsControlWidget()
}

class EarbudsControlWidget : GlanceAppWidget() {
    override val stateDefinition: GlanceStateDefinition<*> = PreferencesGlanceStateDefinition
    override val sizeMode: SizeMode = SizeMode.Responsive(BUCKETS)

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideContent {
            val revision = currentState<Preferences>()[WIDGET_REVISION_KEY] ?: 0
            val snapshot = remember(revision) { WidgetSnapshot.read(context) }
            val labels = remember(revision) { WidgetLabels.from(context) }
            GlanceTheme {
                WidgetContent(snapshot, labels)
            }
        }
    }

    override fun onCompositionError(
        context: Context,
        glanceId: GlanceId,
        appWidgetId: Int,
        throwable: Throwable,
    ) {
        val fallback = RemoteViews(context.packageName, android.R.layout.simple_list_item_1).apply {
            setTextViewText(android.R.id.text1, context.getString(R.string.widget_name))
        }
        AppWidgetManager.getInstance(context).updateAppWidget(appWidgetId, fallback)
    }
}

class SetNoiseModeAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val mode = parameters[KEY_NOISE_MODE]
            ?.let { name -> NoiseControlMode.entries.firstOrNull { it.name == name } }
            ?: return
        if (WidgetActions.setNoiseMode(context, mode)) {
            EarbudsWidgetUpdater.updateInstalled(context)
        }
    }
}

class CycleNoiseModeAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val current = WidgetSnapshot.read(context).noiseMode
        val next = when (current) {
            NoiseControlMode.Off -> NoiseControlMode.AmbientSound
            NoiseControlMode.AmbientSound -> NoiseControlMode.NoiseReduction
            else -> NoiseControlMode.Off
        }
        if (WidgetActions.setNoiseMode(context, next)) {
            EarbudsWidgetUpdater.updateInstalled(context)
        }
    }
}

class ToggleTouchpadLockAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val current = WidgetSnapshot.read(context).touchpadLocked
        if (WidgetActions.setTouchpadLocked(context, !current)) {
            EarbudsWidgetUpdater.updateInstalled(context)
        }
    }
}

internal object WidgetActions {
    fun setNoiseMode(context: Context, mode: NoiseControlMode): Boolean {
        val address = PreferencesStore.deviceAddress ?: return openApp(context)
        val model = PreferencesStore.deviceModel
            ?.let { name -> Models.entries.firstOrNull { it.name == name } }
            ?: return openApp(context)
        if (!BluetoothManager.isConnected) return openApp(context)
        val sent = BluetoothManager.send(
            SppMessage(
                id = MsgId.NOISE_CONTROLS,
                payload = byteArrayOf(mode.v.toByte()),
                model = model,
            ).encode()
        )
        if (!sent) return openApp(context)
        PreferencesStore.setDeviceCache(address, "ncMode", mode.ordinal.toString())
        return true
    }

    fun setTouchpadLocked(context: Context, locked: Boolean): Boolean {
        val address = PreferencesStore.deviceAddress ?: return openApp(context)
        val model = PreferencesStore.deviceModel
            ?.let { name -> Models.entries.firstOrNull { it.name == name } }
            ?: return openApp(context)
        if (!BluetoothManager.isConnected) return openApp(context)
        val cache = { key: String -> PreferencesStore.getDeviceCache(address, key) }
        val encoder = LockTouchpadEncoder().apply {
            targetModel = model
            lockAll = locked
            tapOn = cache("tapOn")?.toBoolean() ?: true
            doubleTapOn = cache("dtapOn")?.toBoolean() ?: true
            tripleTapOn = cache("ttapOn")?.toBoolean() ?: true
            holdTapOn = cache("holdOn")?.toBoolean() ?: true
            doubleTapCallOn = cache("dtapCall")?.toBoolean() ?: false
            holdTapCallOn = cache("holdCall")?.toBoolean() ?: false
        }
        if (!BluetoothManager.send(encoder.encode().encode())) return openApp(context)
        PreferencesStore.setDeviceCache(address, "touchpadLocked", locked.toString())
        return true
    }

    private fun openApp(context: Context): Boolean {
        context.startActivity(
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        return false
    }
}

object EarbudsWidgetUpdater {
    private const val TAG = "WidgetUpdater"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val updateMutex = Mutex()

    @Volatile
    private var started = false

    @Volatile
    private var lastKey: String? = null

    /**
     * Start a process-wide connection observer. The background connection
     * service can connect or drop while no DeviceViewModel exists, so relying
     * only on ViewModel callbacks left home-screen widgets stuck on the cached
     * "disconnected" view.
     */
    fun start(context: Context) {
        if (started) return
        started = true
        val appContext = context.applicationContext
        scope.launch {
            BluetoothManager.connectionState.collect { connected ->
                refreshWithRetry(appContext, "connection=$connected")
            }
        }
    }

    /** Call after device state/cache changes; only updates installed widgets when the snapshot changed. */
    fun requestUpdate(context: Context) {
        val appContext = context.applicationContext
        scope.launch {
            refreshWithRetry(appContext, "state")
        }
    }

    private suspend fun refreshWithRetry(appContext: Context, reason: String) {
        var attempt = 1
        while (true) {
            try {
                refreshIfChanged(appContext)
                return
            } catch (t: Throwable) {
                // A transient Glance/WorkManager startup failure must not kill
                // the connection collector; otherwise later connects never
                // refresh the widget.
                Log.w(TAG, "refresh($reason) attempt $attempt failed", t)
                if (attempt >= 6) return
                delay(1000L * attempt)
                attempt++
            }
        }
    }

    private suspend fun refreshIfChanged(appContext: Context) {
        updateMutex.withLock {
            val snapshot = WidgetSnapshot.read(appContext)
            val key = snapshot.toString()
            if (key == lastKey) return@withLock
            Log.i(TAG, "Updating widgets: connected=${snapshot.connected} key=$key")
            updateInstalled(appContext)
            lastKey = key
        }
    }

    /** Refreshes every installed widget style after a state or action change. */
    suspend fun updateInstalled(context: Context) {
        val appContext = context.applicationContext
        val manager = GlanceAppWidgetManager(appContext)
        updateClass(appContext, manager, EarbudsControlWidget::class.java, EarbudsControlWidget())
        updateClass(appContext, manager, SamsungStyleBudsWidget::class.java, SamsungStyleBudsWidget())
    }

    private suspend fun updateClass(
        context: Context,
        manager: GlanceAppWidgetManager,
        widgetClass: Class<out GlanceAppWidget>,
        widget: GlanceAppWidget,
    ) {
        val ids = manager.getGlanceIds(widgetClass)
        for (glanceId in ids) {
            // Glance sessions keep the original provideContent lambda. Bumping
            // the revision read via currentState forces it to re-read the
            // fresh source snapshot instead of re-sending the first frame.
            updateAppWidgetState(context, glanceId) { prefs ->
                prefs[WIDGET_REVISION_KEY] = (prefs[WIDGET_REVISION_KEY] ?: 0) + 1
            }
            widget.update(context, glanceId)
        }
    }
}

@Composable
private fun WidgetContent(snapshot: WidgetSnapshot, labels: WidgetLabels) {
    val size = LocalSize.current
    val expanded = size.height >= 200.dp && size.width >= 240.dp
    val tile = size.height >= 200.dp && !expanded
    val wide = size.width >= 240.dp && !expanded && !tile
    val medium = size.width >= 180.dp && !expanded && !tile && !wide
    val radius = when {
        expanded || tile -> 28.dp
        wide || medium -> 26.dp
        else -> 24.dp
    }
    val root = GlanceModifier
        .fillMaxSize()
        .background(GlanceTheme.colors.widgetBackground)
        .cornerRadius(radius)

    when {
        !snapshot.connected -> DisconnectedContent(
            modifier = root.clickable(actionStartActivity<MainActivity>()),
            snapshot = snapshot,
            labels = labels,
            compact = !expanded && !tile,
        )
        expanded -> Expanded4x2Layout(root, snapshot, labels)
        tile -> Tile2x2Layout(root, snapshot, labels)
        wide -> Wide4x1Layout(root, snapshot, labels)
        medium -> Medium3x1Layout(root, snapshot, labels)
        else -> Compact2x1Layout(root, snapshot, labels)
    }
}

@Composable
private fun DisconnectedContent(
    modifier: GlanceModifier,
    snapshot: WidgetSnapshot,
    labels: WidgetLabels,
    compact: Boolean,
) {
    if (compact) {
        Row(
            modifier = modifier.padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = GlanceModifier.size(42.dp).background(GlanceTheme.colors.surfaceVariant).cornerRadius(21.dp),
                contentAlignment = Alignment.Center,
            ) {
                WIcon(R.drawable.widget_bluetooth, 20.dp, GlanceTheme.colors.onSurfaceVariant)
            }
            Spacer(GlanceModifier.width(12.dp))
            Column(horizontalAlignment = Alignment.Start) {
                WText(
                    text = if (snapshot.deviceName.isNotBlank()) snapshot.deviceName else labels.disconnected,
                    size = 13.sp,
                    weight = FontWeight.Bold,
                    color = GlanceTheme.colors.onSurface,
                )
                Spacer(GlanceModifier.height(2.dp))
                WText(labels.tapPair, 11.sp, GlanceTheme.colors.onSurfaceVariant)
            }
        }
    } else {
        Column(
            modifier = modifier.padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = GlanceModifier.size(52.dp).background(GlanceTheme.colors.surfaceVariant).cornerRadius(26.dp),
                contentAlignment = Alignment.Center,
            ) {
                WIcon(R.drawable.widget_bluetooth, 24.dp, GlanceTheme.colors.onSurfaceVariant)
            }
            Spacer(GlanceModifier.height(10.dp))
            WText(labels.disconnected, 15.sp, GlanceTheme.colors.onSurface, FontWeight.Bold)
            Spacer(GlanceModifier.height(2.dp))
            WText(labels.tapConnect, 11.sp, GlanceTheme.colors.onSurfaceVariant)
        }
    }
}

@Composable
private fun Compact2x1Layout(modifier: GlanceModifier, snapshot: WidgetSnapshot, labels: WidgetLabels) {
    val mode = snapshot.noiseMode
    val off = mode == NoiseControlMode.Off
    Column(modifier = modifier.padding(12.dp)) {
        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                WIcon(R.drawable.ic_earbud_left, 14.dp, batteryColor(snapshot.leftPct))
                Spacer(GlanceModifier.width(4.dp))
                WText("${snapshot.leftPct}%", 13.sp, batteryTextColor(snapshot.leftPct), FontWeight.Bold)
            }
            Spacer(GlanceModifier.defaultWeight())
            Spacer(GlanceModifier.width(1.dp).height(14.dp).background(GlanceTheme.colors.surfaceVariant))
            Spacer(GlanceModifier.defaultWeight())
            Row(verticalAlignment = Alignment.CenterVertically) {
                WText("${snapshot.rightPct}%", 13.sp, batteryTextColor(snapshot.rightPct), FontWeight.Bold)
                Spacer(GlanceModifier.width(4.dp))
                WIcon(R.drawable.ic_earbud_right, 14.dp, batteryColor(snapshot.rightPct))
            }
        }
        Spacer(GlanceModifier.defaultWeight())
        Row(
            modifier = GlanceModifier
                .fillMaxWidth()
                .height(54.dp)
                .background(if (off) GlanceTheme.colors.secondaryContainer else GlanceTheme.colors.primaryContainer)
                .cornerRadius(18.dp)
                .clickable(actionRunCallback<CycleNoiseModeAction>()),
            verticalAlignment = Alignment.CenterVertically,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val tint = if (off) GlanceTheme.colors.onSecondaryContainer else GlanceTheme.colors.onPrimaryContainer
            WIcon(noiseIcon(mode), 17.dp, tint)
            Spacer(GlanceModifier.width(8.dp))
            WText(
                text = if (snapshot.caseClosed) "${noiseLabel(mode, labels)} · ${labels.idle}" else noiseLabel(mode, labels),
                size = 13.sp,
                weight = FontWeight.Bold,
                color = tint,
            )
        }
    }
}

@Composable
private fun Tile2x2Layout(modifier: GlanceModifier, snapshot: WidgetSnapshot, labels: WidgetLabels) {
    Column(modifier = modifier.padding(14.dp)) {
        Column(
            modifier = GlanceModifier.fillMaxWidth().defaultWeight(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BatteryOrb(snapshot.leftPct, R.drawable.ic_earbud_left, labels.left)
                Spacer(GlanceModifier.width(14.dp))
                BatteryOrb(snapshot.rightPct, R.drawable.ic_earbud_right, labels.right)
            }
            Spacer(GlanceModifier.height(6.dp))
            CasePill(snapshot, labels.case, mini = true)
        }
        Spacer(GlanceModifier.height(6.dp))
        Column {
            WIDGET_MODES.forEach { mode ->
                val active = snapshot.noiseMode == mode
                Row(
                    modifier = GlanceModifier
                        .fillMaxWidth()
                        .height(38.dp)
                        .background(if (active) GlanceTheme.colors.primaryContainer else GlanceTheme.colors.surfaceVariant)
                        .cornerRadius(19.dp)
                        .clickable(actionRunCallback<SetNoiseModeAction>(actionParametersOf(KEY_NOISE_MODE to mode.name))),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    val tint = if (active) GlanceTheme.colors.onPrimaryContainer else GlanceTheme.colors.onSurfaceVariant
                    WIcon(noiseIcon(mode), 15.dp, tint)
                    Spacer(GlanceModifier.width(8.dp))
                    WText(noiseLabel(mode, labels), 12.sp, tint, FontWeight.Bold)
                }
                if (mode != WIDGET_MODES.last()) Spacer(GlanceModifier.height(6.dp))
            }
        }
    }
}

@Composable
private fun BatteryOrb(pct: Int, iconRes: Int, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = GlanceModifier.size(30.dp).background(GlanceTheme.colors.surfaceVariant).cornerRadius(15.dp),
            contentAlignment = Alignment.Center,
        ) {
            WIcon(iconRes, 17.dp, batteryColor(pct))
        }
        WText("$pct%", 12.sp, batteryTextColor(pct), FontWeight.Bold)
        WText(label.uppercase(), 8.sp, GlanceTheme.colors.onSurfaceVariant, FontWeight.Medium)
    }
}

@Composable
private fun CasePill(snapshot: WidgetSnapshot, caseLabel: String, mini: Boolean) {
    val low = snapshot.casePct < 20
    Row(
        modifier = GlanceModifier
            .height(22.dp)
            .background(if (low) GlanceTheme.colors.errorContainer else GlanceTheme.colors.secondaryContainer)
            .cornerRadius(11.dp)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val tint = if (low) GlanceTheme.colors.onErrorContainer else GlanceTheme.colors.onSecondaryContainer
        WIcon(R.drawable.ic_earbuds_case, if (mini) 12.dp else 14.dp, tint)
        Spacer(GlanceModifier.width(4.dp))
        WText("${snapshot.casePct}%", 11.sp, tint, FontWeight.Bold)
        if (snapshot.caseCharging) {
            Spacer(GlanceModifier.width(4.dp))
            WIcon(R.drawable.widget_bolt, 10.dp, GlanceTheme.colors.primary)
        } else if (!mini) {
            Spacer(GlanceModifier.width(4.dp))
            WText(caseLabel, 10.sp, tint)
        }
    }
}

@Composable
private fun Medium3x1Layout(modifier: GlanceModifier, snapshot: WidgetSnapshot, labels: WidgetLabels) {
    Row(
        modifier = modifier.padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = GlanceModifier.defaultWeight()) {
            BatteryLine(snapshot.leftPct, R.drawable.ic_earbud_left, "L")
            Spacer(GlanceModifier.height(10.dp))
            BatteryLine(snapshot.rightPct, R.drawable.ic_earbud_right, "R")
        }
        Spacer(GlanceModifier.width(10.dp))
        Row(
            modifier = GlanceModifier
                .background(GlanceTheme.colors.surfaceVariant)
                .cornerRadius(27.dp)
                .padding(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            WIDGET_MODES.forEach { mode ->
                val active = snapshot.noiseMode == mode
                val tint = if (active) GlanceTheme.colors.onPrimaryContainer else GlanceTheme.colors.onSurfaceVariant
                Box(
                    modifier = GlanceModifier
                        .width(46.dp)
                        .height(54.dp)
                        .background(if (active) GlanceTheme.colors.primaryContainer else GlanceTheme.colors.surfaceVariant)
                        .cornerRadius(27.dp)
                        .clickable(actionRunCallback<SetNoiseModeAction>(actionParametersOf(KEY_NOISE_MODE to mode.name))),
                    contentAlignment = Alignment.Center,
                ) {
                    WIcon(noiseIcon(mode), 20.dp, tint)
                }
                if (mode != WIDGET_MODES.last()) Spacer(GlanceModifier.width(4.dp))
            }
        }
    }
}

@Composable
private fun BatteryLine(pct: Int, iconRes: Int, label: String) {
    Column(modifier = GlanceModifier.fillMaxWidth()) {
        Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                WIcon(iconRes, 13.dp, batteryColor(pct))
                Spacer(GlanceModifier.width(3.dp))
                WText(label, 12.sp, GlanceTheme.colors.onSurfaceVariant, FontWeight.Bold)
            }
            Spacer(GlanceModifier.defaultWeight())
            WText("$pct%", 12.sp, batteryTextColor(pct), FontWeight.Bold)
        }
        Spacer(GlanceModifier.height(4.dp))
        ProgressBar(pct, batteryColor(pct), 5.dp, GlanceTheme.colors.surfaceVariant)
    }
}

@Composable
private fun Wide4x1Layout(modifier: GlanceModifier, snapshot: WidgetSnapshot, labels: WidgetLabels) {
    Row(
        modifier = modifier.padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(modifier = GlanceModifier.defaultWeight(), verticalAlignment = Alignment.CenterVertically) {
            WideBattery(snapshot.leftPct, R.drawable.ic_earbud_left, "L", false, GlanceModifier.defaultWeight())
            Spacer(GlanceModifier.width(6.dp))
            WideBattery(snapshot.rightPct, R.drawable.ic_earbud_right, "R", false, GlanceModifier.defaultWeight())
            Spacer(GlanceModifier.width(6.dp))
            WideBattery(snapshot.casePct, R.drawable.ic_earbuds_case, "C", snapshot.caseCharging, GlanceModifier.defaultWeight())
        }
        Spacer(GlanceModifier.width(8.dp))
        Row(
            modifier = GlanceModifier
                .background(GlanceTheme.colors.surfaceVariant)
                .cornerRadius(20.dp)
                .padding(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            WIDGET_MODES.forEach { mode ->
                val active = snapshot.noiseMode == mode
                val tint = if (active) GlanceTheme.colors.onPrimaryContainer else GlanceTheme.colors.onSurfaceVariant
                Column(
                    modifier = GlanceModifier
                        .width(48.dp)
                        .height(62.dp)
                        .background(if (active) GlanceTheme.colors.primaryContainer else GlanceTheme.colors.surfaceVariant)
                        .cornerRadius(16.dp)
                        .clickable(actionRunCallback<SetNoiseModeAction>(actionParametersOf(KEY_NOISE_MODE to mode.name))),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    WIcon(noiseIcon(mode), 17.dp, tint)
                    Spacer(GlanceModifier.height(4.dp))
                    WText(noiseShort(mode, labels), 11.sp, tint, FontWeight.Bold)
                }
                if (mode != WIDGET_MODES.last()) Spacer(GlanceModifier.width(3.dp))
            }
        }
    }
}

@Composable
private fun WideBattery(pct: Int, iconRes: Int, label: String, charging: Boolean, modifier: GlanceModifier) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            WIcon(iconRes, 14.dp, batteryColor(pct))
            if (charging) {
                Spacer(GlanceModifier.width(2.dp))
                WIcon(R.drawable.widget_bolt, 10.dp, GlanceTheme.colors.primary)
            }
        }
        Spacer(GlanceModifier.height(3.dp))
        WText("$pct%", 12.sp, batteryTextColor(pct), FontWeight.Bold)
        Spacer(GlanceModifier.height(4.dp))
        ProgressBar(pct, batteryColor(pct), 5.dp, GlanceTheme.colors.surfaceVariant)
        Spacer(GlanceModifier.height(2.dp))
        WText(label, 9.sp, GlanceTheme.colors.onSurfaceVariant, FontWeight.Medium)
    }
}

@Composable
private fun Expanded4x2Layout(modifier: GlanceModifier, snapshot: WidgetSnapshot, labels: WidgetLabels) {
    Column(modifier = modifier.padding(12.dp)) {
        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = GlanceModifier.defaultWeight()) {
                WText(snapshot.deviceName, 16.sp, GlanceTheme.colors.onSurface, FontWeight.Bold, maxLines = 1)
                Spacer(GlanceModifier.height(3.dp))
                Row(
                    modifier = GlanceModifier
                        .height(20.dp)
                        .background(
                            if (snapshot.caseClosed) GlanceTheme.colors.secondaryContainer
                            else GlanceTheme.colors.primaryContainer
                        )
                        .cornerRadius(10.dp)
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val tint = if (snapshot.caseClosed) GlanceTheme.colors.onSecondaryContainer
                    else GlanceTheme.colors.onPrimaryContainer
                    WIcon(R.drawable.widget_bluetooth, 10.dp, tint)
                    Spacer(GlanceModifier.width(4.dp))
                    WText(
                        if (snapshot.caseClosed) labels.caseClosed else labels.connected,
                        10.sp,
                        tint,
                        FontWeight.Bold,
                    )
                }
            }
            Spacer(GlanceModifier.width(8.dp))
            Box(
                modifier = GlanceModifier
                    .size(36.dp)
                    .background(GlanceTheme.colors.surfaceVariant)
                    .cornerRadius(18.dp)
                    .clickable(actionStartActivity<MainActivity>()),
                contentAlignment = Alignment.Center,
            ) {
                WIcon(R.drawable.widget_settings, 17.dp, GlanceTheme.colors.onSurfaceVariant)
            }
        }
        Spacer(GlanceModifier.height(8.dp))
        Row(modifier = GlanceModifier.fillMaxWidth()) {
            BatteryModule(snapshot.leftPct, R.drawable.ic_earbud_left, labels.left, false, GlanceModifier.defaultWeight())
            Spacer(GlanceModifier.width(8.dp))
            BatteryModule(snapshot.rightPct, R.drawable.ic_earbud_right, labels.right, false, GlanceModifier.defaultWeight())
            Spacer(GlanceModifier.width(8.dp))
            BatteryModule(snapshot.casePct, R.drawable.ic_earbuds_case, labels.case, snapshot.caseCharging, GlanceModifier.defaultWeight())
        }
        Spacer(GlanceModifier.height(8.dp))
        Row(
            modifier = GlanceModifier
                .fillMaxWidth()
                .background(GlanceTheme.colors.surfaceVariant)
                .cornerRadius(22.dp)
                .padding(4.dp),
        ) {
            WIDGET_MODES.forEach { mode ->
                val active = snapshot.noiseMode == mode
                val tint = if (active) GlanceTheme.colors.onPrimaryContainer else GlanceTheme.colors.onSurfaceVariant
                Column(
                    modifier = GlanceModifier
                        .defaultWeight()
                        .height(54.dp)
                        .background(if (active) GlanceTheme.colors.primaryContainer else GlanceTheme.colors.surfaceVariant)
                        .cornerRadius(17.dp)
                        .clickable(actionRunCallback<SetNoiseModeAction>(actionParametersOf(KEY_NOISE_MODE to mode.name))),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    WIcon(noiseIcon(mode), 18.dp, tint)
                    Spacer(GlanceModifier.height(4.dp))
                    WText(noiseLabel(mode, labels), 12.sp, tint, FontWeight.Bold)
                }
                if (mode != WIDGET_MODES.last()) Spacer(GlanceModifier.width(4.dp))
            }
        }
    }
}

@Composable
private fun BatteryModule(
    pct: Int,
    iconRes: Int,
    label: String,
    charging: Boolean,
    modifier: GlanceModifier,
) {
    val low = pct < 20
    Column(
        modifier = modifier
            .height(76.dp)
            .background(if (low) GlanceTheme.colors.errorContainer else GlanceTheme.colors.surfaceVariant)
            .cornerRadius(18.dp)
            .padding(8.dp),
    ) {
        Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            WIcon(iconRes, 18.dp, batteryColor(pct))
            Spacer(GlanceModifier.defaultWeight())
            if (charging) {
                WIcon(R.drawable.widget_bolt, 13.dp, GlanceTheme.colors.primary)
            } else {
                WText(label, 10.sp, if (low) GlanceTheme.colors.onErrorContainer else GlanceTheme.colors.onSurfaceVariant)
            }
        }
        Spacer(GlanceModifier.defaultWeight())
        WText(
            "$pct%",
            20.sp,
            if (low) GlanceTheme.colors.onErrorContainer else GlanceTheme.colors.onSurface,
            FontWeight.Bold,
        )
        Spacer(GlanceModifier.height(5.dp))
        ProgressBar(
            pct = pct,
            color = batteryColor(pct),
            height = 6.dp,
            track = GlanceTheme.colors.widgetBackground,
        )
    }
}

@Composable
private fun ProgressBar(pct: Int, color: ColorProvider, height: Dp, track: ColorProvider) {
    LinearProgressIndicator(
        progress = pct.coerceIn(0, 100) / 100f,
        modifier = GlanceModifier
            .fillMaxWidth()
            .height(height)
            .cornerRadius(height / 2),
        color = color,
        backgroundColor = track,
    )
}

@Composable
private fun batteryColor(pct: Int): ColorProvider =
    if (pct < 20) GlanceTheme.colors.error else GlanceTheme.colors.primary

@Composable
private fun batteryTextColor(pct: Int): ColorProvider =
    if (pct < 20) GlanceTheme.colors.error else GlanceTheme.colors.onSurface

internal fun noiseIcon(mode: NoiseControlMode): Int = when (mode) {
    NoiseControlMode.Off -> R.drawable.widget_noise_off
    NoiseControlMode.AmbientSound -> R.drawable.widget_ambient
    else -> R.drawable.widget_anc
}

internal fun noiseLabel(mode: NoiseControlMode, labels: WidgetLabels): String = when (mode) {
    NoiseControlMode.Off -> labels.off
    NoiseControlMode.AmbientSound -> labels.ambient
    else -> labels.anc
}

internal fun noiseShort(mode: NoiseControlMode, labels: WidgetLabels): String = when (mode) {
    NoiseControlMode.Off -> labels.off
    NoiseControlMode.AmbientSound -> labels.ambient.take(3)
    else -> labels.anc
}

@Composable
internal fun WIcon(res: Int, size: Dp, tint: ColorProvider) {
    Image(
        provider = ImageProvider(res),
        contentDescription = null,
        modifier = GlanceModifier.size(size),
        colorFilter = ColorFilter.tint(tint),
        contentScale = ContentScale.Fit,
    )
}

@Composable
internal fun WText(
    text: String,
    size: TextUnit,
    color: ColorProvider,
    weight: FontWeight = FontWeight.Normal,
    modifier: GlanceModifier = GlanceModifier,
    maxLines: Int = 1,
    textAlign: TextAlign = TextAlign.Start,
) {
    Text(
        text = text,
        modifier = modifier,
        style = TextStyle(
            color = color,
            fontSize = size,
            fontWeight = weight,
            textAlign = textAlign,
        ),
        maxLines = maxLines,
    )
}