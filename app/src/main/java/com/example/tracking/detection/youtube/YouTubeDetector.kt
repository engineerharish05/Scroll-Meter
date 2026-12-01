package com.example.tracking.detection.youtube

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
 * Modular detector dedicated exclusively to YouTube Shorts (com.google.android.youtube).
 *
 * Distinguishes confirmed Shorts reel player from regular long-form Watch player, Home feed,
 * Search results, Profile/Library, Share sheets, and Comments/Engagement panels.
 * Never confirms Shorts on tab selection alone.
 */
class YouTubeDetector : PlatformDetector {

    override val platform: ShortVideoPlatform = ShortVideoPlatform.YOUTUBE
    override val detectorName: String = "YouTubeDetector"

    private val strongShortsPlayerIds = listOf(
        "reel_watch_fragment_root",
        "reel_recycler",
        "reel_player_page_container",
        "reel_dyn_like",
        "reel_dyn_comment",
        "reel_progress_bar",
        "shorts_player",
        "reel_video_view",
        "reel_watch_player"
    )

    private val longFormWatchTokens = listOf(
        "watch_while_time_bar_view",
        "next_gen_watch_layout",
        "player_fragment_container",
        "watch_player",
        "time_bar_chapter_title",
        "watch_metadata"
    )

    private val modalAndShareTokens = listOf(
        "share_sheet", "share_panel", "bottom_sheet", "action_sheet", "menu_list",
        "dialog_container", "loading_spinner", "progress_spinner", "splash"
    )

    override fun classify(snapshot: AccessibilitySignalSnapshot): FeedClassificationResult {
        val idsLower = snapshot.viewResourceIds.map { it.lowercase() }
        val hintsLower = snapshot.structuralHints.map { it.lowercase() }
        val tabsLower = snapshot.selectedTabLabels.map { it.lowercase() }
        val classLower = snapshot.className.lowercase()

        // 1. Explicit exclusions (Comments, Share/Modals, Search, Profile/Library, Long-form Player, Home Feed)
        if (idsLower.any { it.contains("engagement_panel") || it.contains("comment_composer") || it.contains("comments_entry") } ||
            hintsLower.any { it.contains("comments_sheet") } ||
            classLower.contains("bottomsheet")
        ) {
            return excluded(ScreenClassification.YOUTUBE_COMMENTS, "YouTube comments or engagement panel active")
        }

        if (idsLower.any { id -> modalAndShareTokens.any { token -> id.contains(token) } } ||
            hintsLower.any { it.contains("share_sheet") || it.contains("modal_dialog") || it.contains("loading_screen") } ||
            classLower.contains("alertdialog") || classLower.contains("dialog")
        ) {
            return excluded(ScreenClassification.EXCLUDED_OVERLAY, "YouTube share sheet, dialog, or loading state excluded")
        }

        if (idsLower.any { it.contains("search_edit_text") || it.contains("search_results") || it.contains("search_bar") } ||
            hintsLower.any { it.contains("search_results") } ||
            (tabsLower.contains("search") && !tabsLower.contains("shorts"))
        ) {
            return excluded(ScreenClassification.YOUTUBE_SEARCH_RESULTS, "YouTube search results excluded")
        }

        if (idsLower.any { it.contains("channel_header") || it.contains("account_header") || it.contains("library_tab") } ||
            hintsLower.any { it.contains("profile_screen") } ||
            (tabsLower.contains("profile") && !tabsLower.contains("shorts"))
        ) {
            return excluded(ScreenClassification.YOUTUBE_HOME_FEED, "YouTube channel/profile excluded")
        }

        val strongShortsIds = idsLower.count { id -> strongShortsPlayerIds.any { token -> id.contains(token) } }
        val hasLongFormMatch = idsLower.any { id -> longFormWatchTokens.any { token -> id.contains(token) } } ||
            hintsLower.any { it.contains("long_form_player") }

        // If long-form player markers are present, fail safe to NOT_FEED (even if Shorts tab was previously selected)
        if (hasLongFormMatch && strongShortsIds < 2) {
            return excluded(ScreenClassification.YOUTUBE_LONG_FORM_PLAYER, "Standard long-form YouTube player excluded")
        }

        val hasShortsTabSelected = tabsLower.any { it.contains("shorts") }
        val hasHomeFeedIds = idsLower.any { it.contains("browse_feed") || it.contains("home_feed") || it.contains("feed_filter_bar") }

        if (hasHomeFeedIds && strongShortsIds == 0) {
            return excluded(ScreenClassification.YOUTUBE_HOME_FEED, "YouTube Home feed excluded")
        }
        if (tabsLower.contains("home") && !hasShortsTabSelected && strongShortsIds == 0) {
            return excluded(ScreenClassification.YOUTUBE_HOME_FEED, "YouTube Home tab active without Shorts player")
        }

        // 2. Positive Shorts classification (strictly requires strong Shorts player structural IDs)
        val hasVerticalShortsHint = hintsLower.any { it.contains("vertical_pager") || it.contains("shorts_fullscreen") }
        val hasPlayerSurfaceHint = hintsLower.any { it.contains("video_player_surface") }
        val supportingSignals = (if (hasShortsTabSelected) 1 else 0) +
            (if (hasVerticalShortsHint) 1 else 0) +
            (if (hasPlayerSurfaceHint) 1 else 0)

        val fingerprint = "yt_shorts|strong:$strongShortsIds|sup:$supportingSignals"

        return when {
            strongShortsIds >= 2 || (strongShortsIds == 1 && (hasVerticalShortsHint || hasPlayerSurfaceHint)) -> {
                FeedClassificationResult(
                    platform = platform,
                    detectorName = detectorName,
                    screenClassification = ScreenClassification.YOUTUBE_SHORTS_VIEWER,
                    feedType = FeedType.SHORTS,
                    classificationState = FeedClassificationState.CONFIRMED_FEED,
                    isExcludedContext = false,
                    confidence = ConfidenceLevel.HIGH,
                    strongSignalCount = strongShortsIds,
                    supportingSignalCount = supportingSignals,
                    reasonCode = DecisionReasonCode.FEED_CONFIRMED,
                    stateFingerprint = fingerprint,
                    reason = "Confirmed YouTube Shorts viewer ($strongShortsIds strong IDs, $supportingSignals supporting signals)"
                )
            }
            strongShortsIds == 1 || (hasShortsTabSelected && hasVerticalShortsHint) -> {
                FeedClassificationResult(
                    platform = platform,
                    detectorName = detectorName,
                    screenClassification = ScreenClassification.YOUTUBE_SHORTS_TAB,
                    feedType = FeedType.SHORTS,
                    classificationState = FeedClassificationState.PROBABLE_FEED,
                    isExcludedContext = false,
                    confidence = ConfidenceLevel.LOW,
                    strongSignalCount = strongShortsIds,
                    supportingSignalCount = supportingSignals,
                    reasonCode = DecisionReasonCode.UNCERTAIN_FEED,
                    stateFingerprint = fingerprint,
                    reason = "Probable YouTube Shorts context (insufficient strong player evidence; fail-safe)"
                )
            }
            hasShortsTabSelected -> {
                FeedClassificationResult(
                    platform = platform,
                    detectorName = detectorName,
                    screenClassification = ScreenClassification.YOUTUBE_SHORTS_TAB,
                    feedType = FeedType.UNKNOWN,
                    classificationState = FeedClassificationState.PROBABLE_FEED,
                    isExcludedContext = false,
                    confidence = ConfidenceLevel.LOW,
                    strongSignalCount = 0,
                    supportingSignalCount = 1,
                    reasonCode = DecisionReasonCode.UNCERTAIN_FEED,
                    stateFingerprint = "",
                    reason = "Shorts tab selected alone without Shorts player structure; not confirmed"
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
