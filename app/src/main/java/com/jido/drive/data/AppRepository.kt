package com.jido.drive.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import com.jido.drive.model.AppItem

class AppRepository(private val context: Context) {

    private var cachedApps: List<AppItem> = emptyList()

    fun getInstalledApps(forceRefresh: Boolean = false): List<AppItem> {
        if (!forceRefresh && cachedApps.isNotEmpty()) return cachedApps

        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val resolveInfos = pm.queryIntentActivities(intent, PackageManager.MATCH_ALL)
        val selfPkg = context.packageName

        val list = resolveInfos
            .asSequence()
            .map { it.activityInfo.packageName }
            .distinct()
            .filter { it != selfPkg }
            .mapNotNull { pkg ->
                try {
                    val appInfo = pm.getApplicationInfo(pkg, 0)
                    val label = pm.getApplicationLabel(appInfo)?.toString()?.trim().orEmpty()
                    val icon = pm.getApplicationIcon(appInfo)
                    AppItem(
                        packageName = pkg,
                        label = label.ifEmpty { pkg },
                        icon = icon
                    )
                } catch (_: Exception) {
                    null
                }
            }
            .sortedBy { it.label.lowercase() }
            .toList()

        cachedApps = list
        return list
    }

    fun getAppItem(packageName: String?): AppItem? {
        if (packageName.isNullOrBlank()) return null
        cachedApps.firstOrNull { it.packageName == packageName }?.let { return it }
        return try {
            val pm = context.packageManager
            val appInfo = pm.getApplicationInfo(packageName, 0)
            AppItem(
                packageName = packageName,
                label = pm.getApplicationLabel(appInfo)?.toString() ?: packageName,
                icon = pm.getApplicationIcon(appInfo)
            )
        } catch (_: Exception) {
            null
        }
    }

    fun getAppLabel(packageName: String?): String {
        return getAppItem(packageName)?.label ?: packageName.orEmpty()
    }

    fun getAppIcon(packageName: String?): Drawable? {
        return getAppItem(packageName)?.icon
    }

    /**
     * Auto-detects common OEM "Back to Car" apps found on QCM6115 CarPlay AI Boxes
     * (MAXVISS, Lifepro, Carlinkit/Tbox, Ottocast).
     */
    fun detectOemCarPackage(): String? {
        val candidates = listOf(
            "com.car.back",
            "com.tbox.car",
            "com.autokit.car",
            "cn.manstep.phonemirrorBox",
            "com.suding.speedplay",
            "com.zjinnova.zlink",
            "com.ex.car"
        )
        val installed = getInstalledApps()
        candidates.firstOrNull { candidate ->
            installed.any { it.packageName == candidate }
        }?.let { return it }

        // Fallback: look for an app literally named "Car" or "AutoKit" or "Về xe"
        return installed.firstOrNull { app ->
            val l = app.label.lowercase()
            l == "car" || l == "autokit" || l == "về xe" || l == "carplay"
        }?.packageName
    }

    /** Suggests sensible default pinned apps on first launch (Vietmap, Maps, MVtube, YouTube) */
    fun suggestDefaultPinnedApps(): List<String> {
        val preferred = listOf(
            "vn.vietmap.live",
            "com.google.android.apps.maps",
            "com.mvtube.car",
            "com.google.android.youtube",
            "com.android.chrome"
        )
        val installedPkgs = getInstalledApps().map { it.packageName }.toSet()
        return preferred.filter { it in installedPkgs }.take(PrefsManager.MAX_PINNED_APPS)
    }
}
