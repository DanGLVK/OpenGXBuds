package com.galaxybuds.client.protocol

import com.galaxybuds.client.core.MsgId
import com.galaxybuds.client.core.SppMessage
import com.galaxybuds.client.core.TouchOption
import com.galaxybuds.client.protocol.decoders.*
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Routes decoded SPP messages to registered listeners.
 *
 * FIX: Added `remove*Listener` methods to prevent memory leaks.
 * The original had only `add*` methods with no way to unregister,
 * so every screen rotation / navigation cycle leaked listeners.
 */
object SppMessageReceiver {
    private val anyMessageDecoded = CopyOnWriteArrayList<(DeviceEvent) -> Unit>()
    private val acknowledgementResponses = CopyOnWriteArrayList<(AcknowledgementDecoder) -> Unit>()
    private val meteringReportResponses = CopyOnWriteArrayList<(MeteringReportDecoder) -> Unit>()
    private val usageReportResponses = CopyOnWriteArrayList<(UsageReportDecoder) -> Unit>()
    private val usage2ReportResponses = CopyOnWriteArrayList<(Usage2ReportDecoder) -> Unit>()
    private val getFmmConfigResponses = CopyOnWriteArrayList<(GetFmmConfigDecoder) -> Unit>()
    private val setFmmConfigResponses = CopyOnWriteArrayList<(Byte) -> Unit>()
    private val resetResponses = CopyOnWriteArrayList<(Int) -> Unit>()
    private val batteryTypeResponses = CopyOnWriteArrayList<(BatteryTypeDecoder) -> Unit>()
    private val ambientEnabledUpdateResponses = CopyOnWriteArrayList<(Boolean) -> Unit>()
    private val ancEnabledUpdateResponses = CopyOnWriteArrayList<(Boolean) -> Unit>()
    private val noiseControlUpdateResponses = CopyOnWriteArrayList<(NoiseControlUpdateDecoder) -> Unit>()
    private val buildStringResponses = CopyOnWriteArrayList<(String) -> Unit>()
    private val versionInfoResponses = CopyOnWriteArrayList<(DebugModeVersionDecoder) -> Unit>()
    private val getAllDataResponses = CopyOnWriteArrayList<(DebugGetAllDataDecoder) -> Unit>()
    private val serialNumberResponses = CopyOnWriteArrayList<(DebugSerialNumberDecoder) -> Unit>()
    private val cradleSerialNumberResponses = CopyOnWriteArrayList<(CradleSerialNumberDecoder) -> Unit>()
    private val selfTestResponses = CopyOnWriteArrayList<(SelfTestDecoder) -> Unit>()
    private val otherOptionResponses = CopyOnWriteArrayList<(TouchOption?) -> Unit>()
    private val extendedStatusUpdateListeners = CopyOnWriteArrayList<(ExtendedStatusUpdateEvent) -> Unit>()
    private val baseUpdateListeners = CopyOnWriteArrayList<(DeviceEvent) -> Unit>()
    private val statusUpdateListeners = CopyOnWriteArrayList<(StatusUpdateEvent) -> Unit>()
    private val muteUpdateListeners = CopyOnWriteArrayList<(MuteUpdateDecoder) -> Unit>()
    private val findMyGearStoppedListeners = CopyOnWriteArrayList<() -> Unit>()
    private val fitTestListeners = CopyOnWriteArrayList<(FitTestDecoder) -> Unit>()
    private val debugSkuListeners = CopyOnWriteArrayList<(DebugSkuDecoder) -> Unit>()
    private val hiddenCmdDataListeners = CopyOnWriteArrayList<(HiddenCmdDataDecoder) -> Unit>()

    @Volatile
    var onDeviceColorReceived: ((Int) -> Unit)? = null

    fun onMessageReceived(msg: SppMessage) {
        dispatchEventByMessage(msg)
        val decoder = msg.createDecoder() ?: return
        dispatchEventByDecoder(decoder)
    }

    private fun dispatchEventByMessage(msg: SppMessage) {
        if (msg.id == MsgId.FIND_MY_EARBUDS_STOP) {
            findMyGearStoppedListeners.forEach { it() }
        }
    }

    private fun dispatchEventByDecoder(event: DeviceEvent) {
        anyMessageDecoded.forEach { it(event) }

        when (event) {
            is AcknowledgementDecoder -> acknowledgementResponses.forEach { it(event) }
            is GetFmmConfigDecoder -> getFmmConfigResponses.forEach { it(event) }
            is SetFmmConfigDecoder -> setFmmConfigResponses.forEach { it(event.response.toByte()) }
            is UsageReportDecoder -> usageReportResponses.forEach { it(event) }
            is Usage2ReportDecoder -> usage2ReportResponses.forEach { it(event) }
            is MeteringReportDecoder -> meteringReportResponses.forEach { it(event) }
            is ResetResponseDecoder -> resetResponses.forEach { it(event.resultCode) }
            is BatteryTypeDecoder -> batteryTypeResponses.forEach { it(event) }
            is AmbientModeUpdateDecoder -> ambientEnabledUpdateResponses.forEach { it(event.enabled) }
            is DebugBuildInfoDecoder -> buildStringResponses.forEach { it(event.buildString ?: "null") }
            is DebugModeVersionDecoder -> versionInfoResponses.forEach { it(event) }
            is DebugGetAllDataDecoder -> getAllDataResponses.forEach { it(event) }
            is DebugSerialNumberDecoder -> serialNumberResponses.forEach { it(event) }
            is CradleSerialNumberDecoder -> cradleSerialNumberResponses.forEach { it(event) }
            is ExtendedStatusUpdateEvent -> {
                baseUpdateListeners.forEach { it(event) }
                extendedStatusUpdateListeners.forEach { it(event) }
            }
            is FitTestDecoder -> fitTestListeners.forEach { it(event) }
            is SelfTestDecoder -> selfTestResponses.forEach { it(event) }
            is SetOtherOptionDecoder -> otherOptionResponses.forEach { it(event.optionType) }
            is StatusUpdateEvent -> {
                statusUpdateListeners.forEach { it(event) }
                baseUpdateListeners.forEach { it(event) }
            }
            is MuteUpdateDecoder -> muteUpdateListeners.forEach { it(event) }
            is NoiseReductionModeUpdateDecoder -> ancEnabledUpdateResponses.forEach { it(event.enabled) }
            is NoiseControlUpdateDecoder -> noiseControlUpdateResponses.forEach { it(event) }
            is DebugSkuDecoder -> debugSkuListeners.forEach { it(event) }
            is HiddenCmdDataDecoder -> hiddenCmdDataListeners.forEach { it(event) }
            else -> {}
        }
    }

    // ==================== ADD LISTENERS ====================

    fun addAnyMessageListener(listener: (DeviceEvent) -> Unit) { anyMessageDecoded.add(listener) }
    fun addAcknowledgementListener(listener: (AcknowledgementDecoder) -> Unit) { acknowledgementResponses.add(listener) }
    fun addMeteringReportListener(listener: (MeteringReportDecoder) -> Unit) { meteringReportResponses.add(listener) }
    fun addUsageReportListener(listener: (UsageReportDecoder) -> Unit) { usageReportResponses.add(listener) }
    fun addUsage2ReportListener(listener: (Usage2ReportDecoder) -> Unit) { usage2ReportResponses.add(listener) }
    fun addGetFmmConfigListener(listener: (GetFmmConfigDecoder) -> Unit) { getFmmConfigResponses.add(listener) }
    fun addSetFmmConfigListener(listener: (Byte) -> Unit) { setFmmConfigResponses.add(listener) }
    fun addResetListener(listener: (Int) -> Unit) { resetResponses.add(listener) }
    fun addBatteryTypeListener(listener: (BatteryTypeDecoder) -> Unit) { batteryTypeResponses.add(listener) }
    fun addAmbientEnabledUpdateListener(listener: (Boolean) -> Unit) { ambientEnabledUpdateResponses.add(listener) }
    fun addAncEnabledUpdateListener(listener: (Boolean) -> Unit) { ancEnabledUpdateResponses.add(listener) }
    fun addNoiseControlUpdateListener(listener: (NoiseControlUpdateDecoder) -> Unit) { noiseControlUpdateResponses.add(listener) }
    fun addBuildStringListener(listener: (String) -> Unit) { buildStringResponses.add(listener) }
    fun addVersionInfoListener(listener: (DebugModeVersionDecoder) -> Unit) { versionInfoResponses.add(listener) }
    fun addGetAllDataListener(listener: (DebugGetAllDataDecoder) -> Unit) { getAllDataResponses.add(listener) }
    fun addSerialNumberListener(listener: (DebugSerialNumberDecoder) -> Unit) { serialNumberResponses.add(listener) }
    fun addCradleSerialNumberListener(listener: (CradleSerialNumberDecoder) -> Unit) { cradleSerialNumberResponses.add(listener) }
    fun addSelfTestListener(listener: (SelfTestDecoder) -> Unit) { selfTestResponses.add(listener) }
    fun addOtherOptionListener(listener: (TouchOption?) -> Unit) { otherOptionResponses.add(listener) }
    fun addExtendedStatusUpdateListener(listener: (ExtendedStatusUpdateEvent) -> Unit) { extendedStatusUpdateListeners.add(listener) }
    fun addBaseUpdateListener(listener: (DeviceEvent) -> Unit) { baseUpdateListeners.add(listener) }
    fun addStatusUpdateListener(listener: (StatusUpdateEvent) -> Unit) { statusUpdateListeners.add(listener) }
    fun addMuteUpdateListener(listener: (MuteUpdateDecoder) -> Unit) { muteUpdateListeners.add(listener) }
    fun addFindMyGearStoppedListener(listener: () -> Unit) { findMyGearStoppedListeners.add(listener) }
    fun addFitTestListener(listener: (FitTestDecoder) -> Unit) { fitTestListeners.add(listener) }
    fun addDebugSkuListener(listener: (DebugSkuDecoder) -> Unit) { debugSkuListeners.add(listener) }
    fun addHiddenCmdDataListener(listener: (HiddenCmdDataDecoder) -> Unit) { hiddenCmdDataListeners.add(listener) }

    // ==================== REMOVE LISTENERS ====================
    // FIX: Original had NO remove methods — every listener was leaked forever.

    fun removeAnyMessageListener(listener: (DeviceEvent) -> Unit) { anyMessageDecoded.remove(listener) }
    fun removeAcknowledgementListener(listener: (AcknowledgementDecoder) -> Unit) { acknowledgementResponses.remove(listener) }
    fun removeMeteringReportListener(listener: (MeteringReportDecoder) -> Unit) { meteringReportResponses.remove(listener) }
    fun removeUsageReportListener(listener: (UsageReportDecoder) -> Unit) { usageReportResponses.remove(listener) }
    fun removeUsage2ReportListener(listener: (Usage2ReportDecoder) -> Unit) { usage2ReportResponses.remove(listener) }
    fun removeGetFmmConfigListener(listener: (GetFmmConfigDecoder) -> Unit) { getFmmConfigResponses.remove(listener) }
    fun removeSetFmmConfigListener(listener: (Byte) -> Unit) { setFmmConfigResponses.remove(listener) }
    fun removeResetListener(listener: (Int) -> Unit) { resetResponses.remove(listener) }
    fun removeBatteryTypeListener(listener: (BatteryTypeDecoder) -> Unit) { batteryTypeResponses.remove(listener) }
    fun removeAmbientEnabledUpdateListener(listener: (Boolean) -> Unit) { ambientEnabledUpdateResponses.remove(listener) }
    fun removeAncEnabledUpdateListener(listener: (Boolean) -> Unit) { ancEnabledUpdateResponses.remove(listener) }
    fun removeNoiseControlUpdateListener(listener: (NoiseControlUpdateDecoder) -> Unit) { noiseControlUpdateResponses.remove(listener) }
    fun removeBuildStringListener(listener: (String) -> Unit) { buildStringResponses.remove(listener) }
    fun removeVersionInfoListener(listener: (DebugModeVersionDecoder) -> Unit) { versionInfoResponses.remove(listener) }
    fun removeGetAllDataListener(listener: (DebugGetAllDataDecoder) -> Unit) { getAllDataResponses.remove(listener) }
    fun removeSerialNumberListener(listener: (DebugSerialNumberDecoder) -> Unit) { serialNumberResponses.remove(listener) }
    fun removeCradleSerialNumberListener(listener: (CradleSerialNumberDecoder) -> Unit) { cradleSerialNumberResponses.remove(listener) }
    fun removeSelfTestListener(listener: (SelfTestDecoder) -> Unit) { selfTestResponses.remove(listener) }
    fun removeOtherOptionListener(listener: (TouchOption?) -> Unit) { otherOptionResponses.remove(listener) }
    fun removeExtendedStatusUpdateListener(listener: (ExtendedStatusUpdateEvent) -> Unit) { extendedStatusUpdateListeners.remove(listener) }
    fun removeBaseUpdateListener(listener: (DeviceEvent) -> Unit) { baseUpdateListeners.remove(listener) }
    fun removeStatusUpdateListener(listener: (StatusUpdateEvent) -> Unit) { statusUpdateListeners.remove(listener) }
    fun removeMuteUpdateListener(listener: (MuteUpdateDecoder) -> Unit) { muteUpdateListeners.remove(listener) }
    fun removeFindMyGearStoppedListener(listener: () -> Unit) { findMyGearStoppedListeners.remove(listener) }
    fun removeFitTestListener(listener: (FitTestDecoder) -> Unit) { fitTestListeners.remove(listener) }
    fun removeDebugSkuListener(listener: (DebugSkuDecoder) -> Unit) { debugSkuListeners.remove(listener) }
    fun removeHiddenCmdDataListener(listener: (HiddenCmdDataDecoder) -> Unit) { hiddenCmdDataListeners.remove(listener) }

    /** Remove ALL listeners. Useful during disconnect or Activity destruction. */
    fun removeAllListeners() {
        anyMessageDecoded.clear()
        acknowledgementResponses.clear()
        meteringReportResponses.clear()
        usageReportResponses.clear()
        usage2ReportResponses.clear()
        getFmmConfigResponses.clear()
        setFmmConfigResponses.clear()
        resetResponses.clear()
        batteryTypeResponses.clear()
        ambientEnabledUpdateResponses.clear()
        ancEnabledUpdateResponses.clear()
        noiseControlUpdateResponses.clear()
        buildStringResponses.clear()
        versionInfoResponses.clear()
        getAllDataResponses.clear()
        serialNumberResponses.clear()
        cradleSerialNumberResponses.clear()
        selfTestResponses.clear()
        otherOptionResponses.clear()
        extendedStatusUpdateListeners.clear()
        baseUpdateListeners.clear()
        statusUpdateListeners.clear()
        muteUpdateListeners.clear()
        findMyGearStoppedListeners.clear()
        fitTestListeners.clear()
        debugSkuListeners.clear()
        hiddenCmdDataListeners.clear()
        onDeviceColorReceived = null
    }
}

private fun SppMessage.createDecoder(): DeviceEvent? = when (id) {
    MsgId.UNIVERSAL_MSG_ID_ACKNOWLEDGEMENT -> AcknowledgementDecoder.parse(this)
    MsgId.GET_FMM_CONFIG -> GetFmmConfigDecoder.parse(this)
    MsgId.SET_FMM_CONFIG -> SetFmmConfigDecoder.parse(this)
    MsgId.USAGE_REPORT -> UsageReportDecoder.parse(this)
    MsgId.USAGE_REPORT_V2 -> Usage2ReportDecoder.parse(this)
    MsgId.METERING_REPORT -> MeteringReportDecoder.parse(this)
    MsgId.RESET -> ResetResponseDecoder.parse(this)
    MsgId.BATTERY_TYPE -> BatteryTypeDecoder.parse(this)
    MsgId.AMBIENT_MODE_UPDATED -> AmbientModeUpdateDecoder.parse(this)
    MsgId.AMBIENT_VOLUME -> AmbientVolumeDecoder.parse(this)
    MsgId.DEBUG_BUILD_INFO -> DebugBuildInfoDecoder.parse(this)
    MsgId.VERSION_INFO -> DebugModeVersionDecoder.parse(this)
    MsgId.DEBUG_GET_ALL_DATA -> DebugGetAllDataDecoder.parse(this)
    MsgId.DEBUG_SERIAL_NUMBER -> DebugSerialNumberDecoder.parse(this)
    MsgId.CRADLE_SERIAL_NUMBER -> CradleSerialNumberDecoder.parse(this)
    MsgId.EXTENDED_STATUS_UPDATED -> ExtendedStatusUpdateEvent.parse(this)
    MsgId.STATUS_UPDATED -> StatusUpdateEvent.parse(this)
    MsgId.MUTE_EARBUD_STATUS_UPDATED -> MuteUpdateDecoder.parse(this)
    MsgId.NOISE_REDUCTION_MODE_UPDATE -> NoiseReductionModeUpdateDecoder.parse(this)
    MsgId.NOISE_CONTROLS_UPDATE -> NoiseControlUpdateDecoder.parse(this)
    MsgId.CHECK_THE_FIT_OF_EARBUDS_RESULT -> FitTestDecoder.parse(this)
    MsgId.SELF_TEST -> SelfTestDecoder.parse(this)
    MsgId.SET_TOUCHPAD_OTHER_OPTION -> SetOtherOptionDecoder.parse(this)
    MsgId.DEBUG_SKU -> DebugSkuDecoder.parse(this)
    MsgId.HIDDEN_CMD_DATA -> HiddenCmdDataDecoder.parse(this)
    else -> null
}

/** Not part of the C# receiver; kept for dev-time visibility of raw traffic. */
object PacketLog {
    @Volatile
    var onPacket: ((MsgId, ByteArray) -> Unit)? = null
}
