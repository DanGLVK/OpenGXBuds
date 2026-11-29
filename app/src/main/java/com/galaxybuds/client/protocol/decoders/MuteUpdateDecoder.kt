package com.galaxybuds.client.protocol.decoders

import com.galaxybuds.client.core.MsgId
import com.galaxybuds.client.core.Models
import com.galaxybuds.client.core.SppMessage
import com.galaxybuds.client.protocol.DeviceEvent

/** MUTE_EARBUD_STATUS_UPDATED (0xA3). Ported 1:1 from MuteUpdateDecoder.cs. */
class MuteUpdateDecoder(
    override val targetModel: Models,
    val leftMuted: Boolean,
    val rightMuted: Boolean,
) : DeviceEvent {
    override val sourceId: MsgId = MsgId.MUTE_EARBUD_STATUS_UPDATED

    companion object {
        fun parse(msg: SppMessage): MuteUpdateDecoder {
            val p = msg.payload
            val leftMuted = u8(p, 0) != 0
            val rightMuted = u8(p, 1) != 0
            return MuteUpdateDecoder(msg.model, leftMuted, rightMuted)
        }
    }
}