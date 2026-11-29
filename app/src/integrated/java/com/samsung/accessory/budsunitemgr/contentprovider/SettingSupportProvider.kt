package com.samsung.accessory.budsunitemgr.contentprovider

import android.content.ContentProvider
import android.content.ContentValues
import android.net.Uri
import android.os.Binder
import android.os.Bundle
import android.os.Process

/**
 * The provider Settings queries before handing off the device UI.
 *
 * Part of the `integrated` experiment, which is not usable day to day: it opens
 * on every manual earbud connection and breaks Galaxy Watch pairing. See
 * `app/src/integrated/AndroidManifest.xml`.
 *
 * Exported by design (Settings must reach it without a shared signature), but
 * the caller is now verified: the answer only becomes true for the system and
 * the Samsung/Android settings packages; other callers get null.
 */
class SettingSupportProvider : ContentProvider() {

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle? {
        if (method != "isContainBTSettingFunction" || !isTrustedCaller()) return null

        // Settings (BluetoothSettings.java:328) calls:
        // resolver.call(uri, "isContainBTSettingFunction", null, bundle{DEVICE_ADDRESS, MODEL_NAME, DATA})
        return Bundle().apply {
            putBoolean("isSupportUI8", true) // The gate: Settings now hands off to this app
        }
    }

    private fun isTrustedCaller(): Boolean {
        val uid = Binder.getCallingUid()
        if (uid == Process.SYSTEM_UID || uid == Process.myUid()) return true

        val caller = context?.packageManager?.getNameForUid(uid) ?: return false
        return caller in TRUSTED_CALLER_PACKAGES
    }

    override fun onCreate(): Boolean = true
    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?) = null
    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?) = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?) = 0

    private companion object {
        val TRUSTED_CALLER_PACKAGES = setOf(
            "com.android.settings",
            "com.samsung.android.settings",
        )
    }
}
