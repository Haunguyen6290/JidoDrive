package com.jido.drive.ui

import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.text.InputFilter
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.GridLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.widget.SwitchCompat
import com.jido.drive.BuildConfig
import com.jido.drive.R
import com.jido.drive.data.CarColorPreset
import com.jido.drive.data.CarGarageRepository
import com.jido.drive.data.CarModelOption
import com.jido.drive.data.LicensePlateStyle
import com.jido.drive.data.PrefsManager
import com.jido.drive.extension.DeviceLicenseGuard
import com.jido.drive.extension.OtaUpdateManager
import com.jido.drive.model.JidoThemePreset
import com.jido.drive.service.JidoMediaNotificationListener
import com.jido.drive.ui.theme.CarResponsive
import com.jido.drive.voice.JidoTalkSettingsActivity
import com.jido.drive.voice.assistant.AssistantRoleHelper
import com.jido.drive.voice.assistant.VoiceTriggerService
import com.jido.drive.voice.settings.SmartVoiceSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * LuxCar-inspired unified 2-column frosted glass Settings Dialog:
 * Left sidebar categories + Right scrollable detail pane with 19 visual Theme cards,
 * 4-way Dock controls, inline JidoTalk Voice settings, System permissions, and OTA updater.
 */
class SettingsDialog(
    context: Context,
    private val prefs: PrefsManager,
    initialOpenGarage: Boolean = false,
    private val onLayoutPreviewChanged: () -> Unit,
    private val onPickCustomCarPhoto: () -> Unit = {},
    private val onCommitRelaunch: () -> Unit
) : Dialog(context, R.style.Theme_JidoDrive_Dialog) {

    private enum class Section(val icon: String, val label: String) {
        GARAGE("🚗", "Gara xe 3D"),
        APPEARANCE("🎨", "Giao diện"),
        VOICE("🎤", "Trợ lý JidoTalk"),
        SYSTEM("⚙", "Hệ thống"),
        ABOUT("ℹ", "Thông tin & OTA")
    }

    private var activeSection = if (initialOpenGarage) Section.GARAGE else Section.APPEARANCE
    private var needsRelaunch = false
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var cachedOnlineModels: List<CarModelOption>? = null
    private var selectedOnlineBrand: String = "Tất cả"

    private lateinit var rootPanel: LinearLayout
    private lateinit var sidebarCol: LinearLayout
    private lateinit var contentContainer: LinearLayout
    private lateinit var tvHeaderTitle: TextView
    private lateinit var btnClose: TextView

    private val currentTheme: JidoThemePreset
        get() = prefs.themePreset

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestWindowFeature(Window.FEATURE_NO_TITLE)

        rootPanel = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(16), dp(20), dp(16))
        }

        // Top Header
        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(12) }
        }
        tvHeaderTitle = TextView(context).apply {
            text = "Cài đặt Jido Drive"
            textSize = 20f
            paint.isFakeBoldText = true
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        btnClose = TextView(context).apply {
            text = "✕"
            textSize = 16f
            paint.isFakeBoldText = true
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(dp(42), dp(42))
            setOnClickListener { dismiss() }
        }
        header.addView(tvHeaderTitle)
        header.addView(btnClose)
        rootPanel.addView(header)

        // 2-Column Body
        val body = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
            )
        }

        // Left Sidebar
        val sidebarScroll = ScrollView(context).apply {
            isVerticalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(dp(196), LinearLayout.LayoutParams.MATCH_PARENT).apply {
                marginEnd = dp(14)
            }
        }
        sidebarCol = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        sidebarScroll.addView(sidebarCol)

        // Right Content Pane
        val contentScroll = ScrollView(context).apply {
            isVerticalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f)
        }
        contentContainer = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(4), dp(2), dp(4), dp(16))
        }
        contentScroll.addView(contentContainer)

        body.addView(sidebarScroll)
        body.addView(contentScroll)
        rootPanel.addView(body)

        setContentView(rootPanel)
        window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            val dm = context.resources.displayMetrics
            val w = (dm.widthPixels * 0.84f).toInt().coerceIn(dp(640), dp(1120))
            val h = (dm.heightPixels * 0.84f).toInt().coerceIn(dp(420), dp(760))
            setLayout(w, h)
        }

        applyDialogChrome()
        renderSidebar()
        renderActiveSection()

        setOnDismissListener {
            scope.cancel()
            if (needsRelaunch) onCommitRelaunch()
        }
    }

    private fun applyDialogChrome() {
        val t = currentTheme
        rootPanel.background = GradientDrawable().apply {
            cornerRadius = dp(24).toFloat()
            setColor(t.dialogBg)
            setStroke(dp(1), t.borderColor)
        }
        tvHeaderTitle.setTextColor(t.textPrimary)
        btnClose.setTextColor(t.textPrimary)
        btnClose.background = GradientDrawable().apply {
            cornerRadius = dp(14).toFloat()
            setColor(t.cardBg)
            setStroke(dp(1), t.borderColor)
        }
    }

    private fun renderSidebar() {
        val t = currentTheme
        sidebarCol.removeAllViews()
        Section.entries.forEach { sec ->
            val selected = sec == activeSection
            val item = TextView(context).apply {
                text = "${sec.icon}  ${sec.label}"
                textSize = 14f
                paint.isFakeBoldText = selected
                gravity = Gravity.CENTER_VERTICAL
                setTextColor(if (selected) Color.WHITE else t.textPrimary)
                setPadding(dp(14), dp(13), dp(12), dp(13))
                background = GradientDrawable().apply {
                    cornerRadius = dp(14).toFloat()
                    setColor(if (selected) t.accentColor else t.cardBg)
                    setStroke(dp(1), if (selected) Color.TRANSPARENT else t.borderColor)
                }
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(8) }
                setOnClickListener {
                    activeSection = sec
                    renderSidebar()
                    renderActiveSection()
                }
            }
            sidebarCol.addView(item)
        }
    }

    fun refreshGarageSection() {
        if (isShowing && activeSection == Section.GARAGE) {
            renderActiveSection()
        }
    }

    private fun renderActiveSection() {
        contentContainer.removeAllViews()
        when (activeSection) {
            Section.GARAGE -> buildGarageSection()
            Section.APPEARANCE -> buildAppearanceSection()
            Section.VOICE -> buildVoiceSection()
            Section.SYSTEM -> buildSystemSection()
            Section.ABOUT -> buildAboutSection()
        }
    }

    // ===== 0. CAR GARAGE 3D (BUILT-IN MODELS + 8 COLORS + CUSTOM PHOTO + ONLINE CATALOG) =====
    private fun buildGarageSection() {
        val t = currentTheme
        val selectedModel = prefs.carModelId
        val selectedColor = CarColorPreset.fromId(prefs.carColorPresetId)

        contentContainer.addView(makeSectionHeading("CHỌN DÁNG XE 3D TRONG BUỒNG LÁI"))
        val modelGrid = GridLayout(context).apply {
            columnCount = 2
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(8) }
        }
        val allLocal = CarGarageRepository.builtInModels.toMutableList()
        if (CarGarageRepository.hasCustomCar(context)) {
            allLocal.add(
                CarModelOption(
                    id = CarGarageRepository.MODEL_CUSTOM,
                    name = "Ảnh xe của bạn",
                    subtitle = "Đã lưu từ bộ nhớ máy",
                    isCustom = true
                )
            )
        }
        allLocal.forEachIndexed { idx, model ->
            val isSel = model.id == selectedModel
            val card = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(12), dp(10), dp(12), dp(10))
                background = GradientDrawable().apply {
                    cornerRadius = dp(14).toFloat()
                    setColor(if (isSel) t.headerBg else t.cardBg)
                    setStroke(if (isSel) dp(2) else dp(1), if (isSel) t.accentColor else t.borderColor)
                }
                layoutParams = GridLayout.LayoutParams().apply {
                    width = 0
                    height = LinearLayout.LayoutParams.WRAP_CONTENT
                    columnSpec = GridLayout.spec(idx % 2, 1f)
                    setMargins(dp(4), dp(4), dp(4), dp(4))
                }
                addView(TextView(context).apply {
                    text = if (isSel) "✓ ${model.name}" else model.name
                    textSize = 14f
                    paint.isFakeBoldText = true
                    setTextColor(if (isSel) t.accentColor else t.textPrimary)
                    maxLines = 1
                })
                addView(TextView(context).apply {
                    text = model.subtitle
                    textSize = 11.5f
                    setTextColor(t.textSecondary)
                    maxLines = 1
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = dp(2) }
                })
                setOnClickListener {
                    prefs.carModelId = model.id
                    renderActiveSection()
                    onLayoutPreviewChanged()
                }
            }
            modelGrid.addView(card)
        }
        contentContainer.addView(modelGrid)

        contentContainer.addView(makeActionCard("🖼 Chọn ảnh xe riêng từ Thư viện / USB", primary = false) {
            onPickCustomCarPhoto()
        })

        if (selectedModel == CarGarageRepository.MODEL_CUSTOM && CarGarageRepository.hasCustomCar(context)) {
            contentContainer.addView(
                makeSwitchCard(
                    "Lật ngang ảnh xe (Mirror)",
                    "Dùng khi xe trong ảnh đang quay đầu sang phải · Ảnh riêng tự động làm tối mép trái để rõ tốc độ",
                    prefs.carCustomFlipH
                ) { checked ->
                    prefs.carCustomFlipH = checked
                    onLayoutPreviewChanged()
                }
            )
        } else {
            contentContainer.addView(TextView(context).apply {
                text = "Mẹo: Nếu dùng ảnh tự chụp, nên chọn ảnh ngang (16:9). App sẽ tự làm tối nhẹ góc trái để đồng hồ tốc độ luôn rõ nét."
                textSize = 11.5f
                setTextColor(t.textSecondary)
                setPadding(dp(4), 0, dp(4), dp(8))
            })
        }

        contentContainer.addView(makeSectionHeading("CHỌN MÀU SƠN & ÁNH SÁNG ĐỒNG HỒ (8 MÀU)"))
        val colorGrid = GridLayout(context).apply {
            columnCount = 4
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(10) }
        }
        CarColorPreset.entries.forEachIndexed { idx, preset ->
            val isSel = preset == selectedColor
            val card = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(10), dp(10), dp(8), dp(10))
                background = GradientDrawable().apply {
                    cornerRadius = dp(12).toFloat()
                    setColor(if (isSel) t.headerBg else t.cardBg)
                    setStroke(if (isSel) dp(2) else dp(1), if (isSel) t.accentColor else t.borderColor)
                }
                layoutParams = GridLayout.LayoutParams().apply {
                    width = 0
                    height = dp(48)
                    columnSpec = GridLayout.spec(idx % 4, 1f)
                    setMargins(dp(4), dp(4), dp(4), dp(4))
                }
                addView(View(context).apply {
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.OVAL
                        setColor(preset.swatchColor)
                        setStroke(dp(1), 0x66FFFFFF)
                    }
                    layoutParams = LinearLayout.LayoutParams(dp(18), dp(18)).apply { marginEnd = dp(8) }
                })
                addView(TextView(context).apply {
                    text = preset.label
                    textSize = 12f
                    paint.isFakeBoldText = isSel
                    setTextColor(t.textPrimary)
                    maxLines = 1
                })
                setOnClickListener {
                    prefs.carColorPresetId = preset.id
                    renderActiveSection()
                    onLayoutPreviewChanged()
                }
            }
            colorGrid.addView(card)
        }
        contentContainer.addView(colorGrid)

        // ===== VIETNAMESE LICENSE PLATE CUSTOMIZATION =====
        contentContainer.addView(makeSectionHeading("BIỂN SỐ XE HIỂN THỊ TRÊN BUỒNG LÁI"))
        val plateCard = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(12), dp(12), dp(12))
            background = GradientDrawable().apply {
                cornerRadius = dp(14).toFloat()
                setColor(t.cardBg)
                setStroke(dp(1), t.borderColor)
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(10) }
        }
        val plateRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val etPlate = EditText(context).apply {
            hint = "VD: 30K - 688.88"
            setText(prefs.licensePlateText)
            setTextColor(t.textPrimary)
            setHintTextColor(t.textSecondary)
            textSize = 15f
            paint.isFakeBoldText = true
            isSingleLine = true
            imeOptions = EditorInfo.IME_ACTION_DONE
            filters = arrayOf(InputFilter.AllCaps(), InputFilter.LengthFilter(15))
            setPadding(dp(12), dp(10), dp(12), dp(10))
            background = GradientDrawable().apply {
                cornerRadius = dp(10).toFloat()
                setColor(t.headerBg)
                setStroke(dp(1), t.borderColor)
            }
            layoutParams = LinearLayout.LayoutParams(0, dp(48), 1f).apply { marginEnd = dp(8) }
        }
        fun hideKb(v: View) {
            val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            imm?.hideSoftInputFromWindow(v.windowToken, 0)
        }
        fun commitPlate() {
            prefs.licensePlateText = etPlate.text?.toString().orEmpty()
            hideKb(etPlate)
            onLayoutPreviewChanged()
            Toast.makeText(
                context,
                if (prefs.licensePlateText.isBlank()) "Đã ẩn biển số xe" else "Đã lưu biển số ${prefs.licensePlateText}",
                Toast.LENGTH_SHORT
            ).show()
        }
        etPlate.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                commitPlate(); true
            } else false
        }
        val btnSavePlate = TextView(context).apply {
            text = "Lưu"
            textSize = 13.5f
            paint.isFakeBoldText = true
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply {
                cornerRadius = dp(10).toFloat()
                setColor(t.accentColor)
            }
            layoutParams = LinearLayout.LayoutParams(dp(72), dp(48)).apply { marginEnd = dp(6) }
            setOnClickListener { commitPlate() }
        }
        val btnClearPlate = TextView(context).apply {
            text = "Ẩn"
            textSize = 13f
            paint.isFakeBoldText = true
            gravity = Gravity.CENTER
            setTextColor(t.textSecondary)
            background = GradientDrawable().apply {
                cornerRadius = dp(10).toFloat()
                setColor(t.headerBg)
                setStroke(dp(1), t.borderColor)
            }
            layoutParams = LinearLayout.LayoutParams(dp(56), dp(48))
            setOnClickListener {
                etPlate.setText("")
                commitPlate()
            }
        }
        plateRow.addView(etPlate)
        plateRow.addView(btnSavePlate)
        plateRow.addView(btnClearPlate)
        plateCard.addView(plateRow)

        val curPlateStyle = LicensePlateStyle.fromId(prefs.licensePlateStyle)
        val styleRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(8) }
        }
        LicensePlateStyle.entries.forEachIndexed { idx, st ->
            styleRow.addView(
                makeSegmentBtn(st.label, st == curPlateStyle, idx < LicensePlateStyle.entries.lastIndex) {
                    prefs.licensePlateStyle = st.id
                    if (etPlate.text.isNullOrBlank()) {
                        etPlate.setText("30K - 688.88")
                        prefs.licensePlateText = "30K - 688.88"
                    }
                    renderActiveSection()
                    onLayoutPreviewChanged()
                }
            )
        }
        plateCard.addView(styleRow)
        contentContainer.addView(plateCard)

        // Online Garage Extension (fetches optional garage/catalog.json from GitHub, grouped by Brand)
        contentContainer.addView(makeSectionHeading("GARA ONLINE — HÃNG XE TẠI VIỆT NAM"))
        val onlineHolder = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        contentContainer.addView(onlineHolder)

        fun renderOnlineList(items: List<CarModelOption>) {
            onlineHolder.removeAllViews()
            if (items.isEmpty()) {
                onlineHolder.addView(TextView(context).apply {
                    text = "Chưa tải được kho xe online (kiểm tra kết nối 4G/Wi-Fi)."
                    textSize = 12f
                    setTextColor(t.textSecondary)
                    setPadding(dp(4), dp(2), dp(4), dp(8))
                })
                onlineHolder.addView(makeActionCard("↻ Tải lại kho xe online", primary = false) {
                    cachedOnlineModels = null
                    renderActiveSection()
                })
                return
            }

            // Horizontal Brand Filter Chips
            val brands = listOf("Tất cả") + items.map { it.brand }.distinct()
            if (selectedOnlineBrand !in brands) selectedOnlineBrand = "Tất cả"

            val chipScroll = HorizontalScrollView(context).apply {
                isHorizontalScrollBarEnabled = false
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(8) }
            }
            val chipRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
            brands.forEach { brand ->
                val isBrandSel = brand == selectedOnlineBrand
                chipRow.addView(TextView(context).apply {
                    text = brand
                    textSize = 12.5f
                    paint.isFakeBoldText = isBrandSel
                    gravity = Gravity.CENTER
                    setTextColor(if (isBrandSel) Color.WHITE else t.textPrimary)
                    setPadding(dp(14), dp(8), dp(14), dp(8))
                    minimumHeight = dp(40)
                    background = GradientDrawable().apply {
                        cornerRadius = dp(18).toFloat()
                        setColor(if (isBrandSel) t.accentColor else t.cardBg)
                        setStroke(dp(1), if (isBrandSel) Color.TRANSPARENT else t.borderColor)
                    }
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { marginEnd = dp(6) }
                    setOnClickListener {
                        selectedOnlineBrand = brand
                        renderOnlineList(items)
                    }
                })
            }
            chipScroll.addView(chipRow)
            onlineHolder.addView(chipScroll)

            val filtered = if (selectedOnlineBrand == "Tất cả") items else items.filter { it.brand == selectedOnlineBrand }
            val grid = GridLayout(context).apply {
                columnCount = 2
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                )
            }
            filtered.forEachIndexed { idx, item ->
                val isCached = CarGarageRepository.getCachedOnlineFile(context, item.id).exists()
                val isSel = prefs.carModelId == item.id
                val card = LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(12), dp(10), dp(12), dp(10))
                    background = GradientDrawable().apply {
                        cornerRadius = dp(14).toFloat()
                        setColor(if (isSel) t.headerBg else t.cardBg)
                        setStroke(if (isSel) dp(2) else dp(1), if (isSel) t.accentColor else t.borderColor)
                    }
                    layoutParams = GridLayout.LayoutParams().apply {
                        width = 0
                        height = LinearLayout.LayoutParams.WRAP_CONTENT
                        columnSpec = GridLayout.spec(idx % 2, 1f)
                        setMargins(dp(4), dp(4), dp(4), dp(4))
                    }
                    addView(TextView(context).apply {
                        text = when {
                            isSel -> "✓ ${item.name}"
                            isCached -> item.name
                            else -> "⬇ ${item.name}"
                        }
                        textSize = 13.5f
                        paint.isFakeBoldText = true
                        setTextColor(if (isSel) t.accentColor else t.textPrimary)
                        maxLines = 1
                    })
                    addView(TextView(context).apply {
                        text = if (isCached) "${item.brand} · Đã lưu máy" else "${item.brand} · ${item.subtitle}"
                        textSize = 11f
                        setTextColor(t.textSecondary)
                        maxLines = 1
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                        ).apply { topMargin = dp(2) }
                    })
                    setOnClickListener {
                        if (isCached) {
                            prefs.carModelId = item.id
                            renderActiveSection()
                            onLayoutPreviewChanged()
                        } else {
                            scope.launch {
                                Toast.makeText(context, "Đang tải ${item.name}...", Toast.LENGTH_SHORT).show()
                                val ok = CarGarageRepository.downloadOnlineModel(context, item)
                                if (ok) {
                                    prefs.carModelId = item.id
                                    renderActiveSection()
                                    onLayoutPreviewChanged()
                                } else {
                                    Toast.makeText(context, "Tải thất bại, kiểm tra mạng 4G/Wi-Fi", Toast.LENGTH_SHORT).show()
                                }
                            }
                        }
                    }
                }
                grid.addView(card)
            }
            onlineHolder.addView(grid)
        }

        val existing = cachedOnlineModels?.takeIf { it.isNotEmpty() }
        if (existing != null) {
            renderOnlineList(existing)
        } else {
            onlineHolder.addView(TextView(context).apply {
                text = "Đang tải kho xe từ GitHub..."
                textSize = 12f
                setTextColor(t.textSecondary)
            })
            scope.launch {
                val list = CarGarageRepository.fetchOnlineCatalog(context)
                if (list.isNotEmpty()) {
                    cachedOnlineModels = list
                }
                if (isShowing && activeSection == Section.GARAGE) {
                    renderOnlineList(list)
                }
            }
        }
    }

    // ===== 1. APPEARANCE (19 THEMES + AUTO DAY/NIGHT) =====
    private fun buildAppearanceSection() {
        contentContainer.addView(makeSectionHeading("HIỆU ỨNG & TỰ ĐỘNG"))
        contentContainer.addView(
            makeSwitchCard(
                "Tự động Sáng / Tối theo giờ (6h–18h)",
                "Ban ngày dùng Blur trắng, ban đêm dùng theme tối đang chọn",
                prefs.autoDayNight
            ) { checked ->
                prefs.autoDayNight = checked
                onLayoutPreviewChanged()
            }
        )
        contentContainer.addView(
            makeSwitchCard(
                "Hình nền kính mờ (Glassmorphism)",
                "Hiển thị hình nền xe xuyên qua các ô và thanh Dock trong suốt",
                prefs.wallpaperEnabled
            ) { checked ->
                prefs.wallpaperEnabled = checked
                onLayoutPreviewChanged()
            }
        )

        contentContainer.addView(makeSectionHeading("PHONG CÁCH SÁNG (${JidoThemePreset.lightThemes.size})"))
        contentContainer.addView(buildThemeGrid(JidoThemePreset.lightThemes))

        contentContainer.addView(makeSectionHeading("PHONG CÁCH TỐI (${JidoThemePreset.darkThemes.size})"))
        contentContainer.addView(buildThemeGrid(JidoThemePreset.darkThemes))
    }

    private fun buildThemeGrid(themes: List<JidoThemePreset>): GridLayout {
        val active = currentTheme
        return GridLayout(context).apply {
            columnCount = 4
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(8) }

            themes.forEachIndexed { index, preset ->
                val selected = preset == active
                val card = LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(dp(10), dp(10), dp(10), dp(10))
                    background = GradientDrawable().apply {
                        cornerRadius = dp(14).toFloat()
                        setColor(preset.swatchBg)
                        setStroke(
                            if (selected) dp(3) else dp(1),
                            if (selected) preset.accentColor else active.borderColor
                        )
                    }
                    layoutParams = GridLayout.LayoutParams().apply {
                        width = 0
                        height = dp(66)
                        columnSpec = GridLayout.spec(index % 4, 1f)
                        setMargins(dp(4), dp(4), dp(4), dp(4))
                    }

                    // Top row: accent pill dot + checkmark if selected
                    val topRow = LinearLayout(context).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                    }
                    val dot = View(context).apply {
                        background = GradientDrawable().apply {
                            cornerRadius = dp(6).toFloat()
                            setColor(preset.accentColor)
                        }
                        layoutParams = LinearLayout.LayoutParams(dp(22), dp(8))
                    }
                    topRow.addView(dot)
                    if (selected) {
                        topRow.addView(TextView(context).apply {
                            text = "✓"
                            textSize = 12f
                            paint.isFakeBoldText = true
                            setTextColor(preset.accentColor)
                            gravity = Gravity.END
                            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                        })
                    }
                    addView(topRow)

                    addView(TextView(context).apply {
                        text = preset.label
                        textSize = 12.5f
                        paint.isFakeBoldText = true
                        setTextColor(preset.textPrimary)
                        maxLines = 1
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                        ).apply { topMargin = dp(8) }
                    })

                    setOnClickListener {
                        prefs.autoDayNight = false
                        prefs.themePreset = preset
                        applyDialogChrome()
                        renderSidebar()
                        renderActiveSection()
                        onLayoutPreviewChanged()
                    }
                }
                addView(card)
            }
        }
    }

    private fun buildGpsSpeedCalibrationCard(): LinearLayout {
        val t = currentTheme
        return LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(12))
            background = GradientDrawable().apply {
                cornerRadius = dp(14).toFloat()
                setColor(t.cardBg)
                setStroke(dp(1), t.borderColor)
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(10) }

            val tvSub = TextView(context).apply {
                text = "Cộng/trừ tốc độ hiển thị (-5 đến +10 km/h) cho khớp đồng hồ xe. Chỉ áp dụng khi xe đang chạy (≥ 2 km/h), dừng xe vẫn hiện 0."
                textSize = 11.5f
                setTextColor(t.textSecondary)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(10) }
            }
            addView(tvSub)

            val stepperRow = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }

            val tvValue = TextView(context).apply {
                textSize = 17f
                paint.isFakeBoldText = true
                gravity = Gravity.CENTER
                setTextColor(t.textPrimary)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }

            fun updateLabel() {
                val off = prefs.gpsSpeedOffsetKmh
                tvValue.text = when {
                    off > 0 -> "+$off km/h"
                    off < 0 -> "$off km/h"
                    else -> "0 km/h (Mặc định)"
                }
            }
            updateLabel()

            val btnMinus = TextView(context).apply {
                text = "−"
                textSize = 22f
                paint.isFakeBoldText = true
                gravity = Gravity.CENTER
                setTextColor(t.textPrimary)
                background = GradientDrawable().apply {
                    cornerRadius = dp(12).toFloat()
                    setColor(t.headerBg)
                    setStroke(dp(1), t.borderColor)
                }
                layoutParams = LinearLayout.LayoutParams(dp(52), dp(44))
                setOnClickListener {
                    prefs.gpsSpeedOffsetKmh = (prefs.gpsSpeedOffsetKmh - 1).coerceIn(-5, 10)
                    updateLabel()
                    onLayoutPreviewChanged()
                }
            }
            val btnPlus = TextView(context).apply {
                text = "+"
                textSize = 22f
                paint.isFakeBoldText = true
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                background = GradientDrawable().apply {
                    cornerRadius = dp(12).toFloat()
                    setColor(t.accentColor)
                }
                layoutParams = LinearLayout.LayoutParams(dp(52), dp(44))
                setOnClickListener {
                    prefs.gpsSpeedOffsetKmh = (prefs.gpsSpeedOffsetKmh + 1).coerceIn(-5, 10)
                    updateLabel()
                    onLayoutPreviewChanged()
                }
            }
            stepperRow.addView(btnMinus)
            stepperRow.addView(tvValue)
            stepperRow.addView(btnPlus)
            addView(stepperRow)

            // Quick preset pills: 0, +3, +4, +5 km/h
            val quickRow = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(8) }
            }
            val presets = listOf(0 to "0", 3 to "+3 km/h", 4 to "+4 km/h", 5 to "+5 km/h")
            presets.forEachIndexed { idx, (v, lbl) ->
                quickRow.addView(
                    makeSegmentBtn(lbl, prefs.gpsSpeedOffsetKmh == v, idx < presets.lastIndex) {
                        prefs.gpsSpeedOffsetKmh = v
                        renderActiveSection()
                        onLayoutPreviewChanged()
                    }
                )
            }
            addView(quickRow)
        }
    }

    private fun isPkgInstalled(pkg: String): Boolean = try {
        context.packageManager.getLaunchIntentForPackage(pkg) != null
    } catch (_: Exception) { false }

    // ===== 3. JIDOTALK VOICE ASSISTANT (INLINE + FULL SCREEN LINK) =====
    private fun buildVoiceSection() {
        val t = currentTheme
        val svSettings = SmartVoiceSettings(context)

        val navHolder = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        val musicHolder = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        val ttsVoiceHolder = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        val swTtsHolder = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        val swFloatHolder = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }

        contentContainer.addView(makeSectionHeading("APP DẪN ĐƯỜNG MẶC ĐỊNH KHI RA LỆNH"))
        contentContainer.addView(navHolder, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(10) })

        contentContainer.addView(makeSectionHeading("APP NHẠC / VIDEO MẶC ĐỊNH"))
        contentContainer.addView(musicHolder, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(10) })

        contentContainer.addView(makeSectionHeading("GIỌNG ĐỌC & PHẢN HỒI"))
        contentContainer.addView(swTtsHolder)
        contentContainer.addView(ttsVoiceHolder, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(10) })
        contentContainer.addView(swFloatHolder)

        // Default Assistant status + Advanced JidoTalk Settings button
        val isAssist = try { AssistantRoleHelper.isAssistantDefault(context) } catch (_: Exception) { false }
        contentContainer.addView(makeActionCard(
            if (isAssist) "✓ JidoTalk đã là Trợ lý giọng nói mặc định" else "Đặt JidoTalk làm Trợ lý giọng nói mặc định (Bấm vô-lăng)",
            primary = !isAssist
        ) {
            AssistantRoleHelper.openVoiceInputSettings(context)
            dismiss()
        })

        contentContainer.addView(makeActionCard(
            "🛠 Mở Cài đặt nâng cao JidoTalk (Hướng dẫn câu lệnh · Tự học vô-lăng · Kỹ thuật)",
            primary = false
        ) {
            needsRelaunch = false
            context.startActivity(Intent(context, JidoTalkSettingsActivity::class.java))
            dismiss()
        })

        // Populate async from DataStore
        scope.launch {
            val curNav = try { svSettings.defaultNavApp.first() } catch (_: Exception) { "googleMaps" }
            val curMusic = try { svSettings.defaultMusicApp.first() } catch (_: Exception) { "youtube" }
            val curTts = try { svSettings.ttsEnabled.first() } catch (_: Exception) { true }
            val curVoice = try { svSettings.ttsVoice.first() } catch (_: Exception) { "female" }
            val curFloat = try { svSettings.floatingEnabled.first() } catch (_: Exception) { false }

            fun renderNav(sel: String) {
                navHolder.removeAllViews()
                listOf("googleMaps" to "Google Maps", "vietmapLive" to "Vietmap Live", "gofa" to "GOFA").forEachIndexed { i, (id, lbl) ->
                    navHolder.addView(makeSegmentBtn(lbl, sel == id, i < 2) {
                        scope.launch { svSettings.setDefaultNavApp(id); renderNav(id) }
                    })
                }
            }
            fun renderMusic(sel: String) {
                musicHolder.removeAllViews()
                listOf("mvtube" to "MVtube (Không QC)", "youtube" to "YouTube").forEachIndexed { i, (id, lbl) ->
                    musicHolder.addView(makeSegmentBtn(lbl, sel == id, i < 1) {
                        scope.launch { svSettings.setDefaultMusicApp(id); renderMusic(id) }
                    })
                }
            }
            fun renderVoice(sel: String) {
                ttsVoiceHolder.removeAllViews()
                listOf("female" to "Giọng Nữ (ấm)", "male" to "Giọng Nam").forEachIndexed { i, (id, lbl) ->
                    ttsVoiceHolder.addView(makeSegmentBtn(lbl, sel == id, i < 1) {
                        scope.launch { svSettings.setTtsVoice(id); renderVoice(id) }
                    })
                }
            }

            renderNav(curNav)
            renderMusic(curMusic)
            renderVoice(curVoice)

            swTtsHolder.addView(makeSwitchCard("Phản hồi bằng giọng nói (TTS)", "Đọc thông báo khi mất mạng, chưa cài app hoặc chưa nghe rõ", curTts) { v ->
                scope.launch { svSettings.setTtsEnabled(v) }
            })
            swFloatHolder.addView(makeSwitchCard("Nút nổi JidoTalk trên app ngoài", "Bật nếu muốn thêm 1 quả cầu nổi khi mở app ngoài toàn màn hình", curFloat) { v ->
                scope.launch {
                    svSettings.setFloatingEnabled(v)
                    VoiceTriggerService.refreshBubble(context)
                }
            })
        }
    }

    // ===== 4. SYSTEM & PERMISSIONS (ZERO FREEFORM / PLUG-AND-PLAY) =====
    private fun buildSystemSection() {
        contentContainer.addView(makeSectionHeading("MÀN HÌNH CHÍNH & KHỞI ĐỘNG"))

        val isDefaultHome = isCurrentDefaultLauncher()
        contentContainer.addView(makeActionCard(
            if (isDefaultHome) "✓ Jido Drive đang là màn hình chính" else "Đặt Jido Drive làm màn hình chính",
            primary = !isDefaultHome
        ) {
            needsRelaunch = false
            openHomeSettings()
            dismiss()
        })

        // GPS Speed Calibration (like Vietmap Live: -5 .. +10 km/h)
        contentContainer.addView(makeSectionHeading("HIỆU CHỈNH TỐC ĐỘ GPS (BÙ SAI SỐ CÔNG-TƠ-MÉT)"))
        contentContainer.addView(buildGpsSpeedCalibrationCard())

        contentContainer.addView(makeSectionHeading("QUYỀN TIỆN ÍCH (CHỈ BẬT 1 LẦN)"))
        val overlayOk = Settings.canDrawOverlays(context)
        val mediaOk = JidoMediaNotificationListener.isPermissionGranted(context)

        val permRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(10) }
        }
        permRow.addView(makeSegmentBtn(if (overlayOk) "✓ Nút nổi quay về" else "Bật Nút nổi quay về", overlayOk, true) {
            needsRelaunch = false
            try { context.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))) }
            catch (_: Exception) { context.startActivity(Intent(Settings.ACTION_SETTINGS)) }
            dismiss()
        })
        permRow.addView(makeSegmentBtn(if (mediaOk) "✓ Đọc nhạc Media" else "Bật Đọc nhạc Media", mediaOk, false) {
            needsRelaunch = false
            try { context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
            catch (_: Exception) { context.startActivity(Intent(Settings.ACTION_SETTINGS)) }
            dismiss()
        })
        contentContainer.addView(permRow)

        contentContainer.addView(makeActionCard("⚙ Mở Cài đặt hệ thống Android", primary = false) {
            needsRelaunch = false
            context.startActivity(Intent(Settings.ACTION_SETTINGS))
            dismiss()
        })
    }

    // ===== 5. ABOUT & OTA =====
    private fun buildAboutSection() {
        val t = currentTheme
        val dimens = CarResponsive.compute(context)
        val info = DeviceLicenseGuard.getDeviceInfo()
        val dm = context.resources.displayMetrics

        contentContainer.addView(makeSectionHeading("THÔNG TIN PHIÊN BẢN & THIẾT BỊ"))

        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(14))
            background = GradientDrawable().apply {
                cornerRadius = dp(16).toFloat()
                setColor(t.cardBg)
                setStroke(dp(1), t.borderColor)
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(12) }
        }
        card.addView(TextView(context).apply {
            text = "Jido Drive v${BuildConfig.VERSION_NAME} (build ${BuildConfig.VERSION_CODE})"
            textSize = 17f
            paint.isFakeBoldText = true
            setTextColor(t.textPrimary)
        })
        card.addView(TextView(context).apply {
            text = "Tích hợp Trợ lý giọng nói JidoTalk · 19 giao diện kính mờ · Hỗ trợ MVtube & Vietmap"
            textSize = 13f
            setTextColor(t.accentColor)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(4) }
        })
        card.addView(TextView(context).apply {
            text = "${info.manufacturer} ${info.model} · ${info.hardware}\nAndroid ${info.androidVersion} (API ${info.apiLevel}) · ${dm.widthPixels}×${dm.heightPixels} (${dm.densityDpi}dpi) · ${dimens.screenClass.name}"
            textSize = 12f
            setTextColor(t.textSecondary)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(8) }
        })
        contentContainer.addView(card)

        lateinit var btnOta: TextView
        btnOta = makeActionCard("🔄 Kiểm tra cập nhật OTA ngay", primary = true) {
            btnOta.isEnabled = false
            btnOta.text = "Đang kiểm tra bản mới..."
            scope.launch {
                val result = OtaUpdateManager.checkForUpdate()
                btnOta.isEnabled = true
                btnOta.text = "🔄 Kiểm tra cập nhật OTA ngay"
                result.onSuccess { upd ->
                    prefs.lastOtaCheckTimeMs = System.currentTimeMillis()
                    val hostAlive = (context as? Activity)?.let { !it.isFinishing && !it.isDestroyed } != false
                    if (upd != null && isShowing && hostAlive) {
                        needsRelaunch = false
                        dismiss()
                        UpdateDialog(context, upd).show()
                    } else if (upd == null) {
                        Toast.makeText(context, "Bạn đang dùng bản mới nhất (v${BuildConfig.VERSION_NAME})", Toast.LENGTH_SHORT).show()
                    }
                }.onFailure {
                    Toast.makeText(context, "Không kiểm tra được cập nhật. Vui lòng kiểm tra kết nối mạng.", Toast.LENGTH_SHORT).show()
                }
            }
        }
        contentContainer.addView(btnOta)
    }

    // ===== UI HELPERS =====
    private fun makeSectionHeading(title: String): TextView = TextView(context).apply {
        text = title
        textSize = 11.5f
        paint.isFakeBoldText = true
        setTextColor(currentTheme.accentColor)
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(8); bottomMargin = dp(8) }
    }

    private fun makeSwitchCard(
        title: String,
        subtitle: String,
        checked: Boolean,
        onToggle: (Boolean) -> Unit
    ): LinearLayout {
        val t = currentTheme
        return LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(12))
            background = GradientDrawable().apply {
                cornerRadius = dp(14).toFloat()
                setColor(t.cardBg)
                setStroke(dp(1), t.borderColor)
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(8) }

            val col = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = dp(10)
                }
            }
            col.addView(TextView(context).apply {
                text = title
                textSize = 14f
                paint.isFakeBoldText = true
                setTextColor(t.textPrimary)
            })
            col.addView(TextView(context).apply {
                text = subtitle
                textSize = 11.5f
                setTextColor(t.textSecondary)
            })

            val sw = SwitchCompat(context).apply {
                isChecked = checked
                setOnCheckedChangeListener { _, v -> onToggle(v) }
            }
            addView(col)
            addView(sw)
            setOnClickListener { sw.toggle() }
        }
    }

    private fun makeSegmentBtn(label: String, selected: Boolean, addEndMargin: Boolean, onClick: () -> Unit): TextView {
        val t = currentTheme
        return TextView(context).apply {
            text = label
            textSize = 13f
            paint.isFakeBoldText = selected
            gravity = Gravity.CENTER
            setTextColor(if (selected) Color.WHITE else t.textPrimary)
            background = GradientDrawable().apply {
                cornerRadius = dp(12).toFloat()
                setColor(if (selected) t.accentColor else t.cardBg)
                setStroke(dp(1), if (selected) Color.TRANSPARENT else t.borderColor)
            }
            layoutParams = LinearLayout.LayoutParams(0, dp(44), 1f).apply {
                if (addEndMargin) marginEnd = dp(6)
            }
            setOnClickListener { onClick() }
        }
    }

    private fun makeActionCard(label: String, primary: Boolean, onClick: () -> Unit): TextView {
        val t = currentTheme
        return TextView(context).apply {
            text = label
            textSize = 13.5f
            paint.isFakeBoldText = true
            gravity = Gravity.CENTER
            setTextColor(if (primary) Color.WHITE else t.textPrimary)
            setPadding(dp(14), dp(12), dp(14), dp(12))
            background = GradientDrawable().apply {
                cornerRadius = dp(14).toFloat()
                setColor(if (primary) t.accentColor else t.cardBg)
                setStroke(dp(1), if (primary) Color.TRANSPARENT else t.borderColor)
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(8) }
            setOnClickListener { onClick() }
        }
    }

    private fun isCurrentDefaultLauncher(): Boolean {
        val intent = Intent(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_HOME) }
        val resolveInfo = context.packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
        return resolveInfo?.activityInfo?.packageName == context.packageName
    }

    private fun openHomeSettings() {
        try { context.startActivity(Intent(Settings.ACTION_HOME_SETTINGS)) }
        catch (_: Exception) { context.startActivity(Intent(Settings.ACTION_SETTINGS)) }
    }

    private fun dp(v: Int): Int = (v * context.resources.displayMetrics.density).toInt()
}
