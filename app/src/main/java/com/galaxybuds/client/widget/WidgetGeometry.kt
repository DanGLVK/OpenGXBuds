package com.galaxybuds.client.widget

import kotlin.math.min

internal data class OgxSpec(val w: Float, val h: Float, val radius: Float)

internal val COMPACT_2X1 = OgxSpec(184f, 84f, 22f)
internal val SQUARE_2X2 = OgxSpec(184f, 180f, 24f)
internal val STRIP_3X1 = OgxSpec(282f, 84f, 22f)
internal val BAR_4X1 = OgxSpec(380f, 84f, 22f)
internal val HERO_4X2 = OgxSpec(380f, 180f, 26f)
internal val SIX_BY_TWO = OgxSpec(480f, 250f, 28f)
internal val SIX_BY_THREE = OgxSpec(440f, 340f, 30f)

internal const val MIN_MODE_BUTTON_HEIGHT_DP = 44f
internal const val MAX_MODE_BUTTON_HEIGHT_DP = 58f
internal const val MAX_MODE_TRACK_WIDTH_DP = 380f

internal fun pickSpec(widthDp: Float, heightDp: Float): OgxSpec = when {
    // Large Samsung 6x3 and 6x2 hosts get dedicated layouts rather than
    // stretching the 4x2 card.
    widthDp >= 460f && heightDp >= 310f -> SIX_BY_THREE
    widthDp >= 440f && heightDp >= 220f -> SIX_BY_TWO
    // Route standard 3x2, 4x2, 4x3, and 4x4 hosts to HERO_4X2; previously
    // `widthDp < heightDp * 2.0f` misclassified even 4x2 (350x190) and 4x4
    // (380x360) as SQUARE_2X2, blowing buttons up to 80–108dp tall.
    heightDp >= 140f && widthDp < 270f -> SQUARE_2X2
    heightDp >= 140f -> HERO_4X2
    // Single-row heights: keep 2x1 spacious instead of cramming 3 tiny tiles.
    widthDp < 245f -> COMPACT_2X1
    widthDp < 340f -> STRIP_3X1
    else -> BAR_4X1
}

internal fun fitScale(widthDp: Float, heightDp: Float, spec: OgxSpec): Float {
    val availW = (widthDp - 2f).coerceAtLeast(1f)
    val availH = (heightDp - 2f).coerceAtLeast(1f)
    return min(availW / spec.w, availH / spec.h).coerceIn(0.65f, 1.25f)
}

/**
 * Keeps mode buttons inside comfortable Material touch-target bounds regardless
 * of launcher cell size so they never balloon on tall cards or vanish on short
 * single-row bars.
 */
internal fun modeButtonHeightDp(
    desiredHeightDp: Float,
    scale: Float,
    hostHeightDp: Float,
    verticalPaddingDp: Float,
): Float {
    val maxForHost = (hostHeightDp - verticalPaddingDp * 2f - 2f)
        .coerceAtLeast(MIN_MODE_BUTTON_HEIGHT_DP)
    return (desiredHeightDp * scale)
        .coerceIn(MIN_MODE_BUTTON_HEIGHT_DP, MAX_MODE_BUTTON_HEIGHT_DP)
        .coerceAtMost(maxForHost)
}

/** Caps wide-card mode tracks so three buttons stay balanced on tablets/6-col grids. */
internal fun modeTrackWidthDp(hostWidthDp: Float, horizontalPaddingDp: Float): Float =
    (hostWidthDp - horizontalPaddingDp * 2f - 2f)
        .coerceAtLeast(120f)
        .coerceAtMost(MAX_MODE_TRACK_WIDTH_DP)
