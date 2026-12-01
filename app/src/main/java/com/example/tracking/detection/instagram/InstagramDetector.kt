package com.example.tracking.detection.instagram

import com.example.domain.model.AccessibilitySignalSnapshot
import com.example.domain.model.ConfidenceLevel
import com.example.domain.model.DecisionReasonCode
import com.example.domain.model.FeedClassificationState
import com.example.domain.model.FeedType
import com.example.domain.model.ScreenClassification
import com.example.domain.model.ShortVideoPlatform
import com.example.tracking.detection.FeedClassificationResult
import com.example.tracking.detection.PlatformDetector

/**
 * Modular detector dedicated exclusively to Instagram Reels (com.instagram.android).
 *
 * Classification rules (privacy-safe structural signals only):
 * - Hard exclusions (Comments, Share sheets, DMs, Profiles, Explore/Search, Stories, Home feed,
 *   dialogs/loading) are evaluated first and always return NOT_FEED.
 * - CONFIRMED_FEED requires strong Reels player/viewer structural IDs (at least 2 strong IDs, OR
 *   1 strong player/viewer ID paired with a vertical pager/fullscreen hint or Reels tab).
 * - A selected "Reels" tab alone, or weak/incomplete signals, returns PROBABLE_FEED or UNKNOWN
 *   and NEVER permits counting or feed-only blocking.
 */
class InstagramDetector : PlatformDetector {

    override val platform: ShortVideoPlatform = ShortVideoPlatform.INSTAGRAM
    override val detectorName: String = "InstagramDetector"

    private val shareAndModalExclusionTokens = listOf(
        "share_sheet", "sharesheet", "direct_share", "send_sheet", "reshare",
        "action_sheet", "bottom_sheet", "modal_sheet", "dialog_container",
        "story_viewer", "reel_viewer_story", "stories_tray", "splash", "loading_spinner"
    )

    private val strongReelsPlayerIds = listOf(
        "clips_viewer_view_pager",
        "clips_video_container",
        "clips_media_component",
        "clips_ufi",
        "clips_author_info",
        "reels_viewer",
        "clips_overlay",
        "clips_item_overlay"
    )

    private val reelsTabTokens = listOf("clips_tab", "reels_tab", "reels")

    override fun classify(snapshot: AccessibilitySignalSnapshot): FeedClassificationResult {
        val idsLower = snapshot.viewResourceIds.map { it.lowercase() }
        val hintsLower = snapshot.structuralHints.map { it.lowercase() }
        val tabsLower = snapshot.selectedTabLabels.map { it.lowercase() }
        val classLower = snapshot.className.lowercase()

        // 1. Hard exclusions FIRST (fail conservatively on all non-Reels screens & overlays)
        if (idsLower.any { id -> id.contains("comment") || id.contains("caption_sheet") } ||
            hintsLower.any { it.contains("comments_sheet") || it.contains("comment_input") } ||
            classLower.contains("bottomsheet")
        ) {
            return excluded(ScreenClassification.INSTAGRAM_COMMENTS, "Comments or caption overlay active")
        }

        if (idsLower.any { id -> shareAndModalExclusionTokens.any { token -> id.contains(token) } } ||
            hintsLower.any { it.contains("share_sheet") || it.contains("modal_dialog") || it.contains("loading_screen") } ||
            classLower.contains("alertdialog") || classLower.contains("dialog")
        ) {
            return excluded(ScreenClassification.EXCLUDED_OVERLAY, "Share sheet, story, dialog, or loading state excluded")
        }

        if (idsLower.any { id -> id.contains("direct_thread") || id.contains("direct_inbox") || id.contains("message_list") } ||
            hintsLower.any { it.contains("direct_messages") }
        ) {
            return excluded(ScreenClassification.INSTAGRAM_DIRECT_MESSAGES, "Direct Messages excluded")
        }

        if (idsLower.any { id -> id.contains("profile_header") || id.contains("profile_tab") || id.contains("user_detail") } ||
            hintsLower.any { it.contains("profile_screen") } ||
            (tabsLower.contains("profile") && !tabsLower.contains("reels"))
        ) {
            return excluded(ScreenClassification.INSTAGRAM_PROFILE, "Profile screen excluded")
        }

        if (idsLower.any { id -> id.contains("search_edit_text") || id.contains("explore_grid") || id.contains("search_bar") } ||
            hintsLower.any { it.contains("explore_search") } ||
            (tabsLower.contains("search") && !tabsLower.contains("reels"))
        ) {
            return excluded(ScreenClassification.INSTAGRAM_EXPLORE_OR_SEARCH, "Explore/Search excluded")
        }

        val strongIdMatches = idsLower.count { id -> strongReelsPlayerIds.any { token -> id.contains(token) } }
        val hasReelsTabSelected = tabsLower.any { label -> reelsTabTokens.any { token -> label == token || label.contains(token) } }
        val hasHomeFeedIds = idsLower.any { id -> id.contains("main_feed_recycler") || id.contains("feed_media_group") || id.contains("feed_timeline") }

        if (hasHomeFeedIds && strongIdMatches == 0) {
            return excluded(ScreenClassification.INSTAGRAM_HOME_FEED, "Standard Instagram Home feed excluded")
        }
        if (tabsLower.contains("home") && !hasReelsTabSelected && strongIdMatches == 0) {
            return excluded(ScreenClassification.INSTAGRAM_HOME_FEED, "Home tab active without Reels viewer")
        }

        // 2. Positive structural evaluation for Instagram Reels
        val hasVerticalPagerHint = hintsLower.any { it.contains("vertical_pager") || it.contains("clips_fullscreen") }
        val hasPlayerSurfaceHint = hintsLower.any { it.contains("video_player_surface") }
        val supportingSignals = (if (hasReelsTabSelected) 1 else 0) +
            (if (hasVerticalPagerHint) 1 else 0) +
            (if (hasPlayerSurfaceHint) 1 else 0)

        val fingerprint = "ig_reels|strong:$strongIdMatches|sup:$supportingSignals"

        return when {
            // Confirmed Reels Viewer: requires strong player/viewer resource IDs
            strongIdMatches >= 2 || (strongIdMatches == 1 && (hasVerticalPagerHint || hasPlayerSurfaceHint)) -> {
                FeedClassificationResult(
                    platform = platform,
                    detectorName = detectorName,
                    screenClassification = ScreenClassification.INSTAGRAM_REELS_VIEWER,
                    feedType = FeedType.REELS,
                    classificationState = FeedClassificationState.CONFIRMED_FEED,
                    isExcludedContext = false,
                    confidence = ConfidenceLevel.HIGH,
                    strongSignalCount = strongIdMatches,
                    supportingSignalCount = supportingSignals,
                    reasonCode = DecisionReasonCode.FEED_CONFIRMED,
                    stateFingerprint = fingerprint,
                    reason = "Confirmed Instagram Reels viewer ($strongIdMatches strong IDs, $supportingSignals supporting signals)"
                )
            }
            // Probable feed: single weak/partial match or tab+pager without strong Reels player IDs -> DO NOT COUNT/BLOCK
            strongIdMatches == 1 || (hasReelsTabSelected && hasVerticalPagerHint) -> {
                FeedClassificationResult(
                    platform = platform,
                    detectorName = detectorName,
                    screenClassification = ScreenClassification.INSTAGRAM_REELS_TAB,
                    feedType = FeedType.REELS,
                    classificationState = FeedClassificationState.PROBABLE_FEED,
                    isExcludedContext = false,
                    confidence = ConfidenceLevel.LOW,
                    strongSignalCount = strongIdMatches,
                    supportingSignalCount = supportingSignals,
                    reasonCode = DecisionReasonCode.UNCERTAIN_FEED,
                    stateFingerprint = fingerprint,
                    reason = "Probable Instagram Reels context (insufficient strong player evidence; fail-safe)"
                )
            }
            // Selected tab alone is NEVER sufficient to confirm feed
            hasReelsTabSelected -> {
                FeedClassificationResult(
                    platform = platform,
                    detectorName = detectorName,
                    screenClassification = ScreenClassification.INSTAGRAM_REELS_TAB,
                    feedType = FeedType.UNKNOWN,
                    classificationState = FeedClassificationState.PROBABLE_FEED,
                    isExcludedContext = false,
                    confidence = ConfidenceLevel.LOW,
                    strongSignalCount = 0,
                    supportingSignalCount = 1,
                    reasonCode = DecisionReasonCode.UNCERTAIN_FEED,
                    stateFingerprint = "",
                    reason = "Reels tab selected alone without Reels player structure; not confirmed"
                )
            }
            else -> {
                FeedClassificationResult(
                    platform = platform,
                    detectorName = detectorName,
                    screenClassification = ScreenClassification.UNCERTAIN,
                    feedType = FeedType.UNKNOWN,
                    classificationState = FeedClassificationState.UNKNOWN,
                    isExcludedContext = false,
                    confidence = ConfidenceLevel.LOW,
                    strongSignalCount = 0,
                    supportingSignalCount = supportingSignals,
                    reasonCode = DecisionReasonCode.UNCERTAIN_FEED,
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
        classificationState = FeedClassificationState.NOT_FEED,
        isExcludedContext = true,
        confidence = ConfidenceLevel.HIGH,
        strongSignalCount = 0,
        supportingSignalCount = 0,
        reasonCode = DecisionReasonCode.EXCLUDED_CONTEXT,
        stateFingerprint = "",
        reason = reason
    )
}
