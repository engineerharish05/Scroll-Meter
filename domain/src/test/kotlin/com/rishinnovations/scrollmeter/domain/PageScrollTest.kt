package com.rishinnovations.scrollmeter.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PageScrollTest {
    @Test fun oneFlingWithManyEventsIsOneScroll() {
        val c = ScrollCounter()
        val total = listOf(0L, 40L, 90L, 200L, 420L).sumOf { c.onScroll(it) }
        assertEquals(1, total)
    }

    @Test fun separateGesturesEachCount() {
        val c = ScrollCounter()
        val total = listOf(0L, 100L, 1_500L, 1_600L, 4_000L).sumOf { c.onScroll(it) }
        assertEquals(3, total)
    }

    @Test fun resetStartsFresh() {
        val c = ScrollCounter()
        c.onScroll(0)
        c.reset()
        assertEquals(1, c.onScroll(10))
    }

    @Test fun youtubeShortsIdsAreRecognisedEvenWhenRenamed() {
        assertTrue(Target.YOUTUBE.isPlayerId("com.google.android.youtube:id/reel_recycler"))
        assertTrue(Target.YOUTUBE.isPlayerId("com.google.android.youtube:id/reel_watch_fragment_root"))
        assertTrue(Target.YOUTUBE.isPlayerId("com.google.android.youtube:id/shorts_player_container"))
        assertFalse(Target.YOUTUBE.isPlayerId("com.google.android.youtube:id/shorts_shelf_header"))
        assertFalse(Target.YOUTUBE.isPlayerId("com.google.android.youtube:id/results"))
        assertFalse(Target.YOUTUBE.isPlayerId(null))
    }

    @Test fun instagramReelIdsAreRecognised() {
        assertTrue(Target.INSTAGRAM.isPlayerId("com.instagram.android:id/clips_viewer_view_pager"))
        assertTrue(Target.INSTAGRAM.isPlayerId("com.instagram.android:id/clips_viewer_new_thing"))
        assertFalse(Target.INSTAGRAM.isPlayerId("com.instagram.android:id/feed_recycler"))
    }

    @Test fun fullScreenShareCanBeRelaxed() {
        assertFalse(isFullScreen(true, 650, 1000))
        assertTrue(isFullScreen(true, 650, 1000, share = 0.6))
        assertFalse(isFullScreen(false, 1000, 1000, share = 0.6))
    }

    @Test fun limitsLockForTheRestOfTheDay() {
        assertFalse(LimitLock.isLocked(0, 20_000))
        assertTrue(LimitLock.isLocked(20_000, 20_000))
        assertFalse(LimitLock.isLocked(20_000, 20_001))
    }
}
