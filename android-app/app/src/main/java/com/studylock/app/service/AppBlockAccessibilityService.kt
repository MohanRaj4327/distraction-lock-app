package com.studylock.app.service

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import com.studylock.app.core.BlockDecision
import com.studylock.app.core.StudyLockConfig
import com.studylock.app.core.StudyLockEngine
import com.studylock.app.core.StudyLockSnapshot
import com.studylock.app.core.VisibleWindow
import com.studylock.app.data.StudyLockLocator

class AppBlockAccessibilityService : AccessibilityService() {

    private val handler = Handler(Looper.getMainLooper())
    private var windowManager: WindowManager? = null
    private var powerManager: PowerManager? = null

    private var overlayView: View? = null
    private var overlayAppText: TextView? = null
    private var overlayTimerText: TextView? = null
    private var overlaySubtext: TextView? = null

    private var lastBlockedAppName: String = "App"
    private var lastHomeActionElapsedMs: Long = 0L
    private var watchdogRunning = false

    private val watchdogRunnable = object : Runnable {
        override fun run() {
            val engine = StudyLockLocator.engine(this@AppBlockAccessibilityService)
            val snapshot = engine.getSnapshot()

            if (!snapshot.isLocked) {
                hideOverlay()
                watchdogRunning = false
                return
            }

            if (overlayView != null) {
                overlayTimerText?.text = StudyLockEngine.formatRemainingTime(snapshot.remainingMs)
            }

            val isInteractive = powerManager?.isInteractive != false
            if (isInteractive) {
                evaluateAndEnforce(eventPackageName = null, isWindowStateChanged = false)
            }

            handler.postDelayed(this, WATCHDOG_INTERVAL_MS)
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
        isServiceConnected = true
        ensureWatchdogStarted()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val engine = StudyLockLocator.engine(this)
        val snapshot = engine.getSnapshot()
        if (!snapshot.isLocked) {
            hideOverlay()
            return
        }

        ensureWatchdogStarted()

        val eventPkg = event.packageName?.toString()
        val isWindowStateChanged = event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
        evaluateAndEnforce(eventPkg, isWindowStateChanged)
    }

    override fun onInterrupt() {
        hideOverlay()
    }

    override fun onDestroy() {
        super.onDestroy()
        isServiceConnected = false
        handler.removeCallbacks(watchdogRunnable)
        watchdogRunning = false
        hideOverlay()
    }

    private fun ensureWatchdogStarted() {
        if (!watchdogRunning) {
            watchdogRunning = true
            handler.removeCallbacks(watchdogRunnable)
            handler.post(watchdogRunnable)
        }
    }

    private fun evaluateAndEnforce(eventPackageName: String?, isWindowStateChanged: Boolean) {
        val engine = StudyLockLocator.engine(this)
        val snapshot = engine.getSnapshot()
        if (!snapshot.isLocked) {
            hideOverlay()
            return
        }

        val visibleWindows = collectVisibleWindows(snapshot.tamperGuardEnabled)
        val decision = StudyLockLocator.evaluator.evaluate(
            snapshot = snapshot,
            visibleWindows = visibleWindows,
            eventPackageName = eventPackageName,
            isWindowStateChanged = isWindowStateChanged
        )

        if (decision is BlockDecision.Block) {
            lastBlockedAppName = decision.appDisplayName
            showOverlay(decision, snapshot)
            sendHomeWithThrottle()
        }
    }

    private fun collectVisibleWindows(collectSettingsTokens: Boolean): List<VisibleWindow> {
        val result = mutableListOf<VisibleWindow>()
        val seenPackages = mutableSetOf<String>()

        val currentWindows = try {
            windows
        } catch (_: Exception) {
            emptyList()
        }

        for (window in currentWindows) {
            if (window.type != AccessibilityWindowInfo.TYPE_APPLICATION) continue
            val root = try {
                window.root
            } catch (_: Exception) {
                null
            } ?: continue

            val pkg = root.packageName?.toString()
            if (!pkg.isNullOrBlank() && pkg != StudyLockConfig.SELF_PACKAGE) {
                val tokens = if (collectSettingsTokens && pkg == StudyLockConfig.SETTINGS_PACKAGE) {
                    extractBoundedTextTokens(root)
                } else {
                    emptyList()
                }
                result.add(VisibleWindow(packageName = pkg, visibleTextTokens = tokens))
                seenPackages.add(pkg)
            }
            @Suppress("DEPRECATION")
            try {
                root.recycle()
            } catch (_: Exception) {
            }
        }

        val activeRoot = try {
            rootInActiveWindow
        } catch (_: Exception) {
            null
        }
        if (activeRoot != null) {
            val pkg = activeRoot.packageName?.toString()
            if (!pkg.isNullOrBlank() && pkg != StudyLockConfig.SELF_PACKAGE && pkg !in seenPackages) {
                val tokens = if (collectSettingsTokens && pkg == StudyLockConfig.SETTINGS_PACKAGE) {
                    extractBoundedTextTokens(activeRoot)
                } else {
                    emptyList()
                }
                result.add(VisibleWindow(packageName = pkg, visibleTextTokens = tokens))
            }
            @Suppress("DEPRECATION")
            try {
                activeRoot.recycle()
            } catch (_: Exception) {
            }
        }

        return result
    }

    private fun extractBoundedTextTokens(root: AccessibilityNodeInfo): List<String> {
        val tokens = mutableListOf<String>()
        val queue = ArrayDeque<Pair<AccessibilityNodeInfo, Int>>()
        queue.add(root to 0)
        var visited = 0

        while (queue.isNotEmpty() && visited < 45 && tokens.size < 30) {
            val (node, depth) = queue.removeFirst()
            visited++
            val text = node.text?.toString()?.trim()
            if (!text.isNullOrEmpty()) {
                tokens.add(text)
            }
            val desc = node.contentDescription?.toString()?.trim()
            if (!desc.isNullOrEmpty()) {
                tokens.add(desc)
            }
            if (depth < 5) {
                for (i in 0 until node.childCount) {
                    val child = node.getChild(i) ?: continue
                    queue.add(child to (depth + 1))
                }
            }
        }
        return tokens
    }

    private fun sendHomeWithThrottle() {
        val now = SystemClock.elapsedRealtime()
        if (now - lastHomeActionElapsedMs >= HOME_THROTTLE_MS) {
            lastHomeActionElapsedMs = now
            performGlobalAction(GLOBAL_ACTION_HOME)
        }
    }

    private fun showOverlay(decision: BlockDecision.Block, snapshot: StudyLockSnapshot) {
        val formattedTime = StudyLockEngine.formatRemainingTime(snapshot.remainingMs)
        val titleText = if (decision.isTamperProtection) {
            "Study Lock Settings Blocked"
        } else {
            "${decision.appDisplayName} is Locked"
        }
        val subtitleText = if (decision.isTamperProtection) {
            "Study Mode cannot be disabled or unlocked until the timer completes."
        } else {
            "Study Mode is active. Stay focused until the timer finishes."
        }

        if (overlayView != null) {
            overlayAppText?.text = titleText
            overlaySubtext?.text = subtitleText
            overlayTimerText?.text = formattedTime
            return
        }

        val wm = windowManager ?: return
        val rootLayout = buildOverlayView(titleText, subtitleText, formattedTime)

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.CENTER
        }

        try {
            wm.addView(rootLayout, params)
            overlayView = rootLayout
            rootLayout.requestFocus()
        } catch (_: Exception) {
            overlayView = null
        }
    }

    private fun hideOverlay() {
        val view = overlayView ?: return
        try {
            windowManager?.removeViewImmediate(view)
        } catch (_: Exception) {
        } finally {
            overlayView = null
            overlayAppText = null
            overlayTimerText = null
            overlaySubtext = null
        }
    }

    private fun buildOverlayView(
        titleText: String,
        subtitleText: String,
        formattedTime: String
    ): View {
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.parseColor("#F50B1120"))
            setPadding(dp(28), dp(48), dp(28), dp(48))
            isFocusableInTouchMode = true
            setOnKeyListener { _, keyCode, event ->
                if (keyCode == KeyEvent.KEYCODE_BACK && event.action == KeyEvent.ACTION_UP) {
                    performGlobalAction(GLOBAL_ACTION_HOME)
                    hideOverlayAndVerify()
                    true
                } else {
                    false
                }
            }
        }

        val badge = TextView(this).apply {
            text = "STUDY MODE ACTIVE"
            setTextColor(Color.parseColor("#38BDF8"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.DEFAULT_BOLD
            letterSpacing = 0.14f
            setPadding(dp(16), dp(8), dp(16), dp(8))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#1E293B"))
                cornerRadius = dp(20).toFloat()
                setStroke(dp(1), Color.parseColor("#334155"))
            }
        }

        val appTitle = TextView(this).apply {
            text = titleText
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 26f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(0, dp(24), 0, dp(10))
        }.also { overlayAppText = it }

        val subtitle = TextView(this).apply {
            text = subtitleText
            setTextColor(Color.parseColor("#94A3B8"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            gravity = Gravity.CENTER
            setPadding(dp(8), 0, dp(8), dp(28))
        }.also { overlaySubtext = it }

        val timerCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(32), dp(24), dp(32), dp(24))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#111827"))
                cornerRadius = dp(24).toFloat()
                setStroke(dp(1), Color.parseColor("#1E293B"))
            }
        }

        val remainingLabel = TextView(this).apply {
            text = "TIME REMAINING"
            setTextColor(Color.parseColor("#64748B"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = Typeface.DEFAULT_BOLD
            letterSpacing = 0.12f
        }

        val timerValue = TextView(this).apply {
            text = formattedTime
            setTextColor(Color.parseColor("#F8FAFC"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 42f)
            typeface = Typeface.MONOSPACE
            setPadding(0, dp(8), 0, dp(4))
        }.also { overlayTimerText = it }

        val noUnlockHint = TextView(this).apply {
            text = "Cannot be unlocked early"
            setTextColor(Color.parseColor("#F59E0B"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        }

        timerCard.addView(remainingLabel)
        timerCard.addView(timerValue)
        timerCard.addView(noUnlockHint)

        val homeButton = Button(this).apply {
            text = "Return to Home"
            setTextColor(Color.parseColor("#0F172A"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            typeface = Typeface.DEFAULT_BOLD
            isAllCaps = false
            setPadding(dp(32), dp(16), dp(32), dp(16))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#38BDF8"))
                cornerRadius = dp(16).toFloat()
            }
            setOnClickListener {
                performGlobalAction(GLOBAL_ACTION_HOME)
                hideOverlayAndVerify()
            }
        }

        val buttonParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            topMargin = dp(32)
        }

        container.addView(badge)
        container.addView(appTitle)
        container.addView(subtitle)
        container.addView(timerCard)
        container.addView(homeButton, buttonParams)

        return container
    }

    private fun hideOverlayAndVerify() {
        hideOverlay()
        handler.postDelayed({ evaluateAndEnforce(null, false) }, 160L)
        handler.postDelayed({ evaluateAndEnforce(null, false) }, 450L)
    }

    private fun dp(value: Int): Int =
        TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            resources.displayMetrics
        ).toInt()

    companion object {
        private const val WATCHDOG_INTERVAL_MS = 350L
        private const val HOME_THROTTLE_MS = 650L

        @Volatile
        var isServiceConnected: Boolean = false
            private set
    }
}
