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
 * Controls how aggressively the FilterPolicyEngine nudges on uncertain or off-topic Reels.
 */
enum class FilterStrictness(val displayName: String, val description: String) {
    LENIENT("Lenient", "Allows short/unknown captions; nudges only clear off-topic Reels."),
    BALANCED("Balanced", "Allows unknown captions; nudges likely off-topic Reels."),
    STRICT("Strict", "Requires a positive match in your preferred topics or trusted creators."),
}

/**
 * Supported short-form social feed platforms.
 */
enum class FeedPlatform(val displayName: String, val packageNames: Set<String>) {
    INSTAGRAM_REELS("Instagram Reels", setOf("com.instagram.android")),
    FACEBOOK_REELS("Facebook Reels", setOf("com.facebook.katana", "com.facebook.lite")),
    YOUTUBE_SHORTS("YouTube Shorts", setOf("com.google.android.youtube")),
    ;

    companion object {
        fun fromPackageName(packageName: String?): FeedPlatform? =
            if (packageName == null) null else entries.firstOrNull { packageName in it.packageNames }
    }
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
    val platform: FeedPlatform = FeedPlatform.INSTAGRAM_REELS,
) {
    val hasUsableText: Boolean
        get() = !captionText.isNullOrBlank() || hashtags.isNotEmpty() || !creatorHandle.isNullOrBlank()

    /**
     * Stable lightweight fingerprint for deduplicating repeated accessibility events
     * on the same currently visible Reel/Short.
     */
    fun contentFingerprint(): String {
        val creator = creatorHandle?.lowercase().orEmpty()
        val captionPrefix = captionText?.trim()?.take(64)?.lowercase().orEmpty()
        val audio = audioLabel?.trim()?.take(32)?.lowercase().orEmpty()
        return "$platform|$screenContext|$creator|$captionPrefix|$audio"
    }
}

/**
 * Result of running the local on-device topic classifier on a Reel's text.
 */
data class ClassificationResult(
    val topCategory: ContentCategory?,
    val confidence: Double,
    val categoryScores: Map<ContentCategory, Double>,
    val matchedSignals: List<String>,
)

/**
 * Actionable policy decision produced by FilterPolicyEngine.
 */
enum class FilterDecisionType {
    ALLOW,
    NUDGE_OFF_TOPIC,
    IGNORE_NON_REEL,
}

data class FilterDecision(
    val type: FilterDecisionType,
    val classification: ClassificationResult?,
    val reason: String,
    val creatorHandle: String?,
    val isCreatorRuleApplied: Boolean = false,
)

/**
 * User-configured local preferences for the Mindful Feed Co-Pilot.
 */
data class UserFilterPreferences(
    val isFilteringEnabled: Boolean = true,
    val overlayEnabled: Boolean = true,
    val selectedCategories: Set<ContentCategory> = setOf(
        ContentCategory.TECHNOLOGY,
        ContentCategory.EDUCATION,
        ContentCategory.PROGRAMMING,
        ContentCategory.SCIENCE,
    ),
    val strictness: FilterStrictness = FilterStrictness.BALANCED,
    val allowlistedCreators: Set<String> = emptySet(),
    val blocklistedCreators: Set<String> = emptySet(),
    val customAllowKeywords: Set<String> = emptySet(),
    val customBlockKeywords: Set<String> = emptySet(),
)

/**
 * Aggregate local-only counters (zero raw captions or private text stored).
 */
data class SessionStats(
    val totalReelsAnalyzed: Long = 0L,
    val totalAllowed: Long = 0L,
    val totalNudged: Long = 0L,
)

/**
 * Anonymized diagnostic summary used in Experiment D & the Inspector tab
 * to measure Instagram Reels accessibility feasibility without storing raw private text.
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
    val decisionSummary: String = "Read-only",
    val platform: FeedPlatform = FeedPlatform.INSTAGRAM_REELS,
)
