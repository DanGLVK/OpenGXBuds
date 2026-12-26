package com.galaxybuds.client.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.util.Log
import android.widget.RemoteViews
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.Action
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.background
import androidx.glance.color.ColorProvider as DayNightColorProvider
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.state.GlanceStateDefinition
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.galaxybuds.client.MainActivity
import com.galaxybuds.client.R
import com.galaxybuds.client.bt.BluetoothManager
import com.galaxybuds.client.core.MsgId
import com.galaxybuds.client.core.Models
import com.galaxybuds.client.core.NoiseControlMode
import com.galaxybuds.client.core.SppMessage
import com.galaxybuds.client.state.PreferencesStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.math.min
import kotlin.math.roundToInt

internal val KEY_NOISE_MODE = ActionParameters.Key<String>("widget_noise_mode")
internal val WIDGET_REVISION_KEY = intPreferencesKey("widget_revision")

// ---------------------------------------------------------------------------
// Prototype tokens (glance_earbud_widget_studio)
// ---------------------------------------------------------------------------
private fun dayNight(day: Long, night: Long) = DayNightColorProvider(Color(day), Color(night))

private val OgxWidgetBg = dayNight(0xFFF2F6FA, 0xFF101417)
private val OgxBorder = dayNight(0x1A0B1929, 0x17FFFFFF)
private val OgxTileBg = dayNight(0xFFE3EAF1, 0xFF181D21)
private val OgxTileBgDim = dayNight(0x85E3EAF1, 0x85181D21)
private val OgxTileIcon = dayNight(0xFF2B3A48, 0xFFCDD6DD)
private val OgxTileIconDim = dayNight(0x852B3A48, 0x85CDD6DD)
private val OgxActiveTileBg = ColorProvider(Color(0xFFA4C8EC))
private val OgxActiveTileIcon = ColorProvider(Color(0xFF0B1929))
private val OgxDivider = dayNight(0x1F0B1929, 0x17FFFFFF)
private val OgxTextPrimary = dayNight(0xFF0E1720, 0xFFE6ECEF)
private val OgxTextMuted = dayNight(0xFF516170, 0xFF99A5AE)
private val OgxStatusOn = ColorProvider(Color(0xFF42D360))
private val OgxStatusOff = ColorProvider(Color(0xFF64717A))

private const val OGX_TRACK_DAY = 0xFFD0D9E2
private const val OGX_TRACK_NIGHT = 0xFF262E34
private const val OGX_BUD_GLYPH_DAY = 0xFF1F2C38
private const val OGX_BUD_GLYPH_NIGHT = 0xFFF2F6F8
private const val OGX_CASE_STROKE_DAY = 0xFF465666
private const val OGX_CASE_STROKE_NIGHT = 0xFFB5C2CC
private const val OGX_DISCONNECTED_GLYPH = 0xFF64717A
private const val OGX_ARC_GREEN = 0xFF42D360
private const val OGX_ARC_RED = 0xFFEF5A5A
private const val OGX_ARC_AMBER = 0xFFF5B942

// ---------------------------------------------------------------------------
// Snapshot + labels
// ---------------------------------------------------------------------------
data class WidgetSnapshot(
    val connected: Boolean,
    val deviceName: String,
    val leftPct: Int,
    val rightPct: Int,
    val casePct: Int,
    val leftCharging: Boolean,
    val rightCharging: Boolean,
    val caseCharging: Boolean,
    val noiseMode: NoiseControlMode,
    val inCase: Boolean,
) {
    companion object {
        fun read(context: Context): WidgetSnapshot {
            val address = PreferencesStore.deviceAddress
            val debuggable = (context.applicationInfo.flags and
                android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0
            val simulatedDisconnect = debuggable && context
                .getSharedPreferences("widget_debug", Context.MODE_PRIVATE)
                .getBoolean("simulate_disconnect", false)
            val connected = !simulatedDisconnect && address != null && BluetoothManager.isConnected
            val model = PreferencesStore.deviceModel
                ?.let { name -> Models.entries.firstOrNull { it.name == name } }
                ?: Models.NULL
            val rawName = address?.let { PreferencesStore.getDeviceCache(it, "name") }
                ?: PreferencesStore.deviceName
                ?: model.displayName.takeIf { it.isNotBlank() && it != "Unknown" }
                ?: context.getString(R.string.app_name)
            val name = rawName.trim().ifBlank { context.getString(R.string.app_name) }
            if (address == null) {
                return WidgetSnapshot(false, name, 0, 0, 0, false, false, false, NoiseControlMode.Off, false)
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
                leftCharging = cache("chgL")?.toBoolean() ?: false,
                rightCharging = cache("chgR")?.toBoolean() ?: false,
                caseCharging = cache("caseCharging")?.toBoolean() ?: false,
                noiseMode = mode,
                inCase = cache("caseClosed")?.toBoolean() ?: false,
            )
        }
    }
}

internal data class WidgetLabels(
    val leftFull: String,
    val rightFull: String,
    val caseFull: String,
    val leftShort: String,
    val rightShort: String,
    val caseShort: String,
    val offFull: String,
    val offShort: String,
    val ambientFull: String,
    val ambientShort: String,
    val ancFull: String,
    val ancShort: String,
    val connected: String,
    val disconnected: String,
) {
    companion object {
        fun from(context: Context) = WidgetLabels(
            leftFull = context.getString(R.string.widget_ogx_left),
            rightFull = context.getString(R.string.widget_ogx_right),
            caseFull = context.getString(R.string.widget_ogx_case),
            leftShort = context.getString(R.string.widget_ogx_left_short),
            rightShort = context.getString(R.string.widget_ogx_right_short),
            caseShort = context.getString(R.string.widget_ogx_case_short),
            offFull = context.getString(R.string.widget_ogx_off),
            offShort = context.getString(R.string.widget_ogx_off_short),
            ambientFull = context.getString(R.string.widget_ogx_ambient),
            ambientShort = context.getString(R.string.widget_ogx_ambient_short),
            ancFull = context.getString(R.string.widget_ogx_anc),
            ancShort = context.getString(R.string.widget_ogx_anc_short),
            connected = context.getString(R.string.widget_ogx_connected),
            disconnected = context.getString(R.string.widget_ogx_disconnected),
        )
    }
}

// ---------------------------------------------------------------------------
// Widget + receiver
// ---------------------------------------------------------------------------
class GlanceEarbudsWidget : GlanceAppWidget() {
    override val stateDefinition: GlanceStateDefinition<*> = PreferencesGlanceStateDefinition
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideContent {
            val revision = currentState<Preferences>()[WIDGET_REVISION_KEY] ?: 0
            val snapshot = remember(revision) { WidgetSnapshot.read(context) }
            val labels = remember(revision) { WidgetLabels.from(context) }
            WidgetContent(context, snapshot, labels)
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

// ---------------------------------------------------------------------------
// Actions
// ---------------------------------------------------------------------------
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

    private fun openApp(context: Context): Boolean {
        val _ = runCatching {
            context.startActivity(
                Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
        return false
    }
}

// ---------------------------------------------------------------------------
// Process-wide updater with Glance state revision
// ---------------------------------------------------------------------------
object EarbudsWidgetUpdater {
    private const val TAG = "WidgetUpdater"
    private const val NOISE_MODE_DEBOUNCE_MS = 400L
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val updateMutex = Mutex()
    private val stateLock = Any()

    @Volatile
    private var started = false

    private var lastKey: String? = null

    private var lastSnapshot: WidgetSnapshot? = null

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
                Log.w(TAG, "refresh($reason) attempt $attempt failed", t)
                if (attempt >= 6) return
                delay(1000L * attempt)
                attempt++
            }
        }
    }

    private suspend fun refreshIfChanged(appContext: Context) {
        updateMutex.withLock {
            var snapshot = WidgetSnapshot.read(appContext)
            var key = snapshot.toString()
            val saved = synchronized(stateLock) { lastKey to lastSnapshot }
            if (key == saved.first) return@withLock
            val previous = saved.second
            if (previous != null && differsOnlyByNoiseMode(previous, snapshot)) {
                // Earbud placement/one-ear ANC transitions can briefly report a
                // different mode for a few ms. Coalesce mode-only changes before
                // touching the widget; direct taps still render immediately.
                delay(NOISE_MODE_DEBOUNCE_MS)
                snapshot = WidgetSnapshot.read(appContext)
                key = snapshot.toString()
                if (key == synchronized(stateLock) { lastKey }) return@withLock
            }
            Log.i(TAG, "Updating widget: connected=${snapshot.connected} key=$key")
            updateInstalled(appContext)
        }
    }

    private fun differsOnlyByNoiseMode(a: WidgetSnapshot, b: WidgetSnapshot): Boolean =
        a.noiseMode != b.noiseMode && a.copy(noiseMode = b.noiseMode) == b

    /**
     * Records the exact live snapshot a render used. Manual widget taps render directly
     * through the receiver, bypassing refreshIfChanged; without this the updater kept an
     * old lastKey and later skipped hardware mode changes that returned to that old key.
     */
    internal fun recordRenderedSnapshot(snapshot: WidgetSnapshot) {
        synchronized(stateLock) {
            lastKey = snapshot.toString()
            lastSnapshot = snapshot
        }
    }

    suspend fun updateInstalled(context: Context) {
        val appContext = context.applicationContext
        if (!ExperimentalWidgetRenderer.updateAll(appContext)) {
            recordRenderedSnapshot(WidgetSnapshot.read(appContext))
        }
    }
}

// ---------------------------------------------------------------------------
// Breakpoints and scaling
// ---------------------------------------------------------------------------
@Composable
private fun WidgetContent(context: Context, snapshot: WidgetSnapshot, labels: WidgetLabels) {
    val size = LocalSize.current
    val spec = pickSpec(size.width.value, size.height.value)
    val scale = fitScale(size.width.value, size.height.value, spec)
    val night = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
        Configuration.UI_MODE_NIGHT_YES
    val outerRadius = (spec.radius * scale).dp
    val contentRadius = ((spec.radius - 1f) * scale).coerceAtLeast(0f).dp
    if (!snapshot.connected) {
        Box(
            modifier = GlanceModifier.fillMaxSize().background(OgxBorder).cornerRadius(outerRadius),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = GlanceModifier
                    .fillMaxSize()
                    .padding((1f * scale).dp)
                    .background(OgxWidgetBg)
                    .cornerRadius(contentRadius),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = GlanceModifier.fillMaxSize().clickable(actionStartActivity<MainActivity>()),
                ) {
                    when (spec) {
                        COMPACT_2X1 -> Compact2x1Content(snapshot, labels, scale, night, false)
                        STRIP_3X1 -> Strip3x1Content(snapshot, labels, scale, night, false)
                        BAR_4X1 -> Bar4x1Content(snapshot, labels, scale, night, false)
                        SQUARE_2X2 -> Square2x2Content(snapshot, labels, scale, night, false)
                        SIX_BY_THREE -> SixByThreeContent(snapshot, labels, scale, night, false)
                        SIX_BY_TWO -> SixByTwoContent(snapshot, labels, scale, night, false)
                        else -> Hero4x2Content(snapshot, labels, scale, night, false)
                    }
                }
            }
        }
    } else {
        Box(
            modifier = GlanceModifier.fillMaxSize().background(OgxBorder).cornerRadius(outerRadius),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = GlanceModifier
                    .fillMaxSize()
                    .padding((1f * scale).dp)
                    .background(OgxWidgetBg)
                    .cornerRadius(contentRadius),
                contentAlignment = Alignment.Center,
            ) {
                Box(modifier = GlanceModifier.fillMaxSize()) {
                    when (spec) {
                        COMPACT_2X1 -> Compact2x1Content(snapshot, labels, scale, night, true)
                        STRIP_3X1 -> Strip3x1Content(snapshot, labels, scale, night, true)
                        BAR_4X1 -> Bar4x1Content(snapshot, labels, scale, night, true)
                        SQUARE_2X2 -> Square2x2Content(snapshot, labels, scale, night, true)
                        SIX_BY_THREE -> SixByThreeContent(snapshot, labels, scale, night, true)
                        SIX_BY_TWO -> SixByTwoContent(snapshot, labels, scale, night, true)
                        else -> Hero4x2Content(snapshot, labels, scale, night, true)
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Layouts
// ---------------------------------------------------------------------------
@Composable
private fun Compact2x1Content(
    snapshot: WidgetSnapshot,
    labels: WidgetLabels,
    s: Float,
    night: Boolean,
    connected: Boolean,
) {
    val controlsEnabled = connected && !snapshot.inCase
    val openApp = actionStartActivity<MainActivity>()
    Row(
        modifier = GlanceModifier.fillMaxSize().padding(horizontal = (10f * s).dp, vertical = (8f * s).dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = GlanceModifier.width((78f * s).dp).clickable(openApp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ArcColumn(
                pct = snapshot.leftPct,
                kind = ArcKind.Left,
                charging = snapshot.leftCharging,
                connected = connected,
                night = night,
                arcSize = (36f * s).dp,
                stroke = 3.9f,
                label = pctLabel(snapshot.leftPct, connected),
                labelSize = (10f * s).sp,
                labelColor = OgxTextPrimary,
                labelWeight = FontWeight.Medium,
                topGap = (2f * s).dp,
                modifier = GlanceModifier.width((36f * s).dp),
            )
            Spacer(GlanceModifier.width((6f * s).dp))
            ArcColumn(
                pct = snapshot.rightPct,
                kind = ArcKind.Right,
                charging = snapshot.rightCharging,
                connected = connected,
                night = night,
                arcSize = (36f * s).dp,
                stroke = 3.9f,
                label = pctLabel(snapshot.rightPct, connected),
                labelSize = (10f * s).sp,
                labelColor = OgxTextPrimary,
                labelWeight = FontWeight.Medium,
                topGap = (2f * s).dp,
                modifier = GlanceModifier.width((36f * s).dp),
            )
        }
        Box(
            modifier = GlanceModifier.width((10f * s).dp).height((38f * s).dp),
            contentAlignment = Alignment.Center,
        ) {
            Spacer(GlanceModifier.width((1f * s).dp).height((38f * s).dp).background(OgxDivider))
        }
        val mode = snapshot.noiseMode
        val pillBg = if (controlsEnabled) OgxActiveTileBg else OgxTileBgDim
        val pillFg = if (controlsEnabled) OgxActiveTileIcon else OgxTileIconDim
        var pillModifier = GlanceModifier
            .width((76f * s).dp)
            .height((54f * s).dp)
            .background(pillBg)
            .cornerRadius((16f * s).dp)
        if (controlsEnabled) {
            pillModifier = pillModifier.clickable(actionRunCallback<CycleNoiseModeAction>())
        }
        Column(
            modifier = pillModifier,
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            WIcon(noiseIcon(mode), (20f * s).dp, pillFg)
            Spacer(GlanceModifier.height((2f * s).dp))
            WText(
                if (connected) noiseShortLabel(mode, labels) else labels.offShort,
                (10f * s).sp,
                pillFg,
                FontWeight.Bold,
            )
        }
    }
}

@Composable
private fun Strip3x1Content(
    snapshot: WidgetSnapshot,
    labels: WidgetLabels,
    s: Float,
    night: Boolean,
    connected: Boolean,
) {
    val controlsEnabled = connected && !snapshot.inCase
    val openApp = actionStartActivity<MainActivity>()
    Row(
        modifier = GlanceModifier.fillMaxSize().padding(horizontal = (10f * s).dp, vertical = (8f * s).dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = GlanceModifier.width((100f * s).dp).clickable(openApp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ArcColumn(
                pct = snapshot.leftPct,
                kind = ArcKind.Left,
                charging = snapshot.leftCharging,
                connected = connected,
                night = night,
                arcSize = (30f * s).dp,
                stroke = 3.9f,
                label = pctLabel(snapshot.leftPct, connected),
                labelSize = (9.5f * s).sp,
                labelColor = OgxTextPrimary,
                labelWeight = FontWeight.Medium,
                topGap = (2f * s).dp,
                modifier = GlanceModifier.width((32f * s).dp),
            )
            Spacer(GlanceModifier.width((2f * s).dp))
            ArcColumn(
                pct = snapshot.rightPct,
                kind = ArcKind.Right,
                charging = snapshot.rightCharging,
                connected = connected,
                night = night,
                arcSize = (30f * s).dp,
                stroke = 3.9f,
                label = pctLabel(snapshot.rightPct, connected),
                labelSize = (9.5f * s).sp,
                labelColor = OgxTextPrimary,
                labelWeight = FontWeight.Medium,
                topGap = (2f * s).dp,
                modifier = GlanceModifier.width((32f * s).dp),
            )
            Spacer(GlanceModifier.width((2f * s).dp))
            ArcColumn(
                pct = snapshot.casePct,
                kind = ArcKind.Case,
                charging = snapshot.caseCharging,
                connected = connected,
                night = night,
                arcSize = (30f * s).dp,
                stroke = 3.9f,
                label = pctLabel(snapshot.casePct, connected),
                labelSize = (9.5f * s).sp,
                labelColor = OgxTextPrimary,
                labelWeight = FontWeight.Medium,
                topGap = (2f * s).dp,
                modifier = GlanceModifier.width((32f * s).dp),
            )
        }
        Box(
            modifier = GlanceModifier.width((10f * s).dp).height((38f * s).dp),
            contentAlignment = Alignment.Center,
        ) {
            Spacer(GlanceModifier.width((1f * s).dp).height((38f * s).dp).background(OgxDivider))
        }
        Row(
            modifier = GlanceModifier.width((152f * s).dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            NoiseTile(
                mode = NoiseControlMode.Off,
                currentMode = snapshot.noiseMode,
                connected = controlsEnabled,
                labels = labels,
                s = s,
                modifier = GlanceModifier.width((48f * s).dp),
                height = 52f * s,
                radius = 14f * s,
                iconSize = 18f * s,
                labelSize = 9f * s,
                useShortLabel = true,
            )
            Spacer(GlanceModifier.width((4f * s).dp))
            NoiseTile(
                mode = NoiseControlMode.AmbientSound,
                currentMode = snapshot.noiseMode,
                connected = controlsEnabled,
                labels = labels,
                s = s,
                modifier = GlanceModifier.width((48f * s).dp),
                height = 52f * s,
                radius = 14f * s,
                iconSize = 18f * s,
                labelSize = 9f * s,
                useShortLabel = true,
            )
            Spacer(GlanceModifier.width((4f * s).dp))
            NoiseTile(
                mode = NoiseControlMode.NoiseReduction,
                currentMode = snapshot.noiseMode,
                connected = controlsEnabled,
                labels = labels,
                s = s,
                modifier = GlanceModifier.width((48f * s).dp),
                height = 52f * s,
                radius = 14f * s,
                iconSize = 18f * s,
                labelSize = 9f * s,
                useShortLabel = true,
            )
        }
    }
}

@Composable
private fun Bar4x1Content(
    snapshot: WidgetSnapshot,
    labels: WidgetLabels,
    s: Float,
    night: Boolean,
    connected: Boolean,
) {
    val controlsEnabled = connected && !snapshot.inCase
    val openApp = actionStartActivity<MainActivity>()
    Row(
        modifier = GlanceModifier.fillMaxSize().padding(horizontal = (12f * s).dp, vertical = (10f * s).dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = GlanceModifier.width((160f * s).dp).clickable(openApp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            WBuds(width = (34f * s).dp, height = (24f * s).dp)
            Spacer(GlanceModifier.width((8f * s).dp))
            Row(
                modifier = GlanceModifier.width((118f * s).dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ArcColumn(
                    pct = snapshot.leftPct,
                    kind = ArcKind.Left,
                    charging = snapshot.leftCharging,
                    connected = connected,
                    night = night,
                    arcSize = (36f * s).dp,
                    stroke = 3.9f,
                    label = pctLabel(snapshot.leftPct, connected),
                    labelSize = (9.5f * s).sp,
                    labelColor = OgxTextPrimary,
                    labelWeight = FontWeight.Medium,
                    topGap = (2f * s).dp,
                    modifier = GlanceModifier.width((36f * s).dp),
                )
                Spacer(GlanceModifier.width((5f * s).dp))
                ArcColumn(
                    pct = snapshot.rightPct,
                    kind = ArcKind.Right,
                    charging = snapshot.rightCharging,
                    connected = connected,
                    night = night,
                    arcSize = (36f * s).dp,
                    stroke = 3.9f,
                    label = pctLabel(snapshot.rightPct, connected),
                    labelSize = (9.5f * s).sp,
                    labelColor = OgxTextPrimary,
                    labelWeight = FontWeight.Medium,
                    topGap = (2f * s).dp,
                    modifier = GlanceModifier.width((36f * s).dp),
                )
                Spacer(GlanceModifier.width((5f * s).dp))
                ArcColumn(
                    pct = snapshot.casePct,
                    kind = ArcKind.Case,
                    charging = snapshot.caseCharging,
                    connected = connected,
                    night = night,
                    arcSize = (36f * s).dp,
                    stroke = 3.9f,
                    label = pctLabel(snapshot.casePct, connected),
                    labelSize = (9.5f * s).sp,
                    labelColor = OgxTextPrimary,
                    labelWeight = FontWeight.Medium,
                    topGap = (2f * s).dp,
                    modifier = GlanceModifier.width((36f * s).dp),
                )
            }
        }
        Box(
            modifier = GlanceModifier.width((12f * s).dp).height((40f * s).dp),
            contentAlignment = Alignment.Center,
        ) {
            Spacer(GlanceModifier.width((1f * s).dp).height((40f * s).dp).background(OgxDivider))
        }
        Row(
            modifier = GlanceModifier.width((184f * s).dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            NoiseTile(
                mode = NoiseControlMode.Off,
                currentMode = snapshot.noiseMode,
                connected = controlsEnabled,
                labels = labels,
                s = s,
                modifier = GlanceModifier.width((58f * s).dp),
                height = 54f * s,
                radius = 15f * s,
                iconSize = 18f * s,
                labelSize = 10f * s,
                useShortLabel = true,
            )
            Spacer(GlanceModifier.width((5f * s).dp))
            NoiseTile(
                mode = NoiseControlMode.AmbientSound,
                currentMode = snapshot.noiseMode,
                connected = controlsEnabled,
                labels = labels,
                s = s,
                modifier = GlanceModifier.width((58f * s).dp),
                height = 54f * s,
                radius = 15f * s,
                iconSize = 18f * s,
                labelSize = 10f * s,
                useShortLabel = true,
            )
            Spacer(GlanceModifier.width((5f * s).dp))
            NoiseTile(
                mode = NoiseControlMode.NoiseReduction,
                currentMode = snapshot.noiseMode,
                connected = controlsEnabled,
                labels = labels,
                s = s,
                modifier = GlanceModifier.width((58f * s).dp),
                height = 54f * s,
                radius = 15f * s,
                iconSize = 18f * s,
                labelSize = 10f * s,
                useShortLabel = true,
            )
        }
    }
}

@Composable
private fun Square2x2Content(
    snapshot: WidgetSnapshot,
    labels: WidgetLabels,
    s: Float,
    night: Boolean,
    connected: Boolean,
) {
    val controlsEnabled = connected && !snapshot.inCase
    val openApp = actionStartActivity<MainActivity>()
    Column(
        modifier = GlanceModifier.fillMaxSize().padding((12f * s).dp),
    ) {
        Row(
            modifier = GlanceModifier.height((22f * s).dp).fillMaxWidth().clickable(openApp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            WBuds(width = (22f * s).dp, height = (16f * s).dp)
            Spacer(GlanceModifier.width((6f * s).dp))
            WText(
                snapshot.deviceName,
                (11.5f * s).sp,
                OgxTextPrimary,
                FontWeight.Bold,
                modifier = GlanceModifier.defaultWeight(),
                maxLines = 1,
            )
            Spacer(GlanceModifier.width((6f * s).dp))
            Spacer(
                GlanceModifier
                    .size((6f * s).dp)
                    .background(if (connected) OgxStatusOn else OgxStatusOff)
                    .cornerRadius((3f * s).dp),
            )
        }
        Spacer(GlanceModifier.defaultWeight())
        Row(
            modifier = GlanceModifier.height((54f * s).dp).fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ArcColumn(
                pct = snapshot.leftPct,
                kind = ArcKind.Left,
                charging = snapshot.leftCharging,
                connected = connected,
                night = night,
                arcSize = (38f * s).dp,
                stroke = 3.9f,
                label = pctLabel(snapshot.leftPct, connected),
                labelSize = (9.5f * s).sp,
                labelColor = OgxTextPrimary,
                labelWeight = FontWeight.Medium,
                topGap = (2f * s).dp,
                modifier = GlanceModifier.width((46f * s).dp),
            )
            Spacer(GlanceModifier.defaultWeight())
            ArcColumn(
                pct = snapshot.rightPct,
                kind = ArcKind.Right,
                charging = snapshot.rightCharging,
                connected = connected,
                night = night,
                arcSize = (38f * s).dp,
                stroke = 3.9f,
                label = pctLabel(snapshot.rightPct, connected),
                labelSize = (9.5f * s).sp,
                labelColor = OgxTextPrimary,
                labelWeight = FontWeight.Medium,
                topGap = (2f * s).dp,
                modifier = GlanceModifier.width((46f * s).dp),
            )
            Spacer(GlanceModifier.defaultWeight())
            ArcColumn(
                pct = snapshot.casePct,
                kind = ArcKind.Case,
                charging = snapshot.caseCharging,
                connected = connected,
                night = night,
                arcSize = (38f * s).dp,
                stroke = 3.9f,
                label = pctLabel(snapshot.casePct, connected),
                labelSize = (9.5f * s).sp,
                labelColor = OgxTextPrimary,
                labelWeight = FontWeight.Medium,
                topGap = (2f * s).dp,
                modifier = GlanceModifier.width((46f * s).dp),
            )
        }
        Spacer(GlanceModifier.defaultWeight())
        Row(
            modifier = GlanceModifier.height((54f * s).dp).fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            NoiseTile(
                mode = NoiseControlMode.Off,
                currentMode = snapshot.noiseMode,
                connected = controlsEnabled,
                labels = labels,
                s = s,
                modifier = GlanceModifier.defaultWeight(),
                height = 54f * s,
                radius = 14f * s,
                iconSize = 18f * s,
                labelSize = 9.5f * s,
                useShortLabel = true,
            )
            Spacer(GlanceModifier.width((5f * s).dp))
            NoiseTile(
                mode = NoiseControlMode.AmbientSound,
                currentMode = snapshot.noiseMode,
                connected = controlsEnabled,
                labels = labels,
                s = s,
                modifier = GlanceModifier.defaultWeight(),
                height = 54f * s,
                radius = 14f * s,
                iconSize = 18f * s,
                labelSize = 9.5f * s,
                useShortLabel = true,
            )
            Spacer(GlanceModifier.width((5f * s).dp))
            NoiseTile(
                mode = NoiseControlMode.NoiseReduction,
                currentMode = snapshot.noiseMode,
                connected = controlsEnabled,
                labels = labels,
                s = s,
                modifier = GlanceModifier.defaultWeight(),
                height = 54f * s,
                radius = 14f * s,
                iconSize = 18f * s,
                labelSize = 9.5f * s,
                useShortLabel = true,
            )
        }
    }
}

@Composable
private fun Hero4x2Content(
    snapshot: WidgetSnapshot,
    labels: WidgetLabels,
    s: Float,
    night: Boolean,
    connected: Boolean,
) {
    val controlsEnabled = connected && !snapshot.inCase
    val openApp = actionStartActivity<MainActivity>()
    Column(
        modifier = GlanceModifier.fillMaxSize().padding(horizontal = (16f * s).dp, vertical = (14f * s).dp),
    ) {
        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = GlanceModifier.defaultWeight().clickable(openApp),
            ) {
                WBuds(width = (76f * s).dp, height = (48f * s).dp)
                Spacer(GlanceModifier.height((2f * s).dp))
                WText(
                    snapshot.deviceName,
                    (13f * s).sp,
                    OgxTextPrimary,
                    FontWeight.Bold,
                    maxLines = 1,
                )
                Spacer(GlanceModifier.height((1f * s).dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Spacer(
                        GlanceModifier
                            .size((6f * s).dp)
                            .background(if (connected) OgxStatusOn else OgxStatusOff)
                            .cornerRadius((3f * s).dp),
                    )
                    Spacer(GlanceModifier.width((5f * s).dp))
                    WText(
                        if (connected) labels.connected else labels.disconnected,
                        (10f * s).sp,
                        OgxTextMuted,
                        FontWeight.Medium,
                        maxLines = 1,
                    )
                }
            }
            Spacer(GlanceModifier.width((8f * s).dp))
            Row(
                modifier = GlanceModifier.clickable(openApp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ArcColumn(
                    pct = snapshot.leftPct,
                    kind = ArcKind.Left,
                    charging = snapshot.leftCharging,
                    connected = connected,
                    night = night,
                    arcSize = (46f * s).dp,
                    stroke = 4.1f,
                    label = fullBatteryLabel(labels.leftFull, snapshot.leftPct, connected),
                    labelSize = (9.5f * s).sp,
                    labelColor = OgxTextMuted,
                    labelWeight = FontWeight.Medium,
                    topGap = (3f * s).dp,
                )
                Spacer(GlanceModifier.width((10f * s).dp))
                ArcColumn(
                    pct = snapshot.rightPct,
                    kind = ArcKind.Right,
                    charging = snapshot.rightCharging,
                    connected = connected,
                    night = night,
                    arcSize = (46f * s).dp,
                    stroke = 4.1f,
                    label = fullBatteryLabel(labels.rightFull, snapshot.rightPct, connected),
                    labelSize = (9.5f * s).sp,
                    labelColor = OgxTextMuted,
                    labelWeight = FontWeight.Medium,
                    topGap = (3f * s).dp,
                )
                Spacer(GlanceModifier.width((10f * s).dp))
                ArcColumn(
                    pct = snapshot.casePct,
                    kind = ArcKind.Case,
                    charging = snapshot.caseCharging,
                    connected = connected,
                    night = night,
                    arcSize = (46f * s).dp,
                    stroke = 4.1f,
                    label = fullBatteryLabel(labels.caseFull, snapshot.casePct, connected),
                    labelSize = (9.5f * s).sp,
                    labelColor = OgxTextMuted,
                    labelWeight = FontWeight.Medium,
                    topGap = (3f * s).dp,
                )
            }
        }
        Spacer(GlanceModifier.defaultWeight())
        Row(
            modifier = GlanceModifier.height((56f * s).dp).fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            NoiseTile(
                mode = NoiseControlMode.Off,
                currentMode = snapshot.noiseMode,
                connected = controlsEnabled,
                labels = labels,
                s = s,
                modifier = GlanceModifier.defaultWeight(),
                height = 56f * s,
                radius = 18f * s,
                iconSize = 20f * s,
                labelSize = 11f * s,
                useShortLabel = false,
            )
            Spacer(GlanceModifier.width((10f * s).dp))
            NoiseTile(
                mode = NoiseControlMode.AmbientSound,
                currentMode = snapshot.noiseMode,
                connected = controlsEnabled,
                labels = labels,
                s = s,
                modifier = GlanceModifier.defaultWeight(),
                height = 56f * s,
                radius = 18f * s,
                iconSize = 20f * s,
                labelSize = 11f * s,
                useShortLabel = false,
            )
            Spacer(GlanceModifier.width((10f * s).dp))
            NoiseTile(
                mode = NoiseControlMode.NoiseReduction,
                currentMode = snapshot.noiseMode,
                connected = controlsEnabled,
                labels = labels,
                s = s,
                modifier = GlanceModifier.defaultWeight(),
                height = 56f * s,
                radius = 18f * s,
                iconSize = 20f * s,
                labelSize = 11f * s,
                useShortLabel = false,
            )
        }
    }
}

// ---------------------------------------------------------------------------
// Components
// ---------------------------------------------------------------------------
@Composable
private fun SixByTwoContent(
    snapshot: WidgetSnapshot,
    labels: WidgetLabels,
    s: Float,
    night: Boolean,
    connected: Boolean,
) {
    val controlsEnabled = connected && !snapshot.inCase
    val openApp = actionStartActivity<MainActivity>()
    Column(
        modifier = GlanceModifier.fillMaxSize()
            .padding(horizontal = (18f * s).dp, vertical = (14f * s).dp),
    ) {
        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = GlanceModifier.defaultWeight().clickable(openApp),
            ) {
                WBuds(width = (168f * s).dp, height = (98f * s).dp)
                Spacer(GlanceModifier.height((4f * s).dp))
                WText(
                    snapshot.deviceName,
                    (16.5f * s).sp,
                    OgxTextPrimary,
                    FontWeight.Bold,
                    maxLines = 1,
                )
                Spacer(GlanceModifier.height((2f * s).dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Spacer(
                        GlanceModifier
                            .size((7f * s).dp)
                            .background(if (connected) OgxStatusOn else OgxStatusOff)
                            .cornerRadius((3.5f * s).dp),
                    )
                    Spacer(GlanceModifier.width((5f * s).dp))
                    WText(
                        if (connected) labels.connected else labels.disconnected,
                        (11f * s).sp,
                        OgxTextMuted,
                        FontWeight.Medium,
                        maxLines = 1,
                    )
                }
            }
            Spacer(GlanceModifier.width((14f * s).dp))
            Row(
                modifier = GlanceModifier.clickable(openApp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ArcColumn(
                    pct = snapshot.leftPct, kind = ArcKind.Left, charging = snapshot.leftCharging,
                    connected = connected, night = night, arcSize = (62f * s).dp, stroke = 4.2f,
                    label = fullBatteryLabel(labels.leftFull, snapshot.leftPct, connected),
                    labelSize = (12f * s).sp, labelColor = OgxTextMuted,
                    labelWeight = FontWeight.Medium, topGap = (4f * s).dp,
                )
                Spacer(GlanceModifier.width((12f * s).dp))
                ArcColumn(
                    pct = snapshot.rightPct, kind = ArcKind.Right, charging = snapshot.rightCharging,
                    connected = connected, night = night, arcSize = (62f * s).dp, stroke = 4.2f,
                    label = fullBatteryLabel(labels.rightFull, snapshot.rightPct, connected),
                    labelSize = (12f * s).sp, labelColor = OgxTextMuted,
                    labelWeight = FontWeight.Medium, topGap = (4f * s).dp,
                )
                Spacer(GlanceModifier.width((12f * s).dp))
                ArcColumn(
                    pct = snapshot.casePct, kind = ArcKind.Case, charging = snapshot.caseCharging,
                    connected = connected, night = night, arcSize = (62f * s).dp, stroke = 4.2f,
                    label = fullBatteryLabel(labels.caseFull, snapshot.casePct, connected),
                    labelSize = (12f * s).sp, labelColor = OgxTextMuted,
                    labelWeight = FontWeight.Medium, topGap = (4f * s).dp,
                )
            }
        }
        Spacer(GlanceModifier.defaultWeight())
        Row(
            modifier = GlanceModifier.height((54f * s).dp).fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Spacer(GlanceModifier.defaultWeight())
            NoiseTile(
                mode = NoiseControlMode.Off, currentMode = snapshot.noiseMode,
                connected = controlsEnabled, labels = labels, s = s,
                modifier = GlanceModifier.width((100f * s).dp),
                height = 54f * s, radius = 17f * s, iconSize = 19f * s,
                labelSize = 11.5f * s, useShortLabel = false,
            )
            Spacer(GlanceModifier.width((12f * s).dp))
            NoiseTile(
                mode = NoiseControlMode.AmbientSound, currentMode = snapshot.noiseMode,
                connected = controlsEnabled, labels = labels, s = s,
                modifier = GlanceModifier.width((100f * s).dp),
                height = 54f * s, radius = 17f * s, iconSize = 19f * s,
                labelSize = 11.5f * s, useShortLabel = false,
            )
            Spacer(GlanceModifier.width((12f * s).dp))
            NoiseTile(
                mode = NoiseControlMode.NoiseReduction, currentMode = snapshot.noiseMode,
                connected = controlsEnabled, labels = labels, s = s,
                modifier = GlanceModifier.width((100f * s).dp),
                height = 54f * s, radius = 17f * s, iconSize = 19f * s,
                labelSize = 11.5f * s, useShortLabel = false,
            )
            Spacer(GlanceModifier.defaultWeight())
        }
    }
}

@Composable
private fun SixByThreeContent(
    snapshot: WidgetSnapshot,
    labels: WidgetLabels,
    s: Float,
    night: Boolean,
    connected: Boolean,
) {
    val controlsEnabled = connected && !snapshot.inCase
    val openApp = actionStartActivity<MainActivity>()
    Column(
        modifier = GlanceModifier.fillMaxSize()
            .padding(horizontal = (22f * s).dp, vertical = (16f * s).dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            modifier = GlanceModifier.fillMaxWidth().clickable(openApp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            WBuds(width = (176f * s).dp, height = (104f * s).dp)
            Spacer(GlanceModifier.height((4f * s).dp))
            WText(
                snapshot.deviceName,
                (20f * s).sp,
                OgxTextPrimary,
                FontWeight.Bold,
                maxLines = 1,
            )
            Spacer(GlanceModifier.height((2f * s).dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Spacer(
                    GlanceModifier
                        .size((8f * s).dp)
                        .background(if (connected) OgxStatusOn else OgxStatusOff)
                        .cornerRadius((4f * s).dp),
                )
                Spacer(GlanceModifier.width((6f * s).dp))
                WText(
                    if (connected) labels.connected else labels.disconnected,
                    (12.5f * s).sp,
                    OgxTextMuted,
                    FontWeight.Medium,
                    maxLines = 1,
                )
            }
        }
        Spacer(GlanceModifier.defaultWeight())
        Row(
            modifier = GlanceModifier.fillMaxWidth().clickable(openApp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ArcColumn(
                pct = snapshot.leftPct, kind = ArcKind.Left, charging = snapshot.leftCharging,
                connected = connected, night = night, arcSize = (70f * s).dp, stroke = 4.4f,
                label = fullBatteryLabel(labels.leftFull, snapshot.leftPct, connected),
                labelSize = (13f * s).sp, labelColor = OgxTextMuted,
                labelWeight = FontWeight.Medium, topGap = (4f * s).dp,
                modifier = GlanceModifier.defaultWeight(),
            )
            ArcColumn(
                pct = snapshot.rightPct, kind = ArcKind.Right, charging = snapshot.rightCharging,
                connected = connected, night = night, arcSize = (70f * s).dp, stroke = 4.4f,
                label = fullBatteryLabel(labels.rightFull, snapshot.rightPct, connected),
                labelSize = (13f * s).sp, labelColor = OgxTextMuted,
                labelWeight = FontWeight.Medium, topGap = (4f * s).dp,
                modifier = GlanceModifier.defaultWeight(),
            )
            ArcColumn(
                pct = snapshot.casePct, kind = ArcKind.Case, charging = snapshot.caseCharging,
                connected = connected, night = night, arcSize = (70f * s).dp, stroke = 4.4f,
                label = fullBatteryLabel(labels.caseFull, snapshot.casePct, connected),
                labelSize = (13f * s).sp, labelColor = OgxTextMuted,
                labelWeight = FontWeight.Medium, topGap = (4f * s).dp,
                modifier = GlanceModifier.defaultWeight(),
            )
        }
        Spacer(GlanceModifier.defaultWeight())
        Row(
            modifier = GlanceModifier.height((56f * s).dp).fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Spacer(GlanceModifier.defaultWeight())
            NoiseTile(
                mode = NoiseControlMode.Off, currentMode = snapshot.noiseMode,
                connected = controlsEnabled, labels = labels, s = s,
                modifier = GlanceModifier.width((96f * s).dp),
                height = 56f * s, radius = 18f * s, iconSize = 20f * s,
                labelSize = 12f * s, useShortLabel = false,
            )
            Spacer(GlanceModifier.width((12f * s).dp))
            NoiseTile(
                mode = NoiseControlMode.AmbientSound, currentMode = snapshot.noiseMode,
                connected = controlsEnabled, labels = labels, s = s,
                modifier = GlanceModifier.width((96f * s).dp),
                height = 56f * s, radius = 18f * s, iconSize = 20f * s,
                labelSize = 12f * s, useShortLabel = false,
            )
            Spacer(GlanceModifier.width((12f * s).dp))
            NoiseTile(
                mode = NoiseControlMode.NoiseReduction, currentMode = snapshot.noiseMode,
                connected = controlsEnabled, labels = labels, s = s,
                modifier = GlanceModifier.width((96f * s).dp),
                height = 56f * s, radius = 18f * s, iconSize = 20f * s,
                labelSize = 12f * s, useShortLabel = false,
            )
            Spacer(GlanceModifier.defaultWeight())
        }
    }
}

@Composable
private fun ArcColumn(
    pct: Int,
    kind: ArcKind,
    charging: Boolean,
    connected: Boolean,
    night: Boolean,
    arcSize: Dp,
    stroke: Float,
    label: String,
    labelSize: TextUnit,
    labelColor: ColorProvider,
    labelWeight: FontWeight,
    topGap: Dp,
    modifier: GlanceModifier = GlanceModifier,
) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        WBatteryArc(pct, kind, charging, connected, night, arcSize, stroke)
        Spacer(GlanceModifier.height(topGap))
        WText(label, labelSize, labelColor, labelWeight, maxLines = 1)
    }
}

@Composable
private fun NoiseTile(
    mode: NoiseControlMode,
    currentMode: NoiseControlMode,
    connected: Boolean,
    labels: WidgetLabels,
    s: Float,
    modifier: GlanceModifier,
    height: Float,
    radius: Float,
    iconSize: Float,
    labelSize: Float,
    useShortLabel: Boolean,
) {
    val active = connected && isNoiseActive(currentMode, mode)
    val bg = if (active) OgxActiveTileBg else if (connected) OgxTileBg else OgxTileBgDim
    val fg = if (active) OgxActiveTileIcon else if (connected) OgxTileIcon else OgxTileIconDim
    var tileModifier = modifier
        .height(height.dp)
        .background(bg)
        .cornerRadius(radius.dp)
    if (connected) {
        tileModifier = tileModifier.clickable(
            actionRunCallback<SetNoiseModeAction>(
                actionParametersOf(KEY_NOISE_MODE to mode.name)
            )
        )
    }
    Column(
        modifier = tileModifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        WIcon(noiseIcon(mode), iconSize.dp, fg)
        Spacer(GlanceModifier.height((2f * s).dp))
        WText(
            if (useShortLabel) noiseShortLabel(mode, labels) else noiseFullLabel(mode, labels),
            labelSize.sp,
            fg,
            FontWeight.Bold,
            maxLines = 1,
        )
    }
}

@Composable
private fun WBatteryArc(
    pct: Int,
    kind: ArcKind,
    charging: Boolean,
    connected: Boolean,
    night: Boolean,
    size: Dp,
    stroke: Float,
) {
    val density = LocalContext.current.resources.displayMetrics.density
    val px = (size.value * density).roundToInt().coerceAtLeast(1)
    val bitmap = remember(px, pct, kind, charging, connected, night, stroke) {
        renderBatteryArcBitmap(px, pct, kind, charging, connected, night, stroke)
    }
    Image(
        provider = ImageProvider(bitmap),
        contentDescription = null,
        modifier = GlanceModifier.size(size),
        contentScale = ContentScale.Fit,
    )
}

@Composable
private fun WBuds(width: Dp, height: Dp) {
    val context = LocalContext.current
    val density = context.resources.displayMetrics.density
    val night = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
        Configuration.UI_MODE_NIGHT_YES
    val wpx = (width.value * density).roundToInt().coerceAtLeast(1)
    val hpx = (height.value * density).roundToInt().coerceAtLeast(1)
    val bitmap = remember(wpx, hpx, night) { renderTwinBudsBitmap(wpx, hpx, night) }
    Image(
        provider = ImageProvider(bitmap),
        contentDescription = null,
        modifier = GlanceModifier.width(width).height(height),
        contentScale = ContentScale.Fit,
    )
}

@Composable
private fun WIcon(res: Int, size: Dp, tint: ColorProvider) {
    Image(
        provider = ImageProvider(res),
        contentDescription = null,
        modifier = GlanceModifier.size(size),
        colorFilter = ColorFilter.tint(tint),
        contentScale = ContentScale.Fit,
    )
}

@Composable
private fun WText(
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

// ---------------------------------------------------------------------------
// Labels / modes
// ---------------------------------------------------------------------------
private fun pctLabel(pct: Int, connected: Boolean): String =
    if (connected) "$pct%" else "--"

private fun fullBatteryLabel(name: String, pct: Int, connected: Boolean): String =
    "$name ${pctLabel(pct, connected)}"

private fun isNoiseActive(current: NoiseControlMode, target: NoiseControlMode): Boolean = when (target) {
    NoiseControlMode.NoiseReduction ->
        current == NoiseControlMode.NoiseReduction || current == NoiseControlMode.Adaptive
    else -> current == target
}

private fun noiseIcon(mode: NoiseControlMode): Int = when (mode) {
    NoiseControlMode.Off -> R.drawable.widget_noise_off
    NoiseControlMode.AmbientSound -> R.drawable.widget_ambient
    else -> R.drawable.widget_anc
}

private fun noiseShortLabel(mode: NoiseControlMode, labels: WidgetLabels): String = when (mode) {
    NoiseControlMode.Off -> labels.offShort
    NoiseControlMode.AmbientSound -> labels.ambientShort
    else -> labels.ancShort
}

private fun noiseFullLabel(mode: NoiseControlMode, labels: WidgetLabels): String = when (mode) {
    NoiseControlMode.Off -> labels.offFull
    NoiseControlMode.AmbientSound -> labels.ambientFull
    else -> labels.ancFull
}

// ---------------------------------------------------------------------------
// Bitmap renderers (horseshoe arcs + glossy twin buds)
// ---------------------------------------------------------------------------
private enum class ArcKind { Left, Right, Case }

private data class CanvasPalette(
    val widgetBg: Int,
    val track: Int,
    val budGlyph: Int,
    val caseStroke: Int,
)

private fun canvasPalette(night: Boolean): CanvasPalette = if (night) {
    CanvasPalette(
        widgetBg = Color(0xFF101417).toArgb(),
        track = Color(OGX_TRACK_NIGHT).toArgb(),
        budGlyph = Color(OGX_BUD_GLYPH_NIGHT).toArgb(),
        caseStroke = Color(OGX_CASE_STROKE_NIGHT).toArgb(),
    )
} else {
    CanvasPalette(
        widgetBg = Color(0xFFF2F6FA).toArgb(),
        track = Color(OGX_TRACK_DAY).toArgb(),
        budGlyph = Color(OGX_BUD_GLYPH_DAY).toArgb(),
        caseStroke = Color(OGX_CASE_STROKE_DAY).toArgb(),
    )
}

private fun withAlpha(color: Int, alpha: Float): Int {
    val a = (alpha.coerceIn(0f, 1f) * 255f).roundToInt()
    return (color and 0x00FFFFFF) or (a shl 24)
}

private fun renderBatteryArcBitmap(
    sizePx: Int,
    pct: Int,
    kind: ArcKind,
    charging: Boolean,
    connected: Boolean,
    night: Boolean,
    strokeView: Float,
): Bitmap {
    val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val s = sizePx / 48f
    val palette = canvasPalette(night)
    val arcRect = RectF(5.5f * s, 5.5f * s, 42.5f * s, 42.5f * s)

    val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = strokeView * s
        strokeCap = Paint.Cap.ROUND
    }
    arcPaint.color = palette.track
    canvas.drawArc(arcRect, 145f, 250f, false, arcPaint)

    val clamped = if (connected) pct.coerceIn(0, 100) else 0
    if (connected && clamped > 0) {
        arcPaint.color = when {
            clamped < 15 -> Color(OGX_ARC_RED).toArgb()
            clamped < 25 -> Color(OGX_ARC_AMBER).toArgb()
            else -> Color(OGX_ARC_GREEN).toArgb()
        }
        canvas.drawArc(arcRect, 145f, 250f * (clamped / 100f), false, arcPaint)
    }

    val glyphColor = if (connected) palette.budGlyph else Color(OGX_DISCONNECTED_GLYPH).toArgb()
    when (kind) {
        ArcKind.Left, ArcKind.Right -> drawBudGlyph(canvas, s, kind, glyphColor, palette.widgetBg)
        ArcKind.Case -> drawCaseGlyph(canvas, s, connected, charging, palette)
    }

    if (connected && charging) {
        drawChargingBolt(canvas, s, palette.widgetBg)
    }
    return bitmap
}

private fun drawBudGlyph(canvas: Canvas, s: Float, kind: ArcKind, color: Int, widgetBg: Int) {
    val left = kind == ArcKind.Left
    canvas.save()
    canvas.translate((if (left) 23.2f else 24.8f) * s, 24.6f * s)
    canvas.rotate(if (left) -14f else 14f)

    val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        this.color = color
    }
    canvas.drawOval(RectF(-4.6f * s, -6.7f * s, 4.6f * s, 4.3f * s), fill)
    val stemDx = if (left) 1.6f else -1.6f
    canvas.drawOval(
        RectF((stemDx - 2.7f) * s, (4.2f - 2.2f) * s, (stemDx + 2.7f) * s, (4.2f + 2.2f) * s),
        fill,
    )
    val holePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        this.color = withAlpha(widgetBg, 0.55f)
    }
    val holeX = if (left) -1.3f else 1.3f
    canvas.drawCircle(holeX * s, -2.2f * s, 1.2f * s, holePaint)
    canvas.restore()
}

private fun drawCaseGlyph(
    canvas: Canvas,
    s: Float,
    connected: Boolean,
    charging: Boolean,
    palette: CanvasPalette,
) {
    val color = if (connected) palette.caseStroke else Color(OGX_DISCONNECTED_GLYPH).toArgb()
    val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.9f * s
        this.color = color
    }
    canvas.drawRoundRect(
        RectF(16.2f * s, 19.4f * s, 31.8f * s, 28.8f * s),
        4.1f * s,
        4.1f * s,
        stroke,
    )
    val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.3f * s
        this.color = color
    }
    canvas.drawLine(16.8f * s, 23.3f * s, 31.2f * s, 23.3f * s, line)
    val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        this.color = if (connected && charging) Color(OGX_ARC_GREEN).toArgb() else color
    }
    canvas.drawCircle(24f * s, 25.8f * s, 1f * s, dot)
}

private fun drawChargingBolt(canvas: Canvas, s: Float, widgetBg: Int) {
    val path = Path().apply {
        moveTo(31.7f * s, 14.8f * s)
        lineTo(28.3f * s, 20.4f * s)
        lineTo(30.7f * s, 20.4f * s)
        lineTo(29.7f * s, 24.4f * s)
        lineTo(33.1f * s, 18.8f * s)
        lineTo(30.7f * s, 18.8f * s)
        close()
    }
    val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color(OGX_ARC_GREEN).toArgb()
    }
    canvas.drawPath(path, fill)
    val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 0.65f * s
        color = widgetBg
    }
    canvas.drawPath(path, stroke)
}

private fun renderTwinBudsBitmap(widthPx: Int, heightPx: Int, night: Boolean): Bitmap {
    val bitmap = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val scale = min(widthPx / 116f, heightPx / 68f)
    val offsetX = (widthPx - 116f * scale) / 2f
    val offsetY = (heightPx - 68f * scale) / 2f
    canvas.save()
    canvas.translate(offsetX, offsetY)
    canvas.scale(scale, scale)

    val shadow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = withAlpha(Color(0xFF000000).toArgb(), 0.42f)
    }
    canvas.drawOval(RectF(17f, 56.2f, 53f, 63.8f), shadow)
    canvas.drawOval(RectF(63f, 56.2f, 99f, 63.8f), shadow)

    drawGlossyBud(canvas, 34f, 34f, -14f, left = true, night = night)
    drawGlossyBud(canvas, 82f, 34f, 14f, left = false, night = night)
    canvas.restore()
    return bitmap
}

private fun drawGlossyBud(canvas: Canvas, cx: Float, cy: Float, rotation: Float, left: Boolean, night: Boolean) {
    canvas.save()
    canvas.translate(cx, cy)
    canvas.rotate(rotation)

    val bodyCx = if (left) -2f else 2f
    val bodyRect = RectF(bodyCx - 16.5f, -22f, bodyCx + 16.5f, 18f)
    if (night) {
        val auraRect = RectF(bodyRect.left - 5.5f, bodyRect.top - 5f, bodyRect.right + 5.5f, bodyRect.bottom + 5f)
        val auraPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            shader = RadialGradient(
                bodyRect.centerX(),
                bodyRect.centerY(),
                bodyRect.width() * 0.9f,
                intArrayOf(
                    withAlpha(Color(0xFF9FC4E4).toArgb(), 0.24f),
                    withAlpha(Color(0xFF9FC4E4).toArgb(), 0f),
                ),
                floatArrayOf(0f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawOval(auraRect, auraPaint)
    }

    val stemCx = if (left) 12f else -12f
    val stemRect = RectF(stemCx - 8.5f, 4f, stemCx + 8.5f, 16f)
    val stemFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color(0xFF171E24).toArgb()
    }
    canvas.drawOval(stemRect, stemFill)
    val stemStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.1f
        color = withAlpha(Color(0xFFC9D8E4).toArgb(), 0.55f)
    }
    canvas.drawOval(stemRect, stemStroke)

    val bodyFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        shader = RadialGradient(
            bodyRect.left + bodyRect.width() * (if (left) 0.35f else 0.65f),
            bodyRect.top + bodyRect.height() * 0.28f,
            bodyRect.width() * 0.72f,
            intArrayOf(
                Color(0xFF5F6F7B).toArgb(),
                Color(0xFF26313A).toArgb(),
                Color(0xFF0D1115).toArgb(),
            ),
            floatArrayOf(0f, 0.44f, 1f),
            Shader.TileMode.CLAMP,
        )
    }
    canvas.drawOval(bodyRect, bodyFill)
    val bodyStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.3f
        color = withAlpha(Color(0xFFC9D8E4).toArgb(), 0.72f)
    }
    canvas.drawOval(bodyRect, bodyStroke)

    val rimCx = if (left) -5.5f else 5.5f
    val rimRect = RectF(rimCx - 11f, -19.5f, rimCx + 11f, 7.5f)
    val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.4f
        shader = LinearGradient(
            rimRect.left,
            rimRect.top,
            rimRect.right,
            rimRect.bottom,
            intArrayOf(
                withAlpha(Color(0xFFFFFFFF).toArgb(), 0.78f),
                withAlpha(Color(0xFFFFFFFF).toArgb(), 0.20f),
                0x00FFFFFF,
            ),
            floatArrayOf(0f, 0.55f, 1f),
            Shader.TileMode.CLAMP,
        )
    }
    canvas.drawOval(rimRect, rimPaint)

    val highlightCx = if (left) -7f else 7f
    canvas.save()
    canvas.rotate(if (left) -18f else 18f, highlightCx, -9f)
    val highlight = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = withAlpha(Color(0xFFFFFFFF).toArgb(), 0.30f)
    }
    canvas.drawOval(RectF(highlightCx - 4.5f, -16f, highlightCx + 4.5f, -2f), highlight)
    canvas.restore()

    canvas.restore()
}