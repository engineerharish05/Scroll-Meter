package com.example

import android.view.accessibility.AccessibilityEvent
import com.example.domain.model.AccessibilitySignalSnapshot
import com.example.domain.model.FeedClassificationState
import com.example.domain.model.ScreenClassification
import com.example.tracking.detection.facebook.FacebookDetector
import com.example.tracking.detection.instagram.InstagramDetector
import com.example.tracking.detection.youtube.YouTubeDetector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Deterministic screen classification matrix covering Instagram, YouTube, and Facebook across
 * confirmed feeds, non-feed surfaces, temporary overlays, loading screens, incomplete snapshots,
 * and tab-only weak states (PART 3.2).
 */
class FeedClassificationTest {

    private val ig = InstagramDetector()
    private val yt = YouTubeDetector()
    private val fb = FacebookDetector()

    private fun snap(
        pkg: String,
        ids: Set<String> = emptySet(),
        tabs: Set<String> = emptySet(),
        hints: Set<String> = emptySet(),
        cls: String = ""
    ) = AccessibilitySignalSnapshot(
        packageName = pkg,
        eventType = AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED,
        eventTypeName = "TYPE_WINDOW_CONTENT_CHANGED",
        className = cls,
        viewResourceIds = ids,
        selectedTabLabels = tabs,
        structuralHints = hints
    )

    // ==================== INSTAGRAM ====================

    @Test
    fun `instagram matrix classifies all 11 fixture scenarios strictly`() {
        val pkg = "com.instagram.android"

        // 1. Confirmed Reels feed
        val confirmed = ig.classify(snap(pkg, ids = setOf("clips_viewer_view_pager", "clips_video_container"), tabs = setOf("reels"), hints = setOf("vertical_pager")))
        assertEquals(FeedClassificationState.CONFIRMED_FEED, confirmed.classificationState)
        assertTrue(confirmed.isConfirmedShortVideoFeed)

        // 2. Home feed
        val home = ig.classify(snap(pkg, ids = setOf("main_feed_recycler"), tabs = setOf("home")))
        assertEquals(FeedClassificationState.NOT_FEED, home.classificationState)
        assertFalse(home.isConfirmedShortVideoFeed)

        // 3. Search / Explore
        val search = ig.classify(snap(pkg, ids = setOf("explore_grid_recycler"), tabs = setOf("search")))
        assertEquals(FeedClassificationState.NOT_FEED, search.classificationState)

        // 4. Profile
        val profile = ig.classify(snap(pkg, ids = setOf("profile_header_container"), tabs = setOf("profile")))
        assertEquals(FeedClassificationState.NOT_FEED, profile.classificationState)

        // 5. Comments overlay over Reels (must exclude even with reels pager behind it)
        val comments = ig.classify(snap(pkg, ids = setOf("clips_viewer_view_pager", "comment_composer"), hints = setOf("comments_sheet")))
        assertEquals(FeedClassificationState.NOT_FEED, comments.classificationState)
        assertTrue(comments.isExcludedContext)

        // 6. Share sheet over Reels
        val shareSheet = ig.classify(snap(pkg, ids = setOf("clips_viewer_view_pager", "direct_share_sheet_container")))
        assertEquals(FeedClassificationState.NOT_FEED, shareSheet.classificationState)
        assertTrue(shareSheet.isExcludedContext)

        // 7. Stories / DMs (non-short-video)
        val stories = ig.classify(snap(pkg, ids = setOf("reel_viewer_root", "story_viewer_container")))
        assertEquals(FeedClassificationState.NOT_FEED, stories.classificationState)
        assertTrue(stories.isExcludedContext)

        // 8. App launch / loading screen
        val loading = ig.classify(snap(pkg, ids = setOf("splash_screen_logo", "loading_spinner")))
        assertEquals(FeedClassificationState.NOT_FEED, loading.classificationState)

        // 9. Feed exit (DM inbox)
        val dmExit = ig.classify(snap(pkg, ids = setOf("direct_inbox_recycler")))
        assertEquals(FeedClassificationState.NOT_FEED, dmExit.classificationState)

        // 10. Incomplete / unknown snapshot
        val unknown = ig.classify(snap(pkg))
        assertEquals(FeedClassificationState.UNKNOWN, unknown.classificationState)
        assertFalse(unknown.isConfirmedShortVideoFeed)

        // 11. Tab selected without strong evidence -> PROBABLE_FEED (never CONFIRMED)
        val tabOnly = ig.classify(snap(pkg, tabs = setOf("reels")))
        assertEquals(FeedClassificationState.PROBABLE_FEED, tabOnly.classificationState)
        assertFalse(tabOnly.isConfirmedShortVideoFeed)
    }

    // ==================== YOUTUBE ====================

    @Test
    fun `youtube matrix classifies all 11 fixture scenarios strictly`() {
        val pkg = "com.google.android.youtube"

        // 1. Confirmed Shorts feed
        val confirmed = yt.classify(snap(pkg, ids = setOf("reel_watch_fragment_root", "reel_recycler"), tabs = setOf("shorts"), hints = setOf("vertical_pager")))
        assertEquals(FeedClassificationState.CONFIRMED_FEED, confirmed.classificationState)
        assertTrue(confirmed.isConfirmedShortVideoFeed)

        // 2. Home feed
        val home = yt.classify(snap(pkg, ids = setOf("browse_feed_recycler"), tabs = setOf("home")))
        assertEquals(FeedClassificationState.NOT_FEED, home.classificationState)

        // 3. Search
        val search = yt.classify(snap(pkg, ids = setOf("search_edit_text", "search_results")))
        assertEquals(FeedClassificationState.NOT_FEED, search.classificationState)

        // 4. Channel / Profile
        val channel = yt.classify(snap(pkg, ids = setOf("channel_header_view")))
        assertEquals(FeedClassificationState.NOT_FEED, channel.classificationState)

        // 5. Comments sheet over Shorts
        val comments = yt.classify(snap(pkg, ids = setOf("reel_watch_fragment_root", "engagement_panel_comments")))
        assertEquals(FeedClassificationState.NOT_FEED, comments.classificationState)
        assertTrue(comments.isExcludedContext)

        // 6. Share sheet over Shorts
        val shareSheet = yt.classify(snap(pkg, ids = setOf("reel_watch_fragment_root", "share_panel_recycler")))
        assertEquals(FeedClassificationState.NOT_FEED, shareSheet.classificationState)
        assertTrue(shareSheet.isExcludedContext)

        // 7. Regular long-form video player
        val longForm = yt.classify(snap(pkg, ids = setOf("watch_while_time_bar_view", "next_gen_watch_layout")))
        assertEquals(FeedClassificationState.NOT_FEED, longForm.classificationState)
        assertEquals(ScreenClassification.YOUTUBE_LONG_FORM_PLAYER, longForm.screenClassification)

        // 8. App launch / loading screen
        val loading = yt.classify(snap(pkg, ids = setOf("splash_logo", "progress_spinner")))
        assertEquals(FeedClassificationState.NOT_FEED, loading.classificationState)

        // 9. Feed exit (Library/Profile)
        val profileExit = yt.classify(snap(pkg, tabs = setOf("profile")))
        assertEquals(FeedClassificationState.NOT_FEED, profileExit.classificationState)

        // 10. Incomplete / unknown snapshot
        val unknown = yt.classify(snap(pkg))
        assertEquals(FeedClassificationState.UNKNOWN, unknown.classificationState)
        assertFalse(unknown.isConfirmedShortVideoFeed)

        // 11. Tab selected without strong evidence -> PROBABLE_FEED (never CONFIRMED)
        val tabOnly = yt.classify(snap(pkg, tabs = setOf("shorts")))
        assertEquals(FeedClassificationState.PROBABLE_FEED, tabOnly.classificationState)
        assertFalse(tabOnly.isConfirmedShortVideoFeed)
    }

    // ==================== FACEBOOK ====================

    @Test
    fun `facebook matrix classifies all 11 fixture scenarios strictly`() {
        val pkg = "com.facebook.katana"

        // 1. Confirmed Reels feed
        val confirmed = fb.classify(snap(pkg, ids = setOf("reels_viewer", "fb_shorts"), tabs = setOf("reels"), hints = setOf("vertical_pager")))
        assertEquals(FeedClassificationState.CONFIRMED_FEED, confirmed.classificationState)
        assertTrue(confirmed.isConfirmedShortVideoFeed)

        // 2. Home / News Feed
        val newsFeed = fb.classify(snap(pkg, ids = setOf("news_feed_recycler"), tabs = setOf("home")))
        assertEquals(FeedClassificationState.NOT_FEED, newsFeed.classificationState)

        // 3. Search
        val search = fb.classify(snap(pkg, ids = setOf("search_input_box"), tabs = setOf("search")))
        assertEquals(FeedClassificationState.NOT_FEED, search.classificationState)

        // 4. Profile
        val profile = fb.classify(snap(pkg, ids = setOf("profile_timeline_root"), tabs = setOf("profile")))
        assertEquals(FeedClassificationState.NOT_FEED, profile.classificationState)

        // 5. Comments overlay over Reels
        val comments = fb.classify(snap(pkg, ids = setOf("reels_viewer", "comment_composer_view")))
        assertEquals(FeedClassificationState.NOT_FEED, comments.classificationState)
        assertTrue(comments.isExcludedContext)

        // 6. Share sheet over Reels
        val shareSheet = fb.classify(snap(pkg, ids = setOf("reels_viewer", "share_sheet_bottom_dialog")))
        assertEquals(FeedClassificationState.NOT_FEED, shareSheet.classificationState)
        assertTrue(shareSheet.isExcludedContext)

        // 7. Stories / Groups (non-Reels)
        val stories = fb.classify(snap(pkg, ids = setOf("story_viewer_root")))
        assertEquals(FeedClassificationState.NOT_FEED, stories.classificationState)
        assertTrue(stories.isExcludedContext)

        // 8. App launch / loading screen
        val loading = fb.classify(snap(pkg, ids = setOf("splash_screen_container")))
        assertEquals(FeedClassificationState.NOT_FEED, loading.classificationState)

        // 9. Feed exit (Groups)
        val groups = fb.classify(snap(pkg, ids = setOf("groups_feed"), tabs = setOf("groups")))
        assertEquals(FeedClassificationState.NOT_FEED, groups.classificationState)

        // 10. Incomplete / unknown snapshot
        val unknown = fb.classify(snap(pkg))
        assertEquals(FeedClassificationState.UNKNOWN, unknown.classificationState)
        assertFalse(unknown.isConfirmedShortVideoFeed)

        // 11. Tab selected without strong evidence -> PROBABLE_FEED (never CONFIRMED)
        val tabOnly = fb.classify(snap(pkg, tabs = setOf("reels")))
        assertEquals(FeedClassificationState.PROBABLE_FEED, tabOnly.classificationState)
        assertFalse(tabOnly.isConfirmedShortVideoFeed)
    }
}
