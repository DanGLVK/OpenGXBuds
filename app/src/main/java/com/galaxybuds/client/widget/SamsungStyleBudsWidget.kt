package com.galaxybuds.client.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.widget.RemoteViews
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalSize
import androidx.glance.action.Action
import androidx.glance.action.clickable
import androidx.glance.action.actionStartActivity
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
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
import androidx.glance.text.FontWeight
import androidx.glance.unit.ColorProvider
import com.galaxybuds.client.MainActivity
import com.galaxybuds.client.R
import com.galaxybuds.client.core.NoiseControlMode

// Samsung's One UI buds controller widget uses four published sizes
// (2x1, 2x2, 4x1, 4x2); we also accept a 3x1 width so resizing stays useful.
private val SAMSUNG_BUCKETS = setOf(
    DpSize(125.dp, 52.dp),
    DpSize(125.dp, 130.dp),
    DpSize(203.dp, 52.dp),
    DpSize(270.dp, 52.dp),
    DpSize(270.dp, 130.dp),
)

// Palette sampled from Samsung's One UI 7/8 widget resources:
// #FFFFFF/#010101 card, #252525/#FAFAFA title, #387AFF primary, translucent
// inactive option circles, 20dp card radius.
private val OneUiBg = DayNightColorProvider(Color(0xFFFFFFFF), Color(0xFF010101))
private val OneUiText = DayNightColorProvider(Color(0xFF252525), Color(0xFFFAFAFA))
private val OneUiTextSecondary = DayNightColorProvider(Color(0x80252525), Color(0xFF999999))
private val OneUiButtonOff = DayNightColorProvider(Color(0x1F000000), Color(0x26FCFCFF))
private val OneUiAccent = DayNightColorProvider(Color(0xFF387AFF), Color(0xFF5C8FFF))
private val OneUiOnAccent = ColorProvider(Color(0xFFFFFFFF))
private val OneUiLow = DayNightColorProvider(Color(0xFFD93025), Color(0xFFFF6B6B))

class SamsungStyleBudsWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = SamsungStyleBudsWidget()
}

class SamsungStyleBudsWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Responsive(SAMSUNG_BUCKETS)

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val snapshot = WidgetSnapshot.read(context)
        val labels = WidgetLabels.from(context)
        provideContent {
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
    val large = size.height >= 110.dp && size.width >= 220.dp
    val tile = size.height >= 110.dp && !large
    val wide = size.height < 110.dp && size.width >= 180.dp
    val compactWide = wide && size.width < 240.dp
    val root = GlanceModifier
        .fillMaxSize()
        .background(OneUiBg)
        .cornerRadius(20.dp)

    if (!snapshot.connected) {
        SamsungDisconnected(
            modifier = root.clickable(actionStartActivity<MainActivity>()),
            snapshot = snapshot,
            labels = labels,
            roomy = large || tile,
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
    roomy: Boolean,
) {
    val name = snapshot.deviceName.takeIf { it.isNotBlank() } ?: labels.disconnected
    if (roomy) {
        Column(
            modifier = modifier.padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OneUiCircle(R.drawable.widget_bluetooth, 46.dp, active = false)
            Spacer(GlanceModifier.height(6.dp))
            WText(name, 14.sp, OneUiText, FontWeight.Bold, maxLines = 1)
            Spacer(GlanceModifier.height(2.dp))
            WText(labels.tapConnect, 11.sp, OneUiTextSecondary, FontWeight.Medium)
        }
    } else {
        Row(
            modifier = modifier.padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            OneUiCircle(R.drawable.widget_bluetooth, 38.dp, active = false)
            Spacer(GlanceModifier.width(10.dp))
            Column(modifier = GlanceModifier.defaultWeight()) {
                WText(name, 13.sp, OneUiText, FontWeight.Bold, maxLines = 1)
                Spacer(GlanceModifier.height(2.dp))
                WText(labels.tapConnect, 11.sp, OneUiTextSecondary, FontWeight.Medium)
            }
        }
    }
}

@Composable
private fun SamsungSmallLayout(modifier: GlanceModifier, snapshot: WidgetSnapshot, labels: WidgetLabels) {
    val mode = snapshot.noiseMode
    Row(
        modifier = modifier.padding(horizontal = 8.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OneUiCircle(
            iconRes = noiseIcon(mode),
            diameter = 40.dp,
            active = mode != NoiseControlMode.Off,
            modifier = GlanceModifier.clickable(actionRunCallback<CycleNoiseModeAction>()),
        )
        Spacer(GlanceModifier.width(8.dp))
        Column(modifier = GlanceModifier.defaultWeight()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                WIcon(R.drawable.ic_earbud_left, 11.dp, OneUiTextSecondary)
                Spacer(GlanceModifier.width(2.dp))
                WText("${snapshot.leftPct}%", 12.sp, oneUiPct(snapshot.leftPct), FontWeight.Bold)
            }
            Spacer(GlanceModifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                WIcon(R.drawable.ic_earbud_right, 11.dp, OneUiTextSecondary)
                Spacer(GlanceModifier.width(2.dp))
                WText("${snapshot.rightPct}%", 12.sp, oneUiPct(snapshot.rightPct), FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun SamsungTileLayout(modifier: GlanceModifier, snapshot: WidgetSnapshot, labels: WidgetLabels) {
    val mode = snapshot.noiseMode
    Column(
        modifier = modifier.padding(horizontal = 8.dp, vertical = 7.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        WText(snapshot.deviceName, 13.sp, OneUiText, FontWeight.Bold, maxLines = 1)
        Spacer(GlanceModifier.height(2.dp))
        OneUiBatterySummary(snapshot, iconSize = 11.dp, textSize = 11.sp)
        Spacer(GlanceModifier.defaultWeight())
        Row(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OneUiOptionColumn(
                iconRes = noiseIcon(mode),
                diameter = 40.dp,
                active = mode != NoiseControlMode.Off,
                action = actionRunCallback<CycleNoiseModeAction>(),
                label = noiseLabel(mode, labels),
            )
            Spacer(GlanceModifier.width(24.dp))
            OneUiOptionColumn(
                iconRes = R.drawable.widget_settings,
                diameter = 40.dp,
                active = false,
                action = actionStartActivity<MainActivity>(),
                label = labels.settingsLabel,
            )
        }
    }
}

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
        modifier = modifier.padding(horizontal = 8.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OneUiCircle(
            iconRes = noiseIcon(mode),
            diameter = circle,
            active = mode != NoiseControlMode.Off,
            modifier = GlanceModifier.clickable(actionRunCallback<CycleNoiseModeAction>()),
        )
        Spacer(GlanceModifier.width(6.dp))
        OneUiCircle(
            iconRes = R.drawable.widget_settings,
            diameter = circle,
            active = false,
            modifier = GlanceModifier.clickable(actionStartActivity<MainActivity>()),
        )
        Spacer(GlanceModifier.width(8.dp))
        Column(modifier = GlanceModifier.defaultWeight()) {
            WText(snapshot.deviceName, 12.sp, OneUiText, FontWeight.Bold, maxLines = 1)
            Spacer(GlanceModifier.height(2.dp))
            if (compact) {
                val casePart = if (snapshot.casePct > 0) "  C ${snapshot.casePct}%" else ""
                WText(
                    "L ${snapshot.leftPct}%  R ${snapshot.rightPct}%$casePart",
                    10.sp,
                    OneUiText,
                    FontWeight.Medium,
                    maxLines = 1,
                )
            } else {
                OneUiBatterySummary(snapshot, iconSize = 11.dp, textSize = 11.sp)
            }
        }
    }
}

@Composable
private fun SamsungLargeLayout(modifier: GlanceModifier, snapshot: WidgetSnapshot, labels: WidgetLabels) {
    val mode = snapshot.noiseMode
    Column(
        modifier = modifier.padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.Start,
    ) {
        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = GlanceModifier.defaultWeight()) {
                WText(snapshot.deviceName, 16.sp, OneUiText, FontWeight.Bold, maxLines = 1)
                Spacer(GlanceModifier.height(1.dp))
                WText(
                    if (snapshot.caseClosed) labels.caseClosed else labels.connected,
                    10.sp,
                    OneUiTextSecondary,
                    FontWeight.Medium,
                )
            }
        }
        Spacer(GlanceModifier.height(4.dp))
        OneUiBatterySummary(snapshot, iconSize = 13.dp, textSize = 12.sp)
        Spacer(GlanceModifier.defaultWeight())
        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            OneUiOptionColumn(
                iconRes = noiseIcon(mode),
                diameter = 42.dp,
                active = mode != NoiseControlMode.Off,
                action = actionRunCallback<CycleNoiseModeAction>(),
                label = noiseLabel(mode, labels),
            )
            Spacer(GlanceModifier.width(32.dp))
            OneUiOptionColumn(
                iconRes = R.drawable.widget_settings,
                diameter = 42.dp,
                active = false,
                action = actionStartActivity<MainActivity>(),
                label = labels.settingsLabel,
            )
        }
    }
}

@Composable
private fun OneUiBatterySummary(snapshot: WidgetSnapshot, iconSize: Dp, textSize: androidx.compose.ui.unit.TextUnit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        WIcon(R.drawable.ic_earbud_left, iconSize, OneUiTextSecondary)
        Spacer(GlanceModifier.width(2.dp))
        WText("${snapshot.leftPct}%", textSize, oneUiPct(snapshot.leftPct), FontWeight.Bold)
        Spacer(GlanceModifier.width(7.dp))
        WIcon(R.drawable.ic_earbud_right, iconSize, OneUiTextSecondary)
        Spacer(GlanceModifier.width(2.dp))
        WText("${snapshot.rightPct}%", textSize, oneUiPct(snapshot.rightPct), FontWeight.Bold)
        if (snapshot.casePct > 0) {
            Spacer(GlanceModifier.width(7.dp))
            WIcon(R.drawable.ic_earbuds_case, iconSize, OneUiTextSecondary)
            Spacer(GlanceModifier.width(2.dp))
            WText("${snapshot.casePct}%", textSize, oneUiPct(snapshot.casePct), FontWeight.Bold)
            if (snapshot.caseCharging) {
                Spacer(GlanceModifier.width(2.dp))
                WIcon(R.drawable.widget_bolt, iconSize * 0.8f, OneUiAccent)
            }
        }
    }
}

@Composable
private fun OneUiOptionColumn(
    iconRes: Int,
    diameter: Dp,
    active: Boolean,
    action: Action,
    label: String,
) {
    Column(
        modifier = GlanceModifier.clickable(action),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        OneUiCircle(iconRes, diameter, active)
        Spacer(GlanceModifier.height(3.dp))
        WText(
            label,
            10.sp,
            if (active) OneUiAccent else OneUiTextSecondary,
            FontWeight.Bold,
            maxLines = 1,
        )
    }
}

@Composable
private fun OneUiCircle(
    iconRes: Int,
    diameter: Dp,
    active: Boolean,
    modifier: GlanceModifier = GlanceModifier,
) {
    Box(
        modifier = modifier
            .size(diameter)
            .background(if (active) OneUiAccent else OneUiButtonOff)
            .cornerRadius(diameter / 2f),
        contentAlignment = Alignment.Center,
    ) {
        WIcon(
            iconRes,
            diameter * 0.48f,
            if (active) OneUiOnAccent else OneUiText,
        )
    }
}

private fun oneUiPct(pct: Int): ColorProvider =
    if (pct < 20) OneUiLow else OneUiText