package com.galaxybuds.client.protocol.decoders

import com.galaxybuds.client.core.MsgId
import com.galaxybuds.client.core.Models
import com.galaxybuds.client.core.SppMessage
import com.galaxybuds.client.protocol.DeviceEvent

/** METERING_REPORT (0x41). Ported 1:1 from MeteringReportDecoder.cs. */
class MeteringReportDecoder(
    override val targetModel: Models,
    val revision: Int,
    val isLeftConnected: Boolean,
    val isRightConnected: Boolean,
    val totalBatteryCapacity: Int?,
    val batteryL: Int?,
    val batteryR: Int?,
    val a2dpUsingTimeL: Int?,
    val a2dpUsingTimeR: Int?,
    val escoUsingTimeL: Int?,
    val escoUsingTimeR: Int?,
    val ancOnTimeL: Int?,
    val ancOnTimeR: Int?,
    val ambientOnTimeL: Int?,
    val ambientOnTimeR: Int?,
    val adaptiveOnTimeL: Int?,
    val adaptiveOnTimeR: Int?,
) : DeviceEvent {
    override val sourceId: MsgId = MsgId.METERING_REPORT

    companion object {
        fun parse(msg: SppMessage): MeteringReportDecoder {
            val p = msg.payload
            val model = msg.model

            val revision = u8(p, 0)
            val connectedSide = u8(p, 1)
            val isLeftConnected = ((connectedSide and 240) shr 4) == 1
            val isRightConnected = (connectedSide and 15) == 1

            var totalBatteryCapacity: Int? = null
            if (revision >= 2) {
                totalBatteryCapacity = i16le(p, 2)
            }

            var batteryL: Int? = null
            var batteryR: Int? = null
            var a2dpUsingTimeL: Int? = null
            var a2dpUsingTimeR: Int? = null
            var escoUsingTimeL: Int? = null
            var escoUsingTimeR: Int? = null
            var ancOnTimeL: Int? = null
            var ancOnTimeR: Int? = null
            var ambientOnTimeL: Int? = null
            var ambientOnTimeR: Int? = null
            var adaptiveOnTimeL: Int? = null
            var adaptiveOnTimeR: Int? = null

            val batteryTimes =
                if (model.ordinal >= Models.Buds3Pro.ordinal) 5 else 4 // a2dp, esco, anc, ambient [, adaptive]
            val blockLen = 1 + 4 * batteryTimes // battery byte + 4-byte fields

            var pos = if (revision >= 2) 4 else 2
            if (isLeftConnected && pos + blockLen <= p.size) {
                batteryL = u8(p, pos); pos += 1
                a2dpUsingTimeL = i32le(p, pos); pos += 4
                escoUsingTimeL = i32le(p, pos); pos += 4
                ancOnTimeL = i32le(p, pos); pos += 4
                ambientOnTimeL = i32le(p, pos); pos += 4
                if (model.ordinal >= Models.Buds3Pro.ordinal) {
                    adaptiveOnTimeL = i32le(p, pos); pos += 4
                }
            }

            if (isRightConnected && pos + blockLen <= p.size) {
                batteryR = u8(p, pos); pos += 1
                a2dpUsingTimeR = i32le(p, pos); pos += 4
                escoUsingTimeR = i32le(p, pos); pos += 4
                ancOnTimeR = i32le(p, pos); pos += 4
                ambientOnTimeR = i32le(p, pos); pos += 4
                if (model.ordinal >= Models.Buds3Pro.ordinal) {
                    adaptiveOnTimeR = i32le(p, pos); pos += 4
                }
            }
            // Truncated payloads (older firmware) leave the remaining fields null;
            // the OOB-safe helpers would otherwise report 0s that look like real data.

            return MeteringReportDecoder(
                targetModel = model,
                revision = revision,
                isLeftConnected = isLeftConnected,
                isRightConnected = isRightConnected,
                totalBatteryCapacity = totalBatteryCapacity,
                batteryL = batteryL,
                batteryR = batteryR,
                a2dpUsingTimeL = a2dpUsingTimeL,
                a2dpUsingTimeR = a2dpUsingTimeR,
                escoUsingTimeL = escoUsingTimeL,
                escoUsingTimeR = escoUsingTimeR,
                ancOnTimeL = ancOnTimeL,
                ancOnTimeR = ancOnTimeR,
                ambientOnTimeL = ambientOnTimeL,
                ambientOnTimeR = ambientOnTimeR,
                adaptiveOnTimeL = adaptiveOnTimeL,
                adaptiveOnTimeR = adaptiveOnTimeR,
            )
        }
    }
}