package com.jido.drive.panes

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import com.jido.drive.model.JidoThemePreset
import com.jido.drive.util.LunarCalendarUtil
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Luxury automotive Analog Clock widget (Porsche / LuxCar dashboard style)
 * with live ticking hands synced to Jido Drive's active glassmorphism theme.
 */
class AnalogClockPaneView(context: Context) : LinearLayout(context) {

    private val clockFace: ClockDialView
    private val tvDigital: TextView
    private val tvDateLunar: TextView
    private var activeTheme: JidoThemePreset = JidoThemePreset.BLUR_DARK
    private val handler = Handler(Looper.getMainLooper())
    private val timeFmt = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
    private val dateFmt = SimpleDateFormat("EEEE, dd/MM/yyyy", Locale("vi", "VN"))

    private val ticker = object : Runnable {
        override fun run() {
            refreshTime()
            handler.postDelayed(this, 1000L)
        }
    }

    init {
        orientation = VERTICAL
        gravity = Gravity.CENTER
        setPadding(dp(12), dp(10), dp(12), dp(10))

        clockFace = ClockDialView(context).apply {
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f)
        }
        tvDigital = TextView(context).apply {
            textSize = 20f
            paint.isFakeBoldText = true
            gravity = Gravity.CENTER
            layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(6)
            }
        }
        tvDateLunar = TextView(context).apply {
            textSize = 12f
            gravity = Gravity.CENTER
            setPadding(dp(12), dp(4), dp(12), dp(4))
            layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(4)
            }
        }

        addView(clockFace)
        addView(tvDigital)
        addView(tvDateLunar)
        applyTheme(activeTheme)
        refreshTime()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        handler.removeCallbacks(ticker)
        handler.post(ticker)
    }

    override fun onDetachedFromWindow() {
        handler.removeCallbacks(ticker)
        super.onDetachedFromWindow()
    }

    fun refreshTime() {
        val cal = Calendar.getInstance()
        clockFace.updateTime(cal)
        tvDigital.text = timeFmt.format(cal.time)
        val solar = dateFmt.format(cal.time).replaceFirstChar { it.uppercase() }
        val lunar = LunarCalendarUtil.today().shortLabel()
        tvDateLunar.text = "$solar · $lunar"
    }

    fun applyTheme(theme: JidoThemePreset) {
        activeTheme = theme
        setBackgroundColor(Color.TRANSPARENT)
        clockFace.applyTheme(theme)
        tvDigital.setTextColor(theme.textPrimary)
        tvDateLunar.setTextColor(theme.accentColor)
        tvDateLunar.background = GradientDrawable().apply {
            cornerRadius = dp(12).toFloat()
            setColor(theme.cardBg)
            setStroke(dp(1), theme.borderColor)
        }
    }

    private fun dp(v: Int): Int = (v * context.resources.displayMetrics.density).toInt()

    private class ClockDialView(context: Context) : View(context) {
        private var hour = 10
        private var minute = 10
        private var second = 0
        private var theme: JidoThemePreset = JidoThemePreset.BLUR_DARK

        private val dialPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        private val tickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
        private val handPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }

        fun applyTheme(t: JidoThemePreset) {
            theme = t
            invalidate()
        }

        fun updateTime(cal: Calendar) {
            hour = cal.get(Calendar.HOUR)
            minute = cal.get(Calendar.MINUTE)
            second = cal.get(Calendar.SECOND)
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val cx = width / 2f
            val cy = height / 2f
            val radius = (min(width, height) / 2f) * 0.88f
            if (radius < 20f) return

            // Dial face
            dialPaint.color = theme.cardBg
            canvas.drawCircle(cx, cy, radius, dialPaint)

            // Outer metallic ring
            ringPaint.strokeWidth = radius * 0.045f
            ringPaint.color = theme.borderColor
            canvas.drawCircle(cx, cy, radius, ringPaint)

            // 12 hour markers (12, 3, 6, 9 emphasized in accent)
            for (i in 0 until 12) {
                val angle = Math.toRadians((i * 30 - 90).toDouble())
                val isQuarter = i % 3 == 0
                val inner = radius * if (isQuarter) 0.76f else 0.84f
                val outer = radius * 0.92f
                tickPaint.strokeWidth = radius * if (isQuarter) 0.045f else 0.022f
                tickPaint.color = if (isQuarter) theme.accentColor else theme.textSecondary
                canvas.drawLine(
                    cx + (inner * cos(angle)).toFloat(),
                    cy + (inner * sin(angle)).toFloat(),
                    cx + (outer * cos(angle)).toFloat(),
                    cy + (outer * sin(angle)).toFloat(),
                    tickPaint
                )
            }

            // Hour hand
            val hrAngle = Math.toRadians(((hour + minute / 60.0) * 30.0 - 90.0))
            handPaint.color = theme.textPrimary
            handPaint.strokeWidth = radius * 0.06f
            canvas.drawLine(
                cx, cy,
                cx + (radius * 0.50f * cos(hrAngle)).toFloat(),
                cy + (radius * 0.50f * sin(hrAngle)).toFloat(),
                handPaint
            )

            // Minute hand
            val minAngle = Math.toRadians(((minute + second / 60.0) * 6.0 - 90.0))
            handPaint.color = theme.textPrimary
            handPaint.strokeWidth = radius * 0.04f
            canvas.drawLine(
                cx, cy,
                cx + (radius * 0.72f * cos(minAngle)).toFloat(),
                cy + (radius * 0.72f * sin(minAngle)).toFloat(),
                handPaint
            )

            // Second hand (accent)
            val secAngle = Math.toRadians((second * 6.0 - 90.0))
            handPaint.color = theme.accentColor
            handPaint.strokeWidth = radius * 0.02f
            canvas.drawLine(
                cx - (radius * 0.14f * cos(secAngle)).toFloat(),
                cy - (radius * 0.14f * sin(secAngle)).toFloat(),
                cx + (radius * 0.80f * cos(secAngle)).toFloat(),
                cy + (radius * 0.80f * sin(secAngle)).toFloat(),
                handPaint
            )

            // Center cap
            dialPaint.color = theme.accentColor
            canvas.drawCircle(cx, cy, radius * 0.06f, dialPaint)
        }
    }
}
