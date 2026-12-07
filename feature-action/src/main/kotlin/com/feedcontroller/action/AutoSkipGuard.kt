package com.feedcontroller.action

/**
 * Safety circuit breaker & cooldown guard for Auto-Skip mode.
 * Prevents infinite swipe loops and robotic rapid swiping.
 */
class AutoSkipGuard(
    private val cooldownMs: Long = 1_100L,
    private val maxConsecutiveSkips: Int = 5,
) {
    enum class SkipGateResult {
        ALLOW_SKIP,
        COOLDOWN_ACTIVE,
        CIRCUIT_BREAKER_TRIPPED,
    }

    private var lastSkipTimeMs: Long = -cooldownMs
    private var consecutiveSkips: Int = 0

    fun evaluate(nowElapsedMs: Long, maxSkipsOverride: Int = maxConsecutiveSkips): SkipGateResult {
        if (maxSkipsOverride > 0 && consecutiveSkips >= maxSkipsOverride) {
            return SkipGateResult.CIRCUIT_BREAKER_TRIPPED
        }
        if (nowElapsedMs - lastSkipTimeMs < cooldownMs) {
            return SkipGateResult.COOLDOWN_ACTIVE
        }
        return SkipGateResult.ALLOW_SKIP
    }

    fun remainingCooldownMs(nowElapsedMs: Long): Long =
        (cooldownMs - (nowElapsedMs - lastSkipTimeMs)).coerceAtLeast(0L)

    fun recordAutoSkip(nowElapsedMs: Long) {
        lastSkipTimeMs = nowElapsedMs
        consecutiveSkips += 1
    }

    fun recordAllowedVideo() {
        consecutiveSkips = 0
    }

    fun resetCircuitBreaker() {
        consecutiveSkips = 0
    }

    fun currentConsecutiveSkips(): Int = consecutiveSkips
}
