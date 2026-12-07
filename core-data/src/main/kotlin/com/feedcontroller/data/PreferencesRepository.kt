package com.feedcontroller.data

import android.content.Context
import android.content.SharedPreferences
import com.feedcontroller.core.model.ContentCategory
import com.feedcontroller.core.model.FilterActionMode
import com.feedcontroller.core.model.FilterStrictness
import com.feedcontroller.core.model.SessionStats
import com.feedcontroller.core.model.UserFilterPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Local-only persistent store for user preferences, Creator Memory, and aggregate counts.
 * Zero raw captions, hashtags, or private text are ever written to disk.
 */
object PreferencesRepository {
    private const val PREFS_NAME = "feed_controller_prefs"
    private const val KEY_FILTERING_ENABLED = "filtering_enabled"
    private const val KEY_OVERLAY_ENABLED = "overlay_enabled"
    private const val KEY_ACTION_MODE = "action_mode"
    private const val KEY_MAX_AUTO_SKIPS = "max_auto_skips"
    private const val KEY_CATEGORIES = "selected_categories"
    private const val KEY_STRICTNESS = "strictness"
    private const val KEY_ALLOW_CREATORS = "allow_creators"
    private const val KEY_BLOCK_CREATORS = "block_creators"
    private const val KEY_ALLOW_KEYWORDS = "allow_keywords"
    private const val KEY_BLOCK_KEYWORDS = "block_keywords"
    private const val KEY_STAT_ANALYZED = "stat_analyzed"
    private const val KEY_STAT_ALLOWED = "stat_allowed"
    private const val KEY_STAT_NUDGED = "stat_nudged"

    @Volatile
    private var prefs: SharedPreferences? = null

    private val _preferences = MutableStateFlow(UserFilterPreferences())
    val preferences: StateFlow<UserFilterPreferences> = _preferences.asStateFlow()

    private val _stats = MutableStateFlow(SessionStats())
    val stats: StateFlow<SessionStats> = _stats.asStateFlow()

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

    fun setFilteringEnabled(enabled: Boolean) = updatePrefs { it.copy(isFilteringEnabled = enabled) }

    fun setOverlayEnabled(enabled: Boolean) = updatePrefs { it.copy(overlayEnabled = enabled) }

    fun setActionMode(mode: FilterActionMode) = updatePrefs { it.copy(actionMode = mode) }

    fun setMaxConsecutiveAutoSkips(limit: Int) = updatePrefs { it.copy(maxConsecutiveAutoSkips = limit) }

    fun toggleCategory(category: ContentCategory) = updatePrefs { current ->
        val next = current.selectedCategories.toMutableSet()
        if (!next.add(category)) next.remove(category)
        current.copy(selectedCategories = next)
    }

    fun setStrictness(strictness: FilterStrictness) = updatePrefs { it.copy(strictness = strictness) }

    fun trustCreator(handle: String) {
        val normalized = normalizeHandle(handle) ?: return
        updatePrefs { current ->
            current.copy(
                allowlistedCreators = current.allowlistedCreators + normalized,
                blocklistedCreators = current.blocklistedCreators - normalized,
            )
        }
    }

    fun muteCreator(handle: String) {
        val normalized = normalizeHandle(handle) ?: return
        updatePrefs { current ->
            current.copy(
                blocklistedCreators = current.blocklistedCreators + normalized,
                allowlistedCreators = current.allowlistedCreators - normalized,
            )
        }
    }

    fun removeCreator(handle: String) {
        val normalized = normalizeHandle(handle) ?: return
        updatePrefs { current ->
            current.copy(
                allowlistedCreators = current.allowlistedCreators - normalized,
                blocklistedCreators = current.blocklistedCreators - normalized,
            )
        }
    }

    fun addAllowKeyword(keyword: String) {
        val cleaned = keyword.trim().lowercase().takeIf { it.isNotEmpty() } ?: return
        updatePrefs { current ->
            current.copy(
                customAllowKeywords = current.customAllowKeywords + cleaned,
                customBlockKeywords = current.customBlockKeywords - cleaned,
            )
        }
    }

    fun addBlockKeyword(keyword: String) {
        val cleaned = keyword.trim().lowercase().takeIf { it.isNotEmpty() } ?: return
        updatePrefs { current ->
            current.copy(
                customBlockKeywords = current.customBlockKeywords + cleaned,
                customAllowKeywords = current.customAllowKeywords - cleaned,
            )
        }
    }

    fun removeKeyword(keyword: String) {
        val cleaned = keyword.trim().lowercase()
        updatePrefs { current ->
            current.copy(
                customAllowKeywords = current.customAllowKeywords - cleaned,
                customBlockKeywords = current.customBlockKeywords - cleaned,
            )
        }
    }

    fun recordOutcome(wasNudged: Boolean) {
        _stats.update { current ->
            val next = current.copy(
                totalReelsAnalyzed = current.totalReelsAnalyzed + 1,
                totalAllowed = current.totalAllowed + if (wasNudged) 0 else 1,
                totalNudged = current.totalNudged + if (wasNudged) 1 else 0,
            )
            persistStats(next)
            next
        }
    }

    fun resetStats() {
        val empty = SessionStats()
        _stats.value = empty
        persistStats(empty)
    }

    internal fun normalizeHandle(raw: String): String? {
        val trimmed = raw.trim().lowercase().replace(" ", "")
        if (trimmed.isEmpty() || trimmed == "@") return null
        return if (trimmed.startsWith("@")) trimmed else "@$trimmed"
    }

    private fun updatePrefs(transform: (UserFilterPreferences) -> UserFilterPreferences) {
        _preferences.update { current ->
            val next = transform(current)
            persistPreferences(next)
            next
        }
    }

    private fun loadPreferences(sp: SharedPreferences): UserFilterPreferences {
        val default = UserFilterPreferences()
        val storedCategories = sp.getStringSet(KEY_CATEGORIES, null)
            ?.mapNotNull { name -> ContentCategory.entries.firstOrNull { it.name == name } }
            ?.toSet()
            ?: default.selectedCategories

        val strictnessName = sp.getString(KEY_STRICTNESS, default.strictness.name)
        val strictness = FilterStrictness.entries.firstOrNull { it.name == strictnessName }
            ?: default.strictness

        val actionModeName = sp.getString(KEY_ACTION_MODE, default.actionMode.name)
        val actionMode = FilterActionMode.entries.firstOrNull { it.name == actionModeName }
            ?: default.actionMode

        return UserFilterPreferences(
            isFilteringEnabled = sp.getBoolean(KEY_FILTERING_ENABLED, default.isFilteringEnabled),
            overlayEnabled = sp.getBoolean(KEY_OVERLAY_ENABLED, default.overlayEnabled),
            actionMode = actionMode,
            maxConsecutiveAutoSkips = sp.getInt(KEY_MAX_AUTO_SKIPS, default.maxConsecutiveAutoSkips),
            selectedCategories = storedCategories,
            strictness = strictness,
            allowlistedCreators = sp.getStringSet(KEY_ALLOW_CREATORS, emptySet()).orEmpty().toSet(),
            blocklistedCreators = sp.getStringSet(KEY_BLOCK_CREATORS, emptySet()).orEmpty().toSet(),
            customAllowKeywords = sp.getStringSet(KEY_ALLOW_KEYWORDS, emptySet()).orEmpty().toSet(),
            customBlockKeywords = sp.getStringSet(KEY_BLOCK_KEYWORDS, emptySet()).orEmpty().toSet(),
        )
    }

    private fun persistPreferences(value: UserFilterPreferences) {
        val sp = prefs ?: return
        sp.edit()
            .putBoolean(KEY_FILTERING_ENABLED, value.isFilteringEnabled)
            .putBoolean(KEY_OVERLAY_ENABLED, value.overlayEnabled)
            .putString(KEY_ACTION_MODE, value.actionMode.name)
            .putInt(KEY_MAX_AUTO_SKIPS, value.maxConsecutiveAutoSkips)
            .putStringSet(KEY_CATEGORIES, value.selectedCategories.map { it.name }.toSet())
            .putString(KEY_STRICTNESS, value.strictness.name)
            .putStringSet(KEY_ALLOW_CREATORS, value.allowlistedCreators)
            .putStringSet(KEY_BLOCK_CREATORS, value.blocklistedCreators)
            .putStringSet(KEY_ALLOW_KEYWORDS, value.customAllowKeywords)
            .putStringSet(KEY_BLOCK_KEYWORDS, value.customBlockKeywords)
            .apply()
    }

    private fun loadStats(sp: SharedPreferences): SessionStats = SessionStats(
        totalReelsAnalyzed = sp.getLong(KEY_STAT_ANALYZED, 0L),
        totalAllowed = sp.getLong(KEY_STAT_ALLOWED, 0L),
        totalNudged = sp.getLong(KEY_STAT_NUDGED, 0L),
    )

    private fun persistStats(value: SessionStats) {
        val sp = prefs ?: return
        sp.edit()
            .putLong(KEY_STAT_ANALYZED, value.totalReelsAnalyzed)
            .putLong(KEY_STAT_ALLOWED, value.totalAllowed)
            .putLong(KEY_STAT_NUDGED, value.totalNudged)
            .apply()
    }
}
