package com.galaxybuds.client.protocol.encoders

import com.galaxybuds.client.core.MsgId
import com.galaxybuds.client.core.MsgType
import com.galaxybuds.client.core.SppMessage
import com.galaxybuds.client.core.TouchOption

/** Ported from SetTouchOptionsEncoder.cs. */
class SetTouchOptionsEncoder : BaseMessageEncoder() {
    var leftAction: TouchOption = TouchOption.VoiceAssistant
    var rightAction: TouchOption = TouchOption.VoiceAssistant

    override fun encode(): SppMessage {
        val byteL = spec.touchMap.toByte(leftAction)
            ?: throw IllegalArgumentException("$leftAction is not mapped for $targetModel")
        val byteR = spec.touchMap.toByte(rightAction)
            ?: throw IllegalArgumentException("$rightAction is not mapped for $targetModel")

        return SppMessage(
            MsgId.SET_TOUCHPAD_OPTION, MsgType.Request,
            byteArrayOf(byteL.toByte(), byteR.toByte()),
            targetModel,
        )
    }
}