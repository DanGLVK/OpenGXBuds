package com.galaxybuds.client.device

import android.bluetooth.BluetoothDevice
import com.galaxybuds.client.core.DeviceId
import com.galaxybuds.client.core.Models
import com.galaxybuds.client.core.Uuids

object DeviceSpecHelper {

    /**
     * FIX: Added a [HashMap] for O(1) model-to-spec lookup.
     * The original used `specs.firstOrNull { model == it.device }` which
     * is O(n) and called repeatedly during parsing.
     */
    private val specs: List<DeviceSpec> = listOf(
        Buds2ProDeviceSpec,
        Buds3ProDeviceSpec,
        Buds4ProDeviceSpec,
        BudsFeDeviceSpec,
        Buds3FeDeviceSpec,
        BudsProDeviceSpec,
        BudsLiveDeviceSpec,
        Buds2DeviceSpec,
        Buds3DeviceSpec,
        Buds4DeviceSpec,
        BudsCoreDeviceSpec,
        BudsPlusDeviceSpec,
        BudsDeviceSpec,
        StubDeviceSpec,
    )

    private val modelToSpec: Map<Models, DeviceSpec> = specs.associateBy { it.device }

    fun findByDevice(device: BluetoothDevice): DeviceSpec? {
        val name = device.name ?: ""

        // Priority 1: Match by name
        val nameMatch = findByDeviceName(name)
        if (nameMatch != null && nameMatch !== StubDeviceSpec) return nameMatch

        // Priority 2: Match by UUID (Hardware ID parsing)
        val serviceUuids = device.uuids ?: return null
        val uuidStrings = serviceUuids.map { it.uuid.toString().lowercase() }

        val deviceIdPrefix = "d908aab5-7a90-4cbe-8641-86a553db"
        val deviceIdUuid = uuidStrings.firstOrNull { it.startsWith(deviceIdPrefix) }
        if (deviceIdUuid != null) {
            try {
                val hex = deviceIdUuid.removePrefix(deviceIdPrefix).replace("-", "")
                if (hex.length >= 8) {
                    val id0 = hex.substring(6, 8).toInt(16)
                    val id1 = hex.substring(4, 6).toInt(16)
                    val id2 = hex.substring(2, 4).toInt(16)
                    val id3 = hex.substring(0, 2).toInt(16)
                    val deviceIdInt = (id0 shl 24) or (id1 shl 16) or (id2 shl 8) or id3

                    val model = DeviceId.from(deviceIdInt).let { DeviceId.associatedModel(it) }
                    if (model != null) {
                        return findByModel(model)
                    }
                }
            } catch (_: Exception) {
                // Ignore parsing errors
            }
        }

        // Priority 3: Fallback by generic SPP service
        val sppNewLower = Uuids.SPP_NEW.lowercase()
        val sppStdLower = Uuids.SPP_STANDARD.lowercase()
        val hasSppNew = uuidStrings.any { it == sppNewLower }
        val hasSppStd = uuidStrings.any { it == sppStdLower }

        if (hasSppNew && name.contains("Buds", ignoreCase = true)) {
            return findByModel(Models.Buds2)
        }
        if (hasSppStd && name.contains("Buds", ignoreCase = true)) {
            return findByModel(Models.BudsPro)
        }

        return null
    }

    private fun findByDeviceName(name: String): DeviceSpec? =
        specs.firstOrNull { it.deviceBaseName.isNotEmpty() && name.contains(it.deviceBaseName, ignoreCase = true) }

    /** FIX: O(1) via HashMap instead of linear scan. */
    fun findByModel(model: Models): DeviceSpec? = modelToSpec[model]

    fun all(): List<DeviceSpec> = specs

    /**
     * Reset cached revisions across all specs.
     * Call this when disconnecting so stale revision data doesn't
     * leak to the next device connection.
     */
    fun resetCachedRevisions() {
        for (spec in specs) {
            spec.cachedExtendedStatusRevision = null
        }
    }
}
