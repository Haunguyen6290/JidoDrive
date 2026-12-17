package com.jido.drive.extension

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import com.jido.drive.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL

data class UpdateInfo(
    val versionName: String,
    val releaseNotes: String,
    val downloadUrl: String
)

/**
 * GitHub Releases OTA Auto-Updater modeled after MVtube's AppUpdater,
 * hardened for unstable car 4G networks (atomic .tmp downloads, byte-length checks,
 * URI host/path validation, and clean coroutine cancellation).
 */
object OtaUpdateManager {

    private const val LATEST_RELEASE_API =
        "https://api.github.com/repos/Haunguyen6290/JidoDrive/releases/latest"
    private const val CONNECT_TIMEOUT_MS = 12_000
    private const val READ_TIMEOUT_MS = 25_000
    const val AUTO_CHECK_COOLDOWN_MS = 6L * 60L * 60L * 1000L // 6 hours

    suspend fun checkForUpdate(): Result<UpdateInfo?> = withContext(Dispatchers.IO) {
        try {
            val conn = (URL(LATEST_RELEASE_API).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "JidoDrive/${BuildConfig.VERSION_NAME}")
            }

            try {
                val code = conn.responseCode
                if (code == HttpURLConnection.HTTP_NOT_FOUND) {
                    return@withContext Result.success(null)
                }
                if (code !in 200..299) {
                    return@withContext Result.failure(
                        IllegalStateException("Không kiểm tra được cập nhật (HTTP $code)")
                    )
                }

                val body = conn.inputStream.bufferedReader().use { it.readText() }
                val json = JSONObject(body)

                val tagName = json.optString("tag_name").trim()
                val remoteVersion = tagName.removePrefix("v").removePrefix("V")
                if (!isNewerVersion(remoteVersion, BuildConfig.VERSION_NAME)) {
                    return@withContext Result.success(null)
                }

                val assets = json.optJSONArray("assets") ?: return@withContext Result.success(null)
                var apkUrl: String? = null
                for (i in 0 until assets.length()) {
                    val asset = assets.optJSONObject(i) ?: continue
                    val name = asset.optString("name")
                    if (name.endsWith(".apk", ignoreCase = true)) {
                        apkUrl = asset.optString("browser_download_url")
                        break
                    }
                }

                if (apkUrl.isNullOrBlank() || !isTrustedDownloadUrl(apkUrl)) {
                    return@withContext Result.success(null)
                }

                Result.success(
                    UpdateInfo(
                        versionName = remoteVersion,
                        releaseNotes = json.optString("body").trim(),
                        downloadUrl = apkUrl
                    )
                )
            } finally {
                conn.disconnect()
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    internal fun isTrustedDownloadUrl(url: String): Boolean {
        return try {
            val uri = URI(url).normalize()
            if (uri.scheme?.lowercase() != "https" || uri.userInfo != null) return false
            val host = uri.host?.lowercase() ?: return false
            val path = uri.path ?: ""
            when (host) {
                "github.com" -> path.startsWith("/Haunguyen6290/JidoDrive/")
                "objects.githubusercontent.com",
                "release-assets.githubusercontent.com" -> true
                else -> false
            }
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Streams the APK to a temporary file and atomically renames on verified completion.
     * Calls [onProgress] with 0..100, or -1 if server omits Content-Length.
     */
    suspend fun downloadApk(
        context: Context,
        downloadUrl: String,
        onProgress: (Int) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
        val tmpFile = File(updatesDir, "JidoDrive-update.apk.tmp")
        val finalFile = File(updatesDir, "JidoDrive-update.apk")

        try {
            require(isTrustedDownloadUrl(downloadUrl)) { "Nguồn tải bản cập nhật không hợp lệ" }
            if (tmpFile.exists()) tmpFile.delete()

            var currentUrl = downloadUrl
            var redirectCount = 0
            var activeConn: HttpURLConnection? = null

            try {
                while (true) {
                    currentCoroutineContext().ensureActive()
                    require(isTrustedDownloadUrl(currentUrl)) { "Nguồn chuyển hướng tải không hợp lệ" }
                    val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                        instanceFollowRedirects = false
                        requestMethod = "GET"
                        connectTimeout = CONNECT_TIMEOUT_MS
                        readTimeout = READ_TIMEOUT_MS
                        setRequestProperty("User-Agent", "JidoDrive/${BuildConfig.VERSION_NAME}")
                    }
                    activeConn = conn
                    val code = conn.responseCode
                    if (code in 301..308 && redirectCount < 5) {
                        val next = conn.getHeaderField("Location")
                        conn.disconnect()
                        activeConn = null
                        require(!next.isNullOrBlank()) { "Liên kết tải chuyển hướng rỗng" }
                        currentUrl = next
                        redirectCount++
                    } else {
                        break
                    }
                }

                val conn = activeConn ?: error("Không thể kết nối máy chủ tải về")
                val code = conn.responseCode
                if (code !in 200..299) {
                    error("Không tải được bản cập nhật (HTTP $code)")
                }

                val totalBytes = conn.contentLengthLong
                if (totalBytes <= 0L) {
                    onProgress(-1)
                }
                var downloaded = 0L
                var lastReported = -1

                conn.inputStream.use { input ->
                    FileOutputStream(tmpFile).use { output ->
                        val buffer = ByteArray(8 * 1024)
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            downloaded += read
                            if (totalBytes > 0L) {
                                val percent = ((downloaded * 100L) / totalBytes).toInt().coerceIn(0, 100)
                                if (percent != lastReported) {
                                    lastReported = percent
                                    onProgress(percent)
                                }
                            }
                        }
                        output.flush()
                    }
                }

                if (downloaded <= 0L || (totalBytes > 0L && downloaded != totalBytes)) {
                    error("Tải xuống chưa hoàn tất (mạng 4G bị ngắt quãng). Vui lòng thử lại.")
                }
            } finally {
                activeConn?.disconnect()
            }

            if (finalFile.exists()) finalFile.delete()
            if (!tmpFile.renameTo(finalFile)) {
                tmpFile.copyTo(finalFile, overwrite = true)
                tmpFile.delete()
            }

            onProgress(100)
            Result.success(finalFile)
        } catch (ce: CancellationException) {
            if (tmpFile.exists()) tmpFile.delete()
            throw ce
        } catch (t: Throwable) {
            if (tmpFile.exists()) tmpFile.delete()
            Result.failure(t)
        }
    }

    fun installApk(context: Context, apkFile: File): Boolean {
        if (!context.packageManager.canRequestPackageInstalls()) {
            val settingsIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            try {
                context.startActivity(settingsIntent)
            } catch (_: Exception) {
                try {
                    context.startActivity(
                        Intent(Settings.ACTION_SECURITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                } catch (_: Exception) {
                    context.startActivity(
                        Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                }
            }
            return false
        }

        val apkUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )

        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(apkUri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(installIntent)
            true
        } catch (_: Exception) {
            false
        }
    }

    internal fun isNewerVersion(remote: String, current: String): Boolean {
        val rParts = remote.split(".").mapNotNull { it.takeWhile { c -> c.isDigit() }.toIntOrNull() }
        val cParts = current.split(".").mapNotNull { it.takeWhile { c -> c.isDigit() }.toIntOrNull() }
        if (rParts.isEmpty() || cParts.isEmpty()) return false
        val maxLen = maxOf(rParts.size, cParts.size)
        for (i in 0 until maxLen) {
            val r = rParts.getOrElse(i) { 0 }
            val c = cParts.getOrElse(i) { 0 }
            if (r != c) return r > c
        }
        return false
    }
}
