package com.example.data.repository

import androidx.room.withTransaction
import com.example.data.database.ScrollMeterDatabase
import com.example.data.database.dao.HourlyAnalyticsAggregate
import com.example.data.database.dao.PlatformAnalyticsAggregate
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
import com.example.data.preferences.SettingsDataStore
import com.example.domain.model.AppSettings
import com.example.domain.model.BlockTriggerType
import com.example.domain.model.ConfidenceLevel
import com.example.domain.model.DetectionMethod
import com.example.domain.model.FeedType
import com.example.domain.model.ShortVideoPlatform
import com.example.utils.ClockProvider
import com.example.utils.DateTimeUtils
import com.example.utils.SystemClockProvider
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

data class RecordVideoResult(
    val summary: DailySummaryEntity,
    val inserted: Boolean
)

class ScrollMeterRepository(
    private val database: ScrollMeterDatabase,
    val settingsDataStore: SettingsDataStore,
    private val clock: ClockProvider = SystemClockProvider
) {
    private val videoEventDao = database.videoEventDao()
    private val sessionDao = database.sessionDao()
    private val dailySummaryDao = database.dailySummaryDao()
    private val dailyScrollInteractionDao = database.dailyScrollInteractionDao()
    private val hourlyScrollBucketDao = database.hourlyScrollBucketDao()
    private val goalDao = database.goalDao()
    private val detoxSessionDao = database.detoxSessionDao()
    private val streakRecordDao = database.streakRecordDao()
    private val blockRuleDao = database.blockRuleDao()
    private val achievementDao = database.achievementDao()

    companion object {
        const val ESTIMATED_SECONDS_PER_SHORT_VIDEO = 18L
        const val SESSION_MERGE_WINDOW_MILLIS = 3 * 60 * 1000L // 3 minutes gap starts new session
    }

    val settingsFlow: Flow<AppSettings> = settingsDataStore.settingsFlow

    /**
     * Emits the current local calendar dayKey and re-emits automatically when midnight rolls over
     * or timezone changes while the app or overlay service remains alive.
     */
    private fun currentDayKeyFlow(): Flow<String> = flow {
        while (true) {
            emit(DateTimeUtils.dayKey(clock.nowMillis(), clock.timeZone()))
            delay(30_000L)
        }
    }.distinctUntilChanged()

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeTodaySummary(): Flow<DailySummaryEntity?> {
        return currentDayKeyFlow().flatMapLatest { today ->
            dailySummaryDao.observeSummaryForDate(today)
        }
    }

    fun observeSummaryForDate(dayKey: String): Flow<DailySummaryEntity?> =
        dailySummaryDao.observeSummaryForDate(dayKey)

    fun observeRecentSummaries(limit: Int = 30): Flow<List<DailySummaryEntity>> =
        dailySummaryDao.observeRecentSummaries(limit)

    fun observeRecentSessions(limit: Int = 15): Flow<List<SessionEntity>> =
        sessionDao.observeRecentSessions(limit)

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeTodayEvents(): Flow<List<VideoEventEntity>> {
        return currentDayKeyFlow().flatMapLatest { today ->
            videoEventDao.observeEventsForDay(today)
        }
    }

    fun observeRecentEvents(limit: Int = 100): Flow<List<VideoEventEntity>> =
        videoEventDao.observeRecentEvents(limit)

    fun observeDailyScrollInteractions(daysBack: Int = 30): Flow<List<DailyScrollInteractionEntity>> {
        val today = DateTimeUtils.dayKey(clock.nowMillis(), clock.timeZone())
        val start = DateTimeUtils.dayKeyOffset(today, -(daysBack - 1).coerceAtLeast(0), clock.timeZone())
        return dailyScrollInteractionDao.observeDateRange(start, today)
    }

    fun observeHourlyScrollBuckets(daysBack: Int = 30): Flow<List<HourlyScrollBucketEntity>> {
        val today = DateTimeUtils.dayKey(clock.nowMillis(), clock.timeZone())
        val since = DateTimeUtils.dayKeyOffset(today, -(daysBack - 1).coerceAtLeast(0), clock.timeZone())
        return hourlyScrollBucketDao.observeBucketsSince(since)
    }

    fun observePlatformAnalytics(daysBack: Int = 30): Flow<List<PlatformAnalyticsAggregate>> {
        val today = DateTimeUtils.dayKey(clock.nowMillis(), clock.timeZone())
        val since = DateTimeUtils.dayKeyOffset(today, -(daysBack - 1).coerceAtLeast(0), clock.timeZone())
        return dailyScrollInteractionDao.observePlatformAggregatesSince(since)
    }

    fun observeHourlyTotals(daysBack: Int = 30): Flow<List<HourlyAnalyticsAggregate>> {
        val today = DateTimeUtils.dayKey(clock.nowMillis(), clock.timeZone())
        val since = DateTimeUtils.dayKeyOffset(today, -(daysBack - 1).coerceAtLeast(0), clock.timeZone())
        return hourlyScrollBucketDao.observeHourlyTotalsSince(since)
    }

    fun observeGoal(): Flow<GoalEntity> =
        goalDao.observeGoal().map { it ?: GoalEntity() }

    fun observeActiveDetox(): Flow<DetoxSessionEntity?> =
        detoxSessionDao.observeActiveDetox()

    fun observeDetoxHistory(limit: Int = 20): Flow<List<DetoxSessionEntity>> =
        detoxSessionDao.observeHistory(limit)

    fun observeStreak(): Flow<StreakRecordEntity> =
        streakRecordDao.observeStreak().map { it ?: StreakRecordEntity() }

    fun observeBlockRules(): Flow<List<BlockRuleEntity>> =
        blockRuleDao.observeAllRules()

    fun observeAchievements(): Flow<List<AchievementEntity>> =
        achievementDao.observeAchievements()

    suspend fun ensureDefaultsInitialized() {
        if (goalDao.getGoal() == null) {
            goalDao.upsert(GoalEntity())
        }
        if (streakRecordDao.getStreak() == null) {
            streakRecordDao.upsert(StreakRecordEntity())
        }
        if (blockRuleDao.countRules() == 0) {
            // Seed default opt-in block rules (disabled until user enables or limit/detox triggers)
            blockRuleDao.insert(
                BlockRuleEntity(
                    platform = "ALL",
                    feedType = "ALL",
                    triggerType = BlockTriggerType.DAILY_LIMIT_REACHED.name,
                    threshold = 100,
                    label = "Daily goal limit guard",
                    enabled = true
                )
            )
            blockRuleDao.insert(
                BlockRuleEntity(
                    platform = "ALL",
                    feedType = "ALL",
                    triggerType = BlockTriggerType.DETOX_SESSION.name,
                    label = "Active detox enforcement",
                    enabled = true
                )
            )
            blockRuleDao.insert(
                BlockRuleEntity(
                    platform = "ALL",
                    feedType = "ALL",
                    triggerType = BlockTriggerType.SCHEDULED_BLOCK.name,
                    scheduleStartMinute = 21 * 60,
                    scheduleEndMinute = 7 * 60,
                    label = "Night wind-down (9 PM - 7 AM)",
                    enabled = false
                )
            )
        }
    }

    suspend fun getGoalSnapshot(): GoalEntity = goalDao.getGoal() ?: GoalEntity()

    suspend fun saveGoal(goal: GoalEntity) {
        goalDao.upsert(goal)
        recalculateDailySummary(DateTimeUtils.dayKey(clock.nowMillis(), clock.timeZone()))
    }

    suspend fun hasRecentDeduplicationKey(dedupKey: String, sinceMillis: Long): Boolean {
        return videoEventDao.countRecentByDeduplicationKey(dedupKey, sinceMillis) > 0
    }

    suspend fun recordVideoEvent(
        appPackage: String,
        platform: ShortVideoPlatform,
        feedType: FeedType,
        timestampMillis: Long,
        confidence: ConfidenceLevel,
        detectionMethod: DetectionMethod,
        deduplicationKey: String,
        eventType: String,
        dataBytes: Long = 0L,
        dataMeasuredByOs: Boolean = false
    ): DailySummaryEntity {
        return recordVideoEventIdempotent(
            appPackage = appPackage,
            platform = platform,
            feedType = feedType,
            timestampMillis = timestampMillis,
            confidence = confidence,
            detectionMethod = detectionMethod,
            deduplicationKey = deduplicationKey,
            eventType = eventType,
            dataBytes = dataBytes,
            dataMeasuredByOs = dataMeasuredByOs
        ).summary
    }

    /**
     * Atomically checks for an existing duplicate transition key and persists the event,
     * hourly bucket, session, and recalculated daily summary inside a single Room transaction.
     * Guarantees at-most-once counting even across retries or service recovery.
     */
    suspend fun recordVideoEventIdempotent(
        appPackage: String,
        platform: ShortVideoPlatform,
        feedType: FeedType,
        timestampMillis: Long,
        confidence: ConfidenceLevel,
        detectionMethod: DetectionMethod,
        deduplicationKey: String,
        eventType: String,
        dataBytes: Long = 0L,
        dataMeasuredByOs: Boolean = false,
        dedupLookbackMillis: Long = 10_000L
    ): RecordVideoResult = database.withTransaction {
        val dayKey = DateTimeUtils.dayKey(timestampMillis, clock.timeZone())
        val safeBytes = dataBytes.coerceAtLeast(0L)

        if (deduplicationKey.isNotBlank()) {
            val existingCount = videoEventDao.countRecentByDeduplicationKey(
                key = deduplicationKey,
                sinceMillis = (timestampMillis - dedupLookbackMillis).coerceAtLeast(0L)
            )
            if (existingCount > 0) {
                val existingSummary = dailySummaryDao.getSummaryForDate(dayKey)
                    ?: recalculateDailySummary(dayKey)
                return@withTransaction RecordVideoResult(
                    summary = existingSummary,
                    inserted = false
                )
            }
        }

        val event = VideoEventEntity(
            appPackage = appPackage,
            platform = platform.name,
            feedType = feedType.name,
            timestamp = timestampMillis,
            dayKey = dayKey,
            confidence = confidence.name,
            detectionMethod = detectionMethod.name,
            deduplicationKey = deduplicationKey,
            eventType = eventType,
            isManualCorrection = false,
            correctionValue = 1,
            dataBytes = safeBytes,
            dataMeasuredByOs = dataMeasuredByOs
        )
        videoEventDao.insert(event)
        incrementHourlyBucket(dayKey, timestampMillis, platform)
        updateOrCreateSession(appPackage, platform, feedType, dayKey, timestampMillis, safeBytes)
        val summary = recalculateDailySummary(dayKey)
        RecordVideoResult(summary = summary, inserted = true)
    }

    private suspend fun incrementHourlyBucket(
        dayKey: String,
        timestampMillis: Long,
        platform: ShortVideoPlatform
    ) {
        val hour = DateTimeUtils.hourOfDay(timestampMillis, clock.timeZone()).coerceIn(0, 23)
        val existing = hourlyScrollBucketDao.getBucket(dayKey, hour, platform.name)
        val updated = HourlyScrollBucketEntity(
            date = dayKey,
            hourOfDay = hour,
            platform = platform.name,
            scrollCount = (existing?.scrollCount ?: 0) + 1,
            updatedAt = clock.nowMillis()
        )
        hourlyScrollBucketDao.upsert(updated)
    }

    /**
     * Records a manual correction separately from automatic events so raw history is never mutated.
     */
    suspend fun recordManualCorrection(
        platform: ShortVideoPlatform,
        delta: Int,
        timestampMillis: Long = clock.nowMillis()
    ): DailySummaryEntity {
        val dayKey = DateTimeUtils.dayKey(timestampMillis, clock.timeZone())
        val feedType = if (platform == ShortVideoPlatform.YOUTUBE) FeedType.SHORTS else FeedType.REELS
        val event = VideoEventEntity(
            appPackage = platform.packageNames.first(),
            platform = platform.name,
            feedType = feedType.name,
            timestamp = timestampMillis,
            dayKey = dayKey,
            confidence = ConfidenceLevel.HIGH.name,
            detectionMethod = DetectionMethod.MANUAL_CORRECTION.name,
            deduplicationKey = "manual_${platform.name}_$timestampMillis",
            eventType = "MANUAL_CORRECTION",
            isManualCorrection = true,
            correctionValue = delta
        )
        videoEventDao.insert(event)
        return recalculateDailySummary(dayKey)
    }

    private suspend fun updateOrCreateSession(
        appPackage: String,
        platform: ShortVideoPlatform,
        feedType: FeedType,
        dayKey: String,
        timestampMillis: Long,
        dataBytes: Long = 0L
    ) {
        val latest = sessionDao.getLatestSessionForPlatform(platform.name, dayKey)
        if (latest != null && (timestampMillis - latest.endTime) in 0..SESSION_MERGE_WINDOW_MILLIS) {
            val newEnd = maxOf(latest.endTime, timestampMillis)
            val elapsedSec = ((newEnd - latest.startTime) / 1000L)
                .coerceAtLeast((latest.videoCount + 1) * ESTIMATED_SECONDS_PER_SHORT_VIDEO / 2)
            sessionDao.update(
                latest.copy(
                    endTime = newEnd,
                    durationSeconds = elapsedSec,
                    videoCount = latest.videoCount + 1,
                    dataBytes = (latest.dataBytes + dataBytes).coerceAtLeast(0L)
                )
            )
        } else {
            sessionDao.insert(
                SessionEntity(
                    appPackage = appPackage,
                    platform = platform.name,
                    feedType = feedType.name,
                    dayKey = dayKey,
                    startTime = timestampMillis,
                    endTime = timestampMillis,
                    durationSeconds = ESTIMATED_SECONDS_PER_SHORT_VIDEO,
                    videoCount = 1,
                    dataBytes = dataBytes.coerceAtLeast(0L)
                )
            )
        }
    }

    suspend fun recalculateDailySummary(dayKey: String): DailySummaryEntity {
        val events = videoEventDao.getEventsForDay(dayKey)
        val goal = getGoalSnapshot()
        val effectiveGoal = computeEffectiveDailyGoal(goal, dayKey)

        var ig = 0
        var yt = 0
        var fb = 0
        var correctionTotal = 0
        var igDataBytes = 0L
        var ytDataBytes = 0L
        var fbDataBytes = 0L
        var hasOsMeasured = false

        for (event in events) {
            val delta = if (event.isManualCorrection) event.correctionValue else 1
            if (event.isManualCorrection) {
                correctionTotal += delta
            }
            if (event.dataMeasuredByOs) {
                hasOsMeasured = true
            }
            val evBytes = event.dataBytes.coerceAtLeast(0L)
            when (event.platform) {
                ShortVideoPlatform.INSTAGRAM.name -> {
                    ig += delta
                    igDataBytes += evBytes
                }
                ShortVideoPlatform.YOUTUBE.name -> {
                    yt += delta
                    ytDataBytes += evBytes
                }
                ShortVideoPlatform.FACEBOOK.name -> {
                    fb += delta
                    fbDataBytes += evBytes
                }
            }
        }

        ig = ig.coerceAtLeast(0)
        yt = yt.coerceAtLeast(0)
        fb = fb.coerceAtLeast(0)
        val total = (ig + yt + fb).coerceAtLeast(0)
        val estimatedDuration = total * ESTIMATED_SECONDS_PER_SHORT_VIDEO
        val totalDataBytes = (igDataBytes + ytDataBytes + fbDataBytes).coerceAtLeast(0L)

        val summary = DailySummaryEntity(
            date = dayKey,
            totalVideos = total,
            instagramCount = ig,
            youtubeCount = yt,
            facebookCount = fb,
            estimatedDurationSeconds = estimatedDuration,
            goal = effectiveGoal,
            goalAchieved = total <= effectiveGoal,
            correctionTotal = correctionTotal,
            totalDataBytes = totalDataBytes,
            instagramDataBytes = igDataBytes,
            youtubeDataBytes = ytDataBytes,
            facebookDataBytes = fbDataBytes,
            hasOsMeasuredData = hasOsMeasured
        )
        dailySummaryDao.upsert(summary)

        // Keep normalized per-platform daily scroll interaction records in sync for analytics
        val daySessions = sessionDao.getSessionsForDay(dayKey)
        val interactionRows = ScrollAnalyticsAggregator.buildDailyInteractions(
            dayKey = dayKey,
            events = events,
            sessions = daySessions,
            estimatedSecondsPerVideo = ESTIMATED_SECONDS_PER_SHORT_VIDEO,
            nowMillis = clock.nowMillis()
        )
        dailyScrollInteractionDao.deleteForDate(dayKey)
        if (interactionRows.isNotEmpty()) {
            dailyScrollInteractionDao.upsertAll(interactionRows)
        }
        return summary
    }

    fun computeEffectiveDailyGoal(goal: GoalEntity, dayKey: String): Int {
        if (!goal.adaptiveGoalEnabled || goal.adaptivePaused || goal.adaptiveStartEpochDay <= 0L) {
            return goal.globalGoal.coerceAtLeast(1)
        }
        val currentEpochDay = DateTimeUtils.startOfDayMillis(dayKey, clock.timeZone()) / 86_400_000L
        val elapsedWeeks = ((currentEpochDay - goal.adaptiveStartEpochDay) / 7L).coerceAtLeast(0L).toInt()
        val weeklyStep = ((goal.baseline * goal.reductionPercentage) / 100.0).toInt().coerceAtLeast(5)
        val target = goal.baseline - (elapsedWeeks * weeklyStep)
        return target.coerceAtLeast(goal.globalGoal.coerceAtLeast(10))
    }

    suspend fun getSummaryForDate(dayKey: String): DailySummaryEntity? =
        dailySummaryDao.getSummaryForDate(dayKey)

    suspend fun getAllSummaries(): List<DailySummaryEntity> =
        dailySummaryDao.getAllSummaries()

    suspend fun getAllEvents(): List<VideoEventEntity> =
        videoEventDao.getAllEvents()

    suspend fun getAllSessions(): List<SessionEntity> =
        sessionDao.getAllSessions()

    suspend fun getActiveDetox(): DetoxSessionEntity? =
        detoxSessionDao.getActiveDetox()

    suspend fun insertDetox(session: DetoxSessionEntity): Long =
        detoxSessionDao.insert(session)

    suspend fun updateDetox(session: DetoxSessionEntity) =
        detoxSessionDao.update(session)

    suspend fun getCompletedDetoxCount(): Int =
        detoxSessionDao.getCompletedCount()

    suspend fun getCompletedDetoxSessions(): List<DetoxSessionEntity> =
        detoxSessionDao.getCompletedSessions()

    /**
     * Persists today's daily summary snapshot (including 0-video mindful days)
     * so daily goal achievement streaks can be verified and recorded locally.
     */
    suspend fun recordDailyGoalCheckIn(
        dayKey: String = DateTimeUtils.dayKey(clock.nowMillis(), clock.timeZone())
    ): DailySummaryEntity = recalculateDailySummary(dayKey)

    suspend fun saveStreak(record: StreakRecordEntity) =
        streakRecordDao.upsert(record)

    suspend fun getStreak(): StreakRecordEntity =
        streakRecordDao.getStreak() ?: StreakRecordEntity()

    suspend fun getEnabledBlockRules(): List<BlockRuleEntity> =
        blockRuleDao.getEnabledRules()

    suspend fun insertBlockRule(rule: BlockRuleEntity): Long =
        blockRuleDao.insert(rule)

    suspend fun updateBlockRule(rule: BlockRuleEntity) =
        blockRuleDao.update(rule)

    suspend fun deleteBlockRule(id: Long) =
        blockRuleDao.deleteById(id)

    suspend fun unlockAchievement(type: String, timestampMillis: Long, metadata: String = ""): Boolean {
        return achievementDao.insertIfAbsent(
            AchievementEntity(
                achievementType = type,
                unlockedAt = timestampMillis,
                metadata = metadata
            )
        ) != -1L
    }

    suspend fun clearTrackingHistory() {
        videoEventDao.deleteAll()
        sessionDao.deleteAll()
        dailySummaryDao.deleteAll()
        dailyScrollInteractionDao.deleteAll()
        hourlyScrollBucketDao.deleteAll()
        streakRecordDao.upsert(StreakRecordEntity())
    }

    suspend fun deleteAllUserData() {
        videoEventDao.deleteAll()
        sessionDao.deleteAll()
        dailySummaryDao.deleteAll()
        dailyScrollInteractionDao.deleteAll()
        hourlyScrollBucketDao.deleteAll()
        goalDao.deleteAll()
        detoxSessionDao.deleteAll()
        streakRecordDao.deleteAll()
        blockRuleDao.deleteAll()
        achievementDao.deleteAll()
        settingsDataStore.clearAll()
        ensureDefaultsInitialized()
    }

    suspend fun exportLocalHistoryJson(): String {
        val summaries = dailySummaryDao.getAllSummaries()
        val sessions = sessionDao.getAllSessions()
        val detox = detoxSessionDao.observeHistory(100).first()
        val root = JSONObject()
        root.put("app", "ScrollMeter")
        root.put("exportedAtMillis", clock.nowMillis())
        root.put("privacyNote", "Local export contains only aggregated video counts, timestamps, and detox records. No content or personal messages are ever collected.")

        val summariesArray = JSONArray()
        summaries.forEach { s ->
            summariesArray.put(
                JSONObject().apply {
                    put("date", s.date)
                    put("totalVideos", s.totalVideos)
                    put("instagramReels", s.instagramCount)
                    put("youtubeShorts", s.youtubeCount)
                    put("facebookReels", s.facebookCount)
                    put("estimatedDurationSeconds", s.estimatedDurationSeconds)
                    put("goal", s.goal)
                    put("goalAchieved", s.goalAchieved)
                    put("correctionTotal", s.correctionTotal)
                    put("totalDataBytes", s.totalDataBytes)
                    put("instagramDataBytes", s.instagramDataBytes)
                    put("youtubeDataBytes", s.youtubeDataBytes)
                    put("facebookDataBytes", s.facebookDataBytes)
                }
            )
        }
        root.put("dailySummaries", summariesArray)

        val sessionsArray = JSONArray()
        sessions.forEach { s ->
            sessionsArray.put(
                JSONObject().apply {
                    put("platform", s.platform)
                    put("feedType", s.feedType)
                    put("dayKey", s.dayKey)
                    put("startTime", s.startTime)
                    put("endTime", s.endTime)
                    put("durationSeconds", s.durationSeconds)
                    put("videoCount", s.videoCount)
                    put("dataBytes", s.dataBytes)
                }
            )
        }
        root.put("sessions", sessionsArray)

        val detoxArray = JSONArray()
        detox.forEach { d ->
            detoxArray.put(
                JSONObject().apply {
                    put("mode", d.mode)
                    put("startTime", d.startTime)
                    put("endTime", d.endTime)
                    put("plannedDurationMillis", d.plannedDurationMillis)
                    put("completed", d.completed)
                    put("exitReason", d.exitReason)
                }
            )
        }
        root.put("detoxSessions", detoxArray)

        val interactionsArray = JSONArray()
        dailyScrollInteractionDao.getAll().forEach { row ->
            interactionsArray.put(
                JSONObject().apply {
                    put("date", row.date)
                    put("appPackage", row.appPackage)
                    put("platform", row.platform)
                    put("feedType", row.feedType)
                    put("scrollInteractionCount", row.scrollInteractionCount)
                    put("manualAdjustmentDelta", row.manualAdjustmentDelta)
                    put("effectiveTotalCount", row.effectiveTotalCount)
                    put("sessionCount", row.sessionCount)
                    put("estimatedSeconds", row.estimatedSeconds)
                }
            )
        }
        root.put("dailyScrollInteractions", interactionsArray)

        val hourlyArray = JSONArray()
        hourlyScrollBucketDao.getAll().forEach { b ->
            hourlyArray.put(
                JSONObject().apply {
                    put("date", b.date)
                    put("hourOfDay", b.hourOfDay)
                    put("platform", b.platform)
                    put("scrollCount", b.scrollCount)
                }
            )
        }
        root.put("hourlyScrollBuckets", hourlyArray)

        return root.toString(2)
    }
}
