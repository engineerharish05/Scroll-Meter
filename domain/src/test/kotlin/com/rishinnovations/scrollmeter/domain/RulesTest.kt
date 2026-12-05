package com.rishinnovations.scrollmeter.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

class RulesTest {
    private val limits = Limits(reels = 10, scrolls = 100, minutes = 30, hourMinutes = 5, sessionReels = 4, cooldownMinutes = 10)
    private val today = LocalDate.of(2026, 12, 20)
    private fun day(ago: Long, reels: Int = 5) = DayRecord(today.minusDays(ago), reels, 20, 60, 0, 10, 100)

    @Test fun noBlockUnderEveryLimit() = assertNull(Blocker.decide(limits, Usage(1, 1, 1, 1, 1), 0, 0).block)

    @Test fun offModeNeverBlocks() =
        assertNull(Blocker.decide(limits.copy(mode = BlockMode.OFF, blockAlways = true), Usage(reels = 99), 0, 0).block)

    @Test fun dailyLimitBlocksUntilReset() {
        val d = Blocker.decide(limits, Usage(reels = 10), 0, 0)
        assertEquals(Block(BlockReason.DAILY_REELS), d.block)
    }

    @Test fun sessionLimitStartsACooldownThatExpires() {
        val first = Blocker.decide(limits, Usage(sessionReels = 4), 1_000, 0)
        assertEquals(601_000L, first.cooldownUntilMs)
        assertTrue(first.sessionEnded)
        assertEquals(BlockReason.COOLDOWN, Blocker.decide(limits, Usage(), 2_000, first.cooldownUntilMs).block?.reason)
        assertNull(Blocker.decide(limits, Usage(), 700_000, first.cooldownUntilMs).block)
    }

    @Test fun movingTheClockBackCannotStretchACooldown() = assertEquals(
        limits.cooldownMinutes * 60_000L,
        Blocker.decide(limits, Usage(), 0, 86_400_000).cooldownUntilMs,
    )

    @Test fun zeroTurnsCustomLimitsOff() =
        assertNull(Blocker.decide(limits.copy(hourMinutes = 0, sessionReels = 0), Usage(hourSeconds = 999, sessionReels = 9), 0, 0).block)

    @Test fun streakCountsFinishedDaysOnly() {
        val s = Streaks.streak(listOf(day(3), day(2), day(1), day(0)), today) { it.reelsMet }
        assertEquals(Streak(3, 3), s)
    }

    @Test fun goingOverTodayBreaksTheStreak() =
        assertEquals(Streak(0, 2), Streaks.streak(listOf(day(2), day(1), day(0, 99)), today) { it.reelsMet })

    @Test fun aMissingDayBreaksTheRun() =
        assertEquals(Streak(1, 2), Streaks.streak(listOf(day(4), day(3), day(1)), today) { it.reelsMet })

    @Test fun badgeDateIsTheDayTheRunReachedIt() {
        val earned = Streaks.earned((1L..8L).map { day(it) }, today)
        assertEquals(today.minusDays(6), earned[Badge.BRONZE])
        assertEquals(today.minusDays(2), earned[Badge.SILVER])
        assertNull(earned[Badge.DIAMOND])
    }

    @Test fun dayStartsAtTheResetTime() =
        assertEquals(today.minusDays(1), Streaks.dayOf(LocalDateTime.of(2026, 12, 20, 3, 59), 240))

    @Test fun exportHasOneLinePerDay() = assertEquals(3, Export.csv(listOf(day(1), day(2))).trim().lines().size)
}
