package com.rishinnovations.scrollmeter.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReelCounterTest {
    private fun counter() = ReelCounter()
    private fun scroll(t: Long, from: Int, to: Int) = ScrollSample(t, from, to)

    @Test fun settledOnlyEventsCountEverySwipe() {
        val c = counter().apply { onPlayerSeen(0) }
        val total = listOf(scroll(1_000, 1, 1), scroll(3_000, 2, 2), scroll(5_000, 3, 3)).sumOf { c.onScroll(it).swipes }
        assertEquals(3, total)
    }

    @Test fun enteringThePlayerCountsOneReel() {
        val c = counter()
        assertEquals(CountDelta(reels = 1), c.onPlayerSeen(0))
        assertEquals(CountDelta(), c.onPlayerSeen(500))
    }

    @Test fun oneSwipeWithManyEventsCountsOnce() {
        val c = counter().apply { onPlayerSeen(0) }
        val total = listOf(scroll(100, 0, 1), scroll(120, 0, 1), scroll(140, 1, 1), scroll(160, 1, 1))
            .sumOf { c.onScroll(it).swipes }
        assertEquals(1, total)
    }

    @Test fun springingBackToTheSameVideoCountsNothing() {
        val c = counter().apply { onPlayerSeen(0) }
        val total = listOf(scroll(100, 0, 1), scroll(120, 0, 1), scroll(140, 0, 0))
            .sumOf { c.onScroll(it).swipes }
        assertEquals(0, total)
    }

    @Test fun withoutIndicesEachBurstCountsOnce() {
        val c = counter().apply { onPlayerSeen(0) }
        val total = listOf(100L, 150L, 200L, 3_000L, 3_050L, 6_000L).sumOf { c.onScroll(scroll(it, -1, -1)).swipes }
        assertEquals(3, total)
    }

    @Test fun indicesThatNeverChangeStillCountSwipes() {
        val c = counter().apply { onPlayerSeen(0) }
        val total = listOf(100L, 150L, 3_000L, 6_000L).sumOf { c.onScroll(scroll(it, 0, 0)).swipes }
        assertEquals(3, total)
    }

    @Test fun flickerDoesNotStartANewSession() {
        val c = counter().apply { onPlayerSeen(0) }
        c.onPlayerGone(1_000)
        assertEquals(CountDelta(), c.onPlayerSeen(1_500))
    }

    @Test fun leavingAndReturningStartsANewSession() {
        val c = counter().apply { onPlayerSeen(0) }
        c.onPlayerGone(5_000)
        assertEquals(CountDelta(reels = 1), c.onPlayerSeen(6_000))
    }

    @Test fun scrollsOutsideThePlayerAreIgnored() {
        assertEquals(CountDelta(), counter().onScroll(scroll(0, 1, 1)))
    }

    @Test fun onlyATallVisibleNodeIsThePlayer() {
        assertTrue(isFullScreen(true, 1900, 2000))
        assertFalse(isFullScreen(true, 1200, 2000))
        assertFalse(isFullScreen(false, 2000, 2000))
    }
}
