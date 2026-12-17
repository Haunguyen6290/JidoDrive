package com.jido.drive.ui

import android.app.Dialog
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.text.TextUtils
import android.view.Gravity
import android.view.ViewGroup
import android.view.Window
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import com.jido.drive.R
import com.jido.drive.model.JidoThemePreset
import com.jido.drive.service.JidoMediaNotificationListener
import com.jido.drive.voice.JidoTalkSettingsActivity

/**
 * LuxCar-inspired 2-column frosted glass Control Center overlay modal:
 * Left: Wi-Fi, Bluetooth, 4G, Hotspot quick tiles + Volume/Brightness sliders + Day/Night toggle.
 * Right: Now Playing media card + JidoTalk / System quick shortcuts.
 */
class ControlCenterDialog(
    context: Context,
    private val theme: JidoThemePreset,
    private val onToggleDayNight: () -> Unit
) : Dialog(context, R.style.Theme_JidoDrive_Dialog) {

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestWindowFeature(Window.FEATURE_NO_TITLE)

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22), dp(18), dp(22), dp(18))
            background = GradientDrawable().apply {
                cornerRadius = dp(24).toFloat()
                setColor(theme.dialogBg)
                setStroke(dp(1), theme.borderColor)
            }
        }

        // Header
        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val tvTitle = TextView(context).apply {
            text = "Trung tâm điều khiển"
            textSize = 19f
            paint.isFakeBoldText = true
            setTextColor(theme.textPrimary)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val btnClose = TextView(context).apply {
            text = "✕"
            textSize = 16f
            paint.isFakeBoldText = true
            setTextColor(theme.textPrimary)
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                cornerRadius = dp(14).toFloat()
                setColor(theme.cardBg)
                setStroke(dp(1), theme.borderColor)
            }
            layoutParams = LinearLayout.LayoutParams(dp(40), dp(40))
            setOnClickListener { dismiss() }
        }
        header.addView(tvTitle)
        header.addView(btnClose)
        root.addView(header)

        // 2-Column Body
        val body = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(14) }
        }

        // ===== LEFT COLUMN: 4 Connectivity Tiles + Sliders =====
        val leftCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.15f).apply {
                marginEnd = dp(14)
            }
        }

        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val caps = cm?.getNetworkCapabilities(cm.activeNetwork)
        val wifiOn = caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        val cellOn = caps?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true
        val btOn = try {
            (context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter?.isEnabled == true
        } catch (_: Exception) { false }

        val row1 = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        row1.addView(makeToggleTile("📶", "Wi-Fi", if (wifiOn) "Đã kết nối" else "Chạm cài đặt", wifiOn) {
            openSystemAction(Settings.ACTION_WIFI_SETTINGS)
        }, LinearLayout.LayoutParams(0, dp(72), 1f).apply { marginEnd = dp(8) })
        row1.addView(makeToggleTile("🔵", "Bluetooth", if (btOn) "Đang bật" else "Đang tắt", btOn) {
            openSystemAction(Settings.ACTION_BLUETOOTH_SETTINGS)
        }, LinearLayout.LayoutParams(0, dp(72), 1f))
        leftCol.addView(row1)

        val row2 = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(8) }
        }
        row2.addView(makeToggleTile("📡", "Mạng 4G", if (cellOn) "Đang bật" else "Chạm mở", cellOn) {
            openSystemAction(Settings.ACTION_WIRELESS_SETTINGS)
        }, LinearLayout.LayoutParams(0, dp(72), 1f).apply { marginEnd = dp(8) })
        row2.addView(
            makeToggleTile(
                if (theme.isLight) "🌙" else "☀",
                if (theme.isLight) "Chế độ Tối" else "Chế độ Sáng",
                "Đổi giao diện nhanh",
                false
            ) {
                onToggleDayNight()
                dismiss()
            },
            LinearLayout.LayoutParams(0, dp(72), 1f)
        )
        leftCol.addView(row2)

        // Volume slider card
        val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val curVol = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        val tvVol = TextView(context).apply {
            text = "🔊 Âm lượng nhạc: ${(curVol * 100 / maxVol)}%"
            textSize = 13f
            paint.isFakeBoldText = true
            setTextColor(theme.textPrimary)
        }
        val sbVol = SeekBar(context).apply {
            max = maxVol
            progress = curVol
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, p: Int, fromUser: Boolean) {
                    if (fromUser) {
                        audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, p, 0)
                        tvVol.text = "🔊 Âm lượng nhạc: ${(p * 100 / maxVol)}%"
                    }
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) {}
                override fun onStopTrackingTouch(seekBar: SeekBar?) {}
            })
        }
        leftCol.addView(wrapSliderCard(tvVol, sbVol))

        // Brightness slider card
        val curBright = readBrightnessPercent()
        val tvBright = TextView(context).apply {
            text = "☀ Độ sáng màn hình: $curBright%"
            textSize = 13f
            paint.isFakeBoldText = true
            setTextColor(theme.textPrimary)
        }
        val sbBright = SeekBar(context).apply {
            max = 100
            progress = curBright
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, p: Int, fromUser: Boolean) {
                    if (fromUser) {
                        val lv = p.coerceIn(10, 100)
                        tvBright.text = "☀ Độ sáng màn hình: $lv%"
                        applyBrightnessPercent(lv)
                    }
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) {}
                override fun onStopTrackingTouch(seekBar: SeekBar?) {}
            })
        }
        leftCol.addView(wrapSliderCard(tvBright, sbBright))

        // ===== RIGHT COLUMN: Now Playing + Quick Shortcuts =====
        val rightCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.95f)
        }

        // Now Playing Card
        val mediaCard = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(14))
            background = GradientDrawable().apply {
                cornerRadius = dp(18).toFloat()
                setColor(theme.cardBg)
                setStroke(dp(1), theme.borderColor)
            }
        }
        val mediaState = JidoMediaNotificationListener.getCurrentState(context)

        val mediaTop = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val ivArt = ImageView(context).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            if (mediaState.artwork != null) setImageBitmap(mediaState.artwork)
            else setImageResource(R.drawable.jido_orb_idle)
            layoutParams = LinearLayout.LayoutParams(dp(56), dp(56)).apply { marginEnd = dp(12) }
        }
        val trackCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val tvTrack = TextView(context).apply {
            text = mediaState.title
            textSize = 15f
            paint.isFakeBoldText = true
            setTextColor(theme.textPrimary)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        val tvArtist = TextView(context).apply {
            text = mediaState.artist
            textSize = 12f
            setTextColor(theme.textSecondary)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        trackCol.addView(tvTrack)
        trackCol.addView(tvArtist)
        mediaTop.addView(ivArt)
        mediaTop.addView(trackCol)
        mediaCard.addView(mediaTop)

        val mediaBtns = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(12) }
        }
        val btnPrev = makeMediaBtn("⏮", false) { JidoMediaNotificationListener.previous(context) }
        val btnPlay = makeMediaBtn(if (mediaState.isPlaying) "❚❚" else "▶", true) {
            JidoMediaNotificationListener.togglePlayPause(context)
        }
        val btnNext = makeMediaBtn("⏭", false) { JidoMediaNotificationListener.next(context) }
        mediaBtns.addView(btnPrev)
        mediaBtns.addView(btnPlay, LinearLayout.LayoutParams(dp(52), dp(52)).apply {
            marginStart = dp(14); marginEnd = dp(14)
        })
        mediaBtns.addView(btnNext)
        mediaCard.addView(mediaBtns)
        rightCol.addView(mediaCard)

        // Quick Shortcuts Card
        val quickCard = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(12))
            background = GradientDrawable().apply {
                cornerRadius = dp(18).toFloat()
                setColor(theme.cardBg)
                setStroke(dp(1), theme.borderColor)
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(10) }
        }
        quickCard.addView(makeActionRow("🎤  Cài đặt Trợ lý giọng nói JidoTalk") {
            dismiss()
            context.startActivity(Intent(context, JidoTalkSettingsActivity::class.java))
        })
        quickCard.addView(makeActionRow("📡  Phát Wi-Fi (Hotspot)") {
            openSystemAction(Settings.ACTION_WIRELESS_SETTINGS)
        })
        quickCard.addView(makeActionRow("⚙  Cài đặt hệ thống Android") {
            openSystemAction(Settings.ACTION_SETTINGS)
        })
        rightCol.addView(quickCard)

        body.addView(leftCol)
        body.addView(rightCol)
        root.addView(body)

        setContentView(root)
        window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            val dm = context.resources.displayMetrics
            val w = (dm.widthPixels * 0.68f).toInt().coerceIn(dp(540), dp(880))
            setLayout(w, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
    }

    private fun makeToggleTile(
        emoji: String,
        title: String,
        subtitle: String,
        active: Boolean,
        onClick: () -> Unit
    ): LinearLayout = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(14), dp(10), dp(12), dp(10))
        background = GradientDrawable().apply {
            cornerRadius = dp(18).toFloat()
            setColor(if (active) theme.accentColor else theme.cardBg)
            setStroke(dp(1), if (active) Color.TRANSPARENT else theme.borderColor)
        }
        addView(TextView(context).apply {
            text = emoji
            textSize = 20f
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = dp(10) }
        })
        addView(LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            addView(TextView(context).apply {
                text = title
                textSize = 14f
                paint.isFakeBoldText = true
                setTextColor(if (active) Color.WHITE else theme.textPrimary)
            })
            addView(TextView(context).apply {
                text = subtitle
                textSize = 11f
                setTextColor(if (active) 0xFFE0F2FE.toInt() else theme.textSecondary)
            })
        })
        setOnClickListener { onClick() }
    }

    private fun wrapSliderCard(label: TextView, slider: SeekBar): LinearLayout =
        LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(10), dp(14), dp(8))
            background = GradientDrawable().apply {
                cornerRadius = dp(16).toFloat()
                setColor(theme.cardBg)
                setStroke(dp(1), theme.borderColor)
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(8) }
            addView(label)
            addView(slider, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(36)))
        }

    private fun makeMediaBtn(symbol: String, primary: Boolean, onClick: () -> Unit): TextView =
        TextView(context).apply {
            text = symbol
            textSize = if (primary) 18f else 15f
            paint.isFakeBoldText = true
            gravity = Gravity.CENTER
            setTextColor(if (primary) Color.WHITE else theme.textPrimary)
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(if (primary) theme.accentColor else theme.headerBg)
                setStroke(dp(1), theme.borderColor)
            }
            layoutParams = LinearLayout.LayoutParams(dp(46), dp(46))
            setOnClickListener { onClick() }
        }

    private fun makeActionRow(label: String, onClick: () -> Unit): TextView =
        TextView(context).apply {
            text = label
            textSize = 13.5f
            paint.isFakeBoldText = true
            setTextColor(theme.textPrimary)
            setPadding(dp(10), dp(10), dp(10), dp(10))
            background = GradientDrawable().apply {
                cornerRadius = dp(12).toFloat()
                setColor(theme.headerBg)
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(6) }
            setOnClickListener { onClick() }
        }

    private fun openSystemAction(action: String) {
        dismiss()
        try {
            context.startActivity(Intent(action))
        } catch (_: Exception) {
            try { context.startActivity(Intent(Settings.ACTION_SETTINGS)) } catch (_: Exception) {}
        }
    }

    private fun readBrightnessPercent(): Int = try {
        val raw = Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, 180)
        ((raw * 100f) / 255f).toInt().coerceIn(10, 100)
    } catch (_: Exception) { 70 }

    private fun applyBrightnessPercent(percent: Int) {
        if (Settings.System.canWrite(context)) {
            try {
                Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
                Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, (percent * 255) / 100)
            } catch (_: Exception) {}
        } else {
            Toast.makeText(context, "Cấp quyền 'Sửa cài đặt hệ thống' để chỉnh độ sáng", Toast.LENGTH_SHORT).show()
            try {
                context.startActivity(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:${context.packageName}")))
            } catch (_: Exception) {}
        }
    }

    private fun dp(v: Int): Int = (v * context.resources.displayMetrics.density).toInt()
}
