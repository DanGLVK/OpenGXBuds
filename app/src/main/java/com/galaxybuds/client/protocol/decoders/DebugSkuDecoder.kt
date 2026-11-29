package com.galaxybuds.client.protocol.decoders

import com.galaxybuds.client.core.MsgId
import com.galaxybuds.client.core.Models
import com.galaxybuds.client.core.SppMessage
import com.galaxybuds.client.protocol.DeviceEvent

/** DEBUG_SKU (0x22). Ported 1:1 from DebugSkuDecoder.cs. */
class DebugSkuDecoder(
    override val targetModel: Models,
    val leftSku: String?,
    val rightSku: String?,
) : DeviceEvent {
    override val sourceId: MsgId = MsgId.DEBUG_SKU

    companion object {
        fun parse(msg: SppMessage): DebugSkuDecoder {
            val p = msg.payload
            var leftSku: String? = null
            if (p.size >= 14) {
                leftSku = utf8(p, 0, 14)
            }
            var rightSku: String? = null
            if (p.size >= 14 * 2) {
                rightSku = utf8(p, 14, 14)
            }
            return DebugSkuDecoder(msg.model, leftSku, rightSku)
        }
    }

    fun modelFromSku(): Models? {
        val build = leftSku ?: rightSku ?: return null
        for (model in Models.entries.reversed()) {
            val pattern = model.fwPattern
            if (pattern.isEmpty()) continue
            if (model != Models.NULL && build.contains(pattern)) return model
        }
        return null
    }
}