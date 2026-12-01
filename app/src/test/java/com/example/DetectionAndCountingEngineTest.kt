package com.example

import android.view.accessibility.AccessibilityEvent
import com.example.domain.model.AccessibilitySignalSnapshot
import com.example.domain.model.ConfidenceLevel
import com.example.domain.model.DecisionReasonCode
import com.example.domain.model.FeedClassificationState
import com.example.domain.model.FeedType
import com.example.domain.model.ScreenClassification
import com.example.domain.model.ShortVideoPlatform
import com.example.domain.model.TransitionMachineState
import com.example.tracking.deduplication.EventDeduplicator
import com.example.tracking.detection.ConfidenceScorer
import com.example.tracking.detection.facebook.FacebookDetector
import com.example.tracking.detection.instagram.InstagramDetector
import com.example.tracking.detection.youtube.YouTubeDetector
import com.example.tracking.transition.TransitionDetector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DetectionAndCountingEngineTest {

    private val instagramDetector = InstagramDetector()
    private val youTubeDetector = YouTubeDetector()
    private val facebookDetector = FacebookDetector()
    private val confidenceScorer = ConfidenceScorer()

    @Test
    fun `instagram detector classifies reels viewer with high confidence and excludes comments and dms`() {
        val reelsSignal = AccessibilitySignalSnapshot(
            packageName = "com.instagram.android",
            eventType = AccessibilityEvent.TYPE_VIEW_SCROLLED,
            eventTypeName = "TYPE_VIEW_SCROLLED",
            viewResourceIds = setOf("clips_viewer_view_pager", "clips_video_container"),
            selectedTabLabels = setOf("reels"),
            structuralHints = setOf("vertical_pager"),
            videoStructuralToken = "clip_1"
        )
        val reelsResult = instagramDetector.classify(reelsSignal)
        assertTrue(reelsResult.isConfirmedShortVideoFeed)
        assertEquals(FeedClassificationState.CONFIRMED_FEED, reelsResult.classificationState)
        assertEquals(ScreenClassification.INSTAGRAM_REELS_VIEWER, reelsResult.screenClassification)
        assertEquals(ConfidenceLevel.HIGH, reelsResult.confidence)

        val commentsSignal = reelsSignal.copy(
            viewResourceIds = setOf("clips_viewer_view_pager", "comment_composer_edit_text"),
            structuralHints = setOf("comments_sheet")
        )
        val commentsResult = instagramDetector.classify(commentsSignal)
        assertFalse(commentsResult.isConfirmedShortVideoFeed)
        assertEquals(FeedClassificationState.NOT_FEED, commentsResult.classificationState)
        assertTrue(commentsResult.isExcludedContext)
        assertEquals(ScreenClassification.INSTAGRAM_COMMENTS, commentsResult.screenClassification)

        val dmSignal = AccessibilitySignalSnapshot(
            packageName = "com.instagram.android",
            eventType = AccessibilityEvent.TYPE_VIEW_SCROLLED,
            eventTypeName = "TYPE_VIEW_SCROLLED",
            viewResourceIds = setOf("direct_thread_recycler"),
            structuralHints = setOf("direct_messages")
        )
        val dmResult = instagramDetector.classify(dmSignal)
        assertFalse(dmResult.isConfirmedShortVideoFeed)
        assertEquals(ScreenClassification.INSTAGRAM_DIRECT_MESSAGES, dmResult.screenClassification)
    }

    @Test
    fun `youtube detector classifies shorts and excludes long form watch player`() {
        val shortsSignal = AccessibilitySignalSnapshot(
            packageName = "com.google.android.youtube",
            eventType = AccessibilityEvent.TYPE_VIEW_SCROLLED,
            eventTypeName = "TYPE_VIEW_SCROLLED",
            viewResourceIds = setOf("reel_watch_fragment_root", "reel_recycler"),
            selectedTabLabels = setOf("shorts"),
            videoStructuralToken = "yt_1"
        )
        val shortsResult = youTubeDetector.classify(shortsSignal)
        assertTrue(shortsResult.isConfirmedShortVideoFeed)
        assertEquals(FeedClassificationState.CONFIRMED_FEED, shortsResult.classificationState)
        assertEquals(ScreenClassification.YOUTUBE_SHORTS_VIEWER, shortsResult.screenClassification)
        assertEquals(ConfidenceLevel.HIGH, shortsResult.confidence)

        val longFormSignal = AccessibilitySignalSnapshot(
            packageName = "com.google.android.youtube",
            eventType = AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED,
            eventTypeName = "TYPE_WINDOW_CONTENT_CHANGED",
            viewResourceIds = setOf("watch_while_time_bar_view", "next_gen_watch_layout")
        )
        val longFormResult = youTubeDetector.classify(longFormSignal)
        assertFalse(longFormResult.isConfirmedShortVideoFeed)
        assertEquals(ScreenClassification.YOUTUBE_LONG_FORM_PLAYER, longFormResult.screenClassification)
    }

    @Test
    fun `facebook detector classifies reels and excludes news feed and groups`() {
        val fbReels = AccessibilitySignalSnapshot(
            packageName = "com.facebook.katana",
            eventType = AccessibilityEvent.TYPE_VIEW_SCROLLED,
            eventTypeName = "TYPE_VIEW_SCROLLED",
            viewResourceIds = setOf("reels_viewer", "fb_shorts"),
            structuralHints = setOf("vertical_pager"),
            videoStructuralToken = "fb_1"
        )
        val reelsRes = facebookDetector.classify(fbReels)
        assertTrue(reelsRes.isConfirmedShortVideoFeed)
        assertEquals(FeedClassificationState.CONFIRMED_FEED, reelsRes.classificationState)
        assertEquals(ConfidenceLevel.HIGH, reelsRes.confidence)

        val fbGroups = AccessibilitySignalSnapshot(
            packageName = "com.facebook.katana",
            eventType = AccessibilityEvent.TYPE_VIEW_SCROLLED,
            eventTypeName = "TYPE_VIEW_SCROLLED",
            viewResourceIds = setOf("groups_feed"),
            structuralHints = setOf("groups_screen")
        )
        val groupsRes = facebookDetector.classify(fbGroups)
        assertFalse(groupsRes.isConfirmedShortVideoFeed)
        assertEquals(ScreenClassification.FACEBOOK_GROUPS, groupsRes.screenClassification)
    }

    @Test
    fun `transition detector stabilizes feed entry without counting, ignores refreshes, and counts distinct next video`() {
        val detector = TransitionDetector(stabilizationWindowMillis = 400L)
        val baseSignal = AccessibilitySignalSnapshot(
            packageName = "com.instagram.android",
            eventType = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED,
            eventTypeName = "TYPE_WINDOW_STATE_CHANGED",
            viewResourceIds = setOf("clips_viewer_view_pager", "clips_video_container"),
            selectedTabLabels = setOf("reels"),
            videoStructuralToken = "clip_A",
            scrollIndex = 0,
            itemCount = 20,
            timestampMillis = 1_000L,
            monotonicTimeMillis = 1_000L
        )
        val cls = instagramDetector.classify(baseSignal)

        // Entry into feed stabilizes baseline and must NOT count blindly
        val first = detector.evaluate(baseSignal, cls)
        assertFalse(first.isNewVideoTransition)
        assertEquals(TransitionMachineState.STABILIZING, first.machineState)
        assertEquals(DecisionReasonCode.FEED_ENTRY_STABILIZING, first.reasonCode)

        // Redundant content refresh on SAME clip_A after stabilization must NOT count
        val refresh = detector.evaluate(
            baseSignal.copy(
                eventType = AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED,
                eventTypeName = "TYPE_WINDOW_CONTENT_CHANGED",
                timestampMillis = 2_000L,
                monotonicTimeMillis = 2_000L
            ),
            cls
        )
        assertFalse(refresh.isNewVideoTransition)
        assertEquals(DecisionReasonCode.SAME_VIDEO_REFRESH, refresh.reasonCode)

        // Real transition to clip_B counts +1
        val next = detector.evaluate(
            baseSignal.copy(
                eventType = AccessibilityEvent.TYPE_VIEW_SCROLLED,
                eventTypeName = "TYPE_VIEW_SCROLLED",
                videoStructuralToken = "clip_B",
                scrollIndex = 1,
                scrollDeltaY = 500,
                timestampMillis = 4_000L,
                monotonicTimeMillis = 4_000L
            ),
            cls
        )
        assertTrue(next.isNewVideoTransition)
        assertEquals(DecisionReasonCode.NEW_VIDEO_CONFIRMED, next.reasonCode)
        assertEquals(ConfidenceLevel.HIGH, confidenceScorer.evaluate(cls, next))
    }

    @Test
    fun `deduplicator collapses duplicate logical transitions while allowing rapid distinct swipes`() {
        val deduplicator = EventDeduplicator(sameTransitionWindowMillis = 10_000L)

        // Video 1 accepted
        val d1 = deduplicator.evaluate(ShortVideoPlatform.YOUTUBE, FeedType.SHORTS, "YOUTUBE:SHORTS:tok:short_1", 10_000L)
        assertFalse(d1.isDuplicate)

        // Rapid distinct transition 200ms later MUST be accepted (no global 750ms cooldown loss!)
        val rapidDistinct = deduplicator.evaluate(ShortVideoPlatform.YOUTUBE, FeedType.SHORTS, "YOUTUBE:SHORTS:tok:short_2", 10_200L)
        assertFalse(rapidDistinct.isDuplicate)

        // Duplicate event for the exact same short_2 within window is rejected
        val dupSame = deduplicator.evaluate(ShortVideoPlatform.YOUTUBE, FeedType.SHORTS, "YOUTUBE:SHORTS:tok:short_2", 10_500L)
        assertTrue(dupSame.isDuplicate)
        assertEquals(DecisionReasonCode.DUPLICATE_EVENT, dupSame.reasonCode)

        // Re-seeing exact same short_1 within 10s window rejected as duplicate
        val reopened = deduplicator.evaluate(ShortVideoPlatform.YOUTUBE, FeedType.SHORTS, "YOUTUBE:SHORTS:tok:short_1", 15_000L)
        assertTrue(reopened.isDuplicate)
    }
}
