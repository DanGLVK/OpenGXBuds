package com.galaxybuds.client.protocol

import com.galaxybuds.client.core.Models
import com.galaxybuds.client.protocol.encoders.SetEqualizerEncoder
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class EqualizerModeCodecTest {

    @Test
    fun `modern encode writes UI mode directly on the wire`() {
        for (mode in 1..5) {
            val args = EqualizerModeCodec.encode(mode)
            val encoder = SetEqualizerEncoder().apply {
                targetModel = Models.Buds3Pro
                isEnabled = args.enabled
                preset = args.preset
            }
            assertArrayEquals(byteArrayOf(mode.toByte()), encoder.encode().payload)
            assertEquals(EqualizerModeCodec.State(true, mode), EqualizerModeCodec.decodeModern(mode))
        }
    }

    @Test
    fun `selecting dynamic does not snap back to clear`() {
        // Regression: selecting Dinâmico (3) used to send wire 4, which the
        // UI decoded as Nítido/Clear (4) after the status update echoed it.
        val args = EqualizerModeCodec.encode(3)
        val encoder = SetEqualizerEncoder().apply {
            targetModel = Models.Buds3Pro
            isEnabled = args.enabled
            preset = args.preset
        }
        val wire = encoder.encode().payload[0].toInt() and 0xFF
        assertEquals(3, wire)
        assertEquals(EqualizerModeCodec.State(true, 3), EqualizerModeCodec.decodeModern(wire))
    }

    @Test
    fun `equilibrado encodes as equalizer off`() {
        val args = EqualizerModeCodec.encode(0)
        assertEquals(EqualizerModeCodec.EncoderArgs(false, 0), args)

        val encoder = SetEqualizerEncoder().apply {
            targetModel = Models.Buds3Pro
            isEnabled = args.enabled
            preset = args.preset
        }
        assertArrayEquals(byteArrayOf(0), encoder.encode().payload)
        assertEquals(EqualizerModeCodec.State(false, 0), EqualizerModeCodec.decodeModern(0))
    }

    @Test
    fun `legacy buds encode writes dolby-range wire bytes and decodes back`() {
        for (mode in 1..5) {
            val args = EqualizerModeCodec.encode(mode)
            val encoder = SetEqualizerEncoder().apply {
                targetModel = Models.Buds
                isEnabled = args.enabled
                preset = args.preset
            }
            val payload = encoder.encode().payload
            assertArrayEquals(byteArrayOf(1, (mode + 4).toByte()), payload)
            assertEquals(
                EqualizerModeCodec.State(true, mode),
                EqualizerModeCodec.decodeLegacyBuds(payload[1].toInt() and 0xFF, true),
            )
        }
        // Non-Dolby preset bytes 0..4 map to Bass..Treble as well.
        assertEquals(EqualizerModeCodec.State(true, 1), EqualizerModeCodec.decodeLegacyBuds(0, true))
        assertEquals(EqualizerModeCodec.State(true, 5), EqualizerModeCodec.decodeLegacyBuds(4, true))
        // Disabled ignores whatever preset byte the firmware keeps.
        assertEquals(EqualizerModeCodec.State(false, 0), EqualizerModeCodec.decodeLegacyBuds(7, false))
    }

    @Test
    fun `next mode cycles presets without selecting off`() {
        assertEquals(1, EqualizerModeCodec.nextMode(0))
        assertEquals(2, EqualizerModeCodec.nextMode(1))
        assertEquals(5, EqualizerModeCodec.nextMode(4))
        assertEquals(1, EqualizerModeCodec.nextMode(5))
    }

    @Test
    fun `cached mode is clamped to the UI range`() {
        assertEquals(0, EqualizerModeCodec.coerceCachedMode(null))
        assertEquals(0, EqualizerModeCodec.coerceCachedMode(-1))
        assertEquals(5, EqualizerModeCodec.coerceCachedMode(9))
        assertEquals(4, EqualizerModeCodec.coerceCachedMode(4))
    }
}
