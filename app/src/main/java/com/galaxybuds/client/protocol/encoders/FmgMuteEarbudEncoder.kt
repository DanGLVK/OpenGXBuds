package com.galaxybuds.client.protocol.encoders

import com.galaxybuds.client.core.MsgId
import com.galaxybuds.client.core.MsgType
import com.galaxybuds.client.core.SppMessage

/** Ported from FmgMuteEarbudEncoder.cs. */
class FmgMuteEarbudEncoder : BaseMessageEncoder() {
    var isLeftMuted: Boolean = false
    var isRightMuted: Boolean = false

    override fun encode(): SppMessage {
        return SppMessage(
            MsgId.MUTE_EARBUD, MsgType.Request,
            byteArrayOf(
                (if (isLeftMuted) 1 else 0).toByte(),
                (if (isRightMuted) 1 else 0).toByte(),
            ),
            targetModel
        )
    }
}