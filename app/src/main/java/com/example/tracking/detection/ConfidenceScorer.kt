package com.example.tracking.detection

import com.example.domain.model.ConfidenceLevel
import com.example.tracking.transition.TransitionEvaluation

/**
 * Combines feed classification certainty and transition evidence into an auditable confidence score.
 * Fails conservatively when structural signals are incomplete.
 */
class ConfidenceScorer {

    fun evaluate(
        classification: FeedClassificationResult,
        transition: TransitionEvaluation
    ): ConfidenceLevel {
        if (!classification.isShortVideoFeed || !transition.isNewVideoTransition) {
            return ConfidenceLevel.LOW
        }

        return when {
            classification.confidence == ConfidenceLevel.HIGH &&
                transition.structuralChangeDetected -> ConfidenceLevel.HIGH

            classification.confidence == ConfidenceLevel.HIGH &&
                transition.scrollSignalPresent -> ConfidenceLevel.MEDIUM

            classification.confidence == ConfidenceLevel.MEDIUM &&
                transition.structuralChangeDetected &&
                (transition.scrollSignalPresent || transition.isInitialFeedEntry) -> ConfidenceLevel.MEDIUM

            else -> ConfidenceLevel.LOW
        }
    }
}
