package com.galaxybuds.client.protocol

/**
 * Converts between the app's UI equalizer modes and the wire/encoder numbering.
 *
 * UI modes match the six buttons in the equalizer grid:
 * 0 = Equilibrado (flat / EQ off), 1 = Bass boost, 2 = Soft, 3 = Dynamic,
 * 4 = Clear, 5 = Treble boost.
 *
 * Upstream GalaxyBudsClient numbering:
 * - Modern models (Buds+, Live, Pro, Buds2, Buds3/4, ...): wire 0 = EQ disabled,
 *   wire 1..5 = presets (0-based `SetEqualizerEncoder` preset + 1), wire 6/7 = custom EQ.
 * - Original Buds: payload is [enabled, preset]; preset bytes 0..4 are the regular
 *   presets, 5..9 the same presets under Dolby Atmos. `SetEqualizerEncoder` writes
 *   the 0-based preset + 5.
 *
 * The encoder always takes a 0-based preset for non-Buds and adds 5 for Buds, so
 * [encode] returns that 0-based value and both model families stay correct.
 */
object EqualizerModeCodec {
    const val OFF = 0
    const val FIRST_PRESET = 1
    const val LAST_PRESET = 5
    const val MODE_COUNT = 6

    /** Preset used when enabling EQ from the off state (matches upstream default). */
    const val DEFAULT_ON_MODE = 3 // Dynamic

    data class State(val enabled: Boolean, val mode: Int)
    data class EncoderArgs(val enabled: Boolean, val preset: Int)

    fun decodeLegacyBuds(wireMode: Int, enabled: Boolean): State {
        if (!enabled) return State(false, OFF)
        val normalized = wireMode.coerceIn(0, 9)
        val clientPreset = if (normalized > 4) normalized - 5 else normalized
        return State(true, clientPreset.coerceIn(0, 4) + 1)
    }

    fun decodeModern(wireMode: Int): State = when (wireMode) {
        0 -> State(false, OFF)
        in FIRST_PRESET..LAST_PRESET -> State(true, wireMode)
        // Custom EQ is not represented in this UI; treat it as flat/off.
        else -> State(false, OFF)
    }

    fun encode(uiMode: Int): EncoderArgs {
        val mode = uiMode.coerceIn(OFF, LAST_PRESET)
        return if (mode == OFF) EncoderArgs(false, 0) else EncoderArgs(true, mode - 1)
    }

    fun nextMode(currentMode: Int): Int = when (currentMode) {
        in FIRST_PRESET until LAST_PRESET -> currentMode + 1
        else -> FIRST_PRESET
    }

    fun coerceCachedMode(value: Int?): Int = value?.coerceIn(OFF, LAST_PRESET) ?: OFF
}
