package com.galaxybuds.client.bt

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager as AndroidBluetoothManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import com.galaxybuds.client.core.Models
import com.galaxybuds.client.device.DeviceSpecHelper
import com.galaxybuds.client.state.PreferencesStore

data class DiscoveredDevice(
    val name: String,
    val address: String,
    val model: Models,
    val isPaired: Boolean = true,
)

object DeviceDiscovery {
    fun requirePermissions(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val pm = context.packageManager
            return pm.checkPermission(
                android.Manifest.permission.BLUETOOTH_CONNECT,
                context.packageName,
            ) == PackageManager.PERMISSION_GRANTED
        }
        return true
    }

    fun getBondedDevices(context: Context): List<DiscoveredDevice> {
        if (!requirePermissions(context)) return emptyList()

        val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? AndroidBluetoothManager
            ?: return emptyList()
        val adapter = manager.adapter ?: return emptyList()
        if (!adapter.isEnabled) return emptyList()

        val result = mutableListOf<DiscoveredDevice>()
        adapter.bondedDevices.orEmpty().forEach { device ->
            // A device's cached model survives Bluetooth renames and keeps
            // multiple paired earbuds classified independently by address.
            val cachedModel = PreferencesStore.getDeviceCache(device.address, "model")
                ?.let { name -> Models.entries.firstOrNull { it.name == name && it != Models.NULL } }
            val model = cachedModel
                ?: DeviceSpecHelper.findByDevice(device)?.device
                ?: Models.NULL

            if (model != Models.NULL) {
                result.add(
                    DiscoveredDevice(
                        name = displayName(device) ?: device.address,
                        address = device.address,
                        model = model,
                    ),
                )
            }
        }
        return result
    }

    /**
     * The name the user sees in system Bluetooth settings. A rename made there
     * updates the alias, not necessarily [BluetoothDevice.getName], so the
     * alias has to win when it exists.
     */
    @SuppressLint("MissingPermission")
    fun displayName(device: BluetoothDevice): String? {
        val name = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            device.alias?.takeIf { it.isNotBlank() } ?: device.name
        } else {
            device.name
        }
        return name?.takeIf { it.isNotBlank() }
    }
}