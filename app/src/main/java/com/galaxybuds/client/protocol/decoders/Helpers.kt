package com.galaxybuds.client.protocol.decoders

/** Shared byte helpers for decoders. Ported from GalaxyBudsClient (C#). */
internal fun u8(p: ByteArray, i: Int): Int = if (i < p.size) p[i].toInt() and 0xFF else 0

internal fun i16le(p: ByteArray, i: Int): Int = (u8(p, i) or (u8(p, i + 1) shl 8)).toShort().toInt()

internal fun i32le(p: ByteArray, i: Int): Int =
    u8(p, i) or (u8(p, i + 1) shl 8) or (u8(p, i + 2) shl 16) or (u8(p, i + 3) shl 24)

internal fun u32le(p: ByteArray, i: Int): Long =
    (u8(p, i).toLong() or (u8(p, i + 1).toLong() shl 8) or
        (u8(p, i + 2).toLong() shl 16) or (u8(p, i + 3).toLong() shl 24)) and 0xFFFFFFFFL

internal fun i64le(p: ByteArray, i: Int): Long {
    var v = 0L
    for (j in 0 until 8) v = v or (u8(p, i + j).toLong() shl (j * 8))
    return v
}

internal fun i64be(p: ByteArray, i: Int): Long {
    var v = 0L
    for (j in 0 until 8) v = v or (u8(p, i + j).toLong() shl ((7 - j) * 8))
    return v
}

internal fun f64le(p: ByteArray, i: Int): Double = Double.fromBits(i64le(p, i))

internal fun ascii(p: ByteArray, start: Int, length: Int): String {
    val from = start.coerceIn(0, p.size)
    val until = (start + length).coerceIn(from, p.size)
    return String(p.copyOfRange(from, until), Charsets.US_ASCII)
}

internal fun utf8(p: ByteArray, start: Int, length: Int): String {
    val from = start.coerceIn(0, p.size)
    val until = (start + length).coerceIn(from, p.size)
    return String(p.copyOfRange(from, until), Charsets.UTF_8)
}

internal fun macString(p: ByteArray, start: Int = 0): String {
    val sb = StringBuilder()
    for (i in 0 until 6) {
        if (i != 0) sb.append(':')
        val b = u8(p, start + i)
        sb.append(((b and 0xF0) shr 4).toString(16).uppercase())
        sb.append((b and 0x0F).toString(16).uppercase())
    }
    return sb.toString()
}

/** Read a single byte as a boolean, like BinaryReader.ReadBoolean. */
internal fun readBool(p: ByteArray, i: Int): Boolean = u8(p, i) != 0