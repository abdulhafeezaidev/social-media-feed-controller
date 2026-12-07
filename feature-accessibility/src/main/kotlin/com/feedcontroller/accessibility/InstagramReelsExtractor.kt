package com.feedcontroller.accessibility

import com.feedcontroller.core.model.DiagnosticSnapshot
import com.feedcontroller.core.model.FeedPlatform
import com.feedcontroller.core.model.ReelMetadata
import com.feedcontroller.core.model.ScreenContext

/**
 * Pure-Kotlin, read-only extractor for Instagram Reels accessibility trees.
 *
 * Privacy guarantees:
 * 1. Immediately drops any node marked password or editable (EditText).
 * 2. Detects Direct Messages and Comments sheets and refuses to extract text from them.
 * 3. Produces anonymized DiagnosticSnapshot metrics for Experiment D without storing raw captions.
 */
class InstagramReelsExtractor(
    private val maxNodesToVisit: Int = 250,
) : FeedPlatformExtractor {
    override val platform: FeedPlatform = FeedPlatform.INSTAGRAM_REELS

    data class ExtractionResult(
        val metadata: ReelMetadata,
        val nodeCountVisited: Int,
    ) {
        fun toDiagnosticSnapshot(id: Long): DiagnosticSnapshot = DiagnosticSnapshot(
            id = id,
            screenContext = metadata.screenContext,
            creatorDetected = !metadata.creatorHandle.isNullOrBlank(),
            captionDetected = !metadata.captionText.isNullOrBlank(),
            captionCharCount = metadata.captionText?.length ?: 0,
            hashtagCount = metadata.hashtags.size,
            isCaptionTruncated = metadata.isCaptionTruncated,
            audioLabelDetected = !metadata.audioLabel.isNullOrBlank(),
            nodeCountVisited = nodeCountVisited,
            extractionTimeMs = metadata.extractionTimeMs,
            capturedAtEpochMs = metadata.capturedAtEpochMs,
            platform = metadata.platform,
        )
    }

    override fun extract(
        root: NodeSnapshot,
        extractionTimeMs: Long,
        capturedAtEpochMs: Long,
    ): ExtractionResult {
        val flattened = ArrayList<NodeSnapshot>(64)
        collectSafeNodes(root, flattened)

        val screenContext = detectScreenContext(flattened)
        if (screenContext != ScreenContext.REELS_FEED) {
            return ExtractionResult(
                metadata = ReelMetadata(
                    creatorHandle = null,
                    captionText = null,
                    hashtags = emptyList(),
                    audioLabel = null,
                    isCaptionTruncated = false,
                    screenContext = screenContext,
                    extractionTimeMs = extractionTimeMs,
                    capturedAtEpochMs = capturedAtEpochMs,
                ),
                nodeCountVisited = flattened.size,
            )
        }

        var creatorHandle: String? = null
        var audioLabel: String? = null
        val captionCandidates = mutableListOf<String>()

        for (node in flattened) {
            val viewId = node.viewIdResourceName?.lowercase().orEmpty()
            val text = node.text?.trim()?.takeIf { it.isNotEmpty() }
            val desc = node.contentDescription?.trim()?.takeIf { it.isNotEmpty() }

            // 1. Creator handle heuristics
            if (creatorHandle == null) {
                creatorHandle = extractCreatorHandle(viewId, text, desc)
            }

            // 2. Audio label heuristics
            if (audioLabel == null) {
                audioLabel = extractAudioLabel(viewId, text, desc)
            }

            // 3. Caption / hashtag candidates (exclude pure UI chrome labels)
            if (text != null && isLikelyCaptionNode(viewId, text)) {
                captionCandidates.add(text)
            } else if (desc != null && viewId.contains("caption")) {
                captionCandidates.add(desc)
            }
        }

        val bestCaption = captionCandidates.maxByOrNull { it.length }
        val hashtags = bestCaption?.let { extractHashtags(it) } ?: emptyList()
        val isTruncated = bestCaption?.let { caption ->
            caption.endsWith("...") ||
                caption.endsWith("…") ||
                caption.lowercase().endsWith("more")
        } ?: false

        return ExtractionResult(
            metadata = ReelMetadata(
                creatorHandle = creatorHandle,
                captionText = bestCaption,
                hashtags = hashtags,
                audioLabel = audioLabel,
                isCaptionTruncated = isTruncated,
                screenContext = ScreenContext.REELS_FEED,
                extractionTimeMs = extractionTimeMs,
                capturedAtEpochMs = capturedAtEpochMs,
            ),
            nodeCountVisited = flattened.size,
        )
    }

    private fun collectSafeNodes(node: NodeSnapshot, out: MutableList<NodeSnapshot>) {
        if (out.size >= maxNodesToVisit) return
        if (!node.isVisibleToUser) return
        // Hard privacy rule: never inspect passwords or editable text inputs
        if (node.isPassword || node.isEditable) return
        val cls = node.className?.lowercase().orEmpty()
        if (cls.contains("edittext")) return

        out.add(node)
        for (child in node.children) {
            if (out.size >= maxNodesToVisit) break
            collectSafeNodes(child, out)
        }
    }

    private fun detectScreenContext(nodes: List<NodeSnapshot>): ScreenContext {
        var hasDirectSignals = false
        var hasCommentsSignals = false
        var hasReelsSignals = false

        for (node in nodes) {
            val id = node.viewIdResourceName?.lowercase().orEmpty()
            val text = node.text?.lowercase().orEmpty()
            val desc = node.contentDescription?.lowercase().orEmpty()

            // Direct Messages guard (highest priority exclusion)
            if (id.contains("direct_") ||
                id.contains("message_list") ||
                id.contains("thread_title") ||
                desc.contains("send message") ||
                text == "messages" ||
                text == "message..."
            ) {
                hasDirectSignals = true
            }

            // Comments bottom sheet guard
            if (id.contains("comment_composer") ||
                id.contains("comments_list") ||
                text == "comments" ||
                desc.startsWith("add a comment")
            ) {
                hasCommentsSignals = true
            }

            // Reels feed signals (Instagram uses "clips" internally for Reels)
            if (id.contains("clips_") ||
                id.contains("reel_") ||
                desc.contains("reel by") ||
                desc.contains("original audio") ||
                text == "reels"
            ) {
                hasReelsSignals = true
            }
        }

        return when {
            hasDirectSignals -> ScreenContext.DIRECT_MESSAGES
            hasCommentsSignals -> ScreenContext.COMMENTS_SHEET
            hasReelsSignals -> ScreenContext.REELS_FEED
            nodes.isEmpty() -> ScreenContext.UNKNOWN
            else -> ScreenContext.PROFILE_OR_OTHER
        }
    }

    private fun extractCreatorHandle(viewId: String, text: String?, desc: String?): String? {
        if (viewId.contains("username") || viewId.contains("author") || viewId.contains("profile_name")) {
            val candidate = text ?: desc
            if (!candidate.isNullOrBlank() && !candidate.contains(" ")) {
                return if (candidate.startsWith("@")) candidate else "@$candidate"
            }
        }
        if (desc != null && desc.lowercase().startsWith("reel by ")) {
            val handle = desc.substringAfter("Reel by ", "").substringBefore(" ").trim()
            if (handle.isNotBlank()) return if (handle.startsWith("@")) handle else "@$handle"
        }
        return null
    }

    private fun extractAudioLabel(viewId: String, text: String?, desc: String?): String? {
        if (viewId.contains("audio") || viewId.contains("music")) {
            return text ?: desc
        }
        if (text != null && text.lowercase().contains("original audio")) {
            return text
        }
        return null
    }

    private fun isLikelyCaptionNode(viewId: String, text: String): Boolean {
        if (viewId.contains("caption") || viewId.contains("description")) return true
        // Exclude short UI action counters & chrome buttons (e.g., "Follow", "12.4K", "Reels")
        if (text.length < 12 && !text.contains("#")) return false
        val lower = text.lowercase()
        if (lower in IGNORED_CHROME_LABELS) return false
        if (COUNTER_REGEX.matches(text)) return false
        return true
    }

    private fun extractHashtags(caption: String): List<String> =
        HASHTAG_REGEX.findAll(caption)
            .map { it.value.lowercase() }
            .distinct()
            .toList()

    companion object {
        private val HASHTAG_REGEX = Regex("#[\\p{L}\\p{N}_]+")
        private val COUNTER_REGEX = Regex("^[0-9]+(\\.[0-9]+)?[KMBkmb]?$")
        private val IGNORED_CHROME_LABELS = setOf(
            "reels", "follow", "following", "like", "comment", "share", "more", "sponsored",
        )
    }
}
