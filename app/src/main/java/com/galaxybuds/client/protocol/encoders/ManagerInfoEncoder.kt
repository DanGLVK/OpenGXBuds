package com.galaxybuds.client.protocol.encoders

import com.galaxybuds.client.core.ClientDeviceType
import com.galaxybuds.client.core.MsgId
import com.galaxybuds.client.core.MsgType
import com.galaxybuds.client.core.SppMessage

/** Ported from ManagerInfoEncoder.cs. */
class ManagerInfoEncoder : BaseMessageEncoder() {
    var type: ClientDeviceType = ClientDeviceType.Samsung
    var androidSdkVersion: Int = 34

    override fun encode(): SppMessage {
        return SppMessage(
            MsgId.MANAGER_INFO, MsgType.Request,
            byteArrayOf(
                1,
                (if (type == ClientDeviceType.Samsung) 1 else 2).toByte(),
                androidSdkVersion.toByte(),
            ),
            targetModel,
        )
    }
}