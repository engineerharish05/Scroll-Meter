package com.example

import android.view.accessibility.AccessibilityEvent
import com.example.domain.model.AccessibilitySignalSnapshot
import com.example.domain.model.DecisionReasonCode
import com.example.domain.model.FeedClassificationState
import com.example.domain.model.FeedType
import com.example.domain.model.ScreenClassification
import com.example.domain.model.ShortVideoPlatform
import com.example.domain.model.TransitionMachineState
import com.example.tracking.detection.ConfidenceScorer
import com.example.tracking.detection.FeedClassificationResult
import com.example.tracking.detection.facebook.FacebookDetector
import com.example.tracking.detection.instagram.InstagramDetector
import com.example.tracking.detection.youtube.YouTubeDetector
import com.example.tracking.transition.TransitionDetector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Deterministic test suite for the TransitionDetector state machine and ConfidenceScorer,
 * covering all core counting safety invariants (PART 3.1).
 */
class TransitionStateMachineTest {

    private val igDetector = InstagramDetector()
    private val ytDetector = YouTubeDetector()
    private val fbDetector = FacebookDetector()
    private val scorer = ConfidenceScorer()

    private fun igFeedSignal(
        timeMs: Long,
        token: String = "",
        index: Int = -1,
        itemCount: Int = 50,
        eventType: Int = AccessibilityEvent.TYPE_VIEW_SCROLLED,
        deltaY: Int = 450,
        activeContainerSig: String = ""
    ): AccessibilitySignalSnapshot = AccessibilitySignalSnapshot(
        packageName = "com.instagram.android",
        eventType = eventType,
        eventTypeName = "EVENT_$eventType",
        className = "androidx.viewpager2.widget.ViewPager2",
        viewResourceIds = setOf("clips_viewer_view_pager", "clips_video_container"),
        selectedTabLabels = setOf("reels"),
        structuralHints = setOf("vertical_pager"),
        activeContainerSignature = activeContainerSig,
        scrollIndex = index,
        toIndex = index,
        itemCount = itemCount,
        scrollDeltaY = deltaY,
        videoStructuralToken = token,
        timestampMillis = timeMs,
        monotonicTimeMillis = timeMs
    )

    private fun ytFeedSignal(timeMs: Long, token: String, index: Int): AccessibilitySignalSnapshot =
        AccessibilitySignalSnapshot(
            packageName = "com.google.android.youtube",
            eventType = AccessibilityEvent.TYPE_VIEW_SCROLLED,
            eventTypeName = "TYPE_VIEW_SCROLLED",
            viewResourceIds = setOf("reel_watch_fragment_root", "reel_recycler"),
            selectedTabLabels = setOf("shorts"),
            structuralHints = setOf("vertical_pager"),
            scrollIndex = index,
            itemCount = 40,
            scrollDeltaY = 480,
            videoStructuralToken = token,
            timestampMillis = timeMs,
            monotonicTimeMillis = timeMs
        )

    private fun fbFeedSignal(timeMs: Long, token: String, index: Int): AccessibilitySignalSnapshot =
        AccessibilitySignalSnapshot(
            packageName = "com.facebook.katana",
            eventType = AccessibilityEvent.TYPE_VIEW_SCROLLED,
            eventTypeName = "TYPE_VIEW_SCROLLED",
            viewResourceIds = setOf("reels_viewer", "fb_shorts"),
            selectedTabLabels = setOf("reels"),
            structuralHints = setOf("vertical_pager"),
            scrollIndex = index,
            itemCount = 40,
            scrollDeltaY = 480,
            videoStructuralToken = token,
            timestampMillis = timeMs,
            monotonicTimeMillis = timeMs
        )

    @Test
    fun `first event outside feed stays OUTSIDE_FEED and does not count`() {
        val td = TransitionDetector()
        val homeSignal = AccessibilitySignalSnapshot(
            packageName = "com.instagram.android",
            eventType = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED,
            eventTypeName = "TYPE_WINDOW_STATE_CHANGED",
            viewResourceIds = setOf("feed_tab", "main_feed_recycler"),
            selectedTabLabels = setOf("home"),
            timestampMillis = 1_000L,
            monotonicTimeMillis = 1_000L
        )
        val cls = igDetector.classify(homeSignal)
        val eval = td.evaluate(homeSignal, cls)
        assertFalse(eval.isNewVideoTransition)
        assertEquals(TransitionMachineState.OUTSIDE_FEED, eval.machineState)
    }

    @Test
    fun `entering feed and stabilization window never automatically count`() {
        val td = TransitionDetector(stabilizationWindowMillis = 500L)
        val enter = igFeedSignal(timeMs = 1_000L, token = "clip_0", index = 0, eventType = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED, deltaY = 0)
        val cls = igDetector.classify(enter)

        val e1 = td.evaluate(enter, cls)
        assertFalse(e1.isNewVideoTransition)
        assertEquals(TransitionMachineState.STABILIZING, e1.machineState)
        assertEquals(DecisionReasonCode.FEED_ENTRY_STABILIZING, e1.reasonCode)

        // Still inside 500ms stabilization window even if noisy event arrives
        val e2 = td.evaluate(igFeedSignal(timeMs = 1_300L, token = "clip_0", index = 0), cls)
        assertFalse(e2.isNewVideoTransition)
        assertEquals(TransitionMachineState.STABILIZING, e2.machineState)
        assertEquals(DecisionReasonCode.FEED_ENTRY_STABILIZING, e2.reasonCode)
    }

    @Test
    fun `single confirmed transition counts exactly once even when multiple event types fire for same swipe`() {
        val td = TransitionDetector(stabilizationWindowMillis = 400L)
        val s0 = igFeedSignal(timeMs = 1_000L, token = "v0", index = 0, eventType = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED, deltaY = 0)
        val cls = igDetector.classify(s0)
        assertFalse(td.evaluate(s0, cls).isNewVideoTransition)

        // Swipe to v1 triggers scroll + content_changed + window_state_changed
        val swipeScroll = td.evaluate(igFeedSignal(timeMs = 2_000L, token = "v1", index = 1, eventType = AccessibilityEvent.TYPE_VIEW_SCROLLED), cls)
        val swipeContent = td.evaluate(igFeedSignal(timeMs = 2_040L, token = "v1", index = 1, eventType = AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED, deltaY = 0), cls)
        val swipeWindow = td.evaluate(igFeedSignal(timeMs = 2_090L, token = "v1", index = 1, eventType = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED, deltaY = 0), cls)

        assertTrue(swipeScroll.isNewVideoTransition)
        assertEquals(DecisionReasonCode.NEW_VIDEO_CONFIRMED, swipeScroll.reasonCode)
        assertFalse(swipeContent.isNewVideoTransition)
        assertEquals(DecisionReasonCode.SAME_VIDEO_REFRESH, swipeContent.reasonCode)
        assertFalse(swipeWindow.isNewVideoTransition)
        assertEquals(DecisionReasonCode.SAME_VIDEO_REFRESH, swipeWindow.reasonCode)
    }

    @Test
    fun `rapid legitimate consecutive distinct transitions all count cleanly`() {
        val td = TransitionDetector(stabilizationWindowMillis = 300L)
        val cls = igDetector.classify(igFeedSignal(timeMs = 1_000L, token = "v0", index = 0))
        assertFalse(td.evaluate(igFeedSignal(timeMs = 1_000L, token = "v0", index = 0), cls).isNewVideoTransition)

        var counted = 0
        for (i in 1..5) {
            val ev = td.evaluate(igFeedSignal(timeMs = 1_500L + i * 250L, token = "v$i", index = i), cls)
            if (ev.isNewVideoTransition) counted++
        }
        assertEquals(5, counted)
    }

    @Test
    fun `same video refresh, pause, like, and micro-scroll do not count`() {
        val td = TransitionDetector(stabilizationWindowMillis = 300L)
        val cls = igDetector.classify(igFeedSignal(timeMs = 1_000L, token = "v0", index = 0))
        td.evaluate(igFeedSignal(timeMs = 1_000L, token = "v0", index = 0), cls)

        val likeRefresh = td.evaluate(
            igFeedSignal(timeMs = 2_000L, token = "v0", index = 0, eventType = AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED, deltaY = 0),
            cls
        )
        val microScroll = td.evaluate(
            igFeedSignal(timeMs = 2_500L, token = "v0", index = 0, eventType = AccessibilityEvent.TYPE_VIEW_SCROLLED, deltaY = 30),
            cls
        )
        assertFalse(likeRefresh.isNewVideoTransition)
        assertFalse(microScroll.isNewVideoTransition)
        assertEquals(DecisionReasonCode.SAME_VIDEO_REFRESH, microScroll.reasonCode)
    }

    @Test
    fun `scroll outside feed and tab selection alone never count`() {
        val td = TransitionDetector()
        val homeScroll = AccessibilitySignalSnapshot(
            packageName = "com.instagram.android",
            eventType = AccessibilityEvent.TYPE_VIEW_SCROLLED,
            eventTypeName = "TYPE_VIEW_SCROLLED",
            viewResourceIds = setOf("main_feed_recycler"),
            selectedTabLabels = setOf("home"),
            scrollIndex = 5,
            scrollDeltaY = 600,
            timestampMillis = 1_000L,
            monotonicTimeMillis = 1_000L
        )
        assertFalse(td.evaluate(homeScroll, igDetector.classify(homeScroll)).isNewVideoTransition)

        // Tab selected alone (PROBABLE_FEED) must NEVER count
        val tabOnly = AccessibilitySignalSnapshot(
            packageName = "com.instagram.android",
            eventType = AccessibilityEvent.TYPE_VIEW_SCROLLED,
            eventTypeName = "TYPE_VIEW_SCROLLED",
            viewResourceIds = emptySet(),
            selectedTabLabels = setOf("reels"),
            scrollIndex = 6,
            scrollDeltaY = 600,
            timestampMillis = 2_000L,
            monotonicTimeMillis = 2_000L
        )
        val tabCls = igDetector.classify(tabOnly)
        assertEquals(FeedClassificationState.PROBABLE_FEED, tabCls.classificationState)
        assertFalse(tabCls.isConfirmedShortVideoFeed)
        assertFalse(td.evaluate(tabOnly, tabCls).isNewVideoTransition)
    }

    @Test
    fun `generic container signatures and missing video identity fail safe to non-counting`() {
        assertTrue(TransitionDetector.isGenericContainerSignature("clips_viewer_view_pager#3"))
        assertTrue(TransitionDetector.isGenericContainerSignature("scroll_idx_0"))
        assertTrue(TransitionDetector.isGenericContainerSignature("reel_recycler"))
        assertFalse(TransitionDetector.isGenericContainerSignature("clip_12345"))

        val td = TransitionDetector(stabilizationWindowMillis = 200L)
        val generic1 = igFeedSignal(timeMs = 1_000L, token = "", index = -1, activeContainerSig = "clips_viewer_view_pager#3", deltaY = 0)
        val cls = igDetector.classify(generic1)
        td.evaluate(generic1, cls)

        // Changing child count on a generic pager container WITHOUT a valid index or real token must NOT count!
        val generic2 = igFeedSignal(
            timeMs = 2_000L,
            token = "",
            index = -1,
            activeContainerSig = "clips_viewer_view_pager#4",
            eventType = AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED,
            deltaY = 0
        )
        val eval = td.evaluate(generic2, cls)
        assertFalse(eval.isNewVideoTransition)
        assertEquals(TransitionMachineState.IN_FEED_VIDEO_UNKNOWN, eval.machineState)
        assertEquals(DecisionReasonCode.UNKNOWN_VIDEO_IDENTITY, eval.reasonCode)

        // Strong vertical scroll alone with no identity/index change enters TRANSITION_PENDING, not counted
        val rawScroll = igFeedSignal(
            timeMs = 2_400L,
            token = "",
            index = -1,
            activeContainerSig = "clips_viewer_view_pager#5",
            eventType = AccessibilityEvent.TYPE_VIEW_SCROLLED,
            deltaY = 500
        )
        val pendingEval = td.evaluate(rawScroll, cls)
        assertFalse(pendingEval.isNewVideoTransition)
        assertEquals(TransitionMachineState.TRANSITION_PENDING, pendingEval.machineState)
        assertEquals(DecisionReasonCode.WEAK_TRANSITION_SIGNAL, pendingEval.reasonCode)
    }

    @Test
    fun `exiting feed resets state and returning after closing comments does not double count`() {
        val td = TransitionDetector(stabilizationWindowMillis = 300L)
        val enter = igFeedSignal(timeMs = 1_000L, token = "v0", index = 0)
        val feedCls = igDetector.classify(enter)
        td.evaluate(enter, feedCls)

        // Swipe to v1 (+1)
        assertTrue(td.evaluate(igFeedSignal(timeMs = 2_000L, token = "v1", index = 1), feedCls).isNewVideoTransition)

        // Open comments overlay -> FEED_EXITING preserves v1 baseline
        val comments = AccessibilitySignalSnapshot(
            packageName = "com.instagram.android",
            eventType = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED,
            eventTypeName = "TYPE_WINDOW_STATE_CHANGED",
            viewResourceIds = setOf("clips_viewer_view_pager", "comment_composer"),
            structuralHints = setOf("comments_sheet"),
            timestampMillis = 3_000L,
            monotonicTimeMillis = 3_000L
        )
        val commentsEval = td.evaluate(comments, igDetector.classify(comments))
        assertFalse(commentsEval.isNewVideoTransition)
        assertEquals(TransitionMachineState.FEED_EXITING, commentsEval.machineState)
        assertEquals(DecisionReasonCode.EXCLUDED_CONTEXT, commentsEval.reasonCode)

        // Close comments overlay back to v1 -> MUST NOT count!
        val backToV1 = td.evaluate(igFeedSignal(timeMs = 4_000L, token = "v1", index = 1, eventType = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED, deltaY = 0), feedCls)
        assertFalse(backToV1.isNewVideoTransition)
        assertEquals(TransitionMachineState.VIDEO_CONFIRMED, backToV1.machineState)
        assertEquals(DecisionReasonCode.SAME_VIDEO_REFRESH, backToV1.reasonCode)

        // Navigate definitively to Home -> OUTSIDE_FEED resets session
        val home = AccessibilitySignalSnapshot(
            packageName = "com.instagram.android",
            eventType = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED,
            eventTypeName = "TYPE_WINDOW_STATE_CHANGED",
            viewResourceIds = setOf("main_feed_recycler"),
            selectedTabLabels = setOf("home"),
            timestampMillis = 5_000L,
            monotonicTimeMillis = 5_000L
        )
        val exitEval = td.evaluate(home, igDetector.classify(home))
        assertEquals(TransitionMachineState.OUTSIDE_FEED, exitEval.machineState)
    }

    @Test
    fun `service reconnect recovery grace prevents immediate blind counting`() {
        val td = TransitionDetector(stabilizationWindowMillis = 300L, recoveryGraceMillis = 1_500L)
        td.enterRecoveryMode(nowMonotonicMillis = 10_000L)

        val feedSignal = igFeedSignal(timeMs = 10_400L, token = "v_existing", index = 3)
        val cls = igDetector.classify(feedSignal)

        // During grace window: establishes baseline without counting
        val rec1 = td.evaluate(feedSignal, cls)
        assertFalse(rec1.isNewVideoTransition)
        assertEquals(DecisionReasonCode.SERVICE_RECOVERY_GRACE, rec1.reasonCode)

        // First event after grace ends still finishes recovery baseline without phantom count
        val rec2 = td.evaluate(igFeedSignal(timeMs = 11_600L, token = "v_existing", index = 3), cls)
        assertFalse(rec2.isNewVideoTransition)
        assertEquals(TransitionMachineState.VIDEO_CONFIRMED, rec2.machineState)

        // Genuine swipe to next video after recovery DOES count
        val next = td.evaluate(igFeedSignal(timeMs = 12_500L, token = "v_next", index = 4), cls)
        assertTrue(next.isNewVideoTransition)
        assertEquals(DecisionReasonCode.NEW_VIDEO_CONFIRMED, next.reasonCode)
    }

    @Test
    fun `out-of-order monotonic timestamps are rejected safely`() {
        val td = TransitionDetector(stabilizationWindowMillis = 200L)
        val cls = igDetector.classify(igFeedSignal(timeMs = 5_000L, token = "v0", index = 0))
        td.evaluate(igFeedSignal(timeMs = 5_000L, token = "v0", index = 0), cls)
        td.evaluate(igFeedSignal(timeMs = 6_000L, token = "v1", index = 1), cls)

        val staleOutOfOrder = td.evaluate(igFeedSignal(timeMs = 5_500L, token = "v_stale", index = 2), cls)
        assertFalse(staleOutOfOrder.isNewVideoTransition)
        assertEquals(DecisionReasonCode.OUT_OF_ORDER_EVENT, staleOutOfOrder.reasonCode)
    }

    @Test
    fun `reverse swipe to recently visited video returns SAME_VIDEO_REVISIT without inflating count`() {
        val td = TransitionDetector(stabilizationWindowMillis = 200L)
        val cls = igDetector.classify(igFeedSignal(timeMs = 1_000L, token = "v0", index = 0))
        td.evaluate(igFeedSignal(timeMs = 1_000L, token = "v0", index = 0), cls)

        // Swipe forward to v1 (+1)
        assertTrue(td.evaluate(igFeedSignal(timeMs = 2_000L, token = "v1", index = 1, deltaY = 450), cls).isNewVideoTransition)

        // Swipe back up to v0 -> revisit, NOT counted!
        val revisit = td.evaluate(igFeedSignal(timeMs = 3_000L, token = "v0", index = 0, deltaY = -450), cls)
        assertFalse(revisit.isNewVideoTransition)
        assertEquals(DecisionReasonCode.SAME_VIDEO_REVISIT, revisit.reasonCode)
    }

    @Test
    fun `app switching across Instagram, YouTube, and Facebook isolates and resets previous platform state`() {
        val td = TransitionDetector(stabilizationWindowMillis = 200L)
        val ig0 = igFeedSignal(timeMs = 1_000L, token = "ig0", index = 0)
        td.evaluate(ig0, igDetector.classify(ig0))
        assertTrue(td.evaluate(igFeedSignal(timeMs = 1_500L, token = "ig1", index = 1), igDetector.classify(ig0)).isNewVideoTransition)
        assertEquals(TransitionMachineState.VIDEO_CONFIRMED, td.currentState(ShortVideoPlatform.INSTAGRAM))

        // Switch to YouTube Shorts -> Instagram state resets to OUTSIDE_FEED; YouTube enters STABILIZING (not counted)
        val yt0 = ytFeedSignal(timeMs = 2_000L, token = "yt0", index = 0)
        val ytEnter = td.evaluate(yt0, ytDetector.classify(yt0))
        assertFalse(ytEnter.isNewVideoTransition)
        assertEquals(TransitionMachineState.OUTSIDE_FEED, td.currentState(ShortVideoPlatform.INSTAGRAM))
        assertEquals(TransitionMachineState.STABILIZING, td.currentState(ShortVideoPlatform.YOUTUBE))

        // Swipe YouTube Shorts -> counts
        val yt1 = ytFeedSignal(timeMs = 2_500L, token = "yt1", index = 1)
        assertTrue(td.evaluate(yt1, ytDetector.classify(yt1)).isNewVideoTransition)

        // Switch to Facebook Reels -> YouTube resets; Facebook enters STABILIZING
        val fb0 = fbFeedSignal(timeMs = 3_000L, token = "fb0", index = 0)
        assertFalse(td.evaluate(fb0, fbDetector.classify(fb0)).isNewVideoTransition)
        assertEquals(TransitionMachineState.OUTSIDE_FEED, td.currentState(ShortVideoPlatform.YOUTUBE))
        assertEquals(TransitionMachineState.STABILIZING, td.currentState(ShortVideoPlatform.FACEBOOK))
    }

    @Test
    fun `unknown classification never counts and never gets promoted by confidence scorer`() {
        val td = TransitionDetector()
        val unknownCls = FeedClassificationResult(
            platform = ShortVideoPlatform.INSTAGRAM,
            detectorName = "InstagramDetector",
            screenClassification = ScreenClassification.UNCERTAIN,
            feedType = FeedType.UNKNOWN,
            classificationState = FeedClassificationState.UNKNOWN,
            isExcludedContext = false,
            confidence = com.example.domain.model.ConfidenceLevel.LOW,
            reason = "Unknown screen"
        )
        val sig = igFeedSignal(timeMs = 1_000L, token = "clip_x", index = 1)
        val transition = td.evaluate(sig, unknownCls)
        assertFalse(transition.isNewVideoTransition)
        val conf = scorer.evaluateDetailed(unknownCls, transition)
        assertEquals(com.example.domain.model.ConfidenceLevel.LOW, conf.level)
    }
}
