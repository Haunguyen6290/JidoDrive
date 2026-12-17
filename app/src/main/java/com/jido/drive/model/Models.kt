package com.jido.drive.model

import android.graphics.drawable.Drawable

enum class PaneSide {
    LEFT,
    RIGHT
}

enum class DockPosition(val value: String) {
    LEFT("left"),
    RIGHT("right");

    companion object {
        fun from(value: String?): DockPosition =
            entries.firstOrNull { it.value == value } ?: LEFT
    }
}

/**
 * Built-in live modules that run natively inside Jido Drive panes
 * with ZERO Freeform / Developer Options required.
 */
enum class PaneModule(val id: String, val displayName: String) {
    MAP("mod:map", "Bản đồ GPS"),
    MEDIA_HUB("mod:media", "Điều khiển Nhạc"),
    CONTROL_CENTER("mod:control", "Điều khiển nhanh"),
    WEATHER_CALENDAR("mod:weather", "Thời tiết & Âm lịch");

    companion object {
        fun fromId(id: String?): PaneModule? =
            entries.firstOrNull { it.id == id }

        fun isModule(value: String?): Boolean = fromId(value) != null
    }
}

enum class JidoThemePreset(
    val id: String,
    val label: String,
    val isLight: Boolean,
    val rootBg: Int,
    val dockBg: Int,
    val paneBg: Int,
    val headerBg: Int,
    val cardBg: Int,
    val borderColor: Int,
    val accentColor: Int,
    val textPrimary: Int,
    val textSecondary: Int
) {
    MIDNIGHT_BLUE(
        id = "midnight",
        label = "Đêm xanh",
        isLight = false,
        rootBg = 0xFF060C1A.toInt(),
        dockBg = 0xFF10192E.toInt(),
        paneBg = 0xFF0E1628.toInt(),
        headerBg = 0xFF16223B.toInt(),
        cardBg = 0xFF1D2B48.toInt(),
        borderColor = 0xFF283A5E.toInt(),
        accentColor = 0xFF0EA5E9.toInt(),
        textPrimary = 0xFFF8FAFC.toInt(),
        textSecondary = 0xFF94A3B8.toInt()
    ),
    PURE_BLACK(
        id = "amoled",
        label = "Đen tuyền",
        isLight = false,
        rootBg = 0xFF000000.toInt(),
        dockBg = 0xFF0E0E12.toInt(),
        paneBg = 0xFF0A0A0E.toInt(),
        headerBg = 0xFF16161D.toInt(),
        cardBg = 0xFF1F1F28.toInt(),
        borderColor = 0xFF2B2B38.toInt(),
        accentColor = 0xFFF5B731.toInt(),
        textPrimary = 0xFFFFFFFF.toInt(),
        textSecondary = 0xFFA1A1AA.toInt()
    ),
    AURORA(
        id = "aurora",
        label = "Cực quang",
        isLight = false,
        rootBg = 0xFF090B1C.toInt(),
        dockBg = 0xFF141836.toInt(),
        paneBg = 0xFF11142E.toInt(),
        headerBg = 0xFF1D224A.toInt(),
        cardBg = 0xFF262D5E.toInt(),
        borderColor = 0xFF394282.toInt(),
        accentColor = 0xFF8B5CF6.toInt(),
        textPrimary = 0xFFF8FAFC.toInt(),
        textSecondary = 0xFFA5B4FC.toInt()
    ),
    RUBY_SPORT(
        id = "ruby",
        label = "Ruby đỏ",
        isLight = false,
        rootBg = 0xFF11080B.toInt(),
        dockBg = 0xFF1E1015.toInt(),
        paneBg = 0xFF190C11.toInt(),
        headerBg = 0xFF29141C.toInt(),
        cardBg = 0xFF381C26.toInt(),
        borderColor = 0xFF522837.toInt(),
        accentColor = 0xFFEF4444.toInt(),
        textPrimary = 0xFFFFF1F2.toInt(),
        textSecondary = 0xFFFDA4AF.toInt()
    ),
    EMERALD(
        id = "emerald",
        label = "Ngọc lục",
        isLight = false,
        rootBg = 0xFF061310.toInt(),
        dockBg = 0xFF0D241F.toInt(),
        paneBg = 0xFF0A1D19.toInt(),
        headerBg = 0xFF12302A.toInt(),
        cardBg = 0xFF1A423A.toInt(),
        borderColor = 0xFF265C51.toInt(),
        accentColor = 0xFF10B981.toInt(),
        textPrimary = 0xFFECFDF5.toInt(),
        textSecondary = 0xFF6EE7B7.toInt()
    ),
    DAYLIGHT(
        id = "daylight",
        label = "Ban ngày",
        isLight = true,
        rootBg = 0xFFE2E8F0.toInt(),
        dockBg = 0xFFFFFFFF.toInt(),
        paneBg = 0xFFF8FAFC.toInt(),
        headerBg = 0xFFEFF6FF.toInt(),
        cardBg = 0xFFFFFFFF.toInt(),
        borderColor = 0xFFCBD5E1.toInt(),
        accentColor = 0xFF2563EB.toInt(),
        textPrimary = 0xFF0F172A.toInt(),
        textSecondary = 0xFF475569.toInt()
    );

    companion object {
        fun fromId(id: String?): JidoThemePreset =
            entries.firstOrNull { it.id == id } ?: MIDNIGHT_BLUE
    }
}

data class AppItem(
    val packageName: String,
    val label: String,
    val icon: Drawable? = null
)

data class SplitPreset(
    val id: String,
    val leftPackage: String,
    val rightPackage: String,
    val leftRatioPercent: Int,
    val isBootDefault: Boolean = false
) {
    val rightRatioPercent: Int get() = 100 - leftRatioPercent
}
