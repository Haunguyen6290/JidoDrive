package com.jido.drive.service

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.jido.drive.R
import com.jido.drive.ui.LauncherActivity
import kotlin.math.abs

/**
 * Lightweight floating return pill shown when user expands an app to fullscreen,
 * allowing 1-tap return to Jido Drive split-screen workspace.
 */
class FloatingChromeService : Service() {

    private var windowManager: WindowManager? = null
    private var pillView: View? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Always enter foreground immediately when started via startForegroundService()
        // to avoid ForegroundServiceDidNotStartInTimeException on Android 13–16.
        startForegroundCompat()

        if (intent?.action == ACTION_HIDE || !Settings.canDrawOverlays(this)) {
            removePill()
            stopSelf()
            return START_NOT_STICKY
        }

        if (intent?.action == ACTION_SHOW) {
            showPill()
        }
        return START_NOT_STICKY
    }

    private fun startForegroundCompat() {
        val channelId = "jidodrive_floating_pill"
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (nm.getNotificationChannel(channelId) == null) {
            val ch = NotificationChannel(
                channelId,
                "Jido Drive Nút nổi",
                NotificationManager.IMPORTANCE_LOW
            )
            nm.createNotificationChannel(ch)
        }
        val notification: Notification = NotificationCompat.Builder(this, channelId)
            .setSmallIcon(R.drawable.ic_split_layout)
            .setContentTitle("Jido Drive đang chạy")
            .setContentText("Chạm nút nổi để quay lại Jido Drive")
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .build()

        val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, fgsType)
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun showPill() {
        if (pillView != null) return
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager

        val view = LayoutInflater.from(this).inflate(R.layout.view_floating_return_pill, null)
        val layoutType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            layoutType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 16
            y = 140
        }

        var initialX = 0
        var initialY = 0
        var initialTouchX = 0f
        var initialTouchY = 0f
        var isClick = true

        view.setOnTouchListener { v, event ->
            val dm = resources.displayMetrics
            val maxX = (dm.widthPixels - v.width.coerceAtLeast(80)).coerceAtLeast(0)
            val maxY = (dm.heightPixels - v.height.coerceAtLeast(48)).coerceAtLeast(0)

            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    initialTouchX = event.rawX
                    initialTouchY = event.rawY
                    isClick = true
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - initialTouchX).toInt()
                    val dy = (event.rawY - initialTouchY).toInt()
                    if (abs(dx) > 10 || abs(dy) > 10) {
                        isClick = false
                    }
                    params.x = (initialX + dx).coerceIn(0, maxX)
                    params.y = (initialY + dy).coerceIn(0, maxY)
                    windowManager?.updateViewLayout(v, params)
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (isClick) {
                        returnToSplitScreen()
                    }
                    true
                }
                else -> false
            }
        }

        windowManager?.addView(view, params)
        pillView = view
    }

    private fun returnToSplitScreen() {
        val intent = Intent(this, LauncherActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
            putExtra(LauncherActivity.EXTRA_RESTORE_SPLIT, true)
        }
        startActivity(intent)
        removePill()
        stopSelf()
    }

    private fun removePill() {
        pillView?.let {
            try {
                windowManager?.removeView(it)
            } catch (_: Exception) {
            }
        }
        pillView = null
    }

    override fun onDestroy() {
        removePill()
        super.onDestroy()
    }

    companion object {
        private const val NOTIFICATION_ID = 4001
        const val ACTION_SHOW = "com.jido.drive.ACTION_SHOW_PILL"
        const val ACTION_HIDE = "com.jido.drive.ACTION_HIDE_PILL"

        fun show(context: Context) {
            if (!Settings.canDrawOverlays(context)) return
            val intent = Intent(context, FloatingChromeService::class.java).apply {
                action = ACTION_SHOW
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun hide(context: Context) {
            context.stopService(Intent(context, FloatingChromeService::class.java))
        }
    }
}
