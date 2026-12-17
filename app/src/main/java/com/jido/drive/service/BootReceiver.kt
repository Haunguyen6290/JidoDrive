package com.jido.drive.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.jido.drive.data.PrefsManager
import com.jido.drive.ui.LauncherActivity
import com.jido.drive.voice.assistant.VoiceTriggerService
import com.jido.drive.voice.telemetry.TelemetryScheduler

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != Intent.ACTION_BOOT_COMPLETED) return
        // Always boot JidoTalk steering-wheel listener & telemetry
        try { VoiceTriggerService.start(context) } catch (_: Throwable) {}
        try { TelemetryScheduler.kick(context) } catch (_: Throwable) {}

        val prefs = PrefsManager(context)
        if (prefs.autoLaunchOnStart) {
            val launchIntent = Intent(context, LauncherActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                putExtra(LauncherActivity.EXTRA_FROM_BOOT, true)
            }
            try {
                context.startActivity(launchIntent)
            } catch (e: Throwable) {
                Log.w("BootReceiver", "Auto-launch on boot skipped (set Jido Drive as Home launcher): ${e.message}")
            }
        }
    }
}
