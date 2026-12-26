package com.galaxybuds.client.device

import com.galaxybuds.client.core.Models
import com.galaxybuds.client.core.Uuids

object BudsDeviceSpec : DeviceSpec {
    override var cachedExtendedStatusRevision: Int? = null
    override val rules = mapOf(
        Features.SeamlessConnection to FeatureRule(3),
        Features.AmbientVoiceFocus to null,
        Features.AmbientSound to null,
        Features.LegacyAmbientSoundVolumeLevels to null,
        Features.BuildInfo to null,
        Features.Temperature to null,
        Features.BatteryType to null,
        Features.Voltage to null,
        Features.Current to null,
        Features.PairingMode to null,
        Features.AmbientSoundVolume to null,
        Features.SppLegacyMessageHeader to null,
        Features.UsageReport to null,
    )
    override val device = Models.Buds
    override val deviceBaseName = "Galaxy Buds ("
    override val touchMap = BudsTouchMap
    override val serviceUuid = Uuids.SPP_LEGACY
    override val trayShortcuts = listOf(TrayItem.ToggleAmbient, TrayItem.ToggleEqualizer, TrayItem.LockTouchpad)
    override val iconResourceKey = "buds_fe_graphite"
    override val maximumAmbientVolume = 4
    override val startOfMessage = 254
    override val endOfMessage = 238
}

object BudsPlusDeviceSpec : DeviceSpec {
    override var cachedExtendedStatusRevision: Int? = null
    override val rules = mapOf(
        Features.AmbientSound to null,
        Features.AmbientSidetone to FeatureRule(8),
        Features.AmbientExtraLoud to FeatureRule(9),
        Features.SeamlessConnection to FeatureRule(11),
        Features.FirmwareUpdates to FeatureRule(8),
        Features.GamingMode to null,
        Features.DoubleTapVolume to null,
        Features.CaseBattery to null,
        Features.FragmentedMessages to null,
        Features.BuildInfo to null,
        Features.Voltage to null,
        Features.CallPathControl to FeatureRule(13),
        Features.PairingMode to null,
        Features.AmbientSoundVolume to null,
        Features.DeviceColor to null,
        Features.Temperature to null,
        Features.SmartThingsFind to FeatureRule(12),
        Features.UsageReport to null,
        Features.HiddenAtMode to null,
    )
    override val device = Models.BudsPlus
    override val deviceBaseName = "Galaxy Buds+ ("
    override val touchMap = BudsPlusTouchMap
    override val serviceUuid = Uuids.SPP_STANDARD
    override val trayShortcuts = listOf(TrayItem.ToggleAmbient, TrayItem.ToggleEqualizer, TrayItem.LockTouchpad)
    override val iconResourceKey = "buds_fe_graphite"
    override val maximumAmbientVolume = 2
    override val startOfMessage = 253
    override val endOfMessage = 221
}

object BudsLiveDeviceSpec : DeviceSpec {
    override var cachedExtendedStatusRevision: Int? = null
    override val rules = mapOf(
        Features.SeamlessConnection to FeatureRule(3),
        Features.AmbientPassthrough to FeatureRule(5),
        Features.Anc to null,
        Features.GamingMode to null,
        Features.CaseBattery to null,
        Features.FragmentedMessages to null,
        Features.StereoPan to FeatureRule(7),
        Features.SpatialSensor to FeatureRule(9),
        Features.BixbyWakeup to FeatureRule(1),
        Features.FirmwareUpdates to null,
        Features.BuildInfo to null,
        Features.Voltage to null,
        Features.DebugSku to null,
        Features.CallPathControl to FeatureRule(8),
        Features.PairingMode to null,
        Features.AmbientSoundVolume to null,
        Features.DeviceColor to null,
        Features.Temperature to null,
        Features.SmartThingsFind to FeatureRule(4),
        Features.UsageReport to null,
        Features.HiddenAtMode to null,
    )
    override val device = Models.BudsLive
    override val deviceBaseName = "Buds Live"
    override val touchMap = BudsLiveTouchMap
    override val serviceUuid = Uuids.SPP_STANDARD
    override val trayShortcuts = listOf(TrayItem.ToggleAnc, TrayItem.ToggleEqualizer, TrayItem.LockTouchpad)
    override val iconResourceKey = "Bean"
    override val maximumAmbientVolume = 0
    override val startOfMessage = 253
    override val endOfMessage = 221
}

object BudsProDeviceSpec : DeviceSpec {
    override var cachedExtendedStatusRevision: Int? = null
    override val rules = mapOf(
        Features.SeamlessConnection to null,
        Features.StereoPan to FeatureRule(5),
        Features.DoubleTapVolume to FeatureRule(7),
        Features.FirmwareUpdates to null,
        Features.DetectConversations to null,
        Features.NoiseControl to null,
        Features.GamingMode to null,
        Features.CaseBattery to null,
        Features.FragmentedMessages to null,
        Features.SpatialSensor to null,
        Features.Voltage to null,
        Features.BixbyWakeup to null,
        Features.AmbientSound to null,
        Features.Anc to null,
        Features.AncNoiseReductionLevels to null,
        Features.BuildInfo to null,
        Features.AmbientSidetone to FeatureRule(8),
        Features.AmbientCustomize to FeatureRule(8),
        Features.AmbientCustomizeLegacy to FeatureRule(8),
        Features.DebugSku to null,
        Features.CallPathControl to FeatureRule(10),
        Features.NoiseControlModeDualSide to FeatureRule(8),
        Features.PairingMode to null,
        Features.AmbientSoundVolume to null,
        Features.NoiseControlsWithOneEarbud to FeatureRule(8),
        Features.DeviceColor to null,
        Features.Temperature to null,
        Features.SmartThingsFind to null,
        Features.UsageReport to null,
        Features.HiddenAtMode to null,
    )
    override val device = Models.BudsPro
    override val deviceBaseName = "Buds Pro"
    override val touchMap = StandardTouchMap
    override val serviceUuid = Uuids.SPP_STANDARD
    override val trayShortcuts = listOf(TrayItem.ToggleNoiseControl, TrayItem.ToggleEqualizer, TrayItem.LockTouchpad)
    override val iconResourceKey = "buds_fe_graphite"
    override val maximumAmbientVolume = 3
    override val startOfMessage = 253
    override val endOfMessage = 221
}

object Buds2DeviceSpec : DeviceSpec {
    override var cachedExtendedStatusRevision: Int? = null
    override val rules = mapOf(
        Features.SeamlessConnection to null,
        Features.StereoPan to null,
        Features.FirmwareUpdates to null,
        Features.NoiseControl to null,
        Features.AmbientSound to null,
        Features.Anc to null,
        Features.GamingMode to null,
        Features.CaseBattery to null,
        Features.FragmentedMessages to null,
        Features.BixbyWakeup to null,
        Features.GearFitTest to null,
        Features.DoubleTapVolume to FeatureRule(5),
        Features.AdvancedTouchLock to FeatureRule(4),
        Features.AdvancedTouchLockForCalls to FeatureRule(7),
        Features.NoiseControlsWithOneEarbud to FeatureRule(3),
        Features.AmbientCustomize to FeatureRule(5),
        Features.AmbientSidetone to FeatureRule(6),
        Features.FmgRingWhileWearing to FeatureRule(9),
        Features.DebugSku to null,
        Features.CallPathControl to FeatureRule(7),
        Features.ChargingState to FeatureRule(10),
        Features.NoiseControlModeDualSide to FeatureRule(5),
        Features.PairingMode to null,
        Features.AmbientSoundVolume to null,
        Features.DeviceColor to null,
        Features.Temperature to null,
        Features.Rename to null,
        Features.SpatialSensor to FeatureRule(10),
        Features.SmartThingsFind to null,
        Features.UsageReport to null,
    )
    override val device = Models.Buds2
    override val deviceBaseName = "Buds2"
    override val touchMap = StandardTouchMap
    override val serviceUuid = Uuids.SPP_NEW
    override val trayShortcuts = listOf(TrayItem.ToggleNoiseControl, TrayItem.ToggleEqualizer, TrayItem.LockTouchpad)
    override val iconResourceKey = "buds_fe_graphite"
    override val maximumAmbientVolume = 2
    override val startOfMessage = 253
    override val endOfMessage = 221
}

object Buds2ProDeviceSpec : DeviceSpec {
    override var cachedExtendedStatusRevision: Int? = null
    override val rules = mapOf(
        Features.SeamlessConnection to null,
        Features.StereoPan to null,
        Features.DoubleTapVolume to null,
        Features.FirmwareUpdates to null,
        Features.DetectConversations to null,
        Features.NoiseControl to null,
        Features.NoiseControlModeDualSide to null,
        Features.GamingMode to null,
        Features.CaseBattery to null,
        Features.FragmentedMessages to null,
        Features.SpatialSensor to null,
        Features.BixbyWakeup to null,
        Features.GearFitTest to null,
        Features.ExtraClearCallSound to FeatureRule(13),
        Features.AmbientExtraLoud to FeatureRule(13),
        Features.AmbientSound to null,
        Features.Anc to null,
        Features.AmbientSidetone to FeatureRule(1),
        Features.AmbientCustomize to null,
        Features.NoiseControlsWithOneEarbud to null,
        Features.DebugSku to null,
        Features.AdvancedTouchLock to null,
        Features.AdvancedTouchLockForCalls to FeatureRule(1),
        Features.FmgRingWhileWearing to FeatureRule(4),
        Features.CallPathControl to FeatureRule(1),
        Features.AutoAdjustSound to FeatureRule(3),
        Features.HeadTracking to FeatureRule(8),
        Features.CradleSerialNumber to null,
        Features.DeviceColor to null,
        Features.Temperature to null,
        Features.Rename to null,
        Features.SmartThingsFind to null,
        Features.UsageReport to null,
    )
    override val device = Models.Buds2Pro
    override val deviceBaseName = "Buds2 Pro"
    override val touchMap = StandardTouchMap
    override val serviceUuid = Uuids.SPP_NEW
    override val trayShortcuts = listOf(TrayItem.ToggleNoiseControl, TrayItem.ToggleEqualizer, TrayItem.LockTouchpad)
    override val iconResourceKey = "buds_fe_graphite"
    override val maximumAmbientVolume = 2
    override val startOfMessage = 253
    override val endOfMessage = 221
}

object BudsFeDeviceSpec : DeviceSpec {
    override var cachedExtendedStatusRevision: Int? = null
    override val rules = mapOf(
        Features.SeamlessConnection to null,
        Features.StereoPan to null,
        Features.DoubleTapVolume to null,
        Features.FirmwareUpdates to null,
        Features.NoiseControl to null,
        Features.GamingMode to null,
        Features.CaseBattery to null,
        Features.GearFitTest to null,
        Features.FragmentedMessages to null,
        Features.BixbyWakeup to null,
        Features.AmbientSound to null,
        Features.Anc to null,
        Features.AncNoiseReductionLevels to null,
        Features.AmbientSidetone to null,
        Features.AmbientCustomize to null,
        Features.NoiseControlsWithOneEarbud to null,
        Features.DebugSku to null,
        Features.AdvancedTouchLock to null,
        Features.AdvancedTouchLockForCalls to null,
        Features.CallPathControl to null,
        Features.FmgRingWhileWearing to null,
        Features.ChargingState to null,
        Features.NoiseControlModeDualSide to null,
        Features.DeviceColor to null,
        Features.Temperature to null,
        Features.Rename to null,
        Features.SmartThingsFind to null,
        Features.UsageReport to null,
    )
    override val device = Models.BudsFe
    override val deviceBaseName = "Buds FE"
    override val touchMap = StandardTouchMap
    override val serviceUuid = Uuids.SPP_NEW
    override val trayShortcuts = listOf(TrayItem.ToggleNoiseControl, TrayItem.ToggleEqualizer, TrayItem.LockTouchpad)
    override val iconResourceKey = "buds_fe_graphite"
    override val maximumAmbientVolume = 2
    override val startOfMessage = 253
    override val endOfMessage = 221
}

object BudsCoreDeviceSpec : DeviceSpec {
    override var cachedExtendedStatusRevision: Int? = null
    override val rules = mapOf(
        Features.SeamlessConnection to null,
        Features.StereoPan to null,
        Features.DoubleTapVolume to null,
        Features.FirmwareUpdates to null,
        Features.NoiseControl to null,
        Features.GamingMode to null,
        Features.CaseBattery to null,
        Features.GearFitTest to null,
        Features.FragmentedMessages to null,
        Features.BixbyWakeup to null,
        Features.AmbientSound to null,
        Features.Anc to null,
        Features.AncNoiseReductionLevels to null,
        Features.AmbientSidetone to null,
        // Although the official Core manager's feature list mentions
        // CUSTOMIZED_AMBIENT_SOUND and shares the 0x82 encoder, none of its
        // reachable UI exposes ambient customization (the extra-high/ambient
        // screen is gated off and layout_customize_sound does not exist).
        // Real Buds Core ignores 0x82 with both four- and six-byte payloads,
        // so hide the UI.
        Features.NoiseControlsWithOneEarbud to null,
        Features.DebugSku to null,
        Features.AdvancedTouchLock to null,
        Features.AdvancedTouchLockForCalls to null,
        Features.CallPathControl to null,
        Features.FmgRingWhileWearing to null,
        Features.ChargingState to null,
        Features.NoiseControlModeDualSide to null,
        Features.DeviceColor to null,
        // Firmware does not expose usable thermistor values on this model.
        Features.Rename to null,
        Features.SmartThingsFind to null,
        Features.UsageReport to null,
    )
    override val device = Models.BudsCore
    override val deviceBaseName = "Buds Core"
    override val touchMap = StandardTouchMap
    override val serviceUuid = Uuids.SPP_NEW
    override val trayShortcuts = listOf(TrayItem.ToggleNoiseControl, TrayItem.ToggleEqualizer, TrayItem.LockTouchpad)
    override val iconResourceKey = "buds_core_onyx"
    override val maximumAmbientVolume = 2
    override val startOfMessage = 253
    override val endOfMessage = 221
}

object Buds3DeviceSpec : DeviceSpec {
    override var cachedExtendedStatusRevision: Int? = null
    override val rules = mapOf(
        Features.SeamlessConnection to null,
        Features.StereoPan to null,
        Features.FirmwareUpdates to null,
        Features.NoiseControl to null,
        Features.AmbientSound to null,
        Features.Anc to null,
        Features.GamingMode to null,
        Features.CaseBattery to null,
        Features.FragmentedMessages to null,
        Features.BixbyWakeup to null,
        Features.GearFitTest to null,
        Features.DoubleTapVolume to null,
        Features.AdvancedTouchLock to null,
        Features.AdvancedTouchLockForCalls to null,
        Features.NoiseControlsWithOneEarbud to null,
        Features.AmbientCustomize to null,
        Features.AmbientSidetone to null,
        Features.FmgRingWhileWearing to null,
        Features.DebugSku to null,
        Features.CallPathControl to null,
        Features.ChargingState to null,
        Features.NoiseControlModeDualSide to null,
        Features.PairingMode to null,
        Features.AmbientSoundVolume to null,
        Features.DeviceColor to null,
        Features.Temperature to null,
        Features.Rename to null,
        Features.SpatialSensor to null,
        Features.SmartThingsFind to null,
        Features.UsageReport to null,
        Features.HotCommandLanguageUpdate to FeatureRule(2),
    )
    override val device = Models.Buds3
    override val deviceBaseName = "Buds3"
    override val touchMap = StandardTouchMap
    override val serviceUuid = Uuids.SPP_NEW
    override val trayShortcuts = listOf(TrayItem.ToggleNoiseControl, TrayItem.ToggleEqualizer, TrayItem.LockTouchpad)
    override val iconResourceKey = "buds_fe_graphite"
    override val maximumAmbientVolume = 2
    override val startOfMessage = 253
    override val endOfMessage = 221
}

object Buds3FeDeviceSpec : DeviceSpec {
    override var cachedExtendedStatusRevision: Int? = null
    override val rules = mapOf(
        Features.SeamlessConnection to null,
        Features.StereoPan to null,
        Features.DoubleTapVolume to null,
        Features.FirmwareUpdates to null,
        Features.NoiseControl to null,
        Features.GamingMode to null,
        Features.CaseBattery to null,
        Features.GearFitTest to null,
        Features.FragmentedMessages to null,
        Features.BixbyWakeup to null,
        Features.AmbientSound to null,
        Features.Anc to null,
        Features.AncNoiseReductionLevels to null,
        Features.AmbientSidetone to null,
        Features.AmbientCustomize to null,
        Features.NoiseControlsWithOneEarbud to null,
        Features.DebugSku to null,
        Features.AdvancedTouchLock to null,
        Features.AdvancedTouchLockForCalls to null,
        Features.CallPathControl to null,
        Features.FmgRingWhileWearing to null,
        Features.ChargingState to null,
        Features.NoiseControlModeDualSide to null,
        Features.DeviceColor to null,
        Features.Temperature to null,
        Features.Rename to null,
        Features.SmartThingsFind to null,
        Features.UsageReport to null,
    )
    override val device = Models.Buds3Fe
    override val deviceBaseName = "Buds3 FE"
    override val touchMap = StandardTouchMap
    override val serviceUuid = Uuids.SPP_NEW
    override val trayShortcuts = listOf(TrayItem.ToggleNoiseControl, TrayItem.ToggleEqualizer, TrayItem.LockTouchpad)
    override val iconResourceKey = "buds_fe_graphite"
    override val maximumAmbientVolume = 2
    override val startOfMessage = 253
    override val endOfMessage = 221
}

object Buds3ProDeviceSpec : DeviceSpec {
    override var cachedExtendedStatusRevision: Int? = null
    override val rules = mapOf(
        Features.SeamlessConnection to null,
        Features.StereoPan to null,
        Features.DoubleTapVolume to null,
        Features.FirmwareUpdates to null,
        Features.DetectConversations to null,
        Features.NoiseControl to null,
        Features.NoiseControlModeDualSide to null,
        Features.GamingMode to null,
        Features.CaseBattery to null,
        Features.FragmentedMessages to null,
        Features.SpatialSensor to null,
        Features.BixbyWakeup to null,
        Features.GearFitTest to null,
        Features.ExtraClearCallSound to null,
        Features.AmbientExtraLoud to null,
        Features.AmbientSound to null,
        Features.Anc to null,
        Features.AmbientSidetone to null,
        Features.AmbientCustomize to null,
        Features.NoiseControlsWithOneEarbud to null,
        Features.DebugSku to null,
        Features.AdvancedTouchLock to null,
        Features.AdvancedTouchLockForCalls to null,
        Features.FmgRingWhileWearing to null,
        Features.CallPathControl to null,
        Features.ChargingState to null,
        Features.AutoAdjustSound to null,
        Features.HeadTracking to null,
        Features.CradleSerialNumber to null,
        Features.DeviceColor to null,
        Features.Temperature to null,
        Features.Rename to null,
        Features.SmartThingsFind to null,
        Features.UsageReport to null,
        Features.HotCommandLanguageUpdate to FeatureRule(2),
    )
    override val device = Models.Buds3Pro
    override val deviceBaseName = "Buds3 Pro"
    override val touchMap = StandardTouchMap
    override val serviceUuid = Uuids.SPP_NEW
    override val trayShortcuts = listOf(TrayItem.ToggleNoiseControl, TrayItem.ToggleEqualizer, TrayItem.LockTouchpad)
    override val iconResourceKey = "buds_fe_graphite"
    override val maximumAmbientVolume = 2
    override val startOfMessage = 253
    override val endOfMessage = 221
}

object Buds4DeviceSpec : DeviceSpec {
    override var cachedExtendedStatusRevision: Int? = null
    override val rules = mapOf(
        Features.SeamlessConnection to null,
        Features.StereoPan to null,
        Features.FirmwareUpdates to null,
        Features.NoiseControl to null,
        Features.AmbientSound to null,
        Features.Anc to null,
        Features.GamingMode to null,
        Features.CaseBattery to null,
        Features.FragmentedMessages to null,
        Features.BixbyWakeup to null,
        Features.GearFitTest to null,
        Features.DoubleTapVolume to null,
        Features.AdvancedTouchLock to null,
        Features.AdvancedTouchLockForCalls to null,
        Features.NoiseControlsWithOneEarbud to null,
        Features.AmbientCustomize to null,
        Features.AmbientSidetone to null,
        Features.FmgRingWhileWearing to null,
        Features.DebugSku to null,
        Features.CallPathControl to null,
        Features.ChargingState to null,
        Features.NoiseControlModeDualSide to null,
        Features.PairingMode to null,
        Features.AmbientSoundVolume to null,
        Features.DeviceColor to null,
        Features.Temperature to null,
        Features.Rename to null,
        Features.SpatialSensor to null,
        Features.SmartThingsFind to null,
        Features.UsageReport to null,
        Features.HotCommandLanguageUpdate to FeatureRule(2),
    )
    override val device = Models.Buds4
    override val deviceBaseName = "Buds4"
    override val touchMap = StandardTouchMap
    override val serviceUuid = Uuids.SPP_NEW
    override val trayShortcuts = listOf(TrayItem.ToggleNoiseControl, TrayItem.ToggleEqualizer, TrayItem.LockTouchpad)
    override val iconResourceKey = "buds_fe_graphite"
    override val maximumAmbientVolume = 2
    override val startOfMessage = 253
    override val endOfMessage = 221
}

object Buds4ProDeviceSpec : DeviceSpec {
    override var cachedExtendedStatusRevision: Int? = null
    override val rules = mapOf(
        Features.SeamlessConnection to null,
        Features.StereoPan to null,
        Features.DoubleTapVolume to null,
        Features.FirmwareUpdates to null,
        Features.DetectConversations to null,
        Features.NoiseControl to null,
        Features.NoiseControlModeDualSide to null,
        Features.GamingMode to null,
        Features.CaseBattery to null,
        Features.FragmentedMessages to null,
        Features.SpatialSensor to null,
        Features.BixbyWakeup to null,
        Features.GearFitTest to null,
        Features.ExtraClearCallSound to null,
        Features.AmbientExtraLoud to null,
        Features.AmbientSound to null,
        Features.Anc to null,
        Features.AmbientSidetone to null,
        Features.AmbientCustomize to null,
        Features.AmbientVoiceBoost to null,
        Features.NoiseControlsWithOneEarbud to null,
        Features.DebugSku to null,
        Features.AdvancedTouchLock to null,
        Features.AdvancedTouchLockForCalls to null,
        Features.FmgRingWhileWearing to null,
        Features.CallPathControl to null,
        Features.ChargingState to null,
        Features.AutoAdjustSound to null,
        Features.HeadTracking to null,
        Features.CradleSerialNumber to null,
        Features.DeviceColor to null,
        Features.Temperature to null,
        Features.Rename to null,
        Features.SmartThingsFind to null,
        Features.UsageReport to null,
        Features.HotCommandLanguageUpdate to FeatureRule(2),
    )
    override val device = Models.Buds4Pro
    override val deviceBaseName = "Buds4 Pro"
    override val touchMap = StandardTouchMap
    override val serviceUuid = Uuids.SPP_NEW
    override val trayShortcuts = listOf(TrayItem.ToggleNoiseControl, TrayItem.ToggleEqualizer, TrayItem.LockTouchpad)
    override val iconResourceKey = "buds_fe_graphite"
    override val maximumAmbientVolume = 2
    override val startOfMessage = 253
    override val endOfMessage = 221
}


object StubDeviceSpec : DeviceSpec {
    override var cachedExtendedStatusRevision: Int? = null
    override val rules = emptyMap<Features, FeatureRule?>()
    override val device = Models.NULL
    override val deviceBaseName = ""
    override val touchMap = StubTouchMap
    override val serviceUuid = Uuids.SPP_STANDARD
    override val trayShortcuts = emptyList<TrayItem>()
    override val iconResourceKey = ""
    override val maximumAmbientVolume = 0
    override val startOfMessage = 0xFD
    override val endOfMessage = 0xDD
}
