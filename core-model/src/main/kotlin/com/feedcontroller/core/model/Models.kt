package com.feedcontroller.core.model

/**
 * Supported content preference categories for MVP filtering.
 */
enum class ContentCategory(val displayName: String) {
    TECHNOLOGY("Technology"),
    EDUCATION("Education"),
    PROGRAMMING("Programming"),
    PODCASTS("Podcasts"),
    SCIENCE("Science"),
    BUSINESS("Business"),
    ENTERTAINMENT("Entertainment"),
}

/**
 * Coarse UI surface classification inside the target app so private surfaces
 * (such as Direct Messages or input fields) are never inspected.
 */
enum class ScreenContext {
    REELS_FEED,
    COMMENTS_SHEET,
    DIRECT_MESSAGES,
    PROFILE_OR_OTHER,
    UNKNOWN,
}

/**
 * Ephemeral metadata extracted locally from a single Reel's accessibility tree.
 * Never persisted to disk or transmitted over any network.
 */
data class ReelMetadata(
    val creatorHandle: String?,
    val captionText: String?,
    val hashtags: List<String>,
    val audioLabel: String?,
    val isCaptionTruncated: Boolean,
    val screenContext: ScreenContext,
    val extractionTimeMs: Long,
    val capturedAtEpochMs: Long,
) {
    val hasUsableText: Boolean
        get() = !captionText.isNullOrBlank() || hashtags.isNotEmpty() || !creatorHandle.isNullOrBlank()
}

/**
 * Anonymized diagnostic summary used in Phase 1 (Experiment D) to measure
 * Instagram Reels accessibility feasibility without storing raw private text.
 */
data class DiagnosticSnapshot(
    val id: Long,
    val screenContext: ScreenContext,
    val creatorDetected: Boolean,
    val captionDetected: Boolean,
    val captionCharCount: Int,
    val hashtagCount: Int,
    val isCaptionTruncated: Boolean,
    val audioLabelDetected: Boolean,
    val nodeCountVisited: Int,
    val extractionTimeMs: Long,
    val capturedAtEpochMs: Long,
)
