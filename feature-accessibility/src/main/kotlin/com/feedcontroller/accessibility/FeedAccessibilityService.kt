package com.feedcontroller.accessibility

import android.accessibilityservice.AccessibilityService
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.feedcontroller.action.CoPilotOverlayController
import com.feedcontroller.classifier.FilterPolicyEngine
import com.feedcontroller.core.model.FilterDecisionType
import com.feedcontroller.core.model.ScreenContext
import com.feedcontroller.data.PreferencesRepository

/**
 * Mindful Feed Co-Pilot AccessibilityService (Option 2 MVP).
 *
 * Privacy & Safety Laws enforced by design:
 * - Scoped exclusively to com.instagram.android
 * - Zero gesture injection, zero clicking, zero automated scrolling
 * - Ignores TYPE_VIEW_TEXT_CHANGED (no keystroke monitoring)
 * - Drops EditText/password nodes and strips text on Direct Messages & Comments
 * - Debounced (350ms), depth-capped (18), and content-fingerprinted to avoid battery drain
 */
class FeedAccessibilityService : AccessibilityService() {

    private val extractor = InstagramReelsExtractor()
    private val policyEngine = FilterPolicyEngine()
    private var overlayController: CoPilotOverlayController? = null

    private var lastProcessedElapsedMs: Long = 0L
    private var lastReelFingerprint: String? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        PreferencesRepository.init(applicationContext)
        overlayController = CoPilotOverlayController(
            context = applicationContext,
            onTrustCreator = { creator -> PreferencesRepository.trustCreator(creator) },
            onPauseFiltering = { PreferencesRepository.setFilteringEnabled(false) },
        )
        DiagnosticRepository.setServiceConnected(true)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        if (event.packageName?.toString() != INSTAGRAM_PACKAGE) {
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

        // If user left Reels (e.g. DMs, Comments, Profile), hide overlay immediately
        if (metadata.screenContext != ScreenContext.REELS_FEED) {
            overlayController?.hide()
            if (lastReelFingerprint != metadata.screenContext.name) {
                lastReelFingerprint = metadata.screenContext.name
                DiagnosticRepository.record(
                    extraction.toDiagnosticSnapshot(DiagnosticRepository.nextSnapshotId())
                        .copy(decisionSummary = "Ignored (${metadata.screenContext})"),
                )
            }
            return
        }

        // Deduplicate repeated UI events on the exact same Reel
        val fingerprint = metadata.contentFingerprint()
        if (fingerprint == lastReelFingerprint) return
        lastReelFingerprint = fingerprint

        val prefs = PreferencesRepository.preferences.value
        val decision = policyEngine.evaluate(metadata, prefs)

        if (decision.type != FilterDecisionType.IGNORE_NON_REEL) {
            PreferencesRepository.recordOutcome(
                wasNudged = decision.type == FilterDecisionType.NUDGE_OFF_TOPIC,
            )
        }

        overlayController?.render(decision, overlayEnabled = prefs.overlayEnabled)

        DiagnosticRepository.record(
            extraction.toDiagnosticSnapshot(DiagnosticRepository.nextSnapshotId())
                .copy(decisionSummary = "${decision.type}: ${decision.reason}"),
        )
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
        private const val INSTAGRAM_PACKAGE = "com.instagram.android"
        private const val DEBOUNCE_INTERVAL_MS = 350L
        private const val MAX_TREE_DEPTH = 18
    }
}
