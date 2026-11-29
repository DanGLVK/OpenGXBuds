package com.galaxybuds.client.protocol.decoders

import com.galaxybuds.client.core.MsgId
import com.galaxybuds.client.core.Models
import com.galaxybuds.client.core.SppMessage
import com.galaxybuds.client.protocol.DeviceEvent

/** HIDDEN_CMD_DATA (0x13). Ported 1:1 from HiddenCmdDataDecoder.cs. */
class HiddenCmdDataDecoder(
    override val targetModel: Models,
    val content: String,
) : DeviceEvent {
    override val sourceId: MsgId = MsgId.HIDDEN_CMD_DATA

    companion object {
        fun parse(msg: SppMessage): HiddenCmdDataDecoder =
            HiddenCmdDataDecoder(
                targetModel = msg.model,
                content = String(msg.payload, Charsets.US_ASCII),
            )
    }
}