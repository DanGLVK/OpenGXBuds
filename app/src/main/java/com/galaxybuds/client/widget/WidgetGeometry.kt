package com.galaxybuds.client.widget

import kotlin.math.min

internal data class OgxSpec(val w: Float, val h: Float, val radius: Float)

internal val COMPACT_2X1 = OgxSpec(184f, 84f, 22f)
internal val SQUARE_2X2 = OgxSpec(184f, 180f, 24f)
internal val STRIP_3X1 = OgxSpec(282f, 84f, 22f)
internal val BAR_4X1 = OgxSpec(380f, 84f, 22f)
internal val HERO_4X2 = OgxSpec(380f, 180f, 26f)
internal val SIX_BY_TWO = OgxSpec(480f, 250f, 28f)
internal val SIX_BY_THREE = OgxSpec(380f, 300f, 28f)

internal const val MIN_MODE_BUTTON_HEIGHT_DP = 44f
internal const val MAX_MODE_BUTTON_HEIGHT_DP = 58f
internal const val MAX_MODE_TRACK_WIDTH_DP = 380f

internal fun pickSpec(widthDp: Float, heightDp: Float): OgxSpec = when {
    // Wide 6x2 banners (e.g. 480x250) keep the side-by-side layout.
    widthDp >= 440f && heightDp in 220f..289f -> SIX_BY_TWO
    // Tall / near-square cards (3x3, 4x3, 4x4, 6x3) use the centered vertical
    // hero stack so they fill height gracefully instead of leaving a dead void
    // inside the wide 4x2 landscape card.
    widthDp >= 270f && heightDp >= 225f -> SIX_BY_THREE
    // Narrow multi-row cards (2x2, 2x3, 2x4).
    heightDp >= 140f && widthDp < 270f -> SQUARE_2X2
    // Standard 3x2 / 4x2 landscape hero cards.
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
