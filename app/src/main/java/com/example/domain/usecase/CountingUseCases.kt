package com.example.domain.usecase

import com.example.data.database.entity.DailySummaryEntity
import com.example.data.database.entity.GoalEntity
import com.example.data.repository.RecordVideoResult
import com.example.data.repository.ScrollMeterRepository
import com.example.domain.model.AccessibilitySignalSnapshot
import com.example.domain.model.ConfidenceLevel
import com.example.domain.model.DailyLimitEvaluation
import com.example.domain.model.DetectionMethod
import com.example.domain.model.FeedType
import com.example.domain.model.ShortVideoPlatform
import com.example.tracking.detection.ConfidenceEvaluation
import com.example.tracking.detection.ConfidenceScorer
import com.example.tracking.detection.FeedClassificationResult
import com.example.tracking.detection.PlatformDetector
import com.example.tracking.detection.facebook.FacebookDetector
import com.example.tracking.detection.instagram.InstagramDetector
import com.example.tracking.detection.youtube.YouTubeDetector
import com.example.tracking.transition.TransitionDetector
import com.example.tracking.transition.TransitionEvaluation
import com.example.utils.ClockProvider
import com.example.utils.DateTimeUtils
import com.example.utils.SystemClockProvider

class DetectShortVideoFeedUseCase(
    private val detectors: List<PlatformDetector> = listOf(
        InstagramDetector(),
        YouTubeDetector(),
        FacebookDetector()
    )
) {
    operator fun invoke(snapshot: AccessibilitySignalSnapshot): FeedClassificationResult? {
        val detector = detectors.firstOrNull { it.supportsPackage(snapshot.packageName) } ?: return null
        return runCatching { detector.classify(snapshot) }.getOrNull()
    }
}

class DetectVideoTransitionUseCase(
    private val transitionDetector: TransitionDetector,
    private val confidenceScorer: ConfidenceScorer
) {
    data class Output(
        val transition: TransitionEvaluation,
        val confidence: ConfidenceLevel,
        val confidenceEvaluation: ConfidenceEvaluation
    )

    operator fun invoke(
        snapshot: AccessibilitySignalSnapshot,
        classification: FeedClassificationResult
    ): Output {
        val transition = transitionDetector.evaluate(snapshot, classification)
        val evaluation = confidenceScorer.evaluateDetailed(classification, transition)
        return Output(
            transition = transition,
            confidence = evaluation.level,
            confidenceEvaluation = evaluation
        )
    }

    fun enterRecoveryMode(nowMonotonicMillis: Long) = transitionDetector.enterRecoveryMode(nowMonotonicMillis)

    fun onLeftPlatform(platform: ShortVideoPlatform? = null) = transitionDetector.onLeftPlatform(platform)

    fun reset(platform: ShortVideoPlatform? = null) = transitionDetector.reset(platform)
}

class CountVideoConsumptionUseCase(
    private val repository: ScrollMeterRepository
) {
    suspend operator fun invoke(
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
        return recordIdempotent(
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

    suspend fun recordIdempotent(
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
    ): RecordVideoResult {
        return repository.recordVideoEventIdempotent(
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

class CalculateDailyUsageUseCase(
    private val repository: ScrollMeterRepository,
    private val clock: ClockProvider = SystemClockProvider
) {
    data class DailyUsageComparison(
        val today: DailySummaryEntity,
        val yesterdayTotal: Int,
        val deltaFromYesterday: Int
    )

    suspend operator fun invoke(): DailyUsageComparison {
        val todayKey = DateTimeUtils.dayKey(clock.nowMillis(), clock.timeZone())
        val yesterdayKey = DateTimeUtils.dayKeyOffset(todayKey, -1, clock.timeZone())
        val goal = repository.getGoalSnapshot()
        val effectiveGoal = repository.computeEffectiveDailyGoal(goal, todayKey)
        val today = repository.getSummaryForDate(todayKey)
            ?: DailySummaryEntity(date = todayKey, goal = effectiveGoal)
        val yesterday = repository.getSummaryForDate(yesterdayKey)
        val yesterdayTotal = yesterday?.totalVideos ?: 0
        return DailyUsageComparison(
            today = today,
            yesterdayTotal = yesterdayTotal,
            deltaFromYesterday = today.totalVideos - yesterdayTotal
        )
    }
}

class CalculateUsageByAppUseCase {
    data class PlatformBreakdown(
        val platform: ShortVideoPlatform,
        val count: Int,
        val shareFraction: Float
    )

    operator fun invoke(summary: DailySummaryEntity?): List<PlatformBreakdown> {
        val ig = summary?.instagramCount ?: 0
        val yt = summary?.youtubeCount ?: 0
        val fb = summary?.facebookCount ?: 0
        val total = (ig + yt + fb).coerceAtLeast(1)
        return listOf(
            PlatformBreakdown(ShortVideoPlatform.INSTAGRAM, ig, ig.toFloat() / total),
            PlatformBreakdown(ShortVideoPlatform.YOUTUBE, yt, yt.toFloat() / total),
            PlatformBreakdown(ShortVideoPlatform.FACEBOOK, fb, fb.toFloat() / total)
        )
    }
}

class EvaluateDailyLimitUseCase {
    operator fun invoke(
        summary: DailySummaryEntity?,
        goal: GoalEntity,
        effectiveGlobalGoal: Int,
        warningThresholdPercent: Int
    ): DailyLimitEvaluation {
        val total = summary?.totalVideos ?: 0
        val safeGoal = effectiveGlobalGoal.coerceAtLeast(1)
        val progress = total.toFloat() / safeGoal.toFloat()
        val warningAt = ((safeGoal * warningThresholdPercent) / 100.0).toInt().coerceAtLeast(1)

        val exceededPlatform = when {
            (summary?.instagramCount ?: 0) >= goal.instagramGoal && goal.instagramGoal > 0 ->
                ShortVideoPlatform.INSTAGRAM
            (summary?.youtubeCount ?: 0) >= goal.youtubeGoal && goal.youtubeGoal > 0 ->
                ShortVideoPlatform.YOUTUBE
            (summary?.facebookCount ?: 0) >= goal.facebookGoal && goal.facebookGoal > 0 ->
                ShortVideoPlatform.FACEBOOK
            else -> null
        }

        return DailyLimitEvaluation(
            todayTotal = total,
            globalGoal = safeGoal,
            progressFraction = progress.coerceAtLeast(0f),
            isWarningReached = total >= warningAt && total < safeGoal,
            isLimitReached = total >= safeGoal || exceededPlatform != null,
            platformLimitReached = exceededPlatform
        )
    }
}
