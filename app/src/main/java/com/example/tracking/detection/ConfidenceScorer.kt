package com.example.tracking.detection

import com.example.domain.model.ConfidenceLevel
import com.example.domain.model.DecisionReasonCode
import com.example.domain.model.FeedClassificationState
import com.example.tracking.transition.TransitionEvaluation

data class ConfidenceEvaluation(
    val level: ConfidenceLevel,
    val reasonCode: DecisionReasonCode,
    val explanation: String
)

/**
 * Evidence-based, auditable confidence evaluator.
 *
 * Rules:
 * - Requires [FeedClassificationState.CONFIRMED_FEED] AND [TransitionEvaluation.isNewVideoTransition].
 * - Multiple weak signals or PROBABLE/UNKNOWN feed states can NEVER be promoted to MEDIUM or HIGH.
 * - Initial feed entry / stabilization NEVER produces a counting confidence.
 * - HIGH requires strong confirmed feed + distinct reliable video identity OR confirmed pager slot + scroll signal.
 * - MEDIUM requires confirmed feed + structural pager/slot change without contradicting signals.
 */
class ConfidenceScorer {

    fun evaluateDetailed(
        classification: FeedClassificationResult,
        transition: TransitionEvaluation
    ): ConfidenceEvaluation {
        if (classification.classificationState != FeedClassificationState.CONFIRMED_FEED ||
            classification.isExcludedContext
        ) {
            return ConfidenceEvaluation(
                level = ConfidenceLevel.LOW,
                reasonCode = classification.reasonCode,
                explanation = "Feed is not confirmed (${classification.classificationState.label})"
            )
        }

        if (!transition.isNewVideoTransition || transition.isInitialFeedEntry) {
            return ConfidenceEvaluation(
                level = ConfidenceLevel.LOW,
                reasonCode = transition.reasonCode,
                explanation = transition.reason
            )
        }

        return when {
            // Strongest: confirmed feed + reliable structural video identity + structural change
            classification.strongSignalCount >= 2 &&
                transition.hasReliableVideoIdentity &&
                transition.structuralChangeDetected -> ConfidenceEvaluation(
                level = ConfidenceLevel.HIGH,
                reasonCode = DecisionReasonCode.NEW_VIDEO_CONFIRMED,
                explanation = "Confirmed feed (${classification.strongSignalCount} strong IDs) + distinct video token"
            )

            // Strong: confirmed feed + reliable video identity OR confirmed pager slot transition with scroll evidence
            classification.confidence == ConfidenceLevel.HIGH &&
                transition.structuralChangeDetected &&
                (transition.hasReliableVideoIdentity || transition.scrollSignalPresent) -> ConfidenceEvaluation(
                level = ConfidenceLevel.HIGH,
                reasonCode = DecisionReasonCode.NEW_VIDEO_CONFIRMED,
                explanation = "Confirmed feed + structural transition with scroll/identity corroboration"
            )

            // Moderate: confirmed feed + structural change without explicit scroll delta
            classification.confidence == ConfidenceLevel.HIGH &&
                transition.structuralChangeDetected -> ConfidenceEvaluation(
                level = ConfidenceLevel.MEDIUM,
                reasonCode = DecisionReasonCode.NEW_VIDEO_CONFIRMED,
                explanation = "Confirmed feed + structural pager slot change"
            )

            else -> ConfidenceEvaluation(
                level = ConfidenceLevel.LOW,
                reasonCode = DecisionReasonCode.WEAK_TRANSITION_SIGNAL,
                explanation = "Insufficient transition evidence; rejected conservatively"
            )
        }
    }

    fun evaluate(
        classification: FeedClassificationResult,
        transition: TransitionEvaluation
    ): ConfidenceLevel = evaluateDetailed(classification, transition).level
}
