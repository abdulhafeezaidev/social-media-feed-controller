package com.feedcontroller.accessibility

import com.feedcontroller.core.model.DiagnosticSnapshot
import com.feedcontroller.core.model.ScreenContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.atomic.AtomicLong

/**
 * In-memory, zero-persistence diagnostic state store for Phase 1 (Experiment D).
 * Holds only anonymized DiagnosticSnapshots in a bounded ring buffer.
 */
object DiagnosticRepository {
    private const val MAX_HISTORY = 50
    private val idGenerator = AtomicLong(1L)

    data class DiagnosticUiState(
        val isServiceConnected: Boolean = false,
        val snapshots: List<DiagnosticSnapshot> = emptyList(),
    ) {
        val reelsInspectedCount: Int
            get() = snapshots.count { it.screenContext == ScreenContext.REELS_FEED }

        val captionCaptureRatePercent: Int
            get() {
                val reels = snapshots.filter { it.screenContext == ScreenContext.REELS_FEED }
                if (reels.isEmpty()) return 0
                val withCaption = reels.count { it.captionDetected || it.hashtagCount > 0 }
                return (withCaption * 100) / reels.size
            }

        val averageExtractionMs: Long
            get() {
                if (snapshots.isEmpty()) return 0L
                return snapshots.sumOf { it.extractionTimeMs } / snapshots.size
            }
    }

    private val _state = MutableStateFlow(DiagnosticUiState())
    val state: StateFlow<DiagnosticUiState> = _state.asStateFlow()

    fun setServiceConnected(connected: Boolean) {
        _state.update { it.copy(isServiceConnected = connected) }
    }

    fun record(snapshot: DiagnosticSnapshot) {
        _state.update { current ->
            val updated = (listOf(snapshot) + current.snapshots).take(MAX_HISTORY)
            current.copy(snapshots = updated)
        }
    }

    fun nextSnapshotId(): Long = idGenerator.getAndIncrement()

    fun clearSession() {
        _state.update { it.copy(snapshots = emptyList()) }
    }
}
