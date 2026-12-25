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
    private val onOpenMediaApp: () -> Unit
) : LinearLayout(context) {

    private val artFrame: FrameLayout
    private val ivArt: ImageView
    private val tvTitle: TextView
    private val tvArtist: TextView
    private val progressTrack: View
    private val progressFill: View
    private val btnPrev: ImageView
    private val btnPlayFrame: FrameLayout
    private val ivPlayIcon: ImageView
    private val btnNext: ImageView
    private val tvPermHint: TextView

    private var activeTheme = JidoThemePreset.BLUR_DARK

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
            setOnClickListener { onOpenMediaApp() }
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
            setOnClickListener { onOpenMediaApp() }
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

        // Sleek horizontal accent bar
        val progressBox = FrameLayout(context).apply {
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, dp(3)).apply {
                topMargin = dp(12); bottomMargin = dp(12)
            }
        }
        progressTrack = View(context).apply {
            background = GradientDrawable().apply {
                cornerRadius = dp(2).toFloat()
                setColor(0x3394A3B8)
            }
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT
            )
        }
        progressFill = View(context).apply {
            background = GradientDrawable().apply {
                cornerRadius = dp(2).toFloat()
                setColor(0xFF38BDF8.toInt())
            }
            layoutParams = FrameLayout.LayoutParams(dp(48), FrameLayout.LayoutParams.MATCH_PARENT)
        }
        progressBox.addView(progressTrack)
        progressBox.addView(progressFill)
        rightCol.addView(progressBox)

        // 3 Vector Media Controls (Prev · Glowing Cyan Play/Pause · Next)
        val controls = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        btnPrev = ImageView(context).apply {
            setImageResource(R.drawable.ic_media_prev)
            setPadding(dp(10), dp(10), dp(10), dp(10))
            layoutParams = LayoutParams(dp(44), dp(44))
            setOnClickListener {
                JidoMediaNotificationListener.previous(context)
                postDelayed({ refreshState() }, 180L)
            }
        }

        btnPlayFrame = FrameLayout(context).apply {
            layoutParams = LayoutParams(dp(48), dp(48)).apply {
                marginStart = dp(14); marginEnd = dp(14)
            }
            setOnClickListener {
                val cur = JidoMediaNotificationListener.getCurrentState(context)
                if (cur.packageName.isBlank()) {
                    onOpenMediaApp()
                } else {
                    JidoMediaNotificationListener.togglePlayPause(context)
                    postDelayed({ refreshState() }, 180L)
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
            setPadding(dp(10), dp(10), dp(10), dp(10))
            layoutParams = LayoutParams(dp(44), dp(44))
            setOnClickListener {
                JidoMediaNotificationListener.next(context)
                postDelayed({ refreshState() }, 180L)
            }
        }

        controls.addView(btnPrev)
        controls.addView(btnPlayFrame)
        controls.addView(btnNext)
        rightCol.addView(controls)

        tvPermHint = TextView(context).apply {
            text = "Chạm bật quyền đọc Media"
            textSize = 11f
            setTextColor(0xFFF5B731.toInt())
            layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(6)
            }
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

    fun refreshState() {
        val granted = JidoMediaNotificationListener.isPermissionGranted(context)
        tvPermHint.visibility = if (granted) View.GONE else View.VISIBLE

        val ext = JidoMediaNotificationListener.getCurrentState(context)
        if (ext.packageName.isNotBlank()) {
            tvTitle.text = ext.title
            tvArtist.text = ext.artist
            if (ext.artwork != null) ivArt.setImageBitmap(ext.artwork)
            else ivArt.setImageResource(R.drawable.jido_orb_idle)
            ivPlayIcon.setImageResource(if (ext.isPlaying) R.drawable.ic_media_pause else R.drawable.ic_media_play)
            progressFill.visibility = if (ext.isPlaying) View.VISIBLE else View.INVISIBLE
        } else {
            tvTitle.text = "Chưa có nhạc đang phát"
            tvArtist.text = "Chạm mở MVtube · YouTube · Spotify"
            ivArt.setImageResource(R.drawable.jido_orb_idle)
            ivPlayIcon.setImageResource(R.drawable.ic_media_play)
            progressFill.visibility = View.INVISIBLE
        }
    }

    fun applyTheme(theme: JidoThemePreset) {
        activeTheme = theme
        background = GradientDrawable().apply {
            cornerRadius = dp(24).toFloat()
            setColor(if (theme.isLight) theme.cardBg else 0xFF0E1421.toInt())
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
        (progressFill.background as? GradientDrawable)?.setColor(theme.accentColor)
    }

    private fun dp(v: Int): Int = (v * context.resources.displayMetrics.density).toInt()
}
