package com.galaxybuds.client.protocol.encoders

import com.galaxybuds.client.core.MsgId
import com.galaxybuds.client.core.MsgType
import com.galaxybuds.client.core.SppMessage

/** Ported from HiddenCmdDataEncoder.cs. */
class HiddenCmdDataEncoder : BaseMessageEncoder() {
    var commandId: String = "0000"
    var parameter: String? = null

    override fun encode(): SppMessage {
        // Special case: DID_SET doesn't use null bytes
        val shouldAddNull = !commandId.equals("00AD", ignoreCase = true)

        val command = ArrayList<Byte>()
        commandId.toByteArray(Charsets.US_ASCII).forEach { command.add(it) }
        if (!parameter.isNullOrEmpty()) {
            if (shouldAddNull)
                command.add(0x00)
            parameter!!.toByteArray(Charsets.US_ASCII).forEach { command.add(it) }
            if (shouldAddNull)
                command.add(0x00)
        }

        return SppMessage(MsgId.HIDDEN_CMD_DATA, MsgType.Request, command.toByteArray(), targetModel)
    }
}