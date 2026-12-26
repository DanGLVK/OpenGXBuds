package com.galaxybuds.client.core

/**
 * SMEP ("alternative mode") framing used for configuration properties that
 * the regular SPP session does not expose. Rename is the relevant one: the
 * earbuds accept it over Uuids.SMEP_SPP, not the normal SPP UUID.
 *
 * Ported from upstream GalaxyBudsClient's SppAlternativeMessage and
 * RenamePageViewModel.
 */
object SmepProtocol {
    const val SUPPORTED_FEATURES = 256
    const val FEATURE_CHANGE_DEVICE_NAME = 281
    const val ALL_CURRENT_STATES = 512
    const val STATE_CURRENT_NAME = 550
    const val CMD_PERSONALIZED_NAME_TIMESTAMP = 775
    const val CMD_PERSONALIZED_NAME_VALUE = 776
    const val PERSONALIZED_NAME_WRITE = 196

    data class Property(val type: Int, val value: ByteArray)

    data class AltMessage(
        val id: Int,
        val type: MsgType,
        val payload: ByteArray,
    )

    data class RenameInfo(val currentName: String, val maxBytes: Int)

    /** Unwraps the UNK_SPP_ALT envelope into the inner alternative message. */
    fun unwrap(message: SppMessage): AltMessage? {
        if (message.id != MsgId.UNK_SPP_ALT || message.payload.isEmpty()) return null
        val inner = ByteArray(message.payload.size - 1)
        System.arraycopy(message.payload, 1, inner, 0, inner.size)
        return AltMessage(message.payload[0].toInt() and 0xFF, message.type, inner)
    }

    private fun frame(
        id: Int,
        payload: ByteArray,
        model: Models,
        type: MsgType = MsgType.Request,
    ): ByteArray {
        val body = ByteArray(payload.size + 1)
        body[0] = id.toByte()
        System.arraycopy(payload, 0, body, 1, payload.size)
        return SppMessage(MsgId.UNK_SPP_ALT, type, body, model).encode(alternative = true)
    }

    fun readPropertyFrame(property: Int, model: Models): ByteArray =
        frame(MsgId.READ_PROPERTY.v, byteArrayOf(property.toByte(), (property shr 8).toByte()), model)

    fun encodeProperty(type: Int, value: ByteArray): ByteArray {
        require(value.size <= 255) { "SMEP property value too large" }
        val out = ByteArray(value.size + 3)
        out[0] = type.toByte()
        out[1] = (type shr 8).toByte()
        out[2] = value.size.toByte()
        System.arraycopy(value, 0, out, 3, value.size)
        return out
    }

    /**
     * Matches Samsung's Bluetooth APEX (DeviceManager.changeName): both TLVs
     * carry a two-byte dummy prefix, the timestamp is an 8-byte big-endian
     * Unix millisecond value, and the name is UTF-8.
     */
    fun encodeRenameProperties(name: String, unixMillis: Long): ByteArray {
        val timestamp = ByteArray(10)
        for (i in 0 until 8) {
            timestamp[2 + i] = ((unixMillis shr (8 * (7 - i))) and 0xFF).toByte()
        }
        val nameBytes = name.toByteArray(Charsets.UTF_8)
        val value = ByteArray(nameBytes.size + 2)
        System.arraycopy(nameBytes, 0, value, 2, nameBytes.size)
        return encodeProperty(CMD_PERSONALIZED_NAME_TIMESTAMP, timestamp) +
            encodeProperty(CMD_PERSONALIZED_NAME_VALUE, value)
    }

    fun renameFrame(name: String, unixMillis: Long, model: Models): ByteArray =
        frame(
            MsgId.WRITE_PROPERTY.v,
            encodeRenameProperties(name, unixMillis),
            model,
        )

    fun decodeProperties(payload: ByteArray, offset: Int = 0): List<Property> {
        val result = mutableListOf<Property>()
        var i = offset
        while (i + 3 <= payload.size) {
            val type = (payload[i].toInt() and 0xFF) or ((payload[i + 1].toInt() and 0xFF) shl 8)
            val size = payload[i + 2].toInt() and 0xFF
            if (i + 3 + size > payload.size) {
                // Some firmware claims a larger value than the frame contains
                // (upstream clamps this for EIR manufacturer data). Keep what is
                // actually present instead of indexing past the payload.
                val available = payload.size - i - 3
                if (available <= 0) break
                result.add(Property(type, payload.copyOfRange(i + 3, payload.size)))
                break
            }
            result.add(Property(type, payload.copyOfRange(i + 3, i + 3 + size)))
            i += 3 + size
        }
        return result
    }

    fun decodeReadProperty(alt: AltMessage): Pair<Int, List<Property>>? {
        if (alt.id != MsgId.READ_PROPERTY.v || alt.payload.size < 2) return null
        val type = (alt.payload[0].toInt() and 0xFF) or ((alt.payload[1].toInt() and 0xFF) shl 8)
        return type to decodeProperties(alt.payload, 2)
    }

    fun renameInfoFrom(features: Pair<Int, List<Property>>, states: Pair<Int, List<Property>>): RenameInfo? {
        if (features.first != SUPPORTED_FEATURES || states.first != ALL_CURRENT_STATES) return null
        val maxBytes = features.second
            .firstOrNull { it.type == FEATURE_CHANGE_DEVICE_NAME }
            ?.value?.firstOrNull()?.let { it.toInt() and 0xFF }
            ?: return null
        val nameProperty = states.second.firstOrNull { it.type == STATE_CURRENT_NAME } ?: return null
        val currentName = nameProperty.value.toString(Charsets.UTF_8)
        return RenameInfo(currentName, maxBytes)
    }

    fun isRenameAck(alt: AltMessage): Boolean {
        if (alt.id != MsgId.UNIVERSAL_MSG_ID_ACKNOWLEDGEMENT.v) return false
        val first = alt.payload.firstOrNull() ?: return false
        return (first.toInt() and 0xFF) == PERSONALIZED_NAME_WRITE
    }

    fun isValidName(name: String, maxBytes: Int): Boolean {
        val bytes = name.toByteArray(Charsets.UTF_8).size
        return name.isNotEmpty() && bytes <= maxBytes
    }
}
