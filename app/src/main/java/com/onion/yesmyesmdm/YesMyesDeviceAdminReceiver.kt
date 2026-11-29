package com.onion.yesmyesmdm

import android.app.admin.DeviceAdminReceiver
import android.content.Context
import android.content.Intent
import android.util.Log

/**
 * Device-admin / Device-Owner receiver.
 *
 * Provision once with:
 *   adb shell dpm set-device-owner com.onion.yesmyesmdm/.YesMyesDeviceAdminReceiver
 * (factory-reset / no accounts required on most Android versions)
 */
class YesMyesDeviceAdminReceiver : DeviceAdminReceiver() {
    override fun onEnabled(context: Context, intent: Intent) {
        Log.i(TAG, "Device admin enabled")
    }

    override fun onDisabled(context: Context, intent: Intent) {
        Log.i(TAG, "Device admin disabled")
    }

    companion object {
        private const val TAG = "YesMyesDO"
    }
}
