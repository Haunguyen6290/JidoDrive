package com.jido.drive.ui

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.GestureDetector
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.doOnNextLayout
import androidx.core.widget.ImageViewCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import com.jido.drive.R
import com.jido.drive.data.AppRepository
import com.jido.drive.data.PrefsManager
import com.jido.drive.databinding.ActivityLauncherBinding
import com.jido.drive.engine.SplitWindowEngine
import com.jido.drive.extension.OtaUpdateManager
import com.jido.drive.model.AppCluster
import com.jido.drive.model.DockPosition
import com.jido.drive.model.JidoThemePreset
import com.jido.drive.model.PaneModule
import com.jido.drive.model.PaneSide
import com.jido.drive.model.SplitLayoutMode
import com.jido.drive.model.SplitPreset
import com.jido.drive.model.UiDensityMode
import com.jido.drive.panes.AnalogClockPaneView
import com.jido.drive.panes.ControlCenterPaneView
import com.jido.drive.panes.MapPaneView
import com.jido.drive.panes.MediaHubPaneView
import com.jido.drive.panes.WeatherCalendarPaneView
import com.jido.drive.service.FloatingChromeService
import com.jido.drive.service.JidoAccessibilityService
import com.jido.drive.service.JidoMediaNotificationListener
import com.jido.drive.ui.theme.CarDimens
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
import kotlin.math.abs

class LauncherActivity : AppCompatActivity() {

    private lateinit var binding: ActivityLauncherBinding
    private lateinit var prefs: PrefsManager
    private lateinit var appRepo: AppRepository
    private lateinit var splitEngine: SplitWindowEngine
    private lateinit var carDimens: CarDimens

    // Built-in live All-in-One pane views (run natively with ZERO Freeform required!)
    private lateinit var mapPaneView: MapPaneView
    private lateinit var mediaHubPaneView: MediaHubPaneView
    private lateinit var analogClockPaneView: AnalogClockPaneView
    private lateinit var controlCenterPaneView: ControlCenterPaneView
    private lateinit var weatherCalendarPaneView: WeatherCalendarPaneView

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(CarResponsive.wrapNormalizedFontScale(newBase))
    }

    private val requestLocationPerm = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { granted ->
        if (granted.values.any { it }) {
            mapPaneView.startLocationUpdates()
            weatherCalendarPaneView.fetchWeather()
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

    private val handler = Handler(Looper.getMainLooper())
    private var isPortraitSplit = false
    private var headersCollapsed = false
    private var otaCheckInFlight = false
    private var activeUpdateDialog: UpdateDialog? = null
    private var expandedSide: PaneSide? = null
    private var lastAppliedTheme: JidoThemePreset? = null

    private val orbResetRunnable = Runnable {
        binding.btnJidoVoiceOrb.setImageResource(R.drawable.jido_orb_idle)
    }

    private val clockTicker = object : Runnable {
        override fun run() {
            updateClockAndStatus()
            mediaHubPaneView.refreshState()
            if (prefs.autoDayNight) {
                applyActiveTheme()
            }
            handler.postDelayed(this, 15_000L)
        }
    }

    private val autoHideHeaderRunnable = Runnable {
        if (prefs.autoHideHeaders && !headersCollapsed) {
            setHeadersVisible(false, rebindApps = false)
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
        carDimens = CarResponsive.compute(this)

        initLivePaneModules()
        initJidoTalkVoice()
        setupDockActions()
        setupPaneControls()
        setupDividerDragAndDoubleTap()
        setupWatchdogBridge()
        setupBackButtonHandler()

        // Apply starred boot preset on cold start if configured
        if (prefs.autoLaunchOnStart) {
            prefs.getBootPreset()?.let { bootPreset ->
                prefs.leftPanePackage = bootPreset.leftPackage.ifBlank { PaneModule.MAP.id }
                prefs.rightPanePackage = bootPreset.rightPackage.ifBlank { PaneModule.MEDIA_HUB.id }
                prefs.splitRatioPercent = bootPreset.leftRatioPercent
            }
        }

        // Ensure all panes point to built-in plug-and-play widgets (zero Freeform required)
        if (!PaneModule.isModule(prefs.leftPanePackage)) prefs.leftPanePackage = PaneModule.MAP.id
        if (!PaneModule.isModule(prefs.rightPanePackage)) prefs.rightPanePackage = PaneModule.MEDIA_HUB.id
        if (!PaneModule.isModule(prefs.subRightPanePackage)) prefs.subRightPanePackage = PaneModule.ANALOG_CLOCK.id

        applyCarDimens()
        applyDockPosition()
        applyAdaptiveOrientation()
        applyLayoutMode(prefs.splitLayoutMode, relaunchApps = false)
        applyActiveTheme(force = true)
        mountBuiltInPanes()
        updateClockAndStatus()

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
            refreshDockPinnedApps()
            refreshPaneHeaders()
            syncWatchdogExpectedPackages()
        }
    }

    private fun initLivePaneModules() {
        mapPaneView = MapPaneView(
            context = this,
            onRequestLocationPermission = {
                requestLocationPerm.launch(
                    arrayOf(
                        Manifest.permission.ACCESS_FINE_LOCATION,
                        Manifest.permission.ACCESS_COARSE_LOCATION
                    )
                )
            },
            onOpenExternalNav = {
                val navPkg = listOf("vn.vietmap.live", "com.google.android.apps.maps")
                    .firstOrNull { appRepo.getAppItem(it) != null }
                if (navPkg != null) {
                    openAppFullscreen(navPkg)
                } else {
                    Toast.makeText(this, "Chưa cài Vietmap Live hoặc Google Maps", Toast.LENGTH_SHORT).show()
                }
            },
            onFirstLocationFix = {
                weatherCalendarPaneView.fetchWeather()
            },
            getSpeedOffsetKmh = { prefs.gpsSpeedOffsetKmh }
        )

        mediaHubPaneView = MediaHubPaneView(context = this)
        analogClockPaneView = AnalogClockPaneView(context = this)

        controlCenterPaneView = ControlCenterPaneView(
            context = this,
            onToggleDayNight = { toggleDayNightQuick() }
        )

        weatherCalendarPaneView = WeatherCalendarPaneView(
            context = this,
            getCoordinates = { mapPaneView.lastLat to mapPaneView.lastLon }
        )
    }

    private fun setupBackButtonHandler() {
        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    if (expandedSide != null) {
                        expandedSide = null
                        applyExpandedState()
                    }
                    // Consume Back on Home Dashboard so steering-wheel Back never destroys GPS
                }
            }
        )
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) enableImmersiveMode()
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
                binding.btnJidoVoiceOrb.setImageResource(resId)
                if (state is VoiceSessionUiState.Success) {
                    handler.postDelayed(orbResetRunnable, 1800L)
                }
            }
        }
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
            // AudioDucker trong JidoTalk tự giảm âm lượng khi nghe và tự phục hồi sau khi nói xong
            VoiceDispatcher.request(this, "jido_orb")
        } else {
            requestMicPerm.launch(Manifest.permission.RECORD_AUDIO)
        }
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

    private fun applyActiveTheme(force: Boolean = false) {
        val theme = resolveActiveTheme()
        if (!force && theme == lastAppliedTheme) return
        lastAppliedTheme = theme

        val density = prefs.densityMode
        val cornerPx = dp(density.cornerRadiusDp).toFloat()
        val rootPad = dp(density.rootPaddingDp)
        binding.rootContainer.setPadding(rootPad, rootPad, rootPad, rootPad)

        // Ambient wallpaper + frosted veil (CarPlay / LuxCar Glassmorphism)
        if (prefs.wallpaperEnabled) {
            binding.ivWallpaper.visibility = View.VISIBLE
            binding.wallpaperScrim.setBackgroundColor(
                if (theme.isLight) 0xB8EEF2F7.toInt() else 0x8C060A14.toInt()
            )
            binding.rootContainer.setBackgroundColor(android.graphics.Color.TRANSPARENT)
        } else {
            binding.ivWallpaper.visibility = View.GONE
            binding.wallpaperScrim.setBackgroundColor(theme.rootBg)
            binding.rootContainer.setBackgroundColor(android.graphics.Color.TRANSPARENT)
        }

        binding.dockContainer.background = GradientDrawable().apply {
            cornerRadius = if (density == UiDensityMode.FLAT) dp(4).toFloat() else (cornerPx + dp(2))
            setColor(theme.dockBg)
            setStroke(dp(1), theme.borderColor)
        }

        binding.tvClock.background = GradientDrawable().apply {
            cornerRadius = if (density == UiDensityMode.FLAT) dp(3).toFloat() else dp(12).toFloat()
            setColor(theme.accentColor)
        }
        binding.tvClock.setTextColor(android.graphics.Color.WHITE)

        // Mini Now-Playing Music Pill inside horizontal Dock
        binding.dockMiniMusic.background = GradientDrawable().apply {
            cornerRadius = if (density == UiDensityMode.FLAT) dp(4).toFloat() else dp(16).toFloat()
            setColor(theme.cardBg)
            setStroke(dp(1), theme.borderColor)
        }
        binding.tvMiniTrack.setTextColor(theme.textPrimary)
        binding.tvMiniArtist.setTextColor(theme.textSecondary)
        binding.btnMiniPlay.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(theme.accentColor)
        }
        binding.btnMiniNext.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(theme.headerBg)
        }
        binding.btnMiniNext.setTextColor(theme.textPrimary)

        val paneFrameBg = {
            GradientDrawable().apply {
                cornerRadius = cornerPx
                setColor(theme.paneBg)
                setStroke(dp(1), theme.borderColor)
            }
        }
        val headerBg = {
            GradientDrawable().apply {
                cornerRadii = floatArrayOf(
                    cornerPx, cornerPx,
                    cornerPx, cornerPx,
                    0f, 0f, 0f, 0f
                )
                setColor(theme.headerBg)
            }
        }

        binding.paneLeft.background = paneFrameBg()
        binding.paneRight.background = paneFrameBg()
        binding.paneSubRight.background = paneFrameBg()
        binding.headerLeft.background = headerBg()
        binding.headerRight.background = headerBg()
        binding.headerSubRight.background = headerBg()

        binding.tvTitleLeft.setTextColor(theme.textPrimary)
        binding.tvTitleRight.setTextColor(theme.textPrimary)
        binding.tvTitleSubRight.setTextColor(theme.textPrimary)
        binding.tvDate.setTextColor(theme.textSecondary)
        binding.tvLunarDate.setTextColor(theme.accentColor)
        binding.tvNetType.setTextColor(theme.accentColor)

        // Tint all Dock & Pane Header icons so Daylight mode never renders white-on-white
        val iconTint = ColorStateList.valueOf(theme.textPrimary)
        listOf(
            binding.btnOemCar, binding.btnSettings, binding.btnLayout, binding.btnAllApps,
            binding.btnBackLeft, binding.btnExpandLeft, binding.btnBackRight, binding.btnExpandRight,
            binding.btnExpandSubRight
        ).forEach { ImageViewCompat.setImageTintList(it, iconTint) }

        val statusTint = ColorStateList.valueOf(theme.accentColor)
        listOf(binding.ivSignal, binding.ivWifi, binding.ivBluetooth).forEach {
            ImageViewCompat.setImageTintList(it, statusTint)
        }

        binding.dividerPill.background = GradientDrawable().apply {
            cornerRadius = dp(6).toFloat()
            setColor(theme.accentColor)
        }

        if (density.hideHeaders) {
            setHeadersVisible(false, rebindApps = false)
        } else if (!prefs.autoHideHeaders) {
            setHeadersVisible(true, rebindApps = false)
        }

        mapPaneView.applyTheme(theme)
        mediaHubPaneView.applyTheme(theme)
        analogClockPaneView.applyTheme(theme)
        controlCenterPaneView.applyTheme(theme)
        weatherCalendarPaneView.applyTheme(theme)
    }

    private fun viewForModule(module: PaneModule): View = when (module) {
        PaneModule.MAP -> mapPaneView
        PaneModule.MEDIA_HUB -> mediaHubPaneView
        PaneModule.ANALOG_CLOCK -> analogClockPaneView
        PaneModule.CONTROL_CENTER -> controlCenterPaneView
        PaneModule.WEATHER_CALENDAR -> weatherCalendarPaneView
    }

    private fun mountBuiltInPanes() {
        mountSide(PaneSide.LEFT, prefs.leftPanePackage)
        mountSide(PaneSide.RIGHT, prefs.rightPanePackage)
        if (prefs.splitLayoutMode == SplitLayoutMode.THREE_ZONE) {
            mountSide(PaneSide.SUB_RIGHT, prefs.subRightPanePackage)
        }
        refreshPaneHeaders()
    }

    private fun mountSide(side: PaneSide, value: String?) {
        val body = when (side) {
            PaneSide.LEFT -> binding.bodyLeft
            PaneSide.RIGHT -> binding.bodyRight
            PaneSide.SUB_RIGHT -> binding.bodySubRight
        }
        val emptyView = when (side) {
            PaneSide.LEFT -> binding.emptyLeft
            PaneSide.RIGHT -> binding.emptyRight
            PaneSide.SUB_RIGHT -> null
        }

        // Remove any previously mounted built-in module from this body (keep emptyView intact)
        for (i in body.childCount - 1 downTo 0) {
            val child = body.getChildAt(i)
            if (child !== emptyView) {
                body.removeViewAt(i)
            }
        }

        val module = PaneModule.fromId(value)
        if (module != null) {
            val modView = viewForModule(module)
            (modView.parent as? ViewGroup)?.removeView(modView)
            emptyView?.visibility = View.GONE
            body.addView(
                modView,
                ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
            )
        } else {
            emptyView?.visibility = View.VISIBLE
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(EXTRA_RESTORE_SPLIT, false)) {
            FloatingChromeService.hide(this)
            JidoAccessibilityService.splitModeActive = true
            mountBuiltInPanes()
        }
    }

    override fun onResume() {
        super.onResume()
        enableImmersiveMode()
        FloatingChromeService.hide(this)
        JidoAccessibilityService.splitModeActive = true
        syncWatchdogExpectedPackages()
        mapPaneView.onResumeView()
        mediaHubPaneView.refreshState()
        controlCenterPaneView.refreshVolume()
        weatherCalendarPaneView.refreshCalendar()
        handler.removeCallbacks(clockTicker)
        handler.post(clockTicker)
        refreshDockPinnedApps()
        refreshPaneHeaders()
        scheduleAutoHideHeadersIfEnabled()
        checkOtaUpdateIfStale()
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

    override fun onPause() {
        super.onPause()
        mapPaneView.onPauseView()
        handler.removeCallbacks(clockTicker)
        handler.removeCallbacks(autoHideHeaderRunnable)
    }

    override fun onDestroy() {
        activeUpdateDialog?.dismiss()
        activeUpdateDialog = null
        VoiceOverlayManager.onOrbStateChanged = null
        mapPaneView.onDestroyView()
        weatherCalendarPaneView.onDestroyView()
        handler.removeCallbacksAndMessages(null)
        JidoAccessibilityService.onPaneMissingListener = null
        JidoAccessibilityService.splitModeActive = false
        super.onDestroy()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        enableImmersiveMode()
        carDimens = CarResponsive.compute(this)
        // Ensure all panes point to built-in plug-and-play widgets (zero Freeform required)
        if (!PaneModule.isModule(prefs.leftPanePackage)) prefs.leftPanePackage = PaneModule.MAP.id
        if (!PaneModule.isModule(prefs.rightPanePackage)) prefs.rightPanePackage = PaneModule.MEDIA_HUB.id
        if (!PaneModule.isModule(prefs.subRightPanePackage)) prefs.subRightPanePackage = PaneModule.ANALOG_CLOCK.id

        applyCarDimens()
        applyAdaptiveOrientation()
        refreshDockPinnedApps()
        refreshPaneHeaders()
        applySplitRatio(prefs.splitRatioPercent, relaunchApps = false)
    }

    private fun setupWatchdogBridge() {
        JidoAccessibilityService.onPaneMissingListener = { side, pkg ->
            if (!PaneModule.isModule(pkg)) {
                runOnUiThread {
                    if (!isDestroyed && !isFinishing) {
                        val bounds = getPaneBodyBounds(side)
                        splitEngine.launchInBounds(pkg, bounds, fromBackground = true)
                    }
                }
            }
        }
    }

    private fun syncWatchdogExpectedPackages() {
        val left = prefs.leftPanePackage
        val right = prefs.rightPanePackage
        JidoAccessibilityService.expectedLeftPackage = if (PaneModule.isModule(left)) null else left
        JidoAccessibilityService.expectedRightPackage = if (PaneModule.isModule(right)) null else right
    }

    private fun applyCarDimens() {
        val d = carDimens
        val rootPad = d.dpToPx(this, d.rootPaddingDp.coerceAtLeast(8))
        binding.rootContainer.setPadding(rootPad, rootPad, rootPad, rootPad)

        binding.tvClock.setTextSize(TypedValue.COMPLEX_UNIT_SP, d.clockTextSp)
        binding.tvDate.setTextSize(TypedValue.COMPLEX_UNIT_SP, d.dateTextSp)
        binding.tvNetType.setTextSize(TypedValue.COMPLEX_UNIT_SP, d.statusTextSp)

        val statusIconPx = d.dpToPx(this, d.statusIconDp)
        listOf(binding.ivSignal, binding.ivWifi, binding.ivBluetooth).forEach { iv ->
            iv.layoutParams = iv.layoutParams.apply {
                width = statusIconPx
                height = statusIconPx
            }
        }

        val headerH = d.dpToPx(this, d.paneHeaderHeightDp)
        val headerBtn = d.dpToPx(this, d.paneHeaderBtnDp)
        val titleIcon = d.dpToPx(this, d.paneTitleIconDp)
        val plusSize = d.dpToPx(this, d.emptyPlusSizeDp)

        listOf(binding.headerLeft, binding.headerRight).forEach { hdr ->
            hdr.layoutParams = hdr.layoutParams.apply { height = headerH }
        }
        listOf(binding.btnBackLeft, binding.btnExpandLeft, binding.btnBackRight, binding.btnExpandRight).forEach { btn ->
            btn.layoutParams = btn.layoutParams.apply {
                width = headerBtn
                height = headerBtn
            }
        }
        listOf(binding.ivIconLeft, binding.ivIconRight).forEach { iv ->
            iv.layoutParams = iv.layoutParams.apply {
                width = titleIcon
                height = titleIcon
            }
        }
        listOf(binding.ivEmptyLeftPlus, binding.ivEmptyRightPlus).forEach { iv ->
            iv.layoutParams = iv.layoutParams.apply {
                width = plusSize
                height = plusSize
            }
        }
        binding.tvTitleLeft.setTextSize(TypedValue.COMPLEX_UNIT_SP, d.paneTitleTextSp)
        binding.tvTitleRight.setTextSize(TypedValue.COMPLEX_UNIT_SP, d.paneTitleTextSp)
        binding.tvEmptyLeftHint.setTextSize(TypedValue.COMPLEX_UNIT_SP, d.emptyHintTextSp)
        binding.tvEmptyRightHint.setTextSize(TypedValue.COMPLEX_UNIT_SP, d.emptyHintTextSp)
    }

    private fun enableImmersiveMode() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val controller = WindowInsetsControllerCompat(window, binding.root)
        controller.hide(WindowInsetsCompat.Type.systemBars())
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    }

    private fun paneLabel(side: PaneSide): String = when {
        side == PaneSide.SUB_RIGHT -> "Ô phụ"
        side == PaneSide.LEFT && isPortraitSplit -> "Ô trên"
        side == PaneSide.RIGHT && isPortraitSplit -> "Ô dưới"
        side == PaneSide.LEFT -> "Ô trái"
        else -> "Ô phải"
    }

    private fun setupDockActions() {
        binding.clockBlock.setOnClickListener {
            LunarCalendarDialog(this, resolveActiveTheme()).show()
        }
        binding.statusRow.setOnClickListener {
            ControlCenterDialog(this, resolveActiveTheme()) { toggleDayNightQuick() }.show()
        }
        binding.dockMiniMusic.setOnClickListener {
            ControlCenterDialog(this, resolveActiveTheme()) { toggleDayNightQuick() }.show()
        }
        binding.btnMiniPlay.setOnClickListener {
            JidoMediaNotificationListener.togglePlayPause(this)
            handler.postDelayed({ updateClockAndStatus(); mediaHubPaneView.refreshState() }, 180L)
        }
        binding.btnMiniNext.setOnClickListener {
            JidoMediaNotificationListener.next(this)
            handler.postDelayed({ updateClockAndStatus(); mediaHubPaneView.refreshState() }, 180L)
        }

        binding.btnJidoVoiceOrb.setOnClickListener {
            triggerJidoTalk()
        }
        binding.btnJidoVoiceOrb.setOnLongClickListener { view ->
            val popup = PopupMenu(this, view)
            popup.menu.add(0, 0, 0, "Cài đặt trợ lý JidoTalk (Vô-lăng, Bản đồ, Giọng đọc)")
            popup.menu.add(0, 1, 1, "Dùng JidoTalk tích hợp (mặc định)")
            popup.menu.add(0, 2, 2, "Liên kết app giọng nói ngoài")
            popup.setOnMenuItemClickListener { item ->
                when (item.itemId) {
                    0 -> startActivity(Intent(this, JidoTalkSettingsActivity::class.java))
                    1 -> {
                        prefs.externalVoicePackage = null
                        Toast.makeText(this, "Đã chuyển về JidoTalk tích hợp", Toast.LENGTH_SHORT).show()
                    }
                    2 -> openAppPicker("Chọn app giọng nói ngoài") { app ->
                        prefs.externalVoicePackage = app.packageName
                        Toast.makeText(this, "Đã liên kết nút JidoTalk với ${app.label}", Toast.LENGTH_SHORT).show()
                    }
                }
                true
            }
            popup.show()
            true
        }

        binding.btnOemCar.setOnClickListener {
            val oemPkg = prefs.oemCarPackage ?: appRepo.detectOemCarPackage()
            if (oemPkg != null) {
                prefs.oemCarPackage = oemPkg
                openAppFullscreen(oemPkg)
            } else {
                Toast.makeText(
                    this,
                    "Chưa tìm thấy app Về xe gốc. Nhấn giữ nút này để chọn thủ công.",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }

        binding.btnOemCar.setOnLongClickListener {
            openAppPicker("Chọn app Về màn hình xe gốc") { item ->
                prefs.oemCarPackage = item.packageName
                Toast.makeText(this, "Đã gán nút Về xe: ${item.label}", Toast.LENGTH_SHORT).show()
            }
            true
        }

        binding.btnSettings.setOnClickListener {
            SettingsDialog(
                context = this,
                prefs = prefs,
                onLayoutPreviewChanged = {
                    applyDockPosition()
                    applyActiveTheme(force = true)
                    mapPaneView.refreshSpeedDisplay()
                    if (!prefs.autoHideHeaders) {
                        setHeadersVisible(true, rebindApps = false)
                    }
                },
                onCommitRelaunch = {
                    scheduleAutoHideHeadersIfEnabled()
                }
            ).show()
        }

        binding.btnLayout.setOnClickListener {
            LayoutDialog(
                context = this,
                prefs = prefs,
                appRepo = appRepo,
                theme = resolveActiveTheme(),
                onLayoutModeSelected = { mode ->
                    expandedSide = null
                    applyLayoutMode(mode, relaunchApps = false)
                },
                onCommitRelaunch = {
                    relaunchExternalPanesIfAny()
                },
                onSwapPanes = {
                    swapPanes()
                },
                onApplyPreset = { preset ->
                    applyPreset(preset)
                }
            ).show()
        }

        binding.btnAllApps.setOnClickListener {
            openAllAppsDrawer()
        }
    }

    private fun setupPaneControls() {
        binding.btnBackLeft.setOnClickListener { triggerPaneBack(PaneSide.LEFT) }
        binding.btnTitleLeft.setOnClickListener { showPaneModulePicker(it, PaneSide.LEFT) }
        binding.emptyLeft.setOnClickListener {
            val cur = prefs.leftPanePackage
            if (!cur.isNullOrBlank() && !PaneModule.isModule(cur)) {
                launchExternalPane(PaneSide.LEFT)
            } else {
                showPaneModulePicker(it, PaneSide.LEFT)
            }
        }
        binding.btnExpandLeft.setOnClickListener { togglePaneFullscreen(PaneSide.LEFT) }

        binding.btnBackRight.setOnClickListener { triggerPaneBack(PaneSide.RIGHT) }
        binding.btnTitleRight.setOnClickListener { showPaneModulePicker(it, PaneSide.RIGHT) }
        binding.emptyRight.setOnClickListener {
            val cur = prefs.rightPanePackage
            if (!cur.isNullOrBlank() && !PaneModule.isModule(cur)) {
                launchExternalPane(PaneSide.RIGHT)
            } else {
                showPaneModulePicker(it, PaneSide.RIGHT)
            }
        }
        binding.btnExpandRight.setOnClickListener { togglePaneFullscreen(PaneSide.RIGHT) }

        binding.btnTitleSubRight.setOnClickListener { showPaneModulePicker(it, PaneSide.SUB_RIGHT) }
        binding.btnExpandSubRight.setOnClickListener { togglePaneFullscreen(PaneSide.SUB_RIGHT) }
    }

    private fun showPaneModulePicker(anchor: View, side: PaneSide) {
        WidgetPickerDialog(
            context = this,
            title = "Chọn Widget cho ${paneLabel(side)}",
            theme = resolveActiveTheme(),
            onModuleSelected = { mod -> assignAppToPane(mod.id, side) }
        ).show()
    }

    private fun openExternalOrAssignPane(packageName: String, side: PaneSide) {
        if (splitEngine.isFreeformEnabled()) {
            assignAppToPane(packageName, side)
        } else {
            openAppFullscreen(packageName)
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun setupDividerDragAndDoubleTap() {
        val gestureDetector = GestureDetector(
            this,
            object : GestureDetector.SimpleOnGestureListener() {
                override fun onDoubleTap(e: MotionEvent): Boolean {
                    swapPanes()
                    return true
                }

                override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
                    if (headersCollapsed) {
                        setHeadersVisible(true, rebindApps = false)
                        scheduleAutoHideHeadersIfEnabled()
                    }
                    return true
                }
            }
        )

        var startCoordinate = 0f
        var startRatio = 50
        var isDragging = false

        binding.dividerContainer.setOnTouchListener { _, event ->
            gestureDetector.onTouchEvent(event)
            val totalSize = if (isPortraitSplit) {
                binding.splitContainer.height.toFloat()
            } else {
                binding.splitContainer.width.toFloat()
            }
            if (totalSize <= 0f) return@setOnTouchListener true

            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    startCoordinate = if (isPortraitSplit) event.rawY else event.rawX
                    startRatio = prefs.splitRatioPercent
                    isDragging = false
                    binding.dividerPill.scaleX = 1.25f
                    binding.dividerPill.scaleY = 1.1f
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val current = if (isPortraitSplit) event.rawY else event.rawX
                    val delta = current - startCoordinate
                    if (abs(delta) > 12f) isDragging = true
                    if (isDragging) {
                        val deltaPercent = ((delta / totalSize) * 100f).toInt()
                        applySplitRatio((startRatio + deltaPercent).coerceIn(30, 70), relaunchApps = false)
                    }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    binding.dividerPill.scaleX = 1f
                    binding.dividerPill.scaleY = 1f
                    if (isDragging) {
                        val snapped = snapRatio(getCurrentLeftWeightPercent())
                        prefs.splitRatioPercent = snapped
                        applySplitRatio(snapped, relaunchApps = true)
                    }
                    isDragging = false
                    true
                }
                else -> false
            }
        }
    }

    private fun snapRatio(raw: Int): Int =
        listOf(30, 40, 50, 60, 70).minByOrNull { abs(it - raw) } ?: raw.coerceIn(30, 70)

    private fun getCurrentLeftWeightPercent(): Int {
        val lp = binding.paneLeft.layoutParams as LinearLayout.LayoutParams
        return lp.weight.toInt().coerceIn(30, 70)
    }

    private fun applyDockPosition() {
        val pos = prefs.dockPosition
        val dock = binding.dockContainer
        val split = binding.splitContainer
        val root = binding.rootContainer
        root.removeAllViews()

        val gap = dp(8)
        val density = prefs.densityMode
        if (pos.isHorizontal) {
            root.orientation = LinearLayout.VERTICAL
            dock.orientation = LinearLayout.HORIZONTAL
            dock.gravity = Gravity.CENTER_VERTICAL
            dock.setPadding(dp(12), dp(6), dp(12), dp(6))
            dock.layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(density.dockHeightDp)
            ).apply {
                topMargin = if (pos == DockPosition.BOTTOM) gap else 0
                bottomMargin = if (pos == DockPosition.TOP) gap else 0
            }
            split.layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
            )
            binding.pinnedAppsContainer.orientation = LinearLayout.HORIZONTAL
            binding.pinnedAppsContainer.layoutParams = LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f
            )
            binding.dockMiniMusic.visibility = if (density.compactMiniMusic) View.GONE else View.VISIBLE
            binding.statusRow.visibility = View.VISIBLE
            binding.dateLunarRow.orientation = LinearLayout.HORIZONTAL
            (binding.tvLunarDate.layoutParams as? LinearLayout.LayoutParams)?.marginStart = dp(4)
            binding.tvClock.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            binding.tvClock.setPadding(dp(10), dp(2), dp(10), dp(2))
            binding.tvDate.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
            binding.tvLunarDate.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)

            if (pos == DockPosition.TOP) {
                root.addView(dock)
                root.addView(split)
            } else {
                root.addView(split)
                root.addView(dock)
            }
        } else {
            root.orientation = LinearLayout.HORIZONTAL
            dock.orientation = LinearLayout.VERTICAL
            dock.gravity = Gravity.CENTER_HORIZONTAL
            dock.setPadding(dp(4), dp(8), dp(4), dp(8))
            dock.layoutParams = LinearLayout.LayoutParams(
                carDimens.dpToPx(this, carDimens.dockWidthDp.coerceAtLeast(74)),
                LinearLayout.LayoutParams.MATCH_PARENT
            ).apply {
                marginStart = if (pos == DockPosition.RIGHT) gap else 0
                marginEnd = if (pos == DockPosition.LEFT) gap else 0
            }
            split.layoutParams = LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.MATCH_PARENT, 1f
            )
            binding.pinnedAppsContainer.orientation = LinearLayout.VERTICAL
            binding.pinnedAppsContainer.layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
            )
            binding.dockMiniMusic.visibility = View.GONE
            binding.statusRow.visibility = View.VISIBLE
            binding.dateLunarRow.orientation = LinearLayout.VERTICAL
            (binding.tvLunarDate.layoutParams as? LinearLayout.LayoutParams)?.marginStart = 0
            binding.tvClock.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            binding.tvClock.setPadding(dp(6), dp(2), dp(6), dp(2))
            binding.tvDate.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f)
            binding.tvLunarDate.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9f)

            if (pos == DockPosition.LEFT) {
                root.addView(dock)
                root.addView(split)
            } else {
                root.addView(split)
                root.addView(dock)
            }
        }
        refreshDockPinnedApps()
    }

    private fun applyAdaptiveOrientation() {
        isPortraitSplit = carDimens.isPortrait
        binding.splitContainer.orientation =
            if (isPortraitSplit) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL

        val dividerLp = binding.dividerContainer.layoutParams as LinearLayout.LayoutParams
        val pillLp = binding.dividerPill.layoutParams
        val thickPx = carDimens.dpToPx(this, carDimens.dividerThicknessDp)
        val pillLenPx = carDimens.dpToPx(this, carDimens.dividerPillLengthDp)
        if (isPortraitSplit) {
            dividerLp.width = LinearLayout.LayoutParams.MATCH_PARENT
            dividerLp.height = thickPx
            pillLp.width = pillLenPx
            pillLp.height = dp(5)
        } else {
            dividerLp.width = thickPx
            dividerLp.height = LinearLayout.LayoutParams.MATCH_PARENT
            pillLp.width = dp(5)
            pillLp.height = pillLenPx
        }
        binding.dividerContainer.layoutParams = dividerLp
        binding.dividerPill.layoutParams = pillLp
    }

    private fun applyLayoutMode(mode: SplitLayoutMode, relaunchApps: Boolean) {
        isPortraitSplit = carDimens.isPortrait || mode == SplitLayoutMode.STACK_TOP_BOTTOM
        binding.splitContainer.orientation =
            if (isPortraitSplit) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL

        val dividerLp = binding.dividerContainer.layoutParams as LinearLayout.LayoutParams
        val pillLp = binding.dividerPill.layoutParams
        val thickPx = carDimens.dpToPx(this, carDimens.dividerThicknessDp)
        val pillLenPx = carDimens.dpToPx(this, carDimens.dividerPillLengthDp)
        if (isPortraitSplit) {
            dividerLp.width = LinearLayout.LayoutParams.MATCH_PARENT
            dividerLp.height = thickPx
            pillLp.width = pillLenPx
            pillLp.height = dp(5)
        } else {
            dividerLp.width = thickPx
            dividerLp.height = LinearLayout.LayoutParams.MATCH_PARENT
            pillLp.width = dp(5)
            pillLp.height = pillLenPx
        }
        binding.dividerContainer.layoutParams = dividerLp
        binding.dividerPill.layoutParams = pillLp

        when (mode) {
            SplitLayoutMode.SINGLE_FOCUS -> {
                binding.paneLeft.visibility = View.VISIBLE
                binding.dividerContainer.visibility = View.GONE
                binding.rightColumn.visibility = View.GONE
            }
            SplitLayoutMode.THREE_ZONE -> {
                binding.paneLeft.visibility = View.VISIBLE
                binding.dividerContainer.visibility = View.VISIBLE
                binding.rightColumn.visibility = View.VISIBLE
                binding.paneRight.visibility = View.VISIBLE
                binding.paneSubRight.visibility = View.VISIBLE
                applySplitRatio(mode.defaultRatio, relaunchApps = relaunchApps)
                mountBuiltInPanes()
            }
            else -> {
                binding.paneLeft.visibility = View.VISIBLE
                binding.dividerContainer.visibility = View.VISIBLE
                binding.rightColumn.visibility = View.VISIBLE
                binding.paneRight.visibility = View.VISIBLE
                binding.paneSubRight.visibility = View.GONE
                val ratio = if (mode == SplitLayoutMode.STACK_TOP_BOTTOM) 50 else prefs.splitRatioPercent
                applySplitRatio(ratio, relaunchApps = relaunchApps)
            }
        }
    }

    private fun applySplitRatio(leftPercent: Int, relaunchApps: Boolean) {
        val clamped = leftPercent.coerceIn(30, 70)
        val rightPercent = 100 - clamped
        val leftLp = binding.paneLeft.layoutParams as LinearLayout.LayoutParams
        val rightLp = binding.rightColumn.layoutParams as LinearLayout.LayoutParams

        if (isPortraitSplit) {
            leftLp.width = LinearLayout.LayoutParams.MATCH_PARENT
            leftLp.height = 0
            rightLp.width = LinearLayout.LayoutParams.MATCH_PARENT
            rightLp.height = 0
        } else {
            leftLp.width = 0
            leftLp.height = LinearLayout.LayoutParams.MATCH_PARENT
            rightLp.width = 0
            rightLp.height = LinearLayout.LayoutParams.MATCH_PARENT
        }
        leftLp.weight = clamped.toFloat()
        rightLp.weight = rightPercent.toFloat()

        binding.paneLeft.layoutParams = leftLp
        binding.rightColumn.layoutParams = rightLp

        if (relaunchApps) relaunchExternalPanesIfAny()
    }

    private fun relaunchExternalPanesIfAny() {
        val hasExternal = (!prefs.leftPanePackage.isNullOrBlank() && !PaneModule.isModule(prefs.leftPanePackage)) ||
            (!prefs.rightPanePackage.isNullOrBlank() && !PaneModule.isModule(prefs.rightPanePackage))
        if (!hasExternal || !splitEngine.isFreeformEnabled()) return

        binding.splitContainer.requestLayout()
        binding.splitContainer.doOnNextLayout {
            if (!PaneModule.isModule(prefs.leftPanePackage)) launchExternalPane(PaneSide.LEFT)
            if (!PaneModule.isModule(prefs.rightPanePackage)) {
                handler.postDelayed({ launchExternalPane(PaneSide.RIGHT) }, 160L)
            }
        }
    }

    private fun refreshDockPinnedApps() {
        val container = binding.pinnedAppsContainer
        container.removeAllViews()

        val rawPinned = prefs.getPinnedApps()
        val validPinned = rawPinned.filter { appRepo.getAppItem(it) != null }
        if (validPinned.size != rawPinned.size) prefs.savePinnedApps(validPinned)

        val isHorizontalDock = prefs.dockPosition.isHorizontal
        val screenH = resources.displayMetrics.heightPixels / resources.displayMetrics.density
        val slotSize = if (isHorizontalDock) {
            dp(48)
        } else {
            val vertDp = if (screenH < 560f) 34 else 40
            dp(vertDp)
        }
        val marginPx = if (isHorizontalDock) dp(6) else dp(3)

        validPinned.forEach { pkg ->
            val app = appRepo.getAppItem(pkg) ?: return@forEach
            val iv = ImageView(this).apply {
                layoutParams = LinearLayout.LayoutParams(slotSize, slotSize).apply {
                    if (isHorizontalDock) {
                        marginStart = marginPx
                        marginEnd = marginPx
                        gravity = Gravity.CENTER_VERTICAL
                    } else {
                        topMargin = marginPx
                        bottomMargin = marginPx
                        gravity = Gravity.CENTER_HORIZONTAL
                    }
                }
                setBackgroundResource(R.drawable.bg_dock_slot)
                setPadding(dp(5), dp(5), dp(5), dp(5))
                scaleType = ImageView.ScaleType.FIT_CENTER
                setImageDrawable(app.icon)
                setOnClickListener { openAppFullscreen(pkg) }
                setOnLongClickListener { view ->
                    val popup = PopupMenu(this@LauncherActivity, view)
                    popup.menu.add(0, 1, 0, "Mở toàn màn hình")
                    popup.menu.add(0, 2, 1, "Bỏ ghim khỏi Dock")
                    popup.setOnMenuItemClickListener { item ->
                        when (item.itemId) {
                            1 -> openAppFullscreen(pkg)
                            2 -> {
                                prefs.removePinnedApp(pkg)
                                refreshDockPinnedApps()
                            }
                        }
                        true
                    }
                    popup.show()
                    true
                }
            }
            container.addView(iv)
        }

        // Render App Clusters (2x2 mini-grid icon tiles on Dock, LuxCar style!)
        val clusters = prefs.getClusters()
        val activeTheme = resolveActiveTheme()
        clusters.forEach { cluster ->
            val gridTile = android.widget.GridLayout(this).apply {
                columnCount = 2
                rowCount = 2
                layoutParams = LinearLayout.LayoutParams(slotSize, slotSize).apply {
                    if (isHorizontalDock) {
                        marginStart = marginPx
                        marginEnd = marginPx
                        gravity = Gravity.CENTER_VERTICAL
                    } else {
                        topMargin = marginPx
                        bottomMargin = marginPx
                        gravity = Gravity.CENTER_HORIZONTAL
                    }
                }
                background = GradientDrawable().apply {
                    cornerRadius = dp(12).toFloat()
                    setColor(activeTheme.cardBg)
                    setStroke(dp(1), activeTheme.accentColor)
                }
                setPadding(dp(4), dp(4), dp(4), dp(4))
                val miniSize = ((slotSize - dp(12)) / 2).coerceAtLeast(dp(14))
                cluster.packages.take(4).forEach { pkg ->
                    val app = appRepo.getAppItem(pkg)
                    addView(ImageView(this@LauncherActivity).apply {
                        setImageDrawable(app?.icon)
                        scaleType = ImageView.ScaleType.FIT_CENTER
                        layoutParams = android.widget.GridLayout.LayoutParams().apply {
                            width = miniSize
                            height = miniSize
                            setMargins(dp(1), dp(1), dp(1), dp(1))
                        }
                    })
                }
                setOnClickListener { v -> showClusterPopup(v, cluster) }
            }
            container.addView(gridTile)
        }

        if (validPinned.size < PrefsManager.MAX_PINNED_APPS) {
            val addBtn = ImageView(this).apply {
                layoutParams = LinearLayout.LayoutParams(slotSize, slotSize).apply {
                    if (isHorizontalDock) {
                        marginStart = marginPx
                        marginEnd = marginPx
                        gravity = Gravity.CENTER_VERTICAL
                    } else {
                        topMargin = marginPx
                        bottomMargin = marginPx
                        gravity = Gravity.CENTER_HORIZONTAL
                    }
                }
                setBackgroundResource(R.drawable.bg_dock_slot)
                setPadding(dp(11), dp(11), dp(11), dp(11))
                setImageResource(R.drawable.ic_plus)
                setOnClickListener {
                    openAppPicker("Ghim ứng dụng lên Dock") { item ->
                        prefs.addPinnedApp(item.packageName)
                        refreshDockPinnedApps()
                    }
                }
            }
            container.addView(addBtn)
        }
    }

    private fun showClusterPopup(anchor: View, cluster: AppCluster) {
        val popup = PopupMenu(this, anchor)
        cluster.packages.forEachIndexed { idx, pkg ->
            val lbl = appRepo.getAppItem(pkg)?.label ?: pkg
            popup.menu.add(0, idx, idx, lbl)
        }
        popup.menu.add(0, 999, 99, "Xoá cụm '${cluster.name}'")
        popup.setOnMenuItemClickListener { item ->
            if (item.itemId == 999) {
                prefs.deleteCluster(cluster.id)
                refreshDockPinnedApps()
            } else {
                cluster.packages.getOrNull(item.itemId)?.let { openAppFullscreen(it) }
            }
            true
        }
        popup.show()
    }

    private fun refreshPaneHeaders() {
        updateSinglePaneHeader(PaneSide.LEFT, prefs.leftPanePackage)
        updateSinglePaneHeader(PaneSide.RIGHT, prefs.rightPanePackage)
        val subMod = PaneModule.fromId(prefs.subRightPanePackage)
        binding.tvTitleSubRight.text = "${subMod?.displayName ?: (appRepo.getAppItem(prefs.subRightPanePackage.orEmpty())?.label ?: "Ô phụ")} ▾"
    }

    private fun updateSinglePaneHeader(side: PaneSide, value: String?) {
        val tvTitle = if (side == PaneSide.LEFT) binding.tvTitleLeft else binding.tvTitleRight
        val ivIcon = if (side == PaneSide.LEFT) binding.ivIconLeft else binding.ivIconRight
        val tvHint = if (side == PaneSide.LEFT) binding.tvEmptyLeftHint else binding.tvEmptyRightHint

        val mod = PaneModule.fromId(value)
        if (mod != null) {
            tvTitle.text = "${mod.displayName} ▾"
            ivIcon.visibility = View.GONE
            return
        }

        if (!value.isNullOrBlank()) {
            val app = appRepo.getAppItem(value)
            tvTitle.text = "${app?.label ?: value} ▾"
            ivIcon.setImageDrawable(app?.icon)
            ivIcon.visibility = if (app?.icon != null) View.VISIBLE else View.GONE
            tvHint.text = "Chạm để mở lại ${app?.label ?: value}"
        } else {
            tvTitle.text = "${paneLabel(side)} ▾"
            ivIcon.visibility = View.GONE
            tvHint.text = getString(R.string.choose_app_for_pane)
        }
    }

    private fun assignAppToPane(value: String, side: PaneSide) {
        if (side == PaneSide.SUB_RIGHT) {
            prefs.subRightPanePackage = value
            mountBuiltInPanes()
            return
        }
        val opposite = if (side == PaneSide.LEFT) prefs.rightPanePackage else prefs.leftPanePackage
        if (value == opposite) {
            swapPanes()
            return
        }
        if (side == PaneSide.LEFT) prefs.leftPanePackage = value else prefs.rightPanePackage = value
        syncWatchdogExpectedPackages()
        mountBuiltInPanes()
        if (!PaneModule.isModule(value) && splitEngine.isFreeformEnabled()) {
            binding.splitContainer.post { launchExternalPane(side) }
        }
    }

    private fun swapPanes() {
        val oldLeft = prefs.leftPanePackage
        val oldRight = prefs.rightPanePackage
        prefs.leftPanePackage = oldRight
        prefs.rightPanePackage = oldLeft
        expandedSide = null
        applyExpandedState()
        syncWatchdogExpectedPackages()
        mountBuiltInPanes()
        relaunchExternalPanesIfAny()
    }

    private fun applyPreset(preset: SplitPreset) {
        prefs.leftPanePackage = preset.leftPackage.ifBlank { PaneModule.MAP.id }
        prefs.rightPanePackage = preset.rightPackage.ifBlank { PaneModule.MEDIA_HUB.id }
        prefs.splitRatioPercent = preset.leftRatioPercent
        expandedSide = null
        applyExpandedState()
        syncWatchdogExpectedPackages()
        mountBuiltInPanes()
        applySplitRatio(preset.leftRatioPercent, relaunchApps = true)
    }

    private fun launchExternalPane(side: PaneSide) {
        val pkg = if (side == PaneSide.LEFT) prefs.leftPanePackage else prefs.rightPanePackage
        if (pkg.isNullOrBlank() || PaneModule.isModule(pkg)) return
        splitEngine.launchInBounds(pkg, getPaneBodyBounds(side))
    }

    private fun getPaneBodyBounds(side: PaneSide): Rect {
        val targetView = if (side == PaneSide.LEFT) binding.bodyLeft else binding.bodyRight
        val loc = IntArray(2)
        targetView.getLocationOnScreen(loc)
        return Rect(loc[0], loc[1], loc[0] + targetView.width, loc[1] + targetView.height)
    }

    private fun triggerPaneBack(side: PaneSide) {
        val value = if (side == PaneSide.LEFT) prefs.leftPanePackage else prefs.rightPanePackage
        if (PaneModule.isModule(value)) {
            if (expandedSide == side) togglePaneFullscreen(side)
            return
        }
        JidoAccessibilityService.instance?.performBackInPane(getPaneBodyBounds(side))
    }

    private fun togglePaneFullscreen(side: PaneSide) {
        val value = when (side) {
            PaneSide.LEFT -> prefs.leftPanePackage
            PaneSide.RIGHT -> prefs.rightPanePackage
            PaneSide.SUB_RIGHT -> prefs.subRightPanePackage
        }
        if (value.isNullOrBlank()) {
            showPaneModulePicker(
                when (side) {
                    PaneSide.LEFT -> binding.btnTitleLeft
                    PaneSide.RIGHT -> binding.btnTitleRight
                    PaneSide.SUB_RIGHT -> binding.btnTitleSubRight
                },
                side
            )
            return
        }

        // Built-in modules expand seamlessly in-place with ZERO video reload!
        if (PaneModule.isModule(value)) {
            expandedSide = if (expandedSide == side) null else side
            applyExpandedState()
            return
        }

        openAppFullscreen(value)
    }

    private fun applyExpandedState() {
        when (expandedSide) {
            PaneSide.LEFT -> {
                binding.paneLeft.visibility = View.VISIBLE
                binding.dividerContainer.visibility = View.GONE
                binding.rightColumn.visibility = View.GONE
            }
            PaneSide.RIGHT -> {
                binding.paneLeft.visibility = View.GONE
                binding.dividerContainer.visibility = View.GONE
                binding.rightColumn.visibility = View.VISIBLE
                binding.paneRight.visibility = View.VISIBLE
                binding.paneSubRight.visibility = View.GONE
            }
            PaneSide.SUB_RIGHT -> {
                binding.paneLeft.visibility = View.GONE
                binding.dividerContainer.visibility = View.GONE
                binding.rightColumn.visibility = View.VISIBLE
                binding.paneRight.visibility = View.GONE
                binding.paneSubRight.visibility = View.VISIBLE
            }
            null -> {
                applyLayoutMode(prefs.splitLayoutMode, relaunchApps = false)
            }
        }
    }

    private fun openAppFullscreen(packageName: String) {
        JidoAccessibilityService.splitModeActive = false
        FloatingChromeService.show(this)
        splitEngine.launchFullscreen(packageName)
    }

    private fun openAllAppsDrawer() {
        AppDrawerDialog(
            context = this,
            appRepo = appRepo,
            onOpenFullscreen = { item -> openAppFullscreen(item.packageName) },
            onAssignToPane = { item, side ->
                if (splitEngine.isFreeformEnabled()) {
                    assignAppToPane(item.packageName, side)
                } else {
                    openAppFullscreen(item.packageName)
                }
            },
            onPinToDock = { item ->
                prefs.addPinnedApp(item.packageName)
                refreshDockPinnedApps()
                Toast.makeText(this, "Đã ghim ${item.label} lên Dock", Toast.LENGTH_SHORT).show()
            }
        ).show()
    }

    private fun openAppPicker(title: String, onPicked: (com.jido.drive.model.AppItem) -> Unit) {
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

    private fun scheduleAutoHideHeadersIfEnabled() {
        handler.removeCallbacks(autoHideHeaderRunnable)
        if (prefs.autoHideHeaders) {
            handler.postDelayed(autoHideHeaderRunnable, 4000L)
        }
    }

    private fun setHeadersVisible(visible: Boolean, rebindApps: Boolean) {
        headersCollapsed = !visible
        val vis = if (visible) View.VISIBLE else View.GONE
        binding.headerLeft.visibility = vis
        binding.headerRight.visibility = vis
        binding.headerSubRight.visibility = vis
        if (rebindApps) relaunchExternalPanesIfAny()
    }

    private fun updateClockAndStatus() {
        val cal = Calendar.getInstance()
        val timeFmt = SimpleDateFormat("HH:mm", Locale.getDefault())
        val dayMonthFmt = SimpleDateFormat("dd/MM", Locale.getDefault())
        val dow = when (cal.get(Calendar.DAY_OF_WEEK)) {
            Calendar.SUNDAY -> "CN"
            Calendar.MONDAY -> "T2"
            Calendar.TUESDAY -> "T3"
            Calendar.WEDNESDAY -> "T4"
            Calendar.THURSDAY -> "T5"
            Calendar.FRIDAY -> "T6"
            Calendar.SATURDAY -> "T7"
            else -> ""
        }
        binding.tvClock.text = timeFmt.format(cal.time)
        binding.tvDate.text = "$dow ${dayMonthFmt.format(cal.time)}"
        binding.tvLunarDate.text = LunarCalendarUtil.today().shortLabel()

        try {
            val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            val caps = cm.getNetworkCapabilities(cm.activeNetwork)
            val hasWifi = caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
            val hasCell = caps?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true
            binding.ivWifi.alpha = if (hasWifi) 1f else 0.25f
            binding.ivSignal.alpha = if (hasCell) 1f else 0.35f
            binding.tvNetType.text = if (hasCell) "4G" else if (hasWifi) "WF" else "--"
        } catch (_: Exception) {
        }

        try {
            val bm = getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
            val btOn = bm.adapter?.isEnabled == true
            binding.ivBluetooth.alpha = if (btOn) 1f else 0.25f
        } catch (_: Exception) {
            binding.ivBluetooth.alpha = 0.5f
        }

        // Refresh embedded Mini Now-Playing Music Pill on horizontal Dock
        val media = JidoMediaNotificationListener.getCurrentState(this)
        if (media.packageName.isNotBlank()) {
            binding.tvMiniTrack.text = media.title
            binding.tvMiniArtist.text = media.artist
            if (media.artwork != null) binding.ivMiniArt.setImageBitmap(media.artwork)
            else binding.ivMiniArt.setImageResource(R.drawable.jido_orb_idle)
            binding.btnMiniPlay.text = if (media.isPlaying) "❚❚" else "▶"
        } else {
            binding.tvMiniTrack.text = "Chưa phát nhạc"
            binding.tvMiniArtist.text = "MVtube / Spotify"
            binding.ivMiniArt.setImageResource(R.drawable.jido_orb_idle)
            binding.btnMiniPlay.text = "▶"
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    companion object {
        const val EXTRA_RESTORE_SPLIT = "extra_restore_split"
        const val EXTRA_FROM_BOOT = "extra_from_boot"
    }
}
