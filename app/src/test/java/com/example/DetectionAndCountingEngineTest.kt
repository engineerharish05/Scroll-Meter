package com.example

import android.view.accessibility.AccessibilityEvent
import com.example.domain.model.AccessibilitySignalSnapshot
import com.example.domain.model.ConfidenceLevel
import com.example.domain.model.FeedType
import com.example.domain.model.ScreenClassification
import com.example.domain.model.ShortVideoPlatform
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
            activeContainerSignature = "clip_1"
        )
        val reelsResult = instagramDetector.classify(reelsSignal)
        assertTrue(reelsResult.isShortVideoFeed)
        assertEquals(ScreenClassification.INSTAGRAM_REELS_VIEWER, reelsResult.screenClassification)
        assertEquals(ConfidenceLevel.HIGH, reelsResult.confidence)

        val commentsSignal = reelsSignal.copy(
            viewResourceIds = setOf("clips_viewer_view_pager", "comment_composer_edit_text"),
            structuralHints = setOf("comments_sheet")
        )
        val commentsResult = instagramDetector.classify(commentsSignal)
        assertFalse(commentsResult.isShortVideoFeed)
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
        assertFalse(dmResult.isShortVideoFeed)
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
            activeContainerSignature = "yt_1"
        )
        val shortsResult = youTubeDetector.classify(shortsSignal)
        assertTrue(shortsResult.isShortVideoFeed)
        assertEquals(ScreenClassification.YOUTUBE_SHORTS_VIEWER, shortsResult.screenClassification)
        assertEquals(ConfidenceLevel.HIGH, shortsResult.confidence)

        val longFormSignal = AccessibilitySignalSnapshot(
            packageName = "com.google.android.youtube",
            eventType = AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED,
            eventTypeName = "TYPE_WINDOW_CONTENT_CHANGED",
            viewResourceIds = setOf("watch_while_time_bar_view", "next_gen_watch_layout")
        )
        val longFormResult = youTubeDetector.classify(longFormSignal)
        assertFalse(longFormResult.isShortVideoFeed)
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
            activeContainerSignature = "fb_1"
        )
        val reelsRes = facebookDetector.classify(fbReels)
        assertTrue(reelsRes.isShortVideoFeed)
        assertEquals(ConfidenceLevel.HIGH, reelsRes.confidence)

        val fbGroups = AccessibilitySignalSnapshot(
            packageName = "com.facebook.katana",
            eventType = AccessibilityEvent.TYPE_VIEW_SCROLLED,
            eventTypeName = "TYPE_VIEW_SCROLLED",
            viewResourceIds = setOf("groups_feed"),
            structuralHints = setOf("groups_screen")
        )
        val groupsRes = facebookDetector.classify(fbGroups)
        assertFalse(groupsRes.isShortVideoFeed)
        assertEquals(ScreenClassification.FACEBOOK_GROUPS, groupsRes.screenClassification)
    }

    @Test
    fun `transition detector counts distinct videos and ignores in place refreshes`() {
        val detector = TransitionDetector()
        val baseSignal = AccessibilitySignalSnapshot(
            packageName = "com.instagram.android",
            eventType = AccessibilityEvent.TYPE_VIEW_SCROLLED,
            eventTypeName = "TYPE_VIEW_SCROLLED",
            viewResourceIds = setOf("clips_viewer_view_pager", "clips_video_container"),
            selectedTabLabels = setOf("reels"),
            activeContainerSignature = "clip_A",
            scrollIndex = 0,
            timestampMillis = 1_000L
        )
        val cls = instagramDetector.classify(baseSignal)

        // Entry into feed counts video 1
        val first = detector.evaluate(baseSignal, cls)
        assertTrue(first.isNewVideoTransition)
        assertEquals(ConfidenceLevel.HIGH, confidenceScorer.evaluate(cls, first))

        // Redundant content refresh on SAME clip_A must NOT count
        val refresh = detector.evaluate(
            baseSignal.copy(
                eventType = AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED,
                eventTypeName = "TYPE_WINDOW_CONTENT_CHANGED",
                timestampMillis = 2_000L
            ),
            cls
        )
        assertFalse(refresh.isNewVideoTransition)

        // Real transition to clip_B counts video 2
        val next = detector.evaluate(
            baseSignal.copy(
                activeContainerSignature = "clip_B",
                scrollIndex = 1,
                scrollDeltaY = 500,
                timestampMillis = 4_000L
            ),
            cls
        )
        assertTrue(next.isNewVideoTransition)
        assertEquals(ConfidenceLevel.HIGH, confidenceScorer.evaluate(cls, next))
    }

    @Test
    fun `deduplicator blocks rapid bursts and repeated fingerprints while allowing consecutive videos`() {
        val deduplicator = EventDeduplicator(transitionCooldownMillis = 750L, sameVideoWindowMillis = 15_000L)

        // Video 1 accepted
        val d1 = deduplicator.evaluate(ShortVideoPlatform.YOUTUBE, FeedType.SHORTS, "short_1", 10_000L)
        assertFalse(d1.isDuplicate)

        // Burst event 200ms later rejected by cooldown
        val burst = deduplicator.evaluate(ShortVideoPlatform.YOUTUBE, FeedType.SHORTS, "short_2", 10_200L)
        assertTrue(burst.isDuplicate)

        // Legitimate next video 2 seconds later accepted
        val d2 = deduplicator.evaluate(ShortVideoPlatform.YOUTUBE, FeedType.SHORTS, "short_2", 12_000L)
        assertFalse(d2.isDuplicate)

        // Re-seeing exact same short_1 within 15s window rejected as duplicate
        val reopened = deduplicator.evaluate(ShortVideoPlatform.YOUTUBE, FeedType.SHORTS, "short_1", 15_000L)
        assertTrue(reopened.isDuplicate)
    }
}
