package com.galaxybuds.client.protocol.encoders

import com.galaxybuds.client.core.MsgId
import com.galaxybuds.client.core.MsgType
import com.galaxybuds.client.core.SppMessage

/** Ported from CustomizeAmbientEncoder.cs. */
class CustomizeAmbientEncoder : BaseMessageEncoder() {
    var isEnabled: Boolean = false
    var ambientVolumeLeft: Byte = 0
    var ambientVolumeRight: Byte = 0
    var ambientTone: Byte = 0

    override fun encode(): SppMessage {
        val stream = ArrayList<Byte>()
        stream.add((if (isEnabled) 1 else 0).toByte())
        stream.add(ambientVolumeLeft)
        stream.add(ambientVolumeRight)
        stream.add(ambientTone)

        return SppMessage(MsgId.CUSTOMIZE_AMBIENT_SOUND, MsgType.Request, stream.toByteArray(), targetModel)
    }
}
