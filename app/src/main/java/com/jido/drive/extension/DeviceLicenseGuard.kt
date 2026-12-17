package com.jido.drive.extension

import android.content.Context
import android.os.Build

/**
 * Phase 2 Anti-piracy & Device Binding hook for MAXVISS / Lifepro QCM6115 boxes.
 * Currently bypassed in Phase 1 so the team can test freely on any box.
 */
object DeviceLicenseGuard {

    data class DeviceInfo(
        val manufacturer: String,
        val model: String,
        val hardware: String,
        val board: String,
        val androidVersion: String,
        val apiLevel: Int
    )

    fun isAuthorized(context: Context): Boolean {
        // Phase 1: Always allow for internal testing.
        // Phase 2: Verify QCM6115 OEM signature / MAXVISS & Lifepro server activation token.
        return true
    }

    fun getDeviceInfo(): DeviceInfo {
        return DeviceInfo(
            manufacturer = Build.MANUFACTURER,
            model = Build.MODEL,
            hardware = Build.HARDWARE,
            board = Build.BOARD,
            androidVersion = Build.VERSION.RELEASE,
            apiLevel = Build.VERSION.SDK_INT
        )
    }
}
