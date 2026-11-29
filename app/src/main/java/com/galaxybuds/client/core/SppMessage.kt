package com.galaxybuds.client.core

import com.galaxybuds.client.device.DeviceSpecHelper
import com.galaxybuds.client.device.Features
import java.io.ByteArrayOutputStream

/**
 * SPP message frame.
 *
 * Frame layout (non-legacy headers):
 * [SOM 1B][size 2B][msgId 1B][payload N][crc16 2B][EOM 1B]
 *
 * Optimizations over original:
 * - [encode] uses [ByteArrayOutputStream] (no boxed Byte allocations)
 * - [totalPacketSize] is cached
 * - [decodeRawChunk] takes a raw [ByteArray]+length, returns [ChunkResult]
 *   so the caller can compact the buffer in-place (no subList/toByteArray per iteration)
 * - [MsgId.from] is now O(1) via lookup table (see SppConstants)
 */
class SppMessage(
    var id: MsgId = MsgId.UNKNOWN_0,
    var type: MsgType = MsgType.Request,
    var payload: ByteArray = byteArrayOf(),
    model: Models? = null,
) {
    var isFragment: Boolean = false
    var crc16: Int = 0

    /** Size field value as parsed/encoded in the frame header (includes msgId + crc). */
    internal var sizeRaw: Int = 1 + payload.size + 2

    val size: Int get() = sizeRaw

    private var _cachedTotalPacketSize: Int = -1

    /**
     * Exact on-wire frame length, matching [encode] byte for byte:
     * SOM(1) + header(2) + id(1) + payload(N) + crc16(2) + EOM(1) = N + 7.
     *
     * Both header variants occupy 2 bytes (legacy writes type+size, modern writes
     * a 16-bit size field), so the total does not depend on the model.
     *
     * This used to return `payload.size + 9` for modern models, overshooting the
     * real length by 2. [decodeRawChunk] advances by this value, so every second
     * message arriving in the same read was misaligned and discarded.
     */
    val totalPacketSize: Int get() {
        if (_cachedTotalPacketSize >= 0) return _cachedTotalPacketSize
        val v = payload.size + FRAME_OVERHEAD
        _cachedTotalPacketSize = v
        return v
    }

    val model: Models
        get() = _model ?: throw IllegalStateException("No model set for this message")
    private val _model: Models? = model

    fun encode(alternative: Boolean = false): ByteArray {
        val spec = DeviceSpecHelper.findByModel(model)
            ?: throw IllegalStateException("No spec for ${model}")
        val som = if (alternative) MsgConstants.SMEP_SOM else spec.startOfMessage
        val eom = if (alternative) MsgConstants.SMEP_EOM else spec.endOfMessage

        val totalSize = payload.size + FRAME_OVERHEAD
        val out = ByteArrayOutputStream(totalSize)

        out.write(som)

        if (spec.supports(Features.SppLegacyMessageHeader)) {
            out.write(type.v)
            out.write(size)
        } else {
            var header = size
            if (isFragment) header = header or (1 shl 13)
            if (type == MsgType.Response) header = header or (1 shl 12)
            out.write(header and 0xFF)
            out.write((header shr 8) and 0xFF)
        }

        out.write(id.v)
        out.write(payload)

        val crc = Crc16.crc16Ccitt(id.v, payload)
        out.write(crc and 0xFF)
        out.write((crc shr 8) and 0xFF)

        out.write(eom)
        return out.toByteArray()
    }

    override fun toString(): String =
        "SppMessage[MessageID=$id, PayloadSize=$size, Type=${if (isFragment) "Fragment/" else ""}$type, " +
            "CRC16=$crc16, Payload={${payload.toHex()}}]"

    // ------------------------------------------------------------------
    //  Decode
    // ------------------------------------------------------------------

    companion object {
        /** SOM(1) + header(2) + id(1) + crc16(2) + EOM(1). */
        const val FRAME_OVERHEAD = 7

        data class ChunkResult(
            val messages: List<SppMessage>,
            val bytesConsumed: Int,
        )

        /**
         * Decodes a single message from [raw] starting at [offset].
         * Returns the decoded message; caller reads [totalPacketSize] to know how many bytes were consumed.
         *
         * The [offset] overload lets [decodeRawChunk] walk a shared buffer without
         * allocating a per-message slice.
         */
        fun decode(raw: ByteArray, rawLen: Int, model: Models, alternative: Boolean = false): SppMessage =
            decode(raw, rawLen, 0, model, alternative)

        fun decode(
            raw: ByteArray,
            rawLen: Int,
            offset0: Int,
            model: Models,
            alternative: Boolean = false,
        ): SppMessage {
            val spec = DeviceSpecHelper.findByModel(model)
                ?: throw IllegalStateException("No spec for $model")
            val som = if (alternative) MsgConstants.SMEP_SOM else spec.startOfMessage
            val eom = if (alternative) MsgConstants.SMEP_EOM else spec.endOfMessage

            val avail = rawLen - offset0
            if (avail < 6)
                throw InvalidPacketException(InvalidPacketException.ErrorCode.TooSmall, "At least 6 bytes required")
            if ((raw[offset0].toInt() and 0xFF) != som)
                throw InvalidPacketException(InvalidPacketException.ErrorCode.Som, "Invalid SOM byte")

            val draft = SppMessage(model = model)
            var offset = offset0 + 1

            if (!alternative && spec.supports(Features.SppLegacyMessageHeader)) {
                draft.type = if (raw[offset++].toInt() == 0) MsgType.Request else MsgType.Response
                draft.sizeRaw = raw[offset++].toInt() and 0xFF
            } else {
                val header = (raw[offset].toInt() and 0xFF) or ((raw[offset + 1].toInt() and 0xFF) shl 8)
                offset += 2
                draft.isFragment = (header and 0x2000) != 0
                // FIX: bit 0x1000 set → Response (consistent with encode path)
                draft.type = if ((header and 0x1000) != 0) MsgType.Response else MsgType.Request
                draft.sizeRaw = header and 0x3FF
            }

            val expectedTotalSize = offset + draft.sizeRaw + 1
            if (rawLen < expectedTotalSize)
                throw InvalidPacketException(InvalidPacketException.ErrorCode.TooSmall, "Packet incomplete: expected $expectedTotalSize, got $rawLen")

            draft.id = MsgId.from(raw[offset].toInt() and 0xFF) // O(1) via lookup table
            offset += 1

            var headerSize = draft.sizeRaw
            var payloadSize = headerSize - 3
            if (payloadSize < 0) {
                payloadSize = 0
                headerSize = 3
            }

            val payload = ByteArray(payloadSize)
            val crcData = ByteArray(headerSize)
            crcData[0] = raw[offset - 1]

            for (i in 0 until payloadSize) {
                payload[i] = raw[offset + i]
                crcData[i + 1] = raw[offset + i]
            }
            offset += payloadSize

            val crc1 = raw[offset].toInt() and 0xFF
            val crc2 = raw[offset + 1].toInt() and 0xFF
            crcData[headerSize - 2] = crc2.toByte()
            crcData[headerSize - 1] = crc1.toByte()
            offset += 2

            draft.payload = payload
            draft.crc16 = Crc16.crc16Ccitt(crcData)

            if (headerSize != draft.sizeRaw)
                throw InvalidPacketException(InvalidPacketException.ErrorCode.SizeMismatch, "Invalid size")
            if (draft.crc16 != 0)
                throw InvalidPacketException(InvalidPacketException.ErrorCode.Checksum, "Invalid checksum")
            if (offset >= rawLen || (raw[offset].toInt() and 0xFF) != eom)
                throw InvalidPacketException(InvalidPacketException.ErrorCode.Eom, "Invalid EOM byte")

            return draft
        }

        /**
         * Decodes as many complete messages as possible from a primitive byte buffer.
         *
         * @param data  the buffer (valid bytes are at index 0..[len))
         * @param len   number of valid bytes in [data]
         * @param model the target earbud model
         * @return [ChunkResult] — caller must shift data[bytesConsumed..len) to front.
         *
         * Decoding happens in place at the current offset, so the only
         * allocations are the messages themselves.
         */
        fun decodeRawChunk(
            data: ByteArray,
            len: Int,
            model: Models,
            alternative: Boolean = false,
        ): ChunkResult {
            val spec = DeviceSpecHelper.findByModel(model) ?: return ChunkResult(emptyList(), 0)
            val som = if (alternative) MsgConstants.SMEP_SOM else spec.startOfMessage
            val messages = mutableListOf<SppMessage>()
            var failCount = 0
            var pos = 0

            while (pos < len) {
                val remaining = len - pos
                if (remaining < 6) break // can't possibly be a valid packet

                var msgSize = 0
                try {
                    // Decoded in place at `pos`: no per-message slice allocation.
                    val msg = decode(data, len, pos, model, alternative)
                    msgSize = msg.totalPacketSize
                    messages.add(msg)
                } catch (e: InvalidPacketException) {
                    if (e.errorCode == InvalidPacketException.ErrorCode.TooSmall) {
                        break // need more data
                    }

                    // Scan for next SOM in-place (no allocation)
                    var somIndex = -1
                    for (i in (pos + 1) until len) {
                        if ((data[i].toInt() and 0xFF) == som) {
                            somIndex = i
                            break
                        }
                    }
                    if (somIndex < 0) {
                        // No SOM anywhere ahead in this chunk: the remaining
                        // bytes can never decode, so consume them all instead
                        // of leaving the stream buffer to grow without bound.
                        pos = len
                        break
                    }
                    if (failCount > 5) break
                    msgSize = somIndex - pos
                    failCount++
                }

                if (msgSize <= 0) break
                pos += msgSize
            }

            return ChunkResult(messages, pos.coerceIn(0, len))
        }
    }
}
