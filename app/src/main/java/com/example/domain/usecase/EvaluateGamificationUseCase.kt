package com.example.domain.usecase

import com.example.data.database.entity.AchievementEntity
import com.example.data.database.entity.DailySummaryEntity
import com.example.data.database.entity.DetoxSessionEntity
import com.example.data.database.entity.StreakRecordEntity

enum class DailyQuestId {
    MINDFUL_CAP,
    FOCUS_BLOCK,
    STREAK_KEEPER
}

data class DailyQuest(
    val id: DailyQuestId,
    val title: String,
    val subtitle: String,
    val progressText: String,
    val progressFraction: Float,
    val xpReward: Int,
    val isCompleted: Boolean,
    val isActionable: Boolean = true,
    val actionLabel: String = ""
)

data class XpBreakdown(
    val goalDaysCount: Int = 0,
    val goalDaysXp: Int = 0,
    val completedDetoxMinutes: Int = 0,
    val detoxMinutesXp: Int = 0,
    val activeStreakDays: Int = 0,
    val streakBonusXp: Int = 0,
    val unlockedAchievementsCount: Int = 0,
    val achievementsXp: Int = 0
)

data class GamificationState(
    val level: Int = 1,
    val rankTitle: String = "Mindful Novice",
    val totalXp: Int = 0,
    val xpIntoCurrentLevel: Int = 0,
    val xpRequiredForNextLevel: Int = 100,
    val levelProgress: Float = 0f,
    val xpToNextLevel: Int = 100,
    val dailyQuests: List<DailyQuest> = emptyList(),
    val completedDailyQuestCount: Int = 0,
    val xpBreakdown: XpBreakdown = XpBreakdown()
)

/**
 * Pure, deterministic Gamification Engine derived strictly from real local Room records.
 * Zero hardcoded or fabricated scores; zero schema migrations required.
 */
class EvaluateGamificationUseCase {

    companion object {
        const val XP_PER_GOAL_ACHIEVED_DAY = 50
        const val XP_PER_DETOX_MINUTE = 2
        const val XP_PER_ACTIVE_STREAK_DAY = 25
        const val XP_PER_ACHIEVEMENT = 40

        const val QUEST_XP_MINDFUL_CAP = 50
        const val QUEST_XP_FOCUS_BLOCK = 30
        const val QUEST_XP_STREAK_KEEPER = 25

        fun xpForLevelSpan(level: Int): Int {
            val safeLevel = level.coerceAtLeast(1)
            return 100 + 50 * (safeLevel - 1)
        }

        fun rankTitleForLevel(level: Int): String = when {
            level <= 1 -> "Mindful Novice"
            level == 2 -> "Scroll Spotter"
            level == 3 -> "Focus Apprentice"
            level in 4..5 -> "Calm Strategist"
            level in 6..7 -> "Flow Keeper"
            level in 8..9 -> "Focus Guardian"
            level in 10..14 -> "Attention Architect"
            else -> "Zen Master"
        }
    }

    fun evaluate(
        summaries: List<DailySummaryEntity>,
        detoxHistory: List<DetoxSessionEntity>,
        streak: StreakRecordEntity,
        unlockedAchievements: List<AchievementEntity>,
        todaySummary: DailySummaryEntity?,
        effectiveDailyGoal: Int,
        todayCompletedDetoxMinutes: Int,
        dailyDetoxGoalMinutes: Int,
        isTodayDailyGoalAchieved: Boolean,
        isTodayDetoxCompleted: Boolean
    ): GamificationState {
        // 1. Deterministic XP Sources from Real Local Records
        val achievedGoalDays = summaries.count { it.goalAchieved }
        val goalDaysXp = achievedGoalDays * XP_PER_GOAL_ACHIEVED_DAY

        val totalCompletedDetoxMins = detoxHistory
            .filter { it.completed }
            .sumOf { session ->
                val dur = if (session.actualDurationMillis > 0L) {
                    session.actualDurationMillis
                } else {
                    session.plannedDurationMillis
                }
                (dur / 60_000L).toInt().coerceAtLeast(1)
            }
        val detoxMinutesXp = totalCompletedDetoxMins * XP_PER_DETOX_MINUTE

        val combinedActiveStreakDays =
            streak.currentStreak.coerceAtLeast(0) + streak.detoxCurrentStreak.coerceAtLeast(0)
        val streakBonusXp = combinedActiveStreakDays * XP_PER_ACTIVE_STREAK_DAY

        val unlockedCount = unlockedAchievements.size
        val achievementsXp = unlockedCount * XP_PER_ACHIEVEMENT

        val totalXp = (goalDaysXp + detoxMinutesXp + streakBonusXp + achievementsXp).coerceAtLeast(0)

        // 2. Progressive Focus Level Curve: Lv1 span = 100, Lv2 = 150, Lv3 = 200, ...
        var level = 1
        var remainingXp = totalXp
        var requiredForNext = xpForLevelSpan(level)
        while (remainingXp >= requiredForNext) {
            remainingXp -= requiredForNext
            level += 1
            requiredForNext = xpForLevelSpan(level)
        }
        val levelProgress = (remainingXp.toFloat() / requiredForNext.toFloat()).coerceIn(0f, 1f)
        val xpToNextLevel = (requiredForNext - remainingXp).coerceAtLeast(0)

        // 3. Today's 3 Live Daily Quests
        val safeGoal = effectiveDailyGoal.coerceAtLeast(1)
        val todayCount = (todaySummary?.totalVideos ?: 0).coerceAtLeast(0)
        val isOverLimit = todayCount > safeGoal

        val mindfulCapQuest = DailyQuest(
            id = DailyQuestId.MINDFUL_CAP,
            title = "Mindful Cap",
            subtitle = when {
                isTodayDailyGoalAchieved -> "Today's short-video limit honored"
                isOverLimit -> "Exceeded $safeGoal limit today ($todayCount watched)"
                else -> "Stay at or under $safeGoal videos & claim today"
            },
            progressText = when {
                isTodayDailyGoalAchieved -> "Claimed"
                isOverLimit -> "$todayCount / $safeGoal"
                else -> "$todayCount / $safeGoal"
            },
            progressFraction = when {
                isTodayDailyGoalAchieved -> 1f
                isOverLimit -> 0f
                else -> ((safeGoal - todayCount).toFloat() / safeGoal.toFloat()).coerceIn(0.12f, 0.92f)
            },
            xpReward = QUEST_XP_MINDFUL_CAP,
            isCompleted = isTodayDailyGoalAchieved,
            isActionable = !isTodayDailyGoalAchieved && !isOverLimit,
            actionLabel = if (!isTodayDailyGoalAchieved && !isOverLimit) "Claim" else ""
        )

        val safeDetoxTarget = dailyDetoxGoalMinutes.coerceAtLeast(1)
        val detoxQuestCompleted = todayCompletedDetoxMinutes >= safeDetoxTarget
        val detoxQuestProgress = (todayCompletedDetoxMinutes.toFloat() / safeDetoxTarget.toFloat()).coerceIn(0f, 1f)
        val focusBlockQuest = DailyQuest(
            id = DailyQuestId.FOCUS_BLOCK,
            title = "Focus Block",
            subtitle = if (detoxQuestCompleted) {
                "Daily detox target reached (${todayCompletedDetoxMinutes}m)"
            } else {
                "Complete ${safeDetoxTarget}m of focused Detox today"
            },
            progressText = "${todayCompletedDetoxMinutes}m / ${safeDetoxTarget}m",
            progressFraction = detoxQuestProgress,
            xpReward = QUEST_XP_FOCUS_BLOCK,
            isCompleted = detoxQuestCompleted,
            isActionable = !detoxQuestCompleted,
            actionLabel = if (!detoxQuestCompleted) "Start" else ""
        )

        val hasStreakActivityToday = isTodayDailyGoalAchieved || isTodayDetoxCompleted
        val streakKeeperCompleted = hasStreakActivityToday &&
            (streak.currentStreak > 0 || streak.detoxCurrentStreak > 0)
        val streakKeeperQuest = DailyQuest(
            id = DailyQuestId.STREAK_KEEPER,
            title = "Streak Keeper",
            subtitle = if (streakKeeperCompleted) {
                "Momentum locked • Goal ${streak.currentStreak}d • Detox ${streak.detoxCurrentStreak}d"
            } else {
                "Check in a Daily Goal or complete a Detox session"
            },
            progressText = if (streakKeeperCompleted) "Active" else "0 / 1",
            progressFraction = if (streakKeeperCompleted) 1f else 0f,
            xpReward = QUEST_XP_STREAK_KEEPER,
            isCompleted = streakKeeperCompleted,
            isActionable = true,
            actionLabel = "Vault"
        )

        val quests = listOf(mindfulCapQuest, focusBlockQuest, streakKeeperQuest)

        return GamificationState(
            level = level,
            rankTitle = rankTitleForLevel(level),
            totalXp = totalXp,
            xpIntoCurrentLevel = remainingXp,
            xpRequiredForNextLevel = requiredForNext,
            levelProgress = levelProgress,
            xpToNextLevel = xpToNextLevel,
            dailyQuests = quests,
            completedDailyQuestCount = quests.count { it.isCompleted },
            xpBreakdown = XpBreakdown(
                goalDaysCount = achievedGoalDays,
                goalDaysXp = goalDaysXp,
                completedDetoxMinutes = totalCompletedDetoxMins,
                detoxMinutesXp = detoxMinutesXp,
                activeStreakDays = combinedActiveStreakDays,
                streakBonusXp = streakBonusXp,
                unlockedAchievementsCount = unlockedCount,
                achievementsXp = achievementsXp
            )
        )
    }
}
