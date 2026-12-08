package com.rishinnovations.scrollmeter.domain

/**
 * Counts scrolls anywhere in an app (home feed, search, comments), one per gesture.
 * A fling fires many scroll events in a row, so events less than [GAP_MS] apart are one scroll.
 * Use one instance per app. Times come from the caller so it can be tested.
 */
class ScrollCounter {
    private var lastEventMs: Long? = null

    /** Returns 1 when this event starts a new scroll, otherwise 0. */
    fun onScroll(nowMs: Long): Int {
        val previous = lastEventMs
        lastEventMs = nowMs
        return if (previous == null || nowMs - previous >= GAP_MS) 1 else 0
    }

    fun reset() {
        lastEventMs = null
    }

    companion object {
        const val GAP_MS = 600L
    }
}
