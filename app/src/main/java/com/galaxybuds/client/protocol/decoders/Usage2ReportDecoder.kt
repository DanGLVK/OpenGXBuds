package com.galaxybuds.client.protocol.decoders

import com.galaxybuds.client.core.MsgId
import com.galaxybuds.client.core.Models
import com.galaxybuds.client.core.SppMessage
import com.galaxybuds.client.protocol.DeviceEvent

/** USAGE_REPORT_V2 (0x47). Ported 1:1 from Usage2ReportDecoder.cs. */
class Usage2ReportDecoder(
    override val targetModel: Models,
    val errorReason: String?,
    val items: MutableList<LoggingItem>,
) : DeviceEvent {
    override val sourceId: MsgId = MsgId.USAGE_REPORT_V2

    enum class LoggingType(val v: Int) {
        Event(0),
        Status(1);

        companion object {
            fun from(v: Int): LoggingType = entries.firstOrNull { it.v == v } ?: Event
        }
    }

    data class LoggingItem(
        val id: String,
        val type: LoggingType,
        val valueItems: MutableList<ValueItem>,
    ) {
        val friendlyName: String
            get() = Events[id]?.first ?: Statuses[id] ?: id
    }

    data class ValueItem(
        val detail: Char,
        val value: Long,
    )

    constructor(msg: SppMessage) : this(msg.model, null, mutableListOf())

    constructor(oldUsageReport: UsageReportDecoder) : this(
        oldUsageReport.targetModel,
        null,
        oldUsageReport.toLoggingItems().toMutableList(),
    )

    fun merge(other: Usage2ReportDecoder): Usage2ReportDecoder {
        if (other === this) return this
        for (item in items) {
            var otherItem = other.items.firstOrNull { it.id == item.id }
            if (otherItem == null) {
                otherItem = LoggingItem(item.id, item.type, mutableListOf())
                other.items.add(otherItem)
            }
            for (valueItem in item.valueItems) {
                otherItem.valueItems.removeAll { it.detail == valueItem.detail }
                otherItem.valueItems.add(valueItem)
            }
        }
        return other
    }

    fun toStringMap(): Map<String, String> {
        val map = linkedMapOf<String, String>()
        if (errorReason != null) map["ErrorReason"] = errorReason
        for (item in items) {
            val joined = item.valueItems.joinToString(", ") { valueItem ->
                if (valueItem.detail.code == 0) {
                    valueItem.value.toString()
                } else {
                    val description = getDetailDescription(item.id, valueItem.detail)
                    val shown = description ?: valueItem.detail.toString()
                    "$shown: ${valueItem.value}"
                }
            }
            map["${item.friendlyName} (${item.type})"] = joined
        }
        return map
    }

    private fun getDetailDescription(id: String, detail: Char): String? =
        Events[id]?.second?.firstOrNull { it.first == detail }?.second

    companion object {
        const val TAP_AND_HOLD_DETAILS_COUNT = 9

        fun parse(msg: SppMessage): Usage2ReportDecoder {
            val p = msg.payload
            val list = mutableListOf<LoggingItem>()
            var errorReason: String? = null
            try {
                var pos = 0
                val loggingItemCount = u8(p, pos++)
                repeat(loggingItemCount) {
                    if (pos + 9 > p.size) {
                        throw IllegalStateException("Truncated usage report item header")
                    }
                    val idBytes = ByteArray(8)
                    for (j in 0 until 7) idBytes[j] = u8(p, pos).toByte().also { pos++ }
                    val headerByte = u8(p, pos++)
                    val valueSize = headerByte and 15
                    val valueItemSize = valueSize + 1
                    val valueItemTotalLength = u8(p, pos++)
                    val valueItemCount = valueItemTotalLength / valueItemSize

                    if (valueItemSize * valueItemCount != valueItemTotalLength) {
                        throw IllegalStateException("valueItemSize * valueItemCount != valueItemTotalLength")
                    }
                    if (pos + valueItemTotalLength > p.size) {
                        throw IllegalStateException("Truncated usage report item payload")
                    }

                    val id = String(idBytes, Charsets.UTF_8).trim().trim('\u0000')
                    val type = LoggingType.from((headerByte and 240) shr 4)
                    val valueItems = mutableListOf<ValueItem>()
                    repeat(valueItemCount) {
                        val detail = u8(p, pos++).toChar()
                        val value = when (valueSize) {
                            1 -> u8(p, pos++).toLong()
                            2 -> {
                                val v = (u8(p, pos) or (u8(p, pos + 1) shl 8)).toLong()
                                pos += 2
                                v
                            }
                            4 -> {
                                val v = u32le(p, pos)
                                pos += 4
                                v
                            }
                            else -> throw IllegalStateException("Wrong valueSize")
                        }
                        valueItems.add(ValueItem(detail, value))
                    }
                    list.add(LoggingItem(id, type, valueItems))
                }

                if (pos < p.size - 1) {
                    throw IllegalStateException("Not all data read")
                }
            } catch (th: Exception) {
                errorReason = th.message
            }
            return Usage2ReportDecoder(msg.model, errorReason, list)
        }

        // Names & values copied from the official app. Only 90xx and EBxxx are used on the earbuds at the moment.
        private val Events: Map<String, Pair<String, List<Pair<Char?, String>>>> = mapOf(
            "9001" to ("EARBUDS_SINGLE_TAP" to listOf<Pair<Char?, String>>('a' to "Media play", 'b' to "Media pause")),
            "9002" to ("EARBUDS_DOUBLE_TAP" to listOf<Pair<Char?, String>>('a' to "Next", 'b' to "Other A", 'c' to "Other B")),
            "9003" to ("EARBUDS_TRIPLE_TAP" to listOf<Pair<Char?, String>>(null to "Prev")),
            "9004" to ("EARBUDS_TAP_AND_HOLD_LEFT" to tapAndHoldDetails()),
            "9005" to ("EARBUDS_TAP_AND_HOLD_RIGHT" to tapAndHoldDetails()),
            "9006" to ("EARBUDS_TAP_AND_HOLD_BOTH" to emptyList()),
            "9007" to ("EARBUDS_AMBIENT_SOUND_DURATION" to emptyList()),
            "9008" to ("EARBUDS_AMBIENT_SOUND_TIME" to emptyList()),
            "9009" to ("EARBUDS_MUSIC_FROM_PHONE_DURATION" to emptyList()),
            "9010" to ("EARBUDS_MUSIC_FROM_PHONE_TIMES" to emptyList()),
            "9011" to ("EARBUDS_WEARING_DURATION" to listOf<Pair<Char?, String>>('a' to "Left", 'b' to "Right", 'c' to "Both")),
            "9012" to ("EARBUDS_WEARING_TIMES" to emptyList()),
            "9013" to ("EARBUDS_LOW_BATTERY" to emptyList()),
            "9014" to ("EARBUDS_ERROR_DISCHARGING" to emptyList()),
            "9015" to ("EARBUDS_ERROR_CHARGING" to emptyList()),
            "9016" to ("EARBUDS_ASSERT_CPU_EXCEPTION" to emptyList()),
            "9018" to ("TAP_AND_HOLD_OTHERS_APPS" to emptyList()),
            "9019" to ("EARBUDS_ACTIVE_NOISE_CANCELING_DURATION" to emptyList()),
            "9021" to ("EARBUDS_BATTERY_CONSUMPTION_FOR_EACH_USE" to emptyList()),
            "9022" to ("EARBUDS_MASTER_SWITCHING_FOR_EACH_USE" to emptyList()),
            "9023" to ("EARBUDS_DISCONNECTION_WHILE_INCOMING_CALL" to emptyList()),
            "9024" to ("EARBUDS_DISCONNECTION_DURING_CALL" to emptyList()),
            "9025" to ("EARBUDS_DURATION_THAT_EARBUDS_CONNECTED_BUT_UNUSED" to emptyList()),
            "9026" to ("DOUBLE_TAP_EARBUD_EDGE" to emptyList()),
            "9027" to ("EARBUDS_BIXBY_VOICE_WAKE_UP" to emptyList()),
            "9028" to ("NUM_OF_TIMES_SINGLE_EARBUDS_CONNECTION_A_WEEK" to emptyList()),
            "9029" to ("NUM_OF_TIMES_DIFFERENCE_BATTERY_EXCEEDED_15_PERCENT_A_WEEK" to emptyList()),
            "9030" to ("IN_CASE_OF_ONLY_ONE_EARBUD_A_WEEK" to emptyList()),
            "EB0001" to ("WEAR_BOTH_NOISE_CONTROL_OFF" to emptyList()),
            "EB0002" to ("WEAR_LEFT_NOISE_CONTROL_OFF" to emptyList()),
            "EB0003" to ("WEAR_RIGHT_NOISE_CONTROL_OFF" to emptyList()),
            "EB0004" to ("WEAR_BOTH_ANC" to emptyList()),
            "EB0007" to ("WEAR_BOTH_AMBIENT_SOUND" to emptyList()),
        )

        private val Statuses: Map<String, String> = mapOf(
            "EB0008" to "CHARGE_WIRELESS_COUNT_LEFT",
            "EB0009" to "CHARGE_WIRELESS_COUNT_RIGHT",
            "EB0010" to "CHARGE_POWERSHARE_COUNT_LEFT",
            "EB0011" to "CHARGE_POWERSHARE_COUNT_RIGHT",
            "EB0012" to "CHARGE_WIRED_COUNT_LEFT",
            "EB0013" to "CHARGE_WIRED_COUNT_RIGHT",
            "EB0014" to "CHARGE_WIRELESS_TIME_LEFT",
            "EB0015" to "CHARGE_WIRELESS_TIME_RIGHT",
            "EB0016" to "CHARGE_POWERSHARE_TIME_LEFT",
            "EB0017" to "CHARGE_POWERSHARE_TIME_RIGHT",
            "EB0018" to "CHARGE_WIRED_TIME_LEFT",
            "EB0019" to "CHARGE_WIRED_TIME_RIGHT",
            "9017" to "EARBUDS_SW_VERSION",
            "9032" to "RIGHT_EARBUD_CHARGING_CYCLE",
            "9033" to "LEFT_EARBUD_CHARGING_CYCLE",
        )

        private fun tapAndHoldDetails(): List<Pair<Char?, String>> = listOf(
            'a' to "Voice assistant",
            'b' to "Noise control",
            'c' to "Volume",
            'd' to "ANC",
            'e' to "Other A",
            'f' to "Other B",
            'g' to "Other C",
            'h' to "Other D",
            'i' to "Other E",
        )
    }
}