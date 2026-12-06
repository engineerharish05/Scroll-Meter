package com.rishinnovations.scrollmeter.domain

/** One scroll event from a short-video player, reduced to the fields counting needs. */
data class ScrollSample(
    val timeMs: Long,
    /** First visible item, or -1 when the app does not report it. */
    val fromIndex: Int,
    /** Last visible item, or -1 when the app does not report it. */
    val toIndex: Int,
)

data class CountDelta(val reels: Int = 0, val swipes: Int = 0)

/**
 * Counts item changes, never raw events: one swipe fires many scroll events.
 * Use one instance per app. All times come from the caller so it can be tested.
 */
class ReelCounter {
    private var inSession = false
    private var lastSeenMs = 0L
    private var settledIndex = -1
    private var indicesMove = false
    private var seenIndex = -1
    private var lastScrollMs: Long? = null

    /** The full-screen player is on screen. The first video of a session counts as one reel. */
    fun onPlayerSeen(nowMs: Long): CountDelta {
        val startsSession = !inSession || nowMs - lastSeenMs > SESSION_GAP_MS
        inSession = true
        lastSeenMs = nowMs
        if (!startsSession) return CountDelta()
        settledIndex = -1
        indicesMove = false
        seenIndex = -1
        lastScrollMs = null
        return CountDelta(reels = 1)
    }

    /** The player was not found. A short absence is treated as flicker. */
    fun onPlayerGone(nowMs: Long) {
        if (inSession && nowMs - lastSeenMs > FLICKER_MS) inSession = false
    }

    /**
     * Counts by item index when the app reports indices that change. Some players report
     * none, or the same one forever; then one burst of scroll events counts as one swipe.
     */
    fun onScroll(sample: ScrollSample): CountDelta {
        if (!inSession) return CountDelta()
        lastSeenMs = sample.timeMs
        val previousScroll = lastScrollMs
        lastScrollMs = sample.timeMs

        val from = sample.fromIndex
        val to = sample.toIndex
        if (from >= 0 && to >= 0) {
            if (from != to || (seenIndex >= 0 && seenIndex != to)) indicesMove = true
            seenIndex = to
        }
        if (indicesMove) return byIndex(sample)
        // Remember where we are, so a later switch to index mode does not lose a swipe.
        if (from >= 0 && from == to) settledIndex = to

        val newGesture = previousScroll == null || sample.timeMs - previousScroll >= GESTURE_GAP_MS
        return if (newGesture) CountDelta(reels = 1, swipes = 1) else CountDelta()
    }

    private fun byIndex(s: ScrollSample): CountDelta {
        if (s.fromIndex < 0 || s.toIndex < 0) return CountDelta()
        if (s.fromIndex != s.toIndex) {
            // Mid-swipe. If we have no starting point yet, the lower index is where we came from.
            if (settledIndex < 0) settledIndex = minOf(s.fromIndex, s.toIndex)
            return CountDelta()
        }
        val previous = settledIndex
        settledIndex = s.toIndex
        return if (previous >= 0 && previous != s.toIndex) CountDelta(reels = 1, swipes = 1) else CountDelta()
    }

    companion object {
        const val SESSION_GAP_MS = 300_000L
        const val FLICKER_MS = 3_000L
        const val GESTURE_GAP_MS = 600L
    }
}
