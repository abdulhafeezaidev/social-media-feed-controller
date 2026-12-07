package com.feedcontroller.accessibility

import com.feedcontroller.core.model.DiagnosticSnapshot
import com.feedcontroller.core.model.FeedPlatform
import com.feedcontroller.core.model.ReelMetadata
import com.feedcontroller.core.model.ScreenContext

/**
 * Common interface for platform-specific short-form feed extractors
 * (Instagram Reels, Facebook Reels, YouTube Shorts).
 */
interface FeedPlatformExtractor {
    val platform: FeedPlatform

    fun extract(
        root: NodeSnapshot,
        extractionTimeMs: Long = 0L,
        capturedAtEpochMs: Long = System.currentTimeMillis(),
    ): InstagramReelsExtractor.ExtractionResult
}

/**
 * Shared safe-tree utilities enforcing privacy laws across all platforms:
 * never inspect invisible, password, editable, or EditText nodes.
 */
internal object SafeTreeHelper {
    val HASHTAG_REGEX = Regex("#[\\p{L}\\p{N}_]+")
    val COUNTER_REGEX = Regex("^[0-9]+(\\.[0-9]+)?[KMBkmb]?$")

    fun collectSafeNodes(node: NodeSnapshot, out: MutableList<NodeSnapshot>, maxNodes: Int = 250) {
        if (out.size >= maxNodes) return
        if (!node.isVisibleToUser) return
        if (node.isPassword || node.isEditable) return
        val cls = node.className?.lowercase().orEmpty()
        if (cls.contains("edittext")) return

        out.add(node)
        for (child in node.children) {
            if (out.size >= maxNodes) break
            collectSafeNodes(child, out, maxNodes)
        }
    }

    fun extractHashtags(text: String): List<String> =
        HASHTAG_REGEX.findAll(text)
            .map { it.value.lowercase() }
            .distinct()
            .toList()

    fun emptyResult(
        platform: FeedPlatform,
        context: ScreenContext,
        nodeCount: Int,
        extractionTimeMs: Long,
        capturedAtEpochMs: Long,
    ): InstagramReelsExtractor.ExtractionResult = InstagramReelsExtractor.ExtractionResult(
        metadata = ReelMetadata(
            creatorHandle = null,
            captionText = null,
            hashtags = emptyList(),
            audioLabel = null,
            isCaptionTruncated = false,
            screenContext = context,
            extractionTimeMs = extractionTimeMs,
            capturedAtEpochMs = capturedAtEpochMs,
            platform = platform,
        ),
        nodeCountVisited = nodeCount,
    )
}

/**
 * Extractor for Facebook Reels (com.facebook.katana / com.facebook.lite).
 * Excludes Messenger/chat threads, comments sheets, and all editable/password inputs.
 */
class FacebookReelsExtractor(
    private val maxNodesToVisit: Int = 250,
) : FeedPlatformExtractor {
    override val platform: FeedPlatform = FeedPlatform.FACEBOOK_REELS

    override fun extract(
        root: NodeSnapshot,
        extractionTimeMs: Long,
        capturedAtEpochMs: Long,
    ): InstagramReelsExtractor.ExtractionResult {
        val flattened = ArrayList<NodeSnapshot>(64)
        SafeTreeHelper.collectSafeNodes(root, flattened, maxNodesToVisit)

        val screenContext = detectScreenContext(flattened)
        if (screenContext != ScreenContext.REELS_FEED) {
            return SafeTreeHelper.emptyResult(platform, screenContext, flattened.size, extractionTimeMs, capturedAtEpochMs)
        }

        var creatorHandle: String? = null
        var audioLabel: String? = null
        val captionCandidates = mutableListOf<String>()

        for (node in flattened) {
            val id = node.viewIdResourceName?.lowercase().orEmpty()
            val text = node.text?.trim()?.takeIf { it.isNotEmpty() }
            val desc = node.contentDescription?.trim()?.takeIf { it.isNotEmpty() }

            if (creatorHandle == null) {
                creatorHandle = extractCreator(id, text, desc)
            }
            if (audioLabel == null && (id.contains("audio") || text?.lowercase()?.contains("original audio") == true)) {
                audioLabel = text ?: desc
            }
            val candidate = text ?: if (id.contains("caption") || id.contains("description")) desc else null
            if (candidate != null && isLikelyCaption(id, candidate)) {
                captionCandidates.add(candidate)
            }
        }

        val bestCaption = captionCandidates.maxByOrNull { it.length }
        val hashtags = bestCaption?.let { SafeTreeHelper.extractHashtags(it) } ?: emptyList()
        val isTruncated = bestCaption?.let {
            it.endsWith("...") || it.endsWith("…") || it.lowercase().endsWith("see more")
        } ?: false

        return InstagramReelsExtractor.ExtractionResult(
            metadata = ReelMetadata(
                creatorHandle = creatorHandle,
                captionText = bestCaption,
                hashtags = hashtags,
                audioLabel = audioLabel,
                isCaptionTruncated = isTruncated,
                screenContext = ScreenContext.REELS_FEED,
                extractionTimeMs = extractionTimeMs,
                capturedAtEpochMs = capturedAtEpochMs,
                platform = platform,
            ),
            nodeCountVisited = flattened.size,
        )
    }

    private fun detectScreenContext(nodes: List<NodeSnapshot>): ScreenContext {
        var hasMessages = false
        var hasComments = false
        var hasReels = false

        for (node in nodes) {
            val id = node.viewIdResourceName?.lowercase().orEmpty()
            val text = node.text?.lowercase().orEmpty()
            val desc = node.contentDescription?.lowercase().orEmpty()

            if (id.contains("messenger") || id.contains("inbox") || id.contains("chat_thread") ||
                desc.contains("send message") || text == "chats"
            ) {
                hasMessages = true
            }
            if (id.contains("comment_composer") || id.contains("comments_sheet") ||
                text == "comments" || desc.startsWith("write a comment")
            ) {
                hasComments = true
            }
            if (id.contains("fb_shorts") || id.contains("reels_viewer") || id.contains("reel_") ||
                desc.contains("reel") || text == "reels" || desc.contains("original audio")
            ) {
                hasReels = true
            }
        }

        return when {
            hasMessages -> ScreenContext.DIRECT_MESSAGES
            hasComments -> ScreenContext.COMMENTS_SHEET
            hasReels -> ScreenContext.REELS_FEED
            nodes.isEmpty() -> ScreenContext.UNKNOWN
            else -> ScreenContext.PROFILE_OR_OTHER
        }
    }

    private fun extractCreator(id: String, text: String?, desc: String?): String? {
        if (id.contains("author") || id.contains("actor") || id.contains("profile_name")) {
            val raw = (text ?: desc)?.trim()
            if (!raw.isNullOrBlank()) {
                val handle = raw.replace(" ", "").lowercase()
                return if (handle.startsWith("@")) handle else "@$handle"
            }
        }
        return null
    }

    private fun isLikelyCaption(id: String, text: String): Boolean {
        if (id.contains("caption") || id.contains("description") || id.contains("message_text")) return true
        if (text.length < 12 && !text.contains("#")) return false
        val lower = text.lowercase()
        if (lower in IGNORED_LABELS || SafeTreeHelper.COUNTER_REGEX.matches(text)) return false
        return true
    }

    companion object {
        private val IGNORED_LABELS = setOf(
            "reels", "follow", "following", "like", "comment", "share", "send", "see more", "sponsored",
        )
    }
}

/**
 * Extractor for YouTube Shorts (com.google.android.youtube).
 * Excludes comments sheets, search, and all editable/password inputs.
 */
class YouTubeShortsExtractor(
    private val maxNodesToVisit: Int = 250,
) : FeedPlatformExtractor {
    override val platform: FeedPlatform = FeedPlatform.YOUTUBE_SHORTS

    override fun extract(
        root: NodeSnapshot,
        extractionTimeMs: Long,
        capturedAtEpochMs: Long,
    ): InstagramReelsExtractor.ExtractionResult {
        val flattened = ArrayList<NodeSnapshot>(64)
        SafeTreeHelper.collectSafeNodes(root, flattened, maxNodesToVisit)

        val screenContext = detectScreenContext(flattened)
        if (screenContext != ScreenContext.REELS_FEED) {
            return SafeTreeHelper.emptyResult(platform, screenContext, flattened.size, extractionTimeMs, capturedAtEpochMs)
        }

        var creatorHandle: String? = null
        var audioLabel: String? = null
        val captionCandidates = mutableListOf<String>()

        for (node in flattened) {
            val id = node.viewIdResourceName?.lowercase().orEmpty()
            val text = node.text?.trim()?.takeIf { it.isNotEmpty() }
            val desc = node.contentDescription?.trim()?.takeIf { it.isNotEmpty() }

            if (creatorHandle == null) {
                creatorHandle = extractChannelHandle(id, text, desc)
            }
            if (audioLabel == null && (id.contains("pivot_button") || id.contains("sound") || desc?.lowercase()?.contains("sound") == true)) {
                audioLabel = text ?: desc
            }
            val candidate = text ?: if (id.contains("reel_main_title") || id.contains("shorts_title")) desc else null
            if (candidate != null && isLikelyShortsTitle(id, candidate)) {
                captionCandidates.add(candidate)
            }
        }

        val bestCaption = captionCandidates.maxByOrNull { it.length }
        val hashtags = bestCaption?.let { SafeTreeHelper.extractHashtags(it) } ?: emptyList()

        return InstagramReelsExtractor.ExtractionResult(
            metadata = ReelMetadata(
                creatorHandle = creatorHandle,
                captionText = bestCaption,
                hashtags = hashtags,
                audioLabel = audioLabel,
                isCaptionTruncated = bestCaption?.endsWith("...") == true || bestCaption?.endsWith("…") == true,
                screenContext = ScreenContext.REELS_FEED,
                extractionTimeMs = extractionTimeMs,
                capturedAtEpochMs = capturedAtEpochMs,
                platform = platform,
            ),
            nodeCountVisited = flattened.size,
        )
    }

    private fun detectScreenContext(nodes: List<NodeSnapshot>): ScreenContext {
        var hasComments = false
        var hasShorts = false

        for (node in nodes) {
            val id = node.viewIdResourceName?.lowercase().orEmpty()
            val text = node.text?.lowercase().orEmpty()
            val desc = node.contentDescription?.lowercase().orEmpty()

            if (id.contains("comment_composer") || id.contains("comments_entry") && text == "comments" ||
                text == "comments" || desc.startsWith("add a comment")
            ) {
                hasComments = true
            }
            if (id.contains("reel_player") || id.contains("reel_recycler") ||
                id.contains("reel_main_title") || id.contains("reel_channel_bar") ||
                id.contains("shorts_player") || desc.contains("remix") || text == "shorts"
            ) {
                hasShorts = true
            }
        }

        return when {
            hasComments -> ScreenContext.COMMENTS_SHEET
            hasShorts -> ScreenContext.REELS_FEED
            nodes.isEmpty() -> ScreenContext.UNKNOWN
            else -> ScreenContext.PROFILE_OR_OTHER
        }
    }

    private fun extractChannelHandle(id: String, text: String?, desc: String?): String? {
        if (id.contains("channel") || id.contains("reel_channel")) {
            val raw = (text ?: desc)?.trim()
            if (!raw.isNullOrBlank()) {
                val handle = raw.substringBefore(" ").trim()
                return if (handle.startsWith("@")) handle.lowercase() else "@${handle.lowercase()}"
            }
        }
        if (text != null && text.startsWith("@") && !text.contains(" ")) {
            return text.lowercase()
        }
        return null
    }

    private fun isLikelyShortsTitle(id: String, text: String): Boolean {
        if (id.contains("reel_main_title") || id.contains("shorts_title") || id.contains("title")) return true
        if (text.startsWith("@") && !text.contains(" ")) return false
        if (text.length < 10 && !text.contains("#")) return false
        val lower = text.lowercase()
        if (lower in IGNORED_LABELS || SafeTreeHelper.COUNTER_REGEX.matches(text)) return false
        return true
    }

    companion object {
        private val IGNORED_LABELS = setOf(
            "shorts", "subscribe", "subscribed", "like", "dislike", "comment", "share", "remix",
        )
    }
}

/**
 * Maps supported Android package names to their dedicated platform extractor.
 */
class PlatformExtractorRegistry(
    private val instagramExtractor: FeedPlatformExtractor = InstagramReelsExtractor(),
    private val facebookExtractor: FeedPlatformExtractor = FacebookReelsExtractor(),
    private val youtubeExtractor: FeedPlatformExtractor = YouTubeShortsExtractor(),
) {
    fun forPackage(packageName: String?): FeedPlatformExtractor? =
        when (FeedPlatform.fromPackageName(packageName)) {
            FeedPlatform.INSTAGRAM_REELS -> instagramExtractor
            FeedPlatform.FACEBOOK_REELS -> facebookExtractor
            FeedPlatform.YOUTUBE_SHORTS -> youtubeExtractor
            null -> null
        }
}
