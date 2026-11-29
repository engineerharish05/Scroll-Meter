package com.example.tracking.transition

import android.view.accessibility.AccessibilityEvent
import com.example.domain.model.AccessibilitySignalSnapshot
import com.example.domain.model.ShortVideoPlatform
import com.example.tracking.detection.FeedClassificationResult

data class TransitionEvaluation(
    val isNewVideoTransition: Boolean,
    val isInitialFeedEntry: Boolean,
    val structuralChangeDetected: Boolean,
    val scrollSignalPresent: Boolean,
    val candidateSignature: String,
    val reason: String
)

private data class PlatformFeedState(
    val inShortFeed: Boolean = false,
    val lastContainerSignature: String = "",
    val lastScrollIndex: Int = -1,
    val lastTransitionTimestamp: Long = 0L
)

/**
 * Multi-signal short-video transition detector.
 * Requires verified short-video feed classification PLUS actual container/index state change.
 * Rejects bare screen refreshes, tiny micro-scrolls, and non-feed events.
 */
class TransitionDetector {

    private val platformStates = mutableMapOf<ShortVideoPlatform, PlatformFeedState>()

    fun reset(platform: ShortVideoPlatform? = null) {
        if (platform == null) {
            platformStates.clear()
        } else {
            platformStates.remove(platform)
        }
    }

    fun evaluate(
        snapshot: AccessibilitySignalSnapshot,
        classification: FeedClassificationResult
    ): TransitionEvaluation {
        val platform = classification.platform
        val prev = platformStates[platform] ?: PlatformFeedState()

        if (!classification.isShortVideoFeed) {
            // Leaving short-video feed (or comments/sheet opened) -> mark feed inactive cleanly
            if (prev.inShortFeed && classification.isExcludedContext) {
                platformStates[platform] = prev.copy(inShortFeed = false)
            } else if (!classification.isShortVideoFeed && !classification.isExcludedContext) {
                platformStates[platform] = PlatformFeedState()
            }
            return TransitionEvaluation(
                isNewVideoTransition = false,
                isInitialFeedEntry = false,
                structuralChangeDetected = false,
                scrollSignalPresent = false,
                candidateSignature = "",
                reason = "Not in active short-video feed (${classification.screenClassification.label})"
            )
        }

        val currentSig = snapshot.activeContainerSignature.ifBlank {
            if (snapshot.scrollIndex >= 0) "index_${snapshot.scrollIndex}" else ""
        }
        val isScrollOrSelectEvent = snapshot.eventType == AccessibilityEvent.TYPE_VIEW_SCROLLED ||
            snapshot.eventType == AccessibilityEvent.TYPE_VIEW_SELECTED
        val isWindowChangeEvent = snapshot.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED ||
            snapshot.eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED

        // Case 1: Fresh entry into a short-video feed from outside -> first active video
        if (!prev.inShortFeed) {
            val entrySig = currentSig.ifBlank { "entry_${snapshot.timestampMillis / 2000L}" }
            platformStates[platform] = PlatformFeedState(
                inShortFeed = true,
                lastContainerSignature = entrySig,
                lastScrollIndex = snapshot.scrollIndex,
                lastTransitionTimestamp = snapshot.timestampMillis
            )
            return TransitionEvaluation(
                isNewVideoTransition = true,
                isInitialFeedEntry = true,
                structuralChangeDetected = true,
                scrollSignalPresent = isScrollOrSelectEvent,
                candidateSignature = entrySig,
                reason = "Entered ${classification.screenClassification.label} (first video active)"
            )
        }

        // Case 2: Already inside feed -> check multi-signal transition evidence
        val containerChanged = currentSig.isNotBlank() && currentSig != prev.lastContainerSignature
        val indexChanged = snapshot.scrollIndex >= 0 &&
            prev.lastScrollIndex >= 0 &&
            snapshot.scrollIndex != prev.lastScrollIndex
        val significantScroll = isScrollOrSelectEvent && kotlin.math.abs(snapshot.scrollDeltaY) >= 120

        val structuralChange = containerChanged || indexChanged

        // Do NOT count every swipe or every screen refresh automatically!
        // Require either structural container/index change, OR an explicit scroll delta combined with window/pager selection.
        val validTransition = when {
            structuralChange && (isScrollOrSelectEvent || isWindowChangeEvent) -> true
            indexChanged -> true
            significantScroll && currentSig != prev.lastContainerSignature -> true
            else -> false
        }

        return if (validTransition) {
            val resolvedSig = currentSig.ifBlank { "scroll_${snapshot.scrollIndex}_${snapshot.timestampMillis / 1000L}" }
            platformStates[platform] = PlatformFeedState(
                inShortFeed = true,
                lastContainerSignature = resolvedSig,
                lastScrollIndex = if (snapshot.scrollIndex >= 0) snapshot.scrollIndex else prev.lastScrollIndex,
                lastTransitionTimestamp = snapshot.timestampMillis
            )
            TransitionEvaluation(
                isNewVideoTransition = true,
                isInitialFeedEntry = false,
                structuralChangeDetected = structuralChange,
                scrollSignalPresent = isScrollOrSelectEvent,
                candidateSignature = resolvedSig,
                reason = "Active container transitioned (${prev.lastContainerSignature} -> $resolvedSig)"
            )
        } else {
            TransitionEvaluation(
                isNewVideoTransition = false,
                isInitialFeedEntry = false,
                structuralChangeDetected = false,
                scrollSignalPresent = isScrollOrSelectEvent,
                candidateSignature = currentSig,
                reason = "Ignored redundant/in-place event (same active container)"
            )
        }
    }
}
