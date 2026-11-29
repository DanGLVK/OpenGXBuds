package com.galaxybuds.client.protocol.decoders

import com.galaxybuds.client.core.MsgId
import com.galaxybuds.client.core.Models
import com.galaxybuds.client.core.SppMessage
import com.galaxybuds.client.core.rTrimBytes
import com.galaxybuds.client.protocol.DeviceEvent
import com.galaxybuds.client.protocol.copyOfRangeSafe

/** USAGE_REPORT (0x40). Ported 1:1 from UsageReportDecoder.cs. */
class UsageReportDecoder(
    override val targetModel: Models,
    val statistics: Map<String, Long>?,
) : DeviceEvent {
    override val sourceId: MsgId = MsgId.USAGE_REPORT

    companion object {
        private const val LengthKey = 5
        private const val LengthValue = 4
        private const val LengthItem = LengthKey + LengthValue

        val KeyLookup: Map<String, String> = mapOf(
            "PLAY" to "SingleTap/Play",
            "PAUS" to "SingleTap/Pause",
            "NEXT" to "DoubleTap/Next",
            "PREV" to "DoubleTap/Prev",
            "AMBD" to "AmbientSound/Duration",
            "AMBC" to "AmbientSound/Count",
            "A2DD" to "MusicFromPhone/Duration",
            "A2DC" to "MusicFromPhone/Count",
            "WEAD" to "Wearing/Duration",
            "WEAC" to "Wearing/Count",

            "LOWB" to "LowBattery",
            "LOWB0" to "LowBattery/0",
            "LOWB1" to "LowBattery/1",
            "LOWB2" to "LowBattery/2",
            "LOWB3" to "LowBattery/3",
            "DISC" to "Error/Discharging",
            "CHAR" to "Error/Charging",
            "EAST" to "AssertCPUException",

            "TAHL0" to "TapAndHold/Left0",
            "TAHL1" to "TapAndHold/Left1",
            "TAHL2" to "TapAndHold/Left2",
            "TAHL3" to "TapAndHold/Left3",
            "TAHL4" to "TapAndHold/Left4",
            "TAHL5" to "TapAndHold/Left5",
            "TAHL6" to "TapAndHold/Left6",
            "TAHL7" to "TapAndHold/Left7",
            "TAHL8" to "TapAndHold/Left8",
            "TAHR0" to "TapAndHold/Right0",
            "TAHR1" to "TapAndHold/Right1",
            "TAHR2" to "TapAndHold/Right2",
            "TAHR3" to "TapAndHold/Right3",
            "TAHR4" to "TapAndHold/Right4",
            "TAHR5" to "TapAndHold/Right5",
            "TAHR6" to "TapAndHold/Right6",
            "TAHR7" to "TapAndHold/Right7",
            "TAHR8" to "TapAndHold/Right8",

            "LRLP" to "LongPress/LeftRight",

            "ANSC" to "Earbuds/DoubleTap",
            "ENDC" to "Earbuds/DoubleTap",
            "WLOD" to "Earbuds/WearingDurationLeft",
            "WROD" to "Earbuds/WearingDurationRight",
            "WALD" to "Earbuds/WearingDuration",
            "MDSW" to "Earbuds/MasterSwitchingForEachUse",
            "DCIC" to "Earbuds/DisconnectionWhileIncomingCall",
            "DCDC" to "Earbuds/DisconnectionDuringCall",
            "CWFD" to "Earbuds/DurationThatEarbudsConnectedBut",
            "ANCD" to "Earbuds/ActiveNoiseCancelingDuration",
            "BSCR" to "RightEarbud/ChargingCycle",
            "BSCL" to "LeftEarbud/ChargingCycle",
            "WDCL" to "Charge/WiredCountLeft",
            "WDCR" to "Charge/WiredCountRight",
            "WLCL" to "Charge/WirelessCountLeft",
            "WLCR" to "Charge/WirelessCountRight",
            "PSCL" to "Charge/PowerShareCountLeft",
            "PSCR" to "Charge/PowerShareCountRight",
            "WDTL" to "Charge/WiredTimeLeft",
            "WDTR" to "Charge/WiredTimeRight",
            "WLTL" to "Charge/WirelessTimeLeft",
            "WLTR" to "Charge/WirelessTimeRight",
            "PSTL" to "Charge/PowerShareTimeLeft",
            "PSTR" to "Charge/PowerShareTimeRight",
            "FBDA" to "WearBoth/NoiseControlOff",
            "FBDB" to "WearBoth/NoiseControlOff",
            "FBDC" to "WearBoth/NoiseControlOff",
            "FLDA" to "WearLeft/NoiseControlOff",
            "FLDB" to "WearLeft/NoiseControlOff",
            "FLDC" to "WearLeft/NoiseControlOff",
            "FRDA" to "WearRight/NoiseControlOff",
            "FRDB" to "WearRight/NoiseControlOff",
            "FRDC" to "WearRight/NoiseControlOff",
            "NBDA" to "WearBoth/ANC",
            "NBDB" to "WearBoth/ANC",
            "NBDC" to "WearBoth/ANC",
            "ABDA" to "WearBoth/AmbientSound",
            "ABDB" to "WearBoth/AmbientSound",
            "ABDC" to "WearBoth/AmbientSound",
        )

        private val EventDetails: Map<String, Pair<String, Char?>> = mapOf(
            "A2DD" to ("9009" to null),
            "A2DC" to ("9010" to null),
            "LOWB" to ("9013" to null),
            "LOWB0" to ("9013" to null),
            "LOWB1" to ("9013" to null),
            "LOWB2" to ("9013" to null),
            "LOWB3" to ("9013" to null),
            "DISC" to ("9014" to null),
            "CHAR" to ("9015" to null),
            "EAST" to ("9016" to null),
            "LRLP" to ("9006" to null),
            "MDSW" to ("9022" to null),
            "DCIC" to ("9023" to null),
            "DCDC" to ("9024" to null),
            "CWFD" to ("9025" to null),
            "ANCD" to ("9019" to null),
            "ABDA" to ("EB0007" to 'a'),
            "ABDB" to ("EB0007" to 'b'),
            "ABDC" to ("EB0007" to 'c'),
            "ANSC" to ("9002" to 'b'),
            "ENDC" to ("9002" to 'c'),
            "FBDA" to ("EB0001" to 'a'),
            "FBDB" to ("EB0001" to 'b'),
            "FBDC" to ("EB0001" to 'c'),
            "FLDA" to ("EB0002" to 'a'),
            "FLDB" to ("EB0002" to 'b'),
            "FLDC" to ("EB0002" to 'c'),
            "FRDA" to ("EB0003" to 'a'),
            "FRDB" to ("EB0003" to 'b'),
            "FRDC" to ("EB0003" to 'c'),
            "NBDA" to ("EB0004" to 'a'),
            "NBDB" to ("EB0004" to 'b'),
            "NBDC" to ("EB0004" to 'c'),
            "NEXT" to ("9002" to 'a'),
            "PAUS" to ("9001" to 'b'),
            "PLAY" to ("9001" to 'a'),
            "PREV" to ("9003" to null),
            "WALD" to ("9011" to 'c'),
            "WLOD" to ("9011" to 'a'),
            "WROD" to ("9011" to 'b'),
            "TAHL0" to ("9004" to 'a'),
            "TAHL1" to ("9004" to 'b'),
            "TAHL2" to ("9004" to 'c'),
            "TAHL3" to ("9004" to 'd'),
            "TAHL4" to ("9004" to 'e'),
            "TAHL5" to ("9004" to 'f'),
            "TAHL6" to ("9004" to 'g'),
            "TAHL7" to ("9004" to 'h'),
            "TAHL8" to ("9004" to 'i'),
            "TAHR0" to ("9005" to 'a'),
            "TAHR1" to ("9005" to 'b'),
            "TAHR2" to ("9005" to 'c'),
            "TAHR3" to ("9005" to 'd'),
            "TAHR4" to ("9005" to 'e'),
            "TAHR5" to ("9005" to 'f'),
            "TAHR6" to ("9005" to 'g'),
            "TAHR7" to ("9005" to 'h'),
            "TAHR8" to ("9005" to 'i'),
        )

        private val StatusDetails: Map<String, String> = mapOf(
            "BSCL" to "9033",
            "BSCR" to "9032",
            "PSCL" to "EB0010",
            "PSCR" to "EB0011",
            "PSTL" to "EB0016",
            "PSTR" to "EB0017",
            "WDCL" to "EB0012",
            "WDCR" to "EB0013",
            "WDTL" to "EB0018",
            "WDTR" to "EB0019",
            "WLCL" to "EB0008",
            "WLCR" to "EB0009",
            "WLTL" to "EB0014",
            "WLTR" to "EB0015",
        )

        fun parse(msg: SppMessage): UsageReportDecoder {
            val p = msg.payload
            val statistics = mutableMapOf<String, Long>()
            val itemCount = u8(p, 0)

            if (msg.size != itemCount * LengthItem + 4) {
                return UsageReportDecoder(msg.model, statistics)
            }

            var i = 1
            while (i < itemCount * LengthItem) {
                val rawKey = p.copyOfRangeSafe(i, i + LengthKey).rTrimBytes()
                val rawValue = p.copyOfRange(i + LengthKey, i + LengthItem)
                val key = String(rawKey, Charsets.US_ASCII)
                val value = u32le(rawValue, 0)
                statistics[key] = value
                i += LengthItem
            }
            return UsageReportDecoder(msg.model, statistics)
        }
    }

    fun toLoggingItems(): List<Usage2ReportDecoder.LoggingItem> {
        val loggingItems = mutableListOf<Usage2ReportDecoder.LoggingItem>()
        if (statistics == null) return loggingItems

        for ((key, value) in statistics) {
            val eventDetail = EventDetails[key]
            if (eventDetail != null) {
                addLogOrUpdateDetail(loggingItems, eventDetail.first, Usage2ReportDecoder.LoggingType.Event, eventDetail.second, value)
            } else {
                val statusId = StatusDetails[key]
                if (statusId != null) {
                    addLogOrUpdateDetail(loggingItems, statusId, Usage2ReportDecoder.LoggingType.Status, null, value)
                }
            }
        }
        return loggingItems
    }

    fun toStringMap(): Map<String, String> {
        val map = linkedMapOf<String, String>()
        if (statistics == null) return map
        for ((key, value) in statistics) {
            val readableKey = "${KeyLookup[key] ?: "Unknown"} ($key)"
            map[readableKey] = value.toString()
        }
        return map
    }

    private fun addLogOrUpdateDetail(
        loggingItems: MutableList<Usage2ReportDecoder.LoggingItem>,
        id: String,
        type: Usage2ReportDecoder.LoggingType,
        detail: Char?,
        value: Long,
    ) {
        var item = loggingItems.firstOrNull { it.id == id }
        if (item == null) {
            item = Usage2ReportDecoder.LoggingItem(id, type, mutableListOf())
            loggingItems.add(item)
        }
        item.valueItems.add(Usage2ReportDecoder.ValueItem(detail ?: '\u0000', value))
    }
}