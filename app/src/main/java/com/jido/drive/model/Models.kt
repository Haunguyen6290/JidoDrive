package com.jido.drive.model

import android.graphics.drawable.Drawable

enum class PaneSide {
    LEFT,
    RIGHT,
    SUB_RIGHT
}

enum class SplitLayoutMode(val id: String, val label: String, val icon: String, val defaultRatio: Int) {
    SPLIT_1_2("1_2", "1/3 + 2/3", "▯▮", 33),
    SPLIT_40_60("40_60", "40 / 60", "▯▮", 40),
    SPLIT_50_50("50_50", "50 / 50", "▮▮", 50),
    SPLIT_2_1("2_1", "2/3 + 1/3", "▮▯", 67),
    THREE_ZONE("3_zone", "3 vùng", "▮◫", 55),
    STACK_TOP_BOTTOM("top_bottom", "Trên / Dưới", "▬\n▬", 50),
    SINGLE_FOCUS("single", "Toàn cảnh", "█", 100);

    companion object {
        fun fromId(id: String?): SplitLayoutMode =
            entries.firstOrNull { it.id == id } ?: SPLIT_40_60
    }
}

enum class UiDensityMode(
    val id: String,
    val label: String,
    val cornerRadiusDp: Int,
    val rootPaddingDp: Int,
    val dockHeightDp: Int,
    val hideHeaders: Boolean,
    val compactMiniMusic: Boolean
) {
    NORMAL("normal", "Thông thường", 20, 10, 76, false, false),
    COMPACT("compact", "Compact", 14, 6, 64, false, false),
    MINIMAL("minimal", "Rút gọn", 14, 6, 64, true, true),
    FLAT("flat", "Kiểu phẳng", 2, 6, 72, false, false);

    companion object {
        fun fromId(id: String?): UiDensityMode =
            entries.firstOrNull { it.id == id } ?: NORMAL
    }
}

data class AppCluster(
    val id: String,
    val name: String,
    val packages: List<String>
)

enum class DockPosition(val value: String, val label: String) {
    BOTTOM("bottom", "Dưới"),
    TOP("top", "Trên"),
    LEFT("left", "Trái"),
    RIGHT("right", "Phải");

    val isHorizontal: Boolean get() = this == BOTTOM || this == TOP

    companion object {
        fun from(value: String?): DockPosition =
            entries.firstOrNull { it.value == value } ?: BOTTOM
    }
}

/**
 * Built-in live modules that run natively inside Jido Drive panes
 * with ZERO Freeform / Developer Options required.
 */
enum class PaneModule(val id: String, val displayName: String) {
    MAP("mod:map", "Bản đồ GPS"),
    MEDIA_HUB("mod:media", "Điều khiển Nhạc"),
    ANALOG_CLOCK("mod:clock", "Đồng hồ kim"),
    CONTROL_CENTER("mod:control", "Điều khiển nhanh"),
    WEATHER_CALENDAR("mod:weather", "Thời tiết & Âm lịch");

    companion object {
        fun fromId(id: String?): PaneModule? =
            entries.firstOrNull { it.id == id }

        fun isModule(value: String?): Boolean = fromId(value) != null
    }
}

/**
 * 19 CarPlay / LuxCar-inspired glassmorphism themes (8 Light + 11 Dark).
 * Translucent dockBg / paneBg let the ambient wallpaper glow softly through frosted glass.
 */
enum class JidoThemePreset(
    val id: String,
    val label: String,
    val isLight: Boolean,
    val swatchBg: Int,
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
    // ===== 8 PHONG CÁCH SÁNG (LIGHT GLASS) =====
    BLUR_WHITE(
        id = "blur_white",
        label = "Blur trắng",
        isLight = true,
        swatchBg = 0xFFE9EDF3.toInt(),
        rootBg = 0xFFDCE3EE.toInt(),
        dockBg = 0xE6F4F7FB.toInt(),
        paneBg = 0xDCF7F9FC.toInt(),
        headerBg = 0xEBF0F4FA.toInt(),
        cardBg = 0xF2FFFFFF.toInt(),
        borderColor = 0x55FFFFFF.toInt(),
        accentColor = 0xFF0071E3.toInt(),
        textPrimary = 0xFF0F172A.toInt(),
        textSecondary = 0xFF475569.toInt()
    ),
    SKY(
        id = "sky",
        label = "Bầu trời",
        isLight = true,
        swatchBg = 0xFFDCE8F7.toInt(),
        rootBg = 0xFFCEE0F5.toInt(),
        dockBg = 0xE6EAF3FD.toInt(),
        paneBg = 0xDCEFF6FE.toInt(),
        headerBg = 0xEBE1EEFC.toInt(),
        cardBg = 0xF2FFFFFF.toInt(),
        borderColor = 0x660071E3.toInt(),
        accentColor = 0xFF0071E3.toInt(),
        textPrimary = 0xFF0C2340.toInt(),
        textSecondary = 0xFF3E5C7E.toInt()
    ),
    MINT(
        id = "mint",
        label = "Bạc hà",
        isLight = true,
        swatchBg = 0xFFDAEFE5.toInt(),
        rootBg = 0xFFCBE7DA.toInt(),
        dockBg = 0xE6E9F7F0.toInt(),
        paneBg = 0xDCF0FAF5.toInt(),
        headerBg = 0xEBE0F3E9.toInt(),
        cardBg = 0xF2FFFFFF.toInt(),
        borderColor = 0x551E8E4E.toInt(),
        accentColor = 0xFF1E8E4E.toInt(),
        textPrimary = 0xFF0E2F1E.toInt(),
        textSecondary = 0xFF3A6B52.toInt()
    ),
    LAVENDER(
        id = "lavender",
        label = "Oải hương",
        isLight = true,
        swatchBg = 0xFFE5DEF5.toInt(),
        rootBg = 0xFFD9CEF0.toInt(),
        dockBg = 0xE6F1ECFA.toInt(),
        paneBg = 0xDCF5F1FC.toInt(),
        headerBg = 0xEBEAE3F8.toInt(),
        cardBg = 0xF2FFFFFF.toInt(),
        borderColor = 0x557B4FD6.toInt(),
        accentColor = 0xFF7B4FD6.toInt(),
        textPrimary = 0xFF231642.toInt(),
        textSecondary = 0xFF5A4982.toInt()
    ),
    DAWN(
        id = "dawn",
        label = "Bình minh",
        isLight = true,
        swatchBg = 0xFFF8E1DA.toInt(),
        rootBg = 0xFFF2D2C8.toInt(),
        dockBg = 0xE6FDF0EC.toInt(),
        paneBg = 0xDCFEF5F2.toInt(),
        headerBg = 0xEBFAE6DF.toInt(),
        cardBg = 0xF2FFFFFF.toInt(),
        borderColor = 0x55D9590A.toInt(),
        accentColor = 0xFFD9590A.toInt(),
        textPrimary = 0xFF3A180B.toInt(),
        textSecondary = 0xFF7D4B38.toInt()
    ),
    PEARL(
        id = "pearl",
        label = "Ngọc trai",
        isLight = true,
        swatchBg = 0xFFEFE8DA.toInt(),
        rootBg = 0xFFE6DCC8.toInt(),
        dockBg = 0xE6F8F4EC.toInt(),
        paneBg = 0xDCFAF7F1.toInt(),
        headerBg = 0xEBF2EBDD.toInt(),
        cardBg = 0xF2FFFFFF.toInt(),
        borderColor = 0x55A67C1A.toInt(),
        accentColor = 0xFFA67C1A.toInt(),
        textPrimary = 0xFF2E240E.toInt(),
        textSecondary = 0xFF6E5C39.toInt()
    ),
    BLUSH(
        id = "blush",
        label = "Hồng phấn",
        isLight = true,
        swatchBg = 0xFFF6DFE5.toInt(),
        rootBg = 0xFFEED0D8.toInt(),
        dockBg = 0xE6FCEFF2.toInt(),
        paneBg = 0xDCFDF4F6.toInt(),
        headerBg = 0xEBF8E4EA.toInt(),
        cardBg = 0xF2FFFFFF.toInt(),
        borderColor = 0x55D12B53.toInt(),
        accentColor = 0xFFD12B53.toInt(),
        textPrimary = 0xFF3B0E1A.toInt(),
        textSecondary = 0xFF7A3E4E.toInt()
    ),
    SILVER(
        id = "silver",
        label = "Bạc",
        isLight = true,
        swatchBg = 0xFFE4E6EC.toInt(),
        rootBg = 0xFFD6DAE3.toInt(),
        dockBg = 0xE6F1F3F7.toInt(),
        paneBg = 0xDCF5F6FA.toInt(),
        headerBg = 0xEBE8EBF2.toInt(),
        cardBg = 0xF2FFFFFF.toInt(),
        borderColor = 0x554A5A80.toInt(),
        accentColor = 0xFF4A5A80.toInt(),
        textPrimary = 0xFF1A202C.toInt(),
        textSecondary = 0xFF525D73.toInt()
    ),

    // ===== 11 PHONG CÁCH TỐI (DARK GLASS / HD CRISP) =====
    BLUR_DARK(
        id = "blur_dark",
        label = "Blur đen",
        isLight = false,
        swatchBg = 0xFF141822.toInt(),
        rootBg = 0xFF070A12.toInt(),
        dockBg = 0xEE111724.toInt(),
        paneBg = 0xEB0E1420.toInt(),
        headerBg = 0xF2172033.toInt(),
        cardBg = 0xF01C263B.toInt(),
        borderColor = 0x48FFFFFF.toInt(),
        accentColor = 0xFF38BDF8.toInt(),
        textPrimary = 0xFFFFFFFF.toInt(),
        textSecondary = 0xFFCBD5E1.toInt()
    ),
    MIDNIGHT_BLUE(
        id = "midnight",
        label = "Đêm xanh",
        isLight = false,
        swatchBg = 0xFF0B1630.toInt(),
        rootBg = 0xFF050B1A.toInt(),
        dockBg = 0xDB0E1B3A.toInt(),
        paneBg = 0xCC0A152E.toInt(),
        headerBg = 0xE013244B.toInt(),
        cardBg = 0xD91A2E5C.toInt(),
        borderColor = 0x4438BDF8.toInt(),
        accentColor = 0xFF0A84FF.toInt(),
        textPrimary = 0xFFF8FAFC.toInt(),
        textSecondary = 0xFF94A8C8.toInt()
    ),
    AURORA(
        id = "aurora",
        label = "Cực quang",
        isLight = false,
        swatchBg = 0xFF12324A.toInt(),
        rootBg = 0xFF071B2A.toInt(),
        dockBg = 0xDB103047.toInt(),
        paneBg = 0xCC0C2639.toInt(),
        headerBg = 0xE0163E5B.toInt(),
        cardBg = 0xD91D4D70.toInt(),
        borderColor = 0x4464D2FF.toInt(),
        accentColor = 0xFF64D2FF.toInt(),
        textPrimary = 0xFFF0F9FF.toInt(),
        textSecondary = 0xFF93C5DF.toInt()
    ),
    SUNSET(
        id = "sunset",
        label = "Hoàng hôn",
        isLight = false,
        swatchBg = 0xFF3B1424.toInt(),
        rootBg = 0xFF1C0912.toInt(),
        dockBg = 0xDB381322.toInt(),
        paneBg = 0xCC2C0F1B.toInt(),
        headerBg = 0xE048192C.toInt(),
        cardBg = 0xD9592037.toInt(),
        borderColor = 0x44FF9F0A.toInt(),
        accentColor = 0xFFFF9F0A.toInt(),
        textPrimary = 0xFFFFF7ED.toInt(),
        textSecondary = 0xFFFDBA74.toInt()
    ),
    OCEAN(
        id = "ocean",
        label = "Đại dương",
        isLight = false,
        swatchBg = 0xFF05324A.toInt(),
        rootBg = 0xFF021926.toInt(),
        dockBg = 0xDB062E44.toInt(),
        paneBg = 0xCC042436.toInt(),
        headerBg = 0xE0093C59.toInt(),
        cardBg = 0xD90D4D70.toInt(),
        borderColor = 0x4440C8E0.toInt(),
        accentColor = 0xFF40C8E0.toInt(),
        textPrimary = 0xFFECFEFF.toInt(),
        textSecondary = 0xFF7DD3E8.toInt()
    ),
    PURE_BLACK(
        id = "amoled",
        label = "Đen tuyền",
        isLight = false,
        swatchBg = 0xFF000000.toInt(),
        rootBg = 0xFF000000.toInt(),
        dockBg = 0xE60B0B0E.toInt(),
        paneBg = 0xD9070709.toInt(),
        headerBg = 0xE6131318.toInt(),
        cardBg = 0xE61C1C22.toInt(),
        borderColor = 0x33FFFFFF.toInt(),
        accentColor = 0xFFF5F5F7.toInt(),
        textPrimary = 0xFFFFFFFF.toInt(),
        textSecondary = 0xFFA1A1AA.toInt()
    ),
    EMERALD(
        id = "emerald",
        label = "Ngọc lục",
        isLight = false,
        swatchBg = 0xFF0D2A1A.toInt(),
        rootBg = 0xFF06160D.toInt(),
        dockBg = 0xDB0E2E1D.toInt(),
        paneBg = 0xCC0A2416.toInt(),
        headerBg = 0xE0143D27.toInt(),
        cardBg = 0xD91B4F33.toInt(),
        borderColor = 0x4434C759.toInt(),
        accentColor = 0xFF34C759.toInt(),
        textPrimary = 0xFFECFDF5.toInt(),
        textSecondary = 0xFF6EE7B7.toInt()
    ),
    ROYAL(
        id = "royal",
        label = "Hoàng gia",
        isLight = false,
        swatchBg = 0xFF1A1438.toInt(),
        rootBg = 0xFF0E0A21.toInt(),
        dockBg = 0xDB1E1740.toInt(),
        paneBg = 0xCC161130.toInt(),
        headerBg = 0xE0281F54.toInt(),
        cardBg = 0xD934296B.toInt(),
        borderColor = 0x44BF5AF2.toInt(),
        accentColor = 0xFFBF5AF2.toInt(),
        textPrimary = 0xFFFAF5FF.toInt(),
        textSecondary = 0xFFC4B5FD.toInt()
    ),
    CHAMPAGNE(
        id = "champagne",
        label = "Champagne",
        isLight = false,
        swatchBg = 0xFF2A2318.toInt(),
        rootBg = 0xFF16120B.toInt(),
        dockBg = 0xDB2E261A.toInt(),
        paneBg = 0xCC241E14.toInt(),
        headerBg = 0xE03B3122.toInt(),
        cardBg = 0xD94A3E2B.toInt(),
        borderColor = 0x44E8C547.toInt(),
        accentColor = 0xFFE8C547.toInt(),
        textPrimary = 0xFFFFFBEB.toInt(),
        textSecondary = 0xFFFDE68A.toInt()
    ),
    RUBY_SPORT(
        id = "ruby",
        label = "Ruby đỏ",
        isLight = false,
        swatchBg = 0xFF2A0A0E.toInt(),
        rootBg = 0xFF150407.toInt(),
        dockBg = 0xDB300B11.toInt(),
        paneBg = 0xCC24080D.toInt(),
        headerBg = 0xE03E1018.toInt(),
        cardBg = 0xD94F1620.toInt(),
        borderColor = 0x44FF375F.toInt(),
        accentColor = 0xFFFF375F.toInt(),
        textPrimary = 0xFFFFF1F2.toInt(),
        textSecondary = 0xFFFDA4AF.toInt()
    ),
    STARLIGHT(
        id = "starlight",
        label = "Ánh sao",
        isLight = false,
        swatchBg = 0xFF1A1C2E.toInt(),
        rootBg = 0xFF0D0F1C.toInt(),
        dockBg = 0xDB1D2036.toInt(),
        paneBg = 0xCC16182A.toInt(),
        headerBg = 0xE0262A45.toInt(),
        cardBg = 0xD9313659.toInt(),
        borderColor = 0x44B8C7FF.toInt(),
        accentColor = 0xFFB8C7FF.toInt(),
        textPrimary = 0xFFF8FAFC.toInt(),
        textSecondary = 0xFFB8C7FF.toInt()
    );

    /** High-opacity frosted surface (96%) for modal dialogs so background panes never bleed through. */
    val dialogBg: Int get() = (dockBg and 0x00FFFFFF) or 0xF5000000.toInt()

    companion object {
        val lightThemes: List<JidoThemePreset> get() = entries.filter { it.isLight }
        val darkThemes: List<JidoThemePreset> get() = entries.filter { !it.isLight }

        fun fromId(id: String?): JidoThemePreset = when (id) {
            "daylight" -> BLUR_WHITE
            else -> entries.firstOrNull { it.id == id } ?: BLUR_DARK
        }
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
