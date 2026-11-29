package com.galaxybuds.client.protocol.decoders

import com.galaxybuds.client.core.MsgId
import com.galaxybuds.client.core.Models
import com.galaxybuds.client.core.SppMessage
import com.galaxybuds.client.protocol.DeviceEvent

/** DEBUG_GET_ALL_DATA (0x26). Ported 1:1 from DebugGetAllDataDecoder.cs. */
class DebugGetAllDataDecoder(
    override val targetModel: Models,
    val hardwareVersion: String?,
    val softwareVersion: String?,
    val localBluetoothAddress: String?,
    val peerBluetoothAddress: String?,
    val touchSoftwareVersion: String?,
    val leftAcceleratorX: Int,
    val leftAcceleratorY: Int,
    val leftAcceleratorZ: Int,
    val rightAcceleratorX: Int,
    val rightAcceleratorY: Int,
    val rightAcceleratorZ: Int,
    val leftProximity: Int,
    val rightProximity: Int,
    val leftThermistor: Double,
    val rightThermistor: Double,
    val leftAdcSoc: Double,
    val leftAdcVCell: Double,
    val leftAdcCurrent: Double,
    val rightAdcSoc: Double,
    val rightAdcVCell: Double,
    val rightAdcCurrent: Double,
    val leftHall: String?,
    val rightHall: String?,
    val leftProximityOffset: Int = 0,
    val rightProximityOffset: Int = 0,
    val msgVersion: Int = 0,
    val leftTspAbs: Int = 0,
    val rightTspAbs: Int = 0,
    val leftTspDiff0: Int = 0,
    val leftTspDiff1: Int = 0,
    val leftTspDiff2: Int = 0,
    val rightTspDiff0: Int = 0,
    val rightTspDiff1: Int = 0,
    val rightTspDiff2: Int = 0,
    val leftPr: Int = 0,
    val rightPr: Int = 0,
    val leftWd: Int = 0,
    val rightWd: Int = 0,
    val leftCradleFlag: Int = 0,
    val rightCradleFlag: Int = 0,
    val leftCradleBatt: Int = 0,
    val rightCradleBatt: Int = 0,
) : DeviceEvent {
    override val sourceId: MsgId = MsgId.DEBUG_GET_ALL_DATA

    companion object {
        private val SwMonth = arrayOf("A", "B", "C", "D", "E", "F", "G", "H", "I", "J", "K", "L")
        private val SwRelVer = arrayOf(
            "0", "1", "2", "3", "4", "5", "6", "7", "8", "9", "A", "B", "C", "D", "E", "F", "G", "H", "I",
            "J", "K", "L", "M", "N", "O", "P", "Q", "R", "S", "T", "U", "V", "W", "X", "Y", "Z",
        )
        private val SwVer = arrayOf("E", "U")
        private val SwYear = arrayOf("O", "P", "Q", "R", "S", "T", "U", "V", "W", "X", "Y", "Z")

        fun parse(msg: SppMessage): DebugGetAllDataDecoder {
            val model = msg.model
            val p = msg.payload

            if (model == Models.Buds) {
                val hw1 = (u8(p, 0) and 0xF0) shr 4
                val hw2 = u8(p, 0) and 0x0F

                val softwareLength = IntArray(1)
                val hardwareVersion = "rev" + hw1.toString(16).uppercase() + "." + hw2.toString(16).uppercase()
                val softwareVersionStr = versionDataToString(p, 1, model, softwareLength)
                val touchSoftwareVersion = "0x" + u8(p, 4).toString(16).uppercase()
                val localBluetoothAddress = macString(p, 5)
                val peerBluetoothAddress = macString(p, 11)

                return DebugGetAllDataDecoder(
                    targetModel = model,
                    hardwareVersion = hardwareVersion,
                    softwareVersion = softwareVersionStr,
                    localBluetoothAddress = localBluetoothAddress,
                    peerBluetoothAddress = peerBluetoothAddress,
                    touchSoftwareVersion = touchSoftwareVersion,
                    leftAcceleratorX = i16le(p, 17),
                    leftAcceleratorY = i16le(p, 19),
                    leftAcceleratorZ = i16le(p, 21),
                    rightAcceleratorX = i16le(p, 23),
                    rightAcceleratorY = i16le(p, 25),
                    rightAcceleratorZ = i16le(p, 27),
                    leftProximity = i16le(p, 29),
                    rightProximity = i16le(p, 31),
                    leftThermistor = f64le(p, 33),
                    rightThermistor = f64le(p, 41),
                    leftAdcSoc = f64le(p, 49),
                    leftAdcVCell = f64le(p, 57),
                    leftAdcCurrent = f64le(p, 65),
                    rightAdcSoc = f64le(p, 73),
                    rightAdcVCell = f64le(p, 81),
                    rightAdcCurrent = f64le(p, 89),
                    leftHall = u8(p, 97).toString(16).lowercase() + " " + u8(p, 98).toString(16).lowercase(),
                    rightHall = u8(p, 99).toString(16).lowercase() + " " + u8(p, 100).toString(16).lowercase(),
                )
            }

            val hw1 = (u8(p, 1) and 0xF0) shr 4
            val hw2 = u8(p, 1) and 0x0F

            val msgVersion = u8(p, 0)
            val hardwareVersion = "rev" + hw1.toString(16).uppercase() + "." + hw2.toString(16).uppercase()
            val swLength = IntArray(1)
            val softwareVersion = versionDataToString(p, 2, model, swLength)
            val length0 = swLength[0]
            val touchSoftwareVersion = "0x" + u8(p, length0 + 2).toString(16).uppercase()
            val localBluetoothAddress = macString(p, length0 + 3)
            val peerBluetoothAddress = macString(p, length0 + 9)

            return DebugGetAllDataDecoder(
                targetModel = model,
                hardwareVersion = hardwareVersion,
                softwareVersion = softwareVersion,
                localBluetoothAddress = localBluetoothAddress,
                peerBluetoothAddress = peerBluetoothAddress,
                touchSoftwareVersion = touchSoftwareVersion,
                leftAcceleratorX = i16le(p, length0 + 15),
                leftAcceleratorY = i16le(p, length0 + 17),
                leftAcceleratorZ = i16le(p, length0 + 19),
                rightAcceleratorX = i16le(p, length0 + 21),
                rightAcceleratorY = i16le(p, length0 + 23),
                rightAcceleratorZ = i16le(p, length0 + 25),
                leftProximity = i16le(p, length0 + 27),
                rightProximity = i16le(p, length0 + 31),
                leftThermistor = i16le(p, length0 + 35) * 0.1,
                rightThermistor = i16le(p, length0 + 37) * 0.1,
                leftAdcSoc = i16le(p, length0 + 39).toDouble(),
                leftAdcVCell = i16le(p, length0 + 41) * 0.01,
                leftAdcCurrent = i16le(p, length0 + 43) * -0.1,
                rightAdcSoc = i16le(p, length0 + 45).toDouble(),
                rightAdcVCell = i16le(p, length0 + 47) * 0.01,
                rightAdcCurrent = i16le(p, length0 + 49) * -0.1,
                leftTspAbs = i16le(p, length0 + 51),
                rightTspAbs = i16le(p, length0 + 53),
                leftTspDiff0 = i16le(p, length0 + 55),
                leftTspDiff1 = i16le(p, length0 + 57),
                leftTspDiff2 = i16le(p, length0 + 59),
                rightTspDiff0 = i16le(p, length0 + 61),
                rightTspDiff1 = i16le(p, length0 + 63),
                rightTspDiff2 = i16le(p, length0 + 65),
                leftHall = u8(p, length0 + 67).toString(16).lowercase(),
                rightHall = u8(p, length0 + 68).toString(16).lowercase(),
                leftPr = i16le(p, length0 + 69),
                rightPr = i16le(p, length0 + 71),
                leftWd = i16le(p, length0 + 73),
                rightWd = i16le(p, length0 + 75),
                leftCradleFlag = u8(p, length0 + 77),
                rightCradleFlag = u8(p, length0 + 78),
                leftCradleBatt = u8(p, length0 + 79),
                rightCradleBatt = u8(p, length0 + 80),
                leftProximityOffset = i16le(p, length0 + 29),
                rightProximityOffset = i16le(p, length0 + 33),
                msgVersion = msgVersion,
            )
        }

        private fun versionDataToString(p: ByteArray, startIndex: Int, model: Models, length: IntArray): String {
            val buildPrefix = if (model.buildPrefix.isEmpty()) "R???" else model.buildPrefix
            // Index guards: corrupt or truncated payloads used to throw
            // ArrayIndexOutOfBoundsException here, discarding the whole packet.
            fun safeIdx(arr: Array<String>, idx: Int): String =
                if (idx in arr.indices) arr[idx] else ""

            if (model == Models.Buds) {
                val swVarIndex = u8(p, startIndex)
                val swYearIndex = (u8(p, startIndex + 1) and 0xF0) shr 4
                val swMonthIndex = u8(p, startIndex + 1) and 0x0F
                val swRelVerIndex = u8(p, startIndex + 2)

                val swRelVarString = if (swRelVerIndex <= 15) {
                    (swRelVerIndex and 255).toString(16).uppercase()
                } else {
                    safeIdx(SwRelVer, swRelVerIndex - 16)
                }

                length[0] = 3
                return buildPrefix + "XX" + safeIdx(SwVer, swVarIndex) + "0A" +
                    safeIdx(SwYear, swYearIndex) + safeIdx(SwMonth, swMonthIndex) + swRelVarString
            }
            if (model in listOf(
                    Models.BudsPlus,
                    Models.BudsLive,
                    Models.BudsPro,
                    Models.Buds2,
                    Models.Buds2Pro,
                    Models.BudsFe,
                    Models.BudsCore,
                )
            ) {
                val swVar = if ((u8(p, startIndex) and 1) == 0) "E" else "U"
                val swYearIndex = (u8(p, startIndex + 1) and 0xF0) shr 4
                val swMonthIndex = u8(p, startIndex + 1) and 0x0F
                val swRelVerIndex = u8(p, startIndex + 2)

                length[0] = 3
                return buildPrefix + "XX" + swVar + "0A" + safeIdx(SwYear, swYearIndex) +
                    safeIdx(SwMonth, swMonthIndex) + safeIdx(SwRelVer, swRelVerIndex)
            }
            // >= Buds 3 have started to include the full FW version string
            length[0] = 20
            val from = startIndex.coerceIn(0, p.size)
            val until = (startIndex + 20).coerceIn(from, p.size)
            val slice = p.copyOfRange(from, until).filter { it != 0.toByte() }.toByteArray()
            return String(slice, Charsets.US_ASCII)
        }
    }
}