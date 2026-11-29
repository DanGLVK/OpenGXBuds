package com.galaxybuds.client.core

class InvalidPacketException(
    val errorCode: ErrorCode,
    message: String? = null,
    val draft: SppMessage? = null,
) : Exception(message) {
    enum class ErrorCode {
        Som, Eom, Checksum, SizeMismatch, TooSmall, OutOfRange, Overflow
    }
}