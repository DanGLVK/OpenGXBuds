package com.galaxybuds.client.protocol.encoders

import com.galaxybuds.client.core.MsgId
import com.galaxybuds.client.core.MsgType
import com.galaxybuds.client.core.SppMessage

/** Ported from LogCoredumpDataEncoder.cs. */
class LogCoredumpDataEncoder : BaseMessageEncoder() {
    var offset: Int = 0
    var size: Int = 0

    override fun encode(): SppMessage {
        val bytes = intLe(offset) + intLe(size)
        return SppMessage(MsgId.LOG_COREDUMP_DATA, MsgType.Request, bytes, targetModel)
    }

    private fun intLe(value: Int): ByteArray = byteArrayOf(
        value.toByte(),
        (value shr 8).toByte(),
        (value shr 16).toByte(),
        (value shr 24).toByte(),
    )
}