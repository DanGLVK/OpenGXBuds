package com.galaxybuds.client.protocol.encoders

import com.galaxybuds.client.core.MsgId
import com.galaxybuds.client.core.MsgType
import com.galaxybuds.client.core.Models
import com.galaxybuds.client.core.SppMessage

/** Ported from CustomizeAmbientEncoder.cs (plus the Core manager's layout). */
class CustomizeAmbientEncoder : BaseMessageEncoder() {
    var isEnabled: Boolean = false
    var ambientVolumeLeft: Byte = 0
    var ambientVolumeRight: Byte = 0
    var ambientTone: Byte = 0
    var voiceBoost: Byte = 0
    var noiseReductionLevel: Byte = 0

    override fun encode(): SppMessage {
        val stream = ArrayList<Byte>()
        stream.add((if (isEnabled) 1 else 0).toByte())
        stream.add(ambientVolumeLeft)
        stream.add(ambientVolumeRight)
        stream.add(ambientTone)
        // Samsung's official Buds Core manager (C0543g) always sends six
        // bytes: on, left, right, tone, conversation boost, noise reduction.
        // A four-byte request is ignored by Core firmware.
        if (targetModel == Models.BudsCore || targetModel == Models.Buds4Pro) {
            stream.add(voiceBoost)
            stream.add(noiseReductionLevel)
        }

        return SppMessage(MsgId.CUSTOMIZE_AMBIENT_SOUND, MsgType.Request, stream.toByteArray(), targetModel)
    }
}
