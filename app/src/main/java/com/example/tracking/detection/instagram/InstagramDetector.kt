package com.example.tracking.detection.instagram

import com.example.domain.model.AccessibilitySignalSnapshot
import com.example.domain.model.ConfidenceLevel
import com.example.domain.model.FeedType
import com.example.domain.model.ScreenClassification
import com.example.domain.model.ShortVideoPlatform
import com.example.tracking.detection.FeedClassificationResult
import com.example.tracking.detection.PlatformDetector

/**
 * Modular detector dedicated exclusively to Instagram Reels (com.instagram.android).
 * Uses structural view IDs, selected tab state, and vertical clips pager signals while
 * explicitly excluding Comments, DMs, Profiles, Explore/Search, and normal Home Feed.
 */
class InstagramDetector : PlatformDetector {

    override val platform: ShortVideoPlatform = ShortVideoPlatform.INSTAGRAM
    override val detectorName: String = "InstagramDetector"

    private val exclusionIdTokens = listOf(
        "comment", "direct_thread", "direct_inbox", "message_list",
        "profile_header", "profile_tab", "search_edit_text", "explore_grid",
        "story_viewer", "reel_viewer_story", "caption_sheet", "bottom_sheet"
    )

    private val reelsViewerIdTokens = listOf(
        "clips_viewer_view_pager",
        "clips_video_container",
        "clips_media_component",
        "clips_ufi",
        "clips_author_info",
        "reels_viewer",
        "clips_overlay"
    )

    private val reelsTabTokens = listOf("clips_tab", "reels_tab", "reels")

    override fun classify(snapshot: AccessibilitySignalSnapshot): FeedClassificationResult {
        val idsLower = snapshot.viewResourceIds.map { it.lowercase() }
        val hintsLower = snapshot.structuralHints.map { it.lowercase() }
        val tabsLower = snapshot.selectedTabLabels.map { it.lowercase() }
        val classLower = snapshot.className.lowercase()

        // 1. Check hard exclusions FIRST (fail conservatively: comments, DMs, profile, search, normal feed)
        if (idsLower.any { id -> id.contains("comment") || id.contains("caption_sheet") } ||
            hintsLower.any { it.contains("comments_sheet") || it.contains("comment_input") } ||
            classLower.contains("bottomsheet")
        ) {
            return excluded(ScreenClassification.INSTAGRAM_COMMENTS, "Comments or caption overlay active")
        }

        if (idsLower.any { id -> id.contains("direct_thread") || id.contains("direct_inbox") || id.contains("message") } ||
            hintsLower.any { it.contains("direct_messages") }
        ) {
            return excluded(ScreenClassification.INSTAGRAM_DIRECT_MESSAGES, "Direct Messages excluded")
        }

        if (idsLower.any { id -> id.contains("profile_header") || id.contains("profile_tab") } ||
            hintsLower.any { it.contains("profile_screen") }
        ) {
            return excluded(ScreenClassification.INSTAGRAM_PROFILE, "Profile screen excluded")
        }

        if (idsLower.any { id -> id.contains("search_edit_text") || id.contains("explore_grid") } ||
            hintsLower.any { it.contains("explore_search") }
        ) {
            return excluded(ScreenClassification.INSTAGRAM_EXPLORE_OR_SEARCH, "Explore/Search excluded")
        }

        if (idsLower.any { id -> id.contains("main_feed_recycler") || id.contains("feed_media_group") } &&
            !tabsLower.any { it in reelsTabTokens }
        ) {
            return excluded(ScreenClassification.INSTAGRAM_HOME_FEED, "Standard Instagram feed excluded")
        }

        // 2. Positive structural matching for Instagram Reels
        val matchedViewerIds = idsLower.count { id -> reelsViewerIdTokens.any { token -> id.contains(token) } }
        val hasReelsTabSelected = tabsLower.any { label -> reelsTabTokens.any { token -> label.contains(token) } }
        val hasVerticalPagerHint = hintsLower.any { it.contains("vertical_pager") || it.contains("clips_fullscreen") }
        val hasAnyExclusionToken = idsLower.any { id -> exclusionIdTokens.any { id.contains(it) } }

        if (hasAnyExclusionToken) {
            return excluded(ScreenClassification.EXCLUDED_OVERLAY, "Non-Reels modal or sheet detected")
        }

        val fingerprint = buildFingerprint(snapshot, matchedViewerIds, hasReelsTabSelected)

        return when {
            matchedViewerIds >= 2 || (matchedViewerIds >= 1 && (hasReelsTabSelected || hasVerticalPagerHint)) -> {
                FeedClassificationResult(
                    platform = platform,
                    detectorName = detectorName,
                    screenClassification = ScreenClassification.INSTAGRAM_REELS_VIEWER,
                    feedType = FeedType.REELS,
                    isShortVideoFeed = true,
                    isExcludedContext = false,
                    confidence = ConfidenceLevel.HIGH,
                    stateFingerprint = fingerprint,
                    reason = "Matched $matchedViewerIds Reels structural IDs + viewer context"
                )
            }
            matchedViewerIds == 1 || (hasReelsTabSelected && hasVerticalPagerHint) -> {
                FeedClassificationResult(
                    platform = platform,
                    detectorName = detectorName,
                    screenClassification = ScreenClassification.INSTAGRAM_REELS_TAB,
                    feedType = FeedType.REELS,
                    isShortVideoFeed = true,
                    isExcludedContext = false,
                    confidence = ConfidenceLevel.MEDIUM,
                    stateFingerprint = fingerprint,
                    reason = "Probable Reels feed via tab/viewer hint"
                )
            }
            hasReelsTabSelected -> {
                FeedClassificationResult(
                    platform = platform,
                    detectorName = detectorName,
                    screenClassification = ScreenClassification.INSTAGRAM_REELS_TAB,
                    feedType = FeedType.REELS,
                    isShortVideoFeed = true,
                    isExcludedContext = false,
                    confidence = ConfidenceLevel.LOW,
                    stateFingerprint = fingerprint,
                    reason = "Only Reels tab selection observed; low confidence"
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
                    reason = "No Instagram Reels structural evidence; failing conservatively"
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

    private fun buildFingerprint(
        snapshot: AccessibilitySignalSnapshot,
        matchedIds: Int,
        tabSelected: Boolean
    ): String {
        val container = snapshot.activeContainerSignature.ifBlank { "idx:${snapshot.scrollIndex}" }
        return "ig_reels|$container|ids:$matchedIds|tab:$tabSelected"
    }
}
