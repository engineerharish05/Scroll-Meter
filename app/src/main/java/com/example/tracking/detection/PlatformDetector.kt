package com.example.tracking.detection

import com.example.domain.model.AccessibilitySignalSnapshot
import com.example.domain.model.ConfidenceLevel
import com.example.domain.model.FeedType
import com.example.domain.model.ScreenClassification
import com.example.domain.model.ShortVideoPlatform

data class FeedClassificationResult(
    val platform: ShortVideoPlatform,
    val detectorName: String,
    val screenClassification: ScreenClassification,
    val feedType: FeedType,
    val isShortVideoFeed: Boolean,
    val isExcludedContext: Boolean,
    val confidence: ConfidenceLevel,
    val stateFingerprint: String,
    val reason: String
)

interface PlatformDetector {
    val platform: ShortVideoPlatform
    val detectorName: String
    fun supportsPackage(packageName: String): Boolean = packageName in platform.packageNames
    fun classify(snapshot: AccessibilitySignalSnapshot): FeedClassificationResult
}
