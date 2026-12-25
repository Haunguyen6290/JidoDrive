package com.jido.drive.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import androidx.annotation.DrawableRes
import com.jido.drive.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.pow

data class CarModelOption(
    val id: String,
    val name: String,
    val subtitle: String,
    @DrawableRes val localResId: Int? = null,
    @DrawableRes val maskResId: Int? = null,
    val isCustom: Boolean = false,
    /** 8 normalized floats [tlX, tlY, trX, trY, brX, brY, blX, blY] for 3D bumper license plate */
    val plateQuad: FloatArray? = null
)

enum class LicensePlateStyle(
    val id: String,
    val label: String,
    val bgColor: Int,
    val borderColor: Int,
    val textColor: Int
) {
    WHITE("white", "Biển Trắng", 0xFFF8FAFC.toInt(), 0xFF0F172A.toInt(), 0xFF0F172A.toInt()),
    YELLOW("yellow", "Biển Vàng", 0xFFFACC15.toInt(), 0xFF0F172A.toInt(), 0xFF0F172A.toInt()),
    DARK_VIP("dark", "Đen VIP", 0xE60B1220.toInt(), 0xFF94A3B8.toInt(), 0xFFF8FAFC.toInt());

    companion object {
        fun fromId(id: String?): LicensePlateStyle =
            entries.firstOrNull { it.id == id } ?: WHITE
    }
}

enum class CarColorPreset(
    val id: String,
    val label: String,
    val swatchColor: Int,
    val accentOverride: Int?,
    val paintRgb: Int? // null = original silver
) {
    ORIGINAL("original", "Bạc Titan", 0xFFCBD5E1.toInt(), null, null),
    PEARL_WHITE("pearl_white", "Trắng Ngọc", 0xFFF8FAFC.toInt(), 0xFF38BDF8.toInt(), 0xFFF8FAFC.toInt()),
    OBSIDIAN_BLACK("obsidian_black", "Đen Bóng", 0xFF1E293B.toInt(), 0xFF94A3B8.toInt(), 0xFF181C24.toInt()),
    SPORT_RED("sport_red", "Đỏ Ruby", 0xFFD72038.toInt(), 0xFFF43F5E.toInt(), 0xFFD72038.toInt()),
    OCEAN_BLUE("ocean_blue", "Xanh Đại Dương", 0xFF1876E1.toInt(), 0xFF38BDF8.toInt(), 0xFF1876E1.toInt()),
    NARDO_GREY("nardo_grey", "Xám Xi Măng", 0xFF71717A.toInt(), 0xFFA1A1AA.toInt(), 0xFF7A808A.toInt()),
    EMERALD("emerald", "Xanh Ngọc", 0xFF0D9468.toInt(), 0xFF10B981.toInt(), 0xFF0D9468.toInt()),
    CHAMPAGNE("champagne", "Vàng Đồng", 0xFFD98A2B.toInt(), 0xFFF59E0B.toInt(), 0xFFD98A2B.toInt());

    companion object {
        fun fromId(id: String?): CarColorPreset =
            entries.firstOrNull { it.id == id } ?: ORIGINAL
    }
}

/**
 * 3-Layer Car Studio Configurator Repository:
 * - 5 built-in dark-studio 3D silhouettes (CUV, Sedan, Mini/EV, MPV, Pickup) with dedicated
 *   body-only alpha masks (`mask_car_*.png`) so paint color changes ONLY the metallic bodywork
 *   while preserving pure white LED headlights, dark glass, alloy wheels, grille, and obsidian floor.
 * - Also supports user-selected custom photos from Gallery / USB.
 */
object CarGarageRepository {

    const val MODEL_CUV = "cuv"
    const val MODEL_MINI = "mini"
    const val MODEL_SUV = "suv"
    const val MODEL_SEDAN = "sedan"
    const val MODEL_PICKUP = "pickup"
    const val MODEL_HYPERCAR = "hypercar"
    const val MODEL_CUSTOM = "custom"
    private const val CUSTOM_FILE_NAME = "custom_hero_car.jpg"

    val builtInModels: List<CarModelOption> = listOf(
        CarModelOption(
            id = MODEL_CUV,
            name = "CUV",
            subtitle = "Crossover đô thị",
            localResId = R.drawable.bg_car_cuv,
            maskResId = R.drawable.mask_car_cuv,
            plateQuad = floatArrayOf(0.405f, 0.608f, 0.552f, 0.616f, 0.551f, 0.662f, 0.404f, 0.654f)
        ),
        CarModelOption(
            id = MODEL_MINI,
            name = "MINI",
            subtitle = "Hatchback đô thị",
            localResId = R.drawable.bg_car_mini,
            maskResId = R.drawable.mask_car_mini,
            plateQuad = floatArrayOf(0.436f, 0.630f, 0.576f, 0.637f, 0.575f, 0.682f, 0.435f, 0.675f)
        ),
        CarModelOption(
            id = MODEL_SUV,
            name = "SUV",
            subtitle = "SUV đa dụng",
            localResId = R.drawable.bg_car_suv,
            maskResId = R.drawable.mask_car_suv,
            plateQuad = floatArrayOf(0.398f, 0.558f, 0.556f, 0.565f, 0.555f, 0.614f, 0.397f, 0.607f)
        ),
        CarModelOption(
            id = MODEL_SEDAN,
            name = "SEDAN",
            subtitle = "Sedan sang trọng",
            localResId = R.drawable.bg_car_sedan,
            maskResId = R.drawable.mask_car_sedan,
            plateQuad = floatArrayOf(0.395f, 0.632f, 0.545f, 0.640f, 0.544f, 0.685f, 0.394f, 0.677f)
        ),
        CarModelOption(
            id = MODEL_PICKUP,
            name = "PICKUP",
            subtitle = "Bán tải đa địa hình",
            localResId = R.drawable.bg_car_pickup,
            maskResId = R.drawable.mask_car_pickup,
            plateQuad = floatArrayOf(0.398f, 0.546f, 0.556f, 0.553f, 0.555f, 0.600f, 0.397f, 0.593f)
        ),
        CarModelOption(
            id = MODEL_HYPERCAR,
            name = "HYPERCAR",
            subtitle = "Siêu xe hiệu suất cao",
            localResId = R.drawable.bg_car_hypercar,
            maskResId = R.drawable.mask_car_hypercar,
            plateQuad = floatArrayOf(0.440f, 0.706f, 0.562f, 0.712f, 0.561f, 0.752f, 0.439f, 0.746f)
        )
    )

    fun findModelMetadata(modelId: String): CarModelOption? =
        builtInModels.firstOrNull { it.id == modelId }

    fun getCustomCarFile(context: Context): File = File(context.filesDir, CUSTOM_FILE_NAME)

    fun hasCustomCar(context: Context): Boolean =
        getCustomCarFile(context).let { it.exists() && it.length() > 0L }

    /**
     * Composites a true body-only metallic car paint bitmap using the 3-layer studio technique:
     * Base studio render + Body alpha mask + Specular metallic clearcoat highlight.
     * Runs off-main-thread on Dispatchers.Default (~25ms on Android Box).
     */
    suspend fun loadPaintedCarBitmap(
        context: Context,
        modelId: String,
        colorPreset: CarColorPreset
    ): Bitmap? = withContext(Dispatchers.Default) {
        if (modelId == MODEL_CUSTOM) {
            val f = getCustomCarFile(context)
            return@withContext if (f.exists() && f.length() > 0L) {
                runCatching { BitmapFactory.decodeFile(f.absolutePath) }.getOrNull()
            } else null
        }

        val meta = findModelMetadata(modelId) ?: builtInModels.first()
        val baseRes = meta.localResId ?: return@withContext null
        val maskRes = meta.maskResId

        // Original silver metallic needs no compositing — return null to use raw drawable directly
        if (colorPreset == CarColorPreset.ORIGINAL || maskRes == null) {
            return@withContext null
        }

        runCatching {
            val opts = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 }
            val baseBmp = BitmapFactory.decodeResource(context.resources, baseRes, opts)
                ?: return@runCatching null
            val rawMask = BitmapFactory.decodeResource(context.resources, maskRes, opts)
                ?: return@runCatching baseBmp

            val w = baseBmp.width
            val h = baseBmp.height
            val maskBmp = if (rawMask.width != w || rawMask.height != h) {
                Bitmap.createScaledBitmap(rawMask, w, h, true).also { rawMask.recycle() }
            } else rawMask

            val basePixels = IntArray(w * h)
            val maskPixels = IntArray(w * h)
            baseBmp.getPixels(basePixels, 0, w, 0, 0, w, h)
            maskBmp.getPixels(maskPixels, 0, w, 0, 0, w, h)
            maskBmp.recycle()

            val targetRgb = colorPreset.paintRgb ?: 0xFFFFFFFF.toInt()
            val tr = Color.red(targetRgb)
            val tg = Color.green(targetRgb)
            val tb = Color.blue(targetRgb)

            for (i in basePixels.indices) {
                val aInt = (maskPixels[i] ushr 24) and 0xFF
                if (aInt < 3) continue
                val a = aInt / 255f
                val px = basePixels[i]
                val r = (px ushr 16) and 0xFF
                val g = (px ushr 8) and 0xFF
                val b = px and 0xFF
                val lum = (0.299f * r + 0.587f * g + 0.114f * b) / 255f

                val nr: Int
                val ng: Int
                val nb: Int
                when (colorPreset) {
                    CarColorPreset.PEARL_WHITE -> {
                        val boost = (lum * 1.32f + 0.10f).coerceIn(0f, 1f)
                        val v = (boost * 255f).toInt()
                        nr = v
                        ng = v
                        nb = (v + 4).coerceAtMost(255)
                    }
                    CarColorPreset.OBSIDIAN_BLACK -> {
                        val spec = if (lum > 0.70f) ((lum - 0.70f) / 0.30f).pow(1.4f) * 165f else 0f
                        nr = (r * 0.28f + spec).toInt().coerceIn(0, 255)
                        ng = (g * 0.30f + spec).toInt().coerceIn(0, 255)
                        nb = (b * 0.35f + spec * 1.05f).toInt().coerceIn(0, 255)
                    }
                    CarColorPreset.NARDO_GREY -> {
                        val grey = (lum * 255f * 0.78f).toInt().coerceIn(0, 255)
                        nr = grey
                        ng = (grey + 2).coerceAtMost(255)
                        nb = (grey + 6).coerceAtMost(255)
                    }
                    else -> {
                        // Upgraded Metallic Clearcoat: preserves rich paint chroma even on bright hood highlights!
                        val baseLum = (lum * 1.18f).coerceIn(0f, 1.15f)
                        val spec = if (lum > 0.74f) ((lum - 0.74f) / 0.26f).pow(1.8f) * 95f else 0f
                        nr = (tr * baseLum + spec).toInt().coerceIn(0, 255)
                        ng = (tg * baseLum + spec).toInt().coerceIn(0, 255)
                        nb = (tb * baseLum + spec).toInt().coerceIn(0, 255)
                    }
                }

                val invA = 1f - a
                val outR = (r * invA + nr * a).toInt().coerceIn(0, 255)
                val outG = (g * invA + ng * a).toInt().coerceIn(0, 255)
                val outB = (b * invA + nb * a).toInt().coerceIn(0, 255)
                basePixels[i] = (0xFF shl 24) or (outR shl 16) or (outG shl 8) or outB
            }

            val outBmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            outBmp.setPixels(basePixels, 0, w, 0, 0, w, h)
            baseBmp.recycle()
            outBmp
        }.getOrNull()
    }

    /**
     * Copies and downscales a user-chosen photo (Gallery / USB) into internal storage
     * so it persists cleanly across reboots with zero URI permission expiry or OOM risk.
     */
    suspend fun saveCustomCarFromUri(context: Context, uri: Uri): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, boundsOpts)
            }
            val maxW = 1440
            val maxH = 810
            var sampleSize = 1
            while (boundsOpts.outWidth / sampleSize > maxW * 2 ||
                boundsOpts.outHeight / sampleSize > maxH * 2
            ) {
                sampleSize *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val decoded = context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, decodeOpts)
            } ?: return@runCatching false

            val outFile = getCustomCarFile(context)
            FileOutputStream(outFile).use { fos ->
                decoded.compress(Bitmap.CompressFormat.JPEG, 90, fos)
            }
            decoded.recycle()
            true
        }.getOrDefault(false)
    }
}
