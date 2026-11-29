package com.galaxybuds.client.core

fun valueOfBinaryDigit(b: Byte, i: Int): Int = b.toInt() and (1 shl i)

fun valueOfLeft(b: Byte): Int = (b.toInt() and 0xF0) ushr 4

fun valueOfRight(b: Byte): Int = b.toInt() and 0x0F

fun ByteArray.rTrimBytes(): ByteArray {
    if (isEmpty()) return this
    var i = size - 1
    while (i >= 0 && this[i].toInt() == 0) i--
    return copyOfRange(0, i + 1)
}

fun ByteArray?.isZeroedOut(): Boolean = this?.all { it.toInt() == 0 } ?: true

fun ByteArray.toHex(separator: String = " "): String =
    joinToString(separator) { String.format("%02X", it) }

fun ByteArray.toHexString(): String = joinToString("") { String.format("%02x", it) }

fun hexStringToByteArray(hex: String?): ByteArray {
    if (hex.isNullOrBlank()) return byteArrayOf()
    val cleaned = hex.replace(Regex("\\s+"), "")
    checkArgument(cleaned.length % 2 == 0) { "Invalid hex string" }
    return ByteArray(cleaned.length / 2) {
        cleaned.substring(it * 2, it * 2 + 2).toInt(16).toByte()
    }
}

inline fun checkArgument(value: Boolean, lazyMessage: () -> Any) {
    if (!value) throw IllegalArgumentException(lazyMessage().toString())
}