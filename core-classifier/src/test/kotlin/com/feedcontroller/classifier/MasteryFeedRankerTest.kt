package com.feedcontroller.classifier

import com.feedcontroller.core.model.DwellSignal
import com.feedcontroller.core.model.MasteryLevel
import com.feedcontroller.core.model.MasteryTrack
import com.feedcontroller.core.model.MasteryVideo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MasteryFeedRankerTest {

    private val ranker = MasteryFeedRanker()

    private fun video(id: String, channel: String, level: MasteryLevel) = MasteryVideo(
        videoId = id,
        title = "Video $id",
        channelId = channel,
        channelName = channel,
        track = MasteryTrack.AI_ENGINEERING,
        level = level,
        publishedAtIso = "2026-12-01T00:00:00Z",
        thumbnailUrl = "https://i.ytimg.com/vi/$id/hqdefault.jpg",
    )

    @Test
    fun `prioritizes preferred level, suppresses watched and muted, and interleaves creators`() {
        val candidates = listOf(
            video("v1", "chA", MasteryLevel.DEEP_DIVE),
            video("v2", "chA", MasteryLevel.FUNDAMENTALS),
            video("v3", "chA", MasteryLevel.FUNDAMENTALS),
            video("v4", "chB", MasteryLevel.FUNDAMENTALS),
            video("v5", "chMuted", MasteryLevel.FUNDAMENTALS),
            video("v6", "chB", MasteryLevel.APPLIED),
        )

        val ranked = ranker.rank(
            candidates = candidates,
            preferredLevel = MasteryLevel.FUNDAMENTALS,
            watchedVideoIds = setOf("v2"),
            channelAffinities = mapOf("chB" to 2.0),
            mutedChannelIds = setOf("chMuted"),
        )

        assertFalse(ranked.any { it.videoId == "v2" })
        assertFalse(ranked.any { it.channelId == "chMuted" })
        // Top pick should be chB Fundamentals (high affinity + exact level match)
        assertEquals("v4", ranked.first().videoId)
        // Second pick should interleave to chA rather than repeating chB immediately
        assertEquals("chA", ranked[1].channelId)
    }

    @Test
    fun `dwell signals increase affinity on deep watch and decrease on quick skip`() {
        val boosted = ranker.updateChannelAffinity(
            currentScore = 0.0,
            signal = DwellSignal("v1", "chA", dwellSeconds = 35, wasBookmarked = true),
        )
        val penalized = ranker.updateChannelAffinity(
            currentScore = 1.0,
            signal = DwellSignal("v2", "chB", dwellSeconds = 2),
        )

        assertTrue(boosted >= 3.5)
        assertTrue(penalized < 0.0)
    }
}
