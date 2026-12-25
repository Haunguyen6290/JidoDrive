package com.jido.drive.panes

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.jido.drive.R
import com.jido.drive.model.JidoThemePreset
import com.jido.drive.util.LunarCalendarUtil
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.roundToInt

/**
 * DUDU OS 7-inspired Borderless Weather & Vietnamese Lunar Calendar Card:
 * - Deep navy-indigo gradient card with crisp custom-drawn vector weather icon (ZERO emojis!).
 * - Large bold temperature, condition, wind/humidity, and Vietnamese Lunar Calendar line.
 * - Tapping opens the full Monthly Lunar Calendar dialog.
 */
class DuduWeatherCardView(
    context: Context,
    private val getCoordinates: () -> Pair<Double, Double>,
    private val onOpenCalendar: () -> Unit
) : LinearLayout(context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var fetchJob: Job? = null

    private val weatherIcon: WeatherVectorView
    private val tvTemp: TextView
    private val tvCondition: TextView
    private val tvDetails: TextView
    private val tvLunar: TextView
    private val ivCal: ImageView

    private var activeTheme = JidoThemePreset.BLUR_DARK
    private var lastWeatherSuccessMs: Long = 0L
    private var lastWeatherAttemptMs: Long = 0L

    init {
        orientation = VERTICAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(20), dp(14), dp(20), dp(14))
        setOnClickListener { onOpenCalendar() }

        // Top Row: Vector Weather Icon + Huge Bold Temperature
        val topRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        weatherIcon = WeatherVectorView(context).apply {
            layoutParams = LayoutParams(dp(46), dp(46)).apply { marginEnd = dp(12) }
        }
        tvTemp = TextView(context).apply {
            text = "--°C"
            textSize = 36f
            paint.isFakeBoldText = true
            setTextColor(Color.WHITE)
        }
        topRow.addView(weatherIcon)
        topRow.addView(tvTemp)
        addView(topRow)

        tvCondition = TextView(context).apply {
            text = "Đang cập nhật thời tiết..."
            textSize = 15f
            paint.isFakeBoldText = true
            setTextColor(Color.WHITE)
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(4)
            }
        }
        addView(tvCondition)

        tvDetails = TextView(context).apply {
            text = "Độ ẩm --% · Gió -- km/h"
            textSize = 12.5f
            setTextColor(0xFF94A3B8.toInt())
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(2)
            }
        }
        addView(tvDetails)

        // Bottom Lunar Calendar Row (crisp vector icon + lunar date)
        val lunarRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(10)
            }
        }
        ivCal = ImageView(context).apply {
            setImageResource(R.drawable.ic_calendar_mini)
            alpha = 0.85f
            layoutParams = LayoutParams(dp(15), dp(15)).apply { marginEnd = dp(7) }
        }
        tvLunar = TextView(context).apply {
            textSize = 12.5f
            setTextColor(0xFFCBD5E1.toInt())
        }
        lunarRow.addView(ivCal)
        lunarRow.addView(tvLunar)
        addView(lunarRow)

        applyTheme(activeTheme)
        refreshCalendar()
        fetchWeather()
    }

    fun refreshCalendar() {
        val lunar = LunarCalendarUtil.today()
        tvLunar.text = "${lunar.day}/${lunar.month} Âm lịch · ${lunar.canChiYear}"
    }

    fun fetchWeatherIfNeeded() {
        val now = System.currentTimeMillis()
        if (lastWeatherSuccessMs == 0L) {
            // Retry every 30s if initial boot fetch failed offline (4G SIM boot delay)
            if (now - lastWeatherAttemptMs >= 30_000L) fetchWeather()
        } else if (now - lastWeatherSuccessMs >= 30 * 60_000L) {
            // Auto-refresh every 30 minutes
            fetchWeather()
        }
    }

    fun fetchWeather() {
        lastWeatherAttemptMs = System.currentTimeMillis()
        fetchJob?.cancel()
        val (lat, lon) = getCoordinates()
        fetchJob = scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val url = "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon&current=temperature_2m,relative_humidity_2m,weather_code,wind_speed_10m&timezone=Asia%2FBangkok"
                    val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                        connectTimeout = 10_000
                        readTimeout = 10_000
                    }
                    try {
                        val body = conn.inputStream.bufferedReader().use { it.readText() }
                        val cur = JSONObject(body).getJSONObject("current")
                        Triple(
                            cur.optDouble("temperature_2m", Double.NaN),
                            cur.optInt("weather_code", 1),
                            Pair(cur.optInt("relative_humidity_2m", 0), cur.optDouble("wind_speed_10m", 0.0))
                        )
                    } finally {
                        conn.disconnect()
                    }
                }
            }
            result.onSuccess { (temp, code, extra) ->
                if (!temp.isNaN()) {
                    lastWeatherSuccessMs = System.currentTimeMillis()
                    tvTemp.text = "${temp.roundToInt()}°C"
                    tvCondition.text = weatherCodeLabel(code)
                    tvDetails.text = "Độ ẩm ${extra.first}% · Gió ${extra.second.roundToInt()} km/h"
                    weatherIcon.setWeatherCode(code)
                }
            }.onFailure {
                if (lastWeatherSuccessMs == 0L) {
                    tvCondition.text = "Chưa tải được thời tiết"
                    tvDetails.text = "Tự động thử lại khi có 4G/Wi-Fi"
                }
            }
        }
    }

    fun applyTheme(theme: JidoThemePreset) {
        activeTheme = theme
        val startColor = if (theme.isLight) theme.cardBg else ((theme.paneBg and 0x00FFFFFF) or 0xF2000000.toInt())
        val endColor = if (theme.isLight) theme.headerBg else ((theme.headerBg and 0x00FFFFFF) or 0xF5000000.toInt())
        background = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(startColor, endColor)
        ).apply {
            cornerRadius = dp(24).toFloat()
            setStroke(dp(1), theme.borderColor)
        }
        tvTemp.setTextColor(theme.textPrimary)
        tvCondition.setTextColor(theme.textPrimary)
        tvDetails.setTextColor(theme.textSecondary)
        tvLunar.setTextColor(theme.textSecondary)
        ivCal.setColorFilter(theme.textSecondary)
        weatherIcon.setLightTheme(theme.isLight)
    }

    fun onDestroyView() {
        scope.cancel()
    }

    private fun weatherCodeLabel(code: Int): String = when (code) {
        0 -> "Trời quang mây tạnh"
        1, 2 -> "Có mây nhẹ"
        3 -> "Nhiều mây"
        45, 48 -> "Có sương mù"
        51, 53, 55 -> "Mưa phùn nhẹ"
        61, 63, 65 -> "Trời có mưa"
        80, 81, 82 -> "Mưa rào"
        95, 96, 99 -> "Có dông sét"
        else -> "Thời tiết ổn định"
    }

    private fun dp(v: Int): Int = (v * context.resources.displayMetrics.density).toInt()

    /** Crisp custom Canvas vector weather icon (Sun + Cloud + Raindrops — zero emoji!). */
    private class WeatherVectorView(context: Context) : View(context) {
        private var code: Int = 1
        private val sunPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFACC15.toInt() }
        private val cloudPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFF1F5F9.toInt() }
        private val rainPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF38BDF8.toInt()
            strokeCap = Paint.Cap.ROUND
        }
        private val cloudRect = RectF()

        fun setWeatherCode(wmoCode: Int) {
            code = wmoCode
            invalidate()
        }

        fun setLightTheme(isLight: Boolean) {
            cloudPaint.color = if (isLight) 0xFF64748B.toInt() else 0xFFF1F5F9.toInt()
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val w = width.toFloat()
            val h = height.toFloat()
            if (w < 16f) return

            val isClear = code == 0
            val isRain = code in 51..99

            // Sun orb
            if (isClear || code in 1..2) {
                val sr = if (isClear) w * 0.28f else w * 0.21f
                val sx = if (isClear) w * 0.5f else w * 0.62f
                val sy = if (isClear) h * 0.5f else h * 0.34f
                canvas.drawCircle(sx, sy, sr, sunPaint)
            }

            // Crisp vector cloud
            if (!isClear) {
                val baseY = if (isRain) h * 0.64f else h * 0.74f
                cloudRect.set(w * 0.14f, baseY - h * 0.24f, w * 0.84f, baseY)
                canvas.drawRoundRect(cloudRect, h * 0.12f, h * 0.12f, cloudPaint)
                canvas.drawCircle(w * 0.36f, baseY - h * 0.22f, w * 0.17f, cloudPaint)
                canvas.drawCircle(w * 0.58f, baseY - h * 0.18f, w * 0.14f, cloudPaint)
            }

            // Raindrops
            if (isRain) {
                rainPaint.strokeWidth = w * 0.065f
                canvas.drawLine(w * 0.32f, h * 0.72f, w * 0.27f, h * 0.88f, rainPaint)
                canvas.drawLine(w * 0.52f, h * 0.72f, w * 0.47f, h * 0.88f, rainPaint)
                canvas.drawLine(w * 0.70f, h * 0.72f, w * 0.65f, h * 0.88f, rainPaint)
            }
        }
    }
}
