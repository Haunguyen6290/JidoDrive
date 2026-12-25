package com.jido.drive.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.net.Uri
import androidx.annotation.DrawableRes
import com.jido.drive.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

data class CarModelOption(
    val id: String,
    val name: String,
    val subtitle: String,
    val brand: String = "Mặc định",
    @DrawableRes val localResId: Int? = null,
    val remoteUrl: String? = null,
    val isCustom: Boolean = false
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
    private val matrixValues: FloatArray?
) {
    ORIGINAL(
        id = "original",
        label = "Bạc Titan",
        swatchColor = 0xFFCBD5E1.toInt(),
        accentOverride = null,
        matrixValues = null
    ),
    PEARL_WHITE(
        id = "pearl_white",
        label = "Trắng Ngọc",
        swatchColor = 0xFFF8FAFC.toInt(),
        accentOverride = 0xFF38BDF8.toInt(),
        matrixValues = floatArrayOf(
            1.18f, 0f, 0f, 0f, 8f,
            0f, 1.18f, 0f, 0f, 8f,
            0f, 0f, 1.20f, 0f, 10f,
            0f, 0f, 0f, 1f, 0f
        )
    ),
    OBSIDIAN_BLACK(
        id = "obsidian_black",
        label = "Đen Huyền",
        swatchColor = 0xFF1E293B.toInt(),
        accentOverride = 0xFF94A3B8.toInt(),
        matrixValues = floatArrayOf(
            0.55f, 0f, 0f, 0f, -6f,
            0f, 0.56f, 0f, 0f, -6f,
            0f, 0f, 0.60f, 0f, -4f,
            0f, 0f, 0f, 1f, 0f
        )
    ),
    SPORT_RED(
        id = "sport_red",
        label = "Đỏ Thể Thao",
        swatchColor = 0xFFE11D48.toInt(),
        accentOverride = 0xFFF43F5E.toInt(),
        matrixValues = floatArrayOf(
            1.28f, 0.08f, 0f, 0f, 4f,
            0f, 0.72f, 0f, 0f, -4f,
            0f, 0f, 0.76f, 0f, -2f,
            0f, 0f, 0f, 1f, 0f
        )
    ),
    OCEAN_BLUE(
        id = "ocean_blue",
        label = "Xanh Đại Dương",
        swatchColor = 0xFF0284C7.toInt(),
        accentOverride = 0xFF38BDF8.toInt(),
        matrixValues = floatArrayOf(
            0.76f, 0f, 0f, 0f, -4f,
            0f, 0.96f, 0.05f, 0f, 0f,
            0f, 0.08f, 1.26f, 0f, 6f,
            0f, 0f, 0f, 1f, 0f
        )
    ),
    NARDO_GREY(
        id = "nardo_grey",
        label = "Xám Xi Măng",
        swatchColor = 0xFF71717A.toInt(),
        accentOverride = 0xFFA1A1AA.toInt(),
        matrixValues = floatArrayOf(
            0.84f, 0.05f, 0.05f, 0f, 0f,
            0.05f, 0.84f, 0.05f, 0f, 0f,
            0.05f, 0.05f, 0.84f, 0f, 0f,
            0f, 0f, 0f, 1f, 0f
        )
    ),
    EMERALD(
        id = "emerald",
        label = "Xanh Ngọc",
        swatchColor = 0xFF059669.toInt(),
        accentOverride = 0xFF10B981.toInt(),
        matrixValues = floatArrayOf(
            0.76f, 0f, 0f, 0f, -4f,
            0f, 1.16f, 0.04f, 0f, 2f,
            0f, 0.04f, 0.96f, 0f, 0f,
            0f, 0f, 0f, 1f, 0f
        )
    ),
    CHAMPAGNE(
        id = "champagne",
        label = "Vàng Đồng",
        swatchColor = 0xFFD97706.toInt(),
        accentOverride = 0xFFF59E0B.toInt(),
        matrixValues = floatArrayOf(
            1.18f, 0.04f, 0f, 0f, 4f,
            0.02f, 1.04f, 0f, 0f, 0f,
            0f, 0f, 0.78f, 0f, -4f,
            0f, 0f, 0f, 1f, 0f
        )
    );

    fun toColorFilter(): ColorMatrixColorFilter? =
        matrixValues?.let { ColorMatrixColorFilter(ColorMatrix(it)) }

    companion object {
        fun fromId(id: String?): CarColorPreset =
            entries.firstOrNull { it.id == id } ?: ORIGINAL
    }
}

/**
 * Manages built-in 3D car studio models, user-selected custom photos from Gallery/USB,
 * and extensible Online Garage models fetched from GitHub without requiring APK updates.
 */
object CarGarageRepository {

    const val MODEL_SUV = "suv"
    const val MODEL_SEDAN = "sedan"
    const val MODEL_MPV = "mpv"
    const val MODEL_PICKUP = "pickup"
    const val MODEL_COMPACT_EV = "compact_ev"
    const val MODEL_CUSTOM = "custom"
    private const val CUSTOM_FILE_NAME = "custom_hero_car.jpg"
    private const val ONLINE_CACHE_DIR = "garage_cache"
    private const val ONLINE_CATALOG_URL =
        "https://raw.githubusercontent.com/Haunguyen6290/JidoDrive/main/garage/catalog.json"

    val builtInModels: List<CarModelOption> = listOf(
        CarModelOption(
            id = MODEL_SUV,
            name = "SUV / CUV 5 chỗ",
            subtitle = "Tucson · CX-5 · VF 7",
            localResId = R.drawable.bg_dudu_hero_car
        ),
        CarModelOption(
            id = MODEL_SEDAN,
            name = "Sedan Thể Thao",
            subtitle = "Mazda 3 · Camry · Accent",
            localResId = R.drawable.bg_car_sedan
        ),
        CarModelOption(
            id = MODEL_MPV,
            name = "MPV 7 chỗ",
            subtitle = "Xpander · Carnival · Innova",
            localResId = R.drawable.bg_car_mpv
        ),
        CarModelOption(
            id = MODEL_PICKUP,
            name = "Bán tải (Pickup)",
            subtitle = "Ford Ranger · Triton",
            localResId = R.drawable.bg_car_pickup
        ),
        CarModelOption(
            id = MODEL_COMPACT_EV,
            name = "Xe Đô Thị / EV",
            subtitle = "VF 5 · Yaris Cross · Hatchback",
            localResId = R.drawable.bg_car_compact_ev
        )
    )

    fun getCustomCarFile(context: Context): File = File(context.filesDir, CUSTOM_FILE_NAME)

    fun hasCustomCar(context: Context): Boolean = getCustomCarFile(context).let { it.exists() && it.length() > 0L }

    fun getCachedOnlineFile(context: Context, modelId: String): File {
        val safeId = modelId.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        val dir = File(context.filesDir, ONLINE_CACHE_DIR).apply { if (!exists()) mkdirs() }
        return File(dir, "$safeId.jpg")
    }

    /**
     * Loads a local or cached hero bitmap (returns null if built-in drawable resource should be used).
     */
    suspend fun loadHeroBitmap(context: Context, modelId: String): Bitmap? = withContext(Dispatchers.IO) {
        if (builtInModels.any { it.id == modelId }) return@withContext null
        val file = when (modelId) {
            MODEL_CUSTOM -> getCustomCarFile(context)
            else -> getCachedOnlineFile(context, modelId)
        }
        if (!file.exists() || file.length() == 0L) return@withContext null
        runCatching { BitmapFactory.decodeFile(file.absolutePath) }.getOrNull()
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

    /**
     * Fetches optional online car models from GitHub (`garage/catalog.json`).
     * Safe no-op returning empty list when offline or catalog is not yet published.
     */
    suspend fun fetchOnlineCatalog(): List<CarModelOption> = withContext(Dispatchers.IO) {
        runCatching {
            val conn = (URL(ONLINE_CATALOG_URL).openConnection() as HttpURLConnection).apply {
                connectTimeout = 7_000
                readTimeout = 7_000
            }
            try {
                if (conn.responseCode !in 200..299) return@runCatching emptyList()
                val text = conn.inputStream.bufferedReader().use { it.readText() }
                val arr = JSONArray(text)
                (0 until arr.length()).mapNotNull { i ->
                    val o = arr.optJSONObject(i) ?: return@mapNotNull null
                    val id = o.optString("id").takeIf { it.isNotBlank() } ?: return@mapNotNull null
                    val name = o.optString("name").takeIf { it.isNotBlank() } ?: return@mapNotNull null
                    val url = o.optString("imageUrl").takeIf { it.startsWith("https://") } ?: return@mapNotNull null
                    CarModelOption(
                        id = id,
                        name = name,
                        subtitle = o.optString("subtitle", "Gara Online"),
                        brand = o.optString("brand", "Khác"),
                        remoteUrl = url
                    )
                }
            } finally {
                conn.disconnect()
            }
        }.getOrDefault(emptyList())
    }

    suspend fun downloadOnlineModel(context: Context, item: CarModelOption): Boolean = withContext(Dispatchers.IO) {
        val url = item.remoteUrl ?: return@withContext false
        runCatching {
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 10_000
                readTimeout = 15_000
            }
            try {
                if (conn.responseCode !in 200..299) return@runCatching false
                val target = getCachedOnlineFile(context, item.id)
                conn.inputStream.use { input ->
                    FileOutputStream(target).use { output -> input.copyTo(output) }
                }
                target.length() > 0L
            } finally {
                conn.disconnect()
            }
        }.getOrDefault(false)
    }
}
