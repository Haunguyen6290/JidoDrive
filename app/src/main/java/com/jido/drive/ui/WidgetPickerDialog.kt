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
import android.widget.ScrollView
import android.widget.TextView
import com.jido.drive.R
import com.jido.drive.model.JidoThemePreset
import com.jido.drive.model.PaneModule

/**
 * Frosted glass Widget Picker ("Kho Widget Jido Drive") — 100% plug-and-play,
 * zero Freeform/Developer Options required.
 */
class WidgetPickerDialog(
    context: Context,
    private val title: String,
    private val theme: JidoThemePreset,
    private val onModuleSelected: (PaneModule) -> Unit
) : Dialog(context, R.style.Theme_JidoDrive_Dialog) {

    private data class WidgetCardSpec(
        val module: PaneModule,
        val emoji: String,
        val subtitle: String
    )

    private val widgets = listOf(
        WidgetCardSpec(PaneModule.MAP, "🗺", "Bản đồ OpenStreetMap & tốc độ GPS hiệu chỉnh"),
        WidgetCardSpec(PaneModule.MEDIA_HUB, "🎵", "Điều khiển MVtube, YouTube, Spotify, Zing MP3"),
        WidgetCardSpec(PaneModule.ANALOG_CLOCK, "🕰", "Đồng hồ kim ô tô & ngày Âm lịch"),
        WidgetCardSpec(PaneModule.WEATHER_CALENDAR, "🌤", "Thời tiết trực tiếp theo GPS & Lịch âm Việt"),
        WidgetCardSpec(PaneModule.CONTROL_CENTER, "🎛", "Âm lượng, độ sáng, Wi-Fi, Bluetooth & Sáng/Tối")
    )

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
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(14) }
        }
        header.addView(TextView(context).apply {
            text = title
            textSize = 19f
            paint.isFakeBoldText = true
            setTextColor(theme.textPrimary)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        header.addView(TextView(context).apply {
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
            layoutParams = LinearLayout.LayoutParams(dp(42), dp(42))
            setOnClickListener { dismiss() }
        })
        root.addView(header)

        // 2-Column Widget Grid
        val scroll = ScrollView(context).apply {
            isVerticalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
        val grid = GridLayout(context).apply {
            columnCount = 2
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

        widgets.forEachIndexed { idx, spec ->
            val card = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(16), dp(14), dp(16), dp(14))
                background = GradientDrawable().apply {
                    cornerRadius = dp(16).toFloat()
                    setColor(theme.cardBg)
                    setStroke(dp(1), theme.borderColor)
                }
                layoutParams = GridLayout.LayoutParams().apply {
                    width = 0
                    height = dp(92)
                    columnSpec = GridLayout.spec(idx % 2, 1f)
                    setMargins(dp(5), dp(5), dp(5), dp(5))
                }
                addView(TextView(context).apply {
                    text = spec.emoji
                    textSize = 30f
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { marginEnd = dp(14) }
                })
                addView(LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    addView(TextView(context).apply {
                        text = spec.module.displayName
                        textSize = 15.5f
                        paint.isFakeBoldText = true
                        setTextColor(theme.textPrimary)
                    })
                    addView(TextView(context).apply {
                        text = spec.subtitle
                        textSize = 12f
                        setTextColor(theme.textSecondary)
                        maxLines = 2
                    })
                })
                setOnClickListener {
                    onModuleSelected(spec.module)
                    dismiss()
                }
            }
            grid.addView(card)
        }

        scroll.addView(grid)
        root.addView(scroll)

        setContentView(root)
        window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            val dm = context.resources.displayMetrics
            val w = (dm.widthPixels * 0.72f).toInt().coerceIn(dp(520), dp(860))
            setLayout(w, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
    }

    private fun dp(v: Int): Int = (v * context.resources.displayMetrics.density).toInt()
}
