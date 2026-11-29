package com.galaxybuds.client.protocol

import com.galaxybuds.client.core.Models
import com.galaxybuds.client.core.MsgId
import com.galaxybuds.client.core.SppMessage
import com.galaxybuds.client.device.DeviceSpec
import com.galaxybuds.client.device.DeviceSpecHelper

/** Marker interface for anything decoded from a SPP message. */
interface DeviceEvent {
    val targetModel: Models
    val sourceId: MsgId
}

abstract class Decoder(msg: SppMessage) {
    protected val message = msg
    val targetModel: Models = msg.model
    val spec: DeviceSpec
        get() = DeviceSpecHelper.findByModel(targetModel) ?: DeviceSpecHelper.findByModel(Models.NULL)!!

    protected fun u8(index: Int): Int = message.payload.getOrNull(index)?.toInt()?.and(0xFF) ?: 0
    protected fun u16le(index: Int): Int =
        (u8(index) or (u8(index + 1) shl 8)) and 0xFFFF
    protected fun i16le(index: Int): Int = u16le(index).toShort().toInt()
    protected fun u32le(index: Int): Long =
        (u8(index).toLong() or (u8(index + 1).toLong() shl 8) or
            (u8(index + 2).toLong() shl 16) or (u8(index + 3).toLong() shl 24)) and 0xFFFFFFFFL
    protected fun bool(index: Int): Boolean = u8(index) == 1
    protected fun byte(index: Int): Byte = message.payload.getOrNull(index) ?: 0
    protected fun ascii(index: Int, length: Int): String =
        message.payload.copyOfRangeSafe(index, index + length).toString(Charsets.US_ASCII)
    protected fun utf8(index: Int, length: Int): String =
        message.payload.copyOfRangeSafe(index, index + length).toString(Charsets.UTF_8)
    protected val payloadSize: Int get() = message.payload.size
}

fun ByteArray.copyOfRangeSafe(from: Int, until: Int): ByteArray {
    val start = from.coerceIn(0, size)
    val end = until.coerceIn(start, size)
    return copyOfRange(start, end)
}

fun ByteArray.getOrNullOr(index: Int): Byte = getOrNull(index) ?: 0
