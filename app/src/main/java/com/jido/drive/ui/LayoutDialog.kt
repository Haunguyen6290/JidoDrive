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
import android.widget.Toast
import com.jido.drive.R
import com.jido.drive.data.AppRepository
import com.jido.drive.data.PrefsManager
import com.jido.drive.model.JidoThemePreset
import com.jido.drive.model.PaneModule
import com.jido.drive.model.SplitLayoutMode
import com.jido.drive.model.SplitPreset

/**
 * LuxCar-inspired frosted glass 7-Layout Split-Screen Picker + Saved Presets.
 */
class LayoutDialog(
    context: Context,
    private val prefs: PrefsManager,
    private val appRepo: AppRepository,
    private val theme: JidoThemePreset,
    private val onLayoutModeSelected: (SplitLayoutMode) -> Unit,
    private val onCommitRelaunch: () -> Unit,
    private val onSwapPanes: () -> Unit,
    private val onApplyPreset: (SplitPreset) -> Unit
) : Dialog(context, R.style.Theme_JidoDrive_Dialog) {

    private var changed = false
    private lateinit var layoutGrid: GridLayout
    private lateinit var presetsCol: LinearLayout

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
            text = "Bố cục chia màn hình (7 kiểu)"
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

        val scroll = ScrollView(context).apply {
            isVerticalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
            )
        }
        val content = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(content)

        // 7 Layout Cards Grid (4 columns)
        layoutGrid = GridLayout(context).apply {
            columnCount = 4
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(12) }
        }
        content.addView(layoutGrid)

        // Quick Action Row: Swap Panes + Save Current Preset
        val actionRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(14) }
        }
        val btnSwap = makeActionBtn("⇄  Hoán đổi vị trí ô", false) {
            changed = false
            onSwapPanes()
            dismiss()
        }
        val btnSave = makeActionBtn("★  Lưu cặp ô hiện tại", true) {
            val l = prefs.leftPanePackage.orEmpty()
            val r = prefs.rightPanePackage.orEmpty()
            if (l.isBlank() && r.isBlank()) {
                Toast.makeText(context, "Hãy chọn ít nhất 1 ô trước khi lưu", Toast.LENGTH_SHORT).show()
            } else {
                prefs.addPreset(l, r, prefs.splitRatioPercent)
                renderPresets()
                Toast.makeText(context, "Đã lưu bộ cài sẵn", Toast.LENGTH_SHORT).show()
            }
        }
        actionRow.addView(btnSwap, LinearLayout.LayoutParams(0, dp(46), 1f).apply { marginEnd = dp(8) })
        actionRow.addView(btnSave, LinearLayout.LayoutParams(0, dp(46), 1f))
        content.addView(actionRow)

        // Saved Presets
        content.addView(TextView(context).apply {
            text = "BỘ CÀI SẴN ĐÃ LƯU"
            textSize = 11.5f
            paint.isFakeBoldText = true
            setTextColor(theme.accentColor)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(6) }
        })
        presetsCol = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        content.addView(presetsCol)

        root.addView(scroll)
        setContentView(root)

        window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            val dm = context.resources.displayMetrics
            val w = (dm.widthPixels * 0.72f).toInt().coerceIn(dp(540), dp(900))
            val h = (dm.heightPixels * 0.76f).toInt().coerceIn(dp(380), dp(640))
            setLayout(w, h)
        }

        renderLayoutCards()
        renderPresets()

        setOnDismissListener {
            if (changed) onCommitRelaunch()
        }
    }

    private fun renderLayoutCards() {
        layoutGrid.removeAllViews()
        val active = prefs.splitLayoutMode
        SplitLayoutMode.entries.forEachIndexed { idx, mode ->
            val selected = mode == active
            val card = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(dp(8), dp(10), dp(8), dp(10))
                background = GradientDrawable().apply {
                    cornerRadius = dp(16).toFloat()
                    setColor(if (selected) theme.accentColor else theme.cardBg)
                    setStroke(dp(1), if (selected) Color.TRANSPARENT else theme.borderColor)
                }
                layoutParams = GridLayout.LayoutParams().apply {
                    width = 0
                    height = dp(82)
                    columnSpec = GridLayout.spec(idx % 4, 1f)
                    setMargins(dp(4), dp(4), dp(4), dp(4))
                }
                addView(TextView(context).apply {
                    text = mode.icon
                    textSize = 18f
                    gravity = Gravity.CENTER
                    setTextColor(if (selected) Color.WHITE else theme.accentColor)
                })
                addView(TextView(context).apply {
                    text = mode.label
                    textSize = 13f
                    paint.isFakeBoldText = true
                    gravity = Gravity.CENTER
                    setTextColor(if (selected) Color.WHITE else theme.textPrimary)
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = dp(4) }
                })
                setOnClickListener {
                    prefs.splitLayoutMode = mode
                    if (mode.defaultRatio in 30..70) {
                        prefs.splitRatioPercent = mode.defaultRatio
                    }
                    changed = true
                    renderLayoutCards()
                    onLayoutModeSelected(mode)
                }
            }
            layoutGrid.addView(card)
        }
    }

    private fun renderPresets() {
        presetsCol.removeAllViews()
        val presets = prefs.getPresets()
        if (presets.isEmpty()) {
            presetsCol.addView(TextView(context).apply {
                text = "Chưa có bộ cài sẵn. Nhấn 'Lưu cặp ô hiện tại' để mở nhanh chỉ 1 chạm."
                textSize = 12.5f
                setTextColor(theme.textSecondary)
                setPadding(dp(8), dp(8), dp(8), dp(8))
            })
            return
        }
        presets.forEach { preset ->
            val leftName = resolveLabel(preset.leftPackage)
            val rightName = resolveLabel(preset.rightPackage)
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(12), dp(10), dp(10), dp(10))
                background = GradientDrawable().apply {
                    cornerRadius = dp(14).toFloat()
                    setColor(theme.cardBg)
                    setStroke(dp(1), theme.borderColor)
                }
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(6) }

                addView(TextView(context).apply {
                    text = "$leftName  +  $rightName  (${preset.leftRatioPercent}:${preset.rightRatioPercent})"
                    textSize = 13.5f
                    paint.isFakeBoldText = true
                    setTextColor(theme.textPrimary)
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                })
                addView(TextView(context).apply {
                    text = if (preset.isBootDefault) "★" else "☆"
                    textSize = 18f
                    setTextColor(if (preset.isBootDefault) 0xFFF5B731.toInt() else theme.textSecondary)
                    setPadding(dp(10), dp(4), dp(10), dp(4))
                    setOnClickListener {
                        prefs.toggleBootPreset(preset.id)
                        renderPresets()
                    }
                })
                addView(TextView(context).apply {
                    text = "✕"
                    textSize = 14f
                    setTextColor(0xFFEF4444.toInt())
                    setPadding(dp(10), dp(4), dp(8), dp(4))
                    setOnClickListener {
                        prefs.deleteCluster(preset.id)
                        prefs.deletePreset(preset.id)
                        renderPresets()
                    }
                })
                setOnClickListener {
                    changed = false
                    onApplyPreset(preset)
                    dismiss()
                }
            }
            presetsCol.addView(row)
        }
    }

    private fun resolveLabel(pkg: String): String {
        PaneModule.fromId(pkg)?.let { return it.displayName }
        return appRepo.getAppItem(pkg)?.label ?: pkg.ifBlank { "Trống" }
    }

    private fun makeActionBtn(label: String, primary: Boolean, onClick: () -> Unit): TextView =
        TextView(context).apply {
            text = label
            textSize = 13.5f
            paint.isFakeBoldText = true
            gravity = Gravity.CENTER
            setTextColor(if (primary) Color.WHITE else theme.textPrimary)
            background = GradientDrawable().apply {
                cornerRadius = dp(14).toFloat()
                setColor(if (primary) theme.accentColor else theme.cardBg)
                setStroke(dp(1), if (primary) Color.TRANSPARENT else theme.borderColor)
            }
            setOnClickListener { onClick() }
        }

    private fun dp(v: Int): Int = (v * context.resources.displayMetrics.density).toInt()
}
