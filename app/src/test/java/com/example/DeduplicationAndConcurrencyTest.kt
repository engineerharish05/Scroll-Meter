package com.example

import android.view.accessibility.AccessibilityEvent
import com.example.data.database.entity.BlockRuleEntity
import com.example.data.database.entity.DailySummaryEntity
import com.example.data.database.entity.DetoxSessionEntity
import com.example.data.database.entity.GoalEntity
import com.example.data.database.entity.StreakRecordEntity
import com.example.data.repository.RecordVideoResult
import com.example.domain.model.AccessibilitySignalSnapshot
import com.example.domain.model.AppSettings
import com.example.domain.model.ConfidenceLevel
import com.example.domain.model.DecisionReasonCode
import com.example.domain.model.DetectionMethod
import com.example.domain.model.FeedType
import com.example.domain.model.ShortVideoPlatform
import com.example.domain.usecase.ApplyBlockRuleUseCase
import com.example.domain.usecase.DetectShortVideoFeedUseCase
import com.example.domain.usecase.DetectVideoTransitionUseCase
import com.example.domain.usecase.EvaluateDailyLimitUseCase
import com.example.domain.usecase.EvaluateStreakUseCase
import com.example.tracking.accessibility.AccessibilityEventProcessor
import com.example.tracking.accessibility.EventProcessorStore
import com.example.tracking.deduplication.EventDeduplicator
import com.example.tracking.detection.ConfidenceScorer
import com.example.tracking.detection.DetectionDiagnosticsLogger
import com.example.tracking.detection.facebook.FacebookDetector
import com.example.tracking.detection.instagram.InstagramDetector
import com.example.tracking.detection.youtube.YouTubeDetector
import com.example.tracking.transition.TransitionDetector
import com.example.utils.ClockProvider
import com.example.utils.DateTimeUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.util.TimeZone
import java.util.concurrent.ConcurrentHashMap

/**
 * Tests deduplication edge cases, out-of-order events, concurrent AccessibilityEventProcessor
 * invocations, persistence failure & retry idempotency, and midnight day rollover (PART 3.3).
 */
class DeduplicationAndConcurrencyTest {

    private class FakeClock(var currentMillis: Long) : ClockProvider {
        override fun nowMillis(): Long = currentMillis
        override fun timeZone(): TimeZone = TimeZone.getTimeZone("UTC")
    }

    private class InMemoryEventProcessorStore(
        private val clock: FakeClock
    ) : EventProcessorStore {
        var settings: AppSettings = AppSettings(dataUsageTrackingEnabled = false)
        var goal: GoalEntity = GoalEntity(globalGoal = 50)
        var activeDetox: DetoxSessionEntity? = null
        var blockRules: List<BlockRuleEntity> = emptyList()
        var failNextWrite: Boolean = false

        val summaries = ConcurrentHashMap<String, DailySummaryEntity>()
        val persistedDedupKeys = mutableMapOf<String, Long>()
        var totalInsertAttempts = 0
        var totalSuccessfulInserts = 0

        override suspend fun getSettings(): AppSettings = settings
        override suspend fun getGoalSnapshot(): GoalEntity = goal
        override fun computeEffectiveDailyGoal(goal: GoalEntity, dayKey: String): Int = goal.globalGoal
        override suspend fun getSummaryForDate(dayKey: String): DailySummaryEntity? = summaries[dayKey]
        override suspend fun getAllSummaries(): List<DailySummaryEntity> = summaries.values.sortedByDescending { it.date }
        override suspend fun getActiveDetox(): DetoxSessionEntity? = activeDetox
        override suspend fun getCompletedDetoxSessions(): List<DetoxSessionEntity> = emptyList()
        override suspend fun getEnabledBlockRules(): List<BlockRuleEntity> = blockRules
        override suspend fun saveStreak(record: StreakRecordEntity) = Unit
        override suspend fun evaluateAchievements(
            summaries: List<DailySummaryEntity>,
            goal: GoalEntity,
            streak: StreakRecordEntity,
            completedDetoxCount: Int
        ) = Unit

        override suspend fun recordVideoEventIdempotent(
            appPackage: String,
            platform: ShortVideoPlatform,
            feedType: FeedType,
            timestampMillis: Long,
            confidence: ConfidenceLevel,
            detectionMethod: DetectionMethod,
            deduplicationKey: String,
            eventType: String,
            dataBytes: Long,
            dataMeasuredByOs: Boolean
        ): RecordVideoResult = synchronized(this) {
            totalInsertAttempts++
            if (failNextWrite) {
                failNextWrite = false
                throw IOException("Simulated SQLite disk full error")
            }

            val dayKey = DateTimeUtils.dayKey(timestampMillis, clock.timeZone())
            val existingSummary = summaries[dayKey] ?: DailySummaryEntity(date = dayKey, goal = goal.globalGoal)
            val prevKeyTs = persistedDedupKeys[deduplicationKey]
            if (prevKeyTs != null && (timestampMillis - prevKeyTs) in 0L..10_000L) {
                return@synchronized RecordVideoResult(summary = existingSummary, inserted = false)
            }

            persistedDedupKeys[deduplicationKey] = timestampMillis
            totalSuccessfulInserts++
            val updated = existingSummary.copy(
                totalVideos = existingSummary.totalVideos + 1,
                instagramCount = existingSummary.instagramCount + if (platform == ShortVideoPlatform.INSTAGRAM) 1 else 0,
                youtubeCount = existingSummary.youtubeCount + if (platform == ShortVideoPlatform.YOUTUBE) 1 else 0,
                facebookCount = existingSummary.facebookCount + if (platform == ShortVideoPlatform.FACEBOOK) 1 else 0
            )
            summaries[dayKey] = updated
            RecordVideoResult(summary = updated, inserted = true)
        }
    }

    private fun buildProcessor(clock: FakeClock, store: InMemoryEventProcessorStore): AccessibilityEventProcessor {
        return AccessibilityEventProcessor(
            store = store,
            detectShortVideoFeed = DetectShortVideoFeedUseCase(
                listOf(InstagramDetector(), YouTubeDetector(), FacebookDetector())
            ),
            detectVideoTransition = DetectVideoTransitionUseCase(
                transitionDetector = TransitionDetector(stabilizationWindowMillis = 300L),
                confidenceScorer = ConfidenceScorer()
            ),
            deduplicator = EventDeduplicator(sameTransitionWindowMillis = 10_000L),
            evaluateDailyLimit = EvaluateDailyLimitUseCase(),
            evaluateStreak = EvaluateStreakUseCase(),
            applyBlockRule = ApplyBlockRuleUseCase(clock),
            diagnosticsLogger = DetectionDiagnosticsLogger(),
            dataUsageTracker = null,
            clock = clock
        )
    }

    private fun igSignal(wallMs: Long, monoMs: Long, token: String, index: Int) = AccessibilitySignalSnapshot(
        packageName = "com.instagram.android",
        eventType = AccessibilityEvent.TYPE_VIEW_SCROLLED,
        eventTypeName = "TYPE_VIEW_SCROLLED",
        viewResourceIds = setOf("clips_viewer_view_pager", "clips_video_container"),
        selectedTabLabels = setOf("reels"),
        structuralHints = setOf("vertical_pager"),
        scrollIndex = index,
        itemCount = 100,
        scrollDeltaY = 480,
        videoStructuralToken = token,
        timestampMillis = wallMs,
        monotonicTimeMillis = monoMs
    )

    @Test
    fun `deduplicator handles out-of-order events, window expiry, and two-phase check without premature commit`() {
        val dedup = EventDeduplicator(sameTransitionWindowMillis = 5_000L)

        // Phase 1 check without commit must NOT poison future check if DB fails
        val checkOnly = dedup.check(ShortVideoPlatform.INSTAGRAM, FeedType.REELS, "tok:clip_1", 10_000L)
        assertFalse(checkOnly.isDuplicate)
        val retryAfterDbFailure = dedup.check(ShortVideoPlatform.INSTAGRAM, FeedType.REELS, "tok:clip_1", 10_200L)
        assertFalse(retryAfterDbFailure.isDuplicate)

        // Commit accepted
        dedup.commitAccepted(ShortVideoPlatform.INSTAGRAM, retryAfterDbFailure.deduplicationKey, 10_200L)

        // Same transition within 5s window -> duplicate
        val dup = dedup.check(ShortVideoPlatform.INSTAGRAM, FeedType.REELS, "tok:clip_1", 12_000L)
        assertTrue(dup.isDuplicate)
        assertEquals(DecisionReasonCode.DUPLICATE_EVENT, dup.reasonCode)

        // Out-of-order monotonic timestamp -> rejected safely
        val ooo = dedup.check(ShortVideoPlatform.INSTAGRAM, FeedType.REELS, "tok:clip_2", 9_000L)
        assertTrue(ooo.isDuplicate)
        assertEquals(DecisionReasonCode.OUT_OF_ORDER_EVENT, ooo.reasonCode)

        // Same key after window expires -> allowed again
        val afterWindow = dedup.check(ShortVideoPlatform.INSTAGRAM, FeedType.REELS, "tok:clip_1", 16_000L)
        assertFalse(afterWindow.isDuplicate)
    }

    @Test
    fun `concurrent identical swipe bursts produce exactly one persisted increment`() = runBlocking {
        val clock = FakeClock(1_700_000_000_000L)
        val store = InMemoryEventProcessorStore(clock)
        val processor = buildProcessor(clock, store)

        // Enter & stabilize feed
        assertFalse(processor.processSignal(igSignal(clock.currentMillis, 1_000L, "clip_0", 0)))

        // Fire 12 concurrent duplicate notifications for the exact same transition to clip_1
        val results = (1..12).map { i ->
            async(Dispatchers.Default) {
                processor.processSignal(igSignal(clock.currentMillis + 1_000L + i, 2_000L + i, "clip_1", 1))
            }
        }.awaitAll()

        assertEquals(1, results.count { it })
        assertEquals(1, store.totalSuccessfulInserts)
        assertEquals(1, processor.liveState.value.todayTotal)
    }

    @Test
    fun `database write failure never falsifies live count and never poisons deduplication`() = runBlocking {
        val clock = FakeClock(1_700_000_000_000L)
        val store = InMemoryEventProcessorStore(clock)
        val processor = buildProcessor(clock, store)

        // Stabilize feed
        processor.processSignal(igSignal(clock.currentMillis, 1_000L, "clip_0", 0))

        // Inject DB failure on transition to clip_1
        store.failNextWrite = true
        val failedCount = processor.processSignal(igSignal(clock.currentMillis + 1_000L, 2_000L, "clip_1", 1))
        assertFalse(failedCount)
        assertEquals(0, processor.liveState.value.todayTotal)
        assertEquals(DecisionReasonCode.PERSISTENCE_ERROR, processor.liveState.value.lastReasonCode)

        // Subsequent transition to clip_2 succeeds cleanly with count = 1 (not 2)
        val nextCount = processor.processSignal(igSignal(clock.currentMillis + 2_000L, 3_000L, "clip_2", 2))
        assertTrue(nextCount)
        assertEquals(1, processor.liveState.value.todayTotal)
        assertEquals(1, store.totalSuccessfulInserts)
    }

    @Test
    fun `midnight day rollover cleanly starts a fresh day summary bucket`() = runBlocking {
        // 2026-11-30 23:59:55 UTC
        val day1Millis = 1_796_083_195_000L
        val day2Millis = day1Millis + 10_000L // 2026-12-01 00:00:05 UTC
        val day1Key = DateTimeUtils.dayKey(day1Millis, TimeZone.getTimeZone("UTC"))
        val day2Key = DateTimeUtils.dayKey(day2Millis, TimeZone.getTimeZone("UTC"))
        assertTrue(day1Key != day2Key)

        val clock = FakeClock(day1Millis)
        val store = InMemoryEventProcessorStore(clock)
        val processor = buildProcessor(clock, store)

        // Enter feed and count 1 video before midnight
        processor.processSignal(igSignal(day1Millis, 1_000L, "clip_0", 0))
        assertTrue(processor.processSignal(igSignal(day1Millis + 1_000L, 2_000L, "clip_1", 1)))
        assertEquals(1, store.summaries[day1Key]?.totalVideos)
        assertEquals(1, processor.liveState.value.todayTotal)

        // Cross midnight and count 1 video on new day
        clock.currentMillis = day2Millis
        assertTrue(processor.processSignal(igSignal(day2Millis, 12_000L, "clip_2", 2)))
        assertEquals(1, store.summaries[day1Key]?.totalVideos)
        assertEquals(1, store.summaries[day2Key]?.totalVideos)
        assertEquals(1, processor.liveState.value.todayTotal)
    }
}
