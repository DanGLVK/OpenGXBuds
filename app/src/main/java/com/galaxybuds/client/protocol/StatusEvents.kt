package com.galaxybuds.client.protocol

import com.galaxybuds.client.core.DeviceId
import com.galaxybuds.client.core.DevicesInverted
import com.galaxybuds.client.core.LegacyWearState
import com.galaxybuds.client.core.MsgId
import com.galaxybuds.client.core.Models
import com.galaxybuds.client.core.NoiseControlMode
import com.galaxybuds.client.core.PlacementState
import com.galaxybuds.client.core.SppMessage
import com.galaxybuds.client.core.TouchOption
import com.galaxybuds.client.core.valueOfBinaryDigit
import com.galaxybuds.client.core.valueOfLeft
import com.galaxybuds.client.core.valueOfRight
import com.galaxybuds.client.device.DeviceSpec
import com.galaxybuds.client.device.DeviceSpecHelper
import com.galaxybuds.client.device.Features

/**
 * STATUS_UPDATED (0x60).
 *
 * FIX: The file-level `u8` returned 0 for out-of-bounds, but ExtendedStatusUpdateEvent's
 * local `u8` returned 255. The StatusUpdateEvent.parse used the file-level `u8` (returns 0),
 * so `u8(p, 29)` would return 0 even when offset 29 doesn't exist — making charging
 * bits appear as 0 (no charging) instead of "unknown". The fix is to inline a local u8
 * that returns 255 for OOB, consistent with ExtendedStatusUpdateEvent.
 *
 * FIX: Charging state was parsed twice — once at offset 29 (unconditionally) and
 * once at offset 7 (conditionally). The second parse at offset 7 overwrote the first,
 * meaning the offset 29 data was dead code for devices supporting ChargingState.
 */
class StatusUpdateEvent(
    override val targetModel: Models,
    val earType: Int,
    val batteryL: Int,
    val batteryR: Int,
    val isCoupled: Boolean,
    val mainConnection: DevicesInverted,
    val wearState: LegacyWearState,
    val revision: Int = 0,
    val placementL: PlacementState = PlacementState.Idle,
    val placementR: PlacementState = PlacementState.Idle,
    val batteryCase: Int = 255,
    val isLeftCharging: Boolean = false,
    val isRightCharging: Boolean = false,
    val isCaseCharging: Boolean = false,
    val noiseControlMode: NoiseControlMode? = null,
) : DeviceEvent {
    override val sourceId: MsgId = MsgId.STATUS_UPDATED

    companion object {
        fun parse(msg: SppMessage): StatusUpdateEvent {
            val model = msg.model
            val p = msg.payload
            val spec = DeviceSpecHelper.findByModel(model)
                ?: throw IllegalStateException("No spec for $model")

            // FIX: use 255 sentinel for OOB (consistent with ExtendedStatusUpdate)
            fun u8(i: Int): Int = if (i < p.size) p[i].toInt() and 0xFF else 255

            var earType = 0
            var batteryL = 0
            var batteryR = 0
            var isCoupled = false
            var mainConnection = DevicesInverted.R
            var wearState = LegacyWearState.None
            var revision = 0
            var placementL = PlacementState.Idle
            var placementR = PlacementState.Idle
            var batteryCase = 255
            var isLeftCharging = false
            var isRightCharging = false
            var isCaseCharging = false
            var ncMode: NoiseControlMode? = null

            if (model == Models.Buds) {
                earType = u8(0)
                batteryL = u8(1)
                batteryR = u8(2)
                isCoupled = u8(3) != 0
                mainConnection = if (u8(4) == 1) DevicesInverted.L else DevicesInverted.R
                wearState = LegacyWearState.entries.firstOrNull { it.v == u8(5) } ?: LegacyWearState.None

                val ambVal = u8(7)
                if (ambVal != 255) {
                    ncMode = if (ambVal != 0) NoiseControlMode.AmbientSound else NoiseControlMode.Off
                }

                when (wearState) {
                    LegacyWearState.Both -> { placementL = PlacementState.Wearing; placementR = PlacementState.Wearing }
                    LegacyWearState.L -> { placementL = PlacementState.Wearing; placementR = PlacementState.Idle }
                    LegacyWearState.R -> { placementL = PlacementState.Idle; placementR = PlacementState.Wearing }
                    else -> { placementL = PlacementState.Idle; placementR = PlacementState.Idle }
                }
            } else {
                revision = u8(0)
                batteryL = u8(1)
                batteryR = u8(2)
                isCoupled = u8(3) != 0
                mainConnection = if (u8(4) == 1) DevicesInverted.L else DevicesInverted.R

                placementL = PlacementState.from((u8(5) and 0xF0) ushr 4)
                placementR = PlacementState.from(u8(5) and 0x0F)

                batteryCase = u8(6)

                // ncMode is NOT reliable in 0x60 for modern models (it often points to equalizerMode)
                // We leave it as null so the ViewModel preserves the last known state from 0x61/0x77.
                ncMode = null

                wearState = when {
                    placementL == PlacementState.Wearing && placementR == PlacementState.Wearing -> LegacyWearState.Both
                    placementL == PlacementState.Wearing -> LegacyWearState.L
                    placementR == PlacementState.Wearing -> LegacyWearState.R
                    else -> LegacyWearState.None
                }

                // FIX: only parse charging from the authoritative source.
                // Original parsed from offset 29 unconditionally AND from offset 7 conditionally,
                // with the conditional one overwriting the unconditional one. Now we use
                // only the correct source per spec.
                if (spec.supports(Features.ChargingState, revision)) {
                    if (p.size > 7) {
                        val chargingStatus = u8(7).toByte()
                        isLeftCharging = valueOfBinaryDigit(chargingStatus, 4) != 0
                        isRightCharging = valueOfBinaryDigit(chargingStatus, 2) != 0
                        isCaseCharging = valueOfBinaryDigit(chargingStatus, 0) != 0
                    }
                } else if (p.size > 29) {
                    // Fallback for devices without ChargingState feature
                    isLeftCharging = (u8(29) and 0x10) != 0
                    isRightCharging = (u8(29) and 0x04) != 0
                    isCaseCharging = (u8(29) and 0x01) != 0
                }
            }

            if (spec.supports(Features.ChargingState, revision)) {
                if (isLeftCharging) placementL = PlacementState.Charging
                if (isRightCharging) placementR = PlacementState.Charging
            }

            return StatusUpdateEvent(
                targetModel = model,
                earType = earType,
                batteryL = batteryL,
                batteryR = batteryR,
                isCoupled = isCoupled,
                mainConnection = mainConnection,
                wearState = wearState,
                revision = revision,
                placementL = placementL,
                placementR = placementR,
                batteryCase = batteryCase,
                isLeftCharging = isLeftCharging,
                isRightCharging = isRightCharging,
                isCaseCharging = isCaseCharging,
                noiseControlMode = ncMode
            )
        }
    }
}

/**
 * EXTENDED_STATUS_UPDATED (0x61) — the big status packet.
 *
 * Optimization: the local `u8` returns 255 for OOB (no branching for most fields),
 * and the `spec` lookup is done once at the top.
 *
 * FIX: Update the spec's cachedExtendedStatusRevision so [DeviceSpec.supports]
 * works correctly for feature-gated calls elsewhere in the app.
 */
class ExtendedStatusUpdateEvent(
    override val targetModel: Models,
    val revision: Int,
    val earType: Int,
    val batteryL: Int,
    val batteryR: Int,
    val isCoupled: Boolean,
    val mainConnection: DevicesInverted,
    val wearState: LegacyWearState,
    val placementL: PlacementState,
    val placementR: PlacementState,
    val batteryCase: Int,
    val equalizerMode: Int,
    val touchpadLock: Boolean,
    val touchpadOptionL: TouchOption?,
    val touchpadOptionR: TouchOption?,
    val seamlessConnectionEnabled: Boolean,
    val ambientSoundEnabled: Boolean,
    val ambientSoundVolume: Int,
    val ambientSoundMode: Int,
    val equalizerEnabled: Boolean,
    val outsideDoubleTap: Boolean,
    val deviceColorL: Int,
    val deviceColorR: Int,
    val adjustSoundSync: Boolean,
    val sideToneEnabled: Boolean,
    val extraHighAmbientEnabled: Boolean,
    val relieveAmbient: Boolean,
    val voiceWakeUp: Boolean,
    val voiceWakeUpLang: Int,
    val fmmRevision: Int,
    val noiseCancelling: Boolean,
    val noiseControlMode: NoiseControlMode,
    val noiseControlTouchOff: Boolean,
    val noiseControlTouchAnc: Boolean,
    val noiseControlTouchAmbient: Boolean,
    val noiseControlTouchAdaptive: Boolean,
    val noiseControlTouchLeftOff: Boolean,
    val noiseControlTouchLeftAnc: Boolean,
    val noiseControlTouchLeftAmbient: Boolean,
    val noiseControlTouchLeftAdaptive: Boolean,
    val speakSeamlessly: Boolean,
    val noiseReductionLevel: Int,
    val autoSwitchAudioOutput: Boolean,
    val detectConversations: Boolean,
    val detectConversationsDuration: Int,
    val spatialAudio: Boolean,
    val hearingEnhancements: Int,
    val singleTapOn: Boolean,
    val doubleTapOn: Boolean,
    val tripleTapOn: Boolean,
    val touchHoldOn: Boolean,
    val doubleTapForCallOn: Boolean,
    val touchHoldOnForCallOn: Boolean,
    val swipeOn: Boolean,
    val touchType: Int,
    val noiseControlsWithOneEarbud: Boolean,
    val ambientCustomVolumeOn: Boolean,
    val ambientCustomVolumeLeft: Int,
    val ambientCustomVolumeRight: Int,
    val ambientCustomSoundTone: Int,
    val callPathControl: Boolean,
    val isLeftCharging: Boolean,
    val isRightCharging: Boolean,
    val isCaseCharging: Boolean,
    val hearingTestValue: Int,
    val bixbyKeyword: Int,
    val neckStretchCalibration: Boolean,
    val customizeNoiseReductionLevel: Int,
    val customizeConversationBoost: Boolean,
    val extraClearCallSound: Boolean,
    val spatialAudioHeadTracking: Boolean,
    val autoAdjustSound: Boolean,
    val autoPauseResume: Boolean,
    val hotCommandEnabled: Boolean,
    val hotCommandLanguage: Int,
    val hotCommandVersion: String?,
    val peqMod: Int,
    val adaptiveVolumeEnabled: Boolean,
    val adaptSoundEnabled: Boolean,
    val lightingControl: Int,
    val doublePinchAndHoldAdvanced: Int,
    val sirenDetect: Boolean,
) : DeviceEvent {
    override val sourceId: MsgId = MsgId.EXTENDED_STATUS_UPDATED

    val deviceColor: Int
        get() = if (isCoupled) {
            if (deviceColorR != 0) deviceColorR else deviceColorL
        } else {
            if (mainConnection == DevicesInverted.R) deviceColorR else deviceColorL
        }

    companion object {
        fun parse(msg: SppMessage): ExtendedStatusUpdateEvent {
            val model = msg.model
            val p = msg.payload
            val spec = DeviceSpecHelper.findByModel(model)
                ?: throw IllegalStateException("No spec for $model")

            fun u8(i: Int): Int = if (i < p.size) p[i].toInt() and 0xFF else 255
            fun bit(b: Byte, i: Int): Int = valueOfBinaryDigit(b, i)

            val revision = u8(0)

            // FIX: Cache revision in spec so DeviceSpec.supports() works
            // without always passing the revision explicitly.
            if (spec.cachedExtendedStatusRevision != revision) {
                spec.cachedExtendedStatusRevision = revision
            }

            val earType = u8(1)
            val batteryL = u8(2)
            val batteryR = u8(3)
            val isCoupled = u8(4) != 0
            val mainConnection = if (u8(5) == 1) DevicesInverted.L else DevicesInverted.R

            var wearState = LegacyWearState.None
            var placementL = PlacementState.Idle
            var placementR = PlacementState.Idle
            var batteryCase = 255
            var equalizerMode = 0
            var touchpadLock = false
            var touchpadOptionL: TouchOption? = null
            var touchpadOptionR: TouchOption? = null
            var seamless = false
            var ambientEnabled = false
            var ambientVolume = 0
            var ambientMode = 0
            var equalizerEnabled = false
            var outsideDoubleTap = false
            var colorL = 0
            var colorR = 0
            var adjustSync = false
            var sideTone = false
            var extraLoud = false
            var relieveAmbient = false
            var voiceWakeUp = false
            var voiceWakeUpLang = 0
            var fmmRevision = 0
            var noiseCancelling = false
            var ncMode = NoiseControlMode.Off
            var touchOff = false
            var touchAnc = false
            var touchAmbient = false
            var touchAdaptive = false
            var touchLeftOff = false
            var touchLeftAnc = false
            var touchLeftAmbient = false
            var touchLeftAdaptive = false
            var speakSeamlessly = false
            var noiseReductionLevel = 0
            var autoSwitch = false
            var detectConv = false
            var detectConvDur = 0
            var spatial = false
            var hearing = 0
            var singleTap = false
            var doubleTap = false
            var tripleTap = false
            var touchHold = false
            var doubleCall = false
            var holdCall = false
            var swipe = false
            var touchType = 0
            var oneEarbud = false
            var custOn = false
            var custVolL = 0
            var custVolR = 0
            var custTone = 0
            var callPath = false
            var chargingL = false
            var chargingR = false
            var chargingCase = false
            var hearingTest = 0
            var bixby = 0
            var neckCalib = false
            var custNrl = 0
            var convBoost = false
            var clearCall = false
            var headTracking = false
            var autoAdjust = false
            var autoPause = false
            var hotEnabled = false
            var hotLang = 0
            var hotVer: String? = null
            var peq = 0
            var adaptiveVol = false
            var adaptSound = false
            var lighting = 0
            var doublePinch = 0
            var siren = false

            if (model == Models.Buds) {
                wearState = LegacyWearState.entries.firstOrNull { it.v == u8(6) } ?: LegacyWearState.None
                ambientEnabled = u8(7) != 0
                ncMode = if (ambientEnabled) NoiseControlMode.AmbientSound else NoiseControlMode.Off
                ambientMode = u8(8)
                ambientVolume = u8(9)
                val eqState = EqualizerModeCodec.decodeLegacyBuds(u8(11), u8(10) != 0)
                equalizerEnabled = eqState.enabled
                equalizerMode = eqState.mode

                if (msg.size > 13) {
                    touchpadLock = u8(12) != 0
                    touchpadOptionL = spec.touchMap.fromByte(((u8(13) and 0xF0) shr 4).toByte())
                    touchpadOptionR = spec.touchMap.fromByte((u8(13) and 0x0F).toByte())
                    if (revision >= 3) seamless = u8(14) == 0
                } else {
                    touchpadLock = ((u8(12) and 0xF0) shr 4) != 0
                    touchpadOptionL = spec.touchMap.fromByte((u8(12) and 0x0F).toByte())
                    touchpadOptionR = spec.touchMap.fromByte((u8(12) and 0x0F).toByte())
                    if (revision >= 3) seamless = u8(13) == 0
                }

                when (wearState) {
                    LegacyWearState.Both -> { placementL = PlacementState.Wearing; placementR = PlacementState.Wearing }
                    LegacyWearState.L -> { placementL = PlacementState.Wearing; placementR = PlacementState.Idle }
                    LegacyWearState.R -> { placementL = PlacementState.Idle; placementR = PlacementState.Wearing }
                    else -> { placementL = PlacementState.Idle; placementR = PlacementState.Idle }
                }
            } else {
                // >= Buds+
                placementL = PlacementState.from((u8(6) and 0xF0) shr 4)
                placementR = PlacementState.from(u8(6) and 0x0F)

                if (placementL == PlacementState.Wearing && placementR == PlacementState.Wearing)
                    wearState = LegacyWearState.Both
                else if (placementL == PlacementState.Wearing)
                    wearState = LegacyWearState.L
                else if (placementR == PlacementState.Wearing)
                    wearState = LegacyWearState.R
                else
                    wearState = LegacyWearState.None

                batteryCase = u8(7)

                if (model == Models.BudsPlus) {
                    ambientEnabled = u8(8) != 0
                    ncMode = if (ambientEnabled) NoiseControlMode.AmbientSound else NoiseControlMode.Off
                    ambientVolume = u8(9)
                    adjustSync = u8(10) == 1
                    val eqState = EqualizerModeCodec.decodeModern(u8(11))
                    equalizerEnabled = eqState.enabled
                    equalizerMode = eqState.mode
                    touchpadLock = u8(12) != 0
                    touchpadOptionL = spec.touchMap.fromByte(((u8(13) and 0xF0) shr 4).toByte())
                    touchpadOptionR = spec.touchMap.fromByte((u8(13) and 0x0F).toByte())
                    outsideDoubleTap = u8(14) == 1

                    val cL = toSigned16(u8(15) or (u8(16) shl 8))
                    colorL = if (DeviceId.isDefined(cL)) cL else 0
                    val cR = toSigned16(u8(17) or (u8(18) shl 8))
                    colorR = if (DeviceId.isDefined(cR)) cR else 0

                    if (revision >= 8) sideTone = u8(19) == 1
                    if (revision >= 9) extraLoud = u8(20) == 1
                    if (revision >= 11) seamless = u8(21) == 0
                    if (revision >= 12) fmmRevision = u8(22)
                    if (revision >= 13) callPath = u8(23) == 0
                } else {
                    // >= Buds Live
                    adjustSync = u8(8) == 1
                    val eqState = EqualizerModeCodec.decodeModern(u8(9))
                    equalizerEnabled = eqState.enabled
                    equalizerMode = eqState.mode
                    touchpadLock = u8(10) != 0

                    if (!spec.supports(Features.AdvancedTouchLock, revision)) {
                        touchpadLock = u8(10) == 1
                    } else {
                        touchHold = (u8(10) and (1 shl 0)) != 0
                        tripleTap = (u8(10) and (1 shl 1)) != 0
                        doubleTap = (u8(10) and (1 shl 2)) != 0
                        singleTap = (u8(10) and (1 shl 3)) != 0
                        touchpadLock = (u8(10) and (1 shl 7)) == 0

                        if (spec.supports(Features.AdvancedTouchLockForCalls, revision)) {
                            holdCall = (u8(10) and (1 shl 5)) != 0
                            doubleCall = (u8(10) and (1 shl 4)) != 0
                        }

                        if (spec.supports(Features.AdvancedTouchLockSwipe, revision)) {
                            swipe = (u8(10) and (1 shl 6)) != 0
                        }
                    }

                    touchpadOptionL = spec.touchMap.fromByte(((u8(11) and 0xF0) shr 4).toByte())
                    touchpadOptionR = spec.touchMap.fromByte((u8(11) and 0x0F).toByte())

                    if (model == Models.BudsLive) {
                        noiseCancelling = u8(12) == 1
                        ncMode = if (noiseCancelling) NoiseControlMode.NoiseReduction else NoiseControlMode.Off
                    } else {
                        ncMode = NoiseControlMode.entries.firstOrNull { it.v == u8(12) } ?: NoiseControlMode.Off
                    }

                    voiceWakeUp = u8(13) == 1

                    val cL = toSigned16(u8(14) or (u8(15) shl 8))
                    colorL = if (DeviceId.isDefined(cL)) cL else 0
                    val cR = toSigned16(u8(16) or (u8(17) shl 8))
                    colorR = if (DeviceId.isDefined(cR)) cR else 0

                    voiceWakeUpLang = u8(18)

                    if (spec.supports(Features.SeamlessConnection, revision)) seamless = u8(19) == 0
                    if (spec.supports(Features.SmartThingsFind, revision)) fmmRevision = u8(20)

                    if (model == Models.BudsLive) {
                        if (revision >= 5) relieveAmbient = u8(21) == 1
                        if (revision >= 7) hearing = u8(22)
                        if (revision >= 8) callPath = u8(23) == 0
                        if (revision >= 9) spatial = u8(24) == 1
                    } else {
                        // >= Buds Pro
                        val touchByte = u8(21).toByte()
                        if (spec.supports(Features.NoiseControlAdaptive, revision)) {
                            touchAmbient = bit(touchByte, 0) != 0
                            touchAdaptive = bit(touchByte, 1) != 0
                            touchOff = bit(touchByte, 2) != 0
                            touchAnc = bit(touchByte, 3) != 0
                            touchLeftAmbient = bit(touchByte, 4) != 0
                            touchLeftAdaptive = bit(touchByte, 5) != 0
                            touchLeftOff = bit(touchByte, 6) != 0
                            touchLeftAnc = bit(touchByte, 7) != 0
                        } else {
                            touchOff = bit(touchByte, 0) != 0
                            touchAmbient = bit(touchByte, 1) != 0
                            touchAnc = bit(touchByte, 2) != 0

                            if (spec.supports(Features.NoiseControlModeDualSide, revision)) {
                                touchLeftOff = bit(touchByte, 4) != 0
                                touchLeftAmbient = bit(touchByte, 5) != 0
                                touchLeftAnc = bit(touchByte, 6) != 0
                            }
                        }

                        if (model == Models.BudsPro && revision < 3) {
                            extraLoud = u8(22) == 1
                        } else {
                            speakSeamlessly = u8(22) == 1
                        }

                        ambientVolume = u8(23)
                        noiseReductionLevel = u8(24)

                        if (model == Models.BudsPro) {
                            autoSwitch = u8(25) == 1
                            detectConv = u8(26) == 1
                            detectConvDur = u8(27)
                            if (detectConvDur > 2) detectConvDur = 1

                            if (revision > 1) spatial = u8(28) == 1
                            if (revision >= 5) hearing = u8(29)
                            if (revision >= 6) extraLoud = u8(30) == 1
                            if (revision >= 7) outsideDoubleTap = u8(31) == 1
                            if (revision >= 8) {
                                oneEarbud = u8(32) == 1
                                custOn = u8(33) == 1
                                custVolL = valueOfLeft(u8(34).toByte())
                                custVolR = valueOfRight(u8(34).toByte())
                                custTone = u8(35)
                            }
                            if (revision >= 9) sideTone = u8(36) == 1
                            if (revision >= 10) callPath = u8(37) == 0
                        } else if (model == Models.Buds2) {
                            hearing = u8(25)
                            extraLoud = u8(26) == 1

                            if (revision >= 2) touchType = u8(27)
                            if (revision >= 3) oneEarbud = u8(28) == 1

                            if (revision >= 5) {
                                custOn = u8(29) == 1
                                custVolL = valueOfLeft(u8(30).toByte())
                                custVolR = valueOfRight(u8(30).toByte())
                                custTone = u8(31)
                                outsideDoubleTap = u8(32) == 1
                            }

                            if (revision >= 6) sideTone = u8(33) == 1
                            if (revision >= 7) callPath = u8(34) == 0
                            if (revision >= 8) spatial = u8(35) == 1

                            if (revision >= 10 && p.size > 36) {
                                val chargingStatus = u8(36).toByte()
                                chargingL = valueOfBinaryDigit(chargingStatus, 4) != 0
                                chargingR = valueOfBinaryDigit(chargingStatus, 2) != 0
                                chargingCase = valueOfBinaryDigit(chargingStatus, 0) != 0
                            }
                        } else if (model == Models.Buds2Pro) {
                            hearing = u8(25)
                            detectConv = u8(26) == 1
                            detectConvDur = u8(27)
                            if (detectConvDur > 2) detectConvDur = 1

                            oneEarbud = u8(28) == 1
                            custOn = u8(29) == 1
                            custVolL = valueOfLeft(u8(30).toByte())
                            custVolR = valueOfRight(u8(30).toByte())
                            custTone = u8(31)
                            outsideDoubleTap = u8(32) == 1
                            sideTone = u8(33) == 1

                            val base = 34

                            if (revision >= 1) {
                                callPath = base < p.size && u8(base) == 0
                                spatial = base + 1 < p.size && u8(base + 1) != 0
                                convBoost = base + 2 < p.size && u8(base + 2) != 0
                                custNrl = u8(base + 3)
                                neckCalib = base + 4 < p.size && u8(base + 4) != 0
                                bixby = u8(base + 5)
                                hearingTest = u8(base + 6)
                            }

                            autoAdjust = if (revision >= 3) {
                                base + 7 < p.size && u8(base + 7) != 0
                            } else {
                                hearingTest !in 0..1
                            }

                            if (revision >= 8 && base + 8 < p.size) headTracking = u8(base + 8) != 0

                            if (revision >= 11 && base + 9 < p.size) {
                                val chargingStatus = u8(base + 9).toByte()
                                chargingL = bit(chargingStatus, 4) != 0
                                chargingR = bit(chargingStatus, 2) != 0
                                chargingCase = bit(chargingStatus, 0) != 0
                            }

                            if (revision >= 13) {
                                if (base + 10 < p.size) clearCall = u8(base + 10) != 0
                                if (base + 11 < p.size) extraLoud = u8(base + 11) != 0
                            }
                        } else {
                            // >= Buds FE
                            hearing = u8(25)
                            detectConv = u8(26) == 1
                            detectConvDur = u8(27)
                            if (detectConvDur > 2) detectConvDur = 1

                            oneEarbud = u8(28) == 1
                            custOn = u8(29) == 1
                            custVolL = valueOfLeft(u8(30).toByte())
                            custVolR = valueOfRight(u8(30).toByte())
                            custTone = u8(31)
                            outsideDoubleTap = u8(32) == 1
                            sideTone = u8(33) == 1

                            var idx = 34

                            callPath = idx < p.size && u8(idx) == 0; idx++
                            spatial = idx < p.size && u8(idx) != 0; idx++
                            convBoost = idx < p.size && u8(idx) != 0; idx++
                            custNrl = u8(idx); idx++
                            neckCalib = idx < p.size && u8(idx) != 0; idx++
                            bixby = u8(idx); idx++
                            hearingTest = u8(idx); idx++
                            autoAdjust = hearingTest !in 0..1

                            if (model in listOf(Models.BudsFe, Models.BudsCore, Models.Buds3Fe)) {
                                idx++ // Unused amplify ambient sound byte
                                if (idx < p.size) headTracking = u8(idx) != 0; idx++

                                if (idx < p.size) {
                                    val chargingStatus = u8(idx).toByte()
                                    chargingL = bit(chargingStatus, 4) != 0
                                    chargingR = bit(chargingStatus, 2) != 0
                                    chargingCase = bit(chargingStatus, 0) != 0
                                }
                            } else {
                                // >= Buds3
                                if (idx < p.size) headTracking = u8(idx) != 0; idx++

                                if (idx < p.size) {
                                    val chargingStatus = u8(idx).toByte()
                                    chargingL = bit(chargingStatus, 4) != 0
                                    chargingR = bit(chargingStatus, 2) != 0
                                    chargingCase = bit(chargingStatus, 0) != 0
                                }
                                idx++

                                if (idx < p.size) clearCall = u8(idx) != 0; idx++
                                if (idx < p.size) extraLoud = u8(idx) != 0; idx++
                                if (idx < p.size) autoPause = u8(idx) != 0; idx++

                                val bytesLeft = p.size - idx
                                if (bytesLeft >= 4) {
                                    hotEnabled = u8(idx) != 0; idx++
                                    hotLang = u8(idx); idx++
                                    peq = u8(idx); idx++
                                    adaptiveVol = u8(idx) != 0; idx++
                                }

                                if (model == Models.Buds3) {
                                    if (idx < p.size) adaptSound = u8(idx) != 0; idx++
                                    if (spec.supports(Features.HotCommandLanguageUpdate, revision)) {
                                        if (idx + 2 < p.size) {
                                            hotVer = "${u8(idx)}.${u8(idx + 1)}.${u8(idx + 2)}"
                                        }
                                    }
                                } else {
                                    // >= Buds3 Pro (Buds4/Buds4Pro not properly implemented)
                                    if (idx + 3 < p.size) {
                                        lighting = u8(idx); idx++
                                        doublePinch = u8(idx); idx++
                                        siren = u8(idx) != 0; idx++
                                        adaptSound = u8(idx) != 0; idx++
                                    }

                                    if (spec.supports(Features.HotCommandLanguageUpdate, revision)) {
                                        if (idx + 2 < p.size) {
                                            hotVer = "${u8(idx)}.${u8(idx + 1)}.${u8(idx + 2)}"
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (spec.supports(Features.ChargingState, revision)) {
                if (chargingL) placementL = PlacementState.Charging
                if (chargingR) placementR = PlacementState.Charging
            }

            return ExtendedStatusUpdateEvent(
                targetModel = model,
                revision = revision,
                earType = earType,
                batteryL = batteryL,
                batteryR = batteryR,
                isCoupled = isCoupled,
                mainConnection = mainConnection,
                wearState = wearState,
                placementL = placementL,
                placementR = placementR,
                batteryCase = batteryCase,
                equalizerMode = equalizerMode,
                touchpadLock = touchpadLock,
                touchpadOptionL = touchpadOptionL,
                touchpadOptionR = touchpadOptionR,
                seamlessConnectionEnabled = seamless,
                ambientSoundEnabled = ambientEnabled,
                ambientSoundVolume = ambientVolume,
                ambientSoundMode = ambientMode,
                equalizerEnabled = equalizerEnabled,
                outsideDoubleTap = outsideDoubleTap,
                deviceColorL = colorL,
                deviceColorR = colorR,
                adjustSoundSync = adjustSync,
                sideToneEnabled = sideTone,
                extraHighAmbientEnabled = extraLoud,
                relieveAmbient = relieveAmbient,
                voiceWakeUp = voiceWakeUp,
                voiceWakeUpLang = voiceWakeUpLang,
                fmmRevision = fmmRevision,
                noiseCancelling = noiseCancelling,
                noiseControlMode = ncMode,
                noiseControlTouchOff = touchOff,
                noiseControlTouchAnc = touchAnc,
                noiseControlTouchAmbient = touchAmbient,
                noiseControlTouchAdaptive = touchAdaptive,
                noiseControlTouchLeftOff = touchLeftOff,
                noiseControlTouchLeftAnc = touchLeftAnc,
                noiseControlTouchLeftAmbient = touchLeftAmbient,
                noiseControlTouchLeftAdaptive = touchLeftAdaptive,
                speakSeamlessly = speakSeamlessly,
                noiseReductionLevel = noiseReductionLevel,
                autoSwitchAudioOutput = autoSwitch,
                detectConversations = detectConv,
                detectConversationsDuration = detectConvDur,
                spatialAudio = spatial,
                hearingEnhancements = hearing,
                singleTapOn = singleTap,
                doubleTapOn = doubleTap,
                tripleTapOn = tripleTap,
                touchHoldOn = touchHold,
                doubleTapForCallOn = doubleCall,
                touchHoldOnForCallOn = holdCall,
                swipeOn = swipe,
                touchType = touchType,
                noiseControlsWithOneEarbud = oneEarbud,
                ambientCustomVolumeOn = custOn,
                ambientCustomVolumeLeft = custVolL,
                ambientCustomVolumeRight = custVolR,
                ambientCustomSoundTone = custTone,
                callPathControl = callPath,
                isLeftCharging = chargingL,
                isRightCharging = chargingR,
                isCaseCharging = chargingCase,
                hearingTestValue = hearingTest,
                bixbyKeyword = bixby,
                neckStretchCalibration = neckCalib,
                customizeNoiseReductionLevel = custNrl,
                customizeConversationBoost = convBoost,
                extraClearCallSound = clearCall,
                spatialAudioHeadTracking = headTracking,
                autoAdjustSound = autoAdjust,
                autoPauseResume = autoPause,
                hotCommandEnabled = hotEnabled,
                hotCommandLanguage = hotLang,
                hotCommandVersion = hotVer,
                peqMod = peq,
                adaptiveVolumeEnabled = adaptiveVol,
                adaptSoundEnabled = adaptSound,
                lightingControl = lighting,
                doublePinchAndHoldAdvanced = doublePinch,
                sirenDetect = siren,
            )
        }
    }
}

private fun toSigned16(v: Int): Int = v.toShort().toInt()
