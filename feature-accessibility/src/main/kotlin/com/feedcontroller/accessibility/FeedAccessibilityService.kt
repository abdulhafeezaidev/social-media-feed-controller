package com.feedcontroller.accessibility

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.feedcontroller.action.CoPilotOverlayController
import com.feedcontroller.core.model.ScreenContext
import com.feedcontroller.data.PreferencesRepository

/**
 * Lightweight Slot-Machine Redirect Gatekeeper (v1.0.0 — Review-Hardened).
 *
 * Fixes applied from Stage 4 Read-Only Code Review:
 * - Active foreground watchdog while overlay is visible -> auto-hides immediately on Home/app switch
 *   or if Shield is paused via Quick Settings Tile
 * - Synchronous overlayController.destroy() in onDestroy()
 * - Recycles AccessibilityNodeInfo instances on API < 34
 * - Skips redundant tree walks while overlay is already displayed
 */
class FeedAccessibilityService : AccessibilityService() {

    private val extractorRegistry = PlatformExtractorRegistry()
    private val mainHandler = Handler(Looper.getMainLooper())

    private var overlayController: CoPilotOverlayController? = null
    private var lastProcessedElapsedMs: Long = 0L
    private var activeOverlayTargetPackage: String? = null

    private val overlayWatchdog = object : Runnable {
        override fun run() {
            val controller = overlayController ?: return
            if (!controller.isShowing()) return

            val prefs = PreferencesRepository.preferences.value
            val currentRoot = rootInActiveWindow
            val currentPkg = currentRoot?.packageName?.toString()
            recycleCompat(currentRoot)

            val leftTargetApp = currentPkg != null &&
                currentPkg != applicationContext.packageName &&
                currentPkg != activeOverlayTargetPackage

            if (!prefs.isShieldEnabled || prefs.isOnBreak() || leftTargetApp) {
                activeOverlayTargetPackage = null
                controller.hide()
            } else {
                mainHandler.postDelayed(this, WATCHDOG_INTERVAL_MS)
            }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        PreferencesRepository.init(applicationContext)
        overlayController = CoPilotOverlayController(
            context = applicationContext,
            onJumpToFocusFeed = {
                activeOverlayTargetPackage = null
                PreferencesRepository.recordRedirectSaved()
                launchFocusFeedApp()
            },
            onTakeTwoMinBreak = {
                activeOverlayTargetPackage = null
                PreferencesRepository.startTemporaryBreak(durationMinutes = 2)
            },
            onPauseShield = {
                activeOverlayTargetPackage = null
                PreferencesRepository.setShieldEnabled(false)
            },
        )
        DiagnosticRepository.setServiceConnected(true)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val pkg = event.packageName?.toString() ?: return

        if (pkg == applicationContext.packageName || pkg == SYSTEM_UI_PACKAGE) return

        val extractor = extractorRegistry.forPackage(pkg)
        if (extractor == null) {
            hideOverlayAndStopWatchdog()
            return
        }

        if (event.eventType == AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED) return

        val prefs = PreferencesRepository.preferences.value
        if (!prefs.isShieldEnabled || prefs.isOnBreak()) {
            hideOverlayAndStopWatchdog()
            return
        }

        // Skip redundant tree walks while the full-screen redirect shield is already active
        if (overlayController?.isShowing() == true && activeOverlayTargetPackage == pkg) {
            return
        }

        val nowElapsed = SystemClock.elapsedRealtime()
        val isWindowChange = event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
        if (!isWindowChange && nowElapsed - lastProcessedElapsedMs < DEBOUNCE_INTERVAL_MS) return
        lastProcessedElapsedMs = nowElapsed

        val root = rootInActiveWindow ?: return
        try {
            val rootPkg = root.packageName?.toString()
            if (rootPkg != null && rootPkg != pkg) {
                hideOverlayAndStopWatchdog()
                return
            }

            val startNs = SystemClock.elapsedRealtimeNanos()
            val snapshotTree = captureSnapshot(root, depth = 0)
            val elapsedMs = (SystemClock.elapsedRealtimeNanos() - startNs) / 1_000_000L

            val extraction = extractor.extract(
                root = snapshotTree,
                extractionTimeMs = elapsedMs,
                capturedAtEpochMs = System.currentTimeMillis(),
            )
            val metadata = extraction.metadata

            if (metadata.screenContext == ScreenContext.REELS_FEED) {
                activeOverlayTargetPackage = pkg
                overlayController?.showRedirectShield(
                    platform = metadata.platform,
                    activeTopicTitle = prefs.activeTopicTitle,
                )
                startWatchdog()
                DiagnosticRepository.record(
                    extraction.toDiagnosticSnapshot(DiagnosticRepository.nextSnapshotId())
                        .copy(decisionSummary = "Shielded -> Redirect to \"${prefs.activeTopicTitle}\""),
                )
            } else {
                hideOverlayAndStopWatchdog()
            }
        } finally {
            recycleCompat(root)
        }
    }

    private fun startWatchdog() {
        mainHandler.removeCallbacks(overlayWatchdog)
        mainHandler.postDelayed(overlayWatchdog, WATCHDOG_INTERVAL_MS)
    }

    private fun hideOverlayAndStopWatchdog() {
        mainHandler.removeCallbacks(overlayWatchdog)
        activeOverlayTargetPackage = null
        overlayController?.hide()
    }

    private fun launchFocusFeedApp() {
        val launchIntent = packageManager.getLaunchIntentForPackage(applicationContext.packageName)
            ?.apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                putExtra("open_focus_feed", true)
            }
        if (launchIntent != null) {
            startActivity(launchIntent)
        }
    }

    override fun onInterrupt() {
        hideOverlayAndStopWatchdog()
    }

    override fun onDestroy() {
        mainHandler.removeCallbacksAndMessages(null)
        activeOverlayTargetPackage = null
        overlayController?.destroy()
        overlayController = null
        DiagnosticRepository.setServiceConnected(false)
        super.onDestroy()
    }

    private fun captureSnapshot(node: AccessibilityNodeInfo, depth: Int): NodeSnapshot {
        val children = if (depth < MAX_TREE_DEPTH) {
            val count = node.childCount
            val list = ArrayList<NodeSnapshot>(count)
            for (i in 0 until count) {
                val child = node.getChild(i) ?: continue
                try {
                    list.add(captureSnapshot(child, depth + 1))
                } finally {
                    recycleCompat(child)
                }
            }
            list
        } else {
            emptyList()
        }

        val isProtected = node.isPassword || node.isEditable
        return NodeSnapshot(
            className = node.className?.toString(),
            viewIdResourceName = node.viewIdResourceName,
            text = if (isProtected) null else node.text?.toString(),
            contentDescription = if (isProtected) null else node.contentDescription?.toString(),
            isPassword = node.isPassword,
            isEditable = node.isEditable,
            isVisibleToUser = node.isVisibleToUser,
            children = children,
        )
    }

    @Suppress("DEPRECATION")
    private fun recycleCompat(node: AccessibilityNodeInfo?) {
        if (node == null) return
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            try {
                node.recycle()
            } catch (_: IllegalStateException) {
                // Already recycled
            }
        }
    }

    companion object {
        private const val SYSTEM_UI_PACKAGE = "com.android.systemui"
        private const val DEBOUNCE_INTERVAL_MS = 450L
        private const val WATCHDOG_INTERVAL_MS = 650L
        private const val MAX_TREE_DEPTH = 14
    }
}
