package com.jido.drive.panes

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.provider.Settings
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.jido.drive.R
import com.jido.drive.model.JidoThemePreset
import com.jido.drive.service.JidoMediaNotificationListener

/**
 * DUDU OS 7-inspired Borderless Now-Playing Media Card:
 * - Large rounded album artwork on the left + crisp track title & artist on the right.
 * - Sleek accent progress bar + 3 custom vector media controls (Prev, Glowing Cyan Play/Pause, Next).
 * - Controls MVtube, YouTube, Spotify, Zing MP3 seamlessly in the background.
 */
class DuduMediaCardView(
    context: Context,
    private val onOpenMediaApp: (activePackageName: String?) -> Unit
) : LinearLayout(context) {

    private val artFrame: FrameLayout
    private val ivArt: ImageView
    private val tvTitle: TextView
    private val tvArtist: TextView
    private val accentLine: View
    private val btnPrev: ImageView
    private val btnPlayFrame: FrameLayout
    private val ivPlayIcon: ImageView
    private val btnNext: ImageView
    private val tvPermHint: TextView

    private var activeTheme = JidoThemePreset.BLUR_DARK
    private var activePackageName: String? = null
    private var lastTrackSignature: String = ""

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(18), dp(14), dp(18), dp(14))

        // Rounded Album Art Cover on Left
        val isCompactH = resources.displayMetrics.heightPixels / resources.displayMetrics.density < 520f
        val artSize = if (isCompactH) dp(84) else dp(112)
        artFrame = FrameLayout(context).apply {
            clipToOutline = true
            background = GradientDrawable().apply {
                cornerRadius = dp(18).toFloat()
                setColor(0xFF141D2E.toInt())
            }
            layoutParams = LayoutParams(artSize, artSize).apply { marginEnd = dp(16) }
            setOnClickListener { onOpenMediaApp(activePackageName) }
        }
        ivArt = ImageView(context).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            setImageResource(R.drawable.jido_orb_idle)
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT
            )
        }
        artFrame.addView(ivArt)
        addView(artFrame)

        // Right Column: Title, Artist, Sleek Progress Bar, 3 Vector Transport Controls
        val rightCol = LinearLayout(context).apply {
            orientation = VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
        }

        tvTitle = TextView(context).apply {
            text = "Chưa có nhạc đang phát"
            textSize = 16.5f
            paint.isFakeBoldText = true
            setTextColor(Color.WHITE)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setOnClickListener { onOpenMediaApp(activePackageName) }
        }
        rightCol.addView(tvTitle)

        tvArtist = TextView(context).apply {
            text = "MVtube · YouTube · Spotify"
            textSize = 12.5f
            setTextColor(0xFF94A3B8.toInt())
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(2)
            }
        }
        rightCol.addView(tvArtist)

        // Clean horizontal accent divider (active glow when playing, subtle muted line when idle)
        accentLine = View(context).apply {
            background = GradientDrawable().apply {
                cornerRadius = dp(2).toFloat()
                setColor(0x3394A3B8)
            }
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, dp(3)).apply {
                topMargin = dp(12); bottomMargin = dp(12)
            }
        }
        rightCol.addView(accentLine)

        // 3 Vector Media Controls (>= 48dp driving touch targets)
        val controls = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        btnPrev = ImageView(context).apply {
            setImageResource(R.drawable.ic_media_prev)
            setPadding(dp(12), dp(12), dp(12), dp(12))
            layoutParams = LayoutParams(dp(48), dp(48))
            setOnClickListener {
                JidoMediaNotificationListener.previous(context)
                scheduleDoubleRefresh()
            }
        }

        btnPlayFrame = FrameLayout(context).apply {
            layoutParams = LayoutParams(dp(50), dp(50)).apply {
                marginStart = dp(12); marginEnd = dp(12)
            }
            setOnClickListener {
                val cur = JidoMediaNotificationListener.getCurrentState(context)
                if (cur.packageName.isBlank()) {
                    onOpenMediaApp(null)
                } else {
                    JidoMediaNotificationListener.togglePlayPause(context)
                    scheduleDoubleRefresh()
                }
            }
        }
        ivPlayIcon = ImageView(context).apply {
            setImageResource(R.drawable.ic_media_play)
            layoutParams = FrameLayout.LayoutParams(dp(22), dp(22), Gravity.CENTER)
        }
        btnPlayFrame.addView(ivPlayIcon)

        btnNext = ImageView(context).apply {
            setImageResource(R.drawable.ic_media_next)
            setPadding(dp(12), dp(12), dp(12), dp(12))
            layoutParams = LayoutParams(dp(48), dp(48))
            setOnClickListener {
                JidoMediaNotificationListener.next(context)
                scheduleDoubleRefresh()
            }
        }

        controls.addView(btnPrev)
        controls.addView(btnPlayFrame)
        controls.addView(btnNext)
        rightCol.addView(controls)

        tvPermHint = TextView(context).apply {
            text = "Chạm bật quyền đọc Media"
            textSize = 11.5f
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(48)
            setPadding(0, dp(4), dp(8), dp(4))
            setTextColor(0xFFF5B731.toInt())
            layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT)
            setOnClickListener {
                try { context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
                catch (_: Exception) {}
            }
        }
        rightCol.addView(tvPermHint)

        addView(rightCol)
        applyTheme(activeTheme)
        refreshState()
    }

    private fun scheduleDoubleRefresh() {
        postDelayed({ refreshState() }, 350L)
        postDelayed({ refreshState() }, 950L)
    }

    fun refreshState() {
        val granted = JidoMediaNotificationListener.isPermissionGranted(context)
        tvPermHint.visibility = if (granted) View.GONE else View.VISIBLE

        val ext = JidoMediaNotificationListener.getCurrentState(context)
        activePackageName = ext.packageName.takeIf { it.isNotBlank() }
        val sig = "${ext.packageName}|${ext.title}|${ext.artist}|${ext.isPlaying}"
        if (sig == lastTrackSignature) return
        lastTrackSignature = sig

        if (ext.packageName.isNotBlank()) {
            tvTitle.text = ext.title
            tvArtist.text = ext.artist
            if (ext.artwork != null) ivArt.setImageBitmap(ext.artwork)
            else ivArt.setImageResource(R.drawable.jido_orb_idle)
            ivPlayIcon.setImageResource(if (ext.isPlaying) R.drawable.ic_media_pause else R.drawable.ic_media_play)
            (accentLine.background as? GradientDrawable)?.setColor(
                if (ext.isPlaying) activeTheme.accentColor else 0x3394A3B8
            )
        } else {
            tvTitle.text = "Chưa có nhạc đang phát"
            tvArtist.text = "Chạm mở MVtube · YouTube · Spotify"
            ivArt.setImageResource(R.drawable.jido_orb_idle)
            ivPlayIcon.setImageResource(R.drawable.ic_media_play)
            (accentLine.background as? GradientDrawable)?.setColor(0x3394A3B8)
        }
    }

    fun applyTheme(theme: JidoThemePreset) {
        activeTheme = theme
        val bg = if (theme.isLight) theme.cardBg else ((theme.paneBg and 0x00FFFFFF) or 0xF2000000.toInt())
        background = GradientDrawable().apply {
            cornerRadius = dp(24).toFloat()
            setColor(bg)
            setStroke(dp(1), theme.borderColor)
        }
        tvTitle.setTextColor(theme.textPrimary)
        tvArtist.setTextColor(theme.textSecondary)
        btnPrev.setColorFilter(theme.textPrimary)
        btnNext.setColorFilter(theme.textPrimary)
        btnPlayFrame.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(theme.accentColor)
        }
        ivPlayIcon.setColorFilter(if (theme.isLight) Color.WHITE else 0xFF070B14.toInt())
        lastTrackSignature = ""
        refreshState()
    }

    private fun dp(v: Int): Int = (v * context.resources.displayMetrics.density).toInt()
}
