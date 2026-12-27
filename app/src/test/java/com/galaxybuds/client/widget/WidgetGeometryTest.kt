package com.galaxybuds.client.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetGeometryTest {

    @Test
    fun pickSpecRoutesCommonLauncherSizes() {
        assertEquals(COMPACT_2X1, pickSpec(184f, 84f))
        assertEquals(COMPACT_2X1, pickSpec(244f, 110f))
        assertEquals(STRIP_3X1, pickSpec(250f, 90f))
        assertEquals(STRIP_3X1, pickSpec(339f, 139f))
        assertEquals(BAR_4X1, pickSpec(340f, 90f))
        assertEquals(BAR_4X1, pickSpec(480f, 120f))
        assertEquals(SQUARE_2X2, pickSpec(200f, 180f))
        assertEquals(SQUARE_2X2, pickSpec(269f, 360f))
        assertEquals(HERO_4X2, pickSpec(270f, 140f))
        assertEquals(HERO_4X2, pickSpec(350f, 190f))
        assertEquals(SIX_BY_THREE, pickSpec(270f, 225f))
        assertEquals(SIX_BY_THREE, pickSpec(350f, 300f))
        assertEquals(SIX_BY_THREE, pickSpec(380f, 360f))
        assertEquals(SIX_BY_TWO, pickSpec(440f, 220f))
        assertEquals(SIX_BY_TWO, pickSpec(480f, 250f))
        assertEquals(SIX_BY_THREE, pickSpec(460f, 310f))
        assertEquals(SIX_BY_THREE, pickSpec(480f, 340f))
    }

    @Test
    fun fitScaleStaysWithinComfortableBounds() {
        assertEquals(0.65f, fitScale(50f, 40f, HERO_4X2), 0.0001f)
        assertEquals(1.25f, fitScale(900f, 600f, COMPACT_2X1), 0.0001f)

        val midScale = fitScale(350f, 190f, HERO_4X2)
        assertTrue("Expected scale in 0.65..1.25, got $midScale", midScale in 0.65f..1.25f)
    }

    @Test
    fun modeButtonHeightRespectsBoundsAndHostHeight() {
        assertEquals(MIN_MODE_BUTTON_HEIGHT_DP, modeButtonHeightDp(54f, 0.65f, 140f, 14f), 0.0001f)
        assertEquals(MAX_MODE_BUTTON_HEIGHT_DP, modeButtonHeightDp(56f, 1.25f, 360f, 16f), 0.0001f)
        // Tight host height caps below MAX while staying >= MIN.
        assertEquals(50f, modeButtonHeightDp(54f, 1.2f, 68f, 8f), 0.0001f)
        assertEquals(MIN_MODE_BUTTON_HEIGHT_DP, modeButtonHeightDp(54f, 1.0f, 40f, 8f), 0.0001f)
    }

    @Test
    fun modeTrackWidthCapsWideCardsAndMaintainsMinimum() {
        assertEquals(MAX_MODE_TRACK_WIDTH_DP, modeTrackWidthDp(540f, 18f), 0.0001f)
        assertEquals(316f, modeTrackWidthDp(350f, 16f), 0.0001f)
        assertEquals(120f, modeTrackWidthDp(110f, 16f), 0.0001f)
    }
}
