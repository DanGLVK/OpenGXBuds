package com.galaxybuds.client.protocol.decoders

import com.galaxybuds.client.core.LegacyWearState
import com.galaxybuds.client.core.MsgId
import com.galaxybuds.client.core.Models
import com.galaxybuds.client.core.NoiseControlMode
import com.galaxybuds.client.core.SppMessage
import com.galaxybuds.client.protocol.DeviceEvent

/** NOISE_CONTROLS_UPDATE (0x77). Ported 1:1 from NoiseControlUpdateDecoder.cs. */
class NoiseControlUpdateDecoder(
    override val targetModel: Models,
    val mode: NoiseControlMode,
    val wearingState: LegacyWearState?,
) : DeviceEvent {
    override val sourceId: MsgId = MsgId.NOISE_CONTROLS_UPDATE

    companion object {
        fun parse(msg: SppMessage): NoiseControlUpdateDecoder {
            val p = msg.payload
            val mode = NoiseControlMode.entries.firstOrNull { it.v == u8(p, 0) } ?: NoiseControlMode.Off
            val wearingState = if (p.size > 1) {
                LegacyWearState.entries.firstOrNull { it.v == u8(p, 1) }
            } else {
                null
            }
            return NoiseControlUpdateDecoder(msg.model, mode, wearingState)
        }
    }
}