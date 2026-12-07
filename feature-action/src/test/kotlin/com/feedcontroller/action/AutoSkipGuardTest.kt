package com.feedcontroller.action

import org.junit.Assert.assertEquals
import org.junit.Test

class AutoSkipGuardTest {

    @Test
    fun `enforces cooldown and trips circuit breaker after max consecutive skips`() {
        val guard = AutoSkipGuard(cooldownMs = 1_500L, maxConsecutiveSkips = 3)

        assertEquals(AutoSkipGuard.SkipGateResult.ALLOW_SKIP, guard.evaluate(nowElapsedMs = 0L))
        guard.recordAutoSkip(0L)

        // Within cooldown window
        assertEquals(AutoSkipGuard.SkipGateResult.COOLDOWN_ACTIVE, guard.evaluate(nowElapsedMs = 800L))
        assertEquals(700L, guard.remainingCooldownMs(nowElapsedMs = 800L))

        // After cooldown
        assertEquals(0L, guard.remainingCooldownMs(nowElapsedMs = 1_600L))
        assertEquals(AutoSkipGuard.SkipGateResult.ALLOW_SKIP, guard.evaluate(nowElapsedMs = 1_600L))
        guard.recordAutoSkip(1_600L)

        assertEquals(AutoSkipGuard.SkipGateResult.ALLOW_SKIP, guard.evaluate(nowElapsedMs = 3_200L))
        guard.recordAutoSkip(3_200L)

        // 3 consecutive skips reached -> circuit breaker trips
        assertEquals(AutoSkipGuard.SkipGateResult.CIRCUIT_BREAKER_TRIPPED, guard.evaluate(nowElapsedMs = 6_000L))

        // Allowed video resets circuit breaker
        guard.recordAllowedVideo()
        assertEquals(AutoSkipGuard.SkipGateResult.ALLOW_SKIP, guard.evaluate(nowElapsedMs = 6_000L))
    }
}
