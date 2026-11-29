package com.galaxybuds.client.protocol.decoders

import com.galaxybuds.client.core.MsgId
import com.galaxybuds.client.core.Models
import com.galaxybuds.client.core.SppMessage
import com.galaxybuds.client.protocol.DeviceEvent

/** CRADLE_SERIAL_NUMBER (0xCD). Ported 1:1 from CradleSerialNumberDecoder.cs. */
class CradleSerialNumberDecoder(
    override val targetModel: Models,
    val softwareVersion: String?,
    val serialNumber: String?,
) : DeviceEvent {
    override val sourceId: MsgId = MsgId.CRADLE_SERIAL_NUMBER

    companion object {
        fun parse(msg: SppMessage): CradleSerialNumberDecoder {
            val p = msg.payload
            var softwareVersion: String? = null
            var serialNumber: String? = null
            try {
                if (p.size >= 9) softwareVersion = ascii(p, 0, 9)
                if (p.size >= 20) serialNumber = ascii(p, 9, 11)
            } catch (e: IndexOutOfBoundsException) {
                // Failed to parse the message, keep fields null
            }
            return CradleSerialNumberDecoder(msg.model, softwareVersion, serialNumber)
        }
    }
}