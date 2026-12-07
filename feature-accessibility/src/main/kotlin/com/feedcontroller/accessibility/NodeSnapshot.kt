package com.feedcontroller.accessibility

/**
 * Lightweight, immutable snapshot of an Android AccessibilityNodeInfo tree.
 * Decouples extraction and privacy-filtering logic from Android framework classes
 * so all extraction rules are 100% unit-testable on the JVM.
 */
data class NodeSnapshot(
    val className: String?,
    val viewIdResourceName: String?,
    val text: String?,
    val contentDescription: String?,
    val isPassword: Boolean = false,
    val isEditable: Boolean = false,
    val isVisibleToUser: Boolean = true,
    val children: List<NodeSnapshot> = emptyList(),
)
