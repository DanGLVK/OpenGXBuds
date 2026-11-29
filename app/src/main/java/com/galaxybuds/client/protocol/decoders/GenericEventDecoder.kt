package com.galaxybuds.client.protocol.decoders

import com.galaxybuds.client.core.MsgId
import com.galaxybuds.client.core.Models
import com.galaxybuds.client.core.SppMessage
import com.galaxybuds.client.protocol.DeviceEvent

/** DEBUG_EVENT (0xF2). Ported 1:1 from GenericEventDecoder.cs. */
class GenericEventDecoder(
    override val targetModel: Models,
    val device: Devices,
    val timestampMillis: Long,
    val eventRawId: Int,
    val eventId: EventIds,
    val messageType: Int,
    val eventData: ByteArray,
) : DeviceEvent {
    override val sourceId: MsgId = MsgId.DEBUG_EVENT

    enum class Devices(val v: Int) { L(0), R(1) }

    @Suppress("InconsistentNaming")
    enum class EventIds(val v: Int) {
        UNKNOWN(0),
        EARBUD_STATUS(1),
        EARBUD_GTIME(16),
        CRADLE_INFO(17),
        BATTERY_INFO(18),
        BRDG_CONGESTED_RELEASE(82),
        FOTA_BINARY_UPDATE(145),
        FOTA_HOME_BINARY_UPDATE(146),
        FOTA_ROLE_CHANGE_FAILED_A(147),
        FOTA_ROLE_CHANGE_FAILED_B(148),
        FOTA_UPDATE_MGR_API_OPEN(149),
        FOTA_UPDATE_MGR_API_ABORT(150),
        FOTA_UPDATE_MGR_API_CLOSE(151),
        FOTA_UPDATE_MGR_INVALID_EVT(152),
        FOTA_EARBUDSTATE_AT_USER_ABORT(153),
        SH_AMBIENT_EVT(176),
        SH_AMBIENT_INVALID_WEAR_STATE(177),
        SH_WEAR_STATE_CHANGED(178),
        SESSION_VOLUME(179),
        FOTA2_NONE(47872),
        FOTA2_FSM_CHANGED(47873),
        FOTA2_DOWNLOAD_ABORT(47874),
        FOTA2_DOWNLOAD_ABORTED(47875),
        FOTA2_DOWNLOAD_COMMIT(47876),
        FOTA2_DOWNLOAD_COMMITED(47877),
        FOTA2_DOWNLOAD_FINISH(47878),
        FOTA2_DOWNLOAD_TIMEOUT(47879),
        FOTA2_DOWNLOAD_TIMEOUT_CB(47880),
    }

    companion object {
        fun parse(msg: SppMessage): GenericEventDecoder {
            val p = msg.payload
            val device = if (u8(p, 0).toChar() == 'L') Devices.L else Devices.R
            val timestamp = u32le(p, 1)
            val eventRawId = u8(p, 5)
            val eventId = EventIds.entries.firstOrNull { it.v == eventRawId } ?: EventIds.UNKNOWN
            val messageType = u8(p, 6)
            val eventData = try {
                if (p.size >= 7) p.copyOfRange(7, p.size) else byteArrayOf()
            } catch (e: Exception) {
                byteArrayOf()
            }
            return GenericEventDecoder(msg.model, device, timestamp, eventRawId, eventId, messageType, eventData)
        }
    }
}