package com.galaxybuds.client.protocol.decoders

import com.galaxybuds.client.core.Models
import com.galaxybuds.client.core.MsgId
import com.galaxybuds.client.core.MsgType
import com.galaxybuds.client.core.SppMessage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Wire format (C# reference MeteringReportDecoder):
 * [rev 1B][connectedSide 1B][capacity i16 rev>=2]
 * [battery 1B][a2dp i32][esco i32][anc i32][ambient i32][adaptive i32 (Buds3Pro+)] × left, right.
 *
 * The right side's battery byte was once parsed as a 4-byte int, shifting every
 * right-side timing field by 3 bytes; these tests pin the 1-byte layout.
 */
class MeteringReportDecoderTest {

    private fun payload(
        revision: Int = 2,
        connectedSides: Int = 0x11,
        leftBattery: Int = 77,
        rightBattery: Int = 88,
        withAdaptive: Boolean = false,
        truncateRightBy: Int = 0,
    ): ByteArray {
        val block = 1 + 4 * (if (withAdaptive) 5 else 4)
        val capacity = if (revision >= 2) 2 else 0
        val size = 2 + capacity + block + block
        val bb = java.nio.ByteBuffer.allocate(size)
            .order(java.nio.ByteOrder.LITTLE_ENDIAN)
        bb.put(revision.toByte())
        bb.put(connectedSides.toByte())
        if (capacity > 0) bb.putShort(500)
        if (connectedSides and 0x10 != 0) {
            bb.put(leftBattery.toByte())
            bb.putInt(1).putInt(2).putInt(3).putInt(4)
            if (withAdaptive) bb.putInt(5)
        }
        if (connectedSides and 0x01 != 0) {
            bb.put(rightBattery.toByte())
            bb.putInt(6).putInt(7).putInt(8).putInt(9)
            if (withAdaptive) bb.putInt(10)
        }
        return if (truncateRightBy > 0) {
            // Simulate an older firmware cutting the tail off: real bytes, not a shrunken buffer.
            bb.array().copyOfRange(0, size - truncateRightBy)
        } else {
            bb.array()
        }
    }

    private fun parse(model: Models, data: ByteArray): MeteringReportDecoder =
        MeteringReportDecoder.parse(
            SppMessage(MsgId.METERING_REPORT, MsgType.Response, data, model),
        )

    @Test
    fun `right battery and timings align on the 1-byte battery layout`() {
        val d = parse(Models.Buds2, payload())

        assertEquals(77, d.batteryL)
        assertEquals(88, d.batteryR)
        assertEquals(1, d.a2dpUsingTimeL)
        assertEquals(6, d.a2dpUsingTimeR)
        assertEquals(2, d.escoUsingTimeL)
        assertEquals(7, d.escoUsingTimeR)
        assertEquals(3, d.ancOnTimeL)
        assertEquals(8, d.ancOnTimeR)
        assertEquals(4, d.ambientOnTimeL)
        assertEquals(9, d.ambientOnTimeR)
        assertNull(d.adaptiveOnTimeL)
        assertNull(d.adaptiveOnTimeR)
    }

    @Test
    fun `adaptive fields parsed for Buds3Pro and later`() {
        val d = parse(Models.Buds3Pro, payload(withAdaptive = true))

        assertEquals(77, d.batteryL)
        assertEquals(88, d.batteryR)
        assertEquals(5, d.adaptiveOnTimeL)
        assertEquals(10, d.adaptiveOnTimeR)
        assertEquals(6, d.a2dpUsingTimeR)
    }

    @Test
    fun `revision below 2 reads blocks directly after the header`() {
        val d = parse(Models.Buds2, payload(revision = 1))

        assertNull(d.totalBatteryCapacity)
        assertEquals(77, d.batteryL)
        assertEquals(1, d.a2dpUsingTimeL)
        assertEquals(88, d.batteryR)
    }

    @Test
    fun `right only parsed even when the left bud reports nothing`() {
        val d = parse(Models.Buds2, payload(connectedSides = 0x01))

        assertNull(d.batteryL)
        assertEquals(88, d.batteryR)
        assertEquals(6, d.a2dpUsingTimeR)
    }

    @Test
    fun `truncated payload leaves unknown values null instead of zero`() {
        val d = parse(Models.Buds3Pro, payload(withAdaptive = true, truncateRightBy = 6))

        assertEquals(77, d.batteryL)
        assertEquals(5, d.adaptiveOnTimeL)
        assertNull(d.batteryR)
        assertNull(d.a2dpUsingTimeR)
        assertNull(d.adaptiveOnTimeR)
    }

    @Test
    fun `right-left parts are independent nibbles of the connected side byte`() {
        val d = parse(Models.Buds2, payload(connectedSides = 0x10))

        assertEquals(77, d.batteryL)
        assertNull(d.batteryR)
    }
}
