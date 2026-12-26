package com.galaxybuds.client.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.galaxybuds.client.R
import com.galaxybuds.client.core.Models
import com.galaxybuds.client.ui.EarSide

private val BatteryOk = Color(0xFF4CAF50)
private val BatteryLow = Color.Red

@Composable
fun CircularBatteryIndicator(
    label: String,
    side: EarSide,
    value: Int?,
    isCharging: Boolean,
    modifier: Modifier = Modifier,
    model: Models? = null,
    size: Dp = 80.dp,
    chargingLabel: String = "Charging",
) {
    val hasValue = value != null
    val batteryValue = value ?: 0

    val progress by animateFloatAsState(
        targetValue = if (hasValue) batteryValue / 100f else 0f,
        animationSpec = tween(durationMillis = 1000),
        label = "BatteryProgress",
    )
    val arcColor by animateColorAsState(
        targetValue = if (batteryValue <= 15) BatteryLow else BatteryOk,
        animationSpec = tween(durationMillis = 300),
        label = "BatteryArcColor",
    )
    val caseTint by animateColorAsState(
        targetValue = if (isCharging) BatteryOk
        else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
        animationSpec = tween(durationMillis = 250),
        label = "BatteryCaseTint",
    )

    val innerCircleSize = size * 0.75f
    val strokeWidth = size * 0.075f

    val iconRes = remember(side, model) { earbudArtworkFor(side, model) }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier.padding(horizontal = 4.dp),
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(size)) {
            Canvas(modifier = Modifier.size(innerCircleSize)) {
                drawArc(
                    color = Color.Gray.copy(alpha = 0.2f),
                    startAngle = 135f,
                    sweepAngle = 270f,
                    useCenter = false,
                    style = Stroke(width = strokeWidth.toPx(), cap = StrokeCap.Round),
                )
            }

            if (hasValue) {
                Canvas(modifier = Modifier.size(innerCircleSize)) {
                    drawArc(
                        color = arcColor,
                        startAngle = 135f,
                        sweepAngle = 270f * progress,
                        useCenter = false,
                        style = Stroke(width = strokeWidth.toPx(), cap = StrokeCap.Round),
                    )
                }
            }

            Box(contentAlignment = Alignment.Center) {
                if (iconRes != null) {
                    if (side == EarSide.CASE) {
                        Icon(
                            painter = painterResource(id = iconRes),
                            contentDescription = label,
                            tint = caseTint,
                            modifier = Modifier.size(size * 0.3f),
                        )
                    } else {
                        Image(
                            painter = painterResource(id = iconRes),
                            contentDescription = label,
                            modifier = Modifier.size(size * 0.35f),
                        )
                    }
                } else {
                    Text(
                        text = label.take(1).uppercase(),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                    )
                }

                androidx.compose.animation.AnimatedVisibility(
                    visible = isCharging,
                    enter = fadeIn(tween(200)) + scaleIn(tween(200), initialScale = 0.7f),
                    exit = fadeOut(tween(200)) + scaleOut(tween(200), targetScale = 0.7f),
                ) {
                    Icon(
                        imageVector = Icons.Default.Bolt,
                        contentDescription = chargingLabel,
                        tint = BatteryOk,
                        modifier = Modifier
                            .size(size * 0.175f)
                            .offset(x = size * 0.125f, y = -(size * 0.125f)),
                    )
                }
            }
        }

        Text(
            text = if (hasValue) "$label $batteryValue%" else "$label —",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(top = 4.dp),
            textAlign = TextAlign.Center,
            maxLines = 2,
        )
    }
}

/**
 * Resolves the earbud artwork for [side].
 *
 * Bean-shaped models use a separate drawable set from the "pro" models.
 * Returns null when the model is unknown, in which case the caller falls back
 * to the initial-letter fallback.
 */
private fun earbudArtworkFor(side: EarSide, model: Models?): Int? {
    if (side == EarSide.CASE) return R.drawable.ic_earbuds_case

    val isBeanModel = model == Models.Buds || model == Models.BudsPlus || model == Models.BudsLive
    return when (side) {
        EarSide.LEFT -> if (isBeanModel) R.drawable.left_beans else R.drawable.left_pro
        EarSide.RIGHT -> if (isBeanModel) R.drawable.right_beans else R.drawable.right_pro
        EarSide.CASE -> null
    }
}