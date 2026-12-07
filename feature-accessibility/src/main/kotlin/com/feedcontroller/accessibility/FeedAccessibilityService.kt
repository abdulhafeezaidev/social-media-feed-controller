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
 * Mindful Feed Co-Pilot AccessibilityService (v0.3.0).
 *
 * Privacy & Safety Laws enforced by design:
 * - Scoped strictly to Instagram, Facebook/Lite, and YouTube (never browsers)
 * - Ignores TYPE_VIEW_TEXT_CHANGED (zero keystroke monitoring)
 * - Drops EditText/password nodes and strips text on DMs, Messenger & Comments
 * - Auto-Skip protected by AutoSkipGuard (1.5s cooldown + 5-skip circuit breaker)
 */
class FeedAccessibilityService : AccessibilityService() {

    private val extractorRegistry = PlatformExtractorRegistry()
    private val policyEngine = FilterPolicyEngine()
    private val autoSkipGuard = AutoSkipGuard()
    private val mainHandler = Handler(Looper.getMainLooper())

    private var overlayController: CoPilotOverlayController? = null
    private var lastProcessedElapsedMs: Long = 0L
    private var lastReelFingerprint: String? = null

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
            onResumeAutoSkip = { autoSkipGuard.resetCircuitBreaker() },
        )
        DiagnosticRepository.setServiceConnected(true)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val extractor = extractorRegistry.forPackage(event.packageName?.toString())
        if (extractor == null) {
            overlayController?.hide()
            return
        }
        if (event.eventType == AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED) return

        val nowElapsed = SystemClock.elapsedRealtime()
        if (nowElapsed - lastProcessedElapsedMs < DEBOUNCE_INTERVAL_MS) return
        lastProcessedElapsedMs = nowElapsed

        val root = rootInActiveWindow ?: return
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
            if (lastReelFingerprint != "${metadata.platform}|${metadata.screenContext}") {
                lastReelFingerprint = "${metadata.platform}|${metadata.screenContext}"
                DiagnosticRepository.record(
                    extraction.toDiagnosticSnapshot(DiagnosticRepository.nextSnapshotId())
                        .copy(decisionSummary = "Ignored (${metadata.screenContext})"),
                )
            }
            return
        }

        // Deduplicate repeated UI events on the exact same video
        val fingerprint = metadata.contentFingerprint()
        if (fingerprint == lastReelFingerprint) return
        lastReelFingerprint = fingerprint

        val prefs = PreferencesRepository.preferences.value
        val decision = policyEngine.evaluate(metadata, prefs)

        if (decision.type == FilterDecisionType.ALLOW) {
            autoSkipGuard.recordAllowedVideo()
            PreferencesRepository.recordOutcome(wasNudged = false)
            overlayController?.hide()
        } else if (decision.type == FilterDecisionType.NUDGE_OFF_TOPIC) {
            PreferencesRepository.recordOutcome(wasNudged = true)

            if (prefs.actionMode == FilterActionMode.AUTO_SKIP_CURTAIN) {
                when (autoSkipGuard.evaluate(nowElapsed)) {
                    AutoSkipGuard.SkipGateResult.ALLOW_SKIP -> {
                        autoSkipGuard.recordAutoSkip(nowElapsed)
                        overlayController?.render(
                            decision = decision,
                            overlayEnabled = prefs.overlayEnabled,
                            actionMode = prefs.actionMode,
                            isAutoSkipping = true,
                        )
                        // Brief delay so the shield covers the video before the swipe executes
                        mainHandler.postDelayed({ performHumanSwipeUp() }, 120L)
                    }
                    AutoSkipGuard.SkipGateResult.CIRCUIT_BREAKER_TRIPPED -> {
                        overlayController?.render(
                            decision = decision,
                            overlayEnabled = prefs.overlayEnabled,
                            actionMode = prefs.actionMode,
                            isCircuitBreakerTripped = true,
                        )
                    }
                    AutoSkipGuard.SkipGateResult.COOLDOWN_ACTIVE -> {
                        overlayController?.render(
                            decision = decision,
                            overlayEnabled = prefs.overlayEnabled,
                            actionMode = FilterActionMode.FOCUS_CURTAIN,
                        )
                    }
                }
            } else {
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

    /**
     * Dispatches a smooth, human-like vertical swipe-up gesture to advance to the next Reel/Short.
     */
    private fun performHumanSwipeUp() {
        val metrics = resources.displayMetrics
        val width = metrics.widthPixels.toFloat()
        val height = metrics.heightPixels.toFloat()
        if (width <= 0f || height <= 0f) return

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

        dispatchGesture(gesture, null, null)
    }

    override fun onInterrupt() {
        overlayController?.hide()
    }

    override fun onDestroy() {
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
        private const val DEBOUNCE_INTERVAL_MS = 350L
        private const val MAX_TREE_DEPTH = 18
    }
}
