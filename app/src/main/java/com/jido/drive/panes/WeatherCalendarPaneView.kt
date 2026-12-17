package com.jido.drive.panes

import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Live Weather (Open-Meteo free API) + Vietnamese Solar & Lunar Calendar pane.
 */
class WeatherCalendarPaneView(
    context: Context,
    private val getCoordinates: () -> Pair<Double, Double>
) : ScrollView(context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var fetchJob: Job? = null

    private val weatherCard: LinearLayout
    private val tvTemp: TextView
    private val tvWeatherDesc: TextView
    private val tvWindHumid: TextView

    private val calendarCard: LinearLayout
    private val tvSolarDate: TextView
    private val tvLunarDate: TextView

    init {
        isVerticalScrollBarEnabled = false
        isFillViewport = true
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(18), dp(16), dp(18), dp(16))
        }
        addView(root, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))

        // Weather Card
        weatherCard = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(20), dp(22), dp(20), dp(22))
            setOnClickListener { fetchWeather() }
        }
        tvTemp = TextView(context).apply {
            text = "--°C"
            textSize = 50f
            paint.isFakeBoldText = true
            gravity = Gravity.CENTER
        }
        tvWeatherDesc = TextView(context).apply {
            text = "Đang cập nhật thời tiết theo GPS..."
            textSize = 17f
            paint.isFakeBoldText = true
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(4) }
        }
        tvWindHumid = TextView(context).apply {
            text = "Chạm để làm mới"
            textSize = 13f
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(8) }
        }
        weatherCard.addView(tvTemp)
        weatherCard.addView(tvWeatherDesc)
        weatherCard.addView(tvWindHumid)
        root.addView(weatherCard, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ))

        // Lunar Calendar Card
        calendarCard = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(18), dp(18), dp(18), dp(18))
        }
        tvSolarDate = TextView(context).apply {
            textSize = 16f
            paint.isFakeBoldText = true
            gravity = Gravity.CENTER
        }
        tvLunarDate = TextView(context).apply {
            textSize = 14f
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(8) }
        }
        calendarCard.addView(tvSolarDate)
        calendarCard.addView(tvLunarDate)
        root.addView(calendarCard, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(14) })

        refreshCalendar()
        fetchWeather()
    }

    fun refreshCalendar() {
        val solarFmt = SimpleDateFormat("EEEE, dd/MM/yyyy", Locale("vi", "VN"))
        val solarStr = solarFmt.format(Date()).replaceFirstChar { it.uppercase() }
        val lunar = LunarCalendarUtil.today()
        tvSolarDate.text = "📅 Dương lịch: $solarStr"
        tvLunarDate.text = "🌙 Âm lịch: ${lunar.fullLabel()}"
    }

    fun fetchWeather() {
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
                            cur.optInt("weather_code", 0),
                            Pair(cur.optInt("relative_humidity_2m", 0), cur.optDouble("wind_speed_10m", 0.0))
                        )
                    } finally {
                        conn.disconnect()
                    }
                }
            }
            result.onSuccess { (temp, code, extra) ->
                if (!temp.isNaN()) {
                    tvTemp.text = "${temp.roundToInt()}°C"
                    tvWeatherDesc.text = weatherCodeToVietnamese(code)
                    tvWindHumid.text = "Độ ẩm ${extra.first}% · Gió ${extra.second.roundToInt()} km/h"
                }
            }.onFailure {
                tvWeatherDesc.text = "Chưa tải được thời tiết"
                tvWindHumid.text = "Kiểm tra kết nối 4G/Wi-Fi · Chạm để thử lại"
            }
        }
    }

    fun applyTheme(theme: JidoThemePreset) {
        setBackgroundColor(theme.paneBg)
        listOf(weatherCard, calendarCard).forEach { card ->
            card.background = GradientDrawable().apply {
                cornerRadius = dp(16).toFloat()
                setColor(theme.cardBg)
                setStroke(dp(1), theme.borderColor)
            }
        }
        tvTemp.setTextColor(theme.accentColor)
        tvWeatherDesc.setTextColor(theme.textPrimary)
        tvWindHumid.setTextColor(theme.textSecondary)
        tvSolarDate.setTextColor(theme.textPrimary)
        tvLunarDate.setTextColor(theme.accentColor)
    }

    fun onDestroyView() {
        scope.cancel()
    }

    private fun weatherCodeToVietnamese(code: Int): String = when (code) {
        0 -> "☀️ Trời quang mây tạnh"
        1, 2 -> "⛅ Có mây nhẹ"
        3 -> "☁️ Nhiều mây"
        45, 48 -> "🌫 Có sương mù"
        51, 53, 55 -> "🌦 Mưa phùn nhẹ"
        61, 63, 65 -> "🌧 Trời có mưa"
        80, 81, 82 -> "⛈ Mưa rào"
        95, 96, 99 -> "⚡ Có dông sét"
        else -> "🌤 Thời tiết ổn định"
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()
}
