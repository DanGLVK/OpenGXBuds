@file:OptIn(androidx.compose.remote.creation.compose.ExperimentalRemoteCreationComposeApi::class)

package com.galaxybuds.client.widget

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Build
import android.util.Log
import android.widget.RemoteViews
import androidx.annotation.RequiresApi
import androidx.compose.remote.creation.compose.action.PendingIntentAction
import androidx.compose.remote.creation.compose.action.rememberPendingIntentAction
import androidx.compose.remote.creation.compose.action.valueChangeAction
import androidx.compose.remote.core.RcProfiles
import androidx.compose.remote.creation.compose.capture.RemoteCreationDisplayInfo
import androidx.compose.remote.creation.compose.capture.RemoteProfile
import androidx.compose.remote.creation.compose.capture.captureSingleRemoteDocument
import androidx.compose.remote.creation.compose.layout.RemoteAlignment
import androidx.compose.remote.creation.compose.layout.RemoteArrangement
import androidx.compose.remote.creation.compose.layout.RemoteBox
import androidx.compose.remote.creation.compose.layout.RemoteCanvas
import androidx.compose.remote.creation.compose.layout.RemoteCollapsibleRow
import androidx.compose.remote.creation.compose.layout.RemoteColumn
import androidx.compose.remote.creation.compose.layout.RemoteComposable
import androidx.compose.remote.creation.compose.layout.RemoteCornerRadius
import androidx.compose.remote.creation.compose.layout.RemoteDrawScope
import androidx.compose.remote.creation.compose.layout.RemoteOffset
import androidx.compose.remote.creation.compose.layout.RemoteRow
import androidx.compose.remote.creation.compose.layout.RemoteText
import androidx.compose.remote.creation.compose.layout.RemoteSize
import androidx.compose.remote.creation.compose.modifier.RemoteModifier
import androidx.compose.remote.creation.compose.modifier.background
import androidx.compose.remote.creation.compose.modifier.border
import androidx.compose.remote.creation.compose.modifier.clickable
import androidx.compose.remote.creation.compose.modifier.clip
import androidx.compose.remote.creation.compose.modifier.fillMaxSize
import androidx.compose.remote.creation.compose.modifier.fillMaxWidth
import androidx.compose.remote.creation.compose.modifier.height
import androidx.compose.remote.creation.compose.modifier.padding
import androidx.compose.remote.creation.compose.modifier.onTouchCancel
import androidx.compose.remote.creation.compose.modifier.onTouchDown
import androidx.compose.remote.creation.compose.modifier.onTouchUp
import androidx.compose.remote.creation.compose.modifier.scale
import androidx.compose.remote.creation.compose.modifier.size
import androidx.compose.remote.creation.compose.modifier.width
import androidx.compose.remote.creation.compose.shapes.RemoteRoundedCornerShape
import androidx.compose.remote.creation.compose.state.MutableRemoteInt
import androidx.compose.remote.creation.compose.state.RemoteColor
import androidx.compose.remote.creation.compose.state.RemoteFloat
import androidx.compose.remote.creation.compose.state.RemotePaint
import androidx.compose.remote.creation.compose.state.RemotePaintingStyle
import androidx.compose.remote.creation.compose.state.RemoteStrokeCap
import androidx.compose.remote.creation.compose.state.RemoteStrokeJoin
import androidx.compose.remote.creation.compose.state.RemoteTextUnit
import androidx.compose.remote.creation.compose.state.cos
import androidx.compose.remote.creation.compose.state.sin
import androidx.compose.remote.creation.compose.state.abs
import androidx.compose.remote.creation.compose.state.animateRemoteFloat
import androidx.compose.remote.creation.compose.state.rc
import androidx.compose.remote.creation.compose.state.rdp
import androidx.compose.remote.creation.compose.state.rf
import androidx.compose.remote.creation.compose.state.remotePath
import androidx.compose.remote.creation.compose.state.ri
import androidx.compose.remote.creation.compose.state.rs
import androidx.compose.remote.creation.compose.text.RemoteFontWeight
import androidx.compose.remote.creation.compose.text.RemoteTextAlign
import androidx.compose.remote.creation.compose.text.RemoteTextOverflow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.TextUnitType
import androidx.glance.appwidget.AppWidgetId
import androidx.glance.appwidget.state.updateAppWidgetState
import com.galaxybuds.client.MainActivity
import com.galaxybuds.client.R
import com.galaxybuds.client.core.NoiseControlMode
import kotlin.math.roundToInt
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

// ---------------------------------------------------------------------------
// Remote Compose renderer + Android 16 DrawInstructions bridge
//
// Compatibility isolation:
//  * Requires Android 16 (API 36, BAKLAVA). DrawInstructions also exists on
//    API 35, but is gated on 16 here because the framework player API level on
//    Android 16 is 6 and matches the API-6 widget capture profile.
//  * Requires RemoteViews.DrawInstructions.getSupportedVersion() >= 6. On
//    Android 16 the framework returns CoreDocument.getDocumentApiLevel() == 6.
//  * alpha26's built-in RcPlatformProfiles.WIDGETS_V6 and WIDGETS_V7 factory
//    lambdas construct writers without the RemoteWriterEvents callback, so
//    rememberPendingIntentAction throws ("Could not store the pendingIntent,
//    a RemoteWriterEvents is required"). We therefore use a custom
//    RemoteProfile(apiLevel = 6, profileFlags = PROFILE_WIDGETS), which has the
//    callback-preserving AndroidX writer and still encodes launcher widget id
//    actions (FIRST_ACTION_ID + pendingIntents index).
//  * RemoteViews(DrawInstructions) leaves getPackage() null and does not
//    parcel mApplication. Samsung HoneySpace launcher throws NPE on
//    getPackage(), so the DrawInstructions child is nested in a package-backed
//    FrameLayout RemoteViews. If a host still cannot apply it, fallback runs.
//  * Any lower SDK / lower player protocol, empty capture, unsupported
//    operation during capture, or DrawInstructions build/update exception is
//    logged with "isolated to Glance fallback" and routed to
//    GlanceEarbudsWidget (Glance 1.2.0).
// ---------------------------------------------------------------------------
internal object ExperimentalWidgetRenderer {
    private const val TAG = "RemoteComposeWidget"
    private const val ARC_SEED_PREFS = "earbuds_widget_arc_progress"
    private val renderMutex = Mutex()
    const val REQUIRED_REMOTE_API_LEVEL = 6L
    private const val DEFAULT_WIDTH_DP = 380f
    private const val DEFAULT_HEIGHT_DP = 180f

    fun isRemoteComposeSupported(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.BAKLAVA) {
            Log.i(
                TAG,
                "Remote Compose isolated to Glance fallback: Android API ${Build.VERSION.SDK_INT} " +
                    "is below Android 16 (API 36)"
            )
            return false
        }
        return isDrawInstructionsSupported()
    }

    @RequiresApi(Build.VERSION_CODES.BAKLAVA)
    private fun isDrawInstructionsSupported(): Boolean = try {
        val supported = RemoteViews.DrawInstructions.getSupportedVersion()
        if (supported >= REQUIRED_REMOTE_API_LEVEL) {
            Log.i(
                TAG,
                "DrawInstructions protocol $supported >= required $REQUIRED_REMOTE_API_LEVEL",
            )
            true
        } else {
            Log.w(
                TAG,
                "Remote Compose isolated to Glance fallback: DrawInstructions protocol $supported " +
                    "is below required $REQUIRED_REMOTE_API_LEVEL (WIDGETS_V6)"
            )
            false
        }
    } catch (t: Throwable) {
        Log.w(
            TAG,
            "Remote Compose isolated to Glance fallback: DrawInstructions.getSupportedVersion() failed",
            t,
        )
        false
    }

    suspend fun updateAll(context: Context): Boolean {
        val appContext = context.applicationContext
        val manager = AppWidgetManager.getInstance(appContext)
        val ids = manager.getAppWidgetIds(
            ComponentName(appContext, EarbudsControlWidgetReceiver::class.java)
        )
        if (ids.isEmpty()) return false
        for (widgetId in ids) {
            updateWidget(appContext, manager, widgetId)
        }
        return true
    }

    suspend fun updateWidget(
        context: Context,
        appWidgetManager: AppWidgetManager,
        widgetId: Int,
        previousModeOverride: NoiseControlMode? = null,
    ) {
        renderMutex.withLock {
            updateWidgetLocked(context, appWidgetManager, widgetId, previousModeOverride)
        }
    }

    @SuppressLint("RestrictedApi")
    private suspend fun updateWidgetLocked(
        context: Context,
        appWidgetManager: AppWidgetManager,
        widgetId: Int,
        previousModeOverride: NoiseControlMode?,
    ) {
        val appContext = context.applicationContext
        val snapshot = WidgetSnapshot.read(appContext)
        val labels = WidgetLabels.from(appContext)
        val (widthDp, heightDp) = widgetSizeDp(appContext, appWidgetManager, widgetId)

        if (isRemoteComposeSupported(appContext)) {
            try {
                val rawSeed = readArcSeed(appContext, widgetId)
                val previousPcts = if (previousModeOverride != null) {
                    rawSeed.copy(noiseMode = previousModeOverride)
                } else {
                    rawSeed
                }
                val frozenMode = rawSeed.noiseMode
                val modeForRender = if (!snapshot.connected) {
                    frozenMode ?: snapshot.noiseMode
                } else {
                    snapshot.noiseMode
                }
                val renderSnapshot = if (modeForRender != snapshot.noiseMode) {
                    snapshot.copy(noiseMode = modeForRender)
                } else {
                    snapshot
                }
                val remoteViews = renderRemoteViews(
                    context = appContext,
                    widgetId = widgetId,
                    widthDp = widthDp,
                    heightDp = heightDp,
                    snapshot = renderSnapshot,
                    labels = labels,
                    previousPcts = previousPcts,
                )
                appWidgetManager.updateAppWidget(widgetId, remoteViews)
                saveArcSeed(appContext, widgetId, renderSnapshot)
                EarbudsWidgetUpdater.recordRenderedSnapshot(snapshot)
                return
            } catch (t: Throwable) {
                Log.w(
                    TAG,
                    "Remote Compose capture/render failed for widget $widgetId; " +
                        "isolated to Glance fallback",
                    t,
                )
            }
        }
        updateWithGlanceFallback(appContext, widgetId)
        EarbudsWidgetUpdater.recordRenderedSnapshot(snapshot)
    }

    private fun widgetSizeDp(
        context: Context,
        appWidgetManager: AppWidgetManager,
        widgetId: Int,
    ): Pair<Float, Float> {
        val options = appWidgetManager.getAppWidgetOptions(widgetId)
        val minWidth = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0)
        val minHeight = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0)
        val maxWidth = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, 0)
        val maxHeight = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0)
        val landscape = context.resources.configuration.orientation ==
            Configuration.ORIENTATION_LANDSCAPE
        val width = listOf(
            if (landscape) maxWidth else minWidth,
            maxWidth,
            minWidth,
        ).firstOrNull { it > 0 }?.toFloat() ?: DEFAULT_WIDTH_DP
        val height = listOf(
            if (landscape) minHeight else maxHeight,
            maxHeight,
            minHeight,
        ).firstOrNull { it > 0 }?.toFloat() ?: DEFAULT_HEIGHT_DP
        return width to height
    }

    @RequiresApi(Build.VERSION_CODES.BAKLAVA)
    @SuppressLint("RestrictedApi")
    private suspend fun renderRemoteViews(
        context: Context,
        widgetId: Int,
        widthDp: Float,
        heightDp: Float,
        snapshot: WidgetSnapshot,
        labels: WidgetLabels,
        previousPcts: WidgetArcSeed,
    ): RemoteViews {
        val night = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        val spec = pickSpec(widthDp, heightDp)
        val scale = fitScale(widthDp, heightDp, spec)
        val metrics = context.resources.displayMetrics
        val widthPx = (widthDp * metrics.density).roundToInt().coerceAtLeast(1)
        val heightPx = (heightDp * metrics.density).roundToInt().coerceAtLeast(1)
        val fontScale = context.resources.configuration.fontScale.coerceIn(0.85f, 1.3f)
        val displayInfo = RemoteCreationDisplayInfo(
            width = widthPx,
            height = heightPx,
            densityDpi = metrics.densityDpi,
            fontScale = fontScale,
        )
        // alpha26's predefined WIDGETS_V6/WIDGETS_V7 profile factories construct
        // writers without the RemoteWriterEvents callback, so rememberPendingIntentAction
        // throws. Build the same API-6 capabilities with PROFILE_WIDGETS, which uses the
        // callback-preserving AndroidX writer and marks actions as launcher-widget IDs.
        val widgetProfile = RemoteProfile(
            apiLevel = REQUIRED_REMOTE_API_LEVEL.toInt(),
            profileFlags = RcProfiles.PROFILE_WIDGETS,
        )
        // Keep the capture display density (the default). Passing
        // RemoteDensity.Host here produced a live API-6 player with blank drawing
        // on the Android 16 widget host; re-verify on-device before changing.
        val captured = captureSingleRemoteDocument(
            context = context,
            creationDisplayInfo = displayInfo,
            profile = widgetProfile,
        ) {
            RemoteComposeEarbudsContent(
                widgetId = widgetId,
                snapshot = snapshot,
                labels = labels,
                night = night,
                spec = spec,
                scale = scale,
                widthDp = widthDp,
                heightDp = heightDp,
                previousPcts = previousPcts,
                fontScale = fontScale,
            )
        }
        if (captured.bytes.isEmpty()) {
            throw IllegalStateException("Remote Compose produced an empty document")
        }
        Log.i(
            TAG,
            "Captured Remote Compose document for widget $widgetId: " +
                "${captured.bytes.size} bytes, pendingIntents=${captured.pendingIntents.size}, " +
                "size=${widthPx}x$heightPx px",
        )
        val drawInstructions = RemoteViews.DrawInstructions.Builder(listOf(captured.bytes)).build()
        val drawViews = RemoteViews(drawInstructions)
        captured.pendingIntents.forEach { index, pendingIntent ->
            drawViews.setOnClickPendingIntent(
                PendingIntentAction.FIRST_ACTION_ID + index,
                pendingIntent,
            )
        }
        // RemoteViews(DrawInstructions) leaves getPackage() null. Samsung's HoneySpace
        // launcher dereferences it and crashes, and mApplication is not parceled for root
        // DrawInstructions RemoteViews. Nest the DrawInstructions child in a package-backed
        // FrameLayout so the host receives a valid package while the child still drives the
        // RemoteCompose player and its action IDs.
        val container = RemoteViews(context.packageName, R.layout.widget_remote_compose_container)
        container.addView(R.id.remote_compose_container, drawViews)
        return container
    }

    private fun readArcSeed(context: Context, widgetId: Int): WidgetArcSeed {
        val prefs = context.getSharedPreferences(ARC_SEED_PREFS, Context.MODE_PRIVATE)
        fun read(key: String): Int? = prefs.getInt("${key}_$widgetId", -1).takeIf { it >= 0 }
        return WidgetArcSeed(
            leftPct = read("left"),
            rightPct = read("right"),
            casePct = read("case"),
            noiseMode = prefs.getInt("mode_$widgetId", -1)
                .let { NoiseControlMode.entries.getOrNull(it) },
            connected = prefs.getInt("connected_$widgetId", -1)
                .takeIf { it >= 0 }?.let { it == 1 },
            inCase = prefs.getInt("in_case_$widgetId", -1)
                .takeIf { it >= 0 }?.let { it == 1 },
        )
    }

    internal fun clearArcSeed(context: Context, widgetId: Int) {
        context.getSharedPreferences(ARC_SEED_PREFS, Context.MODE_PRIVATE)
            .edit()
            .remove("left_$widgetId")
            .remove("right_$widgetId")
            .remove("case_$widgetId")
            .remove("mode_$widgetId")
            .remove("connected_$widgetId")
            .remove("in_case_$widgetId")
            .apply()
    }

    private fun saveArcSeed(context: Context, widgetId: Int, snapshot: WidgetSnapshot) {
        val editor = context.getSharedPreferences(ARC_SEED_PREFS, Context.MODE_PRIVATE)
            .edit()
            .putInt("left_$widgetId", snapshot.leftPct)
            .putInt("right_$widgetId", snapshot.rightPct)
            .putInt("case_$widgetId", snapshot.casePct)
            .putInt("connected_$widgetId", if (snapshot.connected) 1 else 0)
            .putInt("in_case_$widgetId", if (snapshot.inCase) 1 else 0)
        if (snapshot.connected) {
            editor.putInt("mode_$widgetId", snapshot.noiseMode.ordinal)
        }
        editor.apply()
    }

    @SuppressLint("RestrictedApi")
    private suspend fun updateWithGlanceFallback(context: Context, widgetId: Int) {
        try {
            val glanceId = AppWidgetId(widgetId)
            updateAppWidgetState(context, glanceId) { prefs ->
                prefs[WIDGET_REVISION_KEY] = (prefs[WIDGET_REVISION_KEY] ?: 0) + 1
            }
            GlanceEarbudsWidget().update(context, glanceId)
        } catch (t: Throwable) {
            Log.e(TAG, "Glance fallback failed for widget $widgetId", t)
        }
    }
}

// ---------------------------------------------------------------------------
// Remote palette / tokens (dark OpenGX + light Material You)
// ---------------------------------------------------------------------------
private val RtBgDark = Color(0xFF12161B).rc
private val RtBgLight = Color(0xFFF5F8FB).rc
private val RtBorderDark = Color(0x1EFFFFFF).rc
private val RtBorderLight = Color(0x140B1929).rc
private val RtTileBgDark = Color(0xFF0B0E11).rc
private val RtTileBgLight = Color(0xFFE4EBF2).rc
private val RtTileBgDimDark = Color(0xFF0E1216).rc
private val RtTileBgDimLight = Color(0xFFECF1F6).rc
private val RtTileIconDark = Color(0xFFD2DBE2).rc
private val RtTileIconLight = Color(0xFF2B3A48).rc
private val RtTileIconDimDark = Color(0x75D2DBE2).rc
private val RtTileIconDimLight = Color(0x752B3A48).rc
private val RtActiveTileBg = Color(0xFFA8CCF0).rc
private val RtActiveTileIcon = Color(0xFF0B1929).rc
private val RtDividerDark = Color(0x14FFFFFF).rc
private val RtDividerLight = Color(0x140B1929).rc
private val RtTextDark = Color(0xFFEDF2F6).rc
private val RtTextLight = Color(0xFF0F1822).rc
private val RtMutedDark = Color(0xFF94A1AC).rc
private val RtMutedLight = Color(0xFF536372).rc
private val RtStatusOn = Color(0xFF42D360).rc
private val RtStatusOff = Color(0xFF64717A).rc
private val RtTrackDark = Color(0xFF262E34).rc
private val RtTrackLight = Color(0xFFD0D9E2).rc
private val RtBudGlyphDark = Color(0xFFF2F6F8).rc
private val RtBudGlyphLight = Color(0xFF1F2C38).rc
private val RtCaseStrokeDark = Color(0xFFB5C2CC).rc
private val RtCaseStrokeLight = Color(0xFF465666).rc
private val RtArcGreen = Color(0xFF42D360).rc
private val RtArcRed = Color(0xFFEF5A5A).rc
private val RtArcAmber = Color(0xFFF5B942).rc
private val RtDisconnectedGlyph = Color(0xFF64717A).rc
private val RtShadowDark = Color(0x61000000).rc
private val RtShadowLight = Color(0x28000000).rc
private val RtBudBodyDark = Color(0xFF232A31).rc
private val RtBudBodyLight = Color(0xFF151A1F).rc
private val RtBudStemDark = Color(0xFF1C2228).rc
private val RtBudStemLight = Color(0xFF1E252C).rc
private val RtBudMidDark = Color(0xFF333D47).rc
private val RtBudMidLight = Color(0xFF2C3640).rc
private val RtBudEdgeDark = Color(0xFF627280).rc
private val RtBudEdgeLight = Color(0xFF3D4854).rc
private val RtBudSheenDark = Color(0xFF4D5B69).rc
private val RtBudSheenLight = Color(0xFF44515E).rc
private val RtBudGlintDark = Color(0xB8E6EEF5).rc
private val RtBudGlintLight = Color(0x99FFFFFF).rc
private val RtBudVentDark = Color(0xFF11161B).rc
private val RtBudVentLight = Color(0xFF0A0D10).rc
private val RtHoleMuted = Color(0x8C101417).rc
private val RtHoleMutedLight = Color(0x8CF2F6FA).rc

private data class RtPalette(
    val night: Boolean,
    val bg: RemoteColor,
    val border: RemoteColor,
    val tileBg: RemoteColor,
    val tileBgDim: RemoteColor,
    val tileIcon: RemoteColor,
    val tileIconDim: RemoteColor,
    val activeTileBg: RemoteColor,
    val activeTileIcon: RemoteColor,
    val divider: RemoteColor,
    val textPrimary: RemoteColor,
    val textMuted: RemoteColor,
    val track: RemoteColor,
    val budGlyph: RemoteColor,
    val caseStroke: RemoteColor,
    val hole: RemoteColor,
    val shadow: RemoteColor,
    val budBody: RemoteColor,
    val budStem: RemoteColor,
    val budMid: RemoteColor,
    val budEdge: RemoteColor,
    val budSheen: RemoteColor,
    val budGlint: RemoteColor,
    val budVent: RemoteColor,
)

private val DarkPalette = RtPalette(
    night = true,
    bg = RtBgDark,
    border = RtBorderDark,
    tileBg = RtTileBgDark,
    tileBgDim = RtTileBgDimDark,
    tileIcon = RtTileIconDark,
    tileIconDim = RtTileIconDimDark,
    activeTileBg = RtActiveTileBg,
    activeTileIcon = RtActiveTileIcon,
    divider = RtDividerDark,
    textPrimary = RtTextDark,
    textMuted = RtMutedDark,
    track = RtTrackDark,
    budGlyph = RtBudGlyphDark,
    caseStroke = RtCaseStrokeDark,
    hole = RtHoleMuted,
    shadow = RtShadowDark,
    budBody = RtBudBodyDark,
    budStem = RtBudStemDark,
    budMid = RtBudMidDark,
    budEdge = RtBudEdgeDark,
    budSheen = RtBudSheenDark,
    budGlint = RtBudGlintDark,
    budVent = RtBudVentDark,
)

private val LightPalette = RtPalette(
    night = false,
    bg = RtBgLight,
    border = RtBorderLight,
    tileBg = RtTileBgLight,
    tileBgDim = RtTileBgDimLight,
    tileIcon = RtTileIconLight,
    tileIconDim = RtTileIconDimLight,
    activeTileBg = RtActiveTileBg,
    activeTileIcon = RtActiveTileIcon,
    divider = RtDividerLight,
    textPrimary = RtTextLight,
    textMuted = RtMutedLight,
    track = RtTrackLight,
    budGlyph = RtBudGlyphLight,
    caseStroke = RtCaseStrokeLight,
    hole = RtHoleMutedLight,
    shadow = RtShadowLight,
    budBody = RtBudBodyLight,
    budStem = RtBudStemLight,
    budMid = RtBudMidLight,
    budEdge = RtBudEdgeLight,
    budSheen = RtBudSheenLight,
    budGlint = RtBudGlintLight,
    budVent = RtBudVentLight,
)

private fun paletteFor(night: Boolean): RtPalette = if (night) DarkPalette else LightPalette

private enum class TileMode(val stateIndex: Int, val appNoiseMode: NoiseControlMode) {
    Off(0, NoiseControlMode.Off),
    Ambient(1, NoiseControlMode.AmbientSound),
    Anc(2, NoiseControlMode.NoiseReduction),
}

private enum class RemoteArcKind { Left, Right, Case }

// alpha26 animation curve ids passed to animateRemoteFloat.
private const val CURVE_DECELERATE = 3
private const val CURVE_LINEAR = 4

private fun remoteTextUnit(value: Float): RemoteTextUnit =
    RemoteTextUnit(RemoteFloat(value), TextUnitType.Sp)

private fun tileModeForNoiseMode(mode: NoiseControlMode): TileMode = when (mode) {
    NoiseControlMode.Off -> TileMode.Off
    NoiseControlMode.AmbientSound -> TileMode.Ambient
    NoiseControlMode.NoiseReduction, NoiseControlMode.Adaptive -> TileMode.Anc
}

private fun shortLabel(mode: TileMode, labels: WidgetLabels): String = when (mode) {
    TileMode.Off -> labels.offShort
    TileMode.Ambient -> labels.ambientShort
    TileMode.Anc -> labels.ancShort
}

private fun fullLabel(mode: TileMode, labels: WidgetLabels): String = when (mode) {
    TileMode.Off -> labels.offFull
    TileMode.Ambient -> labels.ambientFull
    TileMode.Anc -> labels.ancFull
}

private fun pctText(pct: Int, connected: Boolean): String =
    if (connected) pct.toString() + "%" else "--"

private fun fullBatteryText(name: String, pct: Int, connected: Boolean): String =
    name + " " + pctText(pct, connected)

// ---------------------------------------------------------------------------
// Remote content root
// ---------------------------------------------------------------------------
private data class WidgetArcSeed(
    val leftPct: Int?,
    val rightPct: Int?,
    val casePct: Int?,
    val noiseMode: NoiseControlMode?,
    val connected: Boolean?,
    val inCase: Boolean?,
)


private fun remoteColorLerp(from: RemoteColor, to: RemoteColor, t: RemoteFloat): RemoteColor =
    from.copy(
        alpha = from.alpha + (to.alpha - from.alpha) * t,
        red = from.red + (to.red - from.red) * t,
        green = from.green + (to.green - from.green) * t,
        blue = from.blue + (to.blue - from.blue) * t,
    )

private data class RemoteWidgetAnimations(
    val leftLevel: RemoteFloat,
    val rightLevel: RemoteFloat,
    val caseLevel: RemoteFloat,
    val connectionLevel: RemoteFloat,
    val controlsLevel: RemoteFloat,
    val isDisconnecting: Boolean,
    val controlsLeaving: Boolean,
    val selectionProgress: RemoteFloat,
    val highlightAlpha: RemoteFloat,
    val pressOff: RemoteFloat,
    val pressAmb: RemoteFloat,
    val pressAnc: RemoteFloat,
    val pressedSlot: MutableRemoteInt,
    val previousMode: TileMode?,
    val ambientClockSeconds: Float,
    val fontScale: Float,
)

@SuppressLint("RestrictedApi")
@Composable
@RemoteComposable
private fun RemoteComposeEarbudsContent(
    widgetId: Int,
    snapshot: WidgetSnapshot,
    labels: WidgetLabels,
    night: Boolean,
    spec: OgxSpec,
    scale: Float,
    widthDp: Float,
    heightDp: Float,
    previousPcts: WidgetArcSeed,
    fontScale: Float,
) {
    val palette = paletteFor(night)
    val connected = snapshot.connected
    // On disconnect freeze the displayed mode at the last active mode, even if
    // the live status cache has already reset to Off.
    val displaySnapshot = if (!connected && previousPcts.noiseMode != null) {
        snapshot.copy(noiseMode = previousPcts.noiseMode)
    } else {
        snapshot
    }
    val pressedSlot: MutableRemoteInt = remember { MutableRemoteInt(-1) }
    val openAppAction = rememberPendingIntentAction { context ->
        buildOpenAppPendingIntent(context, widgetId)
    }
    val currentTileMode = tileModeForNoiseMode(displaySnapshot.noiseMode)
    val animations = remoteAnimationsForBranch(
        snapshot = displaySnapshot,
        connected = connected,
        pressedSlot = pressedSlot,
        previousPcts = previousPcts,
        currentMode = currentTileMode,
        fontScale = fontScale,
    )
    val shape = RemoteRoundedCornerShape((spec.radius * scale).rdp)
    var rootModifier = RemoteModifier.fillMaxSize()
    if (!connected) {
        // Clickable paints alpha26's hard-coded white ripple before later modifiers;
        // the following background/border/clip overpaint it.
        rootModifier = rootModifier.clickable(openAppAction)
    }
    rootModifier = rootModifier
        .clip(shape)
        .background(palette.bg)
        .border((1f * scale).rdp, palette.border, shape)
    RemoteBox(modifier = rootModifier) {
        when (spec) {
            COMPACT_2X1 -> RemoteCompact2x1(
                widgetId, displaySnapshot, labels, palette, scale, heightDp, connected, currentTileMode,
                animations = animations, openAppAction = openAppAction,
            )
            STRIP_3X1 -> RemoteStrip3x1(
                widgetId, displaySnapshot, labels, palette, scale, heightDp, connected, currentTileMode,
                animations, openAppAction,
            )
            BAR_4X1 -> RemoteBar4x1(
                widgetId, displaySnapshot, labels, palette, scale, heightDp, connected, currentTileMode,
                animations, openAppAction,
            )
            SQUARE_2X2 -> RemoteSquare2x2(
                widgetId, displaySnapshot, labels, palette, scale, heightDp, connected, currentTileMode,
                animations, openAppAction,
            )
            SIX_BY_THREE -> RemoteSixByThree(
                widgetId, displaySnapshot, labels, palette, scale, widthDp, heightDp, connected, currentTileMode,
                animations, openAppAction,
            )
            SIX_BY_TWO -> RemoteSixByTwo(
                widgetId, displaySnapshot, labels, palette, scale, widthDp, heightDp, connected, currentTileMode,
                animations, openAppAction,
            )
            else -> RemoteHero4x2(
                widgetId, displaySnapshot, labels, palette, scale, widthDp, heightDp, connected, currentTileMode,
                animations, openAppAction,
            )
        }
    }
}

private fun remoteAnimationsForBranch(
    snapshot: WidgetSnapshot,
    connected: Boolean,
    pressedSlot: MutableRemoteInt,
    previousPcts: WidgetArcSeed,
    currentMode: TileMode,
    fontScale: Float,
): RemoteWidgetAnimations {
    val connectionDuration = 0.30f
    val levelDuration = 0.45f
    val selectionDuration = 0.28f
    val pressDuration = 0.11f
    val highlightDuration = 0.28f

    val previousModeNoise = previousPcts.noiseMode
    val previousMode = previousModeNoise?.let(::tileModeForNoiseMode)
    val previousConnected = previousPcts.connected
    val targetConnection = if (connected) 1f else 0f
    val initialConnection = when {
        previousConnected == null || previousConnected == connected -> targetConnection
        connected -> 0f
        else -> 1f
    }
    val connectionLevel = animateRemoteFloat(
        targetConnection.rf,
        connectionDuration, CURVE_DECELERATE, null, initialConnection, Float.NaN,
    )
    val controlsEnabled = connected && !snapshot.inCase
    val previousControlsActive = when {
        previousConnected == null -> controlsEnabled
        !previousConnected -> false
        previousPcts.inCase == null -> controlsEnabled
        else -> !previousPcts.inCase
    }
    val controlsLevel = animateRemoteFloat(
        (if (controlsEnabled) 1f else 0f).rf,
        connectionDuration, CURVE_DECELERATE, null,
        if (previousControlsActive) 1f else 0f,
        Float.NaN,
    )
    val isDisconnecting = previousConnected == true && !connected
    val controlsLeaving = previousControlsActive && !controlsEnabled

    fun levelFor(pct: Int, previousPct: Int?): RemoteFloat {
        val target = pct.coerceIn(0, 100) / 100f
        val initial = previousPct?.coerceIn(0, 100)?.div(100f) ?: target
        return animateRemoteFloat(target.rf, levelDuration, CURVE_DECELERATE, null, initial, Float.NaN)
    }

    val isReconnecting = previousConnected == false && connected
    val selectionInitial = if (previousMode == currentMode || isReconnecting) 1f else 0f
    val selectionProgress = animateRemoteFloat(
        1f.rf,
        selectionDuration, CURVE_DECELERATE, null, selectionInitial, Float.NaN,
    )

    fun pressScale(slotIndex: Int): RemoteFloat = animateRemoteFloat(
        pressedSlot.isEqualTo(slotIndex.ri).select(0.95f.rf, 1f.rf),
        pressDuration, CURVE_DECELERATE, null, 1f, Float.NaN,
    )

    val highlightStartsVisible = previousMode == currentMode || isReconnecting

    return RemoteWidgetAnimations(
        leftLevel = levelFor(snapshot.leftPct, previousPcts.leftPct),
        rightLevel = levelFor(snapshot.rightPct, previousPcts.rightPct),
        caseLevel = levelFor(snapshot.casePct, previousPcts.casePct),
        connectionLevel = connectionLevel,
        controlsLevel = controlsLevel,
        isDisconnecting = isDisconnecting,
        controlsLeaving = controlsLeaving,
        selectionProgress = selectionProgress,
        highlightAlpha = animateRemoteFloat(
            1f.rf,
            highlightDuration, CURVE_DECELERATE, null,
            if (highlightStartsVisible) 1f else 0.55f,
            Float.NaN,
        ),
        pressOff = pressScale(0),
        pressAmb = pressScale(1),
        pressAnc = pressScale(2),
        pressedSlot = pressedSlot,
        previousMode = previousMode,
        ambientClockSeconds = 300f,
        fontScale = fontScale,
    )
}

private fun Boolean.rb(): androidx.compose.remote.creation.compose.state.RemoteBoolean =
    androidx.compose.remote.creation.compose.state.RemoteBoolean(this)

// alpha26's clickable modifier always paints its own hard-coded ~1s white ripple
// (ClickModifierOperation2), with no color/shape/duration control. Open-app areas
// are large, so paint the matching card background immediately after clickable to
// cover the ripple while keeping click semantics/accessibility intact.
private fun RemoteModifier.openAppOnTap(
    enabled: Boolean,
    action: androidx.compose.remote.creation.compose.action.RemoteAction,
    coverColor: androidx.compose.remote.creation.compose.state.RemoteColor,
): RemoteModifier = if (enabled) clickable(action).background(coverColor) else this

// ---------------------------------------------------------------------------
// Five prototype layouts
// ---------------------------------------------------------------------------
@SuppressLint("RestrictedApi")
@Composable
@RemoteComposable
private fun RemoteCompact2x1(
    widgetId: Int,
    snapshot: WidgetSnapshot,
    labels: WidgetLabels,
    palette: RtPalette,
    s: Float,
    hostHeightDp: Float,
    connected: Boolean,
    currentMode: TileMode,
    animations: RemoteWidgetAnimations,
    openAppAction: androidx.compose.remote.creation.compose.action.RemoteAction,
) {
    val controlsEnabled = connected && !snapshot.inCase
    val colorLevel = animations.controlsLevel
    val vPad = 8f * s
    val pillH = modeButtonHeightDp(54f, s, hostHeightDp, vPad)
    val pillRadius = (16f * s).coerceIn(12f, 18f)
    val shape = RemoteRoundedCornerShape(pillRadius.rdp)
    val pillBaseBg = remoteColorLerp(palette.tileBgDim, palette.tileBg, colorLevel)
    val pillFgIcon = remoteColorLerp(
        palette.tileIconDim,
        palette.activeTileIcon,
        animations.highlightAlpha * colorLevel,
    )
    val pillFgText = remoteColorLerp(
        palette.tileIconDim,
        palette.activeTileIcon,
        animations.highlightAlpha * colorLevel,
    )
    val pressScale = animations.let {
        when (currentMode) {
            TileMode.Off -> it.pressOff
            TileMode.Ambient -> it.pressAmb
            TileMode.Anc -> it.pressAnc
        }
    }
    RemoteRow(
        modifier = RemoteModifier
            .fillMaxSize()
            .padding(horizontal = (10f * s).rdp, vertical = vPad.rdp),
        verticalAlignment = RemoteAlignment.CenterVertically,
    ) {
        RemoteCollapsibleRow(
            modifier = RemoteModifier.width((78f * s).rdp).openAppOnTap(connected, openAppAction, palette.bg),
            verticalAlignment = RemoteAlignment.CenterVertically,
        ) {
            RemoteArcColumn(
                pct = snapshot.leftPct,
                kind = RemoteArcKind.Left,
                charging = snapshot.leftCharging,
                connected = connected,
                palette = palette,
                arcSize = 36f * s,
                stroke = 3.9f,
                labelConnected = pctText(snapshot.leftPct, true), labelDisconnected = pctText(snapshot.leftPct, false),
                labelSize = 10f * s,
                labelColor = palette.textPrimary,
                topGap = 2f * s,
                width = 36f * s,
                level = animations.leftLevel, connectionLevel = animations.connectionLevel, clockDurationSeconds = animations.ambientClockSeconds, fontScale = animations.fontScale, isDisconnecting = animations.isDisconnecting,
            )
            RemoteBox(RemoteModifier.width((6f * s).rdp).height((1f * s).rdp))
            RemoteArcColumn(
                pct = snapshot.rightPct,
                kind = RemoteArcKind.Right,
                charging = snapshot.rightCharging,
                connected = connected,
                palette = palette,
                arcSize = 36f * s,
                stroke = 3.9f,
                labelConnected = pctText(snapshot.rightPct, true), labelDisconnected = pctText(snapshot.rightPct, false),
                labelSize = 10f * s,
                labelColor = palette.textPrimary,
                topGap = 2f * s,
                width = 36f * s,
                level = animations.rightLevel, connectionLevel = animations.connectionLevel, clockDurationSeconds = animations.ambientClockSeconds, fontScale = animations.fontScale, isDisconnecting = animations.isDisconnecting,
            )
        }
        RemoteBox(
            modifier = RemoteModifier.width((10f * s).rdp).height((34f * s).rdp),
            contentAlignment = RemoteAlignment.Center,
        ) {
            RemoteBox(RemoteModifier.width((1f * s).rdp).height((34f * s).rdp).background(palette.divider))
        }
        var pillModifier = RemoteModifier
            .weight(1f.rf)
            .height(pillH.rdp)
            .scale(pressScale)
            .clip(shape)
            .background(pillBaseBg)
        if (controlsEnabled) {
            val pending = rememberPendingIntentAction { context ->
                buildNoisePendingIntent(context, widgetId, cycle = true, mode = null)
            }
            val slotIndex = currentMode.stateIndex
            pillModifier = pillModifier
                .onTouchDown(valueChangeAction(animations.pressedSlot, slotIndex.ri))
                .onTouchUp(valueChangeAction(animations.pressedSlot, (-1).ri))
                .onTouchCancel(valueChangeAction(animations.pressedSlot, (-1).ri))
                .clickable(pending)
        }
        RemoteBox(modifier = pillModifier, contentAlignment = RemoteAlignment.Center) {
            if (controlsEnabled || animations.controlsLeaving) {
                RemoteCanvas(modifier = RemoteModifier.fillMaxSize()) {
                    val ch = remote.component.height
                    val radiusPx = ch * (pillRadius / pillH)
                    val highlightPaint = RemotePaint().apply {
                        style = RemotePaintingStyle.Fill
                        color = palette.activeTileBg.copy(alpha = animations.highlightAlpha * colorLevel)
                    }
                    drawRoundRect(
                        highlightPaint,
                        topLeft = RemoteOffset(0f.rf, 0f.rf),
                        size = RemoteSize(remote.component.width, ch),
                        cornerRadius = RemoteCornerRadius(radiusPx, radiusPx),
                    )
                }
            }
            RemoteColumn(
                horizontalAlignment = RemoteAlignment.CenterHorizontally,
                verticalArrangement = RemoteArrangement.Center,
            ) {
                RemoteNoiseIconCanvas(
                    mode = currentMode,
                    color = pillFgIcon,
                    size = (20f * s).coerceIn(16f, 22f),
                )
                RemoteBox(RemoteModifier.height((2f * s).rdp))
                RemoteText(
                    text = shortLabel(currentMode, labels).rs,
                    color = pillFgText,
                    fontSize = remoteTextUnit((10f * s).coerceIn(9f, 11.5f)),
                    fontWeight = RemoteFontWeight.Bold,
                    maxLines = 1,
                    overflow = RemoteTextOverflow.Ellipsis,
                    textAlign = RemoteTextAlign.Center,
                )
            }
        }
    }
}

@SuppressLint("RestrictedApi")
@Composable
@RemoteComposable
private fun RemoteStrip3x1(
    widgetId: Int,
    snapshot: WidgetSnapshot,
    labels: WidgetLabels,
    palette: RtPalette,
    s: Float,
    hostHeightDp: Float,
    connected: Boolean,
    currentMode: TileMode,
    animations: RemoteWidgetAnimations,
    openAppAction: androidx.compose.remote.creation.compose.action.RemoteAction,
) {
    val controlsEnabled = connected && !snapshot.inCase
    val vPad = 8f * s
    val trackH = modeButtonHeightDp(54f, s, hostHeightDp, vPad)
    RemoteRow(
        modifier = RemoteModifier
            .fillMaxSize()
            .padding(horizontal = (10f * s).rdp, vertical = vPad.rdp),
        verticalAlignment = RemoteAlignment.CenterVertically,
    ) {
        RemoteCollapsibleRow(
            modifier = RemoteModifier.width((100f * s).rdp).openAppOnTap(connected, openAppAction, palette.bg),
            verticalAlignment = RemoteAlignment.CenterVertically,
        ) {
            RemoteArcColumn(
                pct = snapshot.leftPct, kind = RemoteArcKind.Left, charging = snapshot.leftCharging,
                connected = connected, palette = palette, arcSize = 30f * s, stroke = 3.9f,
                labelConnected = pctText(snapshot.leftPct, true), labelDisconnected = pctText(snapshot.leftPct, false), labelSize = 9.5f * s,
                labelColor = palette.textPrimary,
                topGap = 2f * s, width = 32f * s, level = animations.leftLevel, connectionLevel = animations.connectionLevel, clockDurationSeconds = animations.ambientClockSeconds, fontScale = animations.fontScale, isDisconnecting = animations.isDisconnecting,
            )
            RemoteBox(RemoteModifier.width((2f * s).rdp).height((1f * s).rdp))
            RemoteArcColumn(
                pct = snapshot.rightPct, kind = RemoteArcKind.Right, charging = snapshot.rightCharging,
                connected = connected, palette = palette, arcSize = 30f * s, stroke = 3.9f,
                labelConnected = pctText(snapshot.rightPct, true), labelDisconnected = pctText(snapshot.rightPct, false), labelSize = 9.5f * s,
                labelColor = palette.textPrimary,
                topGap = 2f * s, width = 32f * s, level = animations.rightLevel, connectionLevel = animations.connectionLevel, clockDurationSeconds = animations.ambientClockSeconds, fontScale = animations.fontScale, isDisconnecting = animations.isDisconnecting,
            )
            RemoteBox(RemoteModifier.width((2f * s).rdp).height((1f * s).rdp))
            RemoteArcColumn(
                pct = snapshot.casePct, kind = RemoteArcKind.Case, charging = snapshot.caseCharging,
                connected = connected, palette = palette, arcSize = 30f * s, stroke = 3.9f,
                labelConnected = pctText(snapshot.casePct, true), labelDisconnected = pctText(snapshot.casePct, false), labelSize = 9.5f * s,
                labelColor = palette.textPrimary,
                topGap = 2f * s, width = 32f * s, level = animations.caseLevel, connectionLevel = animations.connectionLevel, clockDurationSeconds = animations.ambientClockSeconds, fontScale = animations.fontScale, isDisconnecting = animations.isDisconnecting,
            )
        }
        RemoteBox(
            modifier = RemoteModifier.width((10f * s).rdp).height((34f * s).rdp),
            contentAlignment = RemoteAlignment.Center,
        ) {
            RemoteBox(RemoteModifier.width((1f * s).rdp).height((34f * s).rdp).background(palette.divider))
        }
        RemoteModeTrack(
            widgetId = widgetId,
            currentMode = currentMode,
            labels = labels,
            palette = palette,
            controlsEnabled = controlsEnabled,
            useShort = true,
            height = trackH,
            radius = (12f * s).coerceIn(10f, 15f),
            iconSize = (18f * s).coerceIn(15f, 20f),
            labelSize = (9f * s).coerceIn(8.5f, 10.5f),
            gap = 3f * s,
            animations = animations,
            modifier = RemoteModifier.weight(1f.rf),
        )
    }
}

@SuppressLint("RestrictedApi")
@Composable
@RemoteComposable
private fun RemoteBar4x1(
    widgetId: Int,
    snapshot: WidgetSnapshot,
    labels: WidgetLabels,
    palette: RtPalette,
    s: Float,
    hostHeightDp: Float,
    connected: Boolean,
    currentMode: TileMode,
    animations: RemoteWidgetAnimations,
    openAppAction: androidx.compose.remote.creation.compose.action.RemoteAction,
) {
    val controlsEnabled = connected && !snapshot.inCase
    val vPad = 10f * s
    val trackH = modeButtonHeightDp(54f, s, hostHeightDp, vPad)
    RemoteRow(
        modifier = RemoteModifier
            .fillMaxSize()
            .padding(horizontal = (12f * s).rdp, vertical = vPad.rdp),
        verticalAlignment = RemoteAlignment.CenterVertically,
    ) {
        RemoteRow(
            modifier = RemoteModifier.width((160f * s).rdp).openAppOnTap(connected, openAppAction, palette.bg),
            verticalAlignment = RemoteAlignment.CenterVertically,
        ) {
            RemoteTwinBuds(sizeWidth = 34f * s, sizeHeight = 24f * s, night = palette.night)
            RemoteBox(RemoteModifier.width((8f * s).rdp).height((1f * s).rdp))
            RemoteCollapsibleRow(
                modifier = RemoteModifier.width((118f * s).rdp),
                verticalAlignment = RemoteAlignment.CenterVertically,
            ) {
                RemoteArcColumn(
                    pct = snapshot.leftPct, kind = RemoteArcKind.Left, charging = snapshot.leftCharging,
                    connected = connected, palette = palette, arcSize = 36f * s, stroke = 3.9f,
                    labelConnected = pctText(snapshot.leftPct, true), labelDisconnected = pctText(snapshot.leftPct, false), labelSize = 9.5f * s,
                    labelColor = palette.textPrimary,
                    topGap = 2f * s, width = 36f * s, level = animations.leftLevel, connectionLevel = animations.connectionLevel, clockDurationSeconds = animations.ambientClockSeconds, fontScale = animations.fontScale, isDisconnecting = animations.isDisconnecting,
                )
                RemoteBox(RemoteModifier.width((5f * s).rdp).height((1f * s).rdp))
                RemoteArcColumn(
                    pct = snapshot.rightPct, kind = RemoteArcKind.Right, charging = snapshot.rightCharging,
                    connected = connected, palette = palette, arcSize = 36f * s, stroke = 3.9f,
                    labelConnected = pctText(snapshot.rightPct, true), labelDisconnected = pctText(snapshot.rightPct, false), labelSize = 9.5f * s,
                    labelColor = palette.textPrimary,
                    topGap = 2f * s, width = 36f * s, level = animations.rightLevel, connectionLevel = animations.connectionLevel, clockDurationSeconds = animations.ambientClockSeconds, fontScale = animations.fontScale, isDisconnecting = animations.isDisconnecting,
                )
                RemoteBox(RemoteModifier.width((5f * s).rdp).height((1f * s).rdp))
                RemoteArcColumn(
                    pct = snapshot.casePct, kind = RemoteArcKind.Case, charging = snapshot.caseCharging,
                    connected = connected, palette = palette, arcSize = 36f * s, stroke = 3.9f,
                    labelConnected = pctText(snapshot.casePct, true), labelDisconnected = pctText(snapshot.casePct, false), labelSize = 9.5f * s,
                    labelColor = palette.textPrimary,
                    topGap = 2f * s, width = 36f * s, level = animations.caseLevel, connectionLevel = animations.connectionLevel, clockDurationSeconds = animations.ambientClockSeconds, fontScale = animations.fontScale, isDisconnecting = animations.isDisconnecting,
                )
            }
        }
        RemoteBox(
            modifier = RemoteModifier.width((12f * s).rdp).height((36f * s).rdp),
            contentAlignment = RemoteAlignment.Center,
        ) {
            RemoteBox(RemoteModifier.width((1f * s).rdp).height((36f * s).rdp).background(palette.divider))
        }
        RemoteModeTrack(
            widgetId = widgetId,
            currentMode = currentMode,
            labels = labels,
            palette = palette,
            controlsEnabled = controlsEnabled,
            useShort = true,
            height = trackH,
            radius = (13f * s).coerceIn(11f, 15f),
            iconSize = (18f * s).coerceIn(16f, 20f),
            labelSize = (10f * s).coerceIn(9f, 11f),
            gap = 3f * s,
            animations = animations,
            modifier = RemoteModifier.weight(1f.rf),
        )
    }
}

@SuppressLint("RestrictedApi")
@Composable
@RemoteComposable
private fun RemoteSquare2x2(
    widgetId: Int,
    snapshot: WidgetSnapshot,
    labels: WidgetLabels,
    palette: RtPalette,
    s: Float,
    hostHeightDp: Float,
    connected: Boolean,
    currentMode: TileMode,
    animations: RemoteWidgetAnimations,
    openAppAction: androidx.compose.remote.creation.compose.action.RemoteAction,
) {
    val controlsEnabled = connected && !snapshot.inCase
    val pad = 12f * s
    val trackH = modeButtonHeightDp(52f, s, hostHeightDp, pad)
    RemoteColumn(
        modifier = RemoteModifier.fillMaxSize().padding(pad.rdp),
    ) {
        RemoteRow(
            modifier = RemoteModifier
                .height((22f * s * animations.fontScale.coerceAtLeast(1f)).rdp)
                .fillMaxWidth()
                .openAppOnTap(connected, openAppAction, palette.bg),
            verticalAlignment = RemoteAlignment.CenterVertically,
        ) {
            RemoteTwinBuds(sizeWidth = 22f * s, sizeHeight = 16f * s, night = palette.night)
            RemoteBox(RemoteModifier.width((6f * s).rdp).height((1f * s).rdp))
            RemoteText(
                text = snapshot.deviceName.rs,
                color = palette.textPrimary,
                fontSize = remoteTextUnit(11.5f * s),
                fontWeight = RemoteFontWeight.SemiBold,
                maxLines = 1,
                overflow = RemoteTextOverflow.Ellipsis,
                modifier = RemoteModifier.weight(1f.rf),
            )
            RemoteBox(RemoteModifier.width((6f * s).rdp).height((1f * s).rdp))
            RemoteStatusDot(connected = connected, connectionLevel = animations.connectionLevel, clockDurationSeconds = animations.ambientClockSeconds, size = 6f * s)
        }
        RemoteBox(RemoteModifier.weight(1f.rf))
        RemoteRow(
            modifier = RemoteModifier.height((54f * s).rdp).fillMaxWidth(),
            verticalAlignment = RemoteAlignment.CenterVertically,
        ) {
            RemoteArcColumn(
                pct = snapshot.leftPct, kind = RemoteArcKind.Left, charging = snapshot.leftCharging,
                connected = connected, palette = palette, arcSize = 38f * s, stroke = 3.9f,
                labelConnected = pctText(snapshot.leftPct, true),
                labelDisconnected = pctText(snapshot.leftPct, false),
                labelSize = 9.5f * s, labelColor = palette.textPrimary,
                topGap = 2f * s, width = 46f * s,
                level = animations.leftLevel, connectionLevel = animations.connectionLevel, clockDurationSeconds = animations.ambientClockSeconds, fontScale = animations.fontScale, isDisconnecting = animations.isDisconnecting,
            )
            RemoteBox(RemoteModifier.weight(1f.rf))
            RemoteArcColumn(
                pct = snapshot.rightPct, kind = RemoteArcKind.Right, charging = snapshot.rightCharging,
                connected = connected, palette = palette, arcSize = 38f * s, stroke = 3.9f,
                labelConnected = pctText(snapshot.rightPct, true),
                labelDisconnected = pctText(snapshot.rightPct, false),
                labelSize = 9.5f * s, labelColor = palette.textPrimary,
                topGap = 2f * s, width = 46f * s,
                level = animations.rightLevel, connectionLevel = animations.connectionLevel, clockDurationSeconds = animations.ambientClockSeconds, fontScale = animations.fontScale, isDisconnecting = animations.isDisconnecting,
            )
            RemoteBox(RemoteModifier.weight(1f.rf))
            RemoteArcColumn(
                pct = snapshot.casePct, kind = RemoteArcKind.Case, charging = snapshot.caseCharging,
                connected = connected, palette = palette, arcSize = 38f * s, stroke = 3.9f,
                labelConnected = pctText(snapshot.casePct, true),
                labelDisconnected = pctText(snapshot.casePct, false),
                labelSize = 9.5f * s, labelColor = palette.textPrimary,
                topGap = 2f * s, width = 46f * s,
                level = animations.caseLevel, connectionLevel = animations.connectionLevel, clockDurationSeconds = animations.ambientClockSeconds, fontScale = animations.fontScale, isDisconnecting = animations.isDisconnecting,
            )
        }
        RemoteBox(RemoteModifier.weight(1f.rf))
        RemoteModeTrack(
            widgetId = widgetId,
            currentMode = currentMode,
            labels = labels,
            palette = palette,
            controlsEnabled = controlsEnabled,
            useShort = true,
            height = trackH,
            radius = (12f * s).coerceIn(10f, 15f),
            iconSize = (18f * s).coerceIn(16f, 20f),
            labelSize = (9.5f * s).coerceIn(8.5f, 11f),
            gap = 3f * s,
            animations = animations,
            modifier = RemoteModifier.fillMaxWidth(),
        )
    }
}

@SuppressLint("RestrictedApi")
@Composable
@RemoteComposable
private fun RemoteHero4x2(
    widgetId: Int,
    snapshot: WidgetSnapshot,
    labels: WidgetLabels,
    palette: RtPalette,
    s: Float,
    hostWidthDp: Float,
    hostHeightDp: Float,
    connected: Boolean,
    currentMode: TileMode,
    animations: RemoteWidgetAnimations,
    openAppAction: androidx.compose.remote.creation.compose.action.RemoteAction,
) {
    val controlsEnabled = connected && !snapshot.inCase
    val hPad = 16f * s
    val vPad = 14f * s
    val trackH = modeButtonHeightDp(54f, s, hostHeightDp, vPad)
    val trackW = modeTrackWidthDp(hostWidthDp, hPad)
    RemoteColumn(
        modifier = RemoteModifier
            .fillMaxSize()
            .padding(horizontal = hPad.rdp, vertical = vPad.rdp),
        horizontalAlignment = RemoteAlignment.CenterHorizontally,
    ) {
        RemoteBox(RemoteModifier.weight(0.35f.rf))
        RemoteRow(
            modifier = RemoteModifier.fillMaxWidth(),
            verticalAlignment = RemoteAlignment.CenterVertically,
        ) {
            RemoteColumn(
                modifier = RemoteModifier.weight(1f.rf).openAppOnTap(connected, openAppAction, palette.bg),
            ) {
                RemoteTwinBuds(sizeWidth = 76f * s, sizeHeight = 48f * s, night = palette.night)
                RemoteBox(RemoteModifier.height((2f * s).rdp))
                RemoteText(
                    text = snapshot.deviceName.rs,
                    color = palette.textPrimary,
                    fontSize = remoteTextUnit(13f * s),
                    fontWeight = RemoteFontWeight.Bold,
                    maxLines = 1,
                    overflow = RemoteTextOverflow.Ellipsis,
                )
                RemoteBox(RemoteModifier.height((1f * s).rdp))
                RemoteRow(verticalAlignment = RemoteAlignment.CenterVertically) {
                    RemoteStatusDot(connected = connected, connectionLevel = animations.connectionLevel, clockDurationSeconds = animations.ambientClockSeconds, size = 6f * s)
                    RemoteBox(RemoteModifier.width((5f * s).rdp).height((1f * s).rdp))
                    RemoteText(
                        text = (if (connected) labels.connected else labels.disconnected).rs,
                        color = palette.textMuted,
                        fontSize = remoteTextUnit(10f * s),
                        fontWeight = RemoteFontWeight.Medium,
                        maxLines = 1,
                    )
                }
            }
            RemoteBox(RemoteModifier.width((8f * s).rdp).height((1f * s).rdp))
            RemoteCollapsibleRow(
                modifier = RemoteModifier.openAppOnTap(connected, openAppAction, palette.bg),
                verticalAlignment = RemoteAlignment.CenterVertically,
            ) {
                RemoteArcColumn(
                    pct = snapshot.leftPct, kind = RemoteArcKind.Left, charging = snapshot.leftCharging,
                    connected = connected, palette = palette, arcSize = 46f * s, stroke = 4.1f,
                    labelConnected = pctText(snapshot.leftPct, true), labelDisconnected = pctText(snapshot.leftPct, false),
                    labelSize = 10f * s, labelColor = palette.textPrimary,
                    topGap = 3f * s,
                    width = 52f * s, level = animations.leftLevel, connectionLevel = animations.connectionLevel, clockDurationSeconds = animations.ambientClockSeconds, fontScale = animations.fontScale, isDisconnecting = animations.isDisconnecting,
                )
                RemoteBox(RemoteModifier.width((10f * s).rdp).height((1f * s).rdp))
                RemoteArcColumn(
                    pct = snapshot.rightPct, kind = RemoteArcKind.Right, charging = snapshot.rightCharging,
                    connected = connected, palette = palette, arcSize = 46f * s, stroke = 4.1f,
                    labelConnected = pctText(snapshot.rightPct, true), labelDisconnected = pctText(snapshot.rightPct, false),
                    labelSize = 10f * s, labelColor = palette.textPrimary,
                    topGap = 3f * s,
                    width = 52f * s, level = animations.rightLevel, connectionLevel = animations.connectionLevel, clockDurationSeconds = animations.ambientClockSeconds, fontScale = animations.fontScale, isDisconnecting = animations.isDisconnecting,
                )
                RemoteBox(RemoteModifier.width((10f * s).rdp).height((1f * s).rdp))
                RemoteArcColumn(
                    pct = snapshot.casePct, kind = RemoteArcKind.Case, charging = snapshot.caseCharging,
                    connected = connected, palette = palette, arcSize = 46f * s, stroke = 4.1f,
                    labelConnected = pctText(snapshot.casePct, true), labelDisconnected = pctText(snapshot.casePct, false),
                    labelSize = 10f * s, labelColor = palette.textPrimary,
                    topGap = 3f * s,
                    width = 52f * s, level = animations.caseLevel, connectionLevel = animations.connectionLevel, clockDurationSeconds = animations.ambientClockSeconds, fontScale = animations.fontScale, isDisconnecting = animations.isDisconnecting,
                )
            }
        }
        RemoteBox(RemoteModifier.weight(0.65f.rf))
        RemoteModeTrack(
            widgetId = widgetId,
            currentMode = currentMode,
            labels = labels,
            palette = palette,
            controlsEnabled = controlsEnabled,
            useShort = hostWidthDp < 330f,
            height = trackH,
            radius = (14f * s).coerceIn(12f, 16f),
            iconSize = (19f * s).coerceIn(17f, 21f),
            labelSize = (11f * s).coerceIn(9.5f, 12f),
            gap = 4f * s,
            animations = animations,
            modifier = RemoteModifier.width(trackW.rdp),
        )
    }
}

// ---------------------------------------------------------------------------
// Components
// ---------------------------------------------------------------------------
@SuppressLint("RestrictedApi")
@Composable
@RemoteComposable
private fun RemoteSixByTwo(
    widgetId: Int,
    snapshot: WidgetSnapshot,
    labels: WidgetLabels,
    palette: RtPalette,
    s: Float,
    hostWidthDp: Float,
    hostHeightDp: Float,
    connected: Boolean,
    currentMode: TileMode,
    animations: RemoteWidgetAnimations,
    openAppAction: androidx.compose.remote.creation.compose.action.RemoteAction,
) {
    val controlsEnabled = connected && !snapshot.inCase
    val hPad = 18f * s
    val vPad = 14f * s
    val trackH = modeButtonHeightDp(54f, s, hostHeightDp, vPad)
    val trackW = modeTrackWidthDp(hostWidthDp, hPad)
    RemoteColumn(
        modifier = RemoteModifier
            .fillMaxSize()
            .padding(horizontal = hPad.rdp, vertical = vPad.rdp),
        horizontalAlignment = RemoteAlignment.CenterHorizontally,
    ) {
        RemoteBox(RemoteModifier.weight(0.35f.rf))
        RemoteRow(
            modifier = RemoteModifier.fillMaxWidth(),
            verticalAlignment = RemoteAlignment.CenterVertically,
        ) {
            RemoteColumn(
                modifier = RemoteModifier.weight(1f.rf).openAppOnTap(connected, openAppAction, palette.bg),
            ) {
                RemoteTwinBuds(sizeWidth = 168f * s, sizeHeight = 98f * s, night = palette.night)
                RemoteBox(RemoteModifier.height((4f * s).rdp))
                RemoteText(
                    text = snapshot.deviceName.rs,
                    color = palette.textPrimary,
                    fontSize = remoteTextUnit(16.5f * s),
                    fontWeight = RemoteFontWeight.Bold,
                    maxLines = 1,
                    overflow = RemoteTextOverflow.Ellipsis,
                )
                RemoteBox(RemoteModifier.height((2f * s).rdp))
                RemoteRow(verticalAlignment = RemoteAlignment.CenterVertically) {
                    RemoteStatusDot(connected = connected, connectionLevel = animations.connectionLevel, clockDurationSeconds = animations.ambientClockSeconds, size = 7f * s)
                    RemoteBox(RemoteModifier.width((5f * s).rdp).height((1f * s).rdp))
                    RemoteText(
                        text = (if (connected) labels.connected else labels.disconnected).rs,
                        color = palette.textMuted,
                        fontSize = remoteTextUnit(11f * s),
                        fontWeight = RemoteFontWeight.Medium,
                        maxLines = 1,
                    )
                }
            }
            RemoteBox(RemoteModifier.width((14f * s).rdp).height((1f * s).rdp))
            RemoteCollapsibleRow(
                modifier = RemoteModifier.openAppOnTap(connected, openAppAction, palette.bg),
                verticalAlignment = RemoteAlignment.CenterVertically,
            ) {
                RemoteArcColumn(
                    pct = snapshot.leftPct, kind = RemoteArcKind.Left, charging = snapshot.leftCharging,
                    connected = connected, palette = palette, arcSize = 62f * s, stroke = 4.2f,
                    labelConnected = pctText(snapshot.leftPct, true), labelDisconnected = pctText(snapshot.leftPct, false),
                    labelSize = 12f * s, labelColor = palette.textPrimary,
                    topGap = 4f * s,
                    width = 66f * s, level = animations.leftLevel, connectionLevel = animations.connectionLevel, clockDurationSeconds = animations.ambientClockSeconds, fontScale = animations.fontScale, isDisconnecting = animations.isDisconnecting,
                )
                RemoteBox(RemoteModifier.width((12f * s).rdp).height((1f * s).rdp))
                RemoteArcColumn(
                    pct = snapshot.rightPct, kind = RemoteArcKind.Right, charging = snapshot.rightCharging,
                    connected = connected, palette = palette, arcSize = 62f * s, stroke = 4.2f,
                    labelConnected = pctText(snapshot.rightPct, true), labelDisconnected = pctText(snapshot.rightPct, false),
                    labelSize = 12f * s, labelColor = palette.textPrimary,
                    topGap = 4f * s,
                    width = 66f * s, level = animations.rightLevel, connectionLevel = animations.connectionLevel, clockDurationSeconds = animations.ambientClockSeconds, fontScale = animations.fontScale, isDisconnecting = animations.isDisconnecting,
                )
                RemoteBox(RemoteModifier.width((12f * s).rdp).height((1f * s).rdp))
                RemoteArcColumn(
                    pct = snapshot.casePct, kind = RemoteArcKind.Case, charging = snapshot.caseCharging,
                    connected = connected, palette = palette, arcSize = 62f * s, stroke = 4.2f,
                    labelConnected = pctText(snapshot.casePct, true), labelDisconnected = pctText(snapshot.casePct, false),
                    labelSize = 12f * s, labelColor = palette.textPrimary,
                    topGap = 4f * s,
                    width = 66f * s, level = animations.caseLevel, connectionLevel = animations.connectionLevel, clockDurationSeconds = animations.ambientClockSeconds, fontScale = animations.fontScale, isDisconnecting = animations.isDisconnecting,
                )
            }
        }
        RemoteBox(RemoteModifier.weight(0.65f.rf))
        RemoteModeTrack(
            widgetId = widgetId,
            currentMode = currentMode,
            labels = labels,
            palette = palette,
            controlsEnabled = controlsEnabled,
            useShort = false,
            height = trackH,
            radius = (14f * s).coerceIn(12f, 16f),
            iconSize = (19f * s).coerceIn(17f, 21f),
            labelSize = (11.5f * s).coerceIn(10f, 12f),
            gap = 4f * s,
            animations = animations,
            modifier = RemoteModifier.width(trackW.rdp),
        )
    }
}

@SuppressLint("RestrictedApi")
@Composable
@RemoteComposable
private fun RemoteSixByThree(
    widgetId: Int,
    snapshot: WidgetSnapshot,
    labels: WidgetLabels,
    palette: RtPalette,
    s: Float,
    hostWidthDp: Float,
    hostHeightDp: Float,
    connected: Boolean,
    currentMode: TileMode,
    animations: RemoteWidgetAnimations,
    openAppAction: androidx.compose.remote.creation.compose.action.RemoteAction,
) {
    val controlsEnabled = connected && !snapshot.inCase
    val hPad = 18f * s
    val vPad = (12f * s).coerceAtLeast(8f)
    val trackH = modeButtonHeightDp(54f, s, hostHeightDp, vPad)
    val trackW = modeTrackWidthDp(hostWidthDp, hPad)
    RemoteColumn(
        modifier = RemoteModifier
            .fillMaxSize()
            .padding(horizontal = hPad.rdp, vertical = vPad.rdp),
        horizontalAlignment = RemoteAlignment.CenterHorizontally,
    ) {
        RemoteColumn(
            modifier = RemoteModifier.fillMaxWidth().openAppOnTap(connected, openAppAction, palette.bg),
            horizontalAlignment = RemoteAlignment.CenterHorizontally,
        ) {
            RemoteTwinBuds(sizeWidth = 152f * s, sizeHeight = 88f * s, night = palette.night)
            RemoteBox(RemoteModifier.height((4f * s).rdp))
            RemoteText(
                text = snapshot.deviceName.rs,
                color = palette.textPrimary,
                fontSize = remoteTextUnit(19f * s),
                fontWeight = RemoteFontWeight.Bold,
                maxLines = 1,
                overflow = RemoteTextOverflow.Ellipsis,
                textAlign = RemoteTextAlign.Center,
            )
            RemoteBox(RemoteModifier.height((2f * s).rdp))
            RemoteRow(verticalAlignment = RemoteAlignment.CenterVertically) {
                RemoteStatusDot(connected = connected, connectionLevel = animations.connectionLevel, clockDurationSeconds = animations.ambientClockSeconds, size = 7f * s)
                RemoteBox(RemoteModifier.width((6f * s).rdp).height((1f * s).rdp))
                RemoteText(
                    text = (if (connected) labels.connected else labels.disconnected).rs,
                    color = palette.textMuted,
                    fontSize = remoteTextUnit(12f * s),
                    fontWeight = RemoteFontWeight.Medium,
                    maxLines = 1,
                )
            }
        }
        RemoteBox(RemoteModifier.weight(1f.rf))
        RemoteRow(
            modifier = RemoteModifier.fillMaxWidth().openAppOnTap(connected, openAppAction, palette.bg),
            verticalAlignment = RemoteAlignment.CenterVertically,
        ) {
            RemoteBox(
                modifier = RemoteModifier.weight(1f.rf),
                contentAlignment = RemoteAlignment.Center,
            ) {
                RemoteArcColumn(
                    pct = snapshot.leftPct, kind = RemoteArcKind.Left, charging = snapshot.leftCharging,
                    connected = connected, palette = palette, arcSize = 60f * s, stroke = 4.3f,
                    labelConnected = fullBatteryText(labels.leftFull, snapshot.leftPct, true), labelDisconnected = fullBatteryText(labels.leftFull, snapshot.leftPct, false),
                    labelSize = 12f * s, labelColor = palette.textPrimary,
                    topGap = 4f * s,
                    width = null, level = animations.leftLevel, connectionLevel = animations.connectionLevel, clockDurationSeconds = animations.ambientClockSeconds, fontScale = animations.fontScale, isDisconnecting = animations.isDisconnecting,
                )
            }
            RemoteBox(
                modifier = RemoteModifier.weight(1f.rf),
                contentAlignment = RemoteAlignment.Center,
            ) {
                RemoteArcColumn(
                    pct = snapshot.rightPct, kind = RemoteArcKind.Right, charging = snapshot.rightCharging,
                    connected = connected, palette = palette, arcSize = 60f * s, stroke = 4.3f,
                    labelConnected = fullBatteryText(labels.rightFull, snapshot.rightPct, true), labelDisconnected = fullBatteryText(labels.rightFull, snapshot.rightPct, false),
                    labelSize = 12f * s, labelColor = palette.textPrimary,
                    topGap = 4f * s,
                    width = null, level = animations.rightLevel, connectionLevel = animations.connectionLevel, clockDurationSeconds = animations.ambientClockSeconds, fontScale = animations.fontScale, isDisconnecting = animations.isDisconnecting,
                )
            }
            RemoteBox(
                modifier = RemoteModifier.weight(1f.rf),
                contentAlignment = RemoteAlignment.Center,
            ) {
                RemoteArcColumn(
                    pct = snapshot.casePct, kind = RemoteArcKind.Case, charging = snapshot.caseCharging,
                    connected = connected, palette = palette, arcSize = 60f * s, stroke = 4.3f,
                    labelConnected = fullBatteryText(labels.caseFull, snapshot.casePct, true), labelDisconnected = fullBatteryText(labels.caseFull, snapshot.casePct, false),
                    labelSize = 12f * s, labelColor = palette.textPrimary,
                    topGap = 4f * s,
                    width = null, level = animations.caseLevel, connectionLevel = animations.connectionLevel, clockDurationSeconds = animations.ambientClockSeconds, fontScale = animations.fontScale, isDisconnecting = animations.isDisconnecting,
                )
            }
        }
        RemoteBox(RemoteModifier.weight(1f.rf))
        RemoteModeTrack(
            widgetId = widgetId,
            currentMode = currentMode,
            labels = labels,
            palette = palette,
            controlsEnabled = controlsEnabled,
            useShort = hostWidthDp < 330f,
            height = trackH,
            radius = (14f * s).coerceIn(12f, 16f),
            iconSize = (19f * s).coerceIn(17f, 21f),
            labelSize = (11.5f * s).coerceIn(10f, 12f),
            gap = 4f * s,
            animations = animations,
            modifier = RemoteModifier.width(trackW.rdp),
        )
    }
}

@SuppressLint("RestrictedApi")
@Composable
@RemoteComposable
private fun RemoteModeTrack(
    widgetId: Int,
    currentMode: TileMode,
    labels: WidgetLabels,
    palette: RtPalette,
    controlsEnabled: Boolean,
    useShort: Boolean,
    height: Float,
    radius: Float,
    iconSize: Float,
    labelSize: Float,
    gap: Float,
    animations: RemoteWidgetAnimations,
    modifier: RemoteModifier,
) {
    val pressScales = listOf(animations.pressOff, animations.pressAmb, animations.pressAnc)
    val currentIdx = currentMode.stateIndex
    val prevIdx = animations.previousMode?.stateIndex ?: currentIdx
    val progress = animations.selectionProgress
    val pillIndex = RemoteFloat(prevIdx.toFloat()) +
        progress * (currentIdx - prevIdx).toFloat()
    val colorLevel = animations.controlsLevel
    val labelFontScale = animations.fontScale.coerceAtMost(if (useShort) 1.15f else 1.0f)
    val animBaseBg = remoteColorLerp(palette.tileBgDim, palette.tileBg, colorLevel)
    val animInactiveColor = remoteColorLerp(palette.tileIconDim, palette.tileIcon, colorLevel)
    val activeColor = palette.activeTileIcon

    val insetDp = gap.coerceIn(3f, 4f)
    val outerRadiusDp = radius + insetDp
    val outerShape = RemoteRoundedCornerShape(outerRadiusDp.rdp)
    val slotShape = RemoteRoundedCornerShape(radius.rdp)

    // Strict three-layer stack inside a cohesive recessed segmented track:
    // outer pill container, smoothly decelerating active pill, foreground row.
    RemoteBox(
        modifier = modifier
            .height(height.rdp)
            .clip(outerShape)
            .background(animBaseBg)
            .border(0.75f.rdp, palette.border, outerShape),
    ) {
        // Layer 1: single elevated sliding pill inset cleanly inside the track.
        RemoteCanvas(modifier = RemoteModifier.fillMaxSize()) {
            val cw = remote.component.width
            val ch = remote.component.height
            val pxPerDp = ch / height
            val insetPx = pxPerDp * insetDp
            val innerW = cw - insetPx * 2f.rf
            val innerH = ch - insetPx * 2f.rf
            val slotW = innerW / 3f.rf
            val radiusPx = pxPerDp * radius
            val pillX = insetPx + slotW * pillIndex
            val pillPivot = RemoteOffset(pillX + slotW / 2f, ch / 2f)
            scale(pressScales[currentIdx], pivot = pillPivot) {
                val pillPaint = RemotePaint().apply {
                    style = RemotePaintingStyle.Fill
                    color = palette.activeTileBg.copy(alpha = colorLevel)
                }
                drawRoundRect(
                    pillPaint,
                    topLeft = RemoteOffset(pillX, insetPx),
                    size = RemoteSize(slotW, innerH),
                    cornerRadius = RemoteCornerRadius(radiusPx, radiusPx),
                )
            }
        }

        // Layer 2: transparent foreground row with clipped rounded touch targets,
        // continuous color crossfades, and optically centered icons/labels.
        RemoteRow(
            modifier = RemoteModifier
                .fillMaxSize()
                .padding(insetDp.rdp),
            verticalAlignment = RemoteAlignment.CenterVertically,
        ) {
            for (idx in 0..2) {
                val tileMode = TileMode.entries[idx]
                var slotModifier = RemoteModifier
                    .weight(1f.rf)
                    .fillMaxSize()
                    .clip(slotShape)
                if (controlsEnabled) {
                    val pending = rememberPendingIntentAction { context ->
                        buildNoisePendingIntent(context, widgetId, cycle = false, mode = tileMode)
                    }
                    val slotIndex = tileMode.stateIndex
                    slotModifier = slotModifier
                        .onTouchDown(valueChangeAction(animations.pressedSlot, slotIndex.ri))
                        .onTouchUp(valueChangeAction(animations.pressedSlot, (-1).ri))
                        .onTouchCancel(valueChangeAction(animations.pressedSlot, (-1).ri))
                        .clickable(pending)
                }
                RemoteBox(modifier = slotModifier) {
                    RemoteCanvas(modifier = RemoteModifier.fillMaxSize()) {
                        val cw = remote.component.width
                        val ch = remote.component.height
                        val delta = pillIndex - RemoteFloat(idx.toFloat())
                        val distance = abs(delta)
                        val proximity = distance.isLessThan(1f.rf).select(1f.rf - distance, 0f.rf)
                        val mix = proximity * colorLevel
                        val color = remoteColorLerp(animInactiveColor, activeColor, mix)
                        val press = animations.let { pressScales[idx] }
                        scale(press, pivot = center) {
                            val innerHeight = (height - insetDp * 2f).coerceAtLeast(1f)
                            val iconPx = ch * (iconSize / innerHeight)
                            val iconLeft = cw / 2f - iconPx / 2f
                            val iconTop = ch * 0.37f.rf - iconPx / 2f
                            translate(iconLeft, iconTop) {
                                scale(iconPx / 24f.rf, iconPx / 24f.rf, pivot = RemoteOffset(0f.rf, 0f.rf)) {
                                    drawNoiseGlyph24(tileMode, color)
                                }
                            }
                            val textPaint = RemotePaint().apply {
                                style = RemotePaintingStyle.Fill
                                this.color = color
                                textSize = ch * (labelSize / innerHeight) * labelFontScale
                                fontFeatureSettings = "tnum"
                            }
                            val candidateFull = fullLabel(tileMode, labels)
                            val label = if (useShort || candidateFull.length > 15) {
                                shortLabel(tileMode, labels)
                            } else {
                                candidateFull
                            }
                            clipRect(left = 0f.rf, top = 0f.rf, right = cw, bottom = ch) {
                                drawAnchoredText(
                                    label.rs,
                                    cw / 2f,
                                    ch * 0.74f.rf,
                                    textPaint,
                                    0f.rf,
                                    0f.rf,
                                    0,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
@SuppressLint("RestrictedApi")
@Composable
@RemoteComposable
private fun RemoteArcColumn(
    pct: Int,
    kind: RemoteArcKind,
    charging: Boolean,
    connected: Boolean,
    palette: RtPalette,
    arcSize: Float,
    stroke: Float,
    labelConnected: String,
    labelDisconnected: String,
    labelSize: Float,
    labelColor: RemoteColor,
    topGap: Float,
    width: Float?,
    level: RemoteFloat,
    connectionLevel: RemoteFloat,
    clockDurationSeconds: Float,
    fontScale: Float,
    isDisconnecting: Boolean,
) {
    var modifier: RemoteModifier = RemoteModifier
    if (width != null) modifier = modifier.width(width.rdp)
    val maxChars = maxOf(
        labelConnected.replace(Regex("\\d+"), "100").length,
        labelDisconnected.length,
        4,
    )
    val labelFontScale = fontScale.coerceAtMost(if (width != null) 1.15f else 1.12f)
    val boxWidthDp = width ?: (maxChars * labelSize * 0.68f * labelFontScale)
    RemoteColumn(
        modifier = modifier,
        horizontalAlignment = RemoteAlignment.CenterHorizontally,
    ) {
        RemoteCanvas(modifier = RemoteModifier.size(arcSize.rdp)) {
            drawBatteryArc(
                pct = pct,
                kind = kind,
                charging = charging,
                connected = connected,
                palette = palette,
                strokeView = stroke,
                level = level,
                connectionLevel = connectionLevel,
                clockDurationSeconds = clockDurationSeconds,
                isDisconnecting = isDisconnecting,
            )
        }
        RemoteBox(RemoteModifier.height(topGap.rdp))
        RemoteCanvas(
            modifier = RemoteModifier
                .width(boxWidthDp.rdp)
                .height((labelSize * 1.42f * labelFontScale).rdp),
        ) {
            val cw = remote.component.width
            val ch = remote.component.height
            val textSizePx = cw * (labelSize / boxWidthDp) * labelFontScale
            val connectedPaint = RemotePaint().apply {
                style = RemotePaintingStyle.Fill
                color = labelColor.copy(alpha = connectionLevel)
                textSize = textSizePx
                fontFeatureSettings = "tnum"
            }
            val disconnectedPaint = RemotePaint().apply {
                style = RemotePaintingStyle.Fill
                color = labelColor.copy(alpha = 1f.rf - connectionLevel)
                textSize = textSizePx
                fontFeatureSettings = "tnum"
            }
            drawAnchoredText(
                labelConnected.rs,
                cw / 2f,
                ch / 2f,
                connectedPaint,
                0f.rf,
                0f.rf,
                0,
            )
            drawAnchoredText(
                labelDisconnected.rs,
                cw / 2f,
                ch / 2f,
                disconnectedPaint,
                0f.rf,
                0f.rf,
                0,
            )
        }
    }
}

@SuppressLint("RestrictedApi")
@Composable
@RemoteComposable
private fun RemoteNoiseIconCanvas(
    mode: TileMode,
    color: RemoteColor,
    size: Float,
) {
    RemoteCanvas(modifier = RemoteModifier.size(size.rdp)) {
        val cw = remote.component.width
        val ch = remote.component.height
        scale(cw / 24f, ch / 24f, pivot = RemoteOffset(0f.rf, 0f.rf)) {
            drawNoiseGlyph24(mode, color)
        }
    }
}

@SuppressLint("RestrictedApi")
private fun RemoteDrawScope.drawNoiseGlyph24(
    mode: TileMode,
    color: RemoteColor,
) {
    val stroke = RemotePaint().apply {
        style = RemotePaintingStyle.Stroke
        strokeWidth = 2f.rf
        strokeCap = RemoteStrokeCap.Round
        strokeJoin = RemoteStrokeJoin.Round
        this.color = color
    }
    val fill = RemotePaint().apply {
        style = RemotePaintingStyle.Fill
        this.color = color
    }
    when (mode) {
                    TileMode.Off -> {
                        // Match Material BluetoothDisabled: complete upper-right and
                        // lower-left rune halves with clean breaks around the slash,
                        // avoiding a background-colored cutout that erased the rune.
                        val upperWing = remotePath {
                            moveTo(12f.rf, 8f.rf)
                            lineTo(12f.rf, 3.5f.rf)
                            lineTo(16.5f.rf, 8f.rf)
                            lineTo(14.2f.rf, 10.3f.rf)
                        }
                        val lowerSpine = remotePath {
                            moveTo(12f.rf, 15.8f.rf)
                            lineTo(12f.rf, 20.5f.rf)
                            lineTo(15.2f.rf, 17.3f.rf)
                        }
                        val lowerLeft = remotePath {
                            moveTo(7.5f.rf, 16.5f.rf)
                            lineTo(9.8f.rf, 14.2f.rf)
                        }
                        drawPath(upperWing, stroke)
                        drawPath(lowerSpine, stroke)
                        drawPath(lowerLeft, stroke)
                        drawLine(stroke, RemoteOffset(4.5f.rf, 4.5f.rf), RemoteOffset(19.5f.rf, 19.5f.rf))
                    }
                    TileMode.Ambient -> {
                        val speaker = remotePath {
                            moveTo(4.5f.rf, 9.5f.rf)
                            horizontalLineToRelative(3.3f.rf)
                            lineToRelative(4.7f.rf, -4f.rf)
                            verticalLineToRelative(13f.rf)
                            lineToRelative(-4.7f.rf, -4f.rf)
                            horizontalLineTo(4.5f.rf)
                            arcToRelative(
                                1f.rf, 1f.rf, 0f.rf, false.rb(), true.rb(),
                                -1f.rf, -1f.rf,
                            )
                            verticalLineToRelative(-3f.rf)
                            arcToRelative(
                                1f.rf, 1f.rf, 0f.rf, false.rb(), true.rb(),
                                1f.rf, -1f.rf,
                            )
                            close()
                        }
                        drawPath(speaker, fill)
                        val wave1 = remotePath {
                            moveTo(16f.rf, 9f.rf)
                            arcToRelative(
                                4.2f.rf, 4.2f.rf, 0f.rf, false.rb(), true.rb(),
                                0f.rf, 6f.rf,
                            )
                        }
                        drawPath(wave1, stroke)
                        val wave2Paint = RemotePaint().apply {
                            style = RemotePaintingStyle.Stroke
                            strokeWidth = 1.8f.rf
                            strokeCap = RemoteStrokeCap.Round
                            this.color = color
                        }
                        val wave2 = remotePath {
                            moveTo(18.6f.rf, 6.8f.rf)
                            arcToRelative(
                                7.4f.rf, 7.4f.rf, 0f.rf, false.rb(), true.rb(),
                                0f.rf, 10.4f.rf,
                            )
                        }
                        drawPath(wave2, wave2Paint)
                    }
                    TileMode.Anc -> {
                        val ear = remotePath {
                            moveTo(9f.rf, 10.5f.rf)
                            arcToRelative(
                                4.8f.rf, 4.8f.rf, 0f.rf, false.rb(), true.rb(),
                                9.5f.rf, 1f.rf,
                            )
                            curveToRelative(
                                0f.rf, 2.6f.rf,
                                -1.7f.rf, 3.8f.rf,
                                -2.6f.rf, 5.2f.rf,
                            )
                            curveToRelative(
                                -0.7f.rf, 1.1f.rf,
                                -0.8f.rf, 2.4f.rf,
                                -2.1f.rf, 2.8f.rf,
                            )
                            arcToRelative(
                                2.3f.rf, 2.3f.rf, 0f.rf, false.rb(), true.rb(),
                                -2.8f.rf, -1.5f.rf,
                            )
                        }
                        drawPath(ear, stroke)
                        val inner = remotePath {
                            moveTo(12.2f.rf, 11f.rf)
                            arcToRelative(
                                2.1f.rf, 2.1f.rf, 0f.rf, false.rb(), true.rb(),
                                3.7f.rf, 1.2f.rf,
                            )
                            curveToRelative(
                                0f.rf, 1.2f.rf,
                                -1f.rf, 1.8f.rf,
                                -1.5f.rf, 2.6f.rf,
                            )
                        }
                        drawPath(inner, stroke)
                        val outerPaint = RemotePaint().apply {
                            style = RemotePaintingStyle.Stroke
                            strokeWidth = 1.95f.rf
                            strokeCap = RemoteStrokeCap.Round
                            strokeJoin = RemoteStrokeJoin.Round
                            this.color = color
                        }
                        val outer = remotePath {
                            moveTo(6.4f.rf, 6.8f.rf)
                            arcToRelative(
                                8.5f.rf, 8.5f.rf, 0f.rf, false.rb(), false.rb(),
                                -1.2f.rf, 9.4f.rf,
                            )
                        }
                        drawPath(outer, outerPaint)
                    }
                }
}

@SuppressLint("RestrictedApi")
@Composable
@RemoteComposable
private fun RemoteStatusDot(
    connected: Boolean,
    connectionLevel: RemoteFloat,
    clockDurationSeconds: Float,
    size: Float,
) {
    RemoteCanvas(modifier = RemoteModifier.size(size.rdp)) {
        // A long-lived linear animation keeps the RemoteCompose player ticking
        // while connected so the ambient pulse actually advances.
        val pulseDuration = clockDurationSeconds + 61f
        val clock = if (connected) {
            animateRemoteFloat(1f.rf, pulseDuration, CURVE_LINEAR, null, 0f, Float.NaN)
        } else {
            0f.rf
        }
        val pulse = if (connected) {
            0.55f.rf + 0.45f.rf * ((sin(clock * pulseDuration * 1.9f) + 1f.rf) / 2f.rf)
        } else {
            1f.rf
        }
        val paint = RemotePaint().apply {
            style = RemotePaintingStyle.Fill
            color = remoteColorLerp(
                RtStatusOff,
                RtStatusOn.copy(alpha = pulse),
                connectionLevel,
            )
        }
        drawCircle(paint, radius = remote.component.width / 2f, center = center)
    }
}

@SuppressLint("RestrictedApi")
@Composable
@RemoteComposable
private fun RemoteTwinBuds(sizeWidth: Float, sizeHeight: Float, night: Boolean) {
    val palette = paletteFor(night)
    RemoteCanvas(modifier = RemoteModifier.size(sizeWidth.rdp, sizeHeight.rdp)) {
        val cw = remote.component.width
        val ch = remote.component.height
        val sx = cw / 116f
        val sy = ch / 68f
        val shadow = RemotePaint().apply {
            style = RemotePaintingStyle.Fill
            color = palette.shadow
        }
        drawOval(
            shadow,
            topLeft = RemoteOffset(sx * 19f, sy * 56.5f),
            size = RemoteSize(sx * 32f, sy * 6.4f),
        )
        drawOval(
            shadow,
            topLeft = RemoteOffset(sx * 65f, sy * 56.5f),
            size = RemoteSize(sx * 32f, sy * 6.4f),
        )
        drawGlossyBud(
            centerX = sx * 34f,
            centerY = sy * 34f,
            rotation = (-14f).rf,
            left = true,
            sx = sx,
            sy = sy,
            palette = palette,
        )
        drawGlossyBud(
            centerX = sx * 82f,
            centerY = sy * 34f,
            rotation = 14f.rf,
            left = false,
            sx = sx,
            sy = sy,
            palette = palette,
        )
    }
}

// ---------------------------------------------------------------------------
// Canvas drawing
// ---------------------------------------------------------------------------
@SuppressLint("RestrictedApi")
private fun RemoteDrawScope.drawGlossyBud(
    centerX: RemoteFloat,
    centerY: RemoteFloat,
    rotation: RemoteFloat,
    left: Boolean,
    sx: RemoteFloat,
    sy: RemoteFloat,
    palette: RtPalette,
) {
    rotate(rotation, pivot = RemoteOffset(centerX, centerY)) {
        val stemDx = if (left) 12f else -12f
        val bodyDx = if (left) -2f else 2f

        // Rear nozzle / wingtip (no outer aura halo)
        val stemTopLeft = RemoteOffset(
            centerX + sx * (stemDx - 8.5f),
            centerY + sy * (10f - 6f),
        )
        val stemSize = RemoteSize(sx * 17f, sy * 12f)
        drawOval(
            RemotePaint().apply {
                style = RemotePaintingStyle.Fill
                color = palette.budStem
            },
            topLeft = stemTopLeft,
            size = stemSize,
        )
        drawOval(
            RemotePaint().apply {
                style = RemotePaintingStyle.Stroke
                strokeWidth = sx * 0.9f
                color = palette.budEdge
            },
            topLeft = stemTopLeft,
            size = stemSize,
        )

        // Main glossy black shell lifted slightly in dark mode for clean
        // figure-ground separation without a glowing halo behind the bud.
        val bodyTopLeft = RemoteOffset(
            centerX + sx * (bodyDx - 16.5f),
            centerY + sy * (-2f - 20f),
        )
        val bodySize = RemoteSize(sx * 33f, sy * 40f)
        drawOval(
            RemotePaint().apply {
                style = RemotePaintingStyle.Fill
                color = palette.budBody
            },
            topLeft = bodyTopLeft,
            size = bodySize,
        )

        // Subtle inner sculptural shading offset toward the studio light
        val midShiftX = if (left) -1.5f else 1.5f
        drawOval(
            RemotePaint().apply {
                style = RemotePaintingStyle.Fill
                color = palette.budMid
            },
            topLeft = RemoteOffset(
                centerX + sx * (bodyDx + midShiftX - 11.5f),
                centerY + sy * (-17.5f),
            ),
            size = RemoteSize(sx * 23f, sy * 29f),
        )

        // Soft upper-outer dome sheen
        val sheenShiftX = if (left) -4.5f else 4.5f
        drawOval(
            RemotePaint().apply {
                style = RemotePaintingStyle.Fill
                color = palette.budSheen
            },
            topLeft = RemoteOffset(
                centerX + sx * (bodyDx + sheenShiftX - 7.5f),
                centerY + sy * (-16.5f),
            ),
            size = RemoteSize(sx * 15f, sy * 17f),
        )

        // Crisp specular glint tucked inside the upper curve
        val glintX = centerX + sx * (bodyDx + (if (left) -6.5f else 6.5f))
        val glintY = centerY + sy * (-9.5f)
        rotate((if (left) -18f else 18f).rf, pivot = RemoteOffset(glintX, glintY)) {
            drawOval(
                RemotePaint().apply {
                    style = RemotePaintingStyle.Fill
                    color = palette.budGlint
                },
                topLeft = RemoteOffset(glintX - sx * 2.6f, glintY - sy * 5.2f),
                size = RemoteSize(sx * 5.2f, sy * 10.4f),
            )
        }

        // Subtle acoustic vent recess on the lower outer face
        drawCircle(
            RemotePaint().apply {
                style = RemotePaintingStyle.Fill
                color = palette.budVent
            },
            radius = sx * 2.1f,
            center = RemoteOffset(
                centerX + sx * (bodyDx + (if (left) -4.8f else 4.8f)),
                centerY + sy * 8.5f,
            ),
        )

        // Tight, crisp silhouette rim so black buds never dissolve into #101417
        drawOval(
            RemotePaint().apply {
                style = RemotePaintingStyle.Stroke
                strokeWidth = sx * 0.95f
                color = palette.budEdge
            },
            topLeft = bodyTopLeft,
            size = bodySize,
        )
    }
}

@SuppressLint("RestrictedApi")
private fun RemoteDrawScope.drawBatteryArc(
    pct: Int,
    kind: RemoteArcKind,
    charging: Boolean,
    connected: Boolean,
    palette: RtPalette,
    strokeView: Float,
    level: RemoteFloat,
    connectionLevel: RemoteFloat,
    clockDurationSeconds: Float,
    isDisconnecting: Boolean,
) {
    val cw = remote.component.width
    val ch = remote.component.height
    val sx = cw / 48f
    val sy = ch / 48f
    val strokePx = sx * strokeView
    val arcTopLeft = RemoteOffset(sx * 5.5f, sy * 5.5f)
    val arcSize = RemoteSize(sx * 37f, sy * 37f)
    val sweepAngle = level * connectionLevel * 250f.rf
    val trackPaint = RemotePaint().apply {
        style = RemotePaintingStyle.Stroke
        strokeWidth = strokePx
        strokeCap = RemoteStrokeCap.Round
        color = palette.track
    }
    drawArc(
        paint = trackPaint,
        startAngle = 145f.rf,
        sweepAngle = 250f.rf,
        useCenter = false,
        topLeft = arcTopLeft,
        size = arcSize,
    )
    val clamped = pct.coerceIn(0, 100)
    val drawProgress = clamped > 0 && (connected || isDisconnecting)
    if (drawProgress) {
        val progressColor = when {
            clamped < 15 -> RtArcRed
            clamped < 25 -> RtArcAmber
            else -> RtArcGreen
        }
        val progressPaint = RemotePaint().apply {
            style = RemotePaintingStyle.Stroke
            strokeWidth = strokePx
            strokeCap = RemoteStrokeCap.Round
            this.color = progressColor.copy(alpha = connectionLevel)
        }
        drawArc(
            paint = progressPaint,
            startAngle = 145f.rf,
            sweepAngle = sweepAngle,
            useCenter = false,
            topLeft = arcTopLeft,
            size = arcSize,
        )
    }
    if (charging && connected) {
        val glowDuration = clockDurationSeconds + kind.ordinal * 17f + 109f
        val glowClock = animateRemoteFloat(1f.rf, glowDuration, CURVE_LINEAR, null, 0f, Float.NaN)
        val phase = (sin(glowClock * glowDuration * 2.1f) + 1f.rf) / 2f.rf
        val angleDeg = 145f.rf + sweepAngle * phase
        val angleRad = angleDeg * 0.017453292f
        val radius = sx * 18.5f
        val cx = sx * 24f + radius * cos(angleRad)
        val cy = sy * 24f + radius * sin(angleRad)
        val glowPaint = RemotePaint().apply {
            style = RemotePaintingStyle.Fill
            color = RemoteColor(Color(0xCCFFFFFF)).copy(alpha = connectionLevel * 0.65f)
        }
        drawCircle(glowPaint, radius = strokePx * 0.28f, center = RemoteOffset(cx, cy))
    }

    val glyphColor = remoteColorLerp(RtDisconnectedGlyph, palette.budGlyph, connectionLevel)
    when (kind) {
        RemoteArcKind.Left, RemoteArcKind.Right -> drawArcBud(kind, glyphColor, palette.hole, sx, sy)
        RemoteArcKind.Case -> drawArcCase(charging, connectionLevel, palette, sx, sy)
    }
    if (charging && (connected || isDisconnecting)) {
        drawArcBolt(palette, sx, sy, connectionLevel)
    }
}

private fun RemoteDrawScope.drawArcBud(
    kind: RemoteArcKind,
    glyphColor: RemoteColor,
    holeColor: RemoteColor,
    sx: RemoteFloat,
    sy: RemoteFloat,
) {
    val left = kind == RemoteArcKind.Left
    val cx = sx * (if (left) 23.2f else 24.8f)
    val cy = sy * 24.6f
    rotate((if (left) -14f else 14f).rf, pivot = RemoteOffset(cx, cy)) {
        val fill = RemotePaint().apply {
            style = RemotePaintingStyle.Fill
            color = glyphColor
        }
        drawOval(
            fill,
            topLeft = RemoteOffset(cx - sx * 4.6f, cy - sy * 6.7f),
            size = RemoteSize(sx * 9.2f, sy * 11f),
        )
        val stemDx = if (left) 1.6f else -1.6f
        drawOval(
            fill,
            topLeft = RemoteOffset(cx + sx * (stemDx - 2.7f), cy + sy * (4.2f - 2.2f)),
            size = RemoteSize(sx * 5.4f, sy * 4.4f),
        )
        val hole = RemotePaint().apply {
            style = RemotePaintingStyle.Fill
            color = holeColor
        }
        drawCircle(
            paint = hole,
            radius = sx * 1.2f,
            center = RemoteOffset(
                cx + sx * (if (left) -1.3f else 1.3f),
                cy - sy * 2.2f,
            ),
        )
    }
}

@SuppressLint("RestrictedApi")
private fun RemoteDrawScope.drawArcCase(
    charging: Boolean,
    connectionLevel: RemoteFloat,
    palette: RtPalette,
    sx: RemoteFloat,
    sy: RemoteFloat,
) {
    val color = remoteColorLerp(RtDisconnectedGlyph, palette.caseStroke, connectionLevel)
    val stroke = RemotePaint().apply {
        style = RemotePaintingStyle.Stroke
        strokeWidth = sx * 1.9f
        this.color = color
    }
    drawRoundRect(
        paint = stroke,
        topLeft = RemoteOffset(sx * 16.2f, sy * 19.4f),
        size = RemoteSize(sx * 15.6f, sy * 9.4f),
        cornerRadius = RemoteCornerRadius(sx * 4.1f, sy * 4.1f),
    )
    val line = RemotePaint().apply {
        style = RemotePaintingStyle.Stroke
        strokeWidth = sx * 1.3f
        this.color = color
    }
    drawLine(
        paint = line,
        start = RemoteOffset(sx * 16.8f, sy * 23.3f),
        end = RemoteOffset(sx * 31.2f, sy * 23.3f),
    )
    val dot = RemotePaint().apply {
        style = RemotePaintingStyle.Fill
        this.color = if (charging) remoteColorLerp(color, RtArcGreen, connectionLevel) else color
    }
    drawCircle(
        paint = dot,
        radius = sx * 1f,
        center = RemoteOffset(sx * 24f, sy * 25.8f),
    )
}

@SuppressLint("RestrictedApi")
private fun RemoteDrawScope.drawArcBolt(
    palette: RtPalette,
    sx: RemoteFloat,
    sy: RemoteFloat,
    alpha: RemoteFloat,
) {
    scale(sx, sy, pivot = RemoteOffset(0f.rf, 0f.rf)) {
        val boltPath = remotePath {
            moveTo(31.7f.rf, 14.8f.rf)
            lineTo(28.3f.rf, 20.4f.rf)
            lineTo(30.7f.rf, 20.4f.rf)
            lineTo(29.7f.rf, 24.4f.rf)
            lineTo(33.1f.rf, 18.8f.rf)
            lineTo(30.7f.rf, 18.8f.rf)
            close()
        }
        drawPath(
            boltPath,
            RemotePaint().apply {
                style = RemotePaintingStyle.Fill
                color = RtArcGreen.copy(alpha = alpha)
            },
        )
        drawPath(
            boltPath,
            RemotePaint().apply {
                style = RemotePaintingStyle.Stroke
                strokeWidth = 0.8f.rf
                strokeJoin = RemoteStrokeJoin.Round
                color = palette.bg.copy(alpha = alpha)
            },
        )
    }
}

// ---------------------------------------------------------------------------
// PendingIntent builders (registered on RemoteViews click action IDs)
// ---------------------------------------------------------------------------
@SuppressLint("UnspecifiedImmutableFlag")
private fun buildNoisePendingIntent(
    context: Context,
    widgetId: Int,
    cycle: Boolean,
    mode: TileMode?,
): PendingIntent {
    val intent = Intent(context, EarbudsControlWidgetReceiver::class.java).apply {
        action = if (cycle) {
            EarbudsControlWidgetReceiver.ACTION_CYCLE_NOISE_MODE
        } else {
            EarbudsControlWidgetReceiver.ACTION_SET_NOISE_MODE
        }
        putExtra(EarbudsControlWidgetReceiver.EXTRA_WIDGET_ID, widgetId)
        if (mode != null) {
            putExtra(
                EarbudsControlWidgetReceiver.EXTRA_NOISE_MODE_ORDINAL,
                mode.appNoiseMode.ordinal,
            )
        }
    }
    val requestCode = 0x0A00 + widgetId * 16 + (if (cycle) 7 else (mode?.stateIndex ?: 0))
    val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    return PendingIntent.getBroadcast(context, requestCode, intent, flags)
}

@SuppressLint("UnspecifiedImmutableFlag")
private fun buildOpenAppPendingIntent(context: Context, widgetId: Int): PendingIntent {
    val intent = Intent(context, MainActivity::class.java).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    return PendingIntent.getActivity(context, 0x0B00 + widgetId, intent, flags)
}