package com.jido.drive.panes

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.view.Gravity
import android.view.MotionEvent
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.jido.drive.model.JidoThemePreset
import org.osmdroid.tileprovider.tilesource.OnlineTileSourceBase
import org.osmdroid.util.GeoPoint
import org.osmdroid.util.MapTileIndex
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Built-in live GPS Navigation Map + Speedometer pane (zero Freeform / zero API key needed).
 * Uses CartoDB DarkMatter / Voyager tiles matched to Jido Drive's active theme.
 */
class MapPaneView(
    context: Context,
    private val onRequestLocationPermission: () -> Unit,
    private val onOpenExternalNav: () -> Unit,
    private val onFirstLocationFix: (() -> Unit)? = null,
    private val getSpeedOffsetKmh: () -> Int = { 0 }
) : FrameLayout(context) {

    private val mapView: MapView
    private val tvSpeedNum: TextView
    private val tvCoordStatus: TextView
    private val speedBadge: LinearLayout
    private val btnRecenter: TextView
    private val btnExtNav: TextView

    private var locationManager: LocationManager? = null
    private var myMarker: Marker? = null
    private var followGps = true
    private var hasNotifiedFirstFix = false
    private var appliedTheme: JidoThemePreset? = null
    var lastLat: Double = 21.028511 // Default: Hanoi
        private set
    var lastLon: Double = 105.804817
        private set
    private var lastRawSpeedKmh: Int = 0

    private val darkTileSource = object : OnlineTileSourceBase(
        "CartoDarkMatter", 0, 19, 256, ".png",
        arrayOf(
            "https://a.basemaps.cartocdn.com/dark_all/",
            "https://b.basemaps.cartocdn.com/dark_all/",
            "https://c.basemaps.cartocdn.com/dark_all/"
        )
    ) {
        override fun getTileURLString(pMapTileIndex: Long): String {
            return "$baseUrl${MapTileIndex.getZoom(pMapTileIndex)}/${MapTileIndex.getX(pMapTileIndex)}/${MapTileIndex.getY(pMapTileIndex)}$mImageFilenameEnding"
        }
    }

    private val lightTileSource = object : OnlineTileSourceBase(
        "CartoVoyager", 0, 19, 256, ".png",
        arrayOf(
            "https://a.basemaps.cartocdn.com/rastertiles/voyager/",
            "https://b.basemaps.cartocdn.com/rastertiles/voyager/",
            "https://c.basemaps.cartocdn.com/rastertiles/voyager/"
        )
    ) {
        override fun getTileURLString(pMapTileIndex: Long): String {
            return "$baseUrl${MapTileIndex.getZoom(pMapTileIndex)}/${MapTileIndex.getX(pMapTileIndex)}/${MapTileIndex.getY(pMapTileIndex)}$mImageFilenameEnding"
        }
    }

    private val locationListener = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            updateLocation(location)
        }
        @Deprecated("Deprecated in Java")
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
        override fun onProviderEnabled(provider: String) {}
        override fun onProviderDisabled(provider: String) {}
    }

    init {
        mapView = MapView(context).apply {
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
            setMultiTouchControls(true)
            setTileSource(darkTileSource)
            controller.setZoom(16.0)
            controller.setCenter(GeoPoint(lastLat, lastLon))
            // Release GPS auto-follow whenever the driver pans manually
            setOnTouchListener { _, ev ->
                if (ev.actionMasked == MotionEvent.ACTION_MOVE) {
                    followGps = false
                }
                false
            }
        }
        addView(mapView)

        // Vietmap-style circular GPS speedometer at top-left
        speedBadge = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(0xE00A1428.toInt())
                setStroke(dp(3), 0xFF0EA5E9.toInt())
            }
            layoutParams = LayoutParams(dp(64), dp(64)).apply {
                gravity = Gravity.TOP or Gravity.START
                setMargins(dp(12), dp(12), 0, 0)
            }
        }
        tvSpeedNum = TextView(context).apply {
            text = "0"
            setTextColor(Color.WHITE)
            textSize = 20f
            paint.isFakeBoldText = true
            gravity = Gravity.CENTER
        }
        val tvUnit = TextView(context).apply {
            text = "km/h"
            setTextColor(0xFF94A3B8.toInt())
            textSize = 9f
            gravity = Gravity.CENTER
        }
        speedBadge.addView(tvSpeedNum)
        speedBadge.addView(tvUnit)
        addView(speedBadge)

        // Right-side map quick action stack (Recenter + Open Vietmap/Maps)
        val rightControls = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.END
            layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                gravity = Gravity.BOTTOM or Gravity.END
                setMargins(0, 0, dp(10), dp(12))
            }
        }

        btnRecenter = makeMapPill("◎ Định vị").apply {
            setOnClickListener {
                followGps = true
                if (!hasLocationPermission()) {
                    onRequestLocationPermission()
                } else {
                    mapView.controller.animateTo(GeoPoint(lastLat, lastLon))
                    mapView.controller.setZoom(16.5)
                }
            }
        }

        btnExtNav = makeMapPill("🗺 Vietmap / Maps").apply {
            setOnClickListener { onOpenExternalNav() }
        }

        rightControls.addView(btnRecenter)
        rightControls.addView(btnExtNav, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(6) })
        addView(rightControls)

        // Bottom-left GPS status pill
        tvCoordStatus = TextView(context).apply {
            text = "GPS sẵn sàng · Chạm để định vị"
            setTextColor(0xFFE2E8F0.toInt())
            textSize = 11f
            setPadding(dp(12), dp(6), dp(12), dp(6))
            background = GradientDrawable().apply {
                cornerRadius = dp(12).toFloat()
                setColor(0xDD0A1428.toInt())
                setStroke(dp(1), 0xFF33415C.toInt())
            }
            layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                gravity = Gravity.BOTTOM or Gravity.START
                setMargins(dp(10), 0, 0, dp(12))
            }
            setOnClickListener {
                if (!hasLocationPermission()) onRequestLocationPermission()
            }
        }
        addView(tvCoordStatus)

        startLocationUpdates()
    }

    private fun makeMapPill(label: String): TextView = TextView(context).apply {
        text = label
        setTextColor(Color.WHITE)
        textSize = 11f
        paint.isFakeBoldText = true
        setPadding(dp(10), dp(7), dp(10), dp(7))
        background = GradientDrawable().apply {
            cornerRadius = dp(12).toFloat()
            setColor(0xE016223B.toInt())
            setStroke(dp(1), 0xFF0EA5E9.toInt())
        }
    }

    fun applyTheme(theme: JidoThemePreset) {
        if (appliedTheme == theme) return
        appliedTheme = theme
        mapView.setTileSource(if (theme.isLight) lightTileSource else darkTileSource)
        (speedBadge.background as? GradientDrawable)?.setStroke(dp(3), theme.accentColor)
        mapView.invalidate()
    }

    fun hasLocationPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission")
    fun startLocationUpdates() {
        if (!hasLocationPermission()) {
            tvCoordStatus.text = "Chạm để cấp quyền GPS cho Bản đồ"
            return
        }
        try {
            val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
            locationManager = lm
            val lastKnown = lm.getLastKnownLocation(LocationManager.GPS_PROVIDER)
                ?: lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
            if (lastKnown != null) {
                updateLocation(lastKnown)
            }
            if (lm.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1500L, 2f, locationListener)
            }
            if (lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
                lm.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, 4000L, 10f, locationListener)
            }
        } catch (_: Exception) {
        }
    }

    fun refreshSpeedDisplay() {
        val displayKmh = if (lastRawSpeedKmh < 2) {
            0
        } else {
            (lastRawSpeedKmh + getSpeedOffsetKmh()).coerceAtLeast(0)
        }
        tvSpeedNum.text = displayKmh.toString()
    }

    private fun updateLocation(loc: Location) {
        lastLat = loc.latitude
        lastLon = loc.longitude
        lastRawSpeedKmh = (loc.speed * 3.6f).roundToInt().coerceAtLeast(0)
        refreshSpeedDisplay()
        tvCoordStatus.text = String.format(Locale.US, "GPS %.4f, %.4f", lastLat, lastLon)

        if (!hasNotifiedFirstFix) {
            hasNotifiedFirstFix = true
            onFirstLocationFix?.invoke()
        }

        val pt = GeoPoint(lastLat, lastLon)
        if (myMarker == null) {
            myMarker = Marker(mapView).apply {
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                title = "Vị trí xe"
            }
            mapView.overlays.add(myMarker)
        }
        myMarker?.position = pt
        if (followGps) {
            mapView.controller.animateTo(pt)
        }
        if (loc.hasBearing() && lastRawSpeedKmh > 5) {
            mapView.mapOrientation = -loc.bearing
        }
        mapView.invalidate()
    }

    fun onResumeView() {
        mapView.onResume()
        startLocationUpdates()
    }

    fun onPauseView() {
        mapView.onPause()
        try {
            locationManager?.removeUpdates(locationListener)
        } catch (_: Exception) {
        }
    }

    fun onDestroyView() {
        onPauseView()
        mapView.onDetach()
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()
}
