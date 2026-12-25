package com.jido.drive.panes

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SweepGradient
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.jido.drive.R
import com.jido.drive.model.JidoThemePreset

/**
 * DUDU OS 7-inspired Borderless Hero Cockpit Card:
 * - Shows a 3D luxury SUV studio render on a deep obsidian floor + glowing Canvas Arc Speedometer
 *   driven by real GPS speed (with Vietmap-style ±km/h offset calibration).
 * - Tapping "Mở Bản đồ" switches smoothly to the live OpenStreetMap view right inside this card
 *   (or tapping "Xe 3D" switches back); long-press launches Vietmap Live / Google Maps directly.
 */
class DuduHeroCockpitView(
    context: Context,
    private val mapPaneView: MapPaneView,
    private val onOpenExternalNav: () -> Unit
) : FrameLayout(context) {

    private val cockpitLayer: FrameLayout
    private val mapLayer: FrameLayout
    private val ivCarHero: ImageView
    private val arcGauge: ArcSpeedometerView
    private val tvGpsStatus: TextView
    private val btnToggleMap: LinearLayout
    private val btnBackToCar: TextView

    private var showingMap = false
    private var activeTheme: JidoThemePreset = JidoThemePreset.BLUR_DARK

    init {
        clipToOutline = true

        // 1. 3D Car Cockpit Layer
        cockpitLayer = FrameLayout(context).apply {
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
        }

        ivCarHero = ImageView(context).apply {
            setImageResource(R.drawable.bg_dudu_hero_car)
            scaleType = ImageView.ScaleType.CENTER_CROP
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
        }
        cockpitLayer.addView(ivCarHero)

        // Left-side glowing Arc Speedometer + GPS badge
        val leftOverlay = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(18), dp(18), dp(8), dp(14))
            layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT, Gravity.START)
        }

        arcGauge = ArcSpeedometerView(context).apply {
            val size = if (resources.displayMetrics.heightPixels / resources.displayMetrics.density < 520f) dp(138) else dp(176)
            layoutParams = LinearLayout.LayoutParams(size, size)
        }
        leftOverlay.addView(arcGauge)

        tvGpsStatus = TextView(context).apply {
            text = "GPS sẵn sàng"
            textSize = 11.5f
            setTextColor(0xFF94A3B8.toInt())
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(4) }
        }
        leftOverlay.addView(tvGpsStatus)

        // Spacer pushing "Mở Bản đồ" pill cleanly to bottom-left
        leftOverlay.addView(View(context).apply {
            layoutParams = LinearLayout.LayoutParams(1, 0, 1f)
        })

        // Clean pill button "Mở Bản đồ" (with crisp vector nav arrow — zero emoji!)
        btnToggleMap = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(9), dp(16), dp(9))
            background = GradientDrawable().apply {
                cornerRadius = dp(20).toFloat()
                setColor(0xD9101929.toInt())
                setStroke(dp(1), 0x55FFFFFF.toInt())
            }
            addView(ImageView(context).apply {
                setImageResource(R.drawable.ic_nav_arrow)
                layoutParams = LinearLayout.LayoutParams(dp(15), dp(15)).apply { marginEnd = dp(7) }
            })
            addView(TextView(context).apply {
                text = "Mở Bản đồ"
                textSize = 13f
                paint.isFakeBoldText = true
                setTextColor(Color.WHITE)
            })
            setOnClickListener { setMapVisible(true) }
            setOnLongClickListener {
                onOpenExternalNav()
                true
            }
        }
        leftOverlay.addView(btnToggleMap)
        cockpitLayer.addView(leftOverlay)

        // 2. Live OpenStreetMap Layer (toggled in-place!)
        mapLayer = FrameLayout(context).apply {
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
            visibility = View.GONE
        }
        (mapPaneView.parent as? android.view.ViewGroup)?.removeView(mapPaneView)
        mapLayer.addView(mapPaneView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))

        btnBackToCar = TextView(context).apply {
            text = "‹ Buồng lái 3D"
            textSize = 12.5f
            paint.isFakeBoldText = true
            setTextColor(Color.WHITE)
            setPadding(dp(14), dp(8), dp(14), dp(8))
            background = GradientDrawable().apply {
                cornerRadius = dp(18).toFloat()
                setColor(0xE60D1524.toInt())
                setStroke(dp(1), 0x6638BDF8.toInt())
            }
            layoutParams = LayoutParams(
                LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT,
                Gravity.TOP or Gravity.END
            ).apply { topMargin = dp(12); marginEnd = dp(12) }
            setOnClickListener { setMapVisible(false) }
        }
        mapLayer.addView(btnBackToCar)

        addView(cockpitLayer)
        addView(mapLayer)
        applyTheme(activeTheme)
    }

    fun setMapVisible(showMap: Boolean) {
        showingMap = showMap
        cockpitLayer.visibility = if (showMap) View.GONE else View.VISIBLE
        mapLayer.visibility = if (showMap) View.VISIBLE else View.GONE
    }

    fun isShowingMap(): Boolean = showingMap

    fun updateSpeed(displayKmh: Int, gpsFixed: Boolean) {
        arcGauge.setSpeed(displayKmh)
        tvGpsStatus.text = if (gpsFixed) "GPS hoạt động" else "Đang bắt GPS..."
        tvGpsStatus.setTextColor(if (gpsFixed) activeTheme.accentColor else 0xFF94A3B8.toInt())
    }

    fun applyTheme(theme: JidoThemePreset) {
        activeTheme = theme
        background = GradientDrawable().apply {
            cornerRadius = dp(24).toFloat()
            setColor(0xFF070C16.toInt())
            setStroke(dp(1), theme.borderColor)
        }
        arcGauge.setAccentColor(theme.accentColor)
        mapPaneView.applyTheme(theme)
    }

    private fun dp(v: Int): Int = (v * context.resources.displayMetrics.density).toInt()

    /**
     * Custom Canvas-drawn DUDU OS 7 Glowing Arc Speedometer (0..160 km/h).
     */
    private class ArcSpeedometerView(context: Context) : View(context) {
        private var speedKmh: Int = 0
        private var accentColor: Int = 0xFF38BDF8.toInt()

        private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            color = 0x3364748B
        }
        private val progressPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
        }
        private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val numPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textAlign = Paint.Align.CENTER
            isFakeBoldText = true
        }
        private val unitPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFCBD5E1.toInt()
            textAlign = Paint.Align.CENTER
        }
        private val arcBounds = RectF()

        fun setSpeed(kmh: Int) {
            val clamped = kmh.coerceIn(0, 240)
            if (clamped != speedKmh) {
                speedKmh = clamped
                invalidate()
            }
        }

        fun setAccentColor(color: Int) {
            accentColor = color
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val w = width.toFloat()
            val h = height.toFloat()
            if (w < 40f || h < 40f) return

            val cx = w / 2f
            val cy = h / 2f
            val stroke = w * 0.055f
            val radius = (minOf(w, h) / 2f) - stroke * 1.4f

            // Soft inner cyan radial glow behind speedometer
            val glowColor = (accentColor and 0x00FFFFFF) or 0x26000000
            glowPaint.shader = RadialGradient(
                cx, cy, radius * 1.05f,
                intArrayOf(glowColor, Color.TRANSPARENT),
                floatArrayOf(0.2f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawCircle(cx, cy, radius * 1.05f, glowPaint)

            arcBounds.set(cx - radius, cy - radius, cx + radius, cy + radius)

            // Outer subtle ring
            trackPaint.strokeWidth = stroke
            canvas.drawArc(arcBounds, 135f, 270f, false, trackPaint)

            // Active glowing speed arc (always shows a crisp minimum 18° accent highlight even at 0 km/h)
            val fraction = (speedKmh / 140f).coerceIn(0f, 1f)
            val sweep = (18f + fraction * 252f).coerceAtMost(270f)
            progressPaint.strokeWidth = stroke
            progressPaint.color = accentColor
            progressPaint.setShadowLayer(stroke * 1.2f, 0f, 0f, accentColor)
            canvas.drawArc(arcBounds, 135f, sweep, false, progressPaint)

            // Huge crisp white speed digits
            numPaint.textSize = w * 0.30f
            val numY = cy + numPaint.textSize * 0.16f
            canvas.drawText(speedKmh.toString(), cx, numY, numPaint)

            // Unit "km/h"
            unitPaint.textSize = w * 0.095f
            canvas.drawText("km/h", cx, numY + unitPaint.textSize * 1.45f, unitPaint)
        }
    }
}
