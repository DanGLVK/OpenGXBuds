package com.galaxybuds.client.protocol.decoders

import com.galaxybuds.client.core.MsgId
import com.galaxybuds.client.core.Models
import com.galaxybuds.client.core.SppMessage
import com.galaxybuds.client.protocol.DeviceEvent

/** NOISE_REDUCTION_MODE_UPDATE (0x9B). Ported 1:1 from NoiseReductionModeUpdateDecoder.cs. */
class NoiseReductionModeUpdateDecoder(
    override val targetModel: Models,
    val enabled: Boolean,
) : DeviceEvent {
    override val sourceId: MsgId = MsgId.NOISE_REDUCTION_MODE_UPDATE

    companion object {
        fun parse(msg: SppMessage): NoiseReductionModeUpdateDecoder {
            val p = msg.payload
            return NoiseReductionModeUpdateDecoder(msg.model, u8(p, 0) == 1)
        }
    }
}