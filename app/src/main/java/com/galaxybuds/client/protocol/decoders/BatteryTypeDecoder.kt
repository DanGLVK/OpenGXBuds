package com.galaxybuds.client.protocol.decoders

import com.galaxybuds.client.core.MsgId
import com.galaxybuds.client.core.Models
import com.galaxybuds.client.core.SppMessage
import com.galaxybuds.client.protocol.DeviceEvent

/** BATTERY_TYPE (0x94). Ported 1:1 from BatteryTypeDecoder.cs. */
class BatteryTypeDecoder(
    override val targetModel: Models,
    val leftBatteryType: String?,
    val rightBatteryType: String?,
) : DeviceEvent {
    override val sourceId: MsgId = MsgId.BATTERY_TYPE

    companion object {
        fun parse(msg: SppMessage): BatteryTypeDecoder {
            val p = msg.payload
            val left = ascii(p, 0, 2)
            val right = ascii(p, 2, 2)
            return BatteryTypeDecoder(msg.model, left, right)
        }
    }
}