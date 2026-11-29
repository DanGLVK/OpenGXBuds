package com.galaxybuds.client.protocol.decoders

import com.galaxybuds.client.core.MsgId
import com.galaxybuds.client.core.Models
import com.galaxybuds.client.core.SppMessage
import com.galaxybuds.client.protocol.DeviceEvent

/** CHECK_THE_FIT_OF_EARBUDS_RESULT (0x9E). Ported 1:1 from FitTestDecoder.cs. */
class FitTestDecoder(
    override val targetModel: Models,
    val left: Result,
    val right: Result,
) : DeviceEvent {
    override val sourceId: MsgId = MsgId.CHECK_THE_FIT_OF_EARBUDS_RESULT

    enum class Result {
        Bad, Good, TestFailed
    }

    companion object {
        fun parse(msg: SppMessage): FitTestDecoder {
            val p = msg.payload
            return FitTestDecoder(
                targetModel = msg.model,
                left = Result.entries.getOrNull(u8(p, 0)) ?: Result.Bad,
                right = Result.entries.getOrNull(u8(p, 1)) ?: Result.Bad,
            )
        }
    }
}