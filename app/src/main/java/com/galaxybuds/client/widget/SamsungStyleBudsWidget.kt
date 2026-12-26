package com.galaxybuds.client.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.widget.RemoteViews
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.Preferences
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalSize
import androidx.glance.action.Action
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.currentState
import androidx.glance.color.ColorProvider as DayNightColorProvider
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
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
import androidx.glance.unit.ColorProvider
import com.galaxybuds.client.MainActivity
import com.galaxybuds.client.R
import com.galaxybuds.client.core.NoiseControlMode

// Palette and geometry sampled from Samsung's One UI 7/8 widget preview:
// card #FCFCFF / #333334, 20dp corners, text #010102 / #FAFAFA, solid
// #387AFF quick-control circles, 16dp side padding, ~26dp bottom space.
private val OneUiBg = DayNightColorProvider(Color(0xFFFCFCFF), Color(0xFF333334))
private val OneUiText = DayNightColorProvider(Color(0xFF010102), Color(0xFFFAFAFA))
private val OneUiTextSecondary = DayNightColorProvider(Color(0x80252525), Color(0xFF999999))
private val OneUiAccent = DayNightColorProvider(Color(0xFF387AFF), Color(0xFF387AFF))
private val OneUiOnAccent = ColorProvider(Color(0xFFFFFFFF))
private val OneUiLow = DayNightColorProvider(Color(0xFFD93025), Color(0xFFFF6B6B))

class SamsungStyleBudsWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = SamsungStyleBudsWidget()
}

class SamsungStyleBudsWidget : GlanceAppWidget() {
    override val stateDefinition: GlanceStateDefinition<*> = PreferencesGlanceStateDefinition

    // Exact mode gives LocalSize the real grid cell dimensions, so One UI's
    // wide (6x1/4x1/3x1), small (2x1), tile (2x2), and large (4x2) layouts
    // stay correct across launchers instead of snapping to a fixed bucket.
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideContent {
            val revision = currentState<Preferences>()[WIDGET_REVISION_KEY] ?: 0
            val snapshot = remember(revision) { WidgetSnapshot.read(context) }
            val labels = remember(revision) { WidgetLabels.from(context) }
            SamsungWidgetContent(snapshot, labels)
        }
    }

    override fun onCompositionError(
        context: Context,
        glanceId: GlanceId,
        appWidgetId: Int,
        throwable: Throwable,
    ) {
        val fallback = RemoteViews(context.packageName, android.R.layout.simple_list_item_1).apply {
            setTextViewText(android.R.id.text1, context.getString(R.string.widget_name_samsung))
        }
        AppWidgetManager.getInstance(context).updateAppWidget(appWidgetId, fallback)
    }
}

@Composable
private fun SamsungWidgetContent(snapshot: WidgetSnapshot, labels: WidgetLabels) {
    val size = LocalSize.current
    val wide = size.width >= 180.dp && size.width >= size.height * 1.45f
    val large = !wide && size.height >= 150.dp && size.width >= 230.dp
    val tile = !wide && !large && size.height >= 150.dp
    val compactWide = wide && size.width < 300.dp
    val root = GlanceModifier
        .fillMaxSize()
        .background(OneUiBg)
        .cornerRadius(20.dp)

    if (!snapshot.connected) {
        SamsungDisconnected(
            modifier = root.clickable(actionStartActivity<MainActivity>()),
            snapshot = snapshot,
            labels = labels,
            large = large,
            tile = tile,
            wide = wide,
        )
        return
    }
    when {
        large -> SamsungLargeLayout(root, snapshot, labels)
        tile -> SamsungTileLayout(root, snapshot, labels)
        wide -> SamsungWideLayout(root, snapshot, labels, compact = compactWide)
        else -> SamsungSmallLayout(root, snapshot, labels)
    }
}

@Composable
private fun SamsungDisconnected(
    modifier: GlanceModifier,
    snapshot: WidgetSnapshot,
    labels: WidgetLabels,
    large: Boolean,
    tile: Boolean,
    wide: Boolean,
) {
    val name = snapshot.deviceName.takeIf { it.isNotBlank() } ?: labels.disconnected
    when {
        large -> Column(
            modifier = modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 26.dp),
        ) {
            WText(name, 16.sp, OneUiText, FontWeight.Bold, maxLines = 1)
            Spacer(GlanceModifier.height(2.dp))
            WText(labels.disconnected, 12.sp, OneUiTextSecondary, FontWeight.Normal)
        }
        tile -> Column(
            modifier = modifier.padding(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            WText(name, 14.sp, OneUiText, FontWeight.Bold, maxLines = 1)
            Spacer(GlanceModifier.height(2.dp))
            WText(labels.disconnected, 12.sp, OneUiTextSecondary, FontWeight.Normal)
        }
        wide || !tile -> Column(
            modifier = modifier.padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            WText(name, 13.sp, OneUiText, FontWeight.Bold, maxLines = 1)
            Spacer(GlanceModifier.height(2.dp))
            WText(labels.tapConnect, 11.sp, OneUiTextSecondary, FontWeight.Normal)
        }
    }
}

/** Samsung 2x1: one solid blue noise-control circle + two text battery rows. */
@Composable
private fun SamsungSmallLayout(modifier: GlanceModifier, snapshot: WidgetSnapshot, labels: WidgetLabels) {
    val mode = snapshot.noiseMode
    Row(
        modifier = modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OneUiCircle(
            iconRes = oneUiNoiseIcon(mode),
            diameter = 40.dp,
            action = actionRunCallback<CycleNoiseModeAction>(),
        )
        Spacer(GlanceModifier.width(8.dp))
        Column(
            modifier = GlanceModifier.defaultWeight().clickable(actionStartActivity<MainActivity>()),
        ) {
            WText("L ${snapshot.leftPct}%", 13.sp, oneUiPct(snapshot.leftPct), FontWeight.Bold)
            Spacer(GlanceModifier.height(1.dp))
            WText("R ${snapshot.rightPct}%", 13.sp, oneUiPct(snapshot.rightPct), FontWeight.Bold)
        }
    }
}

/** Samsung 2x2: centered title + battery text + two solid blue quick controls. */
@Composable
private fun SamsungTileLayout(modifier: GlanceModifier, snapshot: WidgetSnapshot, labels: WidgetLabels) {
    val mode = snapshot.noiseMode
    Column(
        modifier = modifier.padding(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            modifier = GlanceModifier.clickable(actionStartActivity<MainActivity>()),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            WText(snapshot.deviceName, 14.sp, OneUiText, FontWeight.Bold, maxLines = 1)
            Spacer(GlanceModifier.height(2.dp))
            OneUiBatteryLine(
                snapshot = snapshot,
                labels = labels,
                textSize = 12.sp,
                includeCase = false,
                boltSize = 11.dp,
                modifier = GlanceModifier,
            )
            if (snapshot.casePct > 0) {
                Spacer(GlanceModifier.height(1.dp))
                OneUiCaseLine(snapshot, labels, 12.sp, 11.dp)
            }
        }
        Spacer(GlanceModifier.defaultWeight())
        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Spacer(GlanceModifier.defaultWeight())
            OneUiCircle(
                iconRes = oneUiNoiseIcon(mode),
                diameter = 42.dp,
                action = actionRunCallback<CycleNoiseModeAction>(),
            )
            Spacer(GlanceModifier.defaultWeight())
            OneUiCircle(
                iconRes = R.drawable.widget_oneui_touch,
                diameter = 42.dp,
                action = actionRunCallback<ToggleTouchpadLockAction>(),
            )
            Spacer(GlanceModifier.defaultWeight())
        }
    }
}

/** Samsung 4x1 (and 3x1): two solid blue quick controls + title/battery text. */
@Composable
private fun SamsungWideLayout(
    modifier: GlanceModifier,
    snapshot: WidgetSnapshot,
    labels: WidgetLabels,
    compact: Boolean,
) {
    val mode = snapshot.noiseMode
    val circle = if (compact) 36.dp else 40.dp
    Row(
        modifier = modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OneUiCircle(
            iconRes = oneUiNoiseIcon(mode),
            diameter = circle,
            action = actionRunCallback<CycleNoiseModeAction>(),
        )
        Spacer(GlanceModifier.width(10.dp))
        OneUiCircle(
            iconRes = R.drawable.widget_oneui_touch,
            diameter = circle,
            action = actionRunCallback<ToggleTouchpadLockAction>(),
        )
        Spacer(GlanceModifier.width(10.dp))
        Column(
            modifier = GlanceModifier.defaultWeight().clickable(actionStartActivity<MainActivity>()),
        ) {
            WText(snapshot.deviceName, 13.sp, OneUiText, FontWeight.Bold, maxLines = 1)
            Spacer(GlanceModifier.height(2.dp))
            if (compact) {
                WText(
                    "L ${snapshot.leftPct}% · R ${snapshot.rightPct}%",
                    10.sp,
                    OneUiText,
                    FontWeight.Normal,
                    maxLines = 1,
                )
            } else {
                OneUiBatteryLine(
                    snapshot = snapshot,
                    labels = labels,
                    textSize = 12.sp,
                    includeCase = true,
                    boltSize = 11.dp,
                    modifier = GlanceModifier,
                )
            }
        }
    }
}

/** Samsung 4x2: top-left title + battery line, two large blue circles below. */
@Composable
private fun SamsungLargeLayout(modifier: GlanceModifier, snapshot: WidgetSnapshot, labels: WidgetLabels) {
    val mode = snapshot.noiseMode
    Column(
        modifier = modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 26.dp),
    ) {
        Column(
            modifier = GlanceModifier.fillMaxWidth().clickable(actionStartActivity<MainActivity>()),
        ) {
            WText(snapshot.deviceName, 16.sp, OneUiText, FontWeight.Bold, maxLines = 1)
            Spacer(GlanceModifier.height(1.dp))
            OneUiBatteryLine(
                snapshot = snapshot,
                labels = labels,
                textSize = 12.sp,
                includeCase = true,
                boltSize = 11.dp,
                modifier = GlanceModifier,
            )
        }
        Spacer(GlanceModifier.defaultWeight())
        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Spacer(GlanceModifier.defaultWeight())
            OneUiCircle(
                iconRes = oneUiNoiseIcon(mode),
                diameter = 46.dp,
                action = actionRunCallback<CycleNoiseModeAction>(),
            )
            Spacer(GlanceModifier.defaultWeight())
            OneUiCircle(
                iconRes = R.drawable.widget_oneui_touch,
                diameter = 46.dp,
                action = actionRunCallback<ToggleTouchpadLockAction>(),
            )
            Spacer(GlanceModifier.defaultWeight())
        }
    }
}

@Composable
private fun OneUiBatteryLine(
    snapshot: WidgetSnapshot,
    labels: WidgetLabels,
    textSize: TextUnit,
    includeCase: Boolean,
    boltSize: Dp,
    modifier: GlanceModifier,
) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        WText(
            oneUiBatteryText(snapshot, labels, includeCase),
            textSize,
            OneUiText,
            FontWeight.Normal,
            maxLines = 1,
        )
        if (includeCase && snapshot.casePct > 0 && snapshot.caseCharging) {
            Spacer(GlanceModifier.width(3.dp))
            WIcon(R.drawable.widget_bolt, boltSize, OneUiAccent)
        }
    }
}

@Composable
private fun OneUiCaseLine(snapshot: WidgetSnapshot, labels: WidgetLabels, textSize: TextUnit, boltSize: Dp) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        WText("${labels.case} ${snapshot.casePct}%", textSize, OneUiText, FontWeight.Normal, maxLines = 1)
        if (snapshot.caseCharging) {
            Spacer(GlanceModifier.width(3.dp))
            WIcon(R.drawable.widget_bolt, boltSize, OneUiAccent)
        }
    }
}

private fun oneUiBatteryText(snapshot: WidgetSnapshot, labels: WidgetLabels, includeCase: Boolean): String {
    val base = "L ${snapshot.leftPct}% · R ${snapshot.rightPct}%"
    return if (includeCase && snapshot.casePct > 0) {
        "$base | ${labels.case} ${snapshot.casePct}%"
    } else {
        base
    }
}

@Composable
private fun OneUiCircle(
    iconRes: Int,
    diameter: Dp,
    action: Action,
) {
    Box(
        modifier = GlanceModifier
            .size(diameter)
            .background(OneUiAccent)
            .cornerRadius(diameter / 2f)
            .clickable(action),
        contentAlignment = Alignment.Center,
    ) {
        WIcon(iconRes, diameter * 0.48f, OneUiOnAccent)
    }
}

private fun oneUiNoiseIcon(mode: NoiseControlMode): Int = when (mode) {
    NoiseControlMode.Off -> R.drawable.widget_oneui_off
    NoiseControlMode.AmbientSound -> R.drawable.widget_oneui_ambient
    else -> R.drawable.widget_oneui_anc
}

private fun oneUiPct(pct: Int): ColorProvider =
    if (pct < 20) OneUiLow else OneUiText