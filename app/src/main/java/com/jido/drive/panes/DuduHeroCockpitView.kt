package com.jido.drive.panes

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.jido.drive.R
import com.jido.drive.data.CarColorPreset
import com.jido.drive.data.LicensePlateStyle
import com.jido.drive.model.JidoThemePreset

/**
 * DUDU OS 7-inspired Borderless Hero Cockpit Card:
 * - Shows a 3D car studio render (customizable in Car Garage: model, color preset, or custom photo)
 *   + glowing Canvas Arc Speedometer driven by real GPS speed (with ±km/h offset calibration).
 * - Tapping "Mở Bản đồ" switches smoothly to the live OpenStreetMap view right inside this card
 *   while pausing MapView tile rendering when hidden to conserve RAM on Android Boxes.
 * - Long-pressing the 3D car opens Car Garage directly.
 */
class DuduHeroCockpitView(
    context: Context,
    private val mapPaneView: MapPaneView,
    private val onOpenExternalNav: () -> Unit,
    private val onRequestLocationPermission: () -> Unit,
    private val onOpenCarGarage: () -> Unit
) : FrameLayout(context) {

    private val cockpitLayer: FrameLayout
    private val mapLayer: FrameLayout
    private val ivCarHero: ImageView
    private val perspectivePlateOverlay: PerspectivePlateOverlay
    private val customPhotoScrim: View
    private val licensePlateView: VnLicensePlateView
    private val arcGauge: ArcSpeedometerView
    private val tvGpsStatus: TextView
    private val btnToggleMap: LinearLayout
    private val btnBackToCar: TextView

    private var showingMap = false
    private var lastGpsFixed = false
    private var activeTheme: JidoThemePreset = JidoThemePreset.BLUR_DARK
    private var activeColorPreset: CarColorPreset = CarColorPreset.ORIGINAL

    init {
        clipToOutline = true

        // 1. 3D Car Cockpit Layer
        cockpitLayer = FrameLayout(context).apply {
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
        }

        ivCarHero = ImageView(context).apply {
            setImageResource(R.drawable.bg_dudu_hero_car)
            scaleType = ImageView.ScaleType.CENTER_CROP
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
            setOnLongClickListener {
                onOpenCarGarage()
                true
            }
            addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
                perspectivePlateOverlay.invalidate()
            }
        }
        cockpitLayer.addView(ivCarHero)

        // 3D Perspective Vietnamese License Plate mounted directly onto the car's front bumper!
        perspectivePlateOverlay = PerspectivePlateOverlay(context, ivCarHero).apply {
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
        }
        cockpitLayer.addView(perspectivePlateOverlay)

        // Automatic dark left-side scrim shown ONLY for user custom photos so the speedometer stays crisp
        customPhotoScrim = View(context).apply {
            background = GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(0xCC070B14.toInt(), 0x77070B14.toInt(), 0x00070B14)
            )
            visibility = View.GONE
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
        }
        cockpitLayer.addView(customPhotoScrim)

        // Left-side glowing Arc Speedometer + GPS badge
        val leftOverlay = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(18), dp(18), dp(8), dp(14))
            layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT, Gravity.START)
        }

        arcGauge = ArcSpeedometerView(context).apply {
            val size = if (resources.displayMetrics.heightPixels / resources.displayMetrics.density < 520f) dp(138) else dp(176)
            layoutParams = LinearLayout.LayoutParams(size, size)
        }
        leftOverlay.addView(arcGauge)

        tvGpsStatus = TextView(context).apply {
            text = "Đang bắt GPS..."
            textSize = 12f
            setTextColor(0xFF94A3B8.toInt())
            gravity = Gravity.CENTER
            minimumHeight = dp(48)
            setPadding(dp(10), dp(6), dp(10), dp(6))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
            )
            setOnClickListener {
                if (!mapPaneView.hasLocationPermission()) {
                    onRequestLocationPermission()
                }
            }
        }
        leftOverlay.addView(tvGpsStatus)

        // Spacer pushing "Mở Bản đồ" pill cleanly to bottom-left
        leftOverlay.addView(View(context).apply {
            layoutParams = LinearLayout.LayoutParams(1, 0, 1f)
        })

        // Clean pill button "Mở Bản đồ" (>= 48dp driving touch height, crisp vector icon)
        btnToggleMap = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(48)
            setPadding(dp(16), dp(10), dp(18), dp(10))
            background = GradientDrawable().apply {
                cornerRadius = dp(24).toFloat()
                setColor(0xD9101929.toInt())
                setStroke(dp(1), 0x55FFFFFF.toInt())
            }
            addView(ImageView(context).apply {
                setImageResource(R.drawable.ic_nav_arrow)
                layoutParams = LinearLayout.LayoutParams(dp(16), dp(16)).apply { marginEnd = dp(8) }
            })
            addView(TextView(context).apply {
                text = "Mở Bản đồ"
                textSize = 13.5f
                paint.isFakeBoldText = true
                setTextColor(Color.WHITE)
            })
            setOnClickListener { setMapVisible(true) }
            setOnLongClickListener {
                onOpenExternalNav()
                true
            }
        }
        leftOverlay.addView(btnToggleMap)
        cockpitLayer.addView(leftOverlay)

        // Authentic Vietnamese License Plate Badge at Top-Right of the 3D Hero Card
        licensePlateView = VnLicensePlateView(context).apply {
            visibility = View.GONE
            layoutParams = LayoutParams(
                LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT,
                Gravity.TOP or Gravity.END
            ).apply { topMargin = dp(16); marginEnd = dp(16) }
            setOnClickListener { onOpenCarGarage() }
        }
        cockpitLayer.addView(licensePlateView)

        // 2. Live OpenStreetMap Layer (toggled in-place!)
        mapLayer = FrameLayout(context).apply {
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
            visibility = View.GONE
        }
        (mapPaneView.parent as? android.view.ViewGroup)?.removeView(mapPaneView)
        mapLayer.addView(mapPaneView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))

        btnBackToCar = TextView(context).apply {
            text = "‹ Buồng lái 3D"
            textSize = 13f
            paint.isFakeBoldText = true
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            minimumHeight = dp(48)
            setPadding(dp(16), dp(10), dp(16), dp(10))
            background = GradientDrawable().apply {
                cornerRadius = dp(24).toFloat()
                setColor(0xE60D1524.toInt())
                setStroke(dp(1), 0x6638BDF8.toInt())
            }
            layoutParams = LayoutParams(
                LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT,
                Gravity.TOP or Gravity.END
            ).apply { topMargin = dp(12); marginEnd = dp(12) }
            setOnClickListener { setMapVisible(false) }
        }
        mapLayer.addView(btnBackToCar)

        addView(cockpitLayer)
        addView(mapLayer)
        applyTheme(activeTheme)
        refreshGpsPermissionUi()
    }

    fun setMapVisible(showMap: Boolean) {
        showingMap = showMap
        cockpitLayer.visibility = if (showMap) View.GONE else View.VISIBLE
        mapLayer.visibility = if (showMap) View.VISIBLE else View.GONE
        mapPaneView.setMapRenderActive(showMap)
    }

    fun isShowingMap(): Boolean = showingMap

    fun refreshGpsPermissionUi() {
        if (!mapPaneView.hasLocationPermission()) {
            tvGpsStatus.text = "Chạm cấp quyền GPS"
            tvGpsStatus.setTextColor(0xFFF5B731.toInt())
        } else if (!lastGpsFixed) {
            tvGpsStatus.text = "Đang bắt GPS..."
            tvGpsStatus.setTextColor(0xFF94A3B8.toInt())
        }
    }

    fun updateSpeed(displayKmh: Int, gpsFixed: Boolean) {
        lastGpsFixed = gpsFixed
        arcGauge.setSpeed(displayKmh)
        if (!mapPaneView.hasLocationPermission()) {
            tvGpsStatus.text = "Chạm cấp quyền GPS"
            tvGpsStatus.setTextColor(0xFFF5B731.toInt())
        } else {
            tvGpsStatus.text = if (gpsFixed) "GPS hoạt động" else "Đang bắt GPS..."
            tvGpsStatus.setTextColor(if (gpsFixed) resolveGaugeAccent() else 0xFF94A3B8.toInt())
        }
    }

    fun applyCarAppearance(
        customBitmap: Bitmap?,
        colorPreset: CarColorPreset,
        fallbackResId: Int = R.drawable.bg_dudu_hero_car,
        isCustomPhoto: Boolean = false,
        isRealPhoto: Boolean = false,
        flipHorizontal: Boolean = false
    ) {
        activeColorPreset = colorPreset
        if (customBitmap != null) {
            ivCarHero.setImageBitmap(customBitmap)
        } else {
            ivCarHero.setImageResource(fallbackResId)
        }
        // Keep real-world car photos natural & add smooth left scrim so speedometer stays razor-sharp
        val keepNatural = isCustomPhoto || isRealPhoto
        ivCarHero.colorFilter = if (keepNatural) null else colorPreset.toColorFilter()
        ivCarHero.scaleX = if (isCustomPhoto && flipHorizontal) -1f else 1f
        customPhotoScrim.visibility = if (keepNatural) View.VISIBLE else View.GONE

        arcGauge.setAccentColor(resolveGaugeAccent())
        if (lastGpsFixed) {
            tvGpsStatus.setTextColor(resolveGaugeAccent())
        }
        perspectivePlateOverlay.invalidate()
    }

    fun applyLicensePlate(
        plateText: String,
        style: LicensePlateStyle,
        bumperQuad: FloatArray? = null
    ) {
        val clean = plateText.trim().uppercase()
        if (clean.isBlank()) {
            licensePlateView.visibility = View.GONE
            perspectivePlateOverlay.setPlate(null, style, null)
        } else if (bumperQuad != null && bumperQuad.size == 8) {
            // Mount directly on the car's 3D front bumper using 4-corner perspective warp!
            licensePlateView.visibility = View.GONE
            perspectivePlateOverlay.setPlate(clean, style, bumperQuad)
        } else {
            // Fallback for custom user photos where bumper position is unknown
            perspectivePlateOverlay.setPlate(null, style, null)
            licensePlateView.visibility = View.VISIBLE
            licensePlateView.setPlate(clean, style)
        }
    }

    fun applyTheme(theme: JidoThemePreset) {
        activeTheme = theme
        background = GradientDrawable().apply {
            cornerRadius = dp(24).toFloat()
            setColor(0xFF070C16.toInt())
            setStroke(dp(1), theme.borderColor)
        }
        val accent = resolveGaugeAccent()
        arcGauge.setAccentColor(accent)
        if (lastGpsFixed) {
            tvGpsStatus.setTextColor(accent)
        }
        mapPaneView.applyTheme(theme)
    }

    private fun resolveGaugeAccent(): Int = activeColorPreset.accentOverride ?: activeTheme.accentColor

    private fun dp(v: Int): Int = (v * context.resources.displayMetrics.density).toInt()

    /**
     * Renders an authentic Vietnamese license plate warped in 3D perspective directly onto
     * the car's front bumper using Matrix.setPolyToPoly() mapped through ivCarHero.imageMatrix.
     */
    private class PerspectivePlateOverlay(
        context: Context,
        private val targetImageView: ImageView
    ) : View(context) {

        private var plateBitmap: Bitmap? = null
        private var plateQuad: FloatArray? = null
        private var lastKey: String = ""

        private val polyMatrix = Matrix()
        private val srcCorners = floatArrayOf(
            0f, 0f,
            PLATE_W.toFloat(), 0f,
            PLATE_W.toFloat(), PLATE_H.toFloat(),
            0f, PLATE_H.toFloat()
        )
        private val dstCorners = FloatArray(8)
        private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x88000000.toInt()
            style = Paint.Style.FILL
        }
        private val shadowPath = Path()

        fun setPlate(text: String?, style: LicensePlateStyle, quad: FloatArray?) {
            if (text.isNullOrBlank() || quad == null || quad.size != 8) {
                plateQuad = null
                plateBitmap?.recycle()
                plateBitmap = null
                lastKey = ""
                visibility = GONE
                invalidate()
                return
            }
            visibility = VISIBLE
            plateQuad = quad.copyOf()
            val key = "$text|${style.id}"
            if (key != lastKey || plateBitmap == null) {
                lastKey = key
                plateBitmap?.recycle()
                plateBitmap = renderVietnamesePlateBitmap(text, style)
            }
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val bmp = plateBitmap ?: return
            val quad = plateQuad ?: return
            val drawable = targetImageView.drawable ?: return
            val dw = drawable.intrinsicWidth.toFloat()
            val dh = drawable.intrinsicHeight.toFloat()
            if (dw <= 0f || dh <= 0f) return

            for (i in 0 until 4) {
                dstCorners[i * 2] = quad[i * 2] * dw
                dstCorners[i * 2 + 1] = quad[i * 2 + 1] * dh
            }
            targetImageView.imageMatrix.mapPoints(dstCorners)

            // Subtle realistic bumper shadow right under the license plate
            val shadowDy = 3f * resources.displayMetrics.density
            shadowPath.reset()
            shadowPath.moveTo(dstCorners[0], dstCorners[1] + shadowDy)
            shadowPath.lineTo(dstCorners[2], dstCorners[3] + shadowDy)
            shadowPath.lineTo(dstCorners[4], dstCorners[5] + shadowDy)
            shadowPath.lineTo(dstCorners[6], dstCorners[7] + shadowDy)
            shadowPath.close()
            canvas.drawPath(shadowPath, shadowPaint)

            if (polyMatrix.setPolyToPoly(srcCorners, 0, dstCorners, 0, 4)) {
                canvas.drawBitmap(bmp, polyMatrix, bitmapPaint)
            }
        }

        override fun onDetachedFromWindow() {
            super.onDetachedFromWindow()
            plateBitmap?.recycle()
            plateBitmap = null
        }

        private fun renderVietnamesePlateBitmap(text: String, plateStyle: LicensePlateStyle): Bitmap {
            val bmp = Bitmap.createBitmap(PLATE_W, PLATE_H, Bitmap.Config.ARGB_8888)
            val c = Canvas(bmp)
            val outer = RectF(2f, 2f, PLATE_W - 2f, PLATE_H - 2f)
            val inner = RectF(10f, 10f, PLATE_W - 10f, PLATE_H - 10f)

            // Metallic plate base
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = plateStyle.bgColor }
            c.drawRoundRect(outer, 14f, 14f, bgPaint)

            // Subtle top-to-bottom realistic lighting sheen so it doesn't look flat/pasted
            val sheenPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f, 0f, 0f, PLATE_H.toFloat(),
                    intArrayOf(0x22FFFFFF, 0x00000000, 0x26000000),
                    floatArrayOf(0f, 0.45f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            c.drawRoundRect(outer, 14f, 14f, sheenPaint)

            // Crisp inner Vietnam plate border
            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.style = Paint.Style.STROKE
                strokeWidth = 5f
                color = plateStyle.borderColor
            }
            c.drawRoundRect(inner, 9f, 9f, borderPaint)

            // Left & right mounting bolt dots
            val boltPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = (plateStyle.borderColor and 0x00FFFFFF) or 0x99000000.toInt()
            }
            c.drawCircle(28f, PLATE_H / 2f, 5f, boltPaint)
            c.drawCircle(PLATE_W - 28f, PLATE_H / 2f, 5f, boltPaint)

            // Auto-fit bold Vietnamese license plate characters
            val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = plateStyle.textColor
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
                letterSpacing = 0.06f
                textSize = 68f
            }
            val maxTextW = PLATE_W - 84f
            while (textPaint.measureText(text) > maxTextW && textPaint.textSize > 32f) {
                textPaint.textSize -= 2f
            }
            val fm = textPaint.fontMetrics
            val textY = (PLATE_H / 2f) - ((fm.ascent + fm.descent) / 2f)
            c.drawText(text, PLATE_W / 2f, textY, textPaint)
            return bmp
        }

        companion object {
            private const val PLATE_W = 480
            private const val PLATE_H = 116
        }
    }

    /**
     * Authentic Vietnamese long-format automotive license plate badge
     * (White private / Yellow commercial / Dark VIP) with crisp inner frame & corner rivets.
     */
    private class VnLicensePlateView(context: Context) : FrameLayout(context) {
        private val innerFrame: LinearLayout
        private val dotLeft: View
        private val dotRight: View
        private val tvPlate: TextView

        init {
            minimumHeight = dp(48)
            setPadding(dp(3), dp(3), dp(3), dp(3))
            elevation = dp(6).toFloat()

            innerFrame = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(10), dp(6), dp(10), dp(6))
                layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT)
            }

            dotLeft = makeRivet()
            dotRight = makeRivet()
            tvPlate = TextView(context).apply {
                textSize = 15.5f
                letterSpacing = 0.08f
                paint.isFakeBoldText = true
                maxLines = 1
                gravity = Gravity.CENTER
                setPadding(dp(8), 0, dp(8), 0)
            }

            innerFrame.addView(dotLeft)
            innerFrame.addView(tvPlate)
            innerFrame.addView(dotRight)
            addView(innerFrame)
        }

        private fun makeRivet(): View = View(context).apply {
            layoutParams = LinearLayout.LayoutParams(dp(4), dp(4))
        }

        fun setPlate(text: String, style: LicensePlateStyle) {
            tvPlate.text = text
            tvPlate.setTextColor(style.textColor)
            background = GradientDrawable().apply {
                cornerRadius = dp(8).toFloat()
                setColor(style.bgColor)
                setStroke(dp(1), style.borderColor)
            }
            innerFrame.background = GradientDrawable().apply {
                cornerRadius = dp(5).toFloat()
                setColor(Color.TRANSPARENT)
                setStroke(dp(2), style.borderColor)
            }
            val rivetBg = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor((style.borderColor and 0x00FFFFFF) or 0x88000000.toInt())
            }
            dotLeft.background = rivetBg
            dotRight.background = rivetBg.constantState?.newDrawable()?.mutate() ?: rivetBg
        }

        private fun dp(v: Int): Int = (v * context.resources.displayMetrics.density).toInt()
    }

    /**
     * Custom Canvas-drawn DUDU OS 7 Glowing Arc Speedometer (0..140 km/h sweep, clamped up to 240).
     * Caches RadialGradient & shadow layer on size/color change to avoid per-frame allocations.
     */
    private class ArcSpeedometerView(context: Context) : View(context) {
        private var speedKmh: Int = 0
        private var accentColor: Int = 0xFF38BDF8.toInt()
        private var cachedRadius: Float = 0f
        private var cachedStroke: Float = 0f

        private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            color = 0x3364748B
        }
        private val progressPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
        }
        private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val numPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textAlign = Paint.Align.CENTER
            isFakeBoldText = true
        }
        private val unitPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFCBD5E1.toInt()
            textAlign = Paint.Align.CENTER
        }
        private val arcBounds = RectF()

        fun setSpeed(kmh: Int) {
            val clamped = kmh.coerceIn(0, 240)
            if (clamped != speedKmh) {
                speedKmh = clamped
                invalidate()
            }
        }

        fun setAccentColor(color: Int) {
            if (accentColor != color) {
                accentColor = color
                rebuildShader()
                invalidate()
            }
        }

        override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
            super.onSizeChanged(w, h, oldw, oldh)
            if (w < 40 || h < 40) return
            cachedStroke = w * 0.055f
            cachedRadius = (minOf(w, h) / 2f) - cachedStroke * 1.4f
            val cx = w / 2f
            val cy = h / 2f
            arcBounds.set(cx - cachedRadius, cy - cachedRadius, cx + cachedRadius, cy + cachedRadius)
            trackPaint.strokeWidth = cachedStroke
            progressPaint.strokeWidth = cachedStroke
            numPaint.textSize = w * 0.30f
            unitPaint.textSize = w * 0.095f
            rebuildShader()
        }

        private fun rebuildShader() {
            if (width < 40 || height < 40 || cachedRadius <= 0f) return
            val glowColor = (accentColor and 0x00FFFFFF) or 0x26000000
            glowPaint.shader = RadialGradient(
                width / 2f, height / 2f, cachedRadius * 1.05f,
                intArrayOf(glowColor, Color.TRANSPARENT),
                floatArrayOf(0.2f, 1f),
                Shader.TileMode.CLAMP
            )
            progressPaint.color = accentColor
            progressPaint.setShadowLayer(cachedStroke * 1.2f, 0f, 0f, accentColor)
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            if (cachedRadius <= 0f) return

            val cx = width / 2f
            val cy = height / 2f

            canvas.drawCircle(cx, cy, cachedRadius * 1.05f, glowPaint)
            canvas.drawArc(arcBounds, 135f, 270f, false, trackPaint)

            val fraction = (speedKmh / 140f).coerceIn(0f, 1f)
            val sweep = (18f + fraction * 252f).coerceAtMost(270f)
            canvas.drawArc(arcBounds, 135f, sweep, false, progressPaint)

            val numY = cy + numPaint.textSize * 0.16f
            canvas.drawText(speedKmh.toString(), cx, numY, numPaint)
            canvas.drawText("km/h", cx, numY + unitPaint.textSize * 1.45f, unitPaint)
        }
    }
}
