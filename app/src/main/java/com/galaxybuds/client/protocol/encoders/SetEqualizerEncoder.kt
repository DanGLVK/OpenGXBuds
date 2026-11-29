package com.galaxybuds.client.protocol.encoders

import com.galaxybuds.client.core.Models
import com.galaxybuds.client.core.MsgId
import com.galaxybuds.client.core.MsgType
import com.galaxybuds.client.core.SppMessage

/** Ported from SetEqualizerEncoder.cs. */
class SetEqualizerEncoder : BaseMessageEncoder() {
    var isEnabled: Boolean = false
    var preset: Int = 0
    private val dolbyMode: Boolean = false

    override fun encode(): SppMessage {
        val payload: ByteArray

        // Dolby mode has no effect on the Buds+/Live/Pro
        if (targetModel == Models.Buds) {
            var rawPreset = preset
            if (!dolbyMode)
                rawPreset += 5

            payload = byteArrayOf((if (isEnabled) 1 else 0).toByte(), rawPreset.toByte())
        } else {
            payload = byteArrayOf(if (!isEnabled) 0 else (preset + 1).toByte())
        }

        return SppMessage(MsgId.EQUALIZER, MsgType.Request, payload, targetModel)
    }
}