package com.galaxybuds.client.core

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Round-trip and framing tests for the SPP codec.
 *
 * `decode` gained an offset overload so `decodeRawChunk` can decode in place
 * without allocating a slice per message; these tests pin the framing and
 * bounds behaviour that refactor could have broken.
 */
class SppMessageCodecTest {

    private fun roundTrip(payload: ByteArray, model: Models = Models.Buds3Pro) {
        val msg = SppMessage(MsgId.STATUS_UPDATED, payload = payload, model = model)
        val encoded = msg.encode()

        val decoded = SppMessage.decode(encoded, encoded.size, model)
        assertEquals(msg.id, decoded.id)
        assertEquals(msg.totalPacketSize, decoded.totalPacketSize)
        assertArrayEquals(payload, decoded.payload)
    }

    @Test
    fun `round trips empty payload`() = roundTrip(byteArrayOf())

    @Test
    fun `round trips short payload`() = roundTrip(byteArrayOf(1, 2, 3))

    @Test
    fun `round trips payload with high bytes`() =
        roundTrip(byteArrayOf(0, -1, 127, -128, 42))

    @Test
    fun `round trips larger payload`() =
        roundTrip(ByteArray(200) { (it * 7 and 0xFF).toByte() })

    @Test
    fun `round trips on a legacy header model`() =
        roundTrip(byteArrayOf(9, 8, 7), model = Models.BudsPro)

    /** The offset overload must decode the same message as the zero-offset one. */
    @Test
    fun `offset decode matches zero offset decode`() {
        val model = Models.Buds3Pro
        val first = SppMessage(MsgId.BATTERY_TYPE, payload = byteArrayOf(50), model = model)
        val second = SppMessage(MsgId.MUTE_EARBUD_STATUS_UPDATED, payload = byteArrayOf(1, 0), model = model)

        val buf = first.encode() + second.encode()
        val offset = first.totalPacketSize

        val decodedSecond = SppMessage.decode(buf, buf.size, offset, model)
        assertEquals(second.id, decodedSecond.id)
        assertArrayEquals(second.payload, decodedSecond.payload)
        assertEquals(second.totalPacketSize, decodedSecond.totalPacketSize)
    }

    @Test
    fun `chunk decode consumes both messages`() {
        val model = Models.Buds3Pro
        val a = SppMessage(MsgId.BATTERY_TYPE, payload = byteArrayOf(80), model = model)
        val b = SppMessage(MsgId.STATUS_UPDATED, payload = byteArrayOf(1, 2, 3, 4), model = model)
        val buf = a.encode() + b.encode()

        val result = SppMessage.decodeRawChunk(buf, buf.size, model)
        assertEquals(2, result.messages.size)
        assertEquals(buf.size, result.bytesConsumed)
        assertEquals(a.id, result.messages[0].id)
        assertEquals(b.id, result.messages[1].id)
    }

    /** Trailing bytes must be left unconsumed for the next read to complete. */
    @Test
    fun `chunk decode leaves a partial trailing message`() {
        val model = Models.Buds3Pro
        val a = SppMessage(MsgId.BATTERY_TYPE, payload = byteArrayOf(80), model = model)
        val b = SppMessage(MsgId.STATUS_UPDATED, payload = ByteArray(8) { 3 }, model = model)
        val full = a.encode() + b.encode()

        // Cut the second message short.
        val truncated = full.copyOf(full.size - 4)
        val result = SppMessage.decodeRawChunk(truncated, truncated.size, model)

        assertEquals(1, result.messages.size)
        assertTrue(
            "partial message must not be consumed",
            result.bytesConsumed < truncated.size,
        )
    }

    @Test
    fun `chunk decode skips to next som after corruption`() {
        val model = Models.Buds3Pro
        val a = SppMessage(MsgId.BATTERY_TYPE, payload = byteArrayOf(80), model = model)
        val b = SppMessage(MsgId.STATUS_UPDATED, payload = byteArrayOf(7, 7), model = model)

        val aBytes = a.encode()
        val bBytes = b.encode()
        // Corrupt a byte inside a's payload so its CRC no longer matches.
        aBytes[4] = (aBytes[4].toInt() xor 0xFF).toByte()
        val buf = aBytes + bBytes

        val result = SppMessage.decodeRawChunk(buf, buf.size, model)
        assertEquals(1, result.messages.size)
        assertEquals(b.id, result.messages[0].id)
    }

    @Test(expected = InvalidPacketException::class)
    fun `decode rejects bad som`() {
        val model = Models.Buds3Pro
        val msg = SppMessage(MsgId.BATTERY_TYPE, payload = byteArrayOf(1), model = model)
        val bad = msg.encode().also { it[0] = 0x00 }
        SppMessage.decode(bad, bad.size, model)
    }

    @Test(expected = InvalidPacketException::class)
    fun `decode rejects corrupted payload`() {
        val model = Models.Buds3Pro
        val bytes = SppMessage(MsgId.BATTERY_TYPE, payload = byteArrayOf(1, 2, 3), model = model).encode()
        bytes[3] = (bytes[3].toInt() xor 0xFF).toByte()
        SppMessage.decode(bytes, bytes.size, model)
    }

    /**
     * totalPacketSize must equal the real encoded length on every model.
     * It used to be 2 too large for modern models, which misaligned every
     * second message in a multi-message read.
     */
    @Test
    fun `total packet size matches encoded length for every model`() {
        for (model in Models.entries) {
            for (payloadLen in listOf(0, 1, 4, 17)) {
                val msg = SppMessage(
                    MsgId.STATUS_UPDATED,
                    payload = ByteArray(payloadLen) { (it and 0xFF).toByte() },
                    model = model,
                )
                assertEquals(
                    "model=$model payloadLen=$payloadLen",
                    msg.encode().size,
                    msg.totalPacketSize,
                )
            }
        }
    }

    /** Back-to-back messages must all survive one chunk decode. */
    @Test
    fun `chunk decode recovers a run of messages`() {
        val model = Models.Buds3Pro
        val msgs = listOf(
            SppMessage(MsgId.BATTERY_TYPE, payload = byteArrayOf(80), model = model),
            SppMessage(MsgId.MUTE_EARBUD_STATUS_UPDATED, payload = byteArrayOf(1, 0), model = model),
            SppMessage(MsgId.STATUS_UPDATED, payload = ByteArray(12) { 5 }, model = model),
            SppMessage(MsgId.DEBUG_SKU, payload = byteArrayOf(7), model = model),
        )
        val buf = msgs.fold(ByteArray(0)) { acc, m -> acc + m.encode() }

        val result = SppMessage.decodeRawChunk(buf, buf.size, model)
        assertEquals(msgs.size, result.messages.size)
        assertEquals(buf.size, result.bytesConsumed)
        assertEquals(msgs.map { it.id }, result.messages.map { it.id })
    }

    @Test
    fun `crc is deterministic and bounded`() {
        val crc = Crc16.crc16Ccitt(MsgId.STATUS_UPDATED.v, byteArrayOf(1, 2, 3))
        assertEquals(crc, Crc16.crc16Ccitt(MsgId.STATUS_UPDATED.v, byteArrayOf(1, 2, 3)))
        assertTrue(crc in 0..0xFFFF)
    }

    @Test
    fun `chunk decode of empty buffer consumes nothing`() {
        val result = SppMessage.decodeRawChunk(ByteArray(0), 0, Models.Buds3Pro)
        assertTrue(result.messages.isEmpty())
        assertEquals(0, result.bytesConsumed)
    }

    /**
     * Encoders that construct SppMessage without a model hit this on encode()
     * — it used to be a silent crash in several encoder implementations.
     */
    @Test
    fun `model getter throws when no model was provided`() {
        val msg = SppMessage(MsgId.BATTERY_TYPE, payload = byteArrayOf(1))
        assertThrows(IllegalStateException::class.java) { msg.model }
    }

    /**
     * A stream containing no decodable frame must not retain its garbage:
     * the incoming buffer used to grow indefinitely whenever a link sent
     * bytes with no SOM (the 15 s idle timeout never fired because every
     * read refreshed `lastDataTime`).
     */
    @Test
    fun `chunk decode flushes garbage with no som`() {
        val garbage = ByteArray(64) { 5 } // 5 is neither SOM (253/254) nor EOM
        val result = SppMessage.decodeRawChunk(garbage, garbage.size, Models.Buds3Pro)

        assertTrue(result.messages.isEmpty())
        assertEquals("all garbage must be consumed", garbage.size, result.bytesConsumed)
    }

    @Test
    fun `chunk decode skips garbage prefix before a valid message`() {
        val model = Models.Buds3Pro
        val valid = SppMessage(MsgId.BATTERY_TYPE, payload = byteArrayOf(80), model = model).encode()
        val buf = ByteArray(10) { 5 } + valid

        val result = SppMessage.decodeRawChunk(buf, buf.size, model)
        assertEquals(1, result.messages.size)
        assertEquals(buf.size, result.bytesConsumed)
        assertEquals(MsgId.BATTERY_TYPE, result.messages[0].id)
    }
}