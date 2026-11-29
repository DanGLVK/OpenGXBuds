package com.galaxybuds.client.protocol.decoders

import com.galaxybuds.client.core.MsgId
import com.galaxybuds.client.core.Models
import com.galaxybuds.client.core.SppMessage
import com.galaxybuds.client.protocol.DeviceEvent

/** RESET (0x50). Ported 1:1 from ResetResponseDecoder.cs. */
class ResetResponseDecoder(
    override val targetModel: Models,
    val resultCode: Int,
) : DeviceEvent {
    override val sourceId: MsgId = MsgId.RESET

    companion object {
        fun parse(msg: SppMessage): ResetResponseDecoder {
            val p = msg.payload
            return ResetResponseDecoder(msg.model, u8(p, 0))
        }
    }
}