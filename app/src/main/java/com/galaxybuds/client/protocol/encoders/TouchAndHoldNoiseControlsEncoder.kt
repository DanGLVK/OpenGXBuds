package com.galaxybuds.client.protocol.encoders

import com.galaxybuds.client.core.Models
import com.galaxybuds.client.core.MsgId
import com.galaxybuds.client.core.MsgType
import com.galaxybuds.client.core.NoiseControlCycleMode
import com.galaxybuds.client.core.SppMessage
import com.galaxybuds.client.device.Features

/** Ported from TouchAndHoldNoiseControlsEncoder.cs. */
class TouchAndHoldNoiseControls : BaseMessageEncoder() {
    var cycleMode: NoiseControlCycleMode = NoiseControlCycleMode.Unknown
    var cycleModeRight: NoiseControlCycleMode = NoiseControlCycleMode.Unknown

    override fun encode(): SppMessage {
        val states = if (spec.supports(Features.NoiseControlModeDualSide))
            getValues(cycleMode) + getValues(cycleModeRight)
        else
            getValues(cycleMode)

        return SppMessage(MsgId.SET_TOUCH_AND_HOLD_NOISE_CONTROLS, MsgType.Request, states, targetModel)
    }

    private fun getValues(mode: NoiseControlCycleMode): ByteArray {
        if (spec.device >= Models.Buds3) {
            // New format
            return when (mode) {
                NoiseControlCycleMode.AncOff -> byteArrayOf((8 + 4).toByte())
                NoiseControlCycleMode.AmbOff -> byteArrayOf((0 + 4).toByte())
                NoiseControlCycleMode.AncAmb -> byteArrayOf((8 + 0).toByte())
                else -> byteArrayOf(0, 0)
            }
        } else {
            return when (mode) {
                NoiseControlCycleMode.AncOff -> byteArrayOf(1, 0, 1)
                NoiseControlCycleMode.AmbOff -> byteArrayOf(0, 1, 1)
                NoiseControlCycleMode.AncAmb -> byteArrayOf(1, 1, 0)
                else -> byteArrayOf(0, 0, 0)
            }
        }
    }
}