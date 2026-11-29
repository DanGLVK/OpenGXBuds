package com.galaxybuds.client.protocol.decoders

import com.galaxybuds.client.core.MsgId
import com.galaxybuds.client.core.Models
import com.galaxybuds.client.core.SppMessage
import com.galaxybuds.client.protocol.DeviceEvent

/** AMBIENT_VOLUME (0x84). Ported 1:1 from AmbientVolumeDecoder.cs. */
class AmbientVolumeDecoder(
    override val targetModel: Models,
    val ambientVolume: Int,
) : DeviceEvent {
    override val sourceId: MsgId = MsgId.AMBIENT_VOLUME

    companion object {
        fun parse(msg: SppMessage): AmbientVolumeDecoder {
            val p = msg.payload
            return AmbientVolumeDecoder(msg.model, u8(p, 0))
        }
    }
}