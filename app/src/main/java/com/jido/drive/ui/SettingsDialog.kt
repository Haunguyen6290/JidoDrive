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
import android.view.Gravity
import android.view.ViewGroup
import android.view.Window
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.jido.drive.BuildConfig
import com.jido.drive.R
import com.jido.drive.data.PrefsManager
import com.jido.drive.databinding.DialogSettingsBinding
import com.jido.drive.engine.SplitWindowEngine
import com.jido.drive.extension.DeviceLicenseGuard
import com.jido.drive.extension.OtaUpdateManager
import com.jido.drive.model.DockPosition
import com.jido.drive.model.JidoThemePreset
import com.jido.drive.service.JidoAccessibilityService
import com.jido.drive.ui.theme.CarResponsive
import com.jido.drive.voice.JidoTalkSettingsActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class SettingsDialog(
    context: Context,
    private val prefs: PrefsManager,
    private val onLayoutPreviewChanged: () -> Unit,
    private val onCommitRelaunch: () -> Unit
) : Dialog(context, R.style.Theme_JidoDrive_Dialog) {

    private lateinit var binding: DialogSettingsBinding
    private var needsRelaunch = false
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestWindowFeature(Window.FEATURE_NO_TITLE)
        binding = DialogSettingsBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val dimens = CarResponsive.compute(context)

        window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            val dm = context.resources.displayMetrics
            val dialogW = (dm.widthPixels * dimens.dialogWidthFraction).toInt()
                .coerceAtMost(dimens.dialogMaxWidthPx)
            setLayout(dialogW, ViewGroup.LayoutParams.WRAP_CONTENT)
        }

        binding.btnCloseSettings.setOnClickListener { dismiss() }

        // Dock position
        updateDockButtons()
        binding.btnDockLeft.setOnClickListener {
            prefs.dockPosition = DockPosition.LEFT
            updateDockButtons()
            needsRelaunch = true
            onLayoutPreviewChanged()
        }
        binding.btnDockRight.setOnClickListener {
            prefs.dockPosition = DockPosition.RIGHT
            updateDockButtons()
            needsRelaunch = true
            onLayoutPreviewChanged()
        }

        // Theme chips (6 Jido Drive themes) + Auto Day/Night
        binding.swAutoDayNight.isChecked = prefs.autoDayNight
        binding.swAutoDayNight.setOnCheckedChangeListener { _, checked ->
            prefs.autoDayNight = checked
            onLayoutPreviewChanged()
        }
        rebuildThemeChips()

        // Toggles
        binding.swAutoHideHeaders.isChecked = prefs.autoHideHeaders
        binding.swAutoHideHeaders.setOnCheckedChangeListener { _, checked ->
            prefs.autoHideHeaders = checked
            needsRelaunch = true
            onLayoutPreviewChanged()
        }

        binding.swAutoLaunch.isChecked = prefs.autoLaunchOnStart
        binding.swAutoLaunch.setOnCheckedChangeListener { _, checked ->
            prefs.autoLaunchOnStart = checked
        }

        binding.swWatchdog.isChecked = prefs.watchdogEnabled
        binding.swWatchdog.setOnCheckedChangeListener { _, checked ->
            prefs.watchdogEnabled = checked
        }

        binding.btnJidoTalkSettings.setOnClickListener {
            needsRelaunch = false
            context.startActivity(Intent(context, JidoTalkSettingsActivity::class.java))
            dismiss()
        }

        // Permission buttons
        refreshPermissionStatus()

        binding.btnPermOverlay.setOnClickListener {
            needsRelaunch = false
            try {
                val intent = Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:${context.packageName}")
                )
                context.startActivity(intent)
            } catch (_: Exception) {
                context.startActivity(Intent(Settings.ACTION_SETTINGS))
            }
            dismiss()
        }

        binding.btnPermAccessibility.setOnClickListener {
            needsRelaunch = false
            try {
                context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            } catch (_: Exception) {
                context.startActivity(Intent(Settings.ACTION_SETTINGS))
            }
            dismiss()
        }

        binding.btnDevOptions.setOnClickListener {
            needsRelaunch = false
            try {
                context.startActivity(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS))
                Toast.makeText(
                    context,
                    "Hãy bật 'Bật cửa sổ dạng tự do (Freeform)' & 'Ép hoạt động thay đổi kích thước'",
                    Toast.LENGTH_LONG
                ).show()
            } catch (_: Exception) {
                context.startActivity(Intent(Settings.ACTION_SETTINGS))
            }
            dismiss()
        }

        // Home Launcher Controls
        val isDefaultHome = isCurrentDefaultLauncher()
        binding.btnSetDefaultHome.text = if (isDefaultHome) {
            "✓ Jido Drive là màn hình chính"
        } else {
            "Đặt Jido Drive là màn chính"
        }

        binding.btnSetDefaultHome.setOnClickListener {
            needsRelaunch = false
            openHomeSettings()
            dismiss()
        }
        binding.btnChooseStockHome.setOnClickListener {
            needsRelaunch = false
            openHomeSettings()
            dismiss()
        }
        binding.btnAndroidSettings.setOnClickListener {
            needsRelaunch = false
            context.startActivity(Intent(Settings.ACTION_SETTINGS))
            dismiss()
        }

        // Device & OTA info
        val info = DeviceLicenseGuard.getDeviceInfo()
        val dm = context.resources.displayMetrics
        binding.tvVersionInfo.text = "Jido Drive v${BuildConfig.VERSION_NAME} · ${dimens.screenClass.name}"
        binding.tvDeviceDiag.text =
            "${info.manufacturer} ${info.model} · ${info.hardware} · Android ${info.androidVersion} (API ${info.apiLevel}) · ${dm.widthPixels}×${dm.heightPixels} (${dm.densityDpi}dpi)"

        binding.btnCheckOta.setOnClickListener {
            binding.btnCheckOta.isEnabled = false
            binding.btnCheckOta.text = "Đang kiểm tra..."
            scope.launch {
                val result = OtaUpdateManager.checkForUpdate()
                binding.btnCheckOta.isEnabled = true
                binding.btnCheckOta.text = "Kiểm tra cập nhật"

                result.onSuccess { info ->
                    prefs.lastOtaCheckTimeMs = System.currentTimeMillis()
                    val hostAlive = (context as? Activity)?.let { !it.isFinishing && !it.isDestroyed } != false
                    if (info != null && isShowing && hostAlive) {
                        needsRelaunch = false
                        dismiss()
                        UpdateDialog(context, info).show()
                    } else if (info == null) {
                        Toast.makeText(
                            context,
                            "Bạn đang dùng bản mới nhất (v${BuildConfig.VERSION_NAME})",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }.onFailure {
                    Toast.makeText(
                        context,
                        "Không kiểm tra được cập nhật. Vui lòng kiểm tra kết nối mạng.",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }

        // Only re-bound Freeform windows after Settings dialog closes
        setOnDismissListener {
            scope.cancel()
            if (needsRelaunch) {
                onCommitRelaunch()
            }
        }
    }

    private fun rebuildThemeChips() {
        binding.themeChipsContainer.removeAllViews()
        val d = context.resources.displayMetrics.density
        fun dpx(v: Int) = (v * d).toInt()
        val active = prefs.themePreset

        JidoThemePreset.entries.forEach { preset ->
            val selected = preset == active
            val tv = TextView(context).apply {
                text = preset.label
                textSize = 12f
                paint.isFakeBoldText = selected
                gravity = Gravity.CENTER
                setTextColor(if (selected) Color.WHITE else context.getColor(R.color.text_secondary))
                setPadding(dpx(12), dpx(7), dpx(12), dpx(7))
                background = GradientDrawable().apply {
                    cornerRadius = dpx(12).toFloat()
                    setColor(if (selected) preset.accentColor else context.getColor(R.color.bg_card))
                    setStroke(dpx(1), if (selected) Color.WHITE else preset.accentColor)
                }
                setOnClickListener {
                    prefs.autoDayNight = false
                    binding.swAutoDayNight.isChecked = false
                    prefs.themePreset = preset
                    rebuildThemeChips()
                    onLayoutPreviewChanged()
                }
            }
            binding.themeChipsContainer.addView(
                tv,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { marginEnd = dpx(6) }
            )
        }
    }

    private fun updateDockButtons() {
        val isLeft = prefs.dockPosition == DockPosition.LEFT
        binding.btnDockLeft.setBackgroundResource(
            if (isLeft) R.drawable.bg_btn_primary else R.drawable.bg_btn_outline
        )
        binding.btnDockRight.setBackgroundResource(
            if (!isLeft) R.drawable.bg_btn_primary else R.drawable.bg_btn_outline
        )
    }

    private fun refreshPermissionStatus() {
        val overlayOk = Settings.canDrawOverlays(context)
        binding.btnPermOverlay.text = if (overlayOk) "✓ Nút nổi: Đã bật" else "Nút nổi: Chưa bật"
        binding.btnPermOverlay.setTextColor(
            context.getColor(if (overlayOk) R.color.accent_green else R.color.accent_amber)
        )

        val accOk = JidoAccessibilityService.isRunning
        binding.btnPermAccessibility.text = if (accOk) "✓ Trợ năng: Đã bật" else "Trợ năng: Chưa bật"
        binding.btnPermAccessibility.setTextColor(
            context.getColor(if (accOk) R.color.accent_green else R.color.accent_amber)
        )

        val freeformOk = SplitWindowEngine(context).isFreeformEnabled()
        binding.btnDevOptions.text = if (freeformOk) "✓ Freeform: Đã bật" else "Freeform: Chưa bật"
        binding.btnDevOptions.setTextColor(
            context.getColor(if (freeformOk) R.color.accent_green else R.color.accent_amber)
        )
    }

    private fun isCurrentDefaultLauncher(): Boolean {
        val intent = Intent(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_HOME) }
        val resolveInfo = context.packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
        return resolveInfo?.activityInfo?.packageName == context.packageName
    }

    private fun openHomeSettings() {
        try {
            context.startActivity(Intent(Settings.ACTION_HOME_SETTINGS))
        } catch (_: Exception) {
            context.startActivity(Intent(Settings.ACTION_SETTINGS))
        }
    }
}
