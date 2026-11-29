package com.galaxybuds.client.protocol.decoders

import com.galaxybuds.client.core.MsgId
import com.galaxybuds.client.core.Models
import com.galaxybuds.client.core.SppMessage
import com.galaxybuds.client.protocol.DeviceEvent

/** SET_FMM_CONFIG (0xAC). Ported 1:1 from SetFmmConfigDecoder.cs. */
class SetFmmConfigDecoder(
    override val targetModel: Models,
    val response: Int,
) : DeviceEvent {
    override val sourceId: MsgId = MsgId.SET_FMM_CONFIG

    companion object {
        fun parse(msg: SppMessage): SetFmmConfigDecoder {
            val p = msg.payload
            val response = if (p.isNotEmpty()) u8(p, 0) else 0xFF
            return SetFmmConfigDecoder(msg.model, response)
        }
    }
}