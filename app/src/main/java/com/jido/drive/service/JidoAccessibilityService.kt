package com.jido.drive.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityWindowInfo
import com.jido.drive.data.PrefsManager
import com.jido.drive.model.PaneSide

class JidoAccessibilityService : AccessibilityService() {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val lastRecoveryTime = mutableMapOf<String, Long>()
    private val recoveryCount = mutableMapOf<String, Int>()

    private val watchdogCheckRunnable = Runnable { runWatchdogCheck() }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        Log.d(TAG, "JidoAccessibilityService connected")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        when (event.eventType) {
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> {
                val pkg = event.packageName?.toString() ?: return
                lastActivePackage = pkg
                // Reset consecutive retry counter once an expected app is alive again
                if (pkg == expectedLeftPackage || pkg == expectedRightPackage) {
                    recoveryCount[pkg] = 0
                }
                scheduleWatchdogCheck()
            }
            AccessibilityEvent.TYPE_WINDOWS_CHANGED -> {
                scheduleWatchdogCheck()
            }
        }
    }

    override fun onInterrupt() {
        Log.d(TAG, "JidoAccessibilityService interrupted")
    }

    override fun onDestroy() {
        mainHandler.removeCallbacksAndMessages(null)
        if (instance === this) {
            instance = null
        }
        super.onDestroy()
    }

    /**
     * Sends BACK to a specific pane safely:
     * 1. Checks interactive windows first — if the target pane's window is already focused,
     *    dispatches GLOBAL_ACTION_BACK directly without any synthetic tap.
     * 2. Otherwise focuses the window via a safe bottom-edge corner tap (avoiding top search bars).
     */
    fun performBackInPane(paneBounds: Rect?) {
        if (paneBounds == null || paneBounds.isEmpty) {
            performGlobalAction(GLOBAL_ACTION_BACK)
            return
        }

        val targetWindow = findWindowForBounds(paneBounds)
        if (targetWindow?.isFocused == true) {
            performGlobalAction(GLOBAL_ACTION_BACK)
            return
        }

        // Safe neutral corner near bottom-left edge of the pane (avoids top search/toolbars)
        val tapX = (paneBounds.left + 8f).coerceIn(4f, (paneBounds.right - 4f).coerceAtLeast(4f))
        val tapY = (paneBounds.bottom - 8f).coerceIn(4f, (paneBounds.bottom - 4f).coerceAtLeast(4f))
        val path = Path().apply { moveTo(tapX, tapY) }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, 20))
            .build()

        val dispatched = dispatchGesture(
            gesture,
            object : GestureResultCallback() {
                override fun onCompleted(gestureDescription: GestureDescription?) {
                    mainHandler.postDelayed({
                        performGlobalAction(GLOBAL_ACTION_BACK)
                    }, 60)
                }

                override fun onCancelled(gestureDescription: GestureDescription?) {
                    performGlobalAction(GLOBAL_ACTION_BACK)
                }
            },
            null
        )

        if (!dispatched) {
            performGlobalAction(GLOBAL_ACTION_BACK)
        }
    }

    private fun findWindowForBounds(paneBounds: Rect): AccessibilityWindowInfo? {
        val winRect = Rect()
        val appWindows = try {
            windows.filter {
                it.type == AccessibilityWindowInfo.TYPE_APPLICATION &&
                    it.root?.packageName?.toString() != packageName
            }
        } catch (_: Exception) {
            return null
        }

        var bestMatch: AccessibilityWindowInfo? = null
        var bestArea = 0
        for (w in appWindows) {
            w.getBoundsInScreen(winRect)
            val intersect = Rect(winRect)
            if (intersect.intersect(paneBounds)) {
                val area = intersect.width() * intersect.height()
                if (area > bestArea) {
                    bestArea = area
                    bestMatch = w
                }
            }
        }
        return bestMatch
    }

    private fun scheduleWatchdogCheck() {
        if (!splitModeActive) return
        mainHandler.removeCallbacks(watchdogCheckRunnable)
        mainHandler.postDelayed(watchdogCheckRunnable, WATCHDOG_DEBOUNCE_MS)
    }

    private fun runWatchdogCheck() {
        if (!splitModeActive) return
        val prefs = PrefsManager(this)
        if (!prefs.watchdogEnabled) return

        val visiblePackages = try {
            windows
                .filter { it.type == AccessibilityWindowInfo.TYPE_APPLICATION }
                .mapNotNull { it.root?.packageName?.toString() }
                .toSet()
        } catch (_: Exception) {
            return
        }

        if (visiblePackages.isEmpty()) return

        // Only recover when Jido Drive launcher itself is visible (we're in split-screen, not in another fullscreen app)
        if (packageName !in visiblePackages) {
            val expected = setOfNotNull(expectedLeftPackage, expectedRightPackage)
            if (visiblePackages.none { it in expected }) {
                return
            }
        }

        checkPaneRecovery(PaneSide.LEFT, expectedLeftPackage, visiblePackages)
        checkPaneRecovery(PaneSide.RIGHT, expectedRightPackage, visiblePackages)
    }

    private fun checkPaneRecovery(side: PaneSide, expectedPkg: String?, visiblePackages: Set<String>) {
        if (expectedPkg.isNullOrBlank() || expectedPkg in visiblePackages) return

        val now = SystemClock.elapsedRealtime()
        val last = lastRecoveryTime[expectedPkg] ?: 0L
        val count = recoveryCount[expectedPkg] ?: 0
        if (now - last < WATCHDOG_COOLDOWN_MS || count >= WATCHDOG_MAX_RETRIES) {
            return
        }

        lastRecoveryTime[expectedPkg] = now
        recoveryCount[expectedPkg] = count + 1
        Log.i(TAG, "Watchdog recovering missing $side pane app: $expectedPkg (attempt ${count + 1})")
        onPaneMissingListener?.invoke(side, expectedPkg)
    }

    companion object {
        private const val TAG = "JidoAccessibility"
        private const val WATCHDOG_DEBOUNCE_MS = 2500L
        private const val WATCHDOG_COOLDOWN_MS = 12_000L
        private const val WATCHDOG_MAX_RETRIES = 2

        @Volatile
        var instance: JidoAccessibilityService? = null
            private set

        @Volatile
        var lastActivePackage: String? = null
            private set

        @Volatile
        var splitModeActive: Boolean = false

        @Volatile
        var expectedLeftPackage: String? = null

        @Volatile
        var expectedRightPackage: String? = null

        var onPaneMissingListener: ((PaneSide, String) -> Unit)? = null

        val isRunning: Boolean get() = instance != null
    }
}
