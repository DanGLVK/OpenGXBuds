package com.galaxybuds.client.protocol.decoders

import com.galaxybuds.client.core.MsgId
import com.galaxybuds.client.core.Models
import com.galaxybuds.client.core.SppMessage
import com.galaxybuds.client.protocol.DeviceEvent

/** DEBUG_BUILD_INFO (0x28). Ported 1:1 from DebugBuildInfoDecoder.cs. */
class DebugBuildInfoDecoder(
    override val targetModel: Models,
    val buildString: String?,
) : DeviceEvent {
    override val sourceId: MsgId = MsgId.DEBUG_BUILD_INFO

    companion object {
        fun parse(msg: SppMessage): DebugBuildInfoDecoder {
            val p = msg.payload
            val buildString = String(p, Charsets.US_ASCII)
            return DebugBuildInfoDecoder(msg.model, buildString)
        }
    }
}