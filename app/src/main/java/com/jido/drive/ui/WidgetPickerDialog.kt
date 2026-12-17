package com.jido.drive.ui

import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.TextUtils
import android.view.Gravity
import android.view.ViewGroup
import android.view.Window
import android.widget.GridLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.jido.drive.R
import com.jido.drive.data.AppRepository
import com.jido.drive.model.AppItem
import com.jido.drive.model.JidoThemePreset
import com.jido.drive.model.PaneModule

/**
 * LuxCar-inspired 2-column frosted glass Widget & App Picker ("Kho Widget Jido Drive").
 * Lets the driver pick any of the 5 built-in live widgets or any installed Android app
 * (MVtube, YouTube, Vietmap Live, Google Maps, etc.) for a dashboard pane.
 */
class WidgetPickerDialog(
    context: Context,
    private val title: String,
    private val theme: JidoThemePreset,
    private val appRepo: AppRepository,
    private val onModuleSelected: (PaneModule) -> Unit,
    private val onAppSelected: (AppItem) -> Unit
) : Dialog(context, R.style.Theme_JidoDrive_Dialog) {

    private var showAppsTab = false
    private lateinit var btnTabWidgets: TextView
    private lateinit var btnTabApps: TextView
    private lateinit var gridContainer: GridLayout

    private data class WidgetCardSpec(
        val module: PaneModule,
        val emoji: String,
        val subtitle: String
    )

    private val widgets = listOf(
        WidgetCardSpec(PaneModule.MAP, "🗺", "Bản đồ trực tiếp & tốc độ km/h"),
        WidgetCardSpec(PaneModule.MEDIA_HUB, "🎵", "Điều khiển MVtube, Spotify, Zing"),
        WidgetCardSpec(PaneModule.ANALOG_CLOCK, "🕰", "Đồng hồ kim ô tô & Âm lịch"),
        WidgetCardSpec(PaneModule.WEATHER_CALENDAR, "🌤", "Thời tiết GPS & Lịch âm Việt"),
        WidgetCardSpec(PaneModule.CONTROL_CENTER, "🎛", "Âm lượng, độ sáng & kết nối")
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestWindowFeature(Window.FEATURE_NO_TITLE)

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(16), dp(20), dp(16))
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
            ).apply { bottomMargin = dp(12) }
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

        // 2-Column Body
        val body = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
            )
        }

        // Left Category Sidebar
        val sidebar = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(dp(190), LinearLayout.LayoutParams.MATCH_PARENT).apply {
                marginEnd = dp(14)
            }
        }
        btnTabWidgets = makeSidebarTab("🧩  Widget Jido (${widgets.size})") {
            showAppsTab = false
            refreshTabs()
            renderGrid()
        }
        val installedCount = appRepo.getInstalledApps().size
        btnTabApps = makeSidebarTab("📱  Ứng dụng ($installedCount)") {
            showAppsTab = true
            refreshTabs()
            renderGrid()
        }
        sidebar.addView(btnTabWidgets)
        sidebar.addView(btnTabApps)

        // Right Scrollable Grid
        val scroll = ScrollView(context).apply {
            isVerticalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f)
        }
        gridContainer = GridLayout(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
        scroll.addView(gridContainer)

        body.addView(sidebar)
        body.addView(scroll)
        root.addView(body)

        setContentView(root)
        window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            val dm = context.resources.displayMetrics
            val w = (dm.widthPixels * 0.78f).toInt().coerceIn(dp(580), dp(980))
            val h = (dm.heightPixels * 0.78f).toInt().coerceIn(dp(380), dp(680))
            setLayout(w, h)
        }

        refreshTabs()
        renderGrid()
    }

    private fun makeSidebarTab(label: String, onClick: () -> Unit): TextView = TextView(context).apply {
        text = label
        textSize = 14f
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(14), dp(14), dp(12), dp(14))
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(8) }
        setOnClickListener { onClick() }
    }

    private fun refreshTabs() {
        fun style(tv: TextView, active: Boolean) {
            tv.paint.isFakeBoldText = active
            tv.setTextColor(if (active) Color.WHITE else theme.textPrimary)
            tv.background = GradientDrawable().apply {
                cornerRadius = dp(14).toFloat()
                setColor(if (active) theme.accentColor else theme.cardBg)
                setStroke(dp(1), if (active) Color.TRANSPARENT else theme.borderColor)
            }
        }
        style(btnTabWidgets, !showAppsTab)
        style(btnTabApps, showAppsTab)
    }

    private fun renderGrid() {
        gridContainer.removeAllViews()
        if (!showAppsTab) {
            gridContainer.columnCount = 2
            widgets.forEachIndexed { idx, spec ->
                val card = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(dp(14), dp(14), dp(14), dp(14))
                    background = GradientDrawable().apply {
                        cornerRadius = dp(16).toFloat()
                        setColor(theme.cardBg)
                        setStroke(dp(1), theme.borderColor)
                    }
                    layoutParams = GridLayout.LayoutParams().apply {
                        width = 0
                        height = dp(88)
                        columnSpec = GridLayout.spec(idx % 2, 1f)
                        setMargins(dp(5), dp(5), dp(5), dp(5))
                    }
                    addView(TextView(context).apply {
                        text = spec.emoji
                        textSize = 28f
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
                        ).apply { marginEnd = dp(12) }
                    })
                    addView(LinearLayout(context).apply {
                        orientation = LinearLayout.VERTICAL
                        addView(TextView(context).apply {
                            text = spec.module.displayName
                            textSize = 15f
                            paint.isFakeBoldText = true
                            setTextColor(theme.textPrimary)
                        })
                        addView(TextView(context).apply {
                            text = spec.subtitle
                            textSize = 11.5f
                            setTextColor(theme.textSecondary)
                            maxLines = 2
                        })
                    })
                    setOnClickListener {
                        onModuleSelected(spec.module)
                        dismiss()
                    }
                }
                gridContainer.addView(card)
            }
        } else {
            gridContainer.columnCount = 4
            val priority = listOf("com.mvtube.car", "com.google.android.youtube", "vn.vietmap.live", "com.google.android.apps.maps")
            val apps = appRepo.getInstalledApps().sortedBy { app ->
                val pIdx = priority.indexOf(app.packageName)
                if (pIdx >= 0) pIdx else 100
            }
            apps.forEachIndexed { idx, app ->
                val tile = LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER
                    setPadding(dp(8), dp(10), dp(8), dp(10))
                    background = GradientDrawable().apply {
                        cornerRadius = dp(14).toFloat()
                        setColor(theme.cardBg)
                        setStroke(dp(1), theme.borderColor)
                    }
                    layoutParams = GridLayout.LayoutParams().apply {
                        width = 0
                        height = dp(92)
                        columnSpec = GridLayout.spec(idx % 4, 1f)
                        setMargins(dp(4), dp(4), dp(4), dp(4))
                    }
                    addView(ImageView(context).apply {
                        setImageDrawable(app.icon)
                        scaleType = ImageView.ScaleType.FIT_CENTER
                        layoutParams = LinearLayout.LayoutParams(dp(44), dp(44))
                    })
                    addView(TextView(context).apply {
                        text = app.label
                        textSize = 11.5f
                        setTextColor(theme.textPrimary)
                        gravity = Gravity.CENTER
                        maxLines = 1
                        ellipsize = TextUtils.TruncateAt.END
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                        ).apply { topMargin = dp(6) }
                    })
                    setOnClickListener {
                        onAppSelected(app)
                        dismiss()
                    }
                }
                gridContainer.addView(tile)
            }
        }
    }

    private fun dp(v: Int): Int = (v * context.resources.displayMetrics.density).toInt()
}
