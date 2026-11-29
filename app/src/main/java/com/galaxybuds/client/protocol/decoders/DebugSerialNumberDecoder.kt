package com.galaxybuds.client.protocol.decoders

import com.galaxybuds.client.core.MsgId
import com.galaxybuds.client.core.Models
import com.galaxybuds.client.core.SppMessage
import com.galaxybuds.client.protocol.DeviceEvent

/** DEBUG_SERIAL_NUMBER (0x29). Ported 1:1 from DebugSerialNumberDecoder.cs. */
class DebugSerialNumberDecoder(
    override val targetModel: Models,
    val leftSerialNumber: String?,
    val rightSerialNumber: String?,
) : DeviceEvent {
    override val sourceId: MsgId = MsgId.DEBUG_SERIAL_NUMBER

    companion object {
        fun parse(msg: SppMessage): DebugSerialNumberDecoder {
            val p = msg.payload
            val left = ascii(p, 0, 11)
            val right = ascii(p, 11, 11)
            return DebugSerialNumberDecoder(msg.model, left, right)
        }
    }
}