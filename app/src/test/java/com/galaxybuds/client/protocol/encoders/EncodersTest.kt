package com.galaxybuds.client.protocol.encoders

import com.galaxybuds.client.core.Models
import com.galaxybuds.client.core.SppMessage
import com.galaxybuds.client.core.TouchOption
import com.galaxybuds.client.device.DeviceSpecHelper
import com.galaxybuds.client.device.Features
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.TimeZone

/**
 * Every encoder must:
 * 1. embed its target model in the returned SppMessage — encoders that forget
 *    crash with IllegalStateException("No model set") in SppMessage.encode()
 *    (this bit six encoder implementations before being fixed);
 * 2. produce a frame that decodes back to the same id and payload.
 */
class EncodersTest {

    /** Zero-arg factories for every encoder; each must encode on its defaults. */
    private val factories: List<Pair<String, () -> BaseMessageEncoder>> = listOf(
        "TouchAndHoldNoiseControls" to { TouchAndHoldNoiseControls() },
        "SetTouchOptions" to { SetTouchOptionsEncoder() },
        "UpdateTime" to { UpdateTimeEncoder() },
        "ManagerInfo" to { ManagerInfoEncoder() },
        "HiddenCmdData" to { HiddenCmdDataEncoder() },
        "LogTraceData" to { LogTraceDataEncoder() },
        "LogCoredumpData" to { LogCoredumpDataEncoder() },
        "LockTouchpad" to { LockTouchpadEncoder() },
        "CustomizeAmbient" to { CustomizeAmbientEncoder() },
        "FmgMuteEarbud" to { FmgMuteEarbudEncoder() },
        "SetEqualizer" to { SetEqualizerEncoder() },
        "SetFmmConfig" to { SetFmmConfigEncoder() },
    )

    @Test
    fun `every encoder embeds its target model and produces a decodable frame`() {
        for ((name, factory) in factories) {
            for (model in listOf(Models.Buds3Pro, Models.BudsPro)) {
                val encoder = factory()
                encoder.targetModel = model

                val msg = encoder.encode()
                assertEquals("$name must carry model", model, msg.model)

                val bytes = msg.encode()
                val spec = DeviceSpecHelper.findByModel(model)!!
                assertEquals(
                    "$name must start with the model's SOM",
                    spec.startOfMessage,
                    bytes[0].toInt() and 0xFF,
                )

                val decoded = SppMessage.decode(bytes, bytes.size, model)
                assertEquals("$name id round trip", msg.id, decoded.id)
                assertArrayEquals("$name payload round trip", msg.payload, decoded.payload)
            }
        }
    }

    @Test
    fun `update time encoder writes timestamp and offset at the right positions`() {
        val encoder = UpdateTimeEncoder().apply {
            targetModel = Models.Buds3Pro
            timestamp = 0x0123456789ABCDEFL
            offset = 7_200_000 // 2 hours
        }

        val payload = encoder.encode().payload

        assertEquals(12, payload.size)
        val ts = ByteBuffer.wrap(payload.copyOf(8))
            .order(ByteOrder.LITTLE_ENDIAN).long
        assertEquals(0x0123456789ABCDEFL, ts)
        val off = ByteBuffer.wrap(payload.copyOfRange(8, 12))
            .order(ByteOrder.LITTLE_ENDIAN).int
        assertEquals(7_200_000, off)
    }

    @Test
    fun `update time encoder defaults to now and the local raw offset`() {
        val encoder = UpdateTimeEncoder().apply { targetModel = Models.Buds3Pro }
        val payload = encoder.encode().payload

        val ts = ByteBuffer.wrap(payload.copyOf(8)).order(ByteOrder.LITTLE_ENDIAN).long
        val off = ByteBuffer.wrap(payload.copyOfRange(8, 12)).order(ByteOrder.LITTLE_ENDIAN).int

        assertTrue("timestamp should be recent", Math.abs(ts - System.currentTimeMillis()) < 60_000)
        assertEquals(TimeZone.getDefault().rawOffset, off)
    }

    @Test
    fun `touch and hold noise controls payload follows dual-side feature`() {
        for (model in listOf(Models.Buds3Pro, Models.BudsPro)) {
            val encoder = TouchAndHoldNoiseControls().apply { targetModel = model }
            val msg = encoder.encode()
            val spec = DeviceSpecHelper.findByModel(model)!!

            // Default cycle mode is Unknown: 2 bytes per side on Buds3+,
            // legacy fallback (3 bytes) on older families.
            val perSide = if (spec.device >= Models.Buds3) 2 else 3
            val expected = if (spec.supports(Features.NoiseControlModeDualSide)) 2 * perSide else perSide
            assertEquals("model=$model", expected, msg.payload.size)
        }
    }

    @Test
    fun `set touch options encoder throws instead of sending byte 0 for unmapped option`() {
        // Original Buds (BudsTouchMap) has no mapping for NoiseControl — the
        // silent-substitution bug programmed byte 0 ("Voice assistant").
        val encoder = SetTouchOptionsEncoder().apply {
            targetModel = Models.Buds
            leftAction = TouchOption.NoiseControl
            rightAction = TouchOption.NoiseControl
        }
        try {
            encoder.encode()
            fail("expected IllegalArgumentException for unmapped option")
        } catch (expected: IllegalArgumentException) {
        }
    }

    @Test
    fun `set touch options encoder writes mapped bytes for the standard map`() {
        val encoder = SetTouchOptionsEncoder().apply {
            targetModel = Models.Buds3Pro
            leftAction = TouchOption.Volume // StandardTouchMap: 3
            rightAction = TouchOption.SpotifySpotOn // StandardTouchMap: 4
        }
        val msg = encoder.encode()
        assertArrayEquals(byteArrayOf(3, 4), msg.payload)
    }

    @Test
    fun `hidden cmd data encoder uses us-ascii command id`() {
        val encoder = HiddenCmdDataEncoder().apply {
            targetModel = Models.Buds3Pro
            commandId = "07FC"
            parameter = null
        }
        assertArrayEquals("07FC".toByteArray(Charsets.US_ASCII), encoder.encode().payload)
    }

    @Test
    fun `log data encoders write two little-endian ints`() {
        for (id in listOf(
            com.galaxybuds.client.core.MsgId.LOG_TRACE_DATA,
            com.galaxybuds.client.core.MsgId.LOG_COREDUMP_DATA,
        )) {
            val encoder = if (id == com.galaxybuds.client.core.MsgId.LOG_TRACE_DATA) {
                LogTraceDataEncoder().apply {
                    offset = 0x11223344
                    size = 0x55667788.toInt()
                }
            } else {
                LogCoredumpDataEncoder().apply {
                    offset = 0x11223344
                    size = 0x55667788.toInt()
                }
            }
            encoder.targetModel = Models.Buds3Pro
            val msg = encoder.encode()
            assertEquals(id, msg.id)
            assertEquals(8, msg.payload.size)

            val off = ByteBuffer.wrap(msg.payload.copyOfRange(0, 4)).order(ByteOrder.LITTLE_ENDIAN).int
            val sizeVal = ByteBuffer.wrap(msg.payload.copyOfRange(4, 8)).order(ByteOrder.LITTLE_ENDIAN).int
            assertEquals(0x11223344, off)
            assertEquals(0x55667788.toInt(), sizeVal)
        }
    }

    @Test
    fun `manager info encoder writes type and sdk version`() {
        val msg = ManagerInfoEncoder().apply {
            targetModel = Models.Buds3Pro
            type = com.galaxybuds.client.core.ClientDeviceType.Samsung
            androidSdkVersion = 34
        }.encode()

        assertArrayEquals(byteArrayOf(1, 1, 34), msg.payload)
    }
}
