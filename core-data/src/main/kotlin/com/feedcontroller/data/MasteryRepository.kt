package com.feedcontroller.data

import android.content.Context
import android.content.SharedPreferences
import com.feedcontroller.core.model.DwellSignal
import com.feedcontroller.core.model.MasteryLevel
import com.feedcontroller.core.model.MasteryStats
import com.feedcontroller.core.model.MasteryTrack
import com.feedcontroller.core.model.MasteryVideo
import com.feedcontroller.core.model.SavedInsight
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Local-only persistence for MasteryFeed v2.0 (review-hardened: no I/O inside CAS lambdas,
 * safe serialization escaping, unmute recovery).
 */
object MasteryRepository {
    private const val PREFS_NAME = "mastery_feed_v2_prefs"
    private const val KEY_TRACK = "active_track"
    private const val KEY_LEVEL = "preferred_level"
    private const val KEY_WATCHED_IDS = "watched_video_ids"
    private const val KEY_MUTED_CHANNELS = "muted_channels"
    private const val KEY_AFFINITY_PREFIX = "affinity_"
    private const val KEY_INSIGHTS = "saved_insights_serialized"
    private const val KEY_FOCUS_SECONDS = "stat_focus_seconds"
    private const val KEY_COMPLETED = "stat_completed"
    private const val KEY_QUICK_SKIPPED = "stat_quick_skipped"

    data class MasteryState(
        val activeTrack: MasteryTrack = MasteryTrack.AI_ENGINEERING,
        val preferredLevel: MasteryLevel = MasteryLevel.FUNDAMENTALS,
        val watchedVideoIds: Set<String> = emptySet(),
        val mutedChannelIds: Set<String> = emptySet(),
        val channelAffinities: Map<String, Double> = emptyMap(),
        val savedInsights: List<SavedInsight> = emptyList(),
        val stats: MasteryStats = MasteryStats(),
    )

    @Volatile
    private var prefs: SharedPreferences? = null

    private val _state = MutableStateFlow(MasteryState())
    val state: StateFlow<MasteryState> = _state.asStateFlow()

    fun init(context: Context) {
        if (prefs != null) return
        synchronized(this) {
            if (prefs != null) return
            val sp = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            _state.value = loadState(sp)
            prefs = sp
        }
    }

    fun selectTrack(track: MasteryTrack) {
        _state.update { it.copy(activeTrack = track) }
        prefs?.edit()?.putString(KEY_TRACK, track.name)?.apply()
        PreferencesRepository.setCustomTopic(track.displayName)
    }

    fun selectLevel(level: MasteryLevel) {
        _state.update { it.copy(preferredLevel = level) }
        prefs?.edit()?.putString(KEY_LEVEL, level.name)?.apply()
    }

    fun recordDwellAndAffinity(
        signal: DwellSignal,
        updatedAffinity: Double,
    ) {
        var latestState: MasteryState? = null
        _state.update { current ->
            val watched = if (signal.dwellSeconds >= 12) {
                current.watchedVideoIds + signal.videoId
            } else {
                current.watchedVideoIds
            }
            val muted = if (signal.wasMuted) {
                current.mutedChannelIds + signal.channelId
            } else {
                current.mutedChannelIds
            }
            val affinities = current.channelAffinities + (signal.channelId to updatedAffinity)
            val stats = current.stats.copy(
                totalFocusSeconds = current.stats.totalFocusSeconds + signal.dwellSeconds.coerceAtLeast(0),
                videosCompleted = current.stats.videosCompleted + if (signal.dwellSeconds >= 20) 1 else 0,
                videosQuickSkipped = current.stats.videosQuickSkipped + if (signal.dwellSeconds in 1..4) 1 else 0,
            )
            val next = current.copy(
                watchedVideoIds = watched,
                mutedChannelIds = muted,
                channelAffinities = affinities,
                stats = stats,
            )
            latestState = next
            next
        }

        val snap = latestState ?: return
        prefs?.edit()
            ?.putStringSet(KEY_WATCHED_IDS, snap.watchedVideoIds)
            ?.putStringSet(KEY_MUTED_CHANNELS, snap.mutedChannelIds)
            ?.putFloat("$KEY_AFFINITY_PREFIX${signal.channelId}", updatedAffinity.toFloat())
            ?.putLong(KEY_FOCUS_SECONDS, snap.stats.totalFocusSeconds)
            ?.putLong(KEY_COMPLETED, snap.stats.videosCompleted)
            ?.putLong(KEY_QUICK_SKIPPED, snap.stats.videosQuickSkipped)
            ?.apply()
    }

    fun saveInsight(video: MasteryVideo, note: String) {
        val cleanedNote = note.trim().ifEmpty { "Key concept from ${video.channelName}" }
        val safeVideoId = video.videoId.replace("|", "")
        val insight = SavedInsight(
            id = "${safeVideoId}_${System.currentTimeMillis()}",
            videoId = safeVideoId,
            videoTitle = video.title,
            channelName = video.channelName,
            trackName = video.track.displayName,
            note = cleanedNote,
            savedAtEpochMs = System.currentTimeMillis(),
        )
        var latestList: List<SavedInsight> = emptyList()
        _state.update { current ->
            val updatedList = (listOf(insight) + current.savedInsights.filterNot { it.videoId == safeVideoId }).take(100)
            latestList = updatedList
            current.copy(
                savedInsights = updatedList,
                stats = current.stats.copy(insightsSaved = updatedList.size.toLong()),
            )
        }
        persistInsights(latestList)
    }

    fun deleteInsight(id: String) {
        var latestList: List<SavedInsight> = emptyList()
        _state.update { current ->
            val updatedList = current.savedInsights.filterNot { it.id == id }
            latestList = updatedList
            current.copy(
                savedInsights = updatedList,
                stats = current.stats.copy(insightsSaved = updatedList.size.toLong()),
            )
        }
        persistInsights(latestList)
    }

    fun unmuteAllChannels() {
        _state.update { it.copy(mutedChannelIds = emptySet()) }
        prefs?.edit()?.remove(KEY_MUTED_CHANNELS)?.apply()
    }

    fun resetWatchedHistory() {
        _state.update { it.copy(watchedVideoIds = emptySet()) }
        prefs?.edit()?.remove(KEY_WATCHED_IDS)?.apply()
    }

    private fun loadState(sp: SharedPreferences): MasteryState {
        val track = MasteryTrack.entries.firstOrNull { it.name == sp.getString(KEY_TRACK, null) }
            ?: MasteryTrack.AI_ENGINEERING
        val level = MasteryLevel.entries.firstOrNull { it.name == sp.getString(KEY_LEVEL, null) }
            ?: MasteryLevel.FUNDAMENTALS
        val watched = sp.getStringSet(KEY_WATCHED_IDS, emptySet()).orEmpty().toSet()
        val muted = sp.getStringSet(KEY_MUTED_CHANNELS, emptySet()).orEmpty().toSet()

        val affinities = mutableMapOf<String, Double>()
        for ((key, value) in sp.all) {
            if (key.startsWith(KEY_AFFINITY_PREFIX) && value is Float) {
                affinities[key.removePrefix(KEY_AFFINITY_PREFIX)] = value.toDouble()
            }
        }

        val insights = loadInsights(sp)
        val stats = MasteryStats(
            totalFocusSeconds = sp.getLong(KEY_FOCUS_SECONDS, 0L),
            videosCompleted = sp.getLong(KEY_COMPLETED, 0L),
            videosQuickSkipped = sp.getLong(KEY_QUICK_SKIPPED, 0L),
            insightsSaved = insights.size.toLong(),
            redirectsSaved = PreferencesRepository.stats.value.redirectsSaved,
        )

        return MasteryState(
            activeTrack = track,
            preferredLevel = level,
            watchedVideoIds = watched,
            mutedChannelIds = muted,
            channelAffinities = affinities,
            savedInsights = insights,
            stats = stats,
        )
    }

    private fun sanitizeField(value: String): String = value.replace("|", "/").replace("\n", " ")

    private fun persistInsights(list: List<SavedInsight>) {
        val encoded = list.map { item ->
            listOf(
                sanitizeField(item.id),
                sanitizeField(item.videoId),
                sanitizeField(item.videoTitle),
                sanitizeField(item.channelName),
                sanitizeField(item.trackName),
                sanitizeField(item.note),
                item.savedAtEpochMs.toString(),
            ).joinToString("|")
        }.toSet()
        prefs?.edit()?.putStringSet(KEY_INSIGHTS, encoded)?.apply()
    }

    private fun loadInsights(sp: SharedPreferences): List<SavedInsight> {
        return sp.getStringSet(KEY_INSIGHTS, emptySet()).orEmpty()
            .mapNotNull { row ->
                val parts = row.split("|")
                if (parts.size < 7) null else SavedInsight(
                    id = parts[0],
                    videoId = parts[1],
                    videoTitle = parts[2],
                    channelName = parts[3],
                    trackName = parts[4],
                    note = parts[5],
                    savedAtEpochMs = parts[6].toLongOrNull() ?: 0L,
                )
            }
            .sortedByDescending { it.savedAtEpochMs }
    }
}
