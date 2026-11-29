package com.galaxybuds.client.device

import com.galaxybuds.client.core.TouchOption
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * TouchMap.toByte must return null for options the device family has no wire
 * value for. It used to substitute byte 0, which silently reprogrammed the
 * untouched bud (e.g. "Voice assistant" on the original Buds).
 */
class TouchMapTest {

    @Test
    fun `every real map round trips its options`() {
        for (map in listOf(StandardTouchMap, BudsTouchMap, BudsPlusTouchMap, BudsLiveTouchMap)) {
            for ((option, byteValue) in map.lookupTable) {
                val back = map.fromByte(byteValue.toByte())
                assertEquals("map=${map::class.simpleName} byte=$byteValue", option, back)
            }
        }
    }

    @Test
    fun `unmapped options are null not byte zero`() {
        assertNull("NoiseControl has no Buds1 mapping", BudsTouchMap.toByte(TouchOption.NoiseControl))
        assertNull(StubTouchMap.toByte(TouchOption.VoiceAssistant))
    }

    @Test
    fun `known options keep their documented bytes`() {
        assertEquals(1, StandardTouchMap.toByte(TouchOption.VoiceAssistant))
        assertEquals(3, StandardTouchMap.toByte(TouchOption.Volume))
        assertEquals(0, BudsTouchMap.toByte(TouchOption.VoiceAssistant))
        assertEquals(2, BudsTouchMap.toByte(TouchOption.Volume))
    }

    @Test
    fun `fromByte returns null for unknown wire bytes`() {
        assertNull(StandardTouchMap.fromByte(7))
        assertNull(BudsTouchMap.fromByte(Byte.MAX_VALUE))
    }
}
