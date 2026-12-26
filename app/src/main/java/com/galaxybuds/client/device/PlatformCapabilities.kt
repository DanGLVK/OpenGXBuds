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
 * BluetoothA2dp.semSetLatency(). Without that API the switch is incomplete,
 * so the feature is hidden on non-Samsung devices.
 */
object PlatformCapabilities {
    val supportsA2dpLatencyControl: Boolean by lazy {
        if (!Build.MANUFACTURER.equals("samsung", ignoreCase = true)) return@lazy false
        runCatching {
            BluetoothA2dp::class.java.getMethod(
                "semSetLatency",
                BluetoothDevice::class.java,
                Int::class.javaPrimitiveType,
            )
        }.isSuccess
    }

    fun supportsGamingMode(model: Models, hasA2dpLatencyControl: Boolean = supportsA2dpLatencyControl): Boolean =
        hasA2dpLatencyControl &&
            DeviceSpecHelper.findByModel(model)?.supports(Features.GamingMode) == true
}
