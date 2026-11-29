package com.galaxybuds.client.protocol.decoders

import com.galaxybuds.client.core.MsgId
import com.galaxybuds.client.core.Models
import com.galaxybuds.client.core.SppMessage
import com.galaxybuds.client.protocol.DeviceEvent

/** VERSION_INFO (0x63). Ported 1:1 from DebugModeVersionDecoder.cs. */
class DebugModeVersionDecoder(
    override val targetModel: Models,
    val leftHardwareVersion: String?,
    val rightHardwareVersion: String?,
    val leftSoftwareVersion: String?,
    val rightSoftwareVersion: String?,
    val leftTouchSoftwareVersion: String?,
    val rightTouchSoftwareVersion: String?,
) : DeviceEvent {
    override val sourceId: MsgId = MsgId.VERSION_INFO

    companion object {
        private val swMonth = arrayOf("A", "B", "C", "D", "E", "F", "G", "H", "I", "J", "K", "L")
        private val swRelVer = arrayOf(
            "0", "1", "2", "3", "4", "5", "6", "7", "8", "9", "A", "B", "C", "D", "E", "F", "G", "H",
            "I", "J", "K", "L", "M", "N", "O", "P", "Q", "R", "S", "T", "U", "V", "W", "X", "Y", "Z",
        )
        private val swYear = arrayOf("O", "P", "Q", "R", "S", "T", "U", "V", "W", "X", "Y", "Z")

        fun parse(msg: SppMessage): DebugModeVersionDecoder {
            val p = msg.payload
            val model = msg.model

            val l1 = (u8(p, 0) and 0xF0) shr 4
            val l2 = u8(p, 0) and 0x0F
            val r1 = (u8(p, 1) and 0xF0) shr 4
            val r2 = u8(p, 1) and 0x0F

            val leftHardwareVersion = "rev${l1.toString(16).uppercase()}.${l2.toString(16).uppercase()}"
            val rightHardwareVersion = "rev${r1.toString(16).uppercase()}.${r2.toString(16).uppercase()}"

            return DebugModeVersionDecoder(
                targetModel = model,
                leftHardwareVersion = leftHardwareVersion,
                rightHardwareVersion = rightHardwareVersion,
                leftSoftwareVersion = versionDataToString(p, 2, model),
                rightSoftwareVersion = versionDataToString(p, 5, model),
                leftTouchSoftwareVersion = u8(p, 8).toString(16),
                rightTouchSoftwareVersion = u8(p, 9).toString(16),
            )
        }

        private fun versionDataToString(p: ByteArray, startIndex: Int, model: Models): String? {
            val swVar = if (u8(p, startIndex) == 0) "E" else "U"
            val swYearIndex = (u8(p, startIndex + 1) and 0xF0) shr 4
            val swMonthIndex = u8(p, startIndex + 1) and 0x0F
            val swRelVerIndex = u8(p, startIndex + 2)

            var swRelVarString: String
            if (model == Models.Buds) {
                swRelVarString = if (swRelVerIndex <= 15) {
                    (swRelVerIndex and 0xFF).toString(16).uppercase()
                } else {
                    val idx = swRelVerIndex - 16
                    if (idx in swRelVer.indices) swRelVer[idx] else ""
                }
            } else {
                swRelVarString = if (swRelVerIndex < swRelVer.size) swRelVer[swRelVerIndex] else ""
            }

            val pre = model.buildPrefix.trimStart('R')
            // Explicit concatenation: `+` bound tighter than `if/else`, so a
            // valid year index silently dropped the month/rel part.
            val year = if (swYearIndex in swYear.indices) swYear[swYearIndex] else "?"
            val month = if (swMonthIndex in swMonth.indices) swMonth[swMonthIndex] else "?"
            return "R$pre" + "XX" + swVar + "0A" + year + month + swRelVarString
        }
    }
}