package com.galaxybuds.client.core

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SmepProtocolTest {
    private val model = Models.BudsCore

    @Test
    fun readPropertyFrameUnwrapsToRequestedProperty() {
        val raw = SmepProtocol.readPropertyFrame(SmepProtocol.ALL_CURRENT_STATES, model)
        assertEquals(0xFC, raw.first().toInt() and 0xFF)
        assertEquals(0xCC, raw.last().toInt() and 0xFF)
        val chunk = SppMessage.decodeRawChunk(raw, raw.size, model, alternative = true)
        assertEquals(1, chunk.messages.size)
        val alt = SmepProtocol.unwrap(chunk.messages[0])
        assertNotNull(alt)
        assertEquals(MsgId.READ_PROPERTY.v, alt!!.id)
        assertArrayEquals(
            byteArrayOf(SmepProtocol.ALL_CURRENT_STATES.toByte(), (SmepProtocol.ALL_CURRENT_STATES shr 8).toByte()),
            alt.payload,
        )
    }

    @Test
    fun renamePropertiesMatchUpstreamFormat() {
        val name = "My Buds"
        val millis = 0x0102030405060708L
        val encoded = SmepProtocol.encodeRenameProperties(name, millis)
        val props = SmepProtocol.decodeProperties(encoded)
        assertEquals(2, props.size)

        assertEquals(SmepProtocol.CMD_PERSONALIZED_NAME_TIMESTAMP, props[0].type)
        assertArrayEquals(byteArrayOf(0, 0, 1, 2, 3, 4, 5, 6, 7, 8), props[0].value)

        assertEquals(SmepProtocol.CMD_PERSONALIZED_NAME_VALUE, props[1].type)
        assertArrayEquals(byteArrayOf(0, 0) + name.toByteArray(Charsets.UTF_8), props[1].value)
    }

    @Test
    fun renameFrameWrapsWriteProperty() {
        val raw = SmepProtocol.renameFrame("Buds", 1234L, model)
        val chunk = SppMessage.decodeRawChunk(raw, raw.size, model, alternative = true)
        val alt = SmepProtocol.unwrap(chunk.messages.single())!!
        assertEquals(MsgId.WRITE_PROPERTY.v, alt.id)
        val props = SmepProtocol.decodeProperties(alt.payload)
        assertEquals(SmepProtocol.CMD_PERSONALIZED_NAME_TIMESTAMP, props[0].type)
        assertEquals(SmepProtocol.CMD_PERSONALIZED_NAME_VALUE, props[1].type)
    }

    @Test
    fun renameInfoReadsLimitAndCurrentName() {
        val featuresPayload = byteArrayOf(
            SmepProtocol.SUPPORTED_FEATURES.toByte(), (SmepProtocol.SUPPORTED_FEATURES shr 8).toByte(),
        ) + SmepProtocol.encodeProperty(SmepProtocol.FEATURE_CHANGE_DEVICE_NAME, byteArrayOf(30))
        val statesPayload = byteArrayOf(
            SmepProtocol.ALL_CURRENT_STATES.toByte(), (SmepProtocol.ALL_CURRENT_STATES shr 8).toByte(),
        ) + SmepProtocol.encodeProperty(
            SmepProtocol.STATE_CURRENT_NAME,
            "Galaxy Buds Core".toByteArray(Charsets.UTF_8),
        )
        val features = SmepProtocol.decodeReadProperty(
            SmepProtocol.AltMessage(MsgId.READ_PROPERTY.v, MsgType.Response, featuresPayload)
        )!!
        val states = SmepProtocol.decodeReadProperty(
            SmepProtocol.AltMessage(MsgId.READ_PROPERTY.v, MsgType.Response, statesPayload)
        )!!
        val info = SmepProtocol.renameInfoFrom(features, states)!!
        assertEquals(30, info.maxBytes)
        assertEquals("Galaxy Buds Core", info.currentName)
    }

    @Test
    fun ackAndValidation() {
        assertTrue(
            SmepProtocol.isRenameAck(
                SmepProtocol.AltMessage(
                    MsgId.UNIVERSAL_MSG_ID_ACKNOWLEDGEMENT.v,
                    MsgType.Response,
                    byteArrayOf(SmepProtocol.PERSONALIZED_NAME_WRITE.toByte(), 0),
                )
            )
        )
        assertFalse(SmepProtocol.isRenameAck(SmepProtocol.AltMessage(66, MsgType.Response, byteArrayOf(1))))
        assertTrue(SmepProtocol.isValidName("abc", 4))
        assertTrue(SmepProtocol.isValidName("abcd", 4))
        assertFalse(SmepProtocol.isValidName("abcde", 4))
        assertFalse(SmepProtocol.isValidName("", 4))
    }
}
