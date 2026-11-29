package com.galaxybuds.client.protocol.decoders

import com.galaxybuds.client.core.MsgId
import com.galaxybuds.client.core.Models
import com.galaxybuds.client.core.SdkEarbudResult
import com.galaxybuds.client.core.SppMessage
import com.galaxybuds.client.protocol.DeviceEvent

/** RESP (0x51). Ported 1:1 from GenericResponseDecoder.cs. */
class GenericResponseDecoder(
    override val targetModel: Models,
    val messageId: MsgId,
    val resultCode: SdkEarbudResult,
    val extraData: Int?,
) : DeviceEvent {
    override val sourceId: MsgId = MsgId.RESP

    companion object {
        fun parse(msg: SppMessage): GenericResponseDecoder {
            val p = msg.payload
            val messageId = MsgId.from(u8(p, 0))
            val resultCode = SdkEarbudResult.from(u8(p, 1))
            val extraData = if (p.size > 2) u8(p, 2) else null
            return GenericResponseDecoder(msg.model, messageId, resultCode, extraData)
        }
    }
}