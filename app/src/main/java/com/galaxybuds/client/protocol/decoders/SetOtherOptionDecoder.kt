package com.galaxybuds.client.protocol.decoders

import com.galaxybuds.client.core.MsgId
import com.galaxybuds.client.core.Models
import com.galaxybuds.client.core.SppMessage
import com.galaxybuds.client.core.TouchOption
import com.galaxybuds.client.device.DeviceSpecHelper
import com.galaxybuds.client.protocol.DeviceEvent

/** SET_TOUCHPAD_OTHER_OPTION (0x93). Ported 1:1 from SetOtherOptionDecoder.cs. */
class SetOtherOptionDecoder(
    override val targetModel: Models,
    val optionType: TouchOption?,
) : DeviceEvent {
    override val sourceId: MsgId = MsgId.SET_TOUCHPAD_OTHER_OPTION

    companion object {
        fun parse(msg: SppMessage): SetOtherOptionDecoder {
            val p = msg.payload
            val spec = DeviceSpecHelper.findByModel(msg.model)
            val optionType = spec?.touchMap?.fromByte(u8(p, 0).toByte())
            return SetOtherOptionDecoder(msg.model, optionType)
        }
    }
}