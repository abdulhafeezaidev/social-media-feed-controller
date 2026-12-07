package com.feedcontroller.classifier

import com.feedcontroller.core.model.DwellSignal
import com.feedcontroller.core.model.MasteryLevel
import com.feedcontroller.core.model.MasteryVideo
import kotlin.math.abs

/**
 * On-device Adaptive Dwell-Time & Progression Ranking Engine.
 *
 * Sequences a single-topic vertical stream by:
 * 1. Mastery level progression (Fundamentals -> Applied -> Deep Dive)
 * 2. Real local dwell-time affinity per creator (+boost on deep watch/save, -penalty on <4s skip)
 * 3. Watched-video suppression (never repeats videos you already finished)
 * 4. Creator diversity interleaving (avoids 3+ back-to-back videos from the same channel)
 */
class MasteryFeedRanker {

    fun updateChannelAffinity(currentScore: Double, signal: DwellSignal): Double {
        var delta = when {
            signal.wasMuted -> -10.0
            signal.dwellSeconds >= 25 -> 1.5
            signal.dwellSeconds in 8..24 -> 0.5
            signal.dwellSeconds in 1..4 -> -1.2
            else -> 0.0
        }
        if (signal.wasBookmarked) delta += 2.5
        if (signal.wasBoosted) delta += 3.0
        return (currentScore + delta).coerceIn(-8.0, 12.0)
    }

    fun rank(
        candidates: List<MasteryVideo>,
        preferredLevel: MasteryLevel,
        watchedVideoIds: Set<String>,
        channelAffinities: Map<String, Double>,
        mutedChannelIds: Set<String>,
    ): List<MasteryVideo> {
        if (candidates.isEmpty()) return emptyList()

        val eligible = candidates
            .distinctBy { it.videoId }
            .filter { it.channelId !in mutedChannelIds }

        val unwatched = eligible.filter { it.videoId !in watchedVideoIds }
        val pool = if (unwatched.isNotEmpty()) unwatched else eligible

        val scored = pool.mapIndexed { idx, video ->
            val levelDistance = abs(video.level.order - preferredLevel.order)
            val levelScore = when (levelDistance) {
                0 -> 3.0
                1 -> 1.2
                else -> 0.0
            }

            val affinity = channelAffinities[video.channelId] ?: 0.0
            // Slight recency bonus based on feed order (Atom feeds are newest-first)
            val freshnessScore = (1.5 - (idx * 0.04)).coerceAtLeast(0.0)
            val totalScore = levelScore + affinity + freshnessScore

            val reason = when {
                affinity >= 2.5 -> "High affinity · ${video.level.displayName}"
                levelDistance == 0 -> "${video.level.displayName} match"
                else -> "${video.level.displayName} · ${video.channelName}"
            }

            video.copy(rankScore = totalScore, rankReason = reason)
        }.sortedByDescending { it.rankScore }

        return interleaveForDiversity(scored)
    }

    /**
     * Greedy diversity pass so the vertical feed alternates between creators
     * while preserving top-ranked items first.
     */
    private fun interleaveForDiversity(sorted: List<MasteryVideo>): List<MasteryVideo> {
        if (sorted.size <= 2) return sorted
        val remaining = sorted.toMutableList()
        val result = ArrayList<MasteryVideo>(sorted.size)

        while (remaining.isNotEmpty()) {
            val lastChannel = result.lastOrNull()?.channelId
            val nextIdx = remaining.indexOfFirst { it.channelId != lastChannel }
            val pickIdx = if (nextIdx >= 0) nextIdx else 0
            result.add(remaining.removeAt(pickIdx))
        }
        return result
    }
}
