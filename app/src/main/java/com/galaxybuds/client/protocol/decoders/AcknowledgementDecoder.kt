package com.galaxybuds.client.protocol.decoders

import com.galaxybuds.client.core.MsgId
import com.galaxybuds.client.core.Models
import com.galaxybuds.client.core.SppMessage
import com.galaxybuds.client.device.DeviceSpecHelper
import com.galaxybuds.client.device.Features
import com.galaxybuds.client.protocol.DeviceEvent

/**
 * UNIVERSAL_MSG_ID_ACKNOWLEDGEMENT (0x42). Ported 1:1 from AcknowledgementDecoder.cs
 * and the Message/Parameter ack parameter classes.
 */
class AcknowledgementDecoder(
    override val targetModel: Models,
    val id: MsgId,
    val rawParameters: ByteArray,
    val parameters: AckParameter?,
) : DeviceEvent {
    override val sourceId: MsgId = MsgId.UNIVERSAL_MSG_ID_ACKNOWLEDGEMENT

    sealed class AckParameter {
        /** Boolean or single byte value. */
        class SimpleAckParameter(val value: Int) : AckParameter()

        /** Inverted boolean. */
        class InvertedAckParameter(val value: Int) : AckParameter()

        /** SET_TOUCH_AND_HOLD_NOISE_CONTROLS (0x79). */
        class TouchAndHoldNoiseControlsAckParameter(
            val leftActiveNoiseCanceling: Boolean,
            val leftAmbientSound: Boolean,
            val leftOff: Boolean,
            val activeNoiseCanceling: Boolean,
            val ambientSound: Boolean,
            val off: Boolean,
        ) : AckParameter()

        /** CUSTOMIZE_AMBIENT_SOUND (0x82). */
        class CustomizeSoundAckParameter(
            val customizeSoundOn: Boolean,
            val leftLevel: Int,
            val rightLevel: Int,
            val tone: Int,
            val conversationBoost: Boolean,
            val noiseReductionLevel: Int,
        ) : AckParameter()

        /** LOCK_TOUCHPAD (0x90). */
        class LockTouchpadAckParameter(
            val touchpadLock: Boolean,
            val tapOn: Boolean,
            val doubleTapOn: Boolean,
            val tripleTapOn: Boolean,
            val touchAndHoldOn: Boolean,
            val forCallDoubleTap: Boolean,
            val forCallTouchAndHold: Boolean,
            val supportsAdvancedTouchLock: Boolean,
        ) : AckParameter()

        /** SET_TOUCHPAD_OPTION (0x92). */
        class SetTouchpadOptionAckParameter(
            val leftOption: Int,
            val rightOption: Int,
        ) : AckParameter()

        /** MUTE_EARBUD (0xA2). */
        class MuteEarbudAckParameter(
            val leftMute: Boolean,
            val rightMute: Boolean,
        ) : AckParameter()
    }

    companion object {
        fun parse(msg: SppMessage): AcknowledgementDecoder {
            val model = msg.model
            val p = msg.payload
            val id = MsgId.from(u8(p, 0))
            val rawParameters = if (p.size > 1) p.copyOfRange(1, p.size) else byteArrayOf()
            var parameters: AckParameter? = null
            // The read helpers are OOB-safe (they read 0 past the end), so a
            // truncated ack used to parse as "every feature off/0" instead of
            // "no data". Require the minimum size each ack layout needs;
            // shorter payloads are acknowledged without parameters.
            val hasParams = when (id) {
                MsgId.SET_CALL_PATH_CONTROL, MsgId.SET_SEAMLESS_CONNECTION ->
                    rawParameters.isNotEmpty()
                MsgId.SET_TOUCH_AND_HOLD_NOISE_CONTROLS -> {
                    val dualSide = DeviceSpecHelper.findByModel(model)
                        ?.supports(Features.NoiseControlModeDualSide) == true
                    rawParameters.size >= (if (dualSide) 6 else 3)
                }
                MsgId.CUSTOMIZE_AMBIENT_SOUND -> rawParameters.size >= 6
                MsgId.SET_TOUCHPAD_OPTION, MsgId.MUTE_EARBUD -> rawParameters.size >= 2
                else -> rawParameters.isNotEmpty()
            }
            if (hasParams) {
                parameters = when (id) {
                    MsgId.ADJUST_SOUND_SYNC,
                    MsgId.SET_SIDETONE,
                    MsgId.SET_ANC_WITH_ONE_EARBUD,
                    MsgId.NECK_POSTURE_SET,
                    MsgId.EXTRA_CLEAR_SOUND_CALL,
                    MsgId.OUTSIDE_DOUBLE_TAP,
                    MsgId.EXTRA_HIGH_AMBIENT,
                    MsgId.SET_VOICE_WAKE_UP,
                    MsgId.PASS_THROUGH,
                    MsgId.AMBIENT_VOLUME,
                    MsgId.NOISE_CONTROLS,
                    MsgId.NOISE_REDUCTION_LEVEL,
                    MsgId.SET_NOISE_REDUCTION,
                    MsgId.EQUALIZER,
                    MsgId.TAP_TEST_MODE,
                    MsgId.SET_SPEAK_SEAMLESSLY,
                    MsgId.SET_DETECT_CONVERSATIONS,
                    MsgId.SET_DETECT_CONVERSATIONS_DURATION ->
                        AckParameter.SimpleAckParameter(u8(rawParameters, 0))
                    MsgId.SET_CALL_PATH_CONTROL, MsgId.SET_SEAMLESS_CONNECTION ->
                        AckParameter.InvertedAckParameter(if (u8(rawParameters, 0) == 0) 1 else 0)
                    MsgId.SET_TOUCH_AND_HOLD_NOISE_CONTROLS -> {
                        var pos = 0
                        val spec = DeviceSpecHelper.findByModel(model)
                        val dualSide = spec?.supports(Features.NoiseControlModeDualSide) == true
                        val leftCanc = if (dualSide) readBool(rawParameters, pos++) else false
                        val leftAmbient = if (dualSide) readBool(rawParameters, pos++) else false
                        val leftOff = if (dualSide) readBool(rawParameters, pos++) else false
                        val anc = readBool(rawParameters, pos++)
                        val ambient = readBool(rawParameters, pos++)
                        val off = readBool(rawParameters, pos++)
                        AckParameter.TouchAndHoldNoiseControlsAckParameter(
                            leftActiveNoiseCanceling = leftCanc,
                            leftAmbientSound = leftAmbient,
                            leftOff = leftOff,
                            activeNoiseCanceling = anc,
                            ambientSound = ambient,
                            off = off,
                        )
                    }
                    MsgId.CUSTOMIZE_AMBIENT_SOUND -> {
                        var pos = 0
                        AckParameter.CustomizeSoundAckParameter(
                            customizeSoundOn = readBool(rawParameters, pos++),
                            leftLevel = u8(rawParameters, pos++),
                            rightLevel = u8(rawParameters, pos++),
                            tone = u8(rawParameters, pos++),
                            conversationBoost = readBool(rawParameters, pos++),
                            noiseReductionLevel = u8(rawParameters, pos++),
                        )
                    }
                    MsgId.LOCK_TOUCHPAD -> {
                        var pos = 0
                        val locked = readBool(rawParameters, pos++)
                        val advanced = rawParameters.size >= pos + 6
                        AckParameter.LockTouchpadAckParameter(
                            touchpadLock = locked,
                            tapOn = if (advanced) readBool(rawParameters, pos + 0) else false,
                            doubleTapOn = if (advanced) readBool(rawParameters, pos + 1) else false,
                            tripleTapOn = if (advanced) readBool(rawParameters, pos + 2) else false,
                            touchAndHoldOn = if (advanced) readBool(rawParameters, pos + 3) else false,
                            forCallDoubleTap = if (advanced) readBool(rawParameters, pos + 4) else false,
                            forCallTouchAndHold = if (advanced) readBool(rawParameters, pos + 5) else false,
                            supportsAdvancedTouchLock = advanced,
                        )
                    }
                    MsgId.SET_TOUCHPAD_OPTION ->
                        AckParameter.SetTouchpadOptionAckParameter(u8(rawParameters, 0), u8(rawParameters, 1))
                    MsgId.MUTE_EARBUD ->
                        AckParameter.MuteEarbudAckParameter(readBool(rawParameters, 0), readBool(rawParameters, 1))
                    else -> null
                }
            }
            return AcknowledgementDecoder(msg.model, id, rawParameters, parameters)
        }
    }
}