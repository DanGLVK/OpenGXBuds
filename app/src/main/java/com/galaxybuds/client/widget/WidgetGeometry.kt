package com.galaxybuds.client.widget

import kotlin.math.min

internal data class OgxSpec(val w: Float, val h: Float, val radius: Float)

internal val COMPACT_2X1 = OgxSpec(184f, 84f, 22f)
internal val SQUARE_2X2 = OgxSpec(184f, 180f, 24f)
internal val STRIP_3X1 = OgxSpec(282f, 84f, 22f)
internal val BAR_4X1 = OgxSpec(380f, 84f, 22f)
internal val HERO_4X2 = OgxSpec(380f, 180f, 26f)
internal val SIX_BY_THREE = OgxSpec(440f, 340f, 30f)

internal fun pickSpec(widthDp: Float, heightDp: Float): OgxSpec = when {
    // Large Samsung 6x3 hosts (~521x444dp) get a dedicated three-band layout
    // rather than stretching the 4x2/square card.
    widthDp >= 460f && heightDp >= 340f -> SIX_BY_THREE
    // Grid cell heights vary widely between launchers. A tall or near-square
    // host (including 6x2/4x2 cells on 6-row Samsung grids) fills better with
    // the square layout; keep the 2.1:1 hero only when the host really is wide.
    heightDp >= 140f && widthDp < heightDp * 2.0f -> SQUARE_2X2
    heightDp >= 140f -> HERO_4X2
    widthDp < 200f -> COMPACT_2X1
    widthDp < 320f -> STRIP_3X1
    else -> BAR_4X1
}

internal fun fitScale(widthDp: Float, heightDp: Float, spec: OgxSpec): Float {
    val availW = (widthDp - 2f).coerceAtLeast(1f)
    val availH = (heightDp - 2f).coerceAtLeast(1f)
    return min(availW / spec.w, availH / spec.h).coerceIn(0.35f, 2.5f)
}
