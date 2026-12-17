package com.jido.drive

import android.app.Application
import android.os.Build
import android.util.Log
import com.jido.drive.voice.assistant.TriggerSignals
import com.jido.drive.voice.assistant.TriggerTrace
import com.jido.drive.voice.assistant.VoiceGate
import com.jido.drive.voice.assistant.VoiceTriggerService
import com.jido.drive.voice.assistant.VoiceVisibility
import com.jido.drive.voice.telemetry.TelemetryScheduler
import org.lsposed.hiddenapibypass.HiddenApiBypass
import org.osmdroid.config.Configuration
import java.io.File

class JidoDriveApp : Application() {

    override fun onCreate() {
        super.onCreate()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            try {
                HiddenApiBypass.addHiddenApiExemptions("Landroid/app/ActivityOptions;")
                HiddenApiBypass.addHiddenApiExemptions("Landroid/app/WindowConfiguration;")
            } catch (e: Throwable) {
                Log.w("JidoDriveApp", "HiddenApiBypass init warning: ${e.message}")
            }
        }

        // Configure osmdroid tile cache cleanly inside app cacheDir (zero external storage permission needed)
        try {
            val osmConfig = Configuration.getInstance()
            osmConfig.userAgentValue = "JidoDrive/${BuildConfig.VERSION_NAME} (Android Car)"
            val osmBase = File(cacheDir, "osmdroid").apply { mkdirs() }
            osmConfig.osmdroidBasePath = osmBase
            osmConfig.osmdroidTileCache = File(osmBase, "tiles").apply { mkdirs() }
        } catch (e: Throwable) {
            Log.w("JidoDriveApp", "osmdroid init warning: ${e.message}")
        }

        // Initialize JidoTalk Voice Assistant engine (steering-wheel triggers, warm recognizer/TTS, telemetry)
        try { TriggerSignals.init(this) } catch (_: Throwable) {}
        try { VoiceVisibility.init(this) } catch (_: Throwable) {}
        try { VoiceGate.init(this) } catch (_: Throwable) {}
        try { TriggerTrace.init(this) } catch (_: Throwable) {}
        try { VoiceTriggerService.start(this) } catch (_: Throwable) {}
        try { TelemetryScheduler.kick(this) } catch (_: Throwable) {}
    }
}
