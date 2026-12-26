package com.galaxybuds.client.device

import com.galaxybuds.client.core.Models
import com.galaxybuds.client.core.TouchOption

enum class Features {
    SeamlessConnection,
    AmbientExtraLoud,
    AmbientVoiceFocus,
    AmbientSidetone,
    AmbientPassthrough,
    AmbientSound,
    Anc,
    NoiseControl,
    NoiseControlModeDualSide,
    NoiseControlAdaptive,
    ExtraClearCallSound,
    BixbyWakeup,
    DetectConversations,
    GamingMode,
    DoubleTapVolume,
    CaseBattery,
    BatteryType,
    Voltage,
    Current,
    FragmentedMessages,
    StereoPan,
    FirmwareUpdates,
    SpatialSensor,
    AmbientCustomize,
    AmbientCustomizeLegacy,
    AmbientVoiceBoost,
    NoiseControlsWithOneEarbud,
    AncNoiseReductionLevels,
    AdvancedTouchLock,
    AdvancedTouchLockForCalls,
    AdvancedTouchLockSwipe,
    CallPathControl,
    ChargingState,
    FmgRingWhileWearing,
    LegacyAmbientSoundVolumeLevels,
    BuildInfo,
    GearFitTest,
    DebugSku,
    PairingMode,
    AmbientSoundVolume,
    AutoAdjustSound,
    HeadTracking,
    CradleSerialNumber,
    SppLegacyMessageHeader,
    DeviceColor,
    Temperature,
    Rename,
    SmartThingsFind,
    UsageReport,
    HotCommandLanguageUpdate,
    HiddenAtMode,
}

class FeatureRule(val minimumExtendedStatusRevision: Int, val minimumStatusRevision: Int? = null)

enum class TrayItem { ToggleAmbient, ToggleAnc, ToggleNoiseControl, ToggleEqualizer, LockTouchpad }

/**
 * Capabilities of a specific earbud model.
 *
 * FIX: [cachedExtendedStatusRevision] was a static mutable singleton on the
 * companion object, shared across ALL device specs. If you connected to Buds Pro
 * (rev 10) then switched to Buds2 (rev 5), the Buds2 spec would incorrectly think
 * the revision was 10, enabling features not yet supported.
 *
 * Now it is a per-instance property, set explicitly when the spec is used.
 */
interface DeviceSpec {
    val rules: Map<Features, FeatureRule?>
    val device: Models
    val deviceBaseName: String
    val touchMap: TouchMap
    val serviceUuid: String
    val trayShortcuts: List<TrayItem>
    val iconResourceKey: String
    val maximumAmbientVolume: Int
    val startOfMessage: Int
    val endOfMessage: Int

    /**
     * Per-spec cached revision — safe even with multiple device connections.
     * Set this when the first ExtendedStatusUpdate arrives.
     */
    var cachedExtendedStatusRevision: Int?

    fun supports(feature: Features, extendedStatusRevision: Int? = null): Boolean {
        if (!rules.containsKey(feature)) return false
        val rule = rules[feature] ?: return true
        val revision = extendedStatusRevision ?: cachedExtendedStatusRevision
        if (revision == null) return true
        return revision >= rule.minimumExtendedStatusRevision
    }

    fun maximumAmbientVolumeWithExtraLoud(extraLoudEnabled: Boolean): Int =
        if (extraLoudEnabled && supports(Features.AmbientExtraLoud)) 5 else maximumAmbientVolume

    /**
     * Maximum for the per-side custom ambient volume sliders. Mirrors
     * AmbientCustomizePageViewModel.MaximumLeftRightAmbientSoundVolume upstream:
     * 4 for legacy/voice-boost/extra-loud devices, 2 otherwise (including Buds Core).
     */
    fun maximumLeftRightAmbientVolume(extraLoudEnabled: Boolean = false): Int =
        if (supports(Features.AmbientCustomizeLegacy) ||
            supports(Features.AmbientVoiceBoost) ||
            (extraLoudEnabled && supports(Features.AmbientExtraLoud))
        ) 4 else 2

    val optionSummary: OptionSummary get() = OptionSummary()
}

data class OptionSummary(
    val ambientVolume: Int = 0,
    val ancLevels: Int = 1,
    val legacyTouchpad: Boolean = false,
)

/** Maps [TouchOption]s to the raw byte values used on the wire, per device family. */
interface TouchMap {
    val lookupTable: Map<TouchOption, Int>

    /**
     * Null when the device family has no byte for this option. Callers must
     * refuse to send instead of substituting a byte — silently substituting 0
     * reprogrammed e.g. the original Buds' gesture to "Voice assistant".
     */
    fun toByte(option: TouchOption): Int? = lookupTable[option]

    fun fromByte(b: Byte): TouchOption? =
        lookupTable.entries.firstOrNull { it.value == (b.toInt() and 0xFF) }?.key

    fun availableOptions(): List<TouchOption> = lookupTable.keys.toList()
}

object StandardTouchMap : TouchMap {
    override val lookupTable = mapOf(
        TouchOption.VoiceAssistant to 1,
        TouchOption.NoiseControl to 2,
        TouchOption.Volume to 3,
        TouchOption.SpotifySpotOn to 4,
        TouchOption.OtherL to 5,
        TouchOption.OtherR to 6,
    )
}

object BudsTouchMap : TouchMap {
    override val lookupTable = mapOf(
        TouchOption.VoiceAssistant to 0,
        TouchOption.QuickAmbientSound to 1,
        TouchOption.Volume to 2,
        TouchOption.AmbientSound to 3,
        TouchOption.SpotifySpotOn to 4,
        TouchOption.OtherL to 5,
        TouchOption.OtherR to 6,
    )
}

object BudsPlusTouchMap : TouchMap {
    override val lookupTable = mapOf(
        TouchOption.VoiceAssistant to 1,
        TouchOption.AmbientSound to 2,
        TouchOption.Volume to 3,
        TouchOption.SpotifySpotOn to 4,
        TouchOption.OtherL to 5,
        TouchOption.OtherR to 6,
    )
}

object BudsLiveTouchMap : TouchMap {
    override val lookupTable = mapOf(
        TouchOption.VoiceAssistant to 1,
        TouchOption.Anc to 2,
        TouchOption.Volume to 3,
        TouchOption.SpotifySpotOn to 4,
        TouchOption.OtherL to 5,
        TouchOption.OtherR to 6,
    )
}

object StubTouchMap : TouchMap {
    override val lookupTable: Map<TouchOption, Int> = emptyMap()
}
