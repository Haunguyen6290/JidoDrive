package com.jido.drive.ui.theme

import android.content.Context
import android.content.res.Configuration
import android.util.DisplayMetrics
import kotlin.math.roundToInt

/**
 * Responsive screen classification adapted from MVtube's CarDimens system
 * for all car head unit resolutions (7" 800x480, 9-10" 1280x720, 12.3" 1920x720,
 * 2K 2000x1200, and vertical portrait screens like Ford/VinFast).
 */
enum class CarScreenClass {
    COMPACT,   // Màn 7-8 inch, màn độ phân giải thấp (800x480, 1280x480) hoặc chiều cao < 430dp
    STANDARD,  // Màn 9-10 inch phổ biến (1024x600, 1280x720)
    ULTRAWIDE  // Màn dài / 12.3 inch+ / 2K / màn siêu rộng (1920x720, 2000x1200)
}

data class CarDimens(
    val screenClass: CarScreenClass,
    val isPortrait: Boolean,
    val widthDp: Float,
    val heightDp: Float,
    val rootPaddingDp: Int,
    val dockWidthDp: Int,
    val dockPaddingVDp: Int,
    val clockTextSp: Float,
    val dateTextSp: Float,
    val statusTextSp: Float,
    val statusIconDp: Int,
    val pinnedSlotDp: Int,
    val pinnedSlotMarginDp: Int,
    val utilBtnHeightDp: Int,
    val paneHeaderHeightDp: Int,
    val paneHeaderBtnDp: Int,
    val paneTitleIconDp: Int,
    val paneTitleTextSp: Float,
    val dividerThicknessDp: Int,
    val dividerPillLengthDp: Int,
    val emptyPlusSizeDp: Int,
    val emptyHintTextSp: Float,
    val drawerSpanCount: Int,
    val drawerIconSizeDp: Int,
    val drawerLabelSp: Float,
    val dialogWidthFraction: Float,
    val dialogMaxWidthPx: Int,
    val dialogTitleSp: Float,
    val dialogBodySp: Float,
    val dialogBtnHeightDp: Int
) {
    fun dpToPx(context: Context, dp: Int): Int =
        (dp * context.resources.displayMetrics.density).roundToInt()
}

object CarResponsive {

    /**
     * Locks fontScale to 1.0f so OEM Car Box system font settings never stretch or shrink UI text;
     * sizing is controlled exclusively by CarDimens (COMPACT / STANDARD / ULTRAWIDE).
     */
    fun wrapNormalizedFontScale(base: Context): Context {
        val current = base.resources.configuration
        if (current.fontScale == 1.0f) return base
        val updated = Configuration(current).apply {
            fontScale = 1.0f
        }
        return base.createConfigurationContext(updated)
    }

    fun compute(context: Context): CarDimens {
        val dm: DisplayMetrics = context.resources.displayMetrics
        val density = dm.density.coerceAtLeast(0.75f)
        val widthDp = dm.widthPixels / density
        val heightDp = dm.heightPixels / density
        val isPortrait = dm.heightPixels > dm.widthPixels

        return when {
            widthDp < 720f || heightDp < 430f -> CarDimens(
                screenClass = CarScreenClass.COMPACT,
                isPortrait = isPortrait,
                widthDp = widthDp,
                heightDp = heightDp,
                rootPaddingDp = 4,
                dockWidthDp = 58,
                dockPaddingVDp = 6,
                clockTextSp = 12f,
                dateTextSp = 9f,
                statusTextSp = 8f,
                statusIconDp = 10,
                pinnedSlotDp = 38,
                pinnedSlotMarginDp = 3,
                utilBtnHeightDp = 30,
                paneHeaderHeightDp = 28,
                paneHeaderBtnDp = 26,
                paneTitleIconDp = 15,
                paneTitleTextSp = 12f,
                dividerThicknessDp = 12,
                dividerPillLengthDp = 52,
                emptyPlusSizeDp = 52,
                emptyHintTextSp = 12f,
                drawerSpanCount = if (isPortrait) 4 else 5,
                drawerIconSizeDp = 40,
                drawerLabelSp = 10.5f,
                dialogWidthFraction = 0.90f,
                dialogMaxWidthPx = (dm.widthPixels * 0.92f).roundToInt(),
                dialogTitleSp = 17f,
                dialogBodySp = 12f,
                dialogBtnHeightDp = 36
            )

            widthDp >= 1060f -> CarDimens(
                screenClass = CarScreenClass.ULTRAWIDE,
                isPortrait = isPortrait,
                widthDp = widthDp,
                heightDp = heightDp,
                rootPaddingDp = 8,
                dockWidthDp = 80,
                dockPaddingVDp = 10,
                clockTextSp = 16f,
                dateTextSp = 11f,
                statusTextSp = 10f,
                statusIconDp = 13,
                pinnedSlotDp = 52,
                pinnedSlotMarginDp = 5,
                utilBtnHeightDp = 40,
                paneHeaderHeightDp = 38,
                paneHeaderBtnDp = 36,
                paneTitleIconDp = 20,
                paneTitleTextSp = 14.5f,
                dividerThicknessDp = 16,
                dividerPillLengthDp = 82,
                emptyPlusSizeDp = 74,
                emptyHintTextSp = 15f,
                drawerSpanCount = if (isPortrait) 5 else 7,
                drawerIconSizeDp = 54,
                drawerLabelSp = 12f,
                dialogWidthFraction = 0.66f,
                dialogMaxWidthPx = 1180,
                dialogTitleSp = 22f,
                dialogBodySp = 15f,
                dialogBtnHeightDp = 46
            )

            else -> CarDimens(
                screenClass = CarScreenClass.STANDARD,
                isPortrait = isPortrait,
                widthDp = widthDp,
                heightDp = heightDp,
                rootPaddingDp = 6,
                dockWidthDp = 68,
                dockPaddingVDp = 8,
                clockTextSp = 14f,
                dateTextSp = 10f,
                statusTextSp = 9f,
                statusIconDp = 12,
                pinnedSlotDp = 46,
                pinnedSlotMarginDp = 4,
                utilBtnHeightDp = 36,
                paneHeaderHeightDp = 34,
                paneHeaderBtnDp = 32,
                paneTitleIconDp = 18,
                paneTitleTextSp = 13f,
                dividerThicknessDp = 14,
                dividerPillLengthDp = 68,
                emptyPlusSizeDp = 64,
                emptyHintTextSp = 14f,
                drawerSpanCount = if (isPortrait) 4 else 6,
                drawerIconSizeDp = 48,
                drawerLabelSp = 11f,
                dialogWidthFraction = 0.78f,
                dialogMaxWidthPx = 960,
                dialogTitleSp = 20f,
                dialogBodySp = 14f,
                dialogBtnHeightDp = 42
            )
        }
    }
}
