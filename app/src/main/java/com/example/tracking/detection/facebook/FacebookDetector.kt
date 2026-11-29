package com.example.tracking.detection.facebook

import com.example.domain.model.AccessibilitySignalSnapshot
import com.example.domain.model.ConfidenceLevel
import com.example.domain.model.FeedType
import com.example.domain.model.ScreenClassification
import com.example.domain.model.ShortVideoPlatform
import com.example.tracking.detection.FeedClassificationResult
import com.example.tracking.detection.PlatformDetector

/**
 * Modular detector dedicated exclusively to Facebook Reels (com.facebook.katana / com.facebook.lite).
 * Facebook frequently obfuscates resource IDs, so this detector combines structural hints,
 * Reels viewer container signatures, and strict exclusions for News Feed, Groups, Profiles,
 * Comments, and standard Watch videos.
 */
class FacebookDetector : PlatformDetector {

    override val platform: ShortVideoPlatform = ShortVideoPlatform.FACEBOOK
    override val detectorName: String = "FacebookDetector"

    private val reelsIdTokens = listOf(
        "reels_viewer",
        "fb_shorts",
        "short_form_video",
        "reels_pager",
        "reels_ufi",
        "fbshorts_viewer"
    )

    override fun classify(snapshot: AccessibilitySignalSnapshot): FeedClassificationResult {
        val idsLower = snapshot.viewResourceIds.map { it.lowercase() }
        val hintsLower = snapshot.structuralHints.map { it.lowercase() }
        val tabsLower = snapshot.selectedTabLabels.map { it.lowercase() }
        val classLower = snapshot.className.lowercase()

        // 1. Strict Exclusions
        if (idsLower.any { it.contains("comment") || it.contains("feedback_sheet") } ||
            hintsLower.any { it.contains("comments_sheet") } ||
            classLower.contains("bottomsheet")
        ) {
            return excluded(ScreenClassification.FACEBOOK_COMMENTS, "Facebook comments sheet excluded")
        }

        if (idsLower.any { it.contains("groups_feed") || it.contains("group_mall") } ||
            hintsLower.any { it.contains("groups_screen") }
        ) {
            return excluded(ScreenClassification.FACEBOOK_GROUPS, "Facebook Groups excluded")
        }

        if (idsLower.any { it.contains("profile_timeline") || it.contains("profile_header") } ||
            hintsLower.any { it.contains("profile_screen") }
        ) {
            return excluded(ScreenClassification.FACEBOOK_PROFILE, "Facebook Profile excluded")
        }

        if (hintsLower.any { it.contains("watch_long_video") } ||
            idsLower.any { it.contains("watch_feed_list") }
        ) {
            return excluded(ScreenClassification.FACEBOOK_LONG_FORM_WATCH, "Facebook Watch long-form video excluded")
        }

        val matchedReelsIds = idsLower.count { id -> reelsIdTokens.any { token -> id.contains(token) } }
        val hasReelsHint = hintsLower.any { it.contains("fb_reels_fullscreen") || it.contains("vertical_pager") }
        val hasReelsTab = tabsLower.any { it.contains("reels") }

        if (idsLower.any { it.contains("news_feed") || it.contains("feed_story") } &&
            matchedReelsIds == 0 && !hasReelsTab
        ) {
            return excluded(ScreenClassification.FACEBOOK_HOME_FEED, "Facebook News Feed excluded")
        }

        val fingerprint = "fb_reels|${snapshot.activeContainerSignature.ifBlank { "idx:${snapshot.scrollIndex}" }}|ids:$matchedReelsIds"

        return when {
            matchedReelsIds >= 2 || (matchedReelsIds >= 1 && (hasReelsHint || hasReelsTab)) -> {
                FeedClassificationResult(
                    platform = platform,
                    detectorName = detectorName,
                    screenClassification = ScreenClassification.FACEBOOK_REELS_VIEWER,
                    feedType = FeedType.REELS,
                    isShortVideoFeed = true,
                    isExcludedContext = false,
                    confidence = ConfidenceLevel.HIGH,
                    stateFingerprint = fingerprint,
                    reason = "Matched Facebook Reels structural container & hints"
                )
            }
            matchedReelsIds == 1 || (hasReelsTab && hasReelsHint) -> {
                FeedClassificationResult(
                    platform = platform,
                    detectorName = detectorName,
                    screenClassification = ScreenClassification.FACEBOOK_REELS_TAB,
                    feedType = FeedType.REELS,
                    isShortVideoFeed = true,
                    isExcludedContext = false,
                    confidence = ConfidenceLevel.MEDIUM,
                    stateFingerprint = fingerprint,
                    reason = "Probable Facebook Reels feed (obfuscation-resilient heuristic)"
                )
            }
            hasReelsTab -> {
                FeedClassificationResult(
                    platform = platform,
                    detectorName = detectorName,
                    screenClassification = ScreenClassification.FACEBOOK_REELS_TAB,
                    feedType = FeedType.REELS,
                    isShortVideoFeed = true,
                    isExcludedContext = false,
                    confidence = ConfidenceLevel.LOW,
                    stateFingerprint = fingerprint,
                    reason = "Only Reels tab active; low confidence"
                )
            }
            else -> {
                FeedClassificationResult(
                    platform = platform,
                    detectorName = detectorName,
                    screenClassification = ScreenClassification.UNCERTAIN,
                    feedType = FeedType.UNKNOWN,
                    isShortVideoFeed = false,
                    isExcludedContext = false,
                    confidence = ConfidenceLevel.LOW,
                    stateFingerprint = "",
                    reason = "No Facebook Reels structural evidence; failing conservatively"
                )
            }
        }
    }

    private fun excluded(classification: ScreenClassification, reason: String) = FeedClassificationResult(
        platform = platform,
        detectorName = detectorName,
        screenClassification = classification,
        feedType = FeedType.NON_SHORT_FEED,
        isShortVideoFeed = false,
        isExcludedContext = true,
        confidence = ConfidenceLevel.HIGH,
        stateFingerprint = "",
        reason = reason
    )
}
