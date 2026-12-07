package com.feedcontroller.classifier

import com.feedcontroller.core.model.FilterDecision
import com.feedcontroller.core.model.FilterDecisionType
import com.feedcontroller.core.model.FilterStrictness
import com.feedcontroller.core.model.ReelMetadata
import com.feedcontroller.core.model.ScreenContext
import com.feedcontroller.core.model.UserFilterPreferences

/**
 * Combines Creator Memory, custom user keywords, LocalTopicClassifier output,
 * and FilterStrictness into an explainable FilterDecision.
 *
 * v0.4.0 High-Precision Improvements:
 * - Benefit-of-the-doubt: if a video scores strongly in a preferred category alongside
 *   an unselected category (e.g. a funny programming video), allow it in Lenient/Balanced modes.
 * - Includes matchedSignals in every decision reason for full transparency.
 */
class FilterPolicyEngine(
    private val classifier: LocalTopicClassifier = LocalTopicClassifier(),
) {
    fun evaluate(
        metadata: ReelMetadata,
        preferences: UserFilterPreferences,
    ): FilterDecision {
        if (metadata.screenContext != ScreenContext.REELS_FEED) {
            return FilterDecision(
                type = FilterDecisionType.IGNORE_NON_REEL,
                classification = null,
                reason = "Ignored non-Reels screen (${metadata.screenContext})",
                creatorHandle = null,
            )
        }

        if (!preferences.isFilteringEnabled) {
            return FilterDecision(
                type = FilterDecisionType.ALLOW,
                classification = null,
                reason = "Filtering is paused",
                creatorHandle = metadata.creatorHandle,
            )
        }

        val normalizedCreator = normalizeHandle(metadata.creatorHandle)

        // 1. Creator Memory takes highest precedence (solves short/empty caption videos)
        if (normalizedCreator != null) {
            if (preferences.allowlistedCreators.any { normalizeHandle(it) == normalizedCreator }) {
                return FilterDecision(
                    type = FilterDecisionType.ALLOW,
                    classification = null,
                    reason = "Trusted creator ($normalizedCreator)",
                    creatorHandle = normalizedCreator,
                    isCreatorRuleApplied = true,
                )
            }
            if (preferences.blocklistedCreators.any { normalizeHandle(it) == normalizedCreator }) {
                return FilterDecision(
                    type = FilterDecisionType.NUDGE_OFF_TOPIC,
                    classification = null,
                    reason = "Muted creator ($normalizedCreator)",
                    creatorHandle = normalizedCreator,
                    isCreatorRuleApplied = true,
                )
            }
        }

        // 2. Custom user keywords
        val combinedText = buildString {
            append(metadata.captionText.orEmpty().lowercase())
            append(' ')
            append(metadata.hashtags.joinToString(" ").lowercase())
            append(' ')
            append(metadata.audioLabel.orEmpty().lowercase())
        }

        val matchedBlockKeyword = preferences.customBlockKeywords
            .map { it.trim().lowercase() }
            .firstOrNull { it.isNotEmpty() && combinedText.contains(it) }
        if (matchedBlockKeyword != null) {
            return FilterDecision(
                type = FilterDecisionType.NUDGE_OFF_TOPIC,
                classification = null,
                reason = "Blocked keyword: \"$matchedBlockKeyword\"",
                creatorHandle = normalizedCreator,
            )
        }

        val matchedAllowKeyword = preferences.customAllowKeywords
            .map { it.trim().lowercase() }
            .firstOrNull { it.isNotEmpty() && combinedText.contains(it) }
        if (matchedAllowKeyword != null) {
            return FilterDecision(
                type = FilterDecisionType.ALLOW,
                classification = null,
                reason = "Preferred keyword: \"$matchedAllowKeyword\"",
                creatorHandle = normalizedCreator,
            )
        }

        // 3. Topic classification
        val classification = classifier.classify(metadata)
        val topCategory = classification.topCategory
        val signalsSuffix = classification.matchedSignals
            .take(3)
            .takeIf { it.isNotEmpty() }
            ?.joinToString(", ")
            ?.let { " · $it" }
            .orEmpty()

        if (preferences.selectedCategories.isEmpty()) {
            return FilterDecision(
                type = FilterDecisionType.ALLOW,
                classification = classification,
                reason = "No preferred categories selected",
                creatorHandle = normalizedCreator,
            )
        }

        // Direct preferred category match
        if (topCategory != null && topCategory in preferences.selectedCategories) {
            val minMatchConfidence = when (preferences.strictness) {
                FilterStrictness.STRICT -> STRICT_MATCH_THRESHOLD
                FilterStrictness.BALANCED -> 0.20
                FilterStrictness.LENIENT -> 0.15
            }
            if (classification.confidence >= minMatchConfidence) {
                return FilterDecision(
                    type = FilterDecisionType.ALLOW,
                    classification = classification,
                    reason = "Matches ${topCategory.displayName} (${(classification.confidence * 100).toInt()}%)$signalsSuffix",
                    creatorHandle = normalizedCreator,
                )
            }
        }

        // Benefit-of-the-doubt in Lenient/Balanced: if a preferred category also scored strongly
        // (e.g., an entertaining programming reel), allow it rather than false-skipping.
        if (preferences.strictness != FilterStrictness.STRICT && topCategory != null) {
            val topScore = classification.categoryScores[topCategory] ?: 0.0
            val bestPreferred = classification.categoryScores
                .filterKeys { it in preferences.selectedCategories }
                .maxByOrNull { it.value }
            if (bestPreferred != null && topScore > 0.0 && bestPreferred.value >= topScore * 0.45) {
                return FilterDecision(
                    type = FilterDecisionType.ALLOW,
                    classification = classification,
                    reason = "Contains ${bestPreferred.key.displayName}$signalsSuffix",
                    creatorHandle = normalizedCreator,
                )
            }
        }

        // Off-topic or unclear caption handling per strictness mode
        return when (preferences.strictness) {
            FilterStrictness.LENIENT -> {
                if (topCategory != null && classification.confidence >= LENIENT_OFF_TOPIC_THRESHOLD) {
                    FilterDecision(
                        type = FilterDecisionType.NUDGE_OFF_TOPIC,
                        classification = classification,
                        reason = "Off-topic: ${topCategory.displayName} (${(classification.confidence * 100).toInt()}%)$signalsSuffix",
                        creatorHandle = normalizedCreator,
                    )
                } else {
                    FilterDecision(
                        type = FilterDecisionType.ALLOW,
                        classification = classification,
                        reason = "Allowed (Lenient: no clear distraction signal)",
                        creatorHandle = normalizedCreator,
                    )
                }
            }

            FilterStrictness.BALANCED -> {
                if (topCategory != null && classification.confidence >= BALANCED_OFF_TOPIC_THRESHOLD) {
                    FilterDecision(
                        type = FilterDecisionType.NUDGE_OFF_TOPIC,
                        classification = classification,
                        reason = "Off-topic: ${topCategory.displayName} (${(classification.confidence * 100).toInt()}%)$signalsSuffix",
                        creatorHandle = normalizedCreator,
                    )
                } else {
                    FilterDecision(
                        type = FilterDecisionType.ALLOW,
                        classification = classification,
                        reason = "Allowed (Balanced: unclear/short caption)",
                        creatorHandle = normalizedCreator,
                    )
                }
            }

            FilterStrictness.STRICT -> {
                val label = topCategory?.displayName ?: "Unclassified"
                FilterDecision(
                    type = FilterDecisionType.NUDGE_OFF_TOPIC,
                    classification = classification,
                    reason = "Strict mode: $label$signalsSuffix",
                    creatorHandle = normalizedCreator,
                )
            }
        }
    }

    private fun normalizeHandle(handle: String?): String? {
        val cleaned = handle?.trim()?.lowercase()?.takeIf { it.isNotEmpty() } ?: return null
        return if (cleaned.startsWith("@")) cleaned else "@$cleaned"
    }

    companion object {
        private const val LENIENT_OFF_TOPIC_THRESHOLD = 0.60
        private const val BALANCED_OFF_TOPIC_THRESHOLD = 0.45
        private const val STRICT_MATCH_THRESHOLD = 0.30
    }
}
