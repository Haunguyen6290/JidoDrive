package com.jido.drive.panes

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.media.AudioManager
import android.provider.Settings
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import com.jido.drive.model.JidoThemePreset

/**
 * Driving-safe Control Center pane: Volume slider, Screen Brightness slider,
 * and quick toggles for Wi-Fi, Bluetooth, 4G/Hotspot, and Day/Night theme.
 */
class ControlCenterPaneView(
    context: Context,
    private val onToggleDayNight: () -> Unit
) : ScrollView(context) {

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val rootCol: LinearLayout
    private val tvVolLabel: TextView
    private val sbVol: SeekBar
    private val tvBrightLabel: TextView
    private val sbBright: SeekBar
    private val quickCards = mutableListOf<TextView>()

    init {
        isVerticalScrollBarEnabled = false
        rootCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(14), dp(14), dp(14))
        }
        addView(rootCol, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))

        // Volume Section
        val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val curVol = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)

        tvVolLabel = TextView(context).apply {
            text = "🔊 Âm lượng nhạc: ${(curVol * 100 / maxVol)}%"
            textSize = 13f
            paint.isFakeBoldText = true
        }
        sbVol = SeekBar(context).apply {
            max = maxVol
            progress = curVol
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    if (fromUser) {
                        audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, progress, 0)
                        tvVolLabel.text = "🔊 Âm lượng nhạc: ${(progress * 100 / maxVol)}%"
                    }
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) {}
                override fun onStopTrackingTouch(seekBar: SeekBar?) {}
            })
        }
        rootCol.addView(tvVolLabel)
        rootCol.addView(sbVol, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(40)
        ).apply { topMargin = dp(4); bottomMargin = dp(12) })

        // Brightness Section (reads real system brightness; writes system brightness if permitted)
        val initialBright = readSystemBrightnessPercent()
        tvBrightLabel = TextView(context).apply {
            text = "☀ Độ sáng màn hình: $initialBright%"
            textSize = 13f
            paint.isFakeBoldText = true
        }
        sbBright = SeekBar(context).apply {
            max = 100
            progress = initialBright
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    if (fromUser) {
                        val level = progress.coerceIn(10, 100)
                        tvBrightLabel.text = "☀ Độ sáng màn hình: $level%"
                        applyBrightnessPercent(level)
                    }
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) {}
                override fun onStopTrackingTouch(seekBar: SeekBar?) {}
            })
        }
        rootCol.addView(tvBrightLabel)
        rootCol.addView(sbBright, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(40)
        ).apply { topMargin = dp(4); bottomMargin = dp(16) })

        // 2x2 Quick Toggle Grid
        val row1 = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        val row2 = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(8) }
        }

        val btnWifi = makeQuickCard("📶 Wi-Fi") {
            openSetting(Settings.ACTION_WIFI_SETTINGS)
        }
        val btnBt = makeQuickCard("ᛒ Bluetooth") {
            openSetting(Settings.ACTION_BLUETOOTH_SETTINGS)
        }
        val btnCell = makeQuickCard("📡 Mạng 4G / Phát Wi-Fi") {
            openSetting(Settings.ACTION_WIRELESS_SETTINGS)
        }
        val btnDayNight = makeQuickCard("🌗 Đổi Sáng / Tối") {
            onToggleDayNight()
        }

        quickCards.addAll(listOf(btnWifi, btnBt, btnCell, btnDayNight))
        row1.addView(btnWifi, LinearLayout.LayoutParams(0, dp(54), 1f).apply { marginEnd = dp(8) })
        row1.addView(btnBt, LinearLayout.LayoutParams(0, dp(54), 1f))
        row2.addView(btnCell, LinearLayout.LayoutParams(0, dp(54), 1f).apply { marginEnd = dp(8) })
        row2.addView(btnDayNight, LinearLayout.LayoutParams(0, dp(54), 1f))

        rootCol.addView(row1)
        rootCol.addView(row2)
    }

    fun refreshVolume() {
        val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val curVol = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        sbVol.max = maxVol
        sbVol.progress = curVol
        tvVolLabel.text = "🔊 Âm lượng nhạc: ${(curVol * 100 / maxVol)}%"

        val curBright = readSystemBrightnessPercent()
        sbBright.progress = curBright
        tvBrightLabel.text = "☀ Độ sáng màn hình: $curBright%"
    }

    private fun readSystemBrightnessPercent(): Int {
        return try {
            val raw = Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, 204)
            ((raw * 100) / 255).coerceIn(10, 100)
        } catch (_: Exception) {
            80
        }
    }

    private fun applyBrightnessPercent(percent: Int) {
        if (Settings.System.canWrite(context)) {
            try {
                Settings.System.putInt(
                    context.contentResolver,
                    Settings.System.SCREEN_BRIGHTNESS_MODE,
                    Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
                )
                Settings.System.putInt(
                    context.contentResolver,
                    Settings.System.SCREEN_BRIGHTNESS,
                    ((percent * 255) / 100).coerceIn(15, 255)
                )
            } catch (_: Exception) {
            }
        }
        (context as? Activity)?.window?.let { win ->
            val lp = win.attributes
            lp.screenBrightness = percent / 100f
            win.attributes = lp
        }
    }

    fun applyTheme(theme: JidoThemePreset) {
        setBackgroundColor(theme.paneBg)
        tvVolLabel.setTextColor(theme.textPrimary)
        tvBrightLabel.setTextColor(theme.textPrimary)
        quickCards.forEach { card ->
            card.setTextColor(theme.textPrimary)
            card.background = GradientDrawable().apply {
                cornerRadius = dp(14).toFloat()
                setColor(theme.cardBg)
                setStroke(dp(1), theme.borderColor)
            }
        }
    }

    private fun makeQuickCard(label: String, onClick: () -> Unit): TextView = TextView(context).apply {
        text = label
        setTextColor(Color.WHITE)
        textSize = 13f
        paint.isFakeBoldText = true
        gravity = Gravity.CENTER
        background = GradientDrawable().apply {
            cornerRadius = dp(14).toFloat()
            setColor(0xFF1D2B48.toInt())
        }
        setOnClickListener { onClick() }
    }

    private fun openSetting(action: String) {
        try {
            context.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: Exception) {
            try {
                context.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (_: Exception) {
            }
        }
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()
}
