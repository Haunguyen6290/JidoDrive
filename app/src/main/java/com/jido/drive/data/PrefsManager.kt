package com.jido.drive.data

import android.content.Context
import android.content.SharedPreferences
import com.jido.drive.model.AppCluster
import com.jido.drive.model.DockPosition
import com.jido.drive.model.JidoThemePreset
import com.jido.drive.model.PaneModule
import com.jido.drive.model.SplitLayoutMode
import com.jido.drive.model.SplitPreset
import com.jido.drive.model.UiDensityMode
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

class PrefsManager(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences("jido_drive_prefs", Context.MODE_PRIVATE)

    var leftPanePackage: String?
        get() = prefs.getString(KEY_LEFT_PKG, PaneModule.MAP.id)
        set(value) = prefs.edit().putString(KEY_LEFT_PKG, value).apply()

    var rightPanePackage: String?
        get() = prefs.getString(KEY_RIGHT_PKG, PaneModule.MEDIA_HUB.id)
        set(value) = prefs.edit().putString(KEY_RIGHT_PKG, value).apply()

    var subRightPanePackage: String?
        get() = prefs.getString(KEY_SUB_RIGHT_PKG, PaneModule.ANALOG_CLOCK.id)
        set(value) = prefs.edit().putString(KEY_SUB_RIGHT_PKG, value).apply()

    var splitLayoutMode: SplitLayoutMode
        get() = SplitLayoutMode.fromId(prefs.getString(KEY_LAYOUT_MODE, SplitLayoutMode.SPLIT_40_60.id))
        set(value) = prefs.edit().putString(KEY_LAYOUT_MODE, value.id).apply()

    var densityMode: UiDensityMode
        get() = UiDensityMode.fromId(prefs.getString(KEY_DENSITY_MODE, UiDensityMode.NORMAL.id))
        set(value) = prefs.edit().putString(KEY_DENSITY_MODE, value.id).apply()

    var themePreset: JidoThemePreset
        get() = JidoThemePreset.fromId(prefs.getString(KEY_THEME_PRESET, JidoThemePreset.BLUR_DARK.id))
        set(value) = prefs.edit().putString(KEY_THEME_PRESET, value.id).apply()

    var autoDayNight: Boolean
        get() = prefs.getBoolean(KEY_AUTO_DAY_NIGHT, false)
        set(value) = prefs.edit().putBoolean(KEY_AUTO_DAY_NIGHT, value).apply()

    var wallpaperEnabled: Boolean
        get() = prefs.getBoolean(KEY_WALLPAPER_ENABLED, false)
        set(value) = prefs.edit().putBoolean(KEY_WALLPAPER_ENABLED, value).apply()

    var externalVoicePackage: String?
        get() = prefs.getString(KEY_EXT_VOICE_PKG, null)
        set(value) = prefs.edit().putString(KEY_EXT_VOICE_PKG, value).apply()

    /** Percentage of primary pane (30..70), default 40 (40:60 like Vietmap + YouTube) */
    var splitRatioPercent: Int
        get() = prefs.getInt(KEY_SPLIT_RATIO, 40).coerceIn(30, 70)
        set(value) = prefs.edit().putInt(KEY_SPLIT_RATIO, value.coerceIn(30, 70)).apply()

    var dockPosition: DockPosition
        get() = DockPosition.from(prefs.getString(KEY_DOCK_POS, DockPosition.BOTTOM.value))
        set(value) = prefs.edit().putString(KEY_DOCK_POS, value.value).apply()

    var autoHideHeaders: Boolean
        get() = prefs.getBoolean(KEY_AUTO_HIDE_HEADERS, false)
        set(value) = prefs.edit().putBoolean(KEY_AUTO_HIDE_HEADERS, value).apply()

    var watchdogEnabled: Boolean
        get() = prefs.getBoolean(KEY_WATCHDOG, true)
        set(value) = prefs.edit().putBoolean(KEY_WATCHDOG, value).apply()

    var autoLaunchOnStart: Boolean
        get() = prefs.getBoolean(KEY_AUTO_LAUNCH, true)
        set(value) = prefs.edit().putBoolean(KEY_AUTO_LAUNCH, value).apply()

    var oemCarPackage: String?
        get() = prefs.getString(KEY_OEM_CAR_PKG, null)
        set(value) = prefs.edit().putString(KEY_OEM_CAR_PKG, value).apply()

    var lastOtaCheckTimeMs: Long
        get() = prefs.getLong(KEY_LAST_OTA_CHECK, 0L)
        set(value) = prefs.edit().putLong(KEY_LAST_OTA_CHECK, value).apply()

    /** Hiệu chỉnh tốc độ GPS (-5..+10 km/h), chỉ cộng/trừ khi xe đang chạy (>= 2 km/h) */
    var gpsSpeedOffsetKmh: Int
        get() = prefs.getInt(KEY_GPS_SPEED_OFFSET, 0).coerceIn(-5, 10)
        set(value) = prefs.edit().putInt(KEY_GPS_SPEED_OFFSET, value.coerceIn(-5, 10)).apply()

    /** ID mẫu xe trong Gara 3D ("cuv", "mini", "suv", "sedan", "pickup", "hypercar", "custom") */
    var carModelId: String
        get() = prefs.getString(KEY_CAR_MODEL_ID, CarGarageRepository.MODEL_CUV) ?: CarGarageRepository.MODEL_CUV
        set(value) = prefs.edit().putString(KEY_CAR_MODEL_ID, value).apply()

    /** Tông màu xe / ánh sáng buồng lái trong Gara 3D */
    var carColorPresetId: String
        get() = prefs.getString(KEY_CAR_COLOR_PRESET, CarColorPreset.ORIGINAL.id) ?: CarColorPreset.ORIGINAL.id
        set(value) = prefs.edit().putString(KEY_CAR_COLOR_PRESET, value).apply()

    /** Lật ngang ảnh xe tùy chỉnh nếu xe trong ảnh quay sang phải */
    var carCustomFlipH: Boolean
        get() = prefs.getBoolean(KEY_CAR_CUSTOM_FLIP_H, false)
        set(value) = prefs.edit().putBoolean(KEY_CAR_CUSTOM_FLIP_H, value).apply()

    /** Biển số xe hiển thị trên buồng lái 3D (để trống = ẩn) */
    var licensePlateText: String
        get() = prefs.getString(KEY_LICENSE_PLATE_TEXT, "") ?: ""
        set(value) = prefs.edit().putString(KEY_LICENSE_PLATE_TEXT, value.trim().uppercase().take(15)).apply()

    /** Kiểu biển số: "white" (Biển trắng), "yellow" (Biển vàng DV), "dark" (Biển đen VIP) */
    var licensePlateStyle: String
        get() = prefs.getString(KEY_LICENSE_PLATE_STYLE, "white") ?: "white"
        set(value) = prefs.edit().putString(KEY_LICENSE_PLATE_STYLE, value).apply()

    fun getPinnedApps(): List<String> {
        val raw = prefs.getString(KEY_PINNED_APPS, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { arr.optString(it).takeIf { s -> s.isNotBlank() } }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun savePinnedApps(packages: List<String>) {
        val arr = JSONArray()
        packages.distinct().take(MAX_PINNED_APPS).forEach { arr.put(it) }
        prefs.edit().putString(KEY_PINNED_APPS, arr.toString()).apply()
    }

    fun addPinnedApp(packageName: String) {
        val current = getPinnedApps().toMutableList()
        if (!current.contains(packageName)) {
            if (current.size >= MAX_PINNED_APPS) {
                current.removeAt(current.lastIndex)
            }
            current.add(packageName)
            savePinnedApps(current)
        }
    }

    fun removePinnedApp(packageName: String) {
        val current = getPinnedApps().filterNot { it == packageName }
        savePinnedApps(current)
    }

    fun getPresets(): List<SplitPreset> {
        val raw = prefs.getString(KEY_PRESETS, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val obj = arr.optJSONObject(i) ?: return@mapNotNull null
                SplitPreset(
                    id = obj.optString("id", UUID.randomUUID().toString()),
                    leftPackage = obj.optString("left", ""),
                    rightPackage = obj.optString("right", ""),
                    leftRatioPercent = obj.optInt("ratio", 50).coerceIn(30, 70),
                    isBootDefault = obj.optBoolean("boot", false)
                ).takeIf { it.leftPackage.isNotBlank() || it.rightPackage.isNotBlank() }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun savePresets(presets: List<SplitPreset>) {
        val arr = JSONArray()
        presets.forEach { p ->
            arr.put(
                JSONObject().apply {
                    put("id", p.id)
                    put("left", p.leftPackage)
                    put("right", p.rightPackage)
                    put("ratio", p.leftRatioPercent)
                    put("boot", p.isBootDefault)
                }
            )
        }
        prefs.edit().putString(KEY_PRESETS, arr.toString()).apply()
    }

    fun addPreset(leftPkg: String, rightPkg: String, ratio: Int): SplitPreset {
        val list = getPresets().toMutableList()
        val preset = SplitPreset(
            id = UUID.randomUUID().toString(),
            leftPackage = leftPkg,
            rightPackage = rightPkg,
            leftRatioPercent = ratio.coerceIn(30, 70),
            isBootDefault = list.isEmpty()
        )
        list.add(0, preset)
        savePresets(list)
        return preset
    }

    fun toggleBootPreset(presetId: String) {
        val current = getPresets()
        val targetWasBoot = current.firstOrNull { it.id == presetId }?.isBootDefault == true
        val updated = current.map {
            it.copy(isBootDefault = if (targetWasBoot) false else it.id == presetId)
        }
        savePresets(updated)
    }

    fun deletePreset(presetId: String) {
        savePresets(getPresets().filterNot { it.id == presetId })
    }

    fun getBootPreset(): SplitPreset? = getPresets().firstOrNull { it.isBootDefault }

    fun getClusters(): List<AppCluster> {
        val raw = prefs.getString(KEY_CLUSTERS, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val obj = arr.optJSONObject(i) ?: return@mapNotNull null
                val pkgsArr = obj.optJSONArray("pkgs") ?: return@mapNotNull null
                val pkgs = (0 until pkgsArr.length()).mapNotNull { j ->
                    pkgsArr.optString(j).takeIf { it.isNotBlank() }
                }
                if (pkgs.isEmpty()) null
                else AppCluster(
                    id = obj.optString("id", UUID.randomUUID().toString()),
                    name = obj.optString("name", "Cụm app"),
                    packages = pkgs.take(4)
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveClusters(clusters: List<AppCluster>) {
        val arr = JSONArray()
        clusters.take(MAX_CLUSTERS).forEach { c ->
            val pArr = JSONArray()
            c.packages.take(4).forEach { pArr.put(it) }
            arr.put(JSONObject().apply {
                put("id", c.id)
                put("name", c.name)
                put("pkgs", pArr)
            })
        }
        prefs.edit().putString(KEY_CLUSTERS, arr.toString()).apply()
    }

    fun addCluster(name: String, packages: List<String>) {
        val list = getClusters().toMutableList()
        list.add(AppCluster(UUID.randomUUID().toString(), name, packages.distinct().take(4)))
        saveClusters(list)
    }

    fun deleteCluster(id: String) {
        saveClusters(getClusters().filterNot { it.id == id })
    }

    companion object {
        const val MAX_PINNED_APPS = 4
        const val MAX_CLUSTERS = 3
        private const val KEY_LEFT_PKG = "left_pane_pkg"
        private const val KEY_RIGHT_PKG = "right_pane_pkg"
        private const val KEY_SUB_RIGHT_PKG = "sub_right_pane_pkg"
        private const val KEY_LAYOUT_MODE = "split_layout_mode"
        private const val KEY_DENSITY_MODE = "ui_density_mode"
        private const val KEY_CLUSTERS = "dock_clusters_json"
        private const val KEY_SPLIT_RATIO = "split_ratio_percent"
        private const val KEY_DOCK_POS = "dock_position"
        private const val KEY_AUTO_HIDE_HEADERS = "auto_hide_headers"
        private const val KEY_WATCHDOG = "watchdog_enabled"
        private const val KEY_AUTO_LAUNCH = "auto_launch_on_start"
        private const val KEY_PINNED_APPS = "pinned_apps_json"
        private const val KEY_PRESETS = "presets_json"
        private const val KEY_OEM_CAR_PKG = "oem_car_pkg"
        private const val KEY_LAST_OTA_CHECK = "last_ota_check_ms"
        private const val KEY_THEME_PRESET = "jido_theme_preset"
        private const val KEY_AUTO_DAY_NIGHT = "jido_auto_day_night"
        private const val KEY_WALLPAPER_ENABLED = "jido_wallpaper_enabled"
        private const val KEY_EXT_VOICE_PKG = "jido_ext_voice_pkg"
        private const val KEY_GPS_SPEED_OFFSET = "jido_gps_speed_offset"
        private const val KEY_CAR_MODEL_ID = "jido_car_model_id"
        private const val KEY_CAR_COLOR_PRESET = "jido_car_color_preset"
        private const val KEY_CAR_CUSTOM_FLIP_H = "jido_car_custom_flip_h"
        private const val KEY_LICENSE_PLATE_TEXT = "jido_license_plate_text"
        private const val KEY_LICENSE_PLATE_STYLE = "jido_license_plate_style"
    }
}
