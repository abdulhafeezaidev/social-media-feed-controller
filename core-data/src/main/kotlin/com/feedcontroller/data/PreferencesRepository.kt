package com.feedcontroller.data

import android.content.Context
import android.content.SharedPreferences
import com.feedcontroller.core.model.FocusFeedFormat
import com.feedcontroller.core.model.FocusPreferences
import com.feedcontroller.core.model.FocusStats
import com.feedcontroller.core.model.FocusTopicPreset
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Local-only persistent store for FocusFeed 1-Topic preferences & dopamine-sync stats.
 */
object PreferencesRepository {
    private const val PREFS_NAME = "focus_feed_prefs"
    private const val KEY_SHIELD_ENABLED = "shield_enabled"
    private const val KEY_TOPIC_TITLE = "topic_title"
    private const val KEY_TOPIC_QUERY = "topic_query"
    private const val KEY_FEED_FORMAT = "feed_format"
    private const val KEY_BREAK_UNTIL = "break_until_ms"
    private const val KEY_REDIRECTS_SAVED = "stat_redirects_saved"
    private const val KEY_SESSIONS_STARTED = "stat_sessions_started"

    @Volatile
    private var prefs: SharedPreferences? = null

    private val _preferences = MutableStateFlow(FocusPreferences())
    val preferences: StateFlow<FocusPreferences> = _preferences.asStateFlow()

    private val _stats = MutableStateFlow(FocusStats())
    val stats: StateFlow<FocusStats> = _stats.asStateFlow()

    fun init(context: Context) {
        if (prefs != null) return
        synchronized(this) {
            if (prefs != null) return
            val sp = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs = sp
            _preferences.value = loadPreferences(sp)
            _stats.value = loadStats(sp)
        }
    }

    fun setShieldEnabled(enabled: Boolean) = updatePrefs {
        it.copy(isShieldEnabled = enabled, breakUntilEpochMs = if (enabled) 0L else it.breakUntilEpochMs)
    }

    fun selectPresetTopic(preset: FocusTopicPreset) = updatePrefs {
        it.copy(
            activeTopicTitle = preset.displayName,
            activeTopicQuery = preset.searchQuery,
        )
    }

    fun setCustomTopic(rawTopic: String) {
        val cleaned = rawTopic.trim().takeIf { it.isNotEmpty() } ?: return
        updatePrefs {
            it.copy(
                activeTopicTitle = cleaned,
                activeTopicQuery = "$cleaned explained tutorial",
            )
        }
    }

    fun setFeedFormat(format: FocusFeedFormat) = updatePrefs {
        it.copy(feedFormat = format)
    }

    fun startTemporaryBreak(durationMinutes: Int = 2) = updatePrefs {
        val until = System.currentTimeMillis() + (durationMinutes * 60_000L)
        it.copy(breakUntilEpochMs = until)
    }

    fun endBreakNow() = updatePrefs {
        it.copy(breakUntilEpochMs = 0L)
    }

    fun recordRedirectSaved() {
        _stats.update { current ->
            val next = current.copy(redirectsSaved = current.redirectsSaved + 1)
            persistStats(next)
            next
        }
    }

    fun recordFocusSessionStarted() {
        _stats.update { current ->
            val next = current.copy(focusSessionsStarted = current.focusSessionsStarted + 1)
            persistStats(next)
            next
        }
    }

    fun resetStats() {
        val empty = FocusStats()
        _stats.value = empty
        persistStats(empty)
    }

    internal fun normalizeHandle(raw: String): String? {
        val trimmed = raw.trim().lowercase().replace(" ", "")
        if (trimmed.isEmpty() || trimmed == "@") return null
        return if (trimmed.startsWith("@")) trimmed else "@$trimmed"
    }

    private fun updatePrefs(transform: (FocusPreferences) -> FocusPreferences) {
        _preferences.update { current ->
            val next = transform(current)
            persistPreferences(next)
            next
        }
    }

    private fun loadPreferences(sp: SharedPreferences): FocusPreferences {
        val default = FocusPreferences()
        val formatName = sp.getString(KEY_FEED_FORMAT, default.feedFormat.name)
        val format = FocusFeedFormat.entries.firstOrNull { it.name == formatName } ?: default.feedFormat

        return FocusPreferences(
            isShieldEnabled = sp.getBoolean(KEY_SHIELD_ENABLED, default.isShieldEnabled),
            activeTopicTitle = sp.getString(KEY_TOPIC_TITLE, default.activeTopicTitle) ?: default.activeTopicTitle,
            activeTopicQuery = sp.getString(KEY_TOPIC_QUERY, default.activeTopicQuery) ?: default.activeTopicQuery,
            feedFormat = format,
            breakUntilEpochMs = sp.getLong(KEY_BREAK_UNTIL, 0L),
        )
    }

    private fun persistPreferences(value: FocusPreferences) {
        val sp = prefs ?: return
        sp.edit()
            .putBoolean(KEY_SHIELD_ENABLED, value.isShieldEnabled)
            .putString(KEY_TOPIC_TITLE, value.activeTopicTitle)
            .putString(KEY_TOPIC_QUERY, value.activeTopicQuery)
            .putString(KEY_FEED_FORMAT, value.feedFormat.name)
            .putLong(KEY_BREAK_UNTIL, value.breakUntilEpochMs)
            .apply()
    }

    private fun loadStats(sp: SharedPreferences): FocusStats = FocusStats(
        redirectsSaved = sp.getLong(KEY_REDIRECTS_SAVED, 0L),
        focusSessionsStarted = sp.getLong(KEY_SESSIONS_STARTED, 0L),
    )

    private fun persistStats(value: FocusStats) {
        val sp = prefs ?: return
        sp.edit()
            .putLong(KEY_REDIRECTS_SAVED, value.redirectsSaved)
            .putLong(KEY_SESSIONS_STARTED, value.focusSessionsStarted)
            .apply()
    }
}
