package com.jido.drive.ui

import android.Manifest
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.widget.ImageViewCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import com.jido.drive.R
import com.jido.drive.data.AppRepository
import com.jido.drive.data.CarColorPreset
import com.jido.drive.data.CarGarageRepository
import com.jido.drive.data.LicensePlateStyle
import com.jido.drive.data.PrefsManager
import com.jido.drive.databinding.ActivityLauncherBinding
import com.jido.drive.engine.SplitWindowEngine
import com.jido.drive.extension.OtaUpdateManager
import com.jido.drive.model.AppItem
import com.jido.drive.model.JidoThemePreset
import com.jido.drive.panes.DuduHeroCockpitView
import com.jido.drive.panes.DuduMediaCardView
import com.jido.drive.panes.DuduWeatherCardView
import com.jido.drive.panes.MapPaneView
import com.jido.drive.service.FloatingChromeService
import com.jido.drive.ui.theme.CarResponsive
import com.jido.drive.util.LunarCalendarUtil
import com.jido.drive.voice.JidoTalkSettingsActivity
import com.jido.drive.voice.assistant.VoiceDispatcher
import com.jido.drive.voice.assistant.VoiceOverlayManager
import com.jido.drive.voice.ui.VoiceSessionUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/**
 * Jido Drive v3.0 — DUDU OS 7 Borderless Automotive Cockpit Launcher
 * with integrated JidoTalk Vietnamese Voice Assistant.
 */
class LauncherActivity : AppCompatActivity() {

    private lateinit var binding: ActivityLauncherBinding
    private lateinit var prefs: PrefsManager
    private lateinit var appRepo: AppRepository
    private lateinit var splitEngine: SplitWindowEngine

    private lateinit var mapPaneView: MapPaneView
    private lateinit var heroCockpitView: DuduHeroCockpitView
    private lateinit var weatherCardView: DuduWeatherCardView
    private lateinit var mediaCardView: DuduMediaCardView

    private var dockVoiceOrbIcon: ImageView? = null
    private var lastAppliedTheme: JidoThemePreset? = null
    private var lastDockSignature: String = ""
    private var lastGpsFixed: Boolean = false
    private var otaCheckInFlight = false
    private var activeUpdateDialog: UpdateDialog? = null
    private var activeSettingsDialog: SettingsDialog? = null

    private val handler = Handler(Looper.getMainLooper())

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(CarResponsive.wrapNormalizedFontScale(newBase))
    }

    private val requestLocationPerm = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { granted ->
        if (granted.values.any { it }) {
            mapPaneView.startLocationUpdates()
            heroCockpitView.refreshGpsPermissionUi()
            weatherCardView.fetchWeather()
            updateStatusBar()
        }
    }

    private val pickCarPhotoLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@registerForActivityResult
        lifecycleScope.launch {
            val saved = CarGarageRepository.saveCustomCarFromUri(this@LauncherActivity, uri)
            if (saved) {
                prefs.carModelId = CarGarageRepository.MODEL_CUSTOM
                refreshCarGarageAppearance()
                activeSettingsDialog?.refreshGarageSection()
                Toast.makeText(this@LauncherActivity, "Đã áp dụng ảnh xe của bạn!", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(this@LauncherActivity, "Không đọc được ảnh đã chọn", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private val requestMicPerm = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            VoiceDispatcher.request(this, "jido_orb")
        } else {
            Toast.makeText(this, "Cần quyền Micro để dùng JidoTalk", Toast.LENGTH_SHORT).show()
        }
    }

    private val orbResetRunnable = Runnable {
        dockVoiceOrbIcon?.setImageResource(R.drawable.jido_orb_idle)
    }

    private val clockTicker = object : Runnable {
        override fun run() {
            updateStatusBar()
            mediaCardView.refreshState()
            weatherCardView.fetchWeatherIfNeeded()
            if (prefs.autoDayNight) {
                applyActiveTheme()
            }
            handler.postDelayed(this, 15_000L)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityLauncherBinding.inflate(layoutInflater)
        setContentView(binding.root)

        enableImmersiveMode()

        prefs = PrefsManager(this)
        appRepo = AppRepository(this)
        splitEngine = SplitWindowEngine(this)

        initDashboardCards()
        initStatusBarActions()
        initJidoTalkVoice()
        setupBackButtonHandler()

        applyActiveTheme(force = true)
        refreshCarGarageAppearance()
        updateStatusBar()

        lifecycleScope.launch {
            withContext(Dispatchers.IO) {
                appRepo.getInstalledApps(forceRefresh = true)
                if (prefs.getPinnedApps().isEmpty()) {
                    val defaults = appRepo.suggestDefaultPinnedApps()
                    if (defaults.isNotEmpty()) {
                        prefs.savePinnedApps(defaults)
                    }
                }
            }
            rebuildFloatingDock(force = true)
        }
    }

    private fun initDashboardCards() {
        val requestLoc: () -> Unit = {
            requestLocationPerm.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }

        mapPaneView = MapPaneView(
            context = this,
            onRequestLocationPermission = requestLoc,
            onOpenExternalNav = { openPreferredNavApp() },
            onFirstLocationFix = {
                if (::weatherCardView.isInitialized) weatherCardView.fetchWeather()
            },
            getSpeedOffsetKmh = { prefs.gpsSpeedOffsetKmh },
            onSpeedUpdated = { kmh, fixed ->
                lastGpsFixed = fixed
                runOnUiThread {
                    if (!isFinishing && !isDestroyed && ::heroCockpitView.isInitialized) {
                        heroCockpitView.updateSpeed(kmh, fixed)
                        updateGpsStatusIcon()
                    }
                }
            }
        )

        heroCockpitView = DuduHeroCockpitView(
            context = this,
            mapPaneView = mapPaneView,
            onOpenExternalNav = { openPreferredNavApp() },
            onRequestLocationPermission = requestLoc,
            onOpenCarGarage = { openSettingsDialog(openGarageTab = true) }
        )
        binding.heroCardContainer.addView(
            heroCockpitView,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )

        weatherCardView = DuduWeatherCardView(
            context = this,
            getCoordinates = { mapPaneView.lastLat to mapPaneView.lastLon },
            onOpenCalendar = { LunarCalendarDialog(this, resolveActiveTheme()).show() }
        )
        binding.weatherCardContainer.addView(
            weatherCardView,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )

        mediaCardView = DuduMediaCardView(
            context = this,
            onOpenMediaApp = { activePkg ->
                val targetPkg = activePkg?.takeIf { appRepo.getAppItem(it) != null }
                    ?: listOf("com.mvtube.car", "com.google.android.youtube", "com.spotify.music", "com.zing.mp3")
                        .firstOrNull { appRepo.getAppItem(it) != null }
                if (targetPkg != null) {
                    openAppFullscreen(targetPkg)
                } else {
                    openAllAppsDrawer()
                }
            }
        )
        binding.mediaCardContainer.addView(
            mediaCardView,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )
    }

    private fun refreshCarGarageAppearance() {
        val modelId = prefs.carModelId
        val colorPreset = CarColorPreset.fromId(prefs.carColorPresetId)
        val isCustom = modelId == CarGarageRepository.MODEL_CUSTOM
        val flipH = prefs.carCustomFlipH
        val meta = CarGarageRepository.findModelMetadata(this, modelId)
        val plateText = prefs.licensePlateText
        val plateStyle = LicensePlateStyle.fromId(prefs.licensePlateStyle)

        val builtInRes = meta?.localResId
        if (builtInRes != null) {
            heroCockpitView.applyCarAppearance(
                customBitmap = null,
                colorPreset = colorPreset,
                fallbackResId = builtInRes,
                isCustomPhoto = false,
                isRealPhoto = meta.isRealPhoto,
                flipHorizontal = false
            )
            heroCockpitView.applyLicensePlate(plateText, plateStyle, meta.plateQuad)
            return
        }
        lifecycleScope.launch {
            val bmp = CarGarageRepository.loadHeroBitmap(this@LauncherActivity, modelId)
            val resolvedMeta = meta ?: CarGarageRepository.findModelMetadata(this@LauncherActivity, modelId)
            if (!isFinishing && !isDestroyed && ::heroCockpitView.isInitialized) {
                heroCockpitView.applyCarAppearance(
                    customBitmap = bmp,
                    colorPreset = colorPreset,
                    fallbackResId = R.drawable.bg_dudu_hero_car,
                    isCustomPhoto = isCustom,
                    isRealPhoto = resolvedMeta?.isRealPhoto == true,
                    flipHorizontal = flipH
                )
                heroCockpitView.applyLicensePlate(
                    plateText,
                    plateStyle,
                    if (isCustom) null else resolvedMeta?.plateQuad
                )
            }
        }
    }

    private fun initStatusBarActions() {
        binding.statusDateBlock.setOnClickListener {
            LunarCalendarDialog(this, resolveActiveTheme()).show()
        }
        binding.statusIconsBlock.setOnClickListener {
            ControlCenterDialog(this, resolveActiveTheme()) { toggleDayNightQuick() }.show()
        }
    }

    private fun initJidoTalkVoice() {
        VoiceOverlayManager.onOrbStateChanged = { state ->
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                handler.removeCallbacks(orbResetRunnable)
                val resId = when (state) {
                    is VoiceSessionUiState.Listening -> R.drawable.jido_orb_listening
                    is VoiceSessionUiState.Processing -> R.drawable.jido_orb_processing
                    is VoiceSessionUiState.Success -> R.drawable.jido_orb_done
                    else -> R.drawable.jido_orb_idle
                }
                dockVoiceOrbIcon?.setImageResource(resId)
                if (state is VoiceSessionUiState.Success) {
                    handler.postDelayed(orbResetRunnable, 1800L)
                }
            }
        }
    }

    private fun setupBackButtonHandler() {
        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    if (heroCockpitView.isShowingMap()) {
                        heroCockpitView.setMapVisible(false)
                    }
                }
            }
        )
    }

    override fun onResume() {
        super.onResume()
        enableImmersiveMode()
        FloatingChromeService.hide(this)
        mapPaneView.onResumeView()
        heroCockpitView.refreshGpsPermissionUi()
        mediaCardView.refreshState()
        weatherCardView.refreshCalendar()
        weatherCardView.fetchWeatherIfNeeded()
        handler.removeCallbacks(clockTicker)
        handler.post(clockTicker)
        rebuildFloatingDock(force = false)
        checkOtaUpdateIfStale()
    }

    override fun onPause() {
        super.onPause()
        mapPaneView.onPauseView()
        handler.removeCallbacks(clockTicker)
    }

    override fun onDestroy() {
        activeUpdateDialog?.dismiss()
        activeUpdateDialog = null
        activeSettingsDialog?.dismiss()
        activeSettingsDialog = null
        VoiceOverlayManager.onOrbStateChanged = null
        mapPaneView.onDestroyView()
        weatherCardView.onDestroyView()
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) enableImmersiveMode()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        enableImmersiveMode()
        rebuildFloatingDock(force = true)
    }

    private fun enableImmersiveMode() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val controller = WindowInsetsControllerCompat(window, binding.root)
        controller.hide(WindowInsetsCompat.Type.systemBars())
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    }

    private fun resolveActiveTheme(): JidoThemePreset {
        if (prefs.autoDayNight) {
            val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
            return if (hour in 6..17) {
                prefs.themePreset.takeIf { it.isLight } ?: JidoThemePreset.BLUR_WHITE
            } else {
                prefs.themePreset.takeIf { !it.isLight } ?: JidoThemePreset.BLUR_DARK
            }
        }
        return prefs.themePreset
    }

    private fun toggleDayNightQuick() {
        prefs.autoDayNight = false
        prefs.themePreset = if (resolveActiveTheme().isLight) {
            JidoThemePreset.BLUR_DARK
        } else {
            JidoThemePreset.BLUR_WHITE
        }
        applyActiveTheme(force = true)
    }

    private fun applyActiveTheme(force: Boolean = false) {
        val theme = resolveActiveTheme()
        if (!force && theme == lastAppliedTheme) return
        lastAppliedTheme = theme

        if (prefs.wallpaperEnabled) {
            binding.ivWallpaper.visibility = View.VISIBLE
            binding.wallpaperScrim.setBackgroundColor(
                if (theme.isLight) 0xB8EEF2F7.toInt() else 0xA0070B14.toInt()
            )
        } else {
            binding.ivWallpaper.visibility = View.GONE
            binding.wallpaperScrim.setBackgroundColor(theme.rootBg)
        }

        // Top status bar colors
        binding.tvClock.setTextColor(theme.textPrimary)
        binding.tvDateLunar.setTextColor(theme.textSecondary)
        binding.tvNetType.setTextColor(theme.textPrimary)
        binding.clockDivider.setBackgroundColor(theme.borderColor)
        val statusTint = ColorStateList.valueOf(theme.textPrimary)
        listOf(binding.ivSignal, binding.ivWifi, binding.ivBluetooth, binding.ivGps).forEach {
            ImageViewCompat.setImageTintList(it, statusTint)
        }

        // Bottom floating DUDU Dock pill
        binding.dockContainer.background = GradientDrawable().apply {
            cornerRadius = dp(24).toFloat()
            val dockBg = if (theme.isLight) theme.dockBg else ((theme.dockBg and 0x00FFFFFF) or 0xF2000000.toInt())
            setColor(dockBg)
            setStroke(dp(1), theme.borderColor)
        }

        heroCockpitView.applyTheme(theme)
        weatherCardView.applyTheme(theme)
        mediaCardView.applyTheme(theme)
        rebuildFloatingDock(force = true)
    }

    /**
     * Builds the centered DUDU OS 7 Floating Dock Pill:
     * [Ứng dụng] · [4 Pinned Apps (Vietmap, Maps, MVtube, YouTube...)] · [Cài đặt] · [JidoTalk]
     */
    private fun rebuildFloatingDock(force: Boolean = false) {
        val theme = resolveActiveTheme()
        val rawPinned = prefs.getPinnedApps()
        val sig = "${theme.id}|${rawPinned.joinToString(",")}|${resources.displayMetrics.heightPixels}"
        if (!force && sig == lastDockSignature) return
        lastDockSignature = sig

        val container = binding.dockContainer
        container.removeAllViews()

        val isCompactH = resources.displayMetrics.heightPixels / resources.displayMetrics.density < 500f
        val iconSize = if (isCompactH) dp(44) else dp(50)
        val itemSpacing = if (isCompactH) dp(10) else dp(16)
        val tileBg = if (theme.isLight) theme.cardBg else ((theme.cardBg and 0x00FFFFFF) or 0xE6000000.toInt())

        // 1. All Apps tile
        container.addView(
            makeDockIconTile(
                label = "Ứng dụng",
                iconSize = iconSize,
                spacingEnd = itemSpacing,
                theme = theme,
                bgColor = tileBg,
                iconRes = R.drawable.ic_apps_circle,
                iconTint = theme.textPrimary,
                onClick = { openAllAppsDrawer() }
            )
        )

        // 2. Up to 4 Pinned Apps (single lookup per package, hi-res XXXHIGH icons!)
        val validPinned = rawPinned.mapNotNull { appRepo.getAppItem(it) }.take(PrefsManager.MAX_PINNED_APPS)
        validPinned.forEach { app ->
            container.addView(
                makeDockAppTile(
                    app = app,
                    iconSize = iconSize,
                    spacingEnd = itemSpacing,
                    theme = theme,
                    onClick = { openAppFullscreen(app.packageName) },
                    onLongClick = { anchor -> showPinnedAppMenu(anchor, app.packageName) }
                )
            )
        }

        // If fewer than 4 pinned apps, show "+" button to pin more
        if (validPinned.size < PrefsManager.MAX_PINNED_APPS) {
            container.addView(
                makeDockIconTile(
                    label = "Thêm app",
                    iconSize = iconSize,
                    spacingEnd = itemSpacing,
                    theme = theme,
                    bgColor = tileBg,
                    iconRes = R.drawable.ic_plus,
                    iconTint = theme.accentColor,
                    onClick = {
                        openAppPicker("Ghim ứng dụng lên Dock") { item ->
                            prefs.addPinnedApp(item.packageName)
                            rebuildFloatingDock(force = true)
                        }
                    }
                )
            )
        }

        // 3. Settings tile
        container.addView(
            makeDockIconTile(
                label = "Cài đặt",
                iconSize = iconSize,
                spacingEnd = itemSpacing,
                theme = theme,
                bgColor = tileBg,
                iconRes = R.drawable.ic_settings,
                iconTint = theme.textPrimary,
                onClick = { openSettingsDialog() }
            )
        )

        // 4. JidoTalk Glowing Orb tile
        val orbWrap = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setOnClickListener { triggerJidoTalk() }
            setOnLongClickListener { view ->
                val popup = PopupMenu(this@LauncherActivity, view)
                popup.menu.add(0, 0, 0, "Cài đặt trợ lý JidoTalk")
                popup.menu.add(0, 1, 1, "Về màn hình xe gốc (OEM)")
                popup.setOnMenuItemClickListener { item ->
                    when (item.itemId) {
                        0 -> startActivity(Intent(this@LauncherActivity, JidoTalkSettingsActivity::class.java))
                        1 -> openOemCarApp()
                    }
                    true
                }
                popup.show()
                true
            }
        }
        val ivOrb = ImageView(this).apply {
            setImageResource(R.drawable.jido_orb_idle)
            scaleType = ImageView.ScaleType.FIT_CENTER
            layoutParams = LinearLayout.LayoutParams(iconSize, iconSize)
        }
        dockVoiceOrbIcon = ivOrb
        orbWrap.addView(ivOrb)
        orbWrap.addView(TextView(this).apply {
            text = "JidoTalk"
            textSize = 10.5f
            paint.isFakeBoldText = true
            setTextColor(theme.accentColor)
            maxLines = 1
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(4) }
        })
        container.addView(orbWrap)
    }

    private fun makeDockIconTile(
        label: String,
        iconSize: Int,
        spacingEnd: Int,
        theme: JidoThemePreset,
        bgColor: Int,
        iconRes: Int,
        iconTint: Int,
        onClick: () -> Unit
    ): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { marginEnd = spacingEnd }

        val box = FrameLayout(this@LauncherActivity).apply {
            background = GradientDrawable().apply {
                cornerRadius = dp(14).toFloat()
                setColor(bgColor)
                setStroke(dp(1), theme.borderColor)
            }
            layoutParams = LinearLayout.LayoutParams(iconSize, iconSize)
            addView(ImageView(this@LauncherActivity).apply {
                setImageResource(iconRes)
                setColorFilter(iconTint)
                scaleType = ImageView.ScaleType.CENTER_INSIDE
                layoutParams = FrameLayout.LayoutParams(
                    (iconSize * 0.56f).toInt(), (iconSize * 0.56f).toInt(), Gravity.CENTER
                )
            })
        }
        addView(box)
        addView(TextView(this@LauncherActivity).apply {
            text = label
            textSize = 10.5f
            setTextColor(theme.textSecondary)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(dp(64), LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(4)
            }
        })
        setOnClickListener { onClick() }
    }

    private fun makeDockAppTile(
        app: AppItem,
        iconSize: Int,
        spacingEnd: Int,
        theme: JidoThemePreset,
        onClick: () -> Unit,
        onLongClick: (View) -> Unit
    ): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { marginEnd = spacingEnd }

        val iv = ImageView(this@LauncherActivity).apply {
            setImageDrawable(app.icon)
            scaleType = ImageView.ScaleType.FIT_CENTER
            clipToOutline = true
            background = GradientDrawable().apply {
                cornerRadius = dp(14).toFloat()
                setColor(Color.TRANSPARENT)
            }
            layoutParams = LinearLayout.LayoutParams(iconSize, iconSize)
        }
        addView(iv)
        addView(TextView(this@LauncherActivity).apply {
            text = app.label
            textSize = 10.5f
            setTextColor(theme.textSecondary)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(dp(68), LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(4)
            }
        })
        setOnClickListener { onClick() }
        setOnLongClickListener { v -> onLongClick(v); true }
    }

    private fun showPinnedAppMenu(anchor: View, pkg: String) {
        val popup = PopupMenu(this, anchor)
        popup.menu.add(0, 1, 0, "Mở ứng dụng")
        popup.menu.add(0, 2, 1, "Thay bằng ứng dụng khác")
        popup.menu.add(0, 3, 2, "Bỏ ghim khỏi Dock")
        popup.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                1 -> openAppFullscreen(pkg)
                2 -> openAppPicker("Chọn ứng dụng thay thế") { newApp ->
                    val list = prefs.getPinnedApps().toMutableList()
                    val idx = list.indexOf(pkg)
                    if (idx >= 0) list[idx] = newApp.packageName else list.add(newApp.packageName)
                    prefs.savePinnedApps(list)
                    rebuildFloatingDock()
                }
                3 -> {
                    prefs.removePinnedApp(pkg)
                    rebuildFloatingDock()
                }
            }
            true
        }
        popup.show()
    }

    private fun openSettingsDialog(openGarageTab: Boolean = false) {
        activeSettingsDialog?.dismiss()
        activeSettingsDialog = SettingsDialog(
            context = this,
            prefs = prefs,
            initialOpenGarage = openGarageTab,
            onLayoutPreviewChanged = {
                applyActiveTheme(force = true)
                refreshCarGarageAppearance()
                mapPaneView.refreshSpeedDisplay()
            },
            onPickCustomCarPhoto = {
                try {
                    pickCarPhotoLauncher.launch(arrayOf("image/*"))
                } catch (_: Exception) {
                    Toast.makeText(this, "Không mở được bộ chọn ảnh trên thiết bị này", Toast.LENGTH_SHORT).show()
                }
            },
            onCommitRelaunch = {}
        ).also { it.show() }
    }

    private fun triggerJidoTalk() {
        val extVoice = prefs.externalVoicePackage
        if (!extVoice.isNullOrBlank() && appRepo.getAppItem(extVoice) != null) {
            openAppFullscreen(extVoice)
            return
        }
        val granted = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        if (granted) {
            VoiceDispatcher.request(this, "jido_orb")
        } else {
            requestMicPerm.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    private fun openPreferredNavApp() {
        val navPkg = listOf("vn.vietmap.live", "com.google.android.apps.maps")
            .firstOrNull { appRepo.getAppItem(it) != null }
        if (navPkg != null) {
            openAppFullscreen(navPkg)
        } else {
            Toast.makeText(this, "Chưa cài Vietmap Live hoặc Google Maps", Toast.LENGTH_SHORT).show()
        }
    }

    private fun openOemCarApp() {
        val oemPkg = prefs.oemCarPackage ?: appRepo.detectOemCarPackage()
        if (oemPkg != null) {
            prefs.oemCarPackage = oemPkg
            openAppFullscreen(oemPkg)
        } else {
            openAppPicker("Chọn app Về màn hình xe gốc") { item ->
                prefs.oemCarPackage = item.packageName
                openAppFullscreen(item.packageName)
            }
        }
    }

    private fun openAppFullscreen(packageName: String) {
        FloatingChromeService.show(this)
        splitEngine.launchFullscreen(packageName)
    }

    private fun openAllAppsDrawer() {
        AppDrawerDialog(
            context = this,
            appRepo = appRepo,
            onOpenFullscreen = { item -> openAppFullscreen(item.packageName) },
            onAssignToPane = { item, _ -> openAppFullscreen(item.packageName) },
            onPinToDock = { item ->
                prefs.addPinnedApp(item.packageName)
                rebuildFloatingDock()
                Toast.makeText(this, "Đã ghim ${item.label} lên Dock", Toast.LENGTH_SHORT).show()
            }
        ).show()
    }

    private fun openAppPicker(title: String, onPicked: (AppItem) -> Unit) {
        AppDrawerDialog(
            context = this,
            appRepo = appRepo,
            pickerTitle = title,
            onAppPicked = onPicked,
            onOpenFullscreen = {},
            onAssignToPane = { _, _ -> },
            onPinToDock = {}
        ).show()
    }

    private fun updateStatusBar() {
        val cal = Calendar.getInstance()
        val timeFmt = SimpleDateFormat("HH:mm", Locale.getDefault())
        val dayMonthFmt = SimpleDateFormat("dd/MM", Locale.getDefault())
        val dow = when (cal.get(Calendar.DAY_OF_WEEK)) {
            Calendar.SUNDAY -> "CN"
            Calendar.MONDAY -> "Th 2"
            Calendar.TUESDAY -> "Th 3"
            Calendar.WEDNESDAY -> "Th 4"
            Calendar.THURSDAY -> "Th 5"
            Calendar.FRIDAY -> "Th 6"
            Calendar.SATURDAY -> "Th 7"
            else -> ""
        }
        binding.tvClock.text = timeFmt.format(cal.time)
        binding.tvDateLunar.text = "$dow, ${dayMonthFmt.format(cal.time)} · ${LunarCalendarUtil.today().shortLabel()}"

        try {
            val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            val caps = cm.getNetworkCapabilities(cm.activeNetwork)
            val hasWifi = caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
            val hasCell = caps?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true
            binding.ivWifi.alpha = if (hasWifi) 1f else 0.25f
            binding.ivSignal.alpha = if (hasCell) 1f else 0.35f
            binding.tvNetType.text = if (hasCell) "4G" else if (hasWifi) "Wi-Fi" else "--"
        } catch (_: Exception) {
        }

        try {
            val bm = getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
            val btOn = bm.adapter?.isEnabled == true
            binding.ivBluetooth.alpha = if (btOn) 1f else 0.25f
        } catch (_: Exception) {
            binding.ivBluetooth.alpha = 0.5f
        }

        updateGpsStatusIcon()
    }

    private fun updateGpsStatusIcon() {
        if (!::mapPaneView.isInitialized) return
        binding.ivGps.alpha = when {
            !mapPaneView.hasLocationPermission() -> 0.25f
            lastGpsFixed -> 1f
            else -> 0.6f
        }
    }

    private fun checkOtaUpdateIfStale() {
        if (otaCheckInFlight) return
        val now = System.currentTimeMillis()
        if (now - prefs.lastOtaCheckTimeMs < OtaUpdateManager.AUTO_CHECK_COOLDOWN_MS) return

        otaCheckInFlight = true
        lifecycleScope.launch {
            try {
                OtaUpdateManager.checkForUpdate().onSuccess { info ->
                    prefs.lastOtaCheckTimeMs = System.currentTimeMillis()
                    if (info != null &&
                        !isFinishing &&
                        !isDestroyed &&
                        lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
                    ) {
                        activeUpdateDialog?.dismiss()
                        activeUpdateDialog = UpdateDialog(this@LauncherActivity, info).also { it.show() }
                    }
                }
            } finally {
                otaCheckInFlight = false
            }
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    companion object {
        const val EXTRA_RESTORE_SPLIT = "extra_restore_split"
        const val EXTRA_FROM_BOOT = "extra_from_boot"
    }
}
