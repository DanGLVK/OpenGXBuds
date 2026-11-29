package com.galaxybuds.client.protocol.encoders

import com.galaxybuds.client.core.MsgId
import com.galaxybuds.client.core.MsgType
import com.galaxybuds.client.core.SppMessage
import com.galaxybuds.client.device.Features

/** Ported from LockTouchpadEncoder.cs. */
class LockTouchpadEncoder : BaseMessageEncoder() {
    var lockAll: Boolean = false
    var tapOn: Boolean = false
    var doubleTapOn: Boolean = false
    var tripleTapOn: Boolean = false
    var holdTapOn: Boolean = false
    var doubleTapCallOn: Boolean = false
    var holdTapCallOn: Boolean = false

    override fun encode(): SppMessage {
        val stream = ArrayList<Byte>()
        stream.add((if (!lockAll) 1 else 0).toByte())
        stream.add((if (tapOn) 1 else 0).toByte())
        stream.add((if (doubleTapOn) 1 else 0).toByte())
        stream.add((if (tripleTapOn) 1 else 0).toByte())
        stream.add((if (holdTapOn) 1 else 0).toByte())

        if (spec.supports(Features.AdvancedTouchLockForCalls)) {
            stream.add((if (doubleTapCallOn) 1 else 0).toByte())
            stream.add((if (holdTapCallOn) 1 else 0).toByte())
        }

        return SppMessage(MsgId.LOCK_TOUCHPAD, MsgType.Request, stream.toByteArray(), targetModel)
    }
}