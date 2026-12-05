package com.rishinnovations.scrollmeter

import android.accessibilityservice.AccessibilityService
import android.graphics.Rect
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.rishinnovations.scrollmeter.domain.ReelCounter
import com.rishinnovations.scrollmeter.domain.ScrollSample
import com.rishinnovations.scrollmeter.domain.Target
import com.rishinnovations.scrollmeter.domain.isFullScreen

class ReelService : AccessibilityService() {
    private val counters = mutableMapOf<Target, ReelCounter>()
    private val lastLookMs = mutableMapOf<Target, Long>()
    private val playerShown = mutableMapOf<Target, Boolean>()
    private lateinit var store: CountStore

    override fun onServiceConnected() {
        store = CountStore(this)
        Diagnostics.add("service connected")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        val target = Target.of(event.packageName?.toString()) ?: return
        val now = SystemClock.elapsedRealtime()
        val counter = counters.getOrPut(target) { ReelCounter(resources.displayMetrics.heightPixels) }
        val isScroll = event.eventType == AccessibilityEvent.TYPE_VIEW_SCROLLED

        // Tree lookups cost battery, so look at most every LOOK_EVERY_MS.
        if (now - (lastLookMs[target] ?: 0L) >= LOOK_EVERY_MS) {
            lastLookMs[target] = now
            val shown = isPlayerOnScreen(target)
            if (playerShown[target] != shown) Diagnostics.add("${target.name} player=$shown")
            playerShown[target] = shown
            if (shown) store.add(target, counter.onPlayerSeen(now)) else counter.onPlayerGone(now)
        }

        if (isScroll) onScroll(target, counter, event, now)
    }

    private fun onScroll(target: Target, counter: ReelCounter, event: AccessibilityEvent, now: Long) {
        val source = event.source
        val sourceId = source?.viewIdResourceName
        // A comments sheet also scrolls. Accept only the player itself or a full-screen list.
        val fromPlayer = playerShown[target] == true && source != null &&
            (sourceId in target.playerIds || fillsScreen(source))
        Diagnostics.add(
            "${target.name} scroll src=${sourceId?.substringAfter(":id/")} from=${event.fromIndex} " +
                "to=${event.toIndex} dy=${event.scrollDeltaY} used=$fromPlayer",
        )
        if (!fromPlayer) return
        store.add(target, counter.onScroll(ScrollSample(now, event.fromIndex, event.toIndex, event.scrollDeltaY)))
    }

    private fun isPlayerOnScreen(target: Target): Boolean {
        val root = rootInActiveWindow ?: return false
        if (root.packageName?.toString() != target.packageName) return false
        return target.playerIds.any { id ->
            root.findAccessibilityNodeInfosByViewId(id).any { fillsScreen(it) }
        }
    }

    private fun fillsScreen(node: AccessibilityNodeInfo): Boolean {
        val bounds = Rect().also(node::getBoundsInScreen)
        val window = Rect().also { rootInActiveWindow?.getBoundsInScreen(it) }
        return isFullScreen(node.isVisibleToUser, bounds.height(), window.height())
    }

    override fun onInterrupt() = Unit

    private companion object {
        const val LOOK_EVERY_MS = 500L
    }
}
