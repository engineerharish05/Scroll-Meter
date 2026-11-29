package com.example.tracking.deduplication

import com.example.domain.model.FeedType
import com.example.domain.model.ShortVideoPlatform

data class DeduplicationDecision(
    val isDuplicate: Boolean,
    val deduplicationKey: String,
    val reason: String
)

private data class RecentFingerprintRecord(
    val key: String,
    val timestampMillis: Long
)

/**
 * Multi-layer deduplication guard combining:
 * 1. Short transition cooldown per platform (prevents burst accessibility events for one swipe)
 * 2. Recent state fingerprint window (prevents double-counting the exact same active video ID/signature)
 * Avoids suppressing legitimate consecutive videos by keeping cooldown tight (~750ms) and fingerprinting active containers.
 */
class EventDeduplicator(
    private val transitionCooldownMillis: Long = 750L,
    private val sameVideoWindowMillis: Long = 15_000L
) {
    private val lastCountTimeByPlatform = mutableMapOf<ShortVideoPlatform, Long>()
    private val recentFingerprints = ArrayDeque<RecentFingerprintRecord>()

    fun evaluate(
        platform: ShortVideoPlatform,
        feedType: FeedType,
        candidateSignature: String,
        timestampMillis: Long
    ): DeduplicationDecision {
        pruneOldRecords(timestampMillis)

        val dedupKey = "${platform.name}:${feedType.name}:${candidateSignature.ifBlank { "anon" }}"

        // 1. Check rapid burst cooldown for same platform
        val lastPlatformCount = lastCountTimeByPlatform[platform]
        if (lastPlatformCount != null && (timestampMillis - lastPlatformCount) in 0 until transitionCooldownMillis) {
            return DeduplicationDecision(
                isDuplicate = true,
                deduplicationKey = dedupKey,
                reason = "Suppressed by ${transitionCooldownMillis}ms transition cooldown"
            )
        }

        // 2. Check exact active-video fingerprint within window (prevents reopening/refresh duplicate)
        if (candidateSignature.isNotBlank()) {
            val match = recentFingerprints.firstOrNull {
                it.key == dedupKey && (timestampMillis - it.timestampMillis) in 0 until sameVideoWindowMillis
            }
            if (match != null) {
                return DeduplicationDecision(
                    isDuplicate = true,
                    deduplicationKey = dedupKey,
                    reason = "Duplicate video fingerprint seen ${(timestampMillis - match.timestampMillis)}ms ago"
                )
            }
        }

        // Accept and record
        lastCountTimeByPlatform[platform] = timestampMillis
        if (candidateSignature.isNotBlank()) {
            recentFingerprints.addLast(RecentFingerprintRecord(dedupKey, timestampMillis))
        }
        return DeduplicationDecision(
            isDuplicate = false,
            deduplicationKey = dedupKey,
            reason = "Unique transition accepted"
        )
    }

    fun clear() {
        lastCountTimeByPlatform.clear()
        recentFingerprints.clear()
    }

    private fun pruneOldRecords(nowMillis: Long) {
        while (recentFingerprints.isNotEmpty() &&
            (nowMillis - recentFingerprints.first().timestampMillis) > sameVideoWindowMillis
        ) {
            recentFingerprints.removeFirst()
        }
    }
}
