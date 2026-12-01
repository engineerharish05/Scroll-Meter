package com.example.tracking.transition

import android.view.accessibility.AccessibilityEvent
import com.example.domain.model.AccessibilitySignalSnapshot
import com.example.domain.model.DecisionReasonCode
import com.example.domain.model.FeedClassificationState
import com.example.domain.model.ShortVideoPlatform
import com.example.domain.model.TransitionMachineState
import com.example.tracking.detection.FeedClassificationResult
import kotlin.math.abs

data class TransitionEvaluation(
    val isNewVideoTransition: Boolean,
    val isInitialFeedEntry: Boolean,
    val structuralChangeDetected: Boolean,
    val scrollSignalPresent: Boolean,
    val hasReliableVideoIdentity: Boolean,
    val candidateSignature: String,
    val logicalTransitionKey: String,
    val machineState: TransitionMachineState,
    val reasonCode: DecisionReasonCode,
    val reason: String
)

private data class PlatformFeedState(
    val state: TransitionMachineState = TransitionMachineState.OUTSIDE_FEED,
    val lastVideoIdentity: String = "",
    val lastScrollIndex: Int = -1,
    val enteredFeedMonotonicMillis: Long = 0L,
    val lastEventMonotonicMillis: Long = -1L,
    val lastTransitionMonotonicMillis: Long = 0L,
    val pendingSinceMonotonicMillis: Long = 0L,
    val recoveryUntilMonotonicMillis: Long = 0L,
    val recentVisitedIdentities: ArrayDeque<String> = ArrayDeque(),
    val recentVisitedIndices: ArrayDeque<Int> = ArrayDeque()
)

/**
 * Deterministic multi-signal short-video transition state machine.
 *
 * Design guarantees:
 * 1. Feed classification, video identity, and transition detection are strictly separated.
 * 2. Generic container signatures (e.g. `clips_viewer_view_pager#3`, `scroll_idx_0`) are
 *    NEVER treated as unique video IDs.
 * 3. Feed entry, feed resume, and service reconnection establish baseline state
 *    (STABILIZING / RECOVERING_AFTER_SERVICE_RESTART) and NEVER blindly increment a count.
 * 4. Uncertain / probable feed classifications and weak/missing video identities fail safe
 *    to non-counting states with explicit [DecisionReasonCode] values.
 * 5. Reverse swipes to a recently visited video slot/token in the active session are recorded
 *    as [DecisionReasonCode.SAME_VIDEO_REVISIT] (non-counting) rather than inflating counts.
 * 6. Out-of-order timestamps, stale in-memory state, and stuck pending transitions are handled
 *    defensively using monotonic elapsed timestamps.
 */
class TransitionDetector(
    private val stabilizationWindowMillis: Long = 400L,
    private val recoveryGraceMillis: Long = 1_500L,
    private val pendingTransitionTimeoutMillis: Long = 1_200L,
    private val staleStateTimeoutMillis: Long = 5 * 60_000L,
    private val minVerticalScrollDeltaPx: Int = 120,
    private val maxSessionHistory: Int = 12
) {

    private val platformStates = mutableMapOf<ShortVideoPlatform, PlatformFeedState>()

    fun currentState(platform: ShortVideoPlatform): TransitionMachineState {
        return platformStates[platform]?.state ?: TransitionMachineState.OUTSIDE_FEED
    }

    fun reset(platform: ShortVideoPlatform? = null) {
        if (platform == null) {
            platformStates.clear()
        } else {
            platformStates.remove(platform)
        }
    }

    /**
     * Marks all platforms as recovering after AccessibilityService connect/reconnect or interruption.
     * Prevents immediate blind counting while re-establishing the foreground feed baseline.
     */
    fun enterRecoveryMode(nowMonotonicMillis: Long) {
        val until = nowMonotonicMillis + recoveryGraceMillis
        ShortVideoPlatform.entries.forEach { platform ->
            platformStates[platform] = PlatformFeedState(
                state = TransitionMachineState.RECOVERING_AFTER_SERVICE_RESTART,
                lastEventMonotonicMillis = nowMonotonicMillis,
                recoveryUntilMonotonicMillis = until
            )
        }
    }

    /**
     * Resets any active platform state cleanly when switching away from supported apps or
     * when switching from one monitored platform to another.
     */
    fun onLeftPlatform(platform: ShortVideoPlatform? = null) {
        if (platform == null) {
            platformStates.keys.toList().forEach { key ->
                val current = platformStates[key] ?: return@forEach
                if (current.state != TransitionMachineState.RECOVERING_AFTER_SERVICE_RESTART) {
                    platformStates[key] = PlatformFeedState(state = TransitionMachineState.OUTSIDE_FEED)
                }
            }
        } else {
            platformStates[platform] = PlatformFeedState(state = TransitionMachineState.OUTSIDE_FEED)
        }
    }

    fun evaluate(
        snapshot: AccessibilitySignalSnapshot,
        classification: FeedClassificationResult
    ): TransitionEvaluation {
        val platform = classification.platform
        val nowMono = snapshot.effectiveMonotonicMillis

        // Clear other platforms if the user switched to a different monitored app
        platformStates.keys.toList().forEach { other ->
            if (other != platform && platformStates[other]?.state != TransitionMachineState.OUTSIDE_FEED &&
                platformStates[other]?.state != TransitionMachineState.RECOVERING_AFTER_SERVICE_RESTART
            ) {
                platformStates[other] = PlatformFeedState(state = TransitionMachineState.OUTSIDE_FEED)
            }
        }

        var prev = platformStates[platform] ?: PlatformFeedState()

        // Guard against out-of-order / regressive monotonic timestamps
        if (prev.lastEventMonotonicMillis >= 0L && nowMono < prev.lastEventMonotonicMillis) {
            return TransitionEvaluation(
                isNewVideoTransition = false,
                isInitialFeedEntry = false,
                structuralChangeDetected = false,
                scrollSignalPresent = isScrollOrSelectEvent(snapshot),
                hasReliableVideoIdentity = false,
                candidateSignature = "",
                logicalTransitionKey = "",
                machineState = prev.state,
                reasonCode = DecisionReasonCode.OUT_OF_ORDER_EVENT,
                reason = "Rejected out-of-order event ($nowMono < ${prev.lastEventMonotonicMillis})"
            )
        }

        // Expire stale in-memory state after extended inactivity
        if (prev.state != TransitionMachineState.OUTSIDE_FEED &&
            prev.state != TransitionMachineState.RECOVERING_AFTER_SERVICE_RESTART &&
            prev.lastEventMonotonicMillis >= 0L &&
            (nowMono - prev.lastEventMonotonicMillis) > staleStateTimeoutMillis
        ) {
            prev = PlatformFeedState(
                state = TransitionMachineState.OUTSIDE_FEED,
                lastEventMonotonicMillis = prev.lastEventMonotonicMillis
            )
        }

        // Auto-expire stuck TRANSITION_PENDING state if no confirming signal arrived in time
        if (prev.state == TransitionMachineState.TRANSITION_PENDING &&
            (nowMono - prev.pendingSinceMonotonicMillis) > pendingTransitionTimeoutMillis
        ) {
            val settledState = if (prev.lastVideoIdentity.isNotBlank() || prev.lastScrollIndex >= 0) {
                TransitionMachineState.VIDEO_CONFIRMED
            } else {
                TransitionMachineState.IN_FEED_VIDEO_UNKNOWN
            }
            prev = prev.copy(state = settledState, pendingSinceMonotonicMillis = 0L)
        }

        // 1. Handle non-confirmed feed states strictly (NOT_FEED, PROBABLE_FEED, UNKNOWN)
        if (!classification.isConfirmedShortVideoFeed) {
            return handleNonConfirmedFeed(snapshot, classification, prev, nowMono)
        }

        val videoIdentity = extractReliableVideoIdentity(snapshot)
        val validIndex = extractValidScrollIndex(snapshot)
        val isScrollEvent = snapshot.eventType == AccessibilityEvent.TYPE_VIEW_SCROLLED
        val isSelectEvent = snapshot.eventType == AccessibilityEvent.TYPE_VIEW_SELECTED
        val isScrollOrSelect = isScrollEvent || isSelectEvent
        val isWindowOrContent = snapshot.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED ||
            snapshot.eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED
        val hasStrongVerticalScroll = isScrollEvent &&
            abs(snapshot.scrollDeltaY) >= minVerticalScrollDeltaPx &&
            abs(snapshot.scrollDeltaY) >= abs(snapshot.scrollDeltaX) * 2

        // 2. Service recovery grace period: establish baseline without counting
        if (prev.state == TransitionMachineState.RECOVERING_AFTER_SERVICE_RESTART) {
            val updatedIdentities = ArrayDeque(prev.recentVisitedIdentities)
            val updatedIndices = ArrayDeque(prev.recentVisitedIndices)
            if (videoIdentity.isNotBlank()) rememberBounded(updatedIdentities, videoIdentity)
            if (validIndex >= 0) rememberBounded(updatedIndices, validIndex)

            val withinGrace = nowMono < prev.recoveryUntilMonotonicMillis
            val nextState = if (withinGrace) {
                TransitionMachineState.RECOVERING_AFTER_SERVICE_RESTART
            } else if (videoIdentity.isNotBlank() || validIndex >= 0) {
                TransitionMachineState.VIDEO_CONFIRMED
            } else {
                TransitionMachineState.IN_FEED_VIDEO_UNKNOWN
            }

            platformStates[platform] = prev.copy(
                state = nextState,
                lastVideoIdentity = videoIdentity.ifBlank { prev.lastVideoIdentity },
                lastScrollIndex = if (validIndex >= 0) validIndex else prev.lastScrollIndex,
                enteredFeedMonotonicMillis = if (prev.enteredFeedMonotonicMillis == 0L) nowMono else prev.enteredFeedMonotonicMillis,
                lastEventMonotonicMillis = nowMono,
                recentVisitedIdentities = updatedIdentities,
                recentVisitedIndices = updatedIndices
            )
            return TransitionEvaluation(
                isNewVideoTransition = false,
                isInitialFeedEntry = true,
                structuralChangeDetected = false,
                scrollSignalPresent = isScrollOrSelect,
                hasReliableVideoIdentity = videoIdentity.isNotBlank(),
                candidateSignature = videoIdentity,
                logicalTransitionKey = "",
                machineState = nextState,
                reasonCode = DecisionReasonCode.SERVICE_RECOVERY_GRACE,
                reason = "Service recovery baseline established without counting"
            )
        }

        // 3. Returning from temporary overlay (e.g. comments/share sheet closed)
        if (prev.state == TransitionMachineState.FEED_EXITING) {
            val sameIdentity = videoIdentity.isNotBlank() && videoIdentity == prev.lastVideoIdentity
            val sameIndex = validIndex >= 0 && validIndex == prev.lastScrollIndex
            val identityMissing = videoIdentity.isBlank() && validIndex < 0

            val nextState = if (videoIdentity.isNotBlank() || validIndex >= 0 || prev.lastVideoIdentity.isNotBlank() || prev.lastScrollIndex >= 0) {
                TransitionMachineState.VIDEO_CONFIRMED
            } else {
                TransitionMachineState.IN_FEED_VIDEO_UNKNOWN
            }

            // Returning to same video (or unknown) after closing overlay NEVER counts
            if (sameIdentity || sameIndex || identityMissing || !isScrollOrSelect) {
                platformStates[platform] = prev.copy(
                    state = nextState,
                    lastVideoIdentity = videoIdentity.ifBlank { prev.lastVideoIdentity },
                    lastScrollIndex = if (validIndex >= 0) validIndex else prev.lastScrollIndex,
                    lastEventMonotonicMillis = nowMono
                )
                return TransitionEvaluation(
                    isNewVideoTransition = false,
                    isInitialFeedEntry = false,
                    structuralChangeDetected = false,
                    scrollSignalPresent = isScrollOrSelect,
                    hasReliableVideoIdentity = videoIdentity.isNotBlank(),
                    candidateSignature = videoIdentity,
                    logicalTransitionKey = "",
                    machineState = nextState,
                    reasonCode = DecisionReasonCode.SAME_VIDEO_REFRESH,
                    reason = "Returned to active feed after overlay closed; same video preserved"
                )
            }
            // Otherwise fall through to evaluate a genuine new transition
            prev = prev.copy(state = nextState)
        }

        // 4. Fresh entry into confirmed short-video feed -> STABILIZING (NEVER counts automatically)
        if (prev.state == TransitionMachineState.OUTSIDE_FEED ||
            prev.state == TransitionMachineState.FEED_ENTERING
        ) {
            val updatedIdentities = ArrayDeque<String>()
            val updatedIndices = ArrayDeque<Int>()
            if (videoIdentity.isNotBlank()) rememberBounded(updatedIdentities, videoIdentity)
            if (validIndex >= 0) rememberBounded(updatedIndices, validIndex)

            platformStates[platform] = PlatformFeedState(
                state = TransitionMachineState.STABILIZING,
                lastVideoIdentity = videoIdentity,
                lastScrollIndex = validIndex,
                enteredFeedMonotonicMillis = nowMono,
                lastEventMonotonicMillis = nowMono,
                lastTransitionMonotonicMillis = nowMono,
                recentVisitedIdentities = updatedIdentities,
                recentVisitedIndices = updatedIndices
            )
            return TransitionEvaluation(
                isNewVideoTransition = false,
                isInitialFeedEntry = true,
                structuralChangeDetected = false,
                scrollSignalPresent = isScrollOrSelect,
                hasReliableVideoIdentity = videoIdentity.isNotBlank(),
                candidateSignature = videoIdentity,
                logicalTransitionKey = "",
                machineState = TransitionMachineState.STABILIZING,
                reasonCode = DecisionReasonCode.FEED_ENTRY_STABILIZING,
                reason = "Entered ${classification.screenClassification.label}; baseline stabilizing (not counted)"
            )
        }

        // 5. While in STABILIZING, hold non-counting until stabilization window completes
        if (prev.state == TransitionMachineState.STABILIZING) {
            val elapsedSinceEntry = nowMono - prev.enteredFeedMonotonicMillis
            val updatedIdentities = ArrayDeque(prev.recentVisitedIdentities)
            val updatedIndices = ArrayDeque(prev.recentVisitedIndices)
            val baselineIdentity = prev.lastVideoIdentity.ifBlank { videoIdentity }
            val baselineIndex = if (prev.lastScrollIndex >= 0) prev.lastScrollIndex else validIndex
            if (baselineIdentity.isNotBlank()) rememberBounded(updatedIdentities, baselineIdentity)
            if (baselineIndex >= 0) rememberBounded(updatedIndices, baselineIndex)

            if (elapsedSinceEntry < stabilizationWindowMillis) {
                platformStates[platform] = prev.copy(
                    state = TransitionMachineState.STABILIZING,
                    lastVideoIdentity = baselineIdentity,
                    lastScrollIndex = baselineIndex,
                    lastEventMonotonicMillis = nowMono,
                    recentVisitedIdentities = updatedIdentities,
                    recentVisitedIndices = updatedIndices
                )
                return TransitionEvaluation(
                    isNewVideoTransition = false,
                    isInitialFeedEntry = true,
                    structuralChangeDetected = false,
                    scrollSignalPresent = isScrollOrSelect,
                    hasReliableVideoIdentity = baselineIdentity.isNotBlank(),
                    candidateSignature = baselineIdentity,
                    logicalTransitionKey = "",
                    machineState = TransitionMachineState.STABILIZING,
                    reasonCode = DecisionReasonCode.FEED_ENTRY_STABILIZING,
                    reason = "Feed stabilizing (${elapsedSinceEntry}ms/${stabilizationWindowMillis}ms); baseline updated"
                )
            }

            // Stabilization complete -> promote to VIDEO_CONFIRMED or IN_FEED_VIDEO_UNKNOWN
            val promotedState = if (baselineIdentity.isNotBlank() || baselineIndex >= 0) {
                TransitionMachineState.VIDEO_CONFIRMED
            } else {
                TransitionMachineState.IN_FEED_VIDEO_UNKNOWN
            }
            prev = prev.copy(
                state = promotedState,
                lastVideoIdentity = baselineIdentity,
                lastScrollIndex = baselineIndex,
                recentVisitedIdentities = updatedIdentities,
                recentVisitedIndices = updatedIndices
            )
        }

        // 6. Inside confirmed & stabilized feed: evaluate genuine new-video transition evidence
        val identityChanged = videoIdentity.isNotBlank() &&
            prev.lastVideoIdentity.isNotBlank() &&
            videoIdentity != prev.lastVideoIdentity
        val firstIdentityObservedInFeed = videoIdentity.isNotBlank() && prev.lastVideoIdentity.isBlank()

        val indexChanged = validIndex >= 0 &&
            prev.lastScrollIndex >= 0 &&
            validIndex != prev.lastScrollIndex
        val firstIndexObservedInFeed = validIndex >= 0 && prev.lastScrollIndex < 0

        // If we had no baseline identity/index yet and just observed our first one without a transition,
        // lock it in as baseline without counting!
        if (!identityChanged && !indexChanged && (firstIdentityObservedInFeed || firstIndexObservedInFeed) &&
            prev.state != TransitionMachineState.TRANSITION_PENDING
        ) {
            val updatedIdentities = ArrayDeque(prev.recentVisitedIdentities)
            val updatedIndices = ArrayDeque(prev.recentVisitedIndices)
            if (videoIdentity.isNotBlank()) rememberBounded(updatedIdentities, videoIdentity)
            if (validIndex >= 0) rememberBounded(updatedIndices, validIndex)
            platformStates[platform] = prev.copy(
                state = TransitionMachineState.VIDEO_CONFIRMED,
                lastVideoIdentity = videoIdentity.ifBlank { prev.lastVideoIdentity },
                lastScrollIndex = if (validIndex >= 0) validIndex else prev.lastScrollIndex,
                lastEventMonotonicMillis = nowMono,
                recentVisitedIdentities = updatedIdentities,
                recentVisitedIndices = updatedIndices
            )
            return TransitionEvaluation(
                isNewVideoTransition = false,
                isInitialFeedEntry = false,
                structuralChangeDetected = false,
                scrollSignalPresent = isScrollOrSelect,
                hasReliableVideoIdentity = videoIdentity.isNotBlank(),
                candidateSignature = videoIdentity,
                logicalTransitionKey = "",
                machineState = TransitionMachineState.VIDEO_CONFIRMED,
                reasonCode = DecisionReasonCode.FEED_CONFIRMED,
                reason = "Baseline video identity/slot locked in without counting"
            )
        }

        // Detect reverse swipe / revisit to a video already viewed in this active feed session
        val isReverseDirection = (isScrollEvent && snapshot.scrollDeltaY <= -minVerticalScrollDeltaPx) ||
            (indexChanged && validIndex < prev.lastScrollIndex)
        val isIdentityRevisit = identityChanged && videoIdentity in prev.recentVisitedIdentities
        val isIndexRevisit = indexChanged && validIndex in prev.recentVisitedIndices

        if ((identityChanged || indexChanged) && (isIdentityRevisit || (isReverseDirection && isIndexRevisit))) {
            platformStates[platform] = prev.copy(
                state = TransitionMachineState.VIDEO_CONFIRMED,
                lastVideoIdentity = videoIdentity.ifBlank { prev.lastVideoIdentity },
                lastScrollIndex = if (validIndex >= 0) validIndex else prev.lastScrollIndex,
                lastEventMonotonicMillis = nowMono,
                pendingSinceMonotonicMillis = 0L
            )
            return TransitionEvaluation(
                isNewVideoTransition = false,
                isInitialFeedEntry = false,
                structuralChangeDetected = true,
                scrollSignalPresent = isScrollOrSelect,
                hasReliableVideoIdentity = videoIdentity.isNotBlank(),
                candidateSignature = videoIdentity,
                logicalTransitionKey = "",
                machineState = TransitionMachineState.VIDEO_CONFIRMED,
                reasonCode = DecisionReasonCode.SAME_VIDEO_REVISIT,
                reason = "Reverse swipe / revisit to previously viewed video in active session (not double-counted)"
            )
        }

        // Evaluate whether multi-signal evidence confirms a NEW short video transition:
        // - Path A: Distinct reliable structural video token + scroll/select/content/window event
        // - Path B: Supporting pager index advanced + scroll/select/strong scroll or completing TRANSITION_PENDING
        val confirmedByIdentity = identityChanged && (isScrollOrSelect || isWindowOrContent)
        val confirmedByPagerSlot = indexChanged &&
            (isScrollOrSelect || hasStrongVerticalScroll || prev.state == TransitionMachineState.TRANSITION_PENDING)

        if (confirmedByIdentity || confirmedByPagerSlot) {
            val updatedIdentities = ArrayDeque(prev.recentVisitedIdentities)
            val updatedIndices = ArrayDeque(prev.recentVisitedIndices)
            val nextIdentity = videoIdentity.ifBlank { prev.lastVideoIdentity }
            val nextIndex = if (validIndex >= 0) validIndex else prev.lastScrollIndex

            if (videoIdentity.isNotBlank()) rememberBounded(updatedIdentities, videoIdentity)
            if (validIndex >= 0) rememberBounded(updatedIndices, validIndex)

            val logicalKey = buildLogicalTransitionKey(
                platform = platform,
                feedTypeName = classification.feedType.name,
                videoIdentity = if (confirmedByIdentity) videoIdentity else "",
                prevIndex = prev.lastScrollIndex,
                newIndex = validIndex
            )

            platformStates[platform] = prev.copy(
                state = TransitionMachineState.VIDEO_CONFIRMED,
                lastVideoIdentity = nextIdentity,
                lastScrollIndex = nextIndex,
                lastEventMonotonicMillis = nowMono,
                lastTransitionMonotonicMillis = nowMono,
                pendingSinceMonotonicMillis = 0L,
                recentVisitedIdentities = updatedIdentities,
                recentVisitedIndices = updatedIndices
            )

            return TransitionEvaluation(
                isNewVideoTransition = true,
                isInitialFeedEntry = false,
                structuralChangeDetected = true,
                scrollSignalPresent = isScrollOrSelect || hasStrongVerticalScroll || prev.state == TransitionMachineState.TRANSITION_PENDING,
                hasReliableVideoIdentity = confirmedByIdentity,
                candidateSignature = videoIdentity.ifBlank { "slot_${prev.lastScrollIndex}_to_$validIndex" },
                logicalTransitionKey = logicalKey,
                machineState = TransitionMachineState.VIDEO_CONFIRMED,
                reasonCode = DecisionReasonCode.NEW_VIDEO_CONFIRMED,
                reason = if (confirmedByIdentity) {
                    "New video confirmed via distinct structural token"
                } else {
                    "New video confirmed via pager slot transition (${prev.lastScrollIndex} -> $validIndex)"
                }
            )
        }

        // If a strong vertical scroll started without an immediate slot/token change, enter TRANSITION_PENDING
        // rather than blindly counting a raw scroll event!
        if (hasStrongVerticalScroll && snapshot.scrollDeltaY > 0) {
            platformStates[platform] = prev.copy(
                state = TransitionMachineState.TRANSITION_PENDING,
                lastEventMonotonicMillis = nowMono,
                pendingSinceMonotonicMillis = nowMono
            )
            return TransitionEvaluation(
                isNewVideoTransition = false,
                isInitialFeedEntry = false,
                structuralChangeDetected = false,
                scrollSignalPresent = true,
                hasReliableVideoIdentity = videoIdentity.isNotBlank(),
                candidateSignature = videoIdentity,
                logicalTransitionKey = "",
                machineState = TransitionMachineState.TRANSITION_PENDING,
                reasonCode = DecisionReasonCode.WEAK_TRANSITION_SIGNAL,
                reason = "Vertical scroll started without confirmed video change yet (pending confirmation)"
            )
        }

        // Missing both reliable video identity and valid pager index -> explicit IN_FEED_VIDEO_UNKNOWN
        if (videoIdentity.isBlank() && validIndex < 0 && prev.lastVideoIdentity.isBlank() && prev.lastScrollIndex < 0) {
            platformStates[platform] = prev.copy(
                state = TransitionMachineState.IN_FEED_VIDEO_UNKNOWN,
                lastEventMonotonicMillis = nowMono
            )
            return TransitionEvaluation(
                isNewVideoTransition = false,
                isInitialFeedEntry = false,
                structuralChangeDetected = false,
                scrollSignalPresent = isScrollOrSelect,
                hasReliableVideoIdentity = false,
                candidateSignature = "",
                logicalTransitionKey = "",
                machineState = TransitionMachineState.IN_FEED_VIDEO_UNKNOWN,
                reasonCode = DecisionReasonCode.UNKNOWN_VIDEO_IDENTITY,
                reason = "In confirmed feed but no reliable video identity or pager slot available (not counted)"
            )
        }

        // Same video in-place refresh / like / pause / loop / minor micro-scroll
        platformStates[platform] = prev.copy(
            lastEventMonotonicMillis = nowMono
        )
        return TransitionEvaluation(
            isNewVideoTransition = false,
            isInitialFeedEntry = false,
            structuralChangeDetected = false,
            scrollSignalPresent = isScrollOrSelect,
            hasReliableVideoIdentity = videoIdentity.isNotBlank(),
            candidateSignature = videoIdentity,
            logicalTransitionKey = "",
            machineState = prev.state,
            reasonCode = DecisionReasonCode.SAME_VIDEO_REFRESH,
            reason = "In-place refresh or unchanged video (not counted)"
        )
    }

    private fun handleNonConfirmedFeed(
        snapshot: AccessibilitySignalSnapshot,
        classification: FeedClassificationResult,
        prev: PlatformFeedState,
        nowMono: Long
    ): TransitionEvaluation {
        val platform = classification.platform
        val isTemporaryOverlay = classification.isExcludedContext &&
            (classification.screenClassification.name.contains("COMMENTS") ||
                classification.screenClassification.name.contains("EXCLUDED_OVERLAY"))

        val wasInFeed = prev.state in setOf(
            TransitionMachineState.STABILIZING,
            TransitionMachineState.VIDEO_CONFIRMED,
            TransitionMachineState.IN_FEED_VIDEO_UNKNOWN,
            TransitionMachineState.TRANSITION_PENDING
        )

        val nextState = when {
            prev.state == TransitionMachineState.RECOVERING_AFTER_SERVICE_RESTART ->
                TransitionMachineState.RECOVERING_AFTER_SERVICE_RESTART
            isTemporaryOverlay && wasInFeed -> {
                // Preserve video baseline so closing comments/share sheet doesn't double-count
                platformStates[platform] = prev.copy(
                    state = TransitionMachineState.FEED_EXITING,
                    lastEventMonotonicMillis = nowMono,
                    pendingSinceMonotonicMillis = 0L
                )
                TransitionMachineState.FEED_EXITING
            }
            classification.classificationState == FeedClassificationState.NOT_FEED -> {
                // Definitive navigation out of short-video feed (Home, Search, Profile, Long-form, DMs)
                platformStates[platform] = PlatformFeedState(
                    state = TransitionMachineState.OUTSIDE_FEED,
                    lastEventMonotonicMillis = nowMono
                )
                TransitionMachineState.OUTSIDE_FEED
            }
            else -> {
                // PROBABLE_FEED or UNKNOWN -> never count, keep safe non-counting state
                if (!wasInFeed) {
                    platformStates[platform] = prev.copy(
                        state = TransitionMachineState.OUTSIDE_FEED,
                        lastEventMonotonicMillis = nowMono
                    )
                    TransitionMachineState.OUTSIDE_FEED
                } else {
                    platformStates[platform] = prev.copy(
                        state = TransitionMachineState.OUTSIDE_FEED,
                        lastEventMonotonicMillis = nowMono
                    )
                    TransitionMachineState.OUTSIDE_FEED
                }
            }
        }

        val reasonCode = when {
            classification.isExcludedContext -> DecisionReasonCode.EXCLUDED_CONTEXT
            wasInFeed -> DecisionReasonCode.FEED_EXITED
            else -> DecisionReasonCode.UNCERTAIN_FEED
        }

        return TransitionEvaluation(
            isNewVideoTransition = false,
            isInitialFeedEntry = false,
            structuralChangeDetected = false,
            scrollSignalPresent = isScrollOrSelectEvent(snapshot),
            hasReliableVideoIdentity = false,
            candidateSignature = "",
            logicalTransitionKey = "",
            machineState = nextState,
            reasonCode = reasonCode,
            reason = "Not in confirmed short-video feed (${classification.classificationState.label}: ${classification.screenClassification.label})"
        )
    }

    private fun extractReliableVideoIdentity(snapshot: AccessibilitySignalSnapshot): String {
        val explicitToken = snapshot.videoStructuralToken.trim()
        if (explicitToken.isNotBlank() && !isGenericContainerSignature(explicitToken)) {
            return explicitToken
        }
        val sig = snapshot.activeContainerSignature.trim()
        if (sig.isNotBlank() && !isGenericContainerSignature(sig)) {
            return sig
        }
        return ""
    }

    private fun extractValidScrollIndex(snapshot: AccessibilitySignalSnapshot): Int {
        val idx = snapshot.scrollIndex
        if (idx < 0) return -1
        // Reject obviously invalid index >= itemCount when itemCount is reported
        if (snapshot.itemCount > 0 && idx >= snapshot.itemCount) return -1
        return idx
    }

    private fun isScrollOrSelectEvent(snapshot: AccessibilitySignalSnapshot): Boolean {
        return snapshot.eventType == AccessibilityEvent.TYPE_VIEW_SCROLLED ||
            snapshot.eventType == AccessibilityEvent.TYPE_VIEW_SELECTED
    }

    private fun buildLogicalTransitionKey(
        platform: ShortVideoPlatform,
        feedTypeName: String,
        videoIdentity: String,
        prevIndex: Int,
        newIndex: Int
    ): String {
        return if (videoIdentity.isNotBlank()) {
            "${platform.name}:$feedTypeName:tok:$videoIdentity"
        } else {
            "${platform.name}:$feedTypeName:slot:$prevIndex->$newIndex"
        }
    }

    private fun <T> rememberBounded(deque: ArrayDeque<T>, item: T) {
        if (deque.contains(item)) return
        if (deque.size >= maxSessionHistory) {
            deque.removeFirst()
        }
        deque.addLast(item)
    }

    companion object {
        private val GENERIC_CONTAINER_TOKENS = listOf(
            "pager", "recycler", "view_pager", "container", "root",
            "scroll_idx_", "entry_", "anon", "unknown", "listview"
        )

        /**
         * Returns true when a signature represents a generic reusable feed container
         * (e.g. `clips_viewer_view_pager#3` or `scroll_idx_0`) rather than a distinct video identity.
         */
        fun isGenericContainerSignature(signature: String): Boolean {
            val trimmed = signature.trim().lowercase()
            if (trimmed.isEmpty()) return true
            if (trimmed.contains('#')) return true
            return GENERIC_CONTAINER_TOKENS.any { token ->
                trimmed == token || trimmed.startsWith(token) || trimmed.contains("_$token") || trimmed.contains("${token}_")
            }
        }
    }
}
