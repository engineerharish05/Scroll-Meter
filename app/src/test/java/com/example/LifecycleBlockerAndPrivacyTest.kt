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
import com.example.domain.model.BlockDecision
import com.example.domain.model.BlockTriggerType
import com.example.domain.model.ConfidenceLevel
import com.example.domain.model.DecisionReasonCode
import com.example.domain.model.DetectionMethod
import com.example.domain.model.FeedType
import com.example.domain.model.ForegroundBlockerMode
import com.example.domain.model.ScreenClassification
import com.example.domain.model.ShortVideoPlatform
import com.example.domain.model.SocialMediaApp
import com.example.domain.model.TransitionMachineState
import com.example.domain.usecase.ApplyBlockRuleUseCase
import com.example.domain.usecase.DetectShortVideoFeedUseCase
import com.example.domain.usecase.DetectVideoTransitionUseCase
import com.example.domain.usecase.EvaluateDailyLimitUseCase
import com.example.domain.usecase.EvaluateStreakUseCase
import com.example.tracking.accessibility.AccessibilityEventProcessor
import com.example.tracking.accessibility.EventProcessorStore
import com.example.tracking.accessibility.SocialMediaForegroundMonitor
import com.example.tracking.deduplication.EventDeduplicator
import com.example.tracking.detection.ConfidenceScorer
import com.example.tracking.detection.DetectionDiagnosticsLogger
import com.example.tracking.detection.facebook.FacebookDetector
import com.example.tracking.detection.instagram.InstagramDetector
import com.example.tracking.detection.youtube.YouTubeDetector
import com.example.tracking.transition.TransitionDetector
import com.example.utils.ClockProvider
import com.example.utils.DateTimeUtils
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.TimeZone

/**
 * Tests service recovery/interruption lifecycle, strict feed-only blocker safety invariants,
 * foreground guard separation, emergency override/snooze, and privacy guarantees (PART 3.4 & 3.5).
 */
class LifecycleBlockerAndPrivacyTest {

    private class FixedClock(var now: Long) : ClockProvider {
        override fun nowMillis(): Long = now
        override fun timeZone(): TimeZone = TimeZone.getTimeZone("UTC")
    }

    private class MinimalStore(
        private val clock: FixedClock,
        var settings: AppSettings = AppSettings(dataUsageTrackingEnabled = false),
        var goal: GoalEntity = GoalEntity(globalGoal = 10),
        var summary: DailySummaryEntity? = null,
        var activeDetox: DetoxSessionEntity? = null,
        var rules: List<BlockRuleEntity> = emptyList()
    ) : EventProcessorStore {
        override suspend fun getSettings(): AppSettings = settings
        override suspend fun getGoalSnapshot(): GoalEntity = goal
        override fun computeEffectiveDailyGoal(goal: GoalEntity, dayKey: String): Int = goal.globalGoal
        override suspend fun getSummaryForDate(dayKey: String): DailySummaryEntity? = summary
        override suspend fun getAllSummaries(): List<DailySummaryEntity> = listOfNotNull(summary)
        override suspend fun getActiveDetox(): DetoxSessionEntity? = activeDetox
        override suspend fun getCompletedDetoxSessions(): List<DetoxSessionEntity> = emptyList()
        override suspend fun getEnabledBlockRules(): List<BlockRuleEntity> = rules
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
        ): RecordVideoResult {
            val dayKey = DateTimeUtils.dayKey(timestampMillis, clock.timeZone())
            val next = (summary ?: DailySummaryEntity(date = dayKey, goal = goal.globalGoal)).let {
                it.copy(totalVideos = it.totalVideos + 1)
            }
            summary = next
            return RecordVideoResult(next, true)
        }
    }

    @Test
    fun `feed-only blocker NEVER fires on PROBABLE_FEED, UNKNOWN, Home, or Comments, and ONLY fires on CONFIRMED_FEED`() = runBlocking {
        val clock = FixedClock(1_700_000_000_000L)
        val dayKey = DateTimeUtils.dayKey(clock.now, clock.timeZone())
        val store = MinimalStore(
            clock = clock,
            goal = GoalEntity(globalGoal = 5),
            summary = DailySummaryEntity(date = dayKey, totalVideos = 10, goal = 5), // Limit already exceeded!
            rules = listOf(
                BlockRuleEntity(
                    id = 1L,
                    platform = "ALL",
                    feedType = "ALL",
                    triggerType = BlockTriggerType.DAILY_LIMIT_REACHED.name,
                    enabled = true,
                    label = "Daily limit"
                )
            )
        )
        val blockDecisions = mutableListOf<BlockDecision>()
        val processor = AccessibilityEventProcessor(
            store = store,
            detectShortVideoFeed = DetectShortVideoFeedUseCase(
                listOf(InstagramDetector(), YouTubeDetector(), FacebookDetector())
            ),
            detectVideoTransition = DetectVideoTransitionUseCase(
                transitionDetector = TransitionDetector(stabilizationWindowMillis = 200L),
                confidenceScorer = ConfidenceScorer()
            ),
            deduplicator = EventDeduplicator(),
            evaluateDailyLimit = EvaluateDailyLimitUseCase(),
            evaluateStreak = EvaluateStreakUseCase(),
            applyBlockRule = ApplyBlockRuleUseCase(clock),
            diagnosticsLogger = DetectionDiagnosticsLogger(),
            clock = clock
        ).apply {
            onBlockStateChanged = { decision, _ -> blockDecisions.add(decision) }
        }

        // 1. PROBABLE_FEED (tab selected alone) -> MUST NOT BLOCK!
        processor.processSignal(
            AccessibilitySignalSnapshot(
                packageName = "com.instagram.android",
                eventType = AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED,
                eventTypeName = "TYPE_WINDOW_CONTENT_CHANGED",
                selectedTabLabels = setOf("reels"),
                timestampMillis = clock.now,
                monotonicTimeMillis = 1_000L
            )
        )
        assertFalse(processor.liveState.value.blockDecision.shouldBlock)

        // 2. UNKNOWN screen -> MUST NOT BLOCK!
        processor.processSignal(
            AccessibilitySignalSnapshot(
                packageName = "com.instagram.android",
                eventType = AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED,
                eventTypeName = "TYPE_WINDOW_CONTENT_CHANGED",
                timestampMillis = clock.now + 200L,
                monotonicTimeMillis = 1_200L
            )
        )
        assertFalse(processor.liveState.value.blockDecision.shouldBlock)

        // 3. Home feed -> MUST NOT BLOCK!
        processor.processSignal(
            AccessibilitySignalSnapshot(
                packageName = "com.instagram.android",
                eventType = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED,
                eventTypeName = "TYPE_WINDOW_STATE_CHANGED",
                viewResourceIds = setOf("main_feed_recycler"),
                selectedTabLabels = setOf("home"),
                timestampMillis = clock.now + 400L,
                monotonicTimeMillis = 1_400L
            )
        )
        assertFalse(processor.liveState.value.blockDecision.shouldBlock)

        // 4. Comments overlay -> MUST NOT BLOCK!
        processor.processSignal(
            AccessibilitySignalSnapshot(
                packageName = "com.instagram.android",
                eventType = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED,
                eventTypeName = "TYPE_WINDOW_STATE_CHANGED",
                viewResourceIds = setOf("clips_viewer_view_pager", "comment_composer"),
                structuralHints = setOf("comments_sheet"),
                timestampMillis = clock.now + 600L,
                monotonicTimeMillis = 1_600L
            )
        )
        assertFalse(processor.liveState.value.blockDecision.shouldBlock)

        // 5. CONFIRMED_FEED -> MUST BLOCK!
        processor.processSignal(
            AccessibilitySignalSnapshot(
                packageName = "com.instagram.android",
                eventType = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED,
                eventTypeName = "TYPE_WINDOW_STATE_CHANGED",
                viewResourceIds = setOf("clips_viewer_view_pager", "clips_video_container"),
                selectedTabLabels = setOf("reels"),
                structuralHints = setOf("vertical_pager"),
                timestampMillis = clock.now + 800L,
                monotonicTimeMillis = 1_800L
            )
        )
        assertTrue(processor.liveState.value.blockDecision.shouldBlock)
        assertEquals(BlockTriggerType.DAILY_LIMIT_REACHED, processor.liveState.value.blockDecision.triggerType)

        // 6. Emergency override suppresses feed block immediately
        store.settings = store.settings.copy(emergencyOverrideUntil = clock.now + 300_000L)
        processor.processSignal(
            AccessibilitySignalSnapshot(
                packageName = "com.instagram.android",
                eventType = AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED,
                eventTypeName = "TYPE_WINDOW_CONTENT_CHANGED",
                viewResourceIds = setOf("clips_viewer_view_pager", "clips_video_container"),
                selectedTabLabels = setOf("reels"),
                structuralHints = setOf("vertical_pager"),
                timestampMillis = clock.now + 1_000L,
                monotonicTimeMillis = 2_000L
            )
        )
        assertFalse(processor.liveState.value.blockDecision.shouldBlock)
    }

    @Test
    fun `service disconnect, interruption, and reconnect recover cleanly without ghost blocks or phantom counts`() = runBlocking {
        val clock = FixedClock(1_700_000_000_000L)
        val store = MinimalStore(clock = clock)
        val processor = AccessibilityEventProcessor(
            store = store,
            detectShortVideoFeed = DetectShortVideoFeedUseCase(listOf(InstagramDetector(), YouTubeDetector(), FacebookDetector())),
            detectVideoTransition = DetectVideoTransitionUseCase(TransitionDetector(stabilizationWindowMillis = 200L, recoveryGraceMillis = 1_000L), ConfidenceScorer()),
            deduplicator = EventDeduplicator(),
            evaluateDailyLimit = EvaluateDailyLimitUseCase(),
            evaluateStreak = EvaluateStreakUseCase(),
            applyBlockRule = ApplyBlockRuleUseCase(clock),
            diagnosticsLogger = DetectionDiagnosticsLogger(),
            clock = clock
        )

        // Reconnect enters recovery mode
        processor.onServiceConnectedOrRecovered(nowMonotonicMillis = 5_000L)
        assertEquals(TransitionMachineState.RECOVERING_AFTER_SERVICE_RESTART, processor.liveState.value.machineState)
        assertEquals(DecisionReasonCode.SERVICE_RECOVERY_GRACE, processor.liveState.value.lastReasonCode)

        // Event inside feed during recovery must NOT count
        val counted = processor.processSignal(
            AccessibilitySignalSnapshot(
                packageName = "com.instagram.android",
                eventType = AccessibilityEvent.TYPE_VIEW_SCROLLED,
                eventTypeName = "TYPE_VIEW_SCROLLED",
                viewResourceIds = setOf("clips_viewer_view_pager", "clips_video_container"),
                selectedTabLabels = setOf("reels"),
                structuralHints = setOf("vertical_pager"),
                videoStructuralToken = "clip_active",
                scrollIndex = 2,
                itemCount = 20,
                scrollDeltaY = 400,
                timestampMillis = clock.now,
                monotonicTimeMillis = 5_400L
            )
        )
        assertFalse(counted)

        // Interruption clears block and resets to OUTSIDE_FEED
        processor.onServiceInterrupted()
        assertEquals(TransitionMachineState.OUTSIDE_FEED, processor.liveState.value.machineState)
        assertFalse(processor.liveState.value.blockDecision.shouldBlock)
    }

    @Test
    fun `foreground social guard operates independently and ignores non-social apps`() {
        val monitor = SocialMediaForegroundMonitor()
        val settings = AppSettings(
            foregroundBlockerEnabled = true,
            foregroundBlockerMode = ForegroundBlockerMode.ON_APP_OPEN,
            foregroundBlockerApps = setOf(SocialMediaApp.TIKTOK)
        )

        // Non-social banking app is NEVER blocked or tracked
        val bankEval = monitor.onAccessibilitySignal(
            packageName = "com.example.banking",
            isWindowStateChanged = true,
            isScrollEvent = false,
            timestampMillis = 1_000L,
            settings = settings,
            ownPackageName = "com.rishinnovations.scrollmeter"
        )
        assertFalse(bankEval.blockDecision.shouldBlock)
        assertEquals(null, bankEval.detectedSocialApp)

        // Selected social app triggers foreground guard independently of feed-only detectors
        val tiktokEval = monitor.onAccessibilitySignal(
            packageName = "com.zhiliaoapp.musically",
            isWindowStateChanged = true,
            isScrollEvent = false,
            timestampMillis = 2_000L,
            settings = settings,
            ownPackageName = "com.rishinnovations.scrollmeter"
        )
        assertTrue(tiktokEval.blockDecision.shouldBlock)
        assertEquals(BlockTriggerType.FOREGROUND_APP_PAUSE, tiktokEval.blockDecision.triggerType)

        // Snooze suppresses foreground guard cleanly
        val snoozedSettings = settings.copy(foregroundSnoozeUntilMillis = 302_000L)
        monitor.onSnoozed(2_500L)
        val afterSnooze = monitor.onAccessibilitySignal(
            packageName = "com.zhiliaoapp.musically",
            isWindowStateChanged = true,
            isScrollEvent = false,
            timestampMillis = 3_000L,
            settings = snoozedSettings,
            ownPackageName = "com.rishinnovations.scrollmeter"
        )
        assertFalse(afterSnooze.blockDecision.shouldBlock)
    }

    @Test
    fun `diagnostics logger sanitizes notes, honors disable toggle, and exports privacy-safe local report`() {
        val logger = DetectionDiagnosticsLogger(maxEntries = 5)
        logger.recordEvent(
            packageName = "com.instagram.android",
            detectorName = "InstagramDetector",
            screenClassification = ScreenClassification.INSTAGRAM_REELS_VIEWER,
            inShortVideoFeed = true,
            eventTypeName = "TYPE_VIEW_SCROLLED",
            transitionDetected = true,
            transitionSummary = "New video confirmed",
            countIncremented = true,
            confidence = ConfidenceLevel.HIGH,
            deduplicationStatus = "Unique",
            detailNote = "Line1\nLine2 with structural summary",
            timestampMillis = 1_700_000_000_000L,
            reasonCode = DecisionReasonCode.NEW_VIDEO_CONFIRMED,
            stateMachineState = TransitionMachineState.VIDEO_CONFIRMED
        )

        val report = logger.exportSanitizedReport()
        assertTrue(report.contains("ScrollMeter Local Privacy-Safe Diagnostics Report"))
        assertTrue(report.contains("NEW_VIDEO_CONFIRMED"))
        assertTrue(report.contains("VIDEO_CONFIRMED"))
        assertFalse(logger.snapshot.value.recentLogs.first().detailNote.contains("\n"))

        // Disabling logging suppresses further entries
        logger.setLoggingEnabled(false)
        logger.recordEvent(
            packageName = "com.instagram.android",
            detectorName = "InstagramDetector",
            screenClassification = ScreenClassification.INSTAGRAM_REELS_VIEWER,
            inShortVideoFeed = true,
            eventTypeName = "TYPE_VIEW_SCROLLED",
            transitionDetected = false,
            transitionSummary = "Should not log",
            countIncremented = false,
            confidence = ConfidenceLevel.LOW,
            deduplicationStatus = "Ignored",
            detailNote = "Disabled",
            timestampMillis = 1_700_000_005_000L
        )
        assertEquals(1, logger.snapshot.value.recentLogs.size)
    }
}
