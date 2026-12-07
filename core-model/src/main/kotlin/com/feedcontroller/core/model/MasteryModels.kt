package com.feedcontroller.core.model

/**
 * Curated Mastery Track with vetted, high-signal YouTube channels (zero clickbait, zero API key required).
 */
data class MasteryChannel(
    val channelId: String,
    val name: String,
    val tier: MasteryLevel,
)

enum class MasteryLevel(val displayName: String, val order: Int) {
    FUNDAMENTALS("Fundamentals", 0),
    APPLIED("Applied", 1),
    DEEP_DIVE("Deep Dive", 2),
}

enum class MasteryTrack(
    val displayName: String,
    val tagline: String,
    val accentHex: Long,
    val channels: List<MasteryChannel>,
) {
    AI_ENGINEERING(
        displayName = "AI Engineering",
        tagline = "LLMs, neural nets & applied AI",
        accentHex = 0xFF7C6BFF,
        channels = listOf(
            MasteryChannel("UCXUPKJO5MZQN11PqgIvyuvQ", "Andrej Karpathy", MasteryLevel.DEEP_DIVE),
            MasteryChannel("UCYO_jab_esuFRV4b17AJtAw", "3Blue1Brown", MasteryLevel.FUNDAMENTALS),
            MasteryChannel("UCbfYPyITQ-7l4upoX8nvctg", "Two Minute Papers", MasteryLevel.APPLIED),
            MasteryChannel("UCsBjURrPoezykLs9EqgamOA", "Fireship", MasteryLevel.FUNDAMENTALS),
        ),
    ),
    ANDROID_KOTLIN(
        displayName = "Android & Kotlin",
        tagline = "Compose, architecture & internals",
        accentHex = 0xFF22D3A6,
        channels = listOf(
            MasteryChannel("UCKNTZMRHPLXfqlbdOI7mCKg", "Philipp Lackner", MasteryLevel.APPLIED),
            MasteryChannel("UCVHFbqXqoYvEWM1Ddxl0QDg", "Android Developers", MasteryLevel.DEEP_DIVE),
            MasteryChannel("UCP7uiEZjakri4DijhuezefQ", "Kotlin by JetBrains", MasteryLevel.FUNDAMENTALS),
        ),
    ),
    SYSTEM_DESIGN(
        displayName = "System Design",
        tagline = "Distributed systems, databases & scale",
        accentHex = 0xFF38BDF8,
        channels = listOf(
            MasteryChannel("UCZgt6AzoyjslHTC9dz0UoTw", "ByteByteGo", MasteryLevel.FUNDAMENTALS),
            MasteryChannel("UC_mYaQAE6-71rjSN6CeCA-g", "Hussein Nasser", MasteryLevel.DEEP_DIVE),
            MasteryChannel("UC9-y-6csu5WGm29I7JiwpnA", "Computerphile", MasteryLevel.APPLIED),
        ),
    ),
    SCIENCE_SPACE(
        displayName = "Science & Space",
        tagline = "Physics, cosmos & deep curiosity",
        accentHex = 0xFFF59E0B,
        channels = listOf(
            MasteryChannel("UCHnyfMqiRRG1u-2MsSQLbXA", "Veritasium", MasteryLevel.APPLIED),
            MasteryChannel("UCsXVk37bltHxD1rDPwtNM8Q", "Kurzgesagt", MasteryLevel.FUNDAMENTALS),
            MasteryChannel("UC7_gcs09iThXybpVgjHZ_7g", "PBS Space Time", MasteryLevel.DEEP_DIVE),
        ),
    ),
    STARTUPS_BUSINESS(
        displayName = "Startups & Strategy",
        tagline = "Founders, product & distribution",
        accentHex = 0xFFFB7185,
        channels = listOf(
            MasteryChannel("UCcefcZRL2oaA_uBNeo5UOWg", "Y Combinator", MasteryLevel.APPLIED),
            MasteryChannel("UC7cs8q-gJRlGwj4A8OmCmXg", "Alex The Analyst", MasteryLevel.FUNDAMENTALS),
            MasteryChannel("UC4QZ_LsYcvcq7qOsOhpAX4A", "ColdFusion", MasteryLevel.DEEP_DIVE),
        ),
    ),
    ISLAMIC_KNOWLEDGE(
        displayName = "Islamic Knowledge",
        tagline = "Seerah, Quran & timeless wisdom",
        accentHex = 0xFF34D399,
        channels = listOf(
            MasteryChannel("UC3vHW2h22WE-pNi5WyoLDxg", "Yaqeen Institute", MasteryLevel.APPLIED),
            MasteryChannel("UCW412S0S21lX9d7q2v4J0gA", "Bayyinah Institute", MasteryLevel.DEEP_DIVE),
            MasteryChannel("UCkR9x4aG9mG8sS1qY9v8g2A", "Mufti Menk", MasteryLevel.FUNDAMENTALS),
        ),
    ),
}

/**
 * Native video item inside the VerticalPager Mastery Feed.
 */
data class MasteryVideo(
    val videoId: String,
    val title: String,
    val channelId: String,
    val channelName: String,
    val track: MasteryTrack,
    val level: MasteryLevel,
    val publishedAtIso: String,
    val thumbnailUrl: String,
    val rankReason: String = "Curated for your track",
    val rankScore: Double = 0.0,
)

/**
 * Saved user insight / concept bookmark from a video.
 */
data class SavedInsight(
    val id: String,
    val videoId: String,
    val videoTitle: String,
    val channelName: String,
    val trackName: String,
    val note: String,
    val savedAtEpochMs: Long,
)

/**
 * Behavioral dwell-time telemetry stored 100% locally on-device.
 */
data class DwellSignal(
    val videoId: String,
    val channelId: String,
    val dwellSeconds: Int,
    val wasBookmarked: Boolean = false,
    val wasBoosted: Boolean = false,
    val wasMuted: Boolean = false,
)

/**
 * Local mastery progress and dopamine-sync behavioral metrics.
 */
data class MasteryStats(
    val totalFocusSeconds: Long = 0L,
    val videosCompleted: Long = 0L,
    val videosQuickSkipped: Long = 0L,
    val insightsSaved: Long = 0L,
    val redirectsSaved: Long = 0L,
) {
    val focusMinutes: Long get() = totalFocusSeconds / 60L
    val completionRatePercent: Int
        get() {
            val total = videosCompleted + videosQuickSkipped
            return if (total == 0L) 0 else ((videosCompleted * 100L) / total).toInt()
        }
}
