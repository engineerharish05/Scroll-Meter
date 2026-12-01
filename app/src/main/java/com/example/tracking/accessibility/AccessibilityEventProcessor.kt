package com.example.tracking.accessibility

import com.example.data.database.entity.BlockRuleEntity
import com.example.data.database.entity.DailySummaryEntity
import com.example.data.database.entity.DetoxSessionEntity
import com.example.data.database.entity.GoalEntity
import com.example.data.database.entity.StreakRecordEntity
import com.example.data.repository.RecordVideoResult
import com.example.data.repository.ScrollMeterRepository
import com.example.domain.model.AccessibilitySignalSnapshot
import com.example.domain.model.AppSettings
import com.example.domain.model.BlockDecision
import com.example.domain.model.ConfidenceLevel
import com.example.domain.model.DecisionReasonCode
import com.example.domain.model.DetectionMethod
import com.example.domain.model.FeedType
import com.example.domain.model.OverlayMode
import com.example.domain.model.ScreenClassification
import com.example.domain.model.ShortVideoPlatform
import com.example.domain.model.TransitionMachineState
import com.example.domain.usecase.ApplyBlockRuleUseCase
import com.example.domain.usecase.CountVideoConsumptionUseCase
import com.example.domain.usecase.DetectShortVideoFeedUseCase
import com.example.domain.usecase.DetectVideoTransitionUseCase
import com.example.domain.usecase.EvaluateAchievementUseCase
import com.example.domain.usecase.EvaluateDailyLimitUseCase
import com.example.domain.usecase.EvaluateStreakUseCase
import com.example.tracking.deduplication.EventDeduplicator
import com.example.tracking.detection.DetectionDiagnosticsLogger
import com.example.tracking.network.DataUsageFormatter
import com.example.tracking.network.ShortVideoDataUsageCalculator
import com.example.tracking.network.ShortVideoDataUsageTracker
import com.example.utils.ClockProvider
import com.example.utils.DateTimeUtils
import com.example.utils.SystemClockProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class LiveTrackingState(
    val foregroundPlatform: ShortVideoPlatform? = null,
    val inShortVideoFeed: Boolean = false,
    val todayTotal: Int = 0,
    val todayDataBytes: Long = 0L,
    val dailyGoal: Int = 100,
    val overlayMode: OverlayMode = OverlayMode.COMPACT,
    val activeDetoxRemainingMillis: Long = 0L,
    val blockDecision: BlockDecision = BlockDecision(shouldBlock = false),
    val machineState: TransitionMachineState = TransitionMachineState.OUTSIDE_FEED,
    val lastReasonCode: DecisionReasonCode = DecisionReasonCode.UNCERTAIN_FEED
)

/**
 * Persistence & settings gateway for [AccessibilityEventProcessor].
 * Allows deterministic pure-JVM unit testing of concurrency, DB write failures,
 * day rollover, and recovery without requiring an Android emulator.
 */
interface EventProcessorStore {
    suspend fun getSettings(): AppSettings
    suspend fun getGoalSnapshot(): GoalEntity
    fun computeEffectiveDailyGoal(goal: GoalEntity, dayKey: String): Int
    suspend fun getSummaryForDate(dayKey: String): DailySummaryEntity?
    suspend fun getAllSummaries(): List<DailySummaryEntity>
    suspend fun getActiveDetox(): DetoxSessionEntity?
    suspend fun getCompletedDetoxSessions(): List<DetoxSessionEntity>
    suspend fun getEnabledBlockRules(): List<BlockRuleEntity>
    suspend fun saveStreak(record: StreakRecordEntity)
    suspend fun evaluateAchievements(
        summaries: List<DailySummaryEntity>,
        goal: GoalEntity,
        streak: StreakRecordEntity,
        completedDetoxCount: Int
    )
    suspend fun recordVideoEventIdempotent(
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
    ): RecordVideoResult
}

class RepositoryEventProcessorStore(
    private val repository: ScrollMeterRepository,
    private val countVideoConsumption: CountVideoConsumptionUseCase,
    private val evaluateAchievement: EvaluateAchievementUseCase
) : EventProcessorStore {
    override suspend fun getSettings(): AppSettings = repository.settingsFlow.first()
    override suspend fun getGoalSnapshot(): GoalEntity = repository.getGoalSnapshot()
    override fun computeEffectiveDailyGoal(goal: GoalEntity, dayKey: String): Int =
        repository.computeEffectiveDailyGoal(goal, dayKey)
    override suspend fun getSummaryForDate(dayKey: String): DailySummaryEntity? =
        repository.getSummaryForDate(dayKey)
    override suspend fun getAllSummaries(): List<DailySummaryEntity> =
        repository.getAllSummaries()
    override suspend fun getActiveDetox(): DetoxSessionEntity? =
        repository.getActiveDetox()
    override suspend fun getCompletedDetoxSessions(): List<DetoxSessionEntity> =
        repository.getCompletedDetoxSessions()
    override suspend fun getEnabledBlockRules(): List<BlockRuleEntity> =
        repository.getEnabledBlockRules()
    override suspend fun saveStreak(record: StreakRecordEntity) =
        repository.saveStreak(record)
    override suspend fun evaluateAchievements(
        summaries: List<DailySummaryEntity>,
        goal: GoalEntity,
        streak: StreakRecordEntity,
        completedDetoxCount: Int
    ) {
        evaluateAchievement(
            summaries = summaries,
            goal = goal,
            streak = streak,
            completedDetoxCount = completedDetoxCount
        )
    }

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
        return countVideoConsumption.recordIdempotent(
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
        )
    }
}

/**
 * Serialized, race-resistant end-to-end event processing pipeline:
 * Accessibility event -> App detection -> Confirmed feed classification -> Transition state machine
 * -> Confidence gate -> Two-phase deduplication -> Transactional Room persistence -> Daily totals
 * -> Feed-only block decision (strictly on CONFIRMED_FEED) -> Live tracking/overlay state.
 */
class AccessibilityEventProcessor(
    private val store: EventProcessorStore,
    private val detectShortVideoFeed: DetectShortVideoFeedUseCase,
    private val detectVideoTransition: DetectVideoTransitionUseCase,
    private val deduplicator: EventDeduplicator,
    private val evaluateDailyLimit: EvaluateDailyLimitUseCase,
    private val evaluateStreak: EvaluateStreakUseCase,
    private val applyBlockRule: ApplyBlockRuleUseCase,
    private val diagnosticsLogger: DetectionDiagnosticsLogger,
    private val dataUsageTracker: ShortVideoDataUsageTracker? = null,
    private val clock: ClockProvider = SystemClockProvider
) {
    /**
     * Production convenience constructor preserving compatibility with [AppContainer].
     */
    constructor(
        repository: ScrollMeterRepository,
        detectShortVideoFeed: DetectShortVideoFeedUseCase,
        detectVideoTransition: DetectVideoTransitionUseCase,
        deduplicator: EventDeduplicator,
        countVideoConsumption: CountVideoConsumptionUseCase,
        evaluateDailyLimit: EvaluateDailyLimitUseCase,
        evaluateStreak: EvaluateStreakUseCase,
        evaluateAchievement: EvaluateAchievementUseCase,
        applyBlockRule: ApplyBlockRuleUseCase,
        diagnosticsLogger: DetectionDiagnosticsLogger,
        dataUsageTracker: ShortVideoDataUsageTracker? = null,
        clock: ClockProvider = SystemClockProvider
    ) : this(
        store = RepositoryEventProcessorStore(repository, countVideoConsumption, evaluateAchievement),
        detectShortVideoFeed = detectShortVideoFeed,
        detectVideoTransition = detectVideoTransition,
        deduplicator = deduplicator,
        evaluateDailyLimit = evaluateDailyLimit,
        evaluateStreak = evaluateStreak,
        applyBlockRule = applyBlockRule,
        diagnosticsLogger = diagnosticsLogger,
        dataUsageTracker = dataUsageTracker,
        clock = clock
    )

    private val processingMutex = Mutex()
    private val _liveState = MutableStateFlow(LiveTrackingState())
    val liveState: StateFlow<LiveTrackingState> = _liveState.asStateFlow()

    @Volatile
    var onWarningReached: ((Int, Int) -> Unit)? = null

    @Volatile
    var onBlockStateChanged: ((BlockDecision, ShortVideoPlatform?) -> Unit)? = null

    private var lastWarnedDayKey: String = ""

    /**
     * Processes a single privacy-safe structural snapshot under a strict FIFO [Mutex],
     * eliminating concurrent state mutation and TOCTOU duplicate writes.
     */
    suspend fun processSignal(
        snapshot: AccessibilitySignalSnapshot,
        settingsOverride: AppSettings? = null
    ): Boolean = processingMutex.withLock {
        val settings = settingsOverride ?: runCatching { store.getSettings() }.getOrElse { AppSettings() }

        if (settings.trackingPaused && !snapshot.isSimulated) {
            diagnosticsLogger.recordEvent(
                packageName = snapshot.packageName,
                detectorName = "Paused",
                screenClassification = ScreenClassification.UNCERTAIN,
                inShortVideoFeed = false,
                eventTypeName = snapshot.eventTypeName,
                transitionDetected = false,
                transitionSummary = "Tracking paused by user",
                countIncremented = false,
                confidence = ConfidenceLevel.LOW,
                deduplicationStatus = "Skipped (paused)",
                detailNote = "Resume tracking in Settings to inspect supported feeds",
                timestampMillis = snapshot.timestampMillis,
                reasonCode = DecisionReasonCode.TRACKING_PAUSED,
                stateMachineState = TransitionMachineState.OUTSIDE_FEED
            )
            return@withLock false
        }

        val platform = ShortVideoPlatform.fromPackage(snapshot.packageName)
        if (platform == null || platform !in settings.enabledPlatforms) {
            detectVideoTransition.onLeftPlatform(platform)
            val clearDecision = BlockDecision(shouldBlock = false)
            _liveState.value = _liveState.value.copy(
                foregroundPlatform = null,
                inShortVideoFeed = false,
                blockDecision = clearDecision,
                machineState = TransitionMachineState.OUTSIDE_FEED,
                lastReasonCode = DecisionReasonCode.PLATFORM_DISABLED
            )
            onBlockStateChanged?.invoke(clearDecision, null)
            return@withLock false
        }

        // 1. Feed classification via modular app-specific detector
        val classification = detectShortVideoFeed(snapshot) ?: return@withLock false

        // 2. Transition state machine & evidence-based confidence evaluation
        val transitionOutput = detectVideoTransition(snapshot, classification)
        val transition = transitionOutput.transition
        val confidence = transitionOutput.confidence
        var finalReasonCode = transition.reasonCode

        var countIncremented = false
        var dedupStatus = "Not evaluated"
        var detailNote = "${classification.reason}; ${transition.reason}"

        val todayKey = DateTimeUtils.dayKey(snapshot.timestampMillis, clock.timeZone())
        val goal = runCatching { store.getGoalSnapshot() }.getOrElse { GoalEntity() }
        val effectiveGoal = store.computeEffectiveDailyGoal(goal, todayKey)
        var summary: DailySummaryEntity? = runCatching { store.getSummaryForDate(todayKey) }.getOrNull()

        // 3. Strict gate: ONLY confirmed short-video feed + confirmed new video transition may count
        if (classification.isConfirmedShortVideoFeed && transition.isNewVideoTransition) {
            if (!confidence.meetsThreshold(settings.minConfidenceThreshold)) {
                finalReasonCode = DecisionReasonCode.BELOW_CONFIDENCE_THRESHOLD
                dedupStatus = "Below threshold (${confidence.label} < ${settings.minConfidenceThreshold.label})"
                detailNote = "Conservative filter rejected candidate: ${transitionOutput.confidenceEvaluation.explanation}"
            } else {
                // Phase 1 of two-phase dedup: check without mutating dedup state yet
                val dedupDecision = deduplicator.check(
                    platform = platform,
                    feedType = classification.feedType,
                    logicalTransitionKey = transition.logicalTransitionKey,
                    monotonicTimeMillis = snapshot.effectiveMonotonicMillis
                )
                dedupStatus = dedupDecision.reason

                if (dedupDecision.isDuplicate) {
                    finalReasonCode = dedupDecision.reasonCode
                } else {
                    val dataMeasurement = if (settings.dataUsageTrackingEnabled) {
                        dataUsageTracker?.measureTransitionBytes(
                            appPackage = snapshot.packageName,
                            platform = platform,
                            timestampMillis = snapshot.timestampMillis,
                            qualityPreset = settings.videoQualityPreset,
                            isSimulated = snapshot.isSimulated
                        ) ?: ShortVideoDataUsageCalculator.resolveEventMeasurement(
                            osDeltaBytes = null,
                            platform = platform,
                            preset = settings.videoQualityPreset,
                            transportLabel = "Network",
                            isSimulated = snapshot.isSimulated
                        )
                    } else {
                        null
                    }

                    // Transactional idempotent persistence — on failure, DO NOT falsify count or commit dedup
                    val persistResult = runCatching {
                        store.recordVideoEventIdempotent(
                            appPackage = snapshot.packageName,
                            platform = platform,
                            feedType = classification.feedType,
                            timestampMillis = snapshot.timestampMillis,
                            confidence = confidence,
                            detectionMethod = if (snapshot.isSimulated) {
                                DetectionMethod.DIAGNOSTIC_SIMULATION
                            } else {
                                DetectionMethod.ACCESSIBILITY_STRUCTURAL
                            },
                            deduplicationKey = dedupDecision.deduplicationKey,
                            eventType = snapshot.eventTypeName,
                            dataBytes = dataMeasurement?.bytes ?: 0L,
                            dataMeasuredByOs = dataMeasurement?.isOsMeasured ?: false
                        )
                    }

                    persistResult.onSuccess { recordResult ->
                        summary = recordResult.summary
                        // Phase 2 of two-phase dedup: commit only after DB confirmed
                        deduplicator.commitAccepted(
                            platform = platform,
                            deduplicationKey = dedupDecision.deduplicationKey,
                            monotonicTimeMillis = snapshot.effectiveMonotonicMillis
                        )
                        if (recordResult.inserted) {
                            countIncremented = true
                            finalReasonCode = DecisionReasonCode.NEW_VIDEO_CONFIRMED
                            val dataNote = dataMeasurement?.let {
                                val tag = if (it.isOsMeasured) "OS" else "Est."
                                " • +${DataUsageFormatter.format(it.bytes)} ($tag)"
                            } ?: ""
                            detailNote = "Counted +1 ${platform.feedLabel} (total today: ${recordResult.summary.totalVideos})$dataNote"

                            // Best-effort streak & achievement update (never rolls back a committed count)
                            runCatching {
                                val allSummaries = store.getAllSummaries()
                                val completedDetoxSessions = store.getCompletedDetoxSessions()
                                val streak = evaluateStreak.calculate(allSummaries, todayKey, completedDetoxSessions)
                                store.saveStreak(streak)
                                store.evaluateAchievements(
                                    summaries = allSummaries,
                                    goal = goal,
                                    streak = streak,
                                    completedDetoxCount = completedDetoxSessions.size
                                )
                            }
                        } else {
                            finalReasonCode = DecisionReasonCode.DUPLICATE_EVENT
                            dedupStatus = "Suppressed by transactional DB idempotency guard"
                            detailNote = "Transition key already persisted in Room; no duplicate written"
                        }
                    }.onFailure {
                        // Never falsely display a persisted count or poison dedup when DB write fails!
                        countIncremented = false
                        finalReasonCode = DecisionReasonCode.PERSISTENCE_ERROR
                        dedupStatus = "Persistence failed (not counted)"
                        detailNote = "Local database write failed; count not incremented"
                    }
                }
            }
        }

        // 4. Evaluate daily limit, active detox, and feed-only block rules
        val limitEval = evaluateDailyLimit(
            summary = summary,
            goal = goal,
            effectiveGlobalGoal = effectiveGoal,
            warningThresholdPercent = settings.warningThresholdPercent
        )
        if (countIncremented && limitEval.isWarningReached && lastWarnedDayKey != todayKey) {
            lastWarnedDayKey = todayKey
            onWarningReached?.invoke(limitEval.todayTotal, limitEval.globalGoal)
        }

        val activeDetox = runCatching { store.getActiveDetox() }.getOrNull()
        val enabledRules = runCatching { store.getEnabledBlockRules() }.getOrDefault(emptyList())

        // CRITICAL SAFETY INVARIANT: Feed-only blocker activates ONLY on CONFIRMED_FEED!
        val blockDecision = applyBlockRule(
            platform = platform,
            isInShortVideoFeed = classification.isConfirmedShortVideoFeed,
            todaySummary = summary,
            goal = goal,
            effectiveGlobalGoal = effectiveGoal,
            activeDetox = activeDetox,
            enabledRules = enabledRules,
            settings = settings
        )

        val now = clock.nowMillis()
        val detoxRemaining = if (activeDetox != null && activeDetox.isActive && activeDetox.endTime > now) {
            activeDetox.endTime - now
        } else {
            0L
        }

        val overlayMode = when {
            blockDecision.shouldBlock -> OverlayMode.BLOCKED
            detoxRemaining > 0L -> OverlayMode.DETOX
            limitEval.isWarningReached || limitEval.isLimitReached -> OverlayMode.WARNING
            settings.overlayExpandedMode -> OverlayMode.PROGRESS
            else -> OverlayMode.COMPACT
        }

        _liveState.value = LiveTrackingState(
            foregroundPlatform = platform,
            inShortVideoFeed = classification.isConfirmedShortVideoFeed,
            todayTotal = summary?.totalVideos ?: 0,
            todayDataBytes = ShortVideoDataUsageCalculator.resolveSummaryTotalBytes(
                summary = summary,
                preset = settings.videoQualityPreset
            ),
            dailyGoal = effectiveGoal,
            overlayMode = overlayMode,
            activeDetoxRemainingMillis = detoxRemaining,
            blockDecision = blockDecision,
            machineState = transition.machineState,
            lastReasonCode = finalReasonCode
        )

        onBlockStateChanged?.invoke(blockDecision, platform)

        // 5. Log sanitized privacy-safe diagnostics
        diagnosticsLogger.recordEvent(
            packageName = snapshot.packageName,
            detectorName = classification.detectorName,
            screenClassification = classification.screenClassification,
            inShortVideoFeed = classification.isConfirmedShortVideoFeed,
            eventTypeName = snapshot.eventTypeName,
            transitionDetected = transition.isNewVideoTransition,
            transitionSummary = transition.reason,
            countIncremented = countIncremented,
            confidence = confidence,
            deduplicationStatus = dedupStatus,
            detailNote = detailNote,
            timestampMillis = snapshot.timestampMillis,
            reasonCode = finalReasonCode,
            stateMachineState = transition.machineState
        )

        countIncremented
    }

    /**
     * Called when AccessibilityService connects or reconnects after restart/process death.
     * Enters a recovery grace state so the currently visible video is NOT blindly counted.
     */
    suspend fun onServiceConnectedOrRecovered(nowMonotonicMillis: Long) = processingMutex.withLock {
        detectVideoTransition.enterRecoveryMode(nowMonotonicMillis)
        dataUsageTracker?.resetPackageWindow()
        _liveState.value = _liveState.value.copy(
            inShortVideoFeed = false,
            blockDecision = BlockDecision(shouldBlock = false),
            machineState = TransitionMachineState.RECOVERING_AFTER_SERVICE_RESTART,
            lastReasonCode = DecisionReasonCode.SERVICE_RECOVERY_GRACE
        )
    }

    /**
     * Called on AccessibilityService interruption or disconnection.
     */
    suspend fun onServiceInterrupted() = processingMutex.withLock {
        detectVideoTransition.onLeftPlatform()
        dataUsageTracker?.resetPackageWindow()
        val clearDecision = BlockDecision(shouldBlock = false)
        _liveState.value = _liveState.value.copy(
            foregroundPlatform = null,
            inShortVideoFeed = false,
            blockDecision = clearDecision,
            machineState = TransitionMachineState.OUTSIDE_FEED,
            lastReasonCode = DecisionReasonCode.FEED_EXITED
        )
        onBlockStateChanged?.invoke(clearDecision, null)
    }

    suspend fun onLeftSupportedApps() = processingMutex.withLock {
        detectVideoTransition.onLeftPlatform()
        dataUsageTracker?.resetPackageWindow()
        val clearDecision = BlockDecision(shouldBlock = false)
        _liveState.value = _liveState.value.copy(
            foregroundPlatform = null,
            inShortVideoFeed = false,
            blockDecision = clearDecision,
            machineState = TransitionMachineState.OUTSIDE_FEED,
            lastReasonCode = DecisionReasonCode.FEED_EXITED
        )
        onBlockStateChanged?.invoke(clearDecision, null)
    }

    suspend fun resetTrackingSession() = processingMutex.withLock {
        detectVideoTransition.reset()
        deduplicator.clear()
        dataUsageTracker?.resetPackageWindow()
        val clearDecision = BlockDecision(shouldBlock = false)
        _liveState.value = _liveState.value.copy(
            foregroundPlatform = null,
            inShortVideoFeed = false,
            blockDecision = clearDecision,
            machineState = TransitionMachineState.OUTSIDE_FEED,
            lastReasonCode = DecisionReasonCode.FEED_EXITED
        )
    }
}
