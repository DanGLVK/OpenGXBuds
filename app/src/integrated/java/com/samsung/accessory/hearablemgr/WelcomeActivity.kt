package com.samsung.accessory.hearablemgr

import android.app.Activity
import android.bluetooth.BluetoothAdapter
import android.content.Intent
import android.os.Bundle
import com.galaxybuds.client.MainActivity
import com.galaxybuds.client.core.DeviceId
import com.galaxybuds.client.core.Models
import com.galaxybuds.client.state.PreferencesStore

/**
 * The handoff shim Samsung Settings launches to take over a device.
 *
 * Part of the `integrated` experiment, which is not usable day to day: it opens
 * on every manual earbud connection and breaks Galaxy Watch pairing. See
 * `app/src/integrated/AndroidManifest.xml`.
 *
 * This activity is exported and permission-less, so any app could redirect
 * auto-connect to an attacker-chosen MAC. Extras from untrusted callers are
 * now ignored, the address must be a real Bluetooth MAC, and only known
 * models are persisted.
 */
class WelcomeActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val extras = intent?.extras

        val mac = extras?.getString("DEVICE_ADDRESS")
        val modelName = extras?.getString("MODEL_NAME")
        val rawData = extras?.getByteArray("DATA")

        val trustedCaller = run {
            val fromPackage = getLaunchedFromPackage()
            // null caller == system/shell launch; those are trusted
            fromPackage == null || fromPackage in TRUSTED_HANDOFF_PACKAGES
        }

        if (trustedCaller && mac != null && BluetoothAdapter.checkBluetoothAddress(mac)) {
            // Parse Manufacturer Data to identify the model
            val model = rawData?.let { resolveDeviceId(it) }?.let { id ->
                val v = (id[0] shl 8) or id[1]
                DeviceId.from(v).let { DeviceId.associatedModel(it) }
            } ?: Models.entries.firstOrNull { it.name == modelName || it.displayName == modelName }

            // Save to preferences so MainActivity can auto-connect
            PreferencesStore.deviceAddress = mac
            PreferencesStore.hasSelectedDevice = true
            if (model != null) {
                PreferencesStore.deviceModel = model.name
            }
        }

        // Start real manager UI
        val mainIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        startActivity(mainIntent)
        finish()
    }

    private fun resolveDeviceId(raw: ByteArray): IntArray? {
        if (raw.size < 9) return null
        val id = IntArray(2)
        id[0] = raw[0].toInt() and 0xFF
        id[1] = raw[1].toInt() and 0xFF
        if (id[0] == 0 && id[1] == 2) {                       // type 1 (OLD SS)
            id[0] = raw[2].toInt() and 0xFF
            id[1] = raw[3].toInt() and 0xFF
        }
        return id
    }

    private companion object {
        /**
         * Packages allowed to hand a device address over. Samsung Settings for
         * this flow lives in one of these namespaces; anything else is ignored.
         */
        val TRUSTED_HANDOFF_PACKAGES = setOf(
            "com.android.settings",
            "com.samsung.android.settings",
            "com.samsung.accessory.budsunitemgr", // self (shared-uid shim package)
        )
    }
}
