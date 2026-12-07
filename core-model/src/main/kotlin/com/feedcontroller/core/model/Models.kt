package com.feedcontroller.core.model

/**
 * Curated high-signal Focus Topics for 1-topic dopamine synchronization.
 * Users can also enter any custom topic string.
 */
enum class FocusTopicPreset(val displayName: String, val searchQuery: String) {
    AI_ENGINEERING("AI Engineering", "AI engineering LLM systems explained"),
    ANDROID_KOTLIN("Android & Kotlin", "Android Kotlin Jetpack Compose development"),
    PROGRAMMING("Programming & CS", "software engineering system design algorithms"),
    SCIENCE_SPACE("Science & Space", "physics astrophysics space science explained"),
    STARTUPS_BUSINESS("Startups & Business", "startup founder business strategy lessons"),
    SELF_IMPROVEMENT("Self-Improvement", "discipline habits focus productivity"),
    ISLAMIC_KNOWLEDGE("Islamic Knowledge", "Islamic reminder Seerah Quran tafseer"),
    HEALTH_FITNESS("Health & Fitness", "fitness calisthenics nutrition science"),
    HISTORY_GEOPOLITICS("History & World", "history geopolitics documentary explained"),
    DESIGN_CREATIVITY("UI/UX & Design", "UI UX product design Figma tips"),
}

/**
 * Video length filter for the 1-Topic Focus Feed.
 */
enum class FocusFeedFormat(val displayName: String, val youtubeSpParam: String) {
    SHORT_CLIPS("Short (<4m)", "EgIYAQ%253D%253D"),
    MEDIUM_DEEP("Deep (4–20m)", "EgIYAw%253D%253D"),
}

/**
 * Supported short-form social feed platforms watched by the Slot-Machine Redirect Gatekeeper.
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
 * Lightweight metadata extracted by platform adapters for surface detection.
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

    fun contentFingerprint(): String {
        val creator = creatorHandle?.lowercase().orEmpty()
        val captionPrefix = captionText?.trim()?.take(64)?.lowercase().orEmpty()
        val audio = audioLabel?.trim()?.take(32)?.lowercase().orEmpty()
        return "$platform|$screenContext|$creator|$captionPrefix|$audio"
    }
}

/**
 * User-configured local preferences for FocusFeed (1-Topic Dopamine Synchronizer).
 */
data class FocusPreferences(
    val isShieldEnabled: Boolean = true,
    val activeTopicTitle: String = FocusTopicPreset.AI_ENGINEERING.displayName,
    val activeTopicQuery: String = FocusTopicPreset.AI_ENGINEERING.searchQuery,
    val feedFormat: FocusFeedFormat = FocusFeedFormat.SHORT_CLIPS,
    val breakUntilEpochMs: Long = 0L,
) {
    fun isOnBreak(nowEpochMs: Long = System.currentTimeMillis()): Boolean =
        breakUntilEpochMs > nowEpochMs
}

/**
 * Aggregate local-only FocusFeed counters.
 */
data class FocusStats(
    val redirectsSaved: Long = 0L,
    val focusSessionsStarted: Long = 0L,
)

/**
 * Anonymized diagnostic summary for surface detection telemetry.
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
    val decisionSummary: String = "Gatekeeper",
    val platform: FeedPlatform = FeedPlatform.INSTAGRAM_REELS,
)

// Legacy enums kept temporarily if needed by existing unit tests
enum class ContentCategory(
    val displayName: String,
    val isDistractionDefault: Boolean = false,
) {
    TECHNOLOGY("Technology & AI"),
    PROGRAMMING("Programming & Dev"),
    EDUCATION("Education & Learning"),
    SCIENCE("Science & Space"),
    BUSINESS("Business & Finance"),
    PODCASTS("Podcasts & Interviews"),
    SELF_IMPROVEMENT("Self-Improvement"),
    HEALTH_FITNESS("Health & Fitness"),
    RELIGION_SPIRITUALITY("Religion & Spirituality"),
    HISTORY_NEWS("History & News"),
    DESIGN_CREATIVITY("Design & Creativity"),
    SPORTS("Sports"),
    MEMES_COMEDY("Memes, Pranks & Comedy", isDistractionDefault = true),
    DANCE_TRENDS("Dance & Lip-Sync", isDistractionDefault = true),
    GOSSIP_DRAMA("Celebrity & Drama", isDistractionDefault = true),
    MOVIES_GAMING("Movies, Anime & Gaming", isDistractionDefault = true),
    FASHION_LIFESTYLE("Fashion & Lifestyle", isDistractionDefault = true),
}

enum class FilterStrictness(val displayName: String, val description: String) {
    LENIENT("Lenient", "Allows short/unknown captions; acts only on clear off-topic videos."),
    BALANCED("Balanced", "Allows unknown captions; acts on likely off-topic videos."),
    STRICT("Strict", "Requires a positive match in your preferred topics or trusted creators."),
}

enum class FilterActionMode(val displayName: String, val description: String) {
    BANNER_ONLY("Banner", "Subtle top nudge pill; video stays visible."),
    FOCUS_CURTAIN("Curtain", "Covers off-topic video so you don't see it; 1-tap Skip or Watch."),
    AUTO_SKIP_CURTAIN("Auto-Skip", "Shields off-topic video and swipes past it."),
}

data class ClassificationResult(
    val topCategory: ContentCategory?,
    val confidence: Double,
    val categoryScores: Map<ContentCategory, Double>,
    val matchedSignals: List<String>,
)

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

data class UserFilterPreferences(
    val isFilteringEnabled: Boolean = true,
    val overlayEnabled: Boolean = true,
    val actionMode: FilterActionMode = FilterActionMode.FOCUS_CURTAIN,
    val maxConsecutiveAutoSkips: Int = 5,
    val selectedCategories: Set<ContentCategory> = setOf(ContentCategory.TECHNOLOGY),
    val strictness: FilterStrictness = FilterStrictness.BALANCED,
    val allowlistedCreators: Set<String> = emptySet(),
    val blocklistedCreators: Set<String> = emptySet(),
    val customAllowKeywords: Set<String> = emptySet(),
    val customBlockKeywords: Set<String> = emptySet(),
)
