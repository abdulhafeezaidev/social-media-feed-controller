package com.feedcontroller.accessibility

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.feedcontroller.action.AutoSkipGuard
import com.feedcontroller.action.CoPilotOverlayController
import com.feedcontroller.classifier.FilterPolicyEngine
import com.feedcontroller.core.model.FilterActionMode
import com.feedcontroller.core.model.FilterDecisionType
import com.feedcontroller.core.model.ScreenContext
import com.feedcontroller.data.PreferencesRepository
import kotlin.random.Random

/**
 * Mindful Feed Co-Pilot AccessibilityService (v0.3.1).
 *
 * Key reliability fixes:
 * - Ignores self-package events (com.feedcontroller.app) so showing our own overlay never self-hides
 * - Clears lastReelFingerprint after swipe completes and schedules a settled post-swipe re-inspection
 * - Never permanently drops a Reel during cooldown (reschedules evaluation once cooldown expires)
 * - Only deduplicates Reels that actually have usable extracted text
 */
class FeedAccessibilityService : AccessibilityService() {

    private val extractorRegistry = PlatformExtractorRegistry()
    private val policyEngine = FilterPolicyEngine()
    private val autoSkipGuard = AutoSkipGuard()
    private val mainHandler = Handler(Looper.getMainLooper())

    private var overlayController: CoPilotOverlayController? = null
    private var lastProcessedElapsedMs: Long = 0L
    private var lastReelFingerprint: String? = null
    private var activeTargetPackage: String? = null
    private var isSwipeInProgress: Boolean = false
    private var pendingRecheckRunnable: Runnable? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        PreferencesRepository.init(applicationContext)
        overlayController = CoPilotOverlayController(
            context = applicationContext,
            onRequestSkip = { performHumanSwipeUp() },
            onTrustCreator = { creator ->
                autoSkipGuard.recordAllowedVideo()
                PreferencesRepository.trustCreator(creator)
            },
            onPauseFiltering = { PreferencesRepository.setFilteringEnabled(false) },
            onResumeAutoSkip = {
                autoSkipGuard.resetCircuitBreaker()
                lastReelFingerprint = null
            },
        )
        DiagnosticRepository.setServiceConnected(true)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val pkg = event.packageName?.toString() ?: return

        // CRITICAL: Never hide our own overlay when Android fires window events for our own package!
        if (pkg == applicationContext.packageName || pkg == SYSTEM_UI_PACKAGE) return

        val extractor = extractorRegistry.forPackage(pkg)
        if (extractor == null) {
            activeTargetPackage = null
            lastReelFingerprint = null
            cancelPendingRecheck()
            overlayController?.hide()
            return
        }

        if (event.eventType == AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED) return
        if (isSwipeInProgress) return

        activeTargetPackage = pkg

        // When user scrolls manually, schedule a settled check so the new video is always inspected
        // even if the final frame doesn't emit another content-changed event.
        if (event.eventType == AccessibilityEvent.TYPE_VIEW_SCROLLED) {
            scheduleSettledRecheck(pkg, delayMs = 650L)
        }

        val nowElapsed = SystemClock.elapsedRealtime()
        if (nowElapsed - lastProcessedElapsedMs < DEBOUNCE_INTERVAL_MS) return
        lastProcessedElapsedMs = nowElapsed

        inspectActiveWindow(pkg, extractor, forceReevaluate = false)
    }

    private fun inspectActiveWindow(
        pkg: String,
        extractor: FeedPlatformExtractor,
        forceReevaluate: Boolean,
    ) {
        if (isSwipeInProgress) return

        val root = rootInActiveWindow ?: return
        // Confirm the active window still belongs to the target social app (not our own overlay)
        val rootPkg = root.packageName?.toString()
        if (rootPkg != null && rootPkg != pkg) return

        val startNs = SystemClock.elapsedRealtimeNanos()
        val snapshotTree = captureSnapshot(root, depth = 0)
        val elapsedMs = (SystemClock.elapsedRealtimeNanos() - startNs) / 1_000_000L

        val extraction = extractor.extract(
            root = snapshotTree,
            extractionTimeMs = elapsedMs,
            capturedAtEpochMs = System.currentTimeMillis(),
        )
        val metadata = extraction.metadata

        // If user left Reels/Shorts (e.g. DMs, Comments, Profile), hide overlay immediately
        if (metadata.screenContext != ScreenContext.REELS_FEED) {
            overlayController?.hide()
            val nonReelKey = "${metadata.platform}|${metadata.screenContext}"
            if (lastReelFingerprint != nonReelKey) {
                lastReelFingerprint = nonReelKey
                DiagnosticRepository.record(
                    extraction.toDiagnosticSnapshot(DiagnosticRepository.nextSnapshotId())
                        .copy(decisionSummary = "Ignored (${metadata.screenContext})"),
                )
            }
            return
        }

        // Only deduplicate when the video has usable text and we're not forcing a post-swipe recheck
        val fingerprint = if (metadata.hasUsableText) metadata.contentFingerprint() else null
        if (!forceReevaluate && fingerprint != null && fingerprint == lastReelFingerprint) {
            return
        }

        val prefs = PreferencesRepository.preferences.value
        val decision = policyEngine.evaluate(metadata, prefs)
        val nowElapsed = SystemClock.elapsedRealtime()

        if (decision.type == FilterDecisionType.ALLOW) {
            if (fingerprint != null) lastReelFingerprint = fingerprint
            autoSkipGuard.recordAllowedVideo()
            PreferencesRepository.recordOutcome(wasNudged = false)
            overlayController?.hide()
        } else if (decision.type == FilterDecisionType.NUDGE_OFF_TOPIC) {
            if (prefs.actionMode == FilterActionMode.AUTO_SKIP_CURTAIN) {
                when (autoSkipGuard.evaluate(nowElapsed, maxSkipsOverride = prefs.maxConsecutiveAutoSkips)) {
                    AutoSkipGuard.SkipGateResult.ALLOW_SKIP -> {
                        if (fingerprint != null) lastReelFingerprint = fingerprint
                        autoSkipGuard.recordAutoSkip(nowElapsed)
                        PreferencesRepository.recordOutcome(wasNudged = true)
                        overlayController?.render(
                            decision = decision,
                            overlayEnabled = prefs.overlayEnabled,
                            actionMode = prefs.actionMode,
                            isAutoSkipping = true,
                        )
                        // Brief delay so the shield covers the video before the swipe executes
                        mainHandler.postDelayed({ performHumanSwipeUp() }, 120L)
                    }
                    AutoSkipGuard.SkipGateResult.COOLDOWN_ACTIVE -> {
                        // Do NOT lock lastReelFingerprint! Shield the video and re-evaluate right after cooldown.
                        overlayController?.render(
                            decision = decision,
                            overlayEnabled = prefs.overlayEnabled,
                            actionMode = FilterActionMode.FOCUS_CURTAIN,
                        )
                        val waitMs = autoSkipGuard.remainingCooldownMs(nowElapsed) + 120L
                        scheduleSettledRecheck(pkg, delayMs = waitMs)
                        return
                    }
                    AutoSkipGuard.SkipGateResult.CIRCUIT_BREAKER_TRIPPED -> {
                        if (fingerprint != null) lastReelFingerprint = fingerprint
                        PreferencesRepository.recordOutcome(wasNudged = true)
                        overlayController?.render(
                            decision = decision,
                            overlayEnabled = prefs.overlayEnabled,
                            actionMode = prefs.actionMode,
                            isCircuitBreakerTripped = true,
                        )
                    }
                }
            } else {
                if (fingerprint != null) lastReelFingerprint = fingerprint
                PreferencesRepository.recordOutcome(wasNudged = true)
                overlayController?.render(
                    decision = decision,
                    overlayEnabled = prefs.overlayEnabled,
                    actionMode = prefs.actionMode,
                )
            }
        }

        DiagnosticRepository.record(
            extraction.toDiagnosticSnapshot(DiagnosticRepository.nextSnapshotId())
                .copy(decisionSummary = "${decision.type}: ${decision.reason}"),
        )
    }

    private fun scheduleSettledRecheck(pkg: String, delayMs: Long) {
        cancelPendingRecheck()
        val task = Runnable {
            if (activeTargetPackage != pkg) return@Runnable
            val extractor = extractorRegistry.forPackage(pkg) ?: return@Runnable
            lastProcessedElapsedMs = SystemClock.elapsedRealtime()
            inspectActiveWindow(pkg, extractor, forceReevaluate = true)
        }
        pendingRecheckRunnable = task
        mainHandler.postDelayed(task, delayMs)
    }

    private fun cancelPendingRecheck() {
        pendingRecheckRunnable?.let { mainHandler.removeCallbacks(it) }
        pendingRecheckRunnable = null
    }

    /**
     * Dispatches a smooth, human-like vertical swipe-up gesture to advance to the next Reel/Short,
     * then clears the fingerprint and schedules a settled inspection of the incoming video.
     */
    private fun performHumanSwipeUp() {
        val metrics = resources.displayMetrics
        val width = metrics.widthPixels.toFloat()
        val height = metrics.heightPixels.toFloat()
        if (width <= 0f || height <= 0f) return

        isSwipeInProgress = true
        val jitterX = Random.nextFloat() * 0.08f - 0.04f
        val startX = width * (0.50f + jitterX)
        val endX = width * (0.50f + jitterX * 0.5f)
        val startY = height * 0.78f
        val endY = height * 0.22f
        val durationMs = Random.nextLong(260L, 340L)

        val swipePath = Path().apply {
            moveTo(startX, startY)
            lineTo(endX, endY)
        }

        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(swipePath, 0L, durationMs))
            .build()

        val dispatched = dispatchGesture(
            gesture,
            object : GestureResultCallback() {
                override fun onCompleted(gestureDescription: GestureDescription?) {
                    onSwipeFinished()
                }

                override fun onCancelled(gestureDescription: GestureDescription?) {
                    onSwipeFinished()
                }
            },
            mainHandler,
        )

        if (!dispatched) {
            onSwipeFinished()
        }
    }

    private fun onSwipeFinished() {
        isSwipeInProgress = false
        // Reset fingerprint so the newly landed video is ALWAYS evaluated fresh
        lastReelFingerprint = null
        val pkg = activeTargetPackage ?: return
        // Wait for the feed animation + new caption nodes to settle, then inspect
        scheduleSettledRecheck(pkg, delayMs = 800L)
    }

    override fun onInterrupt() {
        cancelPendingRecheck()
        overlayController?.hide()
    }

    override fun onDestroy() {
        cancelPendingRecheck()
        overlayController?.hide()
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
                list.add(captureSnapshot(child, depth + 1))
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

    companion object {
        private const val SYSTEM_UI_PACKAGE = "com.android.systemui"
        private const val DEBOUNCE_INTERVAL_MS = 300L
        private const val MAX_TREE_DEPTH = 18
    }
}
