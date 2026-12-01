package com.example.tracking.detection.facebook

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
 * Modular detector dedicated exclusively to Facebook Reels (com.facebook.katana / com.facebook.lite).
 *
 * Facebook frequently obfuscates resource IDs; when structural Reels player evidence is absent or
 * ambiguous, this detector fails safely to PROBABLE_FEED or UNKNOWN rather than falsely counting
 * or activating feed-only blocking on News Feed, Groups, Profiles, Search, Share sheets, or Watch.
 */
class FacebookDetector : PlatformDetector {

    override val platform: ShortVideoPlatform = ShortVideoPlatform.FACEBOOK
    override val detectorName: String = "FacebookDetector"

    private val strongReelsPlayerIds = listOf(
        "reels_viewer",
        "fb_shorts",
        "short_form_video",
        "reels_pager",
        "reels_ufi",
        "fbshorts_viewer",
        "reels_player"
    )

    private val modalAndShareTokens = listOf(
        "share_sheet", "bottom_sheet", "action_sheet", "composer",
        "story_viewer", "dialog_container", "loading_spinner", "splash"
    )

    override fun classify(snapshot: AccessibilitySignalSnapshot): FeedClassificationResult {
        val idsLower = snapshot.viewResourceIds.map { it.lowercase() }
        val hintsLower = snapshot.structuralHints.map { it.lowercase() }
        val tabsLower = snapshot.selectedTabLabels.map { it.lowercase() }
        val classLower = snapshot.className.lowercase()

        // 1. Strict Exclusions FIRST
        if (idsLower.any { it.contains("comment") || it.contains("feedback_sheet") } ||
            hintsLower.any { it.contains("comments_sheet") } ||
            classLower.contains("bottomsheet")
        ) {
            return excluded(ScreenClassification.FACEBOOK_COMMENTS, "Facebook comments sheet excluded")
        }

        if (idsLower.any { id -> modalAndShareTokens.any { token -> id.contains(token) } } ||
            hintsLower.any { it.contains("share_sheet") || it.contains("modal_dialog") || it.contains("loading_screen") } ||
            classLower.contains("alertdialog") || classLower.contains("dialog")
        ) {
            return excluded(ScreenClassification.EXCLUDED_OVERLAY, "Facebook share sheet, story, dialog, or loading state excluded")
        }

        if (idsLower.any { it.contains("groups_feed") || it.contains("group_mall") } ||
            hintsLower.any { it.contains("groups_screen") } ||
            (tabsLower.contains("groups") && !tabsLower.contains("reels"))
        ) {
            return excluded(ScreenClassification.FACEBOOK_GROUPS, "Facebook Groups excluded")
        }

        if (idsLower.any { it.contains("profile_timeline") || it.contains("profile_header") } ||
            hintsLower.any { it.contains("profile_screen") } ||
            (tabsLower.contains("profile") && !tabsLower.contains("reels"))
        ) {
            return excluded(ScreenClassification.FACEBOOK_PROFILE, "Facebook Profile excluded")
        }

        if (idsLower.any { it.contains("search_bar") || it.contains("search_edit_text") || it.contains("search_results") } ||
            hintsLower.any { it.contains("search_results") } ||
            (tabsLower.contains("search") && !tabsLower.contains("reels"))
        ) {
            return excluded(ScreenClassification.FACEBOOK_HOME_FEED, "Facebook Search excluded")
        }

        if (hintsLower.any { it.contains("watch_long_video") || it.contains("long_form_player") } ||
            idsLower.any { it.contains("watch_feed_list") || it.contains("watch_player") }
        ) {
            return excluded(ScreenClassification.FACEBOOK_LONG_FORM_WATCH, "Facebook Watch long-form video excluded")
        }

        val strongReelsIds = idsLower.count { id -> strongReelsPlayerIds.any { token -> id.contains(token) } }
        val hasReelsHint = hintsLower.any { it.contains("fb_reels_fullscreen") || it.contains("vertical_pager") }
        val hasPlayerSurfaceHint = hintsLower.any { it.contains("video_player_surface") }
        val hasReelsTab = tabsLower.any { it.contains("reels") }

        if (idsLower.any { it.contains("news_feed") || it.contains("feed_story") } &&
            strongReelsIds == 0
        ) {
            return excluded(ScreenClassification.FACEBOOK_HOME_FEED, "Facebook News Feed excluded")
        }
        if (tabsLower.contains("home") && !hasReelsTab && strongReelsIds == 0) {
            return excluded(ScreenClassification.FACEBOOK_HOME_FEED, "Facebook Home tab active without Reels viewer")
        }

        val supportingSignals = (if (hasReelsTab) 1 else 0) +
            (if (hasReelsHint) 1 else 0) +
            (if (hasPlayerSurfaceHint) 1 else 0)
        val fingerprint = "fb_reels|strong:$strongReelsIds|sup:$supportingSignals"

        return when {
            strongReelsIds >= 2 || (strongReelsIds == 1 && (hasReelsHint || hasPlayerSurfaceHint)) -> {
                FeedClassificationResult(
                    platform = platform,
                    detectorName = detectorName,
                    screenClassification = ScreenClassification.FACEBOOK_REELS_VIEWER,
                    feedType = FeedType.REELS,
                    classificationState = FeedClassificationState.CONFIRMED_FEED,
                    isExcludedContext = false,
                    confidence = ConfidenceLevel.HIGH,
                    strongSignalCount = strongReelsIds,
                    supportingSignalCount = supportingSignals,
                    reasonCode = DecisionReasonCode.FEED_CONFIRMED,
                    stateFingerprint = fingerprint,
                    reason = "Confirmed Facebook Reels viewer ($strongReelsIds strong IDs, $supportingSignals supporting signals)"
                )
            }
            strongReelsIds == 1 || (hasReelsTab && hasReelsHint) -> {
                FeedClassificationResult(
                    platform = platform,
                    detectorName = detectorName,
                    screenClassification = ScreenClassification.FACEBOOK_REELS_TAB,
                    feedType = FeedType.REELS,
                    classificationState = FeedClassificationState.PROBABLE_FEED,
                    isExcludedContext = false,
                    confidence = ConfidenceLevel.LOW,
                    strongSignalCount = strongReelsIds,
                    supportingSignalCount = supportingSignals,
                    reasonCode = DecisionReasonCode.UNCERTAIN_FEED,
                    stateFingerprint = fingerprint,
                    reason = "Probable Facebook Reels context (insufficient strong viewer evidence; fail-safe)"
                )
            }
            hasReelsTab -> {
                FeedClassificationResult(
                    platform = platform,
                    detectorName = detectorName,
                    screenClassification = ScreenClassification.FACEBOOK_REELS_TAB,
                    feedType = FeedType.UNKNOWN,
                    classificationState = FeedClassificationState.PROBABLE_FEED,
                    isExcludedContext = false,
                    confidence = ConfidenceLevel.LOW,
                    strongSignalCount = 0,
                    supportingSignalCount = 1,
                    reasonCode = DecisionReasonCode.UNCERTAIN_FEED,
                    stateFingerprint = "",
                    reason = "Facebook Reels tab active alone without player structure; not confirmed"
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
