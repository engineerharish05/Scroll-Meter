package com.example.tracking.deduplication

import com.example.domain.model.DecisionReasonCode
import com.example.domain.model.FeedType
import com.example.domain.model.ShortVideoPlatform

data class DeduplicationDecision(
    val isDuplicate: Boolean,
    val deduplicationKey: String,
    val reasonCode: DecisionReasonCode,
    val reason: String
)

private data class AcceptedTransitionRecord(
    val logicalKey: String,
    val monotonicMillis: Long
)

/**
 * Logical-transition deduplicator designed to collapse duplicate accessibility notifications
 * for the SAME logical video transition without dropping legitimate rapid swipes to DIFFERENT videos.
 *
 * Key properties:
 * - No global per-platform cooldown that suppresses rapid distinct transitions.
 * - Scoped to a stable logical transition key ([logicalTransitionKey]) within a bounded monotonic window.
 * - Guards defensively against out-of-order timestamps, clock regressions, and event storms.
 * - Supports transactional two-phase check + commit ([check] followed by [commitAccepted]) so a
 *   failed database write never poisons deduplication state.
 */
class EventDeduplicator(
    private val sameTransitionWindowMillis: Long = 10_000L,
    private val maxTrackedKeys: Int = 128
) {
    private val recentKeysByPlatform = mutableMapOf<ShortVideoPlatform, ArrayDeque<AcceptedTransitionRecord>>()
    private val lastAcceptedMonotonicByPlatform = mutableMapOf<ShortVideoPlatform, Long>()

    /**
     * Checks whether a logical transition would be a duplicate WITHOUT mutating state.
     * Call [commitAccepted] only after persistence succeeds.
     */
    fun check(
        platform: ShortVideoPlatform,
        feedType: FeedType,
        logicalTransitionKey: String,
        monotonicTimeMillis: Long
    ): DeduplicationDecision {
        val normalizedKey = normalizeKey(platform, feedType, logicalTransitionKey)
        if (logicalTransitionKey.isBlank()) {
            return DeduplicationDecision(
                isDuplicate = true,
                deduplicationKey = normalizedKey,
                reasonCode = DecisionReasonCode.UNKNOWN_VIDEO_IDENTITY,
                reason = "Missing logical transition key; cannot deduplicate safely"
            )
        }

        val lastAccepted = lastAcceptedMonotonicByPlatform[platform]
        if (lastAccepted != null && monotonicTimeMillis < lastAccepted) {
            return DeduplicationDecision(
                isDuplicate = true,
                deduplicationKey = normalizedKey,
                reasonCode = DecisionReasonCode.OUT_OF_ORDER_EVENT,
                reason = "Out-of-order transition timestamp ($monotonicTimeMillis < $lastAccepted)"
            )
        }

        val queue = recentKeysByPlatform[platform]
        if (queue != null) {
            pruneOldRecords(queue, monotonicTimeMillis)
            val existing = queue.firstOrNull { record ->
                record.logicalKey == normalizedKey &&
                    (monotonicTimeMillis - record.monotonicMillis) in 0L..sameTransitionWindowMillis
            }
            if (existing != null) {
                return DeduplicationDecision(
                    isDuplicate = true,
                    deduplicationKey = normalizedKey,
                    reasonCode = DecisionReasonCode.DUPLICATE_EVENT,
                    reason = "Duplicate logical transition seen ${monotonicTimeMillis - existing.monotonicMillis}ms ago"
                )
            }
        }

        return DeduplicationDecision(
            isDuplicate = false,
            deduplicationKey = normalizedKey,
            reasonCode = DecisionReasonCode.NEW_VIDEO_CONFIRMED,
            reason = "Unique logical transition accepted"
        )
    }

    /**
     * Records an accepted transition after durable persistence succeeds.
     */
    fun commitAccepted(
        platform: ShortVideoPlatform,
        deduplicationKey: String,
        monotonicTimeMillis: Long
    ) {
        val queue = recentKeysByPlatform.getOrPut(platform) { ArrayDeque() }
        pruneOldRecords(queue, monotonicTimeMillis)
        while (queue.size >= maxTrackedKeys) {
            queue.removeFirst()
        }
        queue.addLast(AcceptedTransitionRecord(deduplicationKey, monotonicTimeMillis))
        val prev = lastAcceptedMonotonicByPlatform[platform]
        if (prev == null || monotonicTimeMillis >= prev) {
            lastAcceptedMonotonicByPlatform[platform] = monotonicTimeMillis
        }
    }

    /**
     * Convenience one-step check-and-commit for direct unit tests or non-transactional callers.
     */
    fun evaluate(
        platform: ShortVideoPlatform,
        feedType: FeedType,
        candidateSignature: String,
        timestampMillis: Long
    ): DeduplicationDecision {
        val decision = check(platform, feedType, candidateSignature, timestampMillis)
        if (!decision.isDuplicate) {
            commitAccepted(platform, decision.deduplicationKey, timestampMillis)
        }
        return decision
    }

    fun clear(platform: ShortVideoPlatform? = null) {
        if (platform == null) {
            recentKeysByPlatform.clear()
            lastAcceptedMonotonicByPlatform.clear()
        } else {
            recentKeysByPlatform.remove(platform)
            lastAcceptedMonotonicByPlatform.remove(platform)
        }
    }

    private fun normalizeKey(
        platform: ShortVideoPlatform,
        feedType: FeedType,
        logicalTransitionKey: String
    ): String {
        val trimmed = logicalTransitionKey.trim()
        val prefix = "${platform.name}:${feedType.name}:"
        return if (trimmed.startsWith(prefix)) trimmed else "$prefix${trimmed.ifBlank { "missing" }}"
    }

    private fun pruneOldRecords(queue: ArrayDeque<AcceptedTransitionRecord>, nowMono: Long) {
        while (queue.isNotEmpty()) {
            val age = nowMono - queue.first().monotonicMillis
            if (age > sameTransitionWindowMillis || age < 0L) {
                queue.removeFirst()
            } else {
                break
            }
        }
    }
}
