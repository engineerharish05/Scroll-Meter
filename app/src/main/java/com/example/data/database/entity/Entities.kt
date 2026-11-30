package com.example.data.database.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "video_events",
    indices = [
        Index(value = ["timestamp"]),
        Index(value = ["dayKey"]),
        Index(value = ["deduplicationKey"])
    ]
)
data class VideoEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val appPackage: String,
    val platform: String,
    val feedType: String,
    val timestamp: Long,
    val dayKey: String,
    val confidence: String,
    val detectionMethod: String,
    val deduplicationKey: String,
    val eventType: String,
    val isManualCorrection: Boolean = false,
    val correctionValue: Int = 1,
    val dataBytes: Long = 0L,
    val dataMeasuredByOs: Boolean = false
)

@Entity(
    tableName = "sessions",
    indices = [Index(value = ["dayKey"]), Index(value = ["startTime"])]
)
data class SessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val appPackage: String,
    val platform: String,
    val feedType: String,
    val dayKey: String,
    val startTime: Long,
    val endTime: Long,
    val durationSeconds: Long,
    val videoCount: Int,
    val dataBytes: Long = 0L
)

@Entity(tableName = "daily_summaries")
data class DailySummaryEntity(
    @PrimaryKey val date: String,
    val totalVideos: Int = 0,
    val instagramCount: Int = 0,
    val youtubeCount: Int = 0,
    val facebookCount: Int = 0,
    val estimatedDurationSeconds: Long = 0L,
    val goal: Int = 100,
    val goalAchieved: Boolean = true,
    val correctionTotal: Int = 0,
    val totalDataBytes: Long = 0L,
    val instagramDataBytes: Long = 0L,
    val youtubeDataBytes: Long = 0L,
    val facebookDataBytes: Long = 0L,
    val hasOsMeasuredData: Boolean = false
)

@Entity(tableName = "goals")
data class GoalEntity(
    @PrimaryKey val id: Int = 1,
    val globalGoal: Int = 100,
    val instagramGoal: Int = 50,
    val youtubeGoal: Int = 50,
    val facebookGoal: Int = 40,
    val adaptiveGoalEnabled: Boolean = false,
    val adaptivePaused: Boolean = false,
    val baseline: Int = 150,
    val reductionPercentage: Int = 10,
    val adaptiveStartEpochDay: Long = 0L
)

@Entity(tableName = "detox_sessions")
data class DetoxSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val mode: String,
    val startTime: Long,
    val endTime: Long,
    val plannedDurationMillis: Long,
    val actualDurationMillis: Long = 0L,
    val appsRestricted: String, // comma-separated ShortVideoPlatform names
    val completed: Boolean = false,
    val isActive: Boolean = false,
    val exitReason: String = ""
)

@Entity(tableName = "streak_records")
data class StreakRecordEntity(
    @PrimaryKey val id: Int = 1,
    val currentStreak: Int = 0,
    val longestStreak: Int = 0,
    val lastSuccessfulDate: String = "",
    val detoxCurrentStreak: Int = 0,
    val detoxLongestStreak: Int = 0,
    val lastDetoxCompletedDate: String = ""
)

@Entity(tableName = "block_rules")
data class BlockRuleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val platform: String, // INSTAGRAM, YOUTUBE, FACEBOOK, or ALL
    val feedType: String, // REELS, SHORTS, ALL
    val triggerType: String, // DAILY_LIMIT_REACHED, SCHEDULED_BLOCK, DETOX_SESSION, MANUAL_BLOCK, CHALLENGE_RESTRICTION
    val threshold: Int = 0,
    val scheduleStartMinute: Int = 21 * 60, // e.g., 21:00
    val scheduleEndMinute: Int = 7 * 60,    // e.g., 07:00
    val label: String = "",
    val durationMinutes: Int = 0,
    val enabled: Boolean = true
)

@Entity(tableName = "achievements")
data class AchievementEntity(
    @PrimaryKey val achievementType: String,
    val unlockedAt: Long,
    val metadata: String = ""
)

/**
 * Normalized per-day, per-platform, per-feed-type scroll interaction aggregate table.
 * Persists daily scroll counts locally for fast date-range and platform analytics reporting.
 */
@Entity(
    tableName = "daily_scroll_interactions",
    primaryKeys = ["date", "platform", "feedType"],
    indices = [
        Index(value = ["date"]),
        Index(value = ["platform"])
    ]
)
data class DailyScrollInteractionEntity(
    val date: String,
    val appPackage: String,
    val platform: String,
    val feedType: String,
    val scrollInteractionCount: Int = 0,
    val manualAdjustmentDelta: Int = 0,
    val sessionCount: Int = 0,
    val estimatedSeconds: Long = 0L,
    val firstInteractionAt: Long = 0L,
    val lastInteractionAt: Long = 0L,
    val updatedAt: Long = 0L
) {
    val effectiveTotalCount: Int
        get() = (scrollInteractionCount + manualAdjustmentDelta).coerceAtLeast(0)
}

/**
 * Hourly scroll interaction bucket (0..23) per local calendar day and platform.
 * Enables multi-day, weekly, and monthly peak-hour analytics without scanning raw events.
 */
@Entity(
    tableName = "hourly_scroll_buckets",
    primaryKeys = ["date", "hourOfDay", "platform"],
    indices = [
        Index(value = ["date"]),
        Index(value = ["hourOfDay"])
    ]
)
data class HourlyScrollBucketEntity(
    val date: String,
    val hourOfDay: Int,
    val platform: String,
    val scrollCount: Int = 0,
    val updatedAt: Long = 0L
)
