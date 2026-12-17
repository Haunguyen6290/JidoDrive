package com.jido.drive.engine

import android.app.ActivityOptions
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.Log
import android.widget.Toast
import org.lsposed.hiddenapibypass.HiddenApiBypass

/**
 * Core Freeform Multi-Window launcher engine designed for QCM6115 Android Boxes
 * running Android 13 (API 33) through Android 16 (API 36).
 */
class SplitWindowEngine(private val context: Context) {

    companion object {
        private const val TAG = "SplitWindowEngine"
        private const val WINDOWING_MODE_FULLSCREEN = 1
        private const val WINDOWING_MODE_FREEFORM = 5
        private const val KEY_WINDOWING_MODE = "android.activity.windowingMode"
    }

    /**
     * Checks whether the box currently has Android Freeform Multi-Window enabled
     * (either via ROM feature flag or Developer Options -> enable_freeform_support=1).
     */
    fun isFreeformEnabled(): Boolean {
        val globalFlag = try {
            Settings.Global.getInt(context.contentResolver, "enable_freeform_support", 0) == 1
        } catch (_: Exception) {
            false
        }
        val featureFlag = context.packageManager.hasSystemFeature(
            PackageManager.FEATURE_FREEFORM_WINDOW_MANAGEMENT
        )
        return globalFlag || featureFlag
    }

    /**
     * Launches [packageName] constrained to [bounds] using Android Freeform Multi-Window.
     * Uses FLAG_ACTIVITY_MULTIPLE_TASK + HiddenApiBypass + explicit Bundle windowingMode
     * so already-running fullscreen tasks on Android 13–16 do not override Freeform bounds.
     */
    fun launchInBounds(packageName: String, bounds: Rect, fromBackground: Boolean = false): Boolean {
        if (bounds.width() < 100 || bounds.height() < 100) {
            Log.w(TAG, "Ignoring invalid bounds for $packageName: $bounds")
            return false
        }

        val launchIntent = context.packageManager.getLaunchIntentForPackage(packageName)
        if (launchIntent == null) {
            if (!fromBackground) {
                Toast.makeText(context, "Không tìm thấy ứng dụng: $packageName", Toast.LENGTH_SHORT).show()
            }
            return false
        }

        launchIntent.addFlags(
            Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_MULTIPLE_TASK or
                Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED
        )

        val options = ActivityOptions.makeBasic()
        options.launchBounds = bounds
        applyWindowingMode(options, WINDOWING_MODE_FREEFORM)

        if (fromBackground && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            options.setPendingIntentBackgroundActivityStartMode(
                ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED
            )
        }

        val bundle: Bundle = options.toBundle().apply {
            // Belt-and-suspenders: ensure ActivityTaskManager receives WINDOWING_MODE_FREEFORM on API 33–36
            putInt(KEY_WINDOWING_MODE, WINDOWING_MODE_FREEFORM)
        }

        return try {
            if (fromBackground && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                val pi = PendingIntent.getActivity(
                    context,
                    packageName.hashCode(),
                    launchIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                    bundle
                )
                pi.send(context, 0, null, null, null, null, bundle)
            } else {
                context.startActivity(launchIntent, bundle)
            }
            Log.d(TAG, "Launched $packageName in freeform bounds=$bounds (API ${Build.VERSION.SDK_INT}, freeform=${isFreeformEnabled()})")
            true
        } catch (e: Throwable) {
            Log.e(TAG, "Freeform launch failed for $packageName: ${e.message}", e)
            false
        }
    }

    /**
     * Launches [packageName] in standard fullscreen mode (when tapping expand [ ] or app in Drawer).
     */
    fun launchFullscreen(packageName: String): Boolean {
        val launchIntent = context.packageManager.getLaunchIntentForPackage(packageName)
        if (launchIntent == null) {
            Toast.makeText(context, "Không thể mở ứng dụng", Toast.LENGTH_SHORT).show()
            return false
        }
        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)

        val options = ActivityOptions.makeBasic()
        options.launchBounds = null
        applyWindowingMode(options, WINDOWING_MODE_FULLSCREEN)

        val bundle = options.toBundle().apply {
            putInt(KEY_WINDOWING_MODE, WINDOWING_MODE_FULLSCREEN)
        }

        return try {
            context.startActivity(launchIntent, bundle)
            true
        } catch (e: Throwable) {
            Log.e(TAG, "Fullscreen launch failed: ${e.message}", e)
            try {
                context.startActivity(launchIntent)
                true
            } catch (_: Throwable) {
                false
            }
        }
    }

    private fun applyWindowingMode(options: ActivityOptions, mode: Int) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                HiddenApiBypass.invoke(
                    ActivityOptions::class.java,
                    options,
                    "setLaunchWindowingMode",
                    mode
                )
                return
            }
        } catch (e: Throwable) {
            Log.w(TAG, "HiddenApiBypass setLaunchWindowingMode($mode) fallback: ${e.message}")
        }

        try {
            val method = ActivityOptions::class.java.getMethod(
                "setLaunchWindowingMode",
                Int::class.javaPrimitiveType
            )
            method.invoke(options, mode)
        } catch (e: Throwable) {
            Log.w(TAG, "Reflection setLaunchWindowingMode($mode) skipped: ${e.message}")
        }
    }
}
