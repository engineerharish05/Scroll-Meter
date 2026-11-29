package com.example.tracking.detection.youtube

import com.example.domain.model.AccessibilitySignalSnapshot
import com.example.domain.model.ConfidenceLevel
import com.example.domain.model.FeedType
import com.example.domain.model.ScreenClassification
import com.example.domain.model.ShortVideoPlatform
import com.example.tracking.detection.FeedClassificationResult
import com.example.tracking.detection.PlatformDetector

/**
 * Modular detector dedicated exclusively to YouTube Shorts (com.google.android.youtube).
 * Distinguishes Shorts reel player from regular long-form Watch player, Home feed,
 * Search results, and Comments sheet.
 */
class YouTubeDetector : PlatformDetector {

    override val platform: ShortVideoPlatform = ShortVideoPlatform.YOUTUBE
    override val detectorName: String = "YouTubeDetector"

    private val shortsViewerIdTokens = listOf(
        "reel_watch_fragment_root",
        "reel_recycler",
        "reel_player_page_container",
        "reel_dyn_like",
        "reel_dyn_comment",
        "reel_progress_bar",
        "shorts_player",
        "reel_video_view"
    )

    private val longFormWatchTokens = listOf(
        "watch_while_time_bar_view",
        "next_gen_watch_layout",
        "player_fragment_container",
        "watch_player",
        "time_bar_chapter_title"
    )

    override fun classify(snapshot: AccessibilitySignalSnapshot): FeedClassificationResult {
        val idsLower = snapshot.viewResourceIds.map { it.lowercase() }
        val hintsLower = snapshot.structuralHints.map { it.lowercase() }
        val tabsLower = snapshot.selectedTabLabels.map { it.lowercase() }
        val classLower = snapshot.className.lowercase()

        // 1. Explicit exclusions (Comments, Search, Long-form Video Player, Home Feed)
        if (idsLower.any { it.contains("engagement_panel") || it.contains("comment_composer") || it.contains("comments_entry") } ||
            hintsLower.any { it.contains("comments_sheet") } ||
            classLower.contains("bottomsheet")
        ) {
            return excluded(ScreenClassification.YOUTUBE_COMMENTS, "YouTube comments or engagement panel active")
        }

        if (idsLower.any { it.contains("search_edit_text") || it.contains("search_results") } ||
            hintsLower.any { it.contains("search_results") }
        ) {
            return excluded(ScreenClassification.YOUTUBE_SEARCH_RESULTS, "YouTube search results excluded")
        }

        val hasShortsIdMatch = idsLower.count { id -> shortsViewerIdTokens.any { token -> id.contains(token) } }
        val hasLongFormMatch = idsLower.any { id -> longFormWatchTokens.any { token -> id.contains(token) } } ||
            hintsLower.any { it.contains("long_form_player") }

        if (hasLongFormMatch && hasShortsIdMatch == 0) {
            return excluded(ScreenClassification.YOUTUBE_LONG_FORM_PLAYER, "Standard long-form YouTube player excluded")
        }

        val hasShortsTabSelected = tabsLower.any { it.contains("shorts") }
        val hasHomeFeedIds = idsLower.any { it.contains("results") || it.contains("browse_feed") || it.contains("home_feed") }

        if (hasHomeFeedIds && !hasShortsTabSelected && hasShortsIdMatch == 0) {
            return excluded(ScreenClassification.YOUTUBE_HOME_FEED, "YouTube Home feed excluded")
        }

        // 2. Positive Shorts classification
        val hasVerticalShortsHint = hintsLower.any { it.contains("vertical_pager") || it.contains("shorts_fullscreen") }
        val fingerprint = "yt_shorts|${snapshot.activeContainerSignature.ifBlank { "idx:${snapshot.scrollIndex}" }}|ids:$hasShortsIdMatch"

        return when {
            hasShortsIdMatch >= 2 || (hasShortsIdMatch >= 1 && (hasShortsTabSelected || hasVerticalShortsHint)) -> {
                FeedClassificationResult(
                    platform = platform,
                    detectorName = detectorName,
                    screenClassification = ScreenClassification.YOUTUBE_SHORTS_VIEWER,
                    feedType = FeedType.SHORTS,
                    isShortVideoFeed = true,
                    isExcludedContext = false,
                    confidence = ConfidenceLevel.HIGH,
                    stateFingerprint = fingerprint,
                    reason = "Matched $hasShortsIdMatch YouTube Shorts reel player IDs"
                )
            }
            hasShortsIdMatch == 1 || (hasShortsTabSelected && hasVerticalShortsHint) -> {
                FeedClassificationResult(
                    platform = platform,
                    detectorName = detectorName,
                    screenClassification = ScreenClassification.YOUTUBE_SHORTS_TAB,
                    feedType = FeedType.SHORTS,
                    isShortVideoFeed = true,
                    isExcludedContext = false,
                    confidence = ConfidenceLevel.MEDIUM,
                    stateFingerprint = fingerprint,
                    reason = "Probable YouTube Shorts feed via tab/layout structure"
                )
            }
            hasShortsTabSelected -> {
                FeedClassificationResult(
                    platform = platform,
                    detectorName = detectorName,
                    screenClassification = ScreenClassification.YOUTUBE_SHORTS_TAB,
                    feedType = FeedType.SHORTS,
                    isShortVideoFeed = true,
                    isExcludedContext = false,
                    confidence = ConfidenceLevel.LOW,
                    stateFingerprint = fingerprint,
                    reason = "Only Shorts pivot tab selected; awaiting player structure"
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
                    reason = "No YouTube Shorts evidence; failing conservatively"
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
