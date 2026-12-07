package com.feedcontroller.classifier

import com.feedcontroller.core.model.ClassificationResult
import com.feedcontroller.core.model.ContentCategory
import com.feedcontroller.core.model.ReelMetadata

/**
 * Deterministic, ultra-fast (< 5ms) local text classifier.
 * Combines:
 *  - Weighted unigram & bigram lexicon matching on caption + audio label
 *  - 2.5x boost for explicit #hashtags
 *  - Normalized confidence score in [0.0, 1.0] with explainable matchedSignals
 */
class LocalTopicClassifier(
    private val lexicon: Map<ContentCategory, Map<String, Double>> = CategoryLexicon.weightsByCategory,
) {
    fun classify(metadata: ReelMetadata): ClassificationResult {
        val rawCaption = metadata.captionText.orEmpty()
        val rawAudio = metadata.audioLabel.orEmpty()
        val normalizedText = normalize("$rawCaption $rawAudio")
        val tokens = tokenize(normalizedText) - CategoryLexicon.STOP_WORDS
        val bigrams = buildBigrams(tokens)
        val hashtagTerms = metadata.hashtags
            .map { it.removePrefix("#").lowercase().trim() }
            .filter { it.isNotEmpty() && it !in CategoryLexicon.STOP_WORDS }
            .toSet()

        if (tokens.isEmpty() && hashtagTerms.isEmpty()) {
            return ClassificationResult(
                topCategory = null,
                confidence = 0.0,
                categoryScores = emptyMap(),
                matchedSignals = emptyList(),
            )
        }

        val scores = LinkedHashMap<ContentCategory, Double>()
        val signalsByCategory = LinkedHashMap<ContentCategory, MutableList<String>>()

        for ((category, termWeights) in lexicon) {
            var score = 0.0
            val matched = mutableListOf<String>()

            for ((term, weight) in termWeights) {
                if (term.contains(' ')) {
                    if (term in bigrams || normalizedText.contains(term)) {
                        score += weight * PHRASE_MULTIPLIER
                        matched.add(term)
                    }
                } else {
                    val inHashtags = term in hashtagTerms
                    val inTokens = term in tokens
                    if (inHashtags) {
                        score += weight * HASHTAG_MULTIPLIER
                        matched.add("#$term")
                    } else if (inTokens) {
                        score += weight
                        matched.add(term)
                    }
                }
            }

            if (score > 0.0) {
                scores[category] = score
                signalsByCategory[category] = matched
            }
        }

        if (scores.isEmpty()) {
            return ClassificationResult(
                topCategory = null,
                confidence = 0.0,
                categoryScores = emptyMap(),
                matchedSignals = emptyList(),
            )
        }

        val sorted = scores.entries.sortedByDescending { it.value }
        val top = sorted.first()
        val totalScore = scores.values.sum()

        // Blend relative dominance with absolute evidence strength so a single weak word
        // doesn't produce 100% confidence.
        val dominance = top.value / totalScore
        val strength = (top.value / SATURATION_SCORE).coerceIn(0.0, 1.0)
        val confidence = ((dominance * 0.55) + (strength * 0.45)).coerceIn(0.0, 1.0)

        return ClassificationResult(
            topCategory = top.key,
            confidence = confidence,
            categoryScores = scores,
            matchedSignals = signalsByCategory[top.key].orEmpty().distinct().take(6),
        )
    }

    internal fun normalize(input: String): String =
        input.lowercase()
            .replace(NON_ALNUM_REGEX, " ")
            .replace(MULTI_SPACE_REGEX, " ")
            .trim()

    internal fun tokenize(normalized: String): Set<String> =
        if (normalized.isBlank()) emptySet() else normalized.split(' ').toSet()

    internal fun buildBigrams(tokens: Set<String>): Set<String> {
        if (tokens.size < 2) return emptySet()
        val list = tokens.toList()
        val result = HashSet<String>(list.size)
        for (i in 0 until list.size - 1) {
            result.add("${list[i]} ${list[i + 1]}")
        }
        return result
    }

    companion object {
        private const val HASHTAG_MULTIPLIER = 2.5
        private const val PHRASE_MULTIPLIER = 1.4
        private const val SATURATION_SCORE = 8.0
        private val NON_ALNUM_REGEX = Regex("[^\\p{L}\\p{N}&]+")
        private val MULTI_SPACE_REGEX = Regex("\\s+")
    }
}
