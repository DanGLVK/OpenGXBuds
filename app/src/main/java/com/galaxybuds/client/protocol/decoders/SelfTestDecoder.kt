package com.galaxybuds.client.protocol.decoders

import com.galaxybuds.client.core.MsgId
import com.galaxybuds.client.core.Models
import com.galaxybuds.client.core.SppMessage
import com.galaxybuds.client.protocol.DeviceEvent

/** SELF_TEST (0xAB). Ported 1:1 from SelfTestDecoder.cs. */
class SelfTestDecoder(
    override val targetModel: Models,
    val allChecks: Boolean,
    val allLeftAccelerator: Boolean,
    val allRightAccelerator: Boolean,
    val hardwareVersion: Boolean,
    val softwareVersion: Boolean,
    val touchFirmwareVersion: Boolean,
    val leftSerialNo: Boolean,
    val rightSerialNo: Boolean,
    val leftBluetoothAddress: Boolean,
    val rightBluetoothAddress: Boolean,
    val leftAcceleratorX: Boolean,
    val leftAcceleratorY: Boolean,
    val leftAcceleratorZ: Boolean,
    val rightAcceleratorX: Boolean,
    val rightAcceleratorY: Boolean,
    val rightAcceleratorZ: Boolean,
    val leftProximity: Boolean,
    val rightProximity: Boolean,
    val leftThermistor: Boolean,
    val rightThermistor: Boolean,
    val leftAdcSoc: Boolean,
    val leftAdcVCell: Boolean,
    val leftAdcCurrent: Boolean,
    val rightAdcSoc: Boolean,
    val rightAdcVCell: Boolean,
    val rightAdcCurrent: Boolean,
    val leftHall: Boolean,
    val rightHall: Boolean,
) : DeviceEvent {
    override val sourceId: MsgId = MsgId.SELF_TEST

    companion object {
        fun parse(msg: SppMessage): SelfTestDecoder {
            val p = msg.payload
            val data: Int = (u8(p, 0) or (u8(p, 1) shl 8) or (u8(p, 2) shl 16) or (u8(p, 3) shl 24))

            val hardwareVersion = (data and 1) == 0
            val softwareVersion = (data and 2) == 0
            val touchFirmwareVersion = (data and 4) == 0
            val leftSerialNo = (data and 8) == 0
            val rightSerialNo = (data and 16) == 0
            val leftBluetoothAddress = (data and 32) == 0
            val rightBluetoothAddress = (data and 64) == 0
            val leftAcceleratorX = (data and 128) == 0
            val leftAcceleratorY = (data and 256) == 0
            val leftAcceleratorZ = (data and 512) == 0
            val rightAcceleratorX = (data and 1024) == 0
            val rightAcceleratorY = (data and 2048) == 0
            val rightAcceleratorZ = (data and 4096) == 0
            val leftProximity = (data and 8192) == 0
            val rightProximity = (data and 16384) == 0
            val leftThermistor = (data and 32768) == 0
            val rightThermistor = (data and 65536) == 0
            val leftAdcSoc = (data and 131072) == 0
            val leftAdcVCell = (data and 262144) == 0
            val leftAdcCurrent = (data and 524288) == 0
            val rightAdcSoc = (data and 1048576) == 0
            val rightAdcVCell = (data and 2097152) == 0
            val rightAdcCurrent = (data and 4194304) == 0
            val leftHall = (data and 8388608) == 0
            val rightHall = (data and 16777216) == 0

            val allLeftAccelerator = leftAcceleratorX && leftAcceleratorY && leftAcceleratorZ
            val allRightAccelerator = rightAcceleratorX && rightAcceleratorY && rightAcceleratorZ
            val allChecks =
                hardwareVersion && softwareVersion && touchFirmwareVersion && leftSerialNo &&
                rightSerialNo && leftBluetoothAddress && rightBluetoothAddress &&
                leftAcceleratorX && leftAcceleratorY && leftAcceleratorZ &&
                rightAcceleratorX && rightAcceleratorY && rightAcceleratorZ &&
                leftProximity && rightProximity && leftThermistor && rightThermistor &&
                leftAdcSoc && leftAdcVCell && leftAdcCurrent &&
                rightAdcSoc && rightAdcVCell && rightAdcCurrent &&
                leftHall && rightHall

            return SelfTestDecoder(
                targetModel = msg.model,
                allChecks = allChecks,
                allLeftAccelerator = allLeftAccelerator,
                allRightAccelerator = allRightAccelerator,
                hardwareVersion = hardwareVersion,
                softwareVersion = softwareVersion,
                touchFirmwareVersion = touchFirmwareVersion,
                leftSerialNo = leftSerialNo,
                rightSerialNo = rightSerialNo,
                leftBluetoothAddress = leftBluetoothAddress,
                rightBluetoothAddress = rightBluetoothAddress,
                leftAcceleratorX = leftAcceleratorX,
                leftAcceleratorY = leftAcceleratorY,
                leftAcceleratorZ = leftAcceleratorZ,
                rightAcceleratorX = rightAcceleratorX,
                rightAcceleratorY = rightAcceleratorY,
                rightAcceleratorZ = rightAcceleratorZ,
                leftProximity = leftProximity,
                rightProximity = rightProximity,
                leftThermistor = leftThermistor,
                rightThermistor = rightThermistor,
                leftAdcSoc = leftAdcSoc,
                leftAdcVCell = leftAdcVCell,
                leftAdcCurrent = leftAdcCurrent,
                rightAdcSoc = rightAdcSoc,
                rightAdcVCell = rightAdcVCell,
                rightAdcCurrent = rightAdcCurrent,
                leftHall = leftHall,
                rightHall = rightHall,
            )
        }
    }
}