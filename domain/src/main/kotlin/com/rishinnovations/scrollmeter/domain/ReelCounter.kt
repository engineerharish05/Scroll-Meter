package com.rishinnovations.scrollmeter.domain

import kotlin.math.abs

/** One scroll event from a short-video player, reduced to the fields counting needs. */
data class ScrollSample(
    val timeMs: Long,
    /** First visible item, or -1 when the app does not report it. */
    val fromIndex: Int,
    /** Last visible item, or -1 when the app does not report it. */
    val toIndex: Int,
    /** Vertical distance in pixels, used only when there are no indices. */
    val deltaY: Int,
)

data class CountDelta(val reels: Int = 0, val swipes: Int = 0)

/**
 * Counts item changes, never raw events: one swipe fires many scroll events.
 * Use one instance per app. All times come from the caller so it can be tested.
 */
class ReelCounter(private val screenHeightPx: Int) {
    private var inSession = false
    private var lastSeenMs = 0L
    private var settledIndex = -1
    private var travelledPx = 0
    private var lastFallbackCountMs: Long? = null

    /** The full-screen player is on screen. The first video of a session counts as one reel. */
    fun onPlayerSeen(nowMs: Long): CountDelta {
        val startsSession = !inSession || nowMs - lastSeenMs > SESSION_GAP_MS
        inSession = true
        lastSeenMs = nowMs
        if (!startsSession) return CountDelta()
        settledIndex = -1
        travelledPx = 0
        lastFallbackCountMs = null
        return CountDelta(reels = 1)
    }

    /** The player was not found. A short absence is treated as flicker. */
    fun onPlayerGone(nowMs: Long) {
        if (inSession && nowMs - lastSeenMs > FLICKER_MS) inSession = false
    }

    fun onScroll(sample: ScrollSample): CountDelta {
        if (!inSession) return CountDelta()
        lastSeenMs = sample.timeMs
        return if (sample.fromIndex >= 0 && sample.toIndex >= 0) byIndex(sample) else byDistance(sample)
    }

    private fun byIndex(s: ScrollSample): CountDelta {
        if (s.fromIndex != s.toIndex) {
            // Mid-swipe. If we have no starting point yet, the lower index is where we came from.
            if (settledIndex < 0) settledIndex = minOf(s.fromIndex, s.toIndex)
            return CountDelta()
        }
        val previous = settledIndex
        settledIndex = s.toIndex
        return if (previous >= 0 && previous != s.toIndex) CountDelta(reels = 1, swipes = 1) else CountDelta()
    }

    private fun byDistance(s: ScrollSample): CountDelta {
        travelledPx += abs(s.deltaY)
        if (travelledPx < screenHeightPx / 2) return CountDelta()
        val last = lastFallbackCountMs
        travelledPx = 0
        if (last != null && s.timeMs - last < MIN_FALLBACK_GAP_MS) return CountDelta()
        lastFallbackCountMs = s.timeMs
        return CountDelta(reels = 1, swipes = 1)
    }

    companion object {
        const val SESSION_GAP_MS = 300_000L
        const val FLICKER_MS = 3_000L
        const val MIN_FALLBACK_GAP_MS = 700L
    }
}
