package com.galaxybuds.client.device

import android.bluetooth.BluetoothA2dp
import android.bluetooth.BluetoothDevice
import android.os.Build
import com.galaxybuds.client.core.Models

/**
 * Phone-side capabilities that complement the earbud's [DeviceSpec].
 *
 * Gaming mode is not just an earbud command: Samsung's implementation also
 * switches the phone's hidden A2DP latency profile through
 * BluetoothA2dp.semSetLatency(). AOSP's equivalent
 * (BluetoothDevice.setLowLatencyAudioAllowed) is a privileged system API, so a
 * normal app can only use Samsung's extension, and only on controller stacks
 * that implement its vendor latency path.
 */
object PlatformCapabilities {
    val hasSamsungA2dpLatencyApi: Boolean by lazy {
        if (!Build.MANUFACTURER.equals("samsung", ignoreCase = true)) return@lazy false
        runCatching {
            BluetoothA2dp::class.java.getMethod(
                "semSetLatency",
                BluetoothDevice::class.java,
                Int::class.javaPrimitiveType,
            )
        }.isSuccess
    }

    /**
     * Samsung's latency vendor path has no Qualcomm implementation in the
     * Bluetooth stack (the L2CAP latency helpers cover Broadcom/Synaptics/
     * MediaTek, and Qualcomm controllers report capability 17 as 0).
     */
    val controllerSupportsLatencyMode: Boolean by lazy {
        val socManufacturer = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Build.SOC_MANUFACTURER.orEmpty()
        } else {
            ""
        }
        val qualcomm = socManufacturer.contains("qualcomm", ignoreCase = true) ||
            socManufacturer.contains("qti", ignoreCase = true) ||
            Build.HARDWARE.contains("qcom", ignoreCase = true) ||
            Build.BOARD.contains("qcom", ignoreCase = true)
        !qualcomm
    }

    val supportsA2dpLatencyControl: Boolean
        get() = hasSamsungA2dpLatencyApi && controllerSupportsLatencyMode

    fun supportsGamingMode(model: Models, hasA2dpLatencyControl: Boolean = supportsA2dpLatencyControl): Boolean =
        hasA2dpLatencyControl &&
            DeviceSpecHelper.findByModel(model)?.supports(Features.GamingMode) == true
}
