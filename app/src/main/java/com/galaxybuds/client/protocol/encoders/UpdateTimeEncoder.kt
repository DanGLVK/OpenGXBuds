package com.galaxybuds.client.protocol.encoders

import com.galaxybuds.client.core.MsgId
import com.galaxybuds.client.core.MsgType
import com.galaxybuds.client.core.SppMessage
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.TimeZone

/** Ported from UpdateTimeEncoder.cs. */
class UpdateTimeEncoder : BaseMessageEncoder() {
    var timestamp: Long = -1
    var offset: Int = -1

    override fun encode(): SppMessage {
        // Snapshot into locals so a second encode() does not silently reuse,
        // or clobber with defaults, an explicitly configured timestamp/offset.
        val ts = if (timestamp < 0) System.currentTimeMillis() else timestamp
        val off = if (offset < 0) TimeZone.getDefault().rawOffset else offset

        val payload = ByteArray(12)
        val timestampRaw = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN).putLong(ts).array()
        val offsetRaw = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(off).array()
        System.arraycopy(timestampRaw, 0, payload, 0, 8)
        System.arraycopy(offsetRaw, 0, payload, 8, 4)

        return SppMessage(MsgId.UPDATE_TIME, MsgType.Request, payload, targetModel)
    }
}