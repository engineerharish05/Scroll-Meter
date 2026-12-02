package com.example

import com.example.data.database.entity.AchievementEntity
import com.example.data.database.entity.DailySummaryEntity
import com.example.data.database.entity.DetoxSessionEntity
import com.example.data.database.entity.StreakRecordEntity
import com.example.domain.usecase.DailyQuestId
import com.example.domain.usecase.EvaluateGamificationUseCase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GamificationEngineTest {

    private val useCase = EvaluateGamificationUseCase()

    @Test
    fun emptyLocalRecords_startsHonestlyAtZeroXpLevelOne() {
        val result = useCase.evaluate(
            summaries = emptyList(),
            detoxHistory = emptyList(),
            streak = StreakRecordEntity(),
            unlockedAchievements = emptyList(),
            todaySummary = null,
            effectiveDailyGoal = 100,
            todayCompletedDetoxMinutes = 0,
            dailyDetoxGoalMinutes = 60,
            isTodayDailyGoalAchieved = false,
            isTodayDetoxCompleted = false
        )

        assertEquals(1, result.level)
        assertEquals("Mindful Novice", result.rankTitle)
        assertEquals(0, result.totalXp)
        assertEquals(0, result.xpIntoCurrentLevel)
        assertEquals(100, result.xpRequiredForNextLevel)
        assertEquals(0f, result.levelProgress, 0.001f)
        assertEquals(3, result.dailyQuests.size)
        assertEquals(0, result.completedDailyQuestCount)
    }

    @Test
    fun xpCalculation_deterministicallyCombinesRealGoalsDetoxStreaksAndAchievements() {
        val summaries = listOf(
            DailySummaryEntity(date = "2026-05-01", totalVideos = 40, goal = 100, goalAchieved = true),
            DailySummaryEntity(date = "2026-05-02", totalVideos = 120, goal = 100, goalAchieved = false),
            DailySummaryEntity(date = "2026-05-03", totalVideos = 55, goal = 100, goalAchieved = true)
        ) // 2 achieved days -> 100 XP

        val detoxHistory = listOf(
            DetoxSessionEntity(
                mode = "QUICK",
                startTime = 1_000L,
                endTime = 1_000L + 30 * 60_000L,
                plannedDurationMillis = 30 * 60_000L,
                actualDurationMillis = 30 * 60_000L,
                appsRestricted = "INSTAGRAM,YOUTUBE",
                completed = true
            ),
            DetoxSessionEntity(
                mode = "QUICK",
                startTime = 2_000L,
                endTime = 2_000L + 15 * 60_000L,
                plannedDurationMillis = 15 * 60_000L,
                actualDurationMillis = 10 * 60_000L,
                appsRestricted = "INSTAGRAM",
                completed = false // incomplete sessions must NOT award XP
            )
        ) // 30 completed mins -> 60 XP

        val streak = StreakRecordEntity(
            currentStreak = 3,
            detoxCurrentStreak = 2
        ) // 5 combined streak days -> 125 XP

        val achievements = listOf(
            AchievementEntity(achievementType = "FIRST_GOAL_MET", unlockedAt = 1_000L),
            AchievementEntity(achievementType = "DETOX_STARTER", unlockedAt = 2_000L)
        ) // 2 achievements -> 80 XP

        // Total XP = 100 + 60 + 125 + 80 = 365 XP
        // Lv 1 span = 100 (remaining 265)
        // Lv 2 span = 150 (remaining 115)
        // Lv 3 span = 200 (115 / 200 -> level 3, 85 XP to level 4)
        val result = useCase.evaluate(
            summaries = summaries,
            detoxHistory = detoxHistory,
            streak = streak,
            unlockedAchievements = achievements,
            todaySummary = summaries.last(),
            effectiveDailyGoal = 100,
            todayCompletedDetoxMinutes = 30,
            dailyDetoxGoalMinutes = 60,
            isTodayDailyGoalAchieved = true,
            isTodayDetoxCompleted = true
        )

        assertEquals(365, result.totalXp)
        assertEquals(3, result.level)
        assertEquals("Focus Apprentice", result.rankTitle)
        assertEquals(115, result.xpIntoCurrentLevel)
        assertEquals(200, result.xpRequiredForNextLevel)
        assertEquals(85, result.xpToNextLevel)
        assertEquals(100, result.xpBreakdown.goalDaysXp)
        assertEquals(60, result.xpBreakdown.detoxMinutesXp)
        assertEquals(125, result.xpBreakdown.streakBonusXp)
        assertEquals(80, result.xpBreakdown.achievementsXp)
    }

    @Test
    fun dailyQuests_trackCompletionAndOverLimitStatesAccurately() {
        val overLimitSummary = DailySummaryEntity(date = "2026-05-03", totalVideos = 125, goal = 100, goalAchieved = false)
        val overLimitState = useCase.evaluate(
            summaries = listOf(overLimitSummary),
            detoxHistory = emptyList(),
            streak = StreakRecordEntity(currentStreak = 0, detoxCurrentStreak = 1),
            unlockedAchievements = emptyList(),
            todaySummary = overLimitSummary,
            effectiveDailyGoal = 100,
            todayCompletedDetoxMinutes = 60,
            dailyDetoxGoalMinutes = 60,
            isTodayDailyGoalAchieved = false,
            isTodayDetoxCompleted = true
        )

        val capQuest = overLimitState.dailyQuests.first { it.id == DailyQuestId.MINDFUL_CAP }
        val detoxQuest = overLimitState.dailyQuests.first { it.id == DailyQuestId.FOCUS_BLOCK }
        val streakQuest = overLimitState.dailyQuests.first { it.id == DailyQuestId.STREAK_KEEPER }

        assertFalse(capQuest.isCompleted)
        assertFalse(capQuest.isActionable)
        assertTrue(detoxQuest.isCompleted)
        assertEquals(1f, detoxQuest.progressFraction, 0.001f)
        assertTrue(streakQuest.isCompleted)
        assertEquals(2, overLimitState.completedDailyQuestCount)
    }

    @Test
    fun highXp_reachesZenMasterRank() {
        assertEquals("Mindful Novice", EvaluateGamificationUseCase.rankTitleForLevel(1))
        assertEquals("Scroll Spotter", EvaluateGamificationUseCase.rankTitleForLevel(2))
        assertEquals("Calm Strategist", EvaluateGamificationUseCase.rankTitleForLevel(4))
        assertEquals("Flow Keeper", EvaluateGamificationUseCase.rankTitleForLevel(6))
        assertEquals("Focus Guardian", EvaluateGamificationUseCase.rankTitleForLevel(9))
        assertEquals("Attention Architect", EvaluateGamificationUseCase.rankTitleForLevel(12))
        assertEquals("Zen Master", EvaluateGamificationUseCase.rankTitleForLevel(15))
    }
}
