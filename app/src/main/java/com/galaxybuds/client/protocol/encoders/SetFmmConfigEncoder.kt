package com.galaxybuds.client.protocol.encoders

import android.util.Base64
import com.galaxybuds.client.core.MsgId
import com.galaxybuds.client.core.MsgType
import com.galaxybuds.client.core.SppMessage

/** Ported from SetFmmConfigEncoder.cs. */
class SetFmmConfigEncoder : BaseMessageEncoder() {
    var revision: Byte = 0
    var updateLeft: Boolean = false
    var updateRight: Boolean = false

    var leftFindingSupport: Boolean? = null
    var leftE2E: Boolean? = null
    var leftSecretKey: String? = null
    var leftMaxN: Int = -1
    var leftRegion: Byte = 0xFF.toByte()
    var leftFmmToken: String? = null
    var leftIv: String? = null
    var leftLostmodeState: Boolean? = null
    var leftLostmodePrefix: String? = null
    var leftLostmodeLink: String? = null

    var rightFindingSupport: Boolean? = null
    var rightE2E: Boolean? = null
    var rightSecretKey: String? = null
    var rightMaxN: Int = -1
    var rightRegion: Byte = 0xFF.toByte()
    var rightFmmToken: String? = null
    var rightIv: String? = null
    var rightLostmodeState: Boolean? = null
    var rightLostmodePrefix: String? = null
    var rightLostmodeLink: String? = null

    override fun encode(): SppMessage {
        val stream = ArrayList<Byte>()

        stream.add(revision)
        stream.add((((if (updateLeft) 1 else 0) shl 4) or (if (updateRight) 1 else 0)).toByte())

        if (updateLeft) {
            try {
                writeSide(
                    stream,
                    FmmSide(
                        findingSupport = leftFindingSupport,
                        e2e = leftE2E,
                        secretKey = leftSecretKey,
                        maxN = leftMaxN,
                        region = leftRegion,
                        fmmToken = leftFmmToken,
                        iv = leftIv,
                        lostmodeState = leftLostmodeState,
                        lostmodePrefix = leftLostmodePrefix,
                        lostmodeLink = leftLostmodeLink,
                    ),
                )
            } catch (e: Exception) {
                android.util.Log.e(TAG, "Failed to serialize SET_FMM_CONFIG for left earbud", e)
            }
        }

        if (updateRight) {
            writeSide(
                stream,
                FmmSide(
                    findingSupport = rightFindingSupport,
                    e2e = rightE2E,
                    secretKey = rightSecretKey,
                    maxN = rightMaxN,
                    region = rightRegion,
                    fmmToken = rightFmmToken,
                    iv = rightIv,
                    lostmodeState = rightLostmodeState,
                    lostmodePrefix = rightLostmodePrefix,
                    lostmodeLink = rightLostmodeLink,
                ),
            )
        }

        return SppMessage(MsgId.SET_FMM_CONFIG, MsgType.Request, stream.toByteArray(), targetModel)
    }

    private data class FmmSide(
        val findingSupport: Boolean?,
        val e2e: Boolean?,
        val secretKey: String?,
        val maxN: Int,
        val region: Byte,
        val fmmToken: String?,
        val iv: String?,
        val lostmodeState: Boolean?,
        val lostmodePrefix: String?,
        val lostmodeLink: String?,
    )

    private fun writeSide(stream: ArrayList<Byte>, side: FmmSide) {
        stream.add(toByte(side.findingSupport))
        stream.add(toByte(side.e2e))

        var secretKey = ByteArray(16) { 0xFF.toByte() }
        if (!side.secretKey.isNullOrEmpty())
            secretKey = Base64.decode(side.secretKey, Base64.DEFAULT)
        val secretKeyBytes = secretKey
        for (b in if (revision < 3) secretKeyBytes else makeXor(secretKeyBytes)) stream.add(b)
        if (side.maxN != -1) addIntLe(stream, side.maxN) else addIntLe(stream, 0)
        stream.add(side.region)

        var token = ByteArray(31) { 0xFF.toByte() }
        if (!side.fmmToken.isNullOrEmpty()) {
            val raw = Base64.decode(side.fmmToken, Base64.DEFAULT)
            System.arraycopy(raw, 0, token, 0, minOf(raw.size, 31))
        }

        if (revision < 2) {
            stream.add(minOf(token.size, 26).toByte())
            token.copyOfRange(0, minOf(token.size, 26)).forEach { stream.add(it) }
        } else {
            stream.add(if (side.fmmToken.isNullOrEmpty()) 0xFF.toByte() else minOf(token.size, 31).toByte())
            token.copyOfRange(0, minOf(token.size, 31)).forEach { stream.add(it) }

            var ivBytes = ByteArray(16) { 0xFF.toByte() }
            if (!side.iv.isNullOrEmpty())
                ivBytes = Base64.decode(side.iv, Base64.DEFAULT)

            if (revision < 3) {
                for (b in ivBytes) stream.add(b)
            } else {
                for (b in makeXor(ivBytes)) stream.add(b)

                if (revision > 3) {
                    stream.add(toByte(side.lostmodeState))

                    var lostModePrefix = ByteArray(42) { 0xFF.toByte() }
                    if (!side.lostmodePrefix.isNullOrEmpty())
                        lostModePrefix = Base64.decode(side.lostmodePrefix, Base64.DEFAULT)
                    stream.add(
                        if (side.lostmodePrefix.isNullOrEmpty()) 0xFF.toByte()
                        else minOf(lostModePrefix.size, 42).toByte(),
                    )
                    lostModePrefix.copyOfRange(0, minOf(lostModePrefix.size, 42)).forEach { stream.add(it) }

                    var lostModeLink = ByteArray(120) { 0xFF.toByte() }
                    if (!side.lostmodeLink.isNullOrEmpty())
                        lostModeLink = Base64.decode(side.lostmodeLink, Base64.DEFAULT)
                    stream.add(
                        if (side.lostmodeLink.isNullOrEmpty()) 0xFF.toByte()
                        else minOf(lostModeLink.size, 120).toByte(),
                    )
                    lostModeLink.copyOfRange(0, minOf(lostModeLink.size, 120)).forEach { stream.add(it) }
                }
            }
        }
    }

    private fun makeXor(input: ByteArray): ByteArray =
        ByteArray(input.size) { (input[it].toInt() xor 0xFD).toByte() }

    private fun toByte(b: Boolean?): Byte = when (b) {
        null -> 0xFF.toByte()
        true -> 1
        false -> 0
    }

    private fun addIntLe(stream: ArrayList<Byte>, value: Int) {
        stream.add(value.toByte())
        stream.add((value shr 8).toByte())
        stream.add((value shr 16).toByte())
        stream.add((value shr 24).toByte())
    }

    companion object {
        private const val TAG = "SetFmmConfigEncoder"
    }
}