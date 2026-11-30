package com.example.data.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.database.entity.AchievementEntity
import com.example.data.database.entity.BlockRuleEntity
import com.example.data.database.entity.DailyScrollInteractionEntity
import com.example.data.database.entity.DailySummaryEntity
import com.example.data.database.entity.DetoxSessionEntity
import com.example.data.database.entity.GoalEntity
import com.example.data.database.entity.HourlyScrollBucketEntity
import com.example.data.database.entity.SessionEntity
import com.example.data.database.entity.StreakRecordEntity
import com.example.data.database.entity.VideoEventEntity
import kotlinx.coroutines.flow.Flow

data class PlatformAnalyticsAggregate(
    val platform: String,
    val totalScrolls: Int,
    val totalSessions: Int,
    val totalEstimatedSeconds: Long
)

data class HourlyAnalyticsAggregate(
    val hourOfDay: Int,
    val totalScrolls: Int
)

@Dao
interface VideoEventDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(event: VideoEventEntity): Long

    @Query("SELECT * FROM video_events WHERE dayKey = :dayKey ORDER BY timestamp DESC")
    fun observeEventsForDay(dayKey: String): Flow<List<VideoEventEntity>>

    @Query("SELECT * FROM video_events WHERE dayKey = :dayKey ORDER BY timestamp ASC")
    suspend fun getEventsForDay(dayKey: String): List<VideoEventEntity>

    @Query("SELECT * FROM video_events ORDER BY timestamp DESC LIMIT :limit")
    fun observeRecentEvents(limit: Int = 100): Flow<List<VideoEventEntity>>

    @Query("SELECT * FROM video_events ORDER BY timestamp ASC")
    suspend fun getAllEvents(): List<VideoEventEntity>

    @Query("SELECT COUNT(*) FROM video_events WHERE deduplicationKey = :key AND timestamp >= :sinceMillis")
    suspend fun countRecentByDeduplicationKey(key: String, sinceMillis: Long): Int

    @Query("DELETE FROM video_events")
    suspend fun deleteAll()
}

@Dao
interface SessionDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(session: SessionEntity): Long

    @Update
    suspend fun update(session: SessionEntity)

    @Query("SELECT * FROM sessions ORDER BY endTime DESC LIMIT :limit")
    fun observeRecentSessions(limit: Int = 20): Flow<List<SessionEntity>>

    @Query("SELECT * FROM sessions WHERE dayKey = :dayKey ORDER BY endTime DESC")
    fun observeSessionsForDay(dayKey: String): Flow<List<SessionEntity>>

    @Query("SELECT * FROM sessions WHERE dayKey = :dayKey ORDER BY startTime ASC")
    suspend fun getSessionsForDay(dayKey: String): List<SessionEntity>

    @Query("SELECT * FROM sessions WHERE platform = :platform AND dayKey = :dayKey ORDER BY endTime DESC LIMIT 1")
    suspend fun getLatestSessionForPlatform(platform: String, dayKey: String): SessionEntity?

    @Query("SELECT * FROM sessions ORDER BY startTime ASC")
    suspend fun getAllSessions(): List<SessionEntity>

    @Query("DELETE FROM sessions")
    suspend fun deleteAll()
}

@Dao
interface DailySummaryDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(summary: DailySummaryEntity)

    @Query("SELECT * FROM daily_summaries WHERE date = :date LIMIT 1")
    fun observeSummaryForDate(date: String): Flow<DailySummaryEntity?>

    @Query("SELECT * FROM daily_summaries WHERE date = :date LIMIT 1")
    suspend fun getSummaryForDate(date: String): DailySummaryEntity?

    @Query("SELECT * FROM daily_summaries ORDER BY date DESC LIMIT :limit")
    fun observeRecentSummaries(limit: Int = 30): Flow<List<DailySummaryEntity>>

    @Query("SELECT * FROM daily_summaries ORDER BY date ASC")
    suspend fun getAllSummaries(): List<DailySummaryEntity>

    @Query("DELETE FROM daily_summaries")
    suspend fun deleteAll()
}

@Dao
interface DailyScrollInteractionDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(record: DailyScrollInteractionEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(records: List<DailyScrollInteractionEntity>)

    @Query("SELECT * FROM daily_scroll_interactions WHERE date = :date ORDER BY platform ASC")
    fun observeForDate(date: String): Flow<List<DailyScrollInteractionEntity>>

    @Query("SELECT * FROM daily_scroll_interactions WHERE date BETWEEN :startDate AND :endDate ORDER BY date ASC, platform ASC")
    fun observeDateRange(startDate: String, endDate: String): Flow<List<DailyScrollInteractionEntity>>

    @Query("SELECT * FROM daily_scroll_interactions ORDER BY date DESC, platform ASC")
    suspend fun getAll(): List<DailyScrollInteractionEntity>

    @Query(
        """
        SELECT platform,
               SUM(CASE WHEN (scrollInteractionCount + manualAdjustmentDelta) > 0
                        THEN (scrollInteractionCount + manualAdjustmentDelta) ELSE 0 END) AS totalScrolls,
               SUM(sessionCount) AS totalSessions,
               SUM(estimatedSeconds) AS totalEstimatedSeconds
        FROM daily_scroll_interactions
        WHERE date >= :sinceDate
        GROUP BY platform
        ORDER BY totalScrolls DESC
        """
    )
    fun observePlatformAggregatesSince(sinceDate: String): Flow<List<PlatformAnalyticsAggregate>>

    @Query("DELETE FROM daily_scroll_interactions WHERE date = :date")
    suspend fun deleteForDate(date: String)

    @Query("DELETE FROM daily_scroll_interactions")
    suspend fun deleteAll()
}

@Dao
interface HourlyScrollBucketDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(bucket: HourlyScrollBucketEntity)

    @Query("SELECT * FROM hourly_scroll_buckets WHERE date = :date AND hourOfDay = :hourOfDay AND platform = :platform LIMIT 1")
    suspend fun getBucket(date: String, hourOfDay: Int, platform: String): HourlyScrollBucketEntity?

    @Query("SELECT * FROM hourly_scroll_buckets WHERE date >= :sinceDate ORDER BY date ASC, hourOfDay ASC")
    fun observeBucketsSince(sinceDate: String): Flow<List<HourlyScrollBucketEntity>>

    @Query(
        """
        SELECT hourOfDay, SUM(scrollCount) AS totalScrolls
        FROM hourly_scroll_buckets
        WHERE date >= :sinceDate
        GROUP BY hourOfDay
        ORDER BY hourOfDay ASC
        """
    )
    fun observeHourlyTotalsSince(sinceDate: String): Flow<List<HourlyAnalyticsAggregate>>

    @Query("SELECT * FROM hourly_scroll_buckets ORDER BY date ASC, hourOfDay ASC")
    suspend fun getAll(): List<HourlyScrollBucketEntity>

    @Query("DELETE FROM hourly_scroll_buckets")
    suspend fun deleteAll()
}

@Dao
interface GoalDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(goal: GoalEntity)

    @Query("SELECT * FROM goals WHERE id = 1 LIMIT 1")
    fun observeGoal(): Flow<GoalEntity?>

    @Query("SELECT * FROM goals WHERE id = 1 LIMIT 1")
    suspend fun getGoal(): GoalEntity?

    @Query("DELETE FROM goals")
    suspend fun deleteAll()
}

@Dao
interface DetoxSessionDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(session: DetoxSessionEntity): Long

    @Update
    suspend fun update(session: DetoxSessionEntity)

    @Query("SELECT * FROM detox_sessions WHERE isActive = 1 ORDER BY startTime DESC LIMIT 1")
    fun observeActiveDetox(): Flow<DetoxSessionEntity?>

    @Query("SELECT * FROM detox_sessions WHERE isActive = 1 ORDER BY startTime DESC LIMIT 1")
    suspend fun getActiveDetox(): DetoxSessionEntity?

    @Query("SELECT * FROM detox_sessions ORDER BY startTime DESC LIMIT :limit")
    fun observeHistory(limit: Int = 30): Flow<List<DetoxSessionEntity>>

    @Query("SELECT COUNT(*) FROM detox_sessions WHERE completed = 1")
    suspend fun getCompletedCount(): Int

    @Query("SELECT * FROM detox_sessions WHERE completed = 1 ORDER BY startTime ASC")
    suspend fun getCompletedSessions(): List<DetoxSessionEntity>

    @Query("DELETE FROM detox_sessions")
    suspend fun deleteAll()
}

@Dao
interface StreakRecordDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(record: StreakRecordEntity)

    @Query("SELECT * FROM streak_records WHERE id = 1 LIMIT 1")
    fun observeStreak(): Flow<StreakRecordEntity?>

    @Query("SELECT * FROM streak_records WHERE id = 1 LIMIT 1")
    suspend fun getStreak(): StreakRecordEntity?

    @Query("DELETE FROM streak_records")
    suspend fun deleteAll()
}

@Dao
interface BlockRuleDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(rule: BlockRuleEntity): Long

    @Update
    suspend fun update(rule: BlockRuleEntity)

    @Query("DELETE FROM block_rules WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("SELECT * FROM block_rules ORDER BY id ASC")
    fun observeAllRules(): Flow<List<BlockRuleEntity>>

    @Query("SELECT * FROM block_rules WHERE enabled = 1")
    suspend fun getEnabledRules(): List<BlockRuleEntity>

    @Query("SELECT COUNT(*) FROM block_rules")
    suspend fun countRules(): Int

    @Query("DELETE FROM block_rules")
    suspend fun deleteAll()
}

@Dao
interface AchievementDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIfAbsent(achievement: AchievementEntity): Long

    @Query("SELECT * FROM achievements ORDER BY unlockedAt DESC")
    fun observeAchievements(): Flow<List<AchievementEntity>>

    @Query("SELECT * FROM achievements")
    suspend fun getAllAchievements(): List<AchievementEntity>

    @Query("DELETE FROM achievements")
    suspend fun deleteAll()
}
