package com.example.tracking.detection

import com.example.domain.model.AccessibilitySignalSnapshot
import com.example.domain.model.ConfidenceLevel
import com.example.domain.model.DecisionReasonCode
import com.example.domain.model.FeedClassificationState
import com.example.domain.model.FeedType
import com.example.domain.model.ScreenClassification
import com.example.domain.model.ShortVideoPlatform

/**
 * Pure feed classification result decoupled from video identity and transition detection.
 *
 * Contract:
 * - [classificationState] == [FeedClassificationState.CONFIRMED_FEED] is the ONLY state
 *   for which [isConfirmedShortVideoFeed] (and [isShortVideoFeed]) is true.
 * - [FeedClassificationState.PROBABLE_FEED] and [FeedClassificationState.UNKNOWN] MUST NOT
 *   increment counts or activate feed-specific blockers.
 */
data class FeedClassificationResult(
    val platform: ShortVideoPlatform,
    val detectorName: String,
    val screenClassification: ScreenClassification,
    val feedType: FeedType,
    val classificationState: FeedClassificationState,
    val isExcludedContext: Boolean,
    val confidence: ConfidenceLevel,
    val strongSignalCount: Int = 0,
    val supportingSignalCount: Int = 0,
    val reasonCode: DecisionReasonCode = DecisionReasonCode.UNCERTAIN_FEED,
    val stateFingerprint: String = "",
    val reason: String
) {
    /**
     * Strict gate: true ONLY when strong structural evidence confirms an active short-video feed.
     */
    val isConfirmedShortVideoFeed: Boolean
        get() = classificationState == FeedClassificationState.CONFIRMED_FEED && !isExcludedContext

    /**
     * Backwards-compatible alias strictly tied to [isConfirmedShortVideoFeed] so no consumer
     * can accidentally count or block on PROBABLE_FEED or UNKNOWN.
     */
    val isShortVideoFeed: Boolean
        get() = isConfirmedShortVideoFeed
}

interface PlatformDetector {
    val platform: ShortVideoPlatform
    val detectorName: String
    fun supportsPackage(packageName: String): Boolean = packageName in platform.packageNames
    fun classify(snapshot: AccessibilitySignalSnapshot): FeedClassificationResult
}
