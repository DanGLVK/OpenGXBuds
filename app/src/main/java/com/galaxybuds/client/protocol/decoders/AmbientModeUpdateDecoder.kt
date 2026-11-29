package com.galaxybuds.client.protocol.decoders

import com.galaxybuds.client.core.MsgId
import com.galaxybuds.client.core.Models
import com.galaxybuds.client.core.SppMessage
import com.galaxybuds.client.protocol.DeviceEvent

/** AMBIENT_MODE_UPDATED (0x81). Ported 1:1 from AmbientModeUpdateDecoder.cs. */
class AmbientModeUpdateDecoder(
    override val targetModel: Models,
    val enabled: Boolean,
) : DeviceEvent {
    override val sourceId: MsgId = MsgId.AMBIENT_MODE_UPDATED

    companion object {
        fun parse(msg: SppMessage): AmbientModeUpdateDecoder {
            val p = msg.payload
            val enabled = u8(p, 0) == 1
            return AmbientModeUpdateDecoder(msg.model, enabled)
        }
    }
}