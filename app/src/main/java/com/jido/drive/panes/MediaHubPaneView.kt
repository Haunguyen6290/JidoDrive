package com.jido.drive.panes

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.provider.Settings
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.jido.drive.R
import com.jido.drive.model.JidoThemePreset
import com.jido.drive.service.JidoMediaNotificationListener

/**
 * Driving-safe Now Playing Media Hub for MVtube, YouTube, Spotify, Zing MP3, and NCT.
 */
class MediaHubPaneView(
    context: Context
) : LinearLayout(context) {

    private val ivArt: ImageView
    private val tvTitle: TextView
    private val tvArtist: TextView
    private val btnPrev: TextView
    private val btnPlayPause: TextView
    private val btnNext: TextView
    private val btnPermHint: TextView

    private var activeTheme = JidoThemePreset.MIDNIGHT_BLUE
    private var showingExternal = false

    init {
        orientation = VERTICAL
        gravity = Gravity.CENTER
        setPadding(dp(16), dp(16), dp(16), dp(16))

        ivArt = ImageView(context).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            setImageResource(R.drawable.jido_orb_idle)
            layoutParams = LayoutParams(dp(96), dp(96))
        }
        addView(ivArt)

        tvTitle = TextView(context).apply {
            text = "Chưa có nhạc đang phát"
            textSize = 16f
            paint.isFakeBoldText = true
            gravity = Gravity.CENTER
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(12)
            }
        }
        addView(tvTitle)

        tvArtist = TextView(context).apply {
            text = "Mở MVtube, YouTube, Spotify hoặc Zing MP3"
            textSize = 12f
            gravity = Gravity.CENTER
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(4)
            }
        }
        addView(tvArtist)

        // Transport row
        val controls = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(18)
            }
        }

        btnPrev = makeCircleBtn("⏮", dp(54), 0xFF1D2B48.toInt()).apply {
            setOnClickListener {
                JidoMediaNotificationListener.previous(context)
                refreshState()
            }
        }
        btnPlayPause = makeCircleBtn("▶", dp(66), 0xFF0EA5E9.toInt()).apply {
            setOnClickListener {
                JidoMediaNotificationListener.togglePlayPause(context)
                postDelayed({ refreshState() }, 150L)
            }
        }
        btnNext = makeCircleBtn("⏭", dp(54), 0xFF1D2B48.toInt()).apply {
            setOnClickListener {
                JidoMediaNotificationListener.next(context)
                postDelayed({ refreshState() }, 150L)
            }
        }

        controls.addView(btnPrev)
        controls.addView(btnPlayPause, LayoutParams(dp(66), dp(66)).apply {
            marginStart = dp(16); marginEnd = dp(16)
        })
        controls.addView(btnNext)
        addView(controls)

        btnPermHint = TextView(context).apply {
            text = "Bật quyền đọc Media (điều khiển MVtube / YouTube / Spotify / Zing MP3)"
            textSize = 11f
            setTextColor(0xFFF5B731.toInt())
            gravity = Gravity.CENTER
            setPadding(dp(12), dp(8), dp(12), dp(8))
            background = GradientDrawable().apply {
                cornerRadius = dp(10).toFloat()
                setColor(0x33F5B731)
            }
            layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(16)
            }
            setOnClickListener {
                try {
                    context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                } catch (_: Exception) {
                }
            }
        }
        addView(btnPermHint)
        refreshState()
    }

    fun refreshState() {
        val granted = JidoMediaNotificationListener.isPermissionGranted(context)
        btnPermHint.visibility = if (granted) View.GONE else View.VISIBLE

        val ext = JidoMediaNotificationListener.getCurrentState(context)

        if (ext.packageName.isNotBlank()) {
            showingExternal = true
            tvTitle.text = ext.title
            tvArtist.text = ext.artist
            if (ext.artwork != null) ivArt.setImageBitmap(ext.artwork) else ivArt.setImageResource(R.drawable.jido_orb_idle)
            btnPlayPause.text = if (ext.isPlaying) "❚❚" else "▶"
        } else {
            showingExternal = false
            tvTitle.text = "Chưa có nhạc đang phát"
            tvArtist.text = "Mở MVtube, YouTube, Spotify hoặc Zing MP3"
            ivArt.setImageResource(R.drawable.jido_orb_idle)
            btnPlayPause.text = "▶"
        }
    }

    fun applyTheme(theme: JidoThemePreset) {
        activeTheme = theme
        setBackgroundColor(theme.paneBg)
        tvTitle.setTextColor(theme.textPrimary)
        tvArtist.setTextColor(theme.textSecondary)
        (btnPlayPause.background as? GradientDrawable)?.setColor(theme.accentColor)
        btnPlayPause.setTextColor(Color.WHITE)
        listOf(btnPrev, btnNext).forEach { btn ->
            btn.setTextColor(theme.textPrimary)
            (btn.background as? GradientDrawable)?.apply {
                setColor(theme.cardBg)
                setStroke(dp(1), theme.borderColor)
            }
        }
    }

    private fun makeCircleBtn(label: String, sizePx: Int, bgColor: Int): TextView = TextView(context).apply {
        text = label
        setTextColor(Color.WHITE)
        textSize = 20f
        gravity = Gravity.CENTER
        layoutParams = LayoutParams(sizePx, sizePx)
        background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(bgColor)
        }
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()
}
