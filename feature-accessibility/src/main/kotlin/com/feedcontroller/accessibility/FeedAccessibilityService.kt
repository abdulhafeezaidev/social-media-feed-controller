package com.feedcontroller.accessibility

import android.accessibilityservice.AccessibilityService
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

/**
 * Phase 1 strictly READ-ONLY AccessibilityService for Instagram Reels feasibility diagnostics.
 *
 * Restrictions enforced by design:
 * - Scoped exclusively to com.instagram.android
 * - Zero gesture injection, zero clicking, zero scrolling
 * - Ignores TYPE_VIEW_TEXT_CHANGED (no keystroke monitoring)
 * - Debounced (350ms) and depth-capped (maxDepth = 18) to avoid UI jank and battery drain
 */
class FeedAccessibilityService : AccessibilityService() {

    private val extractor = InstagramReelsExtractor()
    private var lastProcessedElapsedMs: Long = 0L

    override fun onServiceConnected() {
        super.onServiceConnected()
        DiagnosticRepository.setServiceConnected(true)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        if (event.packageName?.toString() != INSTAGRAM_PACKAGE) return
        if (event.eventType == AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED) return

        val nowElapsed = SystemClock.elapsedRealtime()
        if (nowElapsed - lastProcessedElapsedMs < DEBOUNCE_INTERVAL_MS) return
        lastProcessedElapsedMs = nowElapsed

        val root = rootInActiveWindow ?: return
        val startNs = SystemClock.elapsedRealtimeNanos()
        val snapshotTree = captureSnapshot(root, depth = 0)
        val elapsedMs = (SystemClock.elapsedRealtimeNanos() - startNs) / 1_000_000L

        val result = extractor.extract(
            root = snapshotTree,
            extractionTimeMs = elapsedMs,
            capturedAtEpochMs = System.currentTimeMillis(),
        )

        DiagnosticRepository.record(
            result.toDiagnosticSnapshot(DiagnosticRepository.nextSnapshotId())
        )
    }

    override fun onInterrupt() {
        // Read-only diagnostic service; no active feedback streams to interrupt.
    }

    override fun onDestroy() {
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

        // Never copy text from password or editable nodes even into transient memory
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
