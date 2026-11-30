package com.example.tracking.accessibility

import com.example.data.database.entity.DailySummaryEntity
import com.example.data.repository.ScrollMeterRepository
import com.example.domain.model.AccessibilitySignalSnapshot
import com.example.domain.model.BlockDecision
import com.example.domain.model.ConfidenceLevel
import com.example.domain.model.DetectionMethod
import com.example.domain.model.OverlayMode
import com.example.domain.model.ScreenClassification
import com.example.domain.model.ShortVideoPlatform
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

data class LiveTrackingState(
    val foregroundPlatform: ShortVideoPlatform? = null,
    val inShortVideoFeed: Boolean = false,
    val todayTotal: Int = 0,
    val todayDataBytes: Long = 0L,
    val dailyGoal: Int = 100,
    val overlayMode: OverlayMode = OverlayMode.COMPACT,
    val activeDetoxRemainingMillis: Long = 0L,
    val blockDecision: BlockDecision = BlockDecision(shouldBlock = false)
)

/**
 * End-to-end event processing pipeline:
 * Accessibility event -> App detection -> Feed classification -> Transition detection
 * -> Confidence evaluation -> Deduplication -> Record VideoEvent -> Update daily total
 * -> Evaluate limit & block rules -> Update live tracking/overlay state.
 */
class AccessibilityEventProcessor(
    private val repository: ScrollMeterRepository,
    private val detectShortVideoFeed: DetectShortVideoFeedUseCase,
    private val detectVideoTransition: DetectVideoTransitionUseCase,
    private val deduplicator: EventDeduplicator,
    private val countVideoConsumption: CountVideoConsumptionUseCase,
    private val evaluateDailyLimit: EvaluateDailyLimitUseCase,
    private val evaluateStreak: EvaluateStreakUseCase,
    private val evaluateAchievement: EvaluateAchievementUseCase,
    private val applyBlockRule: ApplyBlockRuleUseCase,
    private val diagnosticsLogger: DetectionDiagnosticsLogger,
    private val dataUsageTracker: ShortVideoDataUsageTracker? = null,
    private val clock: ClockProvider = SystemClockProvider
) {
    private val _liveState = MutableStateFlow(LiveTrackingState())
    val liveState: StateFlow<LiveTrackingState> = _liveState.asStateFlow()

    var onWarningReached: ((Int, Int) -> Unit)? = null
    var onBlockStateChanged: ((BlockDecision, ShortVideoPlatform?) -> Unit)? = null

    private var lastWarnedDayKey: String = ""

    suspend fun processSignal(snapshot: AccessibilitySignalSnapshot): Boolean {
        val settings = repository.settingsFlow.first()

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
                timestampMillis = snapshot.timestampMillis
            )
            return false
        }

        val platform = ShortVideoPlatform.fromPackage(snapshot.packageName)
        if (platform == null || platform !in settings.enabledPlatforms) {
            _liveState.value = _liveState.value.copy(
                foregroundPlatform = null,
                inShortVideoFeed = false,
                blockDecision = BlockDecision(shouldBlock = false)
            )
            onBlockStateChanged?.invoke(BlockDecision(shouldBlock = false), null)
            return false
        }

        // 1. Feed classification via modular app-specific detector
        val classification = detectShortVideoFeed(snapshot) ?: return false

        // 2. Transition & confidence evaluation
        val transitionOutput = detectVideoTransition(snapshot, classification)
        val transition = transitionOutput.transition
        val confidence = transitionOutput.confidence

        var countIncremented = false
        var dedupStatus = "Not evaluated"
        var detailNote = "${classification.reason}; ${transition.reason}"

        val todayKey = DateTimeUtils.dayKey(snapshot.timestampMillis, clock.timeZone())
        val goal = repository.getGoalSnapshot()
        val effectiveGoal = repository.computeEffectiveDailyGoal(goal, todayKey)
        var summary: DailySummaryEntity? = repository.getSummaryForDate(todayKey)

        // 3. Confidence threshold + Deduplication + Persistence
        if (classification.isShortVideoFeed && transition.isNewVideoTransition) {
            if (!confidence.meetsThreshold(settings.minConfidenceThreshold)) {
                dedupStatus = "Below threshold (${confidence.label} < ${settings.minConfidenceThreshold.label})"
                detailNote = "Conservative filter rejected low-confidence candidate"
            } else {
                val dedupDecision = deduplicator.evaluate(
                    platform = platform,
                    feedType = classification.feedType,
                    candidateSignature = transition.candidateSignature,
                    timestampMillis = snapshot.timestampMillis
                )
                dedupStatus = dedupDecision.reason

                // Also guard against service-restart duplicate writes via Room check
                val alreadyInDb = if (!dedupDecision.isDuplicate && transition.candidateSignature.isNotBlank()) {
                    repository.hasRecentDeduplicationKey(
                        dedupKey = dedupDecision.deduplicationKey,
                        sinceMillis = snapshot.timestampMillis - 10_000L
                    )
                } else {
                    false
                }

                if (!dedupDecision.isDuplicate && !alreadyInDb) {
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
                    summary = countVideoConsumption(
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
                    countIncremented = true
                    val dataNote = dataMeasurement?.let {
                        val tag = if (it.isOsMeasured) "OS" else "Est."
                        " • +${DataUsageFormatter.format(it.bytes)} ($tag)"
                    } ?: ""
                    detailNote = "Counted +1 ${platform.feedLabel} (total today: ${summary.totalVideos})$dataNote"

                    // Update both daily goal & detox streaks and achievements locally
                    val allSummaries = repository.getAllSummaries()
                    val completedDetoxSessions = repository.getCompletedDetoxSessions()
                    val streak = evaluateStreak.calculate(allSummaries, todayKey, completedDetoxSessions)
                    repository.saveStreak(streak)
                    evaluateAchievement(
                        summaries = allSummaries,
                        goal = goal,
                        streak = streak,
                        completedDetoxCount = completedDetoxSessions.size
                    )
                } else if (alreadyInDb) {
                    dedupStatus = "Suppressed by Room persistence guard"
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
        if (limitEval.isWarningReached && lastWarnedDayKey != todayKey) {
            lastWarnedDayKey = todayKey
            onWarningReached?.invoke(limitEval.todayTotal, limitEval.globalGoal)
        }

        val activeDetox = repository.getActiveDetox()
        val enabledRules = repository.getEnabledBlockRules()
        val blockDecision = applyBlockRule(
            platform = platform,
            isInShortVideoFeed = classification.isShortVideoFeed,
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
            inShortVideoFeed = classification.isShortVideoFeed,
            todayTotal = summary?.totalVideos ?: 0,
            todayDataBytes = ShortVideoDataUsageCalculator.resolveSummaryTotalBytes(
                summary = summary,
                preset = settings.videoQualityPreset
            ),
            dailyGoal = effectiveGoal,
            overlayMode = overlayMode,
            activeDetoxRemainingMillis = detoxRemaining,
            blockDecision = blockDecision
        )

        onBlockStateChanged?.invoke(blockDecision, platform)

        // 5. Log sanitized diagnostics
        diagnosticsLogger.recordEvent(
            packageName = snapshot.packageName,
            detectorName = classification.detectorName,
            screenClassification = classification.screenClassification,
            inShortVideoFeed = classification.isShortVideoFeed,
            eventTypeName = snapshot.eventTypeName,
            transitionDetected = transition.isNewVideoTransition,
            transitionSummary = transition.reason,
            countIncremented = countIncremented,
            confidence = confidence,
            deduplicationStatus = dedupStatus,
            detailNote = detailNote,
            timestampMillis = snapshot.timestampMillis
        )

        return countIncremented
    }

    fun onLeftSupportedApps() {
        dataUsageTracker?.resetPackageWindow()
        _liveState.value = _liveState.value.copy(
            foregroundPlatform = null,
            inShortVideoFeed = false,
            blockDecision = BlockDecision(shouldBlock = false)
        )
    }

    fun resetTrackingSession() {
        detectVideoTransition.reset()
        deduplicator.clear()
        dataUsageTracker?.resetPackageWindow()
    }
}
