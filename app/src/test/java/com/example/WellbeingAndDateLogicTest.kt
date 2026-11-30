package com.example

import com.example.data.database.entity.BlockRuleEntity
import com.example.data.database.entity.DailySummaryEntity
import com.example.data.database.entity.DetoxSessionEntity
import com.example.data.database.entity.GoalEntity
import com.example.domain.model.AppSettings
import com.example.domain.model.BlockTriggerType
import com.example.domain.model.DetoxMode
import com.example.domain.model.ShortVideoPlatform
import com.example.domain.usecase.ApplyBlockRuleUseCase
import com.example.domain.usecase.EvaluateDailyLimitUseCase
import com.example.domain.usecase.EvaluateStreakUseCase
import com.example.utils.ClockProvider
import com.example.utils.DateTimeUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class WellbeingAndDateLogicTest {

    private class FixedClock(
        private val millis: Long,
        private val tz: TimeZone
    ) : ClockProvider {
        override fun nowMillis(): Long = millis
        override fun timeZone(): TimeZone = tz
    }

    @Test
    fun `daily limit evaluation flags warning and exceeded states accurately`() {
        val evaluator = EvaluateDailyLimitUseCase()
        val goal = GoalEntity(globalGoal = 100, instagramGoal = 60, youtubeGoal = 50, facebookGoal = 40)

        val warningSummary = DailySummaryEntity(date = "2026-11-29", totalVideos = 82, instagramCount = 40, youtubeCount = 42)
        val warnRes = evaluator(warningSummary, goal, 100, warningThresholdPercent = 80)
        assertTrue(warnRes.isWarningReached)
        assertFalse(warnRes.isLimitReached)

        val exceededSummary = DailySummaryEntity(date = "2026-11-29", totalVideos = 100, instagramCount = 60, youtubeCount = 40)
        val limitRes = evaluator(exceededSummary, goal, 100, warningThresholdPercent = 80)
        assertTrue(limitRes.isLimitReached)
        assertEquals(ShortVideoPlatform.INSTAGRAM, limitRes.platformLimitReached)
    }

    @Test
    fun `streak calculation handles consecutive days, missed days, and personal best`() {
        val utc = TimeZone.getTimeZone("UTC")
        val clock = FixedClock(DateTimeUtils.startOfDayMillis("2026-11-29", utc) + 3600_000L, utc)
        val evaluator = EvaluateStreakUseCase(clock)

        val summaries = listOf(
            DailySummaryEntity(date = "2026-11-23", totalVideos = 40, goal = 100, goalAchieved = true),
            DailySummaryEntity(date = "2026-11-24", totalVideos = 50, goal = 100, goalAchieved = true),
            DailySummaryEntity(date = "2026-11-25", totalVideos = 60, goal = 100, goalAchieved = true),
            DailySummaryEntity(date = "2026-11-26", totalVideos = 140, goal = 100, goalAchieved = false),
            DailySummaryEntity(date = "2026-11-27", totalVideos = 80, goal = 100, goalAchieved = true),
            DailySummaryEntity(date = "2026-11-28", totalVideos = 70, goal = 100, goalAchieved = true)
        )

        val streak = evaluator.calculate(summaries, todayKey = "2026-11-29")
        assertEquals(2, streak.currentStreak)
        assertEquals(3, streak.longestStreak)
        assertEquals("2026-11-28", streak.lastSuccessfulDate)
        assertEquals(0, streak.detoxCurrentStreak)
        assertEquals(0, streak.detoxLongestStreak)
    }

    @Test
    fun `detox streak calculates independently from daily goal streak across consecutive days`() {
        val utc = TimeZone.getTimeZone("UTC")
        val clock = FixedClock(DateTimeUtils.startOfDayMillis("2026-11-29", utc) + 3600_000L, utc)
        val evaluator = EvaluateStreakUseCase(clock)

        fun completedDetoxOn(dayKey: String, hourOffset: Long = 2L): DetoxSessionEntity {
            val start = DateTimeUtils.startOfDayMillis(dayKey, utc) + hourOffset * 3600_000L
            return DetoxSessionEntity(
                mode = DetoxMode.QUICK.name,
                startTime = start,
                endTime = start + 15 * 60_000L,
                plannedDurationMillis = 15 * 60_000L,
                actualDurationMillis = 15 * 60_000L,
                appsRestricted = "INSTAGRAM,YOUTUBE",
                completed = true,
                isActive = false
            )
        }

        // Daily goal failed on Nov 29, while Detox sessions completed on Nov 27, Nov 28 (2 sessions), and Nov 29
        val summaries = listOf(
            DailySummaryEntity(date = "2026-11-28", totalVideos = 50, goal = 100, goalAchieved = true),
            DailySummaryEntity(date = "2026-11-29", totalVideos = 150, goal = 100, goalAchieved = false)
        )
        val detoxSessions = listOf(
            completedDetoxOn("2026-11-23"),
            completedDetoxOn("2026-11-24"),
            completedDetoxOn("2026-11-27"),
            completedDetoxOn("2026-11-28", hourOffset = 1L),
            completedDetoxOn("2026-11-28", hourOffset = 5L), // duplicate same day should count once
            completedDetoxOn("2026-11-29"),
            // Incomplete session should not count
            DetoxSessionEntity(
                mode = DetoxMode.QUICK.name,
                startTime = DateTimeUtils.startOfDayMillis("2026-11-25", utc),
                endTime = DateTimeUtils.startOfDayMillis("2026-11-25", utc) + 60_000L,
                plannedDurationMillis = 15 * 60_000L,
                appsRestricted = "INSTAGRAM",
                completed = false,
                isActive = false
            )
        )

        val streak = evaluator.calculate(summaries, todayKey = "2026-11-29", detoxSessions = detoxSessions)
        assertEquals(0, streak.currentStreak)
        assertEquals(1, streak.longestStreak)
        assertEquals(3, streak.detoxCurrentStreak)
        assertEquals(3, streak.detoxLongestStreak)
        assertEquals("2026-11-29", streak.lastDetoxCompletedDate)
    }

    @Test
    fun `blocking rules block short feeds on limit, schedule, and hard detox but never non-short screens`() {
        val utc = TimeZone.getTimeZone("UTC")
        // 22:30 UTC (inside 21:00 - 07:00 overnight schedule)
        val cal = Calendar.getInstance(utc).apply {
            set(2026, Calendar.NOVEMBER, 29, 22, 30, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val clock = FixedClock(cal.timeInMillis, utc)
        val blocker = ApplyBlockRuleUseCase(clock)

        val scheduleRule = BlockRuleEntity(
            id = 1,
            platform = "ALL",
            feedType = "ALL",
            triggerType = BlockTriggerType.SCHEDULED_BLOCK.name,
            scheduleStartMinute = 21 * 60,
            scheduleEndMinute = 7 * 60,
            label = "Night wind-down",
            enabled = true
        )

        // 1. Inside Instagram Reels during 22:30 -> BLOCKED by schedule
        val blockedSchedule = blocker(
            platform = ShortVideoPlatform.INSTAGRAM,
            isInShortVideoFeed = true,
            todaySummary = DailySummaryEntity(date = "2026-11-29", totalVideos = 10),
            goal = GoalEntity(globalGoal = 100),
            effectiveGlobalGoal = 100,
            activeDetox = null,
            enabledRules = listOf(scheduleRule),
            settings = AppSettings()
        )
        assertTrue(blockedSchedule.shouldBlock)
        assertEquals(BlockTriggerType.SCHEDULED_BLOCK, blockedSchedule.triggerType)

        // 2. Outside Reels (e.g., Instagram DMs or YouTube long-form) -> NEVER blocked
        val nonShortScreen = blocker(
            platform = ShortVideoPlatform.INSTAGRAM,
            isInShortVideoFeed = false,
            todaySummary = DailySummaryEntity(date = "2026-11-29", totalVideos = 200),
            goal = GoalEntity(globalGoal = 100),
            effectiveGlobalGoal = 100,
            activeDetox = null,
            enabledRules = listOf(scheduleRule),
            settings = AppSettings()
        )
        assertFalse(nonShortScreen.shouldBlock)

        // 3. Hard Detox ignores emergency override
        val hardDetox = DetoxSessionEntity(
            id = 2,
            mode = DetoxMode.HARD.name,
            startTime = cal.timeInMillis - 60_000L,
            endTime = cal.timeInMillis + 600_000L,
            plannedDurationMillis = 660_000L,
            appsRestricted = "INSTAGRAM,YOUTUBE",
            isActive = true
        )
        val hardBlocked = blocker(
            platform = ShortVideoPlatform.YOUTUBE,
            isInShortVideoFeed = true,
            todaySummary = null,
            goal = GoalEntity(),
            effectiveGlobalGoal = 100,
            activeDetox = hardDetox,
            enabledRules = emptyList(),
            settings = AppSettings(emergencyOverrideEnabled = true, emergencyOverrideUntil = cal.timeInMillis + 120_000L)
        )
        assertTrue(hardBlocked.shouldBlock)
        assertFalse(hardBlocked.allowEmergencyOverride)
    }

    @Test
    fun `midnight transitions and timezone shifts produce distinct day keys reliably`() {
        val utc = TimeZone.getTimeZone("UTC")
        val ist = TimeZone.getTimeZone("Asia/Kolkata") // UTC+5:30

        val beforeMidnightUtc = Calendar.getInstance(utc).apply {
            set(2026, Calendar.NOVEMBER, 29, 23, 59, 59)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val afterMidnightUtc = beforeMidnightUtc + 2_000L

        assertEquals("2026-11-29", DateTimeUtils.dayKey(beforeMidnightUtc, utc))
        assertEquals("2026-11-30", DateTimeUtils.dayKey(afterMidnightUtc, utc))
        assertFalse(DateTimeUtils.isSameDay(beforeMidnightUtc, afterMidnightUtc, utc))

        // At 20:00 UTC on Nov 29, it is already 01:30 AM on Nov 30 in Asia/Kolkata
        val eveningUtc = Calendar.getInstance(utc).apply {
            set(2026, Calendar.NOVEMBER, 29, 20, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        assertEquals("2026-11-29", DateTimeUtils.dayKey(eveningUtc, utc))
        assertEquals("2026-11-30", DateTimeUtils.dayKey(eveningUtc, ist))
    }
}
