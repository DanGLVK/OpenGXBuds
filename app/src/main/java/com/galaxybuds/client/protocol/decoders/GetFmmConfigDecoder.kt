package com.galaxybuds.client.protocol.decoders

import com.galaxybuds.client.core.MsgId
import com.galaxybuds.client.core.Models
import com.galaxybuds.client.core.SppMessage
import com.galaxybuds.client.protocol.DeviceEvent
import java.nio.charset.StandardCharsets
import java.util.Base64

/** GET_FMM_CONFIG (0xAD). Ported 1:1 from GetFmmConfigDecoder.cs. */
class GetFmmConfigDecoder(
    override val targetModel: Models,
    val revision: Int,
    val leftFindingSupport: Boolean?,
    val leftE2E: Boolean?,
    val leftSecretKey: String?,
    val leftMaxN: Int?,
    val leftRegion: Int?,
    val leftFmmToken: String?,
    val leftIv: String?,
    val leftSn: String?,
    val leftLostmodeState: Boolean?,
    val leftLostmodePrefix: String?,
    val leftLostmodeLink: String?,
    val rightFindingSupport: Boolean?,
    val rightE2E: Boolean?,
    val rightSecretKey: String?,
    val rightMaxN: Int?,
    val rightRegion: Int?,
    val rightFmmToken: String?,
    val rightIv: String?,
    val rightSn: String?,
    val rightLostmodeState: Boolean?,
    val rightLostmodePrefix: String?,
    val rightLostmodeLink: String?,
) : DeviceEvent {
    override val sourceId: MsgId = MsgId.GET_FMM_CONFIG

    companion object {
        fun parse(msg: SppMessage): GetFmmConfigDecoder {
            val model = msg.model
            val p = msg.payload
            var pos = 0

            val revision = u8(p, pos++)
            val connectionStates = u8(p, pos++)
            val leftConnected = (connectionStates and 0xF0) shr 4 == 1
            val rightConnected = (connectionStates and 0x0F) == 1

            var leftFindingSupport: Boolean? = null
            var leftE2E: Boolean? = null
            var leftSecretKey: String? = null
            var leftMaxN: Int? = null
            var leftRegion: Int? = null
            var leftFmmToken: String? = null
            var leftIv: String? = null
            var leftSn: String? = null
            var leftLostmodeState: Boolean? = null
            var leftLostmodePrefix: String? = null
            var leftLostmodeLink: String? = null

            if (leftConnected) {
                try {
                    leftFindingSupport = toBooleanOrDefault(u8(p, pos++))
                    leftE2E = toBooleanOrDefault(u8(p, pos++))

                    val secretKeyBytes = p.copyOfRangeSafe(pos, pos + 16); pos += 16
                    leftSecretKey = if (revision < 3) {
                        toBase64OrDefault(secretKeyBytes)
                    } else {
                        toBase64OrDefault(makeXor(secretKeyBytes))
                    }

                    val maxN = i32le(p, pos); pos += 4
                    leftMaxN = if (maxN == 0) null else maxN
                    leftRegion = toByteOrDefault(u8(p, pos++))

                    val tokenLength = u8(p, pos++)
                    if (revision < 2) {
                        val tokenBytes = p.copyOfRange(pos, pos + 26); pos += 26
                        leftFmmToken = toStringOrDefault(tokenBytes, tokenLength)
                    } else {
                        val tokenBytes = p.copyOfRange(pos, pos + 31); pos += 31
                        leftFmmToken = toStringOrDefault(tokenBytes, tokenLength)

                        val iv = p.copyOfRange(pos, pos + 16); pos += 16
                        leftIv = if (revision < 3) {
                            toBase64OrDefault(iv)
                        } else {
                            toBase64OrDefault(makeXor(iv))
                        }
                    }

                    leftSn = toStringOrDefault(p.copyOfRange(pos, pos + 11)); pos += 11

                    if (revision > 3) {
                        leftLostmodeState = toBooleanOrDefault(u8(p, pos++))

                        val prefixLength = u8(p, pos++)
                        leftLostmodePrefix = toStringOrDefault(p.copyOfRange(pos, pos + 42), prefixLength); pos += 42

                        val linkLength = u8(p, pos++)
                        leftLostmodeLink = toStringOrDefault(p.copyOfRange(pos, pos + 120), linkLength); pos += 120
                    }
                } catch (e: IndexOutOfBoundsException) {
                    // Stop parsing if the payload ran out
                }
            }

            var rightFindingSupport: Boolean? = null
            var rightE2E: Boolean? = null
            var rightSecretKey: String? = null
            var rightMaxN: Int? = null
            var rightRegion: Int? = null
            var rightFmmToken: String? = null
            var rightIv: String? = null
            var rightSn: String? = null
            var rightLostmodeState: Boolean? = null
            var rightLostmodePrefix: String? = null
            var rightLostmodeLink: String? = null

            if (rightConnected) {
                try {
                    rightFindingSupport = toBooleanOrDefault(u8(p, pos++))
                    rightE2E = toBooleanOrDefault(u8(p, pos++))

                    val secretKeyBytes = p.copyOfRange(pos, pos + 16); pos += 16
                    rightSecretKey = if (revision < 3) {
                        toBase64OrDefault(secretKeyBytes)
                    } else {
                        toBase64OrDefault(makeXor(secretKeyBytes))
                    }

                    val maxN = i32le(p, pos); pos += 4
                    rightMaxN = if (maxN == 0) null else maxN
                    rightRegion = toByteOrDefault(u8(p, pos++))

                    val tokenLength = u8(p, pos++)
                    if (revision < 2) {
                        val tokenBytes = p.copyOfRange(pos, pos + 26); pos += 26
                        rightFmmToken = toStringOrDefault(tokenBytes, tokenLength)
                    } else {
                        val tokenBytes = p.copyOfRange(pos, pos + 31); pos += 31
                        rightFmmToken = toStringOrDefault(tokenBytes, tokenLength)

                        val iv = p.copyOfRange(pos, pos + 16); pos += 16
                        rightIv = if (revision < 3) {
                            toBase64OrDefault(iv)
                        } else {
                            toBase64OrDefault(makeXor(iv))
                        }
                    }

                    rightSn = toStringOrDefault(p.copyOfRange(pos, pos + 11)); pos += 11

                    if (revision > 3) {
                        rightLostmodeState = toBooleanOrDefault(u8(p, pos++))

                        val prefixLength = u8(p, pos++)
                        rightLostmodePrefix = toStringOrDefault(p.copyOfRange(pos, pos + 42), prefixLength); pos += 42

                        val linkLength = u8(p, pos++)
                        rightLostmodeLink = toStringOrDefault(p.copyOfRange(pos, pos + 120), linkLength); pos += 120
                    }
                } catch (e: IndexOutOfBoundsException) {
                    // Stop parsing if the payload ran out
                }
            }

            return GetFmmConfigDecoder(
                targetModel = model,
                revision = revision,
                leftFindingSupport = leftFindingSupport,
                leftE2E = leftE2E,
                leftSecretKey = leftSecretKey,
                leftMaxN = leftMaxN,
                leftRegion = leftRegion,
                leftFmmToken = leftFmmToken,
                leftIv = leftIv,
                leftSn = leftSn,
                leftLostmodeState = leftLostmodeState,
                leftLostmodePrefix = leftLostmodePrefix,
                leftLostmodeLink = leftLostmodeLink,
                rightFindingSupport = rightFindingSupport,
                rightE2E = rightE2E,
                rightSecretKey = rightSecretKey,
                rightMaxN = rightMaxN,
                rightRegion = rightRegion,
                rightFmmToken = rightFmmToken,
                rightIv = rightIv,
                rightSn = rightSn,
                rightLostmodeState = rightLostmodeState,
                rightLostmodePrefix = rightLostmodePrefix,
                rightLostmodeLink = rightLostmodeLink,
            )
        }

        private fun toBooleanOrDefault(b: Int): Boolean? = if (b != 0xFF) b == 1 else null

        private fun toByteOrDefault(b: Int): Int? = if (b != 0xFF) b else null

        private fun toBase64OrDefault(bytes: ByteArray): String? =
            if (bytes.any { it.toInt() and 0xFF != 0xFF }) {
                Base64.getEncoder().encodeToString(bytes)
            } else {
                null
            }

        private fun toStringOrDefault(bytes: ByteArray, length: Int? = null): String? {
            val trimmed = bytes.take(Math.min(length ?: bytes.size, bytes.size)).toByteArray()
            return if (bytes.any { it.toInt() and 0xFF != 0xFF }) {
                String(trimmed, StandardCharsets.UTF_8)
            } else {
                null
            }
        }

        private fun makeXor(input: ByteArray): ByteArray {
            val output = ByteArray(input.size)
            for (i in input.indices) {
                output[i] = ((input[i].toInt() and 0xFF) xor 0xFD).toByte()
            }
            return output
        }

        private fun ByteArray.copyOfRangeSafe(from: Int, until: Int): ByteArray {
            val start = from.coerceIn(0, size)
            val end = until.coerceIn(start, size)
            return copyOfRange(start, end)
        }
    }
}