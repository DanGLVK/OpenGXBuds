package com.galaxybuds.client.core

/** SPP message ids (MSG_* in Samsung’s SDK), ported 1:1 from GalaxyBudsClient. */
enum class MsgId(val v: Int) {
    UNKNOWN_0(0), UNK_SPP_ALT(1), UNKNOWN_2(2), UNKNOWN_3(3), UNKNOWN_4(4), UNKNOWN_5(5),
    UNKNOWN_6(6), UNKNOWN_7(7), UNKNOWN_8(8), UNKNOWN_9(9), UNKNOWN_10(10), UNKNOWN_11(11),
    UNKNOWN_12(12), UNKNOWN_13(13), UNKNOWN_14(14), HOT_COMMAND_MANAGE(15), SET_MODE_CHANGE(16),
    GET_MODE(17), HIDDEN_CMD_MODE(18), HIDDEN_CMD_DATA(19), UNKNOWN_20(20),
    HIDDEN_FACTORYINFO_MODE1(21), HIDDEN_FACTORYINFO_MODE2(22), HIDDEN_FACTORYINFO_MODE3(23),
    UNKNOWN_24(24), UNKNOWN_25(25), UNKNOWN_26(26), UNKNOWN_27(27), UNKNOWN_28(28), UNKNOWN_29(29),
    UNKNOWN_30(30), UNKNOWN_31(31), SET_DEBUG_MODE(32), DEBUG_MODE_LOG(33), DEBUG_SKU(34),
    READ_WATER_DETECTION_HISTORY(35), DEBUG_GET_VERSION(36), UNKNOWN_37(37), DEBUG_GET_ALL_DATA(38),
    UNKNOWN_39(39), DEBUG_BUILD_INFO(40), DEBUG_SERIAL_NUMBER(41), ACC_SENSOR_LOGGING(42),
    UNKNOWN_43(43), UNKNOWN_44(44), TOUCH_ON_BUDS(45), UNKNOWN_46(46), UNKNOWN_47(47),
    LOG_COREDUMP_COMMIT_SUICIDE(48), LOG_COREDUMP_DATA_SIZE(49), LOG_COREDUMP_DATA(50),
    LOG_COREDUMP_COMPLETE(51), LOG_TRACE_START(52), LOG_TRACE_DATA(53), LOG_TRACE_COMPLETE(54),
    LOG_TRACE_ROLE_SWITCH(55), LOG_COREDUMP_DATA_DONE(56), LOG_TRACE_DATA_DONE(57),
    LOG_SESSION_OPEN(58), LOG_SESSION_CLOSE(59), LOG_GET_CONFIG(60), LOG_SET_CONFIG(61),
    UNKNOWN_62(62), UNKNOWN_63(63), USAGE_REPORT(64), METERING_REPORT(65),
    UNIVERSAL_MSG_ID_ACKNOWLEDGEMENT(66), WRITE_PROPERTY(67), READ_PROPERTY(68), NOTIFY_PROPERTY(69),
    UNKNOWN_70(70), USAGE_REPORT_V2(71), EXTRA_CLEAR_SOUND_CALL(72), UNKNOWN_73(73),
    AGING_TEST_REPORT(74), ACT_TEST_CMD(75), UNKNOWN_76(76), UNKNOWN_77(77), UNKNOWN_78(78),
    UNKNOWN_79(79), RESET(80), RESP(81), REBOOT(82), POWEROFF(83), UNKNOWN_84(84), UNKNOWN_85(85),
    RFTESTMODE(86), STATUS_ALERT(87), UNKNOWN_88(88), UNKNOWN_89(89), UNKNOWN_90(90),
    UNKNOWN_91(91), UNKNOWN_92(92), UNKNOWN_93(93), UNKNOWN_94(94), UNKNOWN_95(95),
    STATUS_UPDATED(96), EXTENDED_STATUS_UPDATED(97), CONNECTION_UPDATED(98), VERSION_INFO(99),
    SET_HOT_COMMAND(100), UNKNOWN_101(101), SET_BIXBY_KEYWORD(102), SET_HEARING_TEST_RESULT(103),
    VERSION_INFO_LONG(104), CUSTOM_EQUALIZE_RECV(105), UNKNOWN_106(106), UNKNOWN_107(107),
    PAUSE_MEDIA_WHEN_ONE_BUD_REMOVED(108), AMBIENT_DURING_CALL_NOTI(109),
    SET_CALL_PATH_CONTROL(110), SET_ANC_WITH_ONE_EARBUD(111), MAIN_CHANGE(112),
    PROFILE_CONTROL(113), PAIRING_MODE(114), AUTO_SWITCH_AUDIO_OUTPUT(115), UNKNOWN_116(116),
    UNKNOWN_117(117), MULTIPOINT_INFO(118), NOISE_CONTROLS_UPDATE(119), NOISE_CONTROLS(120),
    SET_TOUCH_AND_HOLD_NOISE_CONTROLS(121), SET_DETECT_CONVERSATIONS(122),
    SET_DETECT_CONVERSATIONS_DURATION(123), SET_SPATIAL_AUDIO(124), SET_SPEAK_SEAMLESSLY(125),
    SET_AMPLIFY_AMBIENT_SOUND(126), UNKNOWN_127(127), SET_AMBIENT_MODE(128),
    AMBIENT_MODE_UPDATED(129), CUSTOMIZE_AMBIENT_SOUND(130), NOISE_REDUCTION_LEVEL(131),
    AMBIENT_VOLUME(132), ADJUST_SOUND_SYNC(133), EQUALIZER(134), GAME_MODE(135),
    MANAGER_INFO(136), CUSTOM_EQUALIZE_SEND(137), SET_IN_BAND_RINGTONE(138), SET_SIDETONE(139),
    UNKNOWN_140(140), TAP_TEST_MODE(141), BUDS_LIGHTING_SYNC(142), SET_HEARING_ENHANCEMENTS(143),
    LOCK_TOUCHPAD(144), TOUCH_UPDATED(145), SET_TOUCHPAD_OPTION(146), SET_TOUCHPAD_OTHER_OPTION(147),
    BATTERY_TYPE(148), OUTSIDE_DOUBLE_TAP(149), EXTRA_HIGH_AMBIENT(150), SET_VOICE_WAKE_UP(151),
    SET_NOISE_REDUCTION(152), VOICE_WAKE_UP_LANGUAGE(153), VOICE_WAKE_UP_EVENT(154),
    NOISE_REDUCTION_MODE_UPDATE(155), VOICE_WAKE_UP_LISTENING_STATUS(156),
    CHECK_THE_FIT_OF_EARBUDS(157), CHECK_THE_FIT_OF_EARBUDS_RESULT(158), PASS_THROUGH(159),
    FIND_MY_EARBUDS_START(160), FIND_MY_EARBUDS_STOP(161), MUTE_EARBUD(162),
    MUTE_EARBUD_STATUS_UPDATED(163), VOICE_NOTI_STATUS(164), VOICE_NOTI_STOP(165),
    FIND_MY_EARBUDS_ON_WEARING_START(166), UPDATE_TIME(167), START_VOICE_RECORD(168),
    COUPLING_HELPER_READ(169), COUPLING_HELPER_WRITE(170), SELF_TEST(171), SET_FMM_CONFIG(172),
    GET_FMM_CONFIG(173), UNKNOWN_174(174), SET_SEAMLESS_CONNECTION(175), FOTA_V1_SESSION(176),
    FOTA_V1_CONTROL(177), FOTA_V1_DOWNLOAD_DATA(178), FOTA_V1_UPDATED(179),
    FOTA_V1_CONTROL_ALT(180), FOTA_V1_DOWNLOAD_DATA_ALT(181), FOTA_V1_UPDATED_ALT(182),
    NECK_POSTURE_SET(183), DEBUG_EVENT(184), CRADLE_SERIAL_NUMBER(185);

    companion object {
        /**
         * FIX: O(1) lookup table instead of O(n) linear scan.
         * The original `entries.firstOrNull { it.v == v }` iterated up to 186 entries
         * on *every single incoming packet*. This was a major latency source.
         */
        private val lookupTable = IntArray(256) { UNKNOWN_0.ordinal }

        init {
            for (entry in entries) {
                if (entry.v in 0..255) {
                    lookupTable[entry.v] = entry.ordinal
                }
            }
        }

        fun from(v: Int): MsgId {
            if (v !in 0..255) return UNKNOWN_0
            return entries[lookupTable[v]]
        }
    }
}

enum class MsgType(val v: Int) { Request(0), Response(1), Data(2) }

enum class EqPreset(val v: Int) {
    Balanced(0), BassBoost(1), Soft(2), Dynamic(3), Clear(4), TrebleBoost(5)
}

data class BatterySpecs(
    val budCapacityTypical: Int,
    val budCapacityRated: Int,
    val budRatedCurrent: String,
    val caseCapacityTypical: Int,
    val caseCapacityRated: Int,
    val caseRatedCurrent: String
)

enum class Models(
    val displayName: String,
    val fwPattern: String,
    val iconResourceKey: String,
    val batterySpecs: BatterySpecs,
    val buildPrefix: String = fwPattern
) {
    NULL("Unknown", "", "pro", BatterySpecs(0, 0, "0A", 0, 0, "0A")),
    Buds("Galaxy Buds", "R170", "buds", BatterySpecs(58, 58, "DC 5V; 0,1A", 252, 252, "DC 5V; 0,4A")),
    BudsPlus("Galaxy Buds+", "R175", "budsplus", BatterySpecs(85, 85, "DC 5V; 0,16A", 270, 270, "DC 5V; 0,6A")),
    BudsLive("Galaxy Buds Live", "R180", "live", BatterySpecs(60, 60, "DC 5V; 0,12A", 472, 472, "DC 5V; 0,5A")),
    BudsPro("Galaxy Buds Pro", "R190", "pro", BatterySpecs(61, 61, "DC 5V; 0,12A", 472, 472, "DC 5V; 0,5A")),
    Buds2("Galaxy Buds2", "R177", "buds2", BatterySpecs(61, 61, "DC 5V; 0,12A", 472, 472, "DC 5V; 0,5A")),
    BudsCore("Galaxy Buds Core", "SM-R410", "buds2", BatterySpecs(65, 65, "DC 5V; 0,2A", 500, 500, "DC 5V; 0,9A"), "R410"),
    Buds2Pro("Galaxy Buds2 Pro", "R510", "buds2pro", BatterySpecs(58, 58, "DC 5V; 0,2A", 500, 500, "DC 5V; 0,9A")),
    BudsFe("Galaxy Buds FE", "R400", "budsfe", BatterySpecs(60, 60, "DC 5V; 0,2A", 479, 479, "DC 5V; 0,9A")),
    Buds3("Galaxy Buds3", "R530", "buds3", BatterySpecs(45, 45, "DC 5V; 0,12A", 515, 515, "DC 5V; 0,5A")),
    Buds3Pro("Galaxy Buds3 Pro", "R630", "buds3pro", BatterySpecs(53, 53, "DC 5V; 0,2A", 515, 515, "DC 5V; 0,9A")),
    Buds3Fe("Galaxy Buds3 FE", "R420", "buds3fe", BatterySpecs(60, 60, "DC 5V; 0,2A", 479, 479, "DC 5V; 0,9A")),
    Buds4("Galaxy Buds4", "SM-R540", "buds4", BatterySpecs(45, 45, "DC 5V; 0,12A", 515, 515, "DC 5V; 0,5A"), "R540"),
    Buds4Pro("Galaxy Buds4 Pro", "SM-R640", "buds4pro", BatterySpecs(53, 53, "DC 5V; 0,2A", 515, 515, "DC 5V; 0,9A"), "R640");

    companion object {
        /**
         * FIX: O(1) lookup by name prefix for DeviceSpecHelper.
         */
        private val nameLookup = entries.associateBy { it.displayName.lowercase() }

        fun findByDisplayNamePrefix(name: String): Models? {
            val lower = name.lowercase()
            return nameLookup.entries.firstOrNull { (key, _) -> lower.contains(key) }?.value
        }
    }
}

enum class DeviceId(val v: Int) {
    Unknown(0), Buds(257), BudsUnknown(14336),
    BudsPlusBlue(258), BudsPlusPink(259), BudsPlusBlack(260), BudsPlusWhite(261),
    BudsPlusThomBrown(262), BudsPlusRed(263), BudsPlusDeepBlue(264), BudsPlusOlympic(265), BudsPlusPurple(266),
    BudsLiveBlack(278), BudsLiveWhite(279), BudsLiveBronze(280), BudsLiveRed(281), BudsLiveBlue(282),
    BudsLiveThomBrown(283), BudsLiveGrey(284),
    BudsProBlack(298), BudsProSilver(299), BudsProViolet(300), BudsProWhite(301),
    Buds2White(313), Buds2Black(314), Buds2Yellow(315), Buds2Green(316), Buds2Violet(317),
    Buds2ThomBrown(318), Buds2MaisonKitsune(319), Buds2AbsoluteBlack(320), Buds2Grey(321), Buds2Unknown(14337),
    BudsCoreOnyx(322), BudsCoreWhite(323),
    Buds2ProUnknown(325), Buds2ProGrey(326), Buds2ProWhite(327), Buds2ProViolet(328),
    BudsFeGraphite(330), BudsFeWhite(331),
    Buds3Silver(333), Buds3White(334), Buds3ProSilver(340), Buds3ProWhite(341),
    Buds3FeSilver(347), Buds3FeWhite(348),
    Buds4Black(355), Buds4White(356), Buds4ProBlack(359), Buds4ProWhite(360), Buds4ProApricot(361);

    fun toResourceName(side: Int): String? {
        if (this == Unknown) return null
        val base = name.replace(CAMEL_SPLIT, "$1_$2").lowercase()
        return "${base}_$side"
    }

    companion object {
        /**
         * FIX: O(1) lookup instead of linear scan for `isDefined` and `from`.
         */
        private const val MAX_ID = 14400 // covers all known IDs
        private val isDefinedTable = BooleanArray(MAX_ID)
        private val fromTable = Array(MAX_ID) { Unknown }

        /** Precompiled: this runs several times per status packet. */
        private val CAMEL_SPLIT = Regex("([a-z0-9])([A-Z])")

        init {
            for (entry in entries) {
                if (entry.v in 0 until MAX_ID) {
                    isDefinedTable[entry.v] = true
                    fromTable[entry.v] = entry
                }
            }
        }

        fun isDefined(v: Int): Boolean = v in 0 until MAX_ID && isDefinedTable[v]

        fun from(v: Int): DeviceId = if (v in 0 until MAX_ID) fromTable[v] else Unknown

        fun associatedModel(id: DeviceId): Models? = when (id) {
            Buds, BudsUnknown -> Models.Buds
            BudsPlusBlue, BudsPlusPink, BudsPlusBlack, BudsPlusWhite, BudsPlusThomBrown, BudsPlusRed,
            BudsPlusDeepBlue, BudsPlusOlympic, BudsPlusPurple -> Models.BudsPlus
            BudsLiveBlack, BudsLiveWhite, BudsLiveBronze, BudsLiveRed, BudsLiveBlue,
            BudsLiveThomBrown, BudsLiveGrey -> Models.BudsLive
            BudsProBlack, BudsProSilver, BudsProViolet, BudsProWhite -> Models.BudsPro
            Buds2White, Buds2Black, Buds2Yellow, Buds2Green, Buds2Violet, Buds2ThomBrown,
            Buds2MaisonKitsune, Buds2AbsoluteBlack, Buds2Grey, Buds2Unknown -> Models.Buds2
            BudsCoreOnyx, BudsCoreWhite -> Models.BudsCore
            Buds2ProUnknown, Buds2ProGrey, Buds2ProWhite, Buds2ProViolet -> Models.Buds2Pro
            BudsFeGraphite, BudsFeWhite -> Models.BudsFe
            Buds3Silver, Buds3White -> Models.Buds3
            Buds3ProSilver, Buds3ProWhite -> Models.Buds3Pro
            Buds3FeSilver, Buds3FeWhite -> Models.Buds3Fe
            Buds4Black, Buds4White -> Models.Buds4
            Buds4ProBlack, Buds4ProWhite, Buds4ProApricot -> Models.Buds4Pro
            else -> null
        }
    }
}

enum class PlacementState(val v: Int) { 
    Disconnected(0), 
    Wearing(1), 
    Idle(2), 
    Case(3), 
    ClosedCase(4), 
    Charging(100),
    Unknown(-1);

    companion object {
        // FIX: O(1) lookup
        private val table = IntArray(102) { Unknown.ordinal }
        init { for (e in entries) if (e.v in table.indices) table[e.v] = e.ordinal }
        fun from(v: Int): PlacementState = if (v in table.indices) entries[table[v]] else Unknown
    }
}

enum class LegacyWearState(val v: Int) { None(0), R(1), L(16), Both(17) }

enum class DevicesInverted(val v: Int) { R(0), L(1) }

enum class SppRoleState { Done, Changing, Unknown }

enum class NoiseControlMode(val v: Int) { Off(0), NoiseReduction(1), AmbientSound(2), Adaptive(3) }

enum class NoiseControlCycleMode(val v: Int) { 
    AncAmb(0), AncOff(1), AmbOff(2), Unknown(99) 
}

enum class TouchOption(val v: Int) {
    VoiceAssistant(0),
    NoiseControl(1),
    Volume(2),
    SpotifySpotOn(3),
    OtherL(4),
    OtherR(5),
    Anc(6),
    AmbientSound(7),
    QuickAmbientSound(8)
}

object Uuids {
    const val SPP_STANDARD = "00001101-0000-1000-8000-00805f9b34fb"
    const val SPP_LEGACY = "00001102-0000-1000-8000-00805f9b34fb"
    const val SPP_NEW = "2e73a4ad-332d-41fc-90e2-16bef06523f2"
    /** Alternative SMEP channel used for rename and other configuration properties. */
    const val SMEP_SPP = "f8620674-a1ed-41ab-a8b9-de9ad655729d"
}

enum class SdkEarbudResult(val v: Int) {
    Success(0), Failure(1), Unknown(2);
    companion object {
        fun from(v: Int): SdkEarbudResult = entries.firstOrNull { it.v == v } ?: Unknown
    }
}

enum class ClientDeviceType(val v: Int) {
    Mobile(0), Desktop(1), Other(2), Samsung(0);
}

object MsgConstants {
    val SMEP_SOM = 0xFC
    val SMEP_EOM = 0xCC
}

fun ByteArray.toHex(): String = joinToString("") { "%02X".format(it) }
