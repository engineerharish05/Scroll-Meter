package com.example.data.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.data.database.dao.AchievementDao
import com.example.data.database.dao.BlockRuleDao
import com.example.data.database.dao.DailyScrollInteractionDao
import com.example.data.database.dao.DailySummaryDao
import com.example.data.database.dao.DetoxSessionDao
import com.example.data.database.dao.GoalDao
import com.example.data.database.dao.HourlyScrollBucketDao
import com.example.data.database.dao.SessionDao
import com.example.data.database.dao.StreakRecordDao
import com.example.data.database.dao.VideoEventDao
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

@Database(
    entities = [
        VideoEventEntity::class,
        SessionEntity::class,
        DailySummaryEntity::class,
        DailyScrollInteractionEntity::class,
        HourlyScrollBucketEntity::class,
        GoalEntity::class,
        DetoxSessionEntity::class,
        StreakRecordEntity::class,
        BlockRuleEntity::class,
        AchievementEntity::class
    ],
    version = 4,
    exportSchema = false
)
abstract class ScrollMeterDatabase : RoomDatabase() {
    abstract fun videoEventDao(): VideoEventDao
    abstract fun sessionDao(): SessionDao
    abstract fun dailySummaryDao(): DailySummaryDao
    abstract fun dailyScrollInteractionDao(): DailyScrollInteractionDao
    abstract fun hourlyScrollBucketDao(): HourlyScrollBucketDao
    abstract fun goalDao(): GoalDao
    abstract fun detoxSessionDao(): DetoxSessionDao
    abstract fun streakRecordDao(): StreakRecordDao
    abstract fun blockRuleDao(): BlockRuleDao
    abstract fun achievementDao(): AchievementDao

    companion object {
        private const val DB_NAME = "scrollmeter_local.db"

        /**
         * Explicit non-destructive migration from v1 to v2 adding local daily scroll interaction
         * and hourly analytics tables and backfilling existing raw video_events rows.
         */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `daily_scroll_interactions` (
                        `date` TEXT NOT NULL,
                        `appPackage` TEXT NOT NULL,
                        `platform` TEXT NOT NULL,
                        `feedType` TEXT NOT NULL,
                        `scrollInteractionCount` INTEGER NOT NULL,
                        `manualAdjustmentDelta` INTEGER NOT NULL,
                        `sessionCount` INTEGER NOT NULL,
                        `estimatedSeconds` INTEGER NOT NULL,
                        `firstInteractionAt` INTEGER NOT NULL,
                        `lastInteractionAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`date`, `platform`, `feedType`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_daily_scroll_interactions_date` ON `daily_scroll_interactions` (`date`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_daily_scroll_interactions_platform` ON `daily_scroll_interactions` (`platform`)"
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `hourly_scroll_buckets` (
                        `date` TEXT NOT NULL,
                        `hourOfDay` INTEGER NOT NULL,
                        `platform` TEXT NOT NULL,
                        `scrollCount` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`date`, `hourOfDay`, `platform`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_hourly_scroll_buckets_date` ON `hourly_scroll_buckets` (`date`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_hourly_scroll_buckets_hourOfDay` ON `hourly_scroll_buckets` (`hourOfDay`)"
                )

                // Backfill daily_scroll_interactions from any pre-existing v1 video_events rows
                db.execSQL(
                    """
                    INSERT OR REPLACE INTO `daily_scroll_interactions` (
                        `date`, `appPackage`, `platform`, `feedType`,
                        `scrollInteractionCount`, `manualAdjustmentDelta`,
                        `sessionCount`, `estimatedSeconds`,
                        `firstInteractionAt`, `lastInteractionAt`, `updatedAt`
                    )
                    SELECT
                        dayKey AS date,
                        MIN(appPackage) AS appPackage,
                        platform,
                        feedType,
                        SUM(CASE WHEN isManualCorrection = 0 THEN 1 ELSE 0 END) AS scrollInteractionCount,
                        SUM(CASE WHEN isManualCorrection = 1 THEN correctionValue ELSE 0 END) AS manualAdjustmentDelta,
                        1 AS sessionCount,
                        MAX(0, SUM(CASE WHEN isManualCorrection = 0 THEN 1 ELSE correctionValue END)) * 18 AS estimatedSeconds,
                        MIN(timestamp) AS firstInteractionAt,
                        MAX(timestamp) AS lastInteractionAt,
                        MAX(timestamp) AS updatedAt
                    FROM video_events
                    GROUP BY dayKey, platform, feedType
                    """.trimIndent()
                )
            }
        }

        /**
         * Non-destructive migration from v2 to v3 adding separate detox streak columns to streak_records.
         */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE `streak_records` ADD COLUMN `detoxCurrentStreak` INTEGER NOT NULL DEFAULT 0"
                )
                db.execSQL(
                    "ALTER TABLE `streak_records` ADD COLUMN `detoxLongestStreak` INTEGER NOT NULL DEFAULT 0"
                )
                db.execSQL(
                    "ALTER TABLE `streak_records` ADD COLUMN `lastDetoxCompletedDate` TEXT NOT NULL DEFAULT ''"
                )
            }
        }

        /**
         * Non-destructive migration from v3 to v4 adding local Reels/Shorts internet data
         * consumption columns to video_events, sessions, and daily_summaries.
         */
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `video_events` ADD COLUMN `dataBytes` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `video_events` ADD COLUMN `dataMeasuredByOs` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `sessions` ADD COLUMN `dataBytes` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `daily_summaries` ADD COLUMN `totalDataBytes` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `daily_summaries` ADD COLUMN `instagramDataBytes` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `daily_summaries` ADD COLUMN `youtubeDataBytes` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `daily_summaries` ADD COLUMN `facebookDataBytes` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `daily_summaries` ADD COLUMN `hasOsMeasuredData` INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATIONS: Array<Migration> = arrayOf(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)

        @Volatile
        private var INSTANCE: ScrollMeterDatabase? = null

        fun getInstance(context: Context): ScrollMeterDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    ScrollMeterDatabase::class.java,
                    DB_NAME
                )
                    .addMigrations(*MIGRATIONS)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
