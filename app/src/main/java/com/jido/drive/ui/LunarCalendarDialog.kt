package com.jido.drive.ui

import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.view.Window
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.jido.drive.R
import com.jido.drive.model.JidoThemePreset
import com.jido.drive.util.LunarCalendarUtil
import java.util.Calendar

/**
 * LuxCar-inspired frosted glass Monthly Calendar with Vietnamese Lunar Calendar.
 * Opened by tapping the Clock / Date pill on the Jido Drive Dock.
 */
class LunarCalendarDialog(
    context: Context,
    private val theme: JidoThemePreset
) : Dialog(context, R.style.Theme_JidoDrive_Dialog) {

    private var displayYear: Int = 2026
    private var displayMonth: Int = 0 // 0-based Calendar.MONTH
    private var selectedDay: Int = 1

    private lateinit var tvMonthTitle: TextView
    private lateinit var tvSelectedFooter: TextView
    private lateinit var gridDays: GridLayout

    private val todayCal = Calendar.getInstance()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestWindowFeature(Window.FEATURE_NO_TITLE)

        displayYear = todayCal.get(Calendar.YEAR)
        displayMonth = todayCal.get(Calendar.MONTH)
        selectedDay = todayCal.get(Calendar.DAY_OF_MONTH)

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22), dp(18), dp(22), dp(18))
            background = GradientDrawable().apply {
                cornerRadius = dp(24).toFloat()
                setColor(theme.dialogBg)
                setStroke(dp(1), theme.borderColor)
            }
        }

        // Top Header: < Month Title > [Hôm nay] [✕]
        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val btnPrev = makeHeaderBtn("‹") {
            if (displayMonth == 0) {
                displayMonth = 11; displayYear--
            } else displayMonth--
            selectedDay = 1
            renderCalendar()
        }
        val btnNext = makeHeaderBtn("›") {
            if (displayMonth == 11) {
                displayMonth = 0; displayYear++
            } else displayMonth++
            selectedDay = 1
            renderCalendar()
        }

        tvMonthTitle = TextView(context).apply {
            textSize = 19f
            paint.isFakeBoldText = true
            setTextColor(theme.textPrimary)
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }

        val btnToday = TextView(context).apply {
            text = "Hôm nay"
            textSize = 13f
            paint.isFakeBoldText = true
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(dp(14), dp(8), dp(14), dp(8))
            background = GradientDrawable().apply {
                cornerRadius = dp(14).toFloat()
                setColor(theme.accentColor)
            }
            setOnClickListener {
                displayYear = todayCal.get(Calendar.YEAR)
                displayMonth = todayCal.get(Calendar.MONTH)
                selectedDay = todayCal.get(Calendar.DAY_OF_MONTH)
                renderCalendar()
            }
        }

        val btnClose = makeHeaderBtn("✕") { dismiss() }

        header.addView(btnPrev)
        header.addView(tvMonthTitle)
        header.addView(btnNext)
        header.addView(btnToday, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { marginStart = dp(12); marginEnd = dp(8) })
        header.addView(btnClose)
        root.addView(header)

        // Weekday row (T2..CN)
        val weekRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(14); bottomMargin = dp(6) }
        }
        listOf("T2", "T3", "T4", "T5", "T6", "T7", "CN").forEachIndexed { idx, label ->
            val tv = TextView(context).apply {
                text = label
                textSize = 13f
                paint.isFakeBoldText = true
                gravity = Gravity.CENTER
                setTextColor(if (idx == 6) 0xFFEF4444.toInt() else theme.textSecondary)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            weekRow.addView(tv)
        }
        root.addView(weekRow)

        // 7-column day grid
        gridDays = GridLayout(context).apply {
            columnCount = 7
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
        root.addView(gridDays)

        // Footer showing selected date Solar + Lunar details
        tvSelectedFooter = TextView(context).apply {
            textSize = 14f
            paint.isFakeBoldText = true
            setTextColor(theme.textPrimary)
            gravity = Gravity.CENTER
            setPadding(dp(12), dp(10), dp(12), dp(10))
            background = GradientDrawable().apply {
                cornerRadius = dp(14).toFloat()
                setColor(theme.cardBg)
                setStroke(dp(1), theme.borderColor)
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(12) }
        }
        root.addView(tvSelectedFooter)

        setContentView(root)
        window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            val dm = context.resources.displayMetrics
            val w = (dm.widthPixels * 0.58f).toInt().coerceIn(dp(440), dp(760))
            setLayout(w, ViewGroup.LayoutParams.WRAP_CONTENT)
        }

        renderCalendar()
    }

    private fun renderCalendar() {
        val lunarMid = LunarCalendarUtil.convertSolar2Lunar(15, displayMonth + 1, displayYear, 7.0)
        tvMonthTitle.text = "Tháng ${displayMonth + 1} / $displayYear · ${lunarMid.canChiYear}"

        gridDays.removeAllViews()
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, displayYear)
            set(Calendar.MONTH, displayMonth)
            set(Calendar.DAY_OF_MONTH, 1)
        }
        val firstDow = cal.get(Calendar.DAY_OF_WEEK) // Sun=1, Mon=2..Sat=7
        val leadingBlanks = if (firstDow == Calendar.SUNDAY) 6 else firstDow - Calendar.MONDAY
        val daysInMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        val totalCells = ((leadingBlanks + daysInMonth + 6) / 7) * 7

        val todayY = todayCal.get(Calendar.YEAR)
        val todayM = todayCal.get(Calendar.MONTH)
        val todayD = todayCal.get(Calendar.DAY_OF_MONTH)

        for (cell in 0 until totalCells) {
            val dayNum = cell - leadingBlanks + 1
            val cellView = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(dp(4), dp(6), dp(4), dp(6))
                layoutParams = GridLayout.LayoutParams().apply {
                    width = 0
                    height = dp(52)
                    columnSpec = GridLayout.spec(cell % 7, 1f)
                    setMargins(dp(2), dp(2), dp(2), dp(2))
                }
            }

            if (dayNum in 1..daysInMonth) {
                val isToday = (displayYear == todayY && displayMonth == todayM && dayNum == todayD)
                val isSelected = (dayNum == selectedDay)
                val isSunday = (cell % 7 == 6)
                val lunar = LunarCalendarUtil.convertSolar2Lunar(dayNum, displayMonth + 1, displayYear, 7.0)
                val isSpecialLunar = (lunar.day == 1 || lunar.day == 15)

                cellView.background = GradientDrawable().apply {
                    cornerRadius = dp(12).toFloat()
                    when {
                        isToday -> setColor(theme.accentColor)
                        isSelected -> {
                            setColor(theme.cardBg)
                            setStroke(dp(2), theme.accentColor)
                        }
                        else -> setColor(Color.TRANSPARENT)
                    }
                }

                val tvSolar = TextView(context).apply {
                    text = dayNum.toString()
                    textSize = 15f
                    paint.isFakeBoldText = isToday || isSelected
                    setTextColor(
                        when {
                            isToday -> Color.WHITE
                            isSunday -> 0xFFEF4444.toInt()
                            else -> theme.textPrimary
                        }
                    )
                }

                val lunarStr = if (lunar.day == 1) "${lunar.day}/${lunar.month}" else "${lunar.day}"
                val tvLunar = TextView(context).apply {
                    text = lunarStr
                    textSize = 10.5f
                    paint.isFakeBoldText = isSpecialLunar
                    setTextColor(
                        when {
                            isToday -> 0xFFE0F2FE.toInt()
                            isSpecialLunar -> theme.accentColor
                            else -> theme.textSecondary
                        }
                    )
                }

                cellView.addView(tvSolar)
                cellView.addView(tvLunar)
                cellView.setOnClickListener {
                    selectedDay = dayNum
                    renderCalendar()
                }
            }

            gridDays.addView(cellView)
        }

        val selDaySafe = selectedDay.coerceIn(1, daysInMonth)
        val selLunar = LunarCalendarUtil.convertSolar2Lunar(selDaySafe, displayMonth + 1, displayYear, 7.0)
        tvSelectedFooter.text = "Dương lịch: $selDaySafe/${displayMonth + 1}/$displayYear  ·  Âm lịch: ${selLunar.fullLabel()}"
    }

    private fun makeHeaderBtn(label: String, onClick: () -> Unit): TextView =
        TextView(context).apply {
            text = label
            textSize = 18f
            paint.isFakeBoldText = true
            setTextColor(theme.textPrimary)
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                cornerRadius = dp(14).toFloat()
                setColor(theme.cardBg)
                setStroke(dp(1), theme.borderColor)
            }
            layoutParams = LinearLayout.LayoutParams(dp(42), dp(42))
            setOnClickListener { onClick() }
        }

    private fun dp(v: Int): Int = (v * context.resources.displayMetrics.density).toInt()
}
