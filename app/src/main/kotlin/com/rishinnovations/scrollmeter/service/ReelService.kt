package com.rishinnovations.scrollmeter.service

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.Context
import android.content.IntentFilter
import android.content.Intent
import android.graphics.Rect
import android.net.TrafficStats
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.rishinnovations.scrollmeter.data.Diagnostics
import com.rishinnovations.scrollmeter.data.Repo
import com.rishinnovations.scrollmeter.domain.Blocker
import com.rishinnovations.scrollmeter.domain.Block
import com.rishinnovations.scrollmeter.domain.BlockReason
import com.rishinnovations.scrollmeter.domain.CountDelta
import com.rishinnovations.scrollmeter.domain.ReelCounter
import com.rishinnovations.scrollmeter.domain.ScrollCounter
import com.rishinnovations.scrollmeter.domain.ScrollSample
import com.rishinnovations.scrollmeter.domain.Target
import com.rishinnovations.scrollmeter.domain.isFullScreen
import com.rishinnovations.scrollmeter.widget.Widgets

/**
 * Events from Instagram and YouTube drive counting. While one of them is in front, a one second
 * tick adds watch time and applies blocking. Nothing runs otherwise.
 */
class ReelService : AccessibilityService() {
    private lateinit var repo: Repo
    private lateinit var overlays: Overlays
    private val handler = Handler(Looper.getMainLooper())
    private val counters = mutableMapOf<Target, ReelCounter>()
    private val pageScrolls = mutableMapOf<Target, ScrollCounter>()
    private val seenIdLines = mutableSetOf<String>()

    private var active: Target? = null
    private var playerShown = false
    private var lastLookMs = 0L
    private var lastIdsMs = 0L
    private var lastTickMs = 0L
    private var lastBytes = -1L
    private var lastBackMs = 0L
    private var backTries = 0
    private var ticking = false
    private var lastWidgetMs = 0L

    private var watchedMs = 0L

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            runCatching {
                repo.touchDay()
                Widgets.refresh(context)
                Notifier.checkBadges(context)
            }
        }
    }

    private val tick = object : Runnable {
        override fun run() {
            ticking = false
            runCatching { onTick() }.onFailure { Diagnostics.add("tick error ${it.javaClass.simpleName}") }
        }
    }

    override fun onServiceConnected() {
        repo = Repo.get(this)
        overlays = Overlays(this, repo.prefs)
        Diagnostics.open(this)
        Diagnostics.add("service connected")
        ServiceState.connected = true
        repo.touchDay()
        // Each unlock proves the service is alive that day, even if neither app gets opened.
        val filter = IntentFilter(Intent.ACTION_USER_PRESENT).apply { addAction(Intent.ACTION_SCREEN_ON) }
        registerReceiver(screenReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        val target = targetOf(event.packageName?.toString()) ?: return
        // An error here must never take the service down.
        runCatching { handle(target, event) }
            .onFailure { Diagnostics.add("event error ${it.javaClass.simpleName}") }
    }

    private fun handle(target: Target, event: AccessibilityEvent) {
        Diagnostics.eventFrom(target)
        if (!repo.prefs.watches(target)) return
        if (active != target) {
            // Ignore an app that is only in picture-in-picture or the other half of the screen.
            if (!target.owns(rootInActiveWindow?.packageName?.toString())) return
            if (active != null) leave()
            active = target
            playerShown = false
            lastLookMs = 0
            lastBytes = -1
        }
        val now = SystemClock.elapsedRealtime()
        // Tree lookups cost battery, so look at most every LOOK_EVERY_MS.
        if (now - lastLookMs >= LOOK_EVERY_MS) look(target, now)
        if (event.eventType == AccessibilityEvent.TYPE_VIEW_SCROLLED) onScroll(target, event, now)
        schedule()
    }

    private val debuggable by lazy { (applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0 }

    /** Debug builds also watch a stand-in app, so emulator tests can scroll something that is not Instagram. */
    private fun targetOf(pkg: String?): Target? =
        Target.of(pkg) ?: if (debuggable && pkg == TEST_PACKAGE) Target.INSTAGRAM else null

    private fun Target.owns(pkg: String?) = pkg == packageName || (debuggable && pkg == TEST_PACKAGE && this == Target.INSTAGRAM)

    private fun counter(target: Target) = counters.getOrPut(target) { ReelCounter() }

    private fun look(target: Target, now: Long) {
        lastLookMs = now
        val root = rootInActiveWindow ?: return
        if (!target.owns(root.packageName?.toString())) return
        val window = Rect().also(root::getBoundsInScreen)
        var shown = target.playerIds.any { id ->
            root.findAccessibilityNodeInfosByViewId(id).any { fills(it, window) }
        }
        // The apps rename view ids between versions. Look for a full screen node with a player-like id.
        if (!shown) shown = findPlayerByPattern(target, root, window)
        if (playerShown != shown) Diagnostics.add("${target.name} player=$shown")
        playerShown = shown
        if (shown) {
            Diagnostics.playerFound(target)
            count(target, counter(target).onPlayerSeen(now))
        } else {
            counter(target).onPlayerGone(now)
            logIds(target, root, now)
        }
    }

    private fun findPlayerByPattern(target: Target, root: AccessibilityNodeInfo, window: Rect): Boolean {
        val queue = ArrayDeque<AccessibilityNodeInfo>().apply { add(root) }
        var visited = 0
        while (queue.isNotEmpty() && visited < MAX_SCAN_NODES) {
            val node = queue.removeFirst()
            visited++
            if (target.isPlayerId(node.viewIdResourceName) && node.isVisibleToUser) {
                val bounds = Rect().also(node::getBoundsInScreen)
                if (isFullScreen(true, bounds.height(), window.height(), share = 0.6)) {
                    val line = "${target.name} player matched by pattern ${node.viewIdResourceName?.substringAfter(":id/")}"
                    if (seenIdLines.add(line)) Diagnostics.add(line)
                    return true
                }
            }
            for (i in 0 until node.childCount) node.getChild(i)?.let(queue::add)
        }
        return false
    }

    /** A scroll anywhere in the app counts once per gesture. The player counts its own reels. */
    private fun countPageScroll(target: Target, now: Long) {
        val add = pageScrolls.getOrPut(target) { ScrollCounter() }.onScroll(now)
        if (add == 0) return
        repo.add(target, swipes = add)
        repo.prefs.sessionSeenAt = System.currentTimeMillis()
        refreshWidgets(force = false)
    }

    private fun onScroll(target: Target, event: AccessibilityEvent, now: Long) {
        if (!playerShown) return countPageScroll(target, now)
        val source = event.source
        val sourceId = source?.viewIdResourceName
        // A comments sheet also scrolls. Accept only the player itself or a full screen list.
        val fromPlayer = source == null || sourceId in target.playerIds ||
            fills(source, Rect().also { rootInActiveWindow?.getBoundsInScreen(it) })
        Diagnostics.add(
            "${target.name} scroll src=${sourceId?.substringAfter(":id/")} from=${event.fromIndex} " +
                "to=${event.toIndex} used=$fromPlayer",
        )
        if (fromPlayer) {
            count(target, counter(target).onScroll(ScrollSample(now, event.fromIndex, event.toIndex)))
        } else {
            countPageScroll(target, now)
        }
    }

    private fun count(target: Target, delta: CountDelta) {
        if (delta.reels == 0 && delta.swipes == 0) return
        endStaleSession()
        // An entry that gets blocked was never watched, so it must not count against the day.
        if (!blocked()) {
            repo.add(target, reels = delta.reels, swipes = delta.swipes)
            repo.prefs.sessionReels += delta.reels
            repo.prefs.sessionSeenAt = System.currentTimeMillis()
            Diagnostics.add("${target.name} +reels=${delta.reels} +scrolls=${delta.swipes}")
            refreshWidgets(force = false)
            Notifier.limitWarning(this)
        }
        enforce(target)
    }

    private fun blocked() = Blocker.decide(
        repo.prefs.limits, repo.todayUsage(), System.currentTimeMillis(), repo.prefs.cooldownUntil,
    ).block != null

    /** Five minutes away from the player ends a session. */
    private fun endStaleSession() {
        val prefs = repo.prefs
        if (prefs.sessionReels > 0 && System.currentTimeMillis() - prefs.sessionSeenAt > SESSION_END_MS) {
            prefs.sessionReels = 0
        }
    }

    private fun fills(node: AccessibilityNodeInfo, window: Rect): Boolean {
        val bounds = Rect().also(node::getBoundsInScreen)
        return isFullScreen(node.isVisibleToUser, bounds.height(), window.height())
    }

    private fun schedule() {
        if (!ticking) {
            ticking = true
            handler.postDelayed(tick, TICK_MS)
        }
    }

    private fun onTick() {
        val target = active ?: return
        val front = rootInActiveWindow?.packageName?.toString()
        val screenOn = getSystemService(PowerManager::class.java).isInteractive
        // Our own panel can briefly be the active window.
        val stillThere = screenOn && (target.owns(front) || (front == packageName && overlays.panelShown))
        if (!stillThere || !repo.prefs.watches(target)) return leave()

        val now = SystemClock.elapsedRealtime()
        if (target.owns(front)) look(target, now)
        if (playerShown && !overlays.panelShown && !blocked()) {
            val elapsed = now - lastTickMs
            if (elapsed in 1..2_500) {
                // An estimate: all data the phone received while the player was on screen.
                val total = TrafficStats.getTotalRxBytes()
                val bytes = if (lastBytes >= 0 && total >= lastBytes) total - lastBytes else 0
                lastBytes = total
                watchedMs += elapsed
                val seconds = watchedMs / 1000
                watchedMs %= 1000
                repo.add(target, seconds = seconds, bytes = bytes)
                repo.prefs.sessionSeenAt = System.currentTimeMillis()
            } else {
                lastBytes = TrafficStats.getTotalRxBytes()
            }
        } else {
            lastBytes = -1
        }
        lastTickMs = now
        enforce(target)
        schedule()
    }

    private fun leave() {
        active = null
        playerShown = false
        lastBytes = -1
        backTries = 0
        overlays.hideAll()
        Diagnostics.save()
        refreshWidgets(force = true)
    }

    private var panelSinceMs = 0L

    private fun enforce(target: Target) {
        val prefs = repo.prefs
        val limits = prefs.limits
        val now = System.currentTimeMillis()
        endStaleSession()
        val usage = repo.todayUsage()
        val decision = Blocker.decide(limits, usage, now, prefs.cooldownUntil)
        prefs.cooldownUntil = decision.cooldownUntilMs
        if (decision.sessionEnded) prefs.sessionReels = 0

        val block = decision.block
        if (block == null) {
            overlays.hideCover()
            overlays.hidePanel()
            backTries = 0
            if (playerShown) overlays.showCounter(usage.reels, limits.reels) else overlays.hideCounter()
            return
        }
        if (playerShown || overlays.panelShown) Notifier.limitReached(this, block.reason)

        val tab = if (limits.mode.covers) tabBounds(target) else null
        if (tab != null) overlays.showCover(tab) else overlays.hideCover()

        if (!playerShown) {
            overlays.hidePanel()
            overlays.hideCounter()
            backTries = 0
            return
        }
        overlays.hideCounter()
        val elapsed = SystemClock.elapsedRealtime()
        // Always show the block screen first so it can be read.
        if (!overlays.panelShown) {
            buzz()
            panelSinceMs = elapsed
        }
        overlays.showPanel(block.reason.title, detail(block)) {
            overlays.hidePanel()
            backTries = 0
            performGlobalAction(GLOBAL_ACTION_BACK)
            handler.postDelayed({
                if (target.owns(rootInActiveWindow?.packageName?.toString())) {
                    lastLookMs = 0
                    look(target, SystemClock.elapsedRealtime())
                    if (playerShown) performGlobalAction(GLOBAL_ACTION_HOME)
                }
            }, 700)
        }
        // Auto-back modes leave on their own after the screen has been visible for a moment.
        if (limits.mode.goesBack && backTries < MAX_BACK_TRIES &&
            elapsed - panelSinceMs >= PANEL_READ_MS && elapsed - lastBackMs >= BACK_EVERY_MS
        ) {
            lastBackMs = elapsed
            backTries++
            performGlobalAction(GLOBAL_ACTION_BACK)
        }
    }

    private fun detail(block: Block): String {
        val until = block.untilMs
        if (until != null) {
            val left = ((until - System.currentTimeMillis()) / 1000).coerceAtLeast(0)
            return "Cooldown %02d:%02d".format(left / 60, left % 60)
        }
        return when (block.reason) {
            BlockReason.HOURLY -> "Opens again at the next hour."
            BlockReason.SESSION -> "Opens again after five minutes away."
            BlockReason.ALWAYS -> "Blocked until the daily reset."
            else -> "Blocked until the daily reset."
        }
    }

    /** The Reels or Shorts button in the app's bottom bar. */
    private fun tabBounds(target: Target): Rect? {
        val root = rootInActiveWindow ?: return null
        if (!target.owns(root.packageName?.toString())) return null
        val window = Rect().also(root::getBoundsInScreen)
        val nodes = if (target == Target.INSTAGRAM) {
            root.findAccessibilityNodeInfosByViewId("com.instagram.android:id/clips_tab")
        } else {
            root.findAccessibilityNodeInfosByText("Shorts")
        }
        for (node in nodes) {
            var current: AccessibilityNodeInfo? = node
            if (target == Target.YOUTUBE) {
                var steps = 0
                while (current != null && !current.isClickable && steps++ < 4) current = current.parent
            }
            val bounds = Rect().also { current?.getBoundsInScreen(it) }
            val inBottomBar = bounds.top > window.top + window.height() * 0.82
            val tabSized = bounds.width() in 1..window.width() / 2 && bounds.height() in 1..window.height() / 6
            if (current?.isVisibleToUser == true && inBottomBar && tabSized) return bounds
        }
        return null
    }

    private fun buzz() {
        if (!repo.prefs.haptics) return
        getSystemService(Vibrator::class.java)?.vibrate(VibrationEffect.createOneShot(60, VibrationEffect.DEFAULT_AMPLITUDE))
    }

    private fun refreshWidgets(force: Boolean) {
        val now = SystemClock.elapsedRealtime()
        if (force || now - lastWidgetMs > WIDGET_EVERY_MS) {
            lastWidgetMs = now
            Widgets.refresh(this)
            Notifier.checkBadges(this)
        }
    }

    /** When the player is not found, record which view ids are on screen. Ids only, never text. */
    private fun logIds(target: Target, root: AccessibilityNodeInfo, now: Long) {
        if (seenIdLines.size >= MAX_ID_LINES || now - lastIdsMs < IDS_EVERY_MS) return
        lastIdsMs = now
        val ids = LinkedHashSet<String>()
        val queue = ArrayDeque<AccessibilityNodeInfo>().apply { add(root) }
        var visited = 0
        while (queue.isNotEmpty() && visited < 500) {
            val node = queue.removeFirst()
            visited++
            node.viewIdResourceName?.let { ids.add(it.substringAfter(":id/")) }
            for (i in 0 until node.childCount) node.getChild(i)?.let(queue::add)
        }
        val line = "${target.name} no player. nodes=$visited ids=${ids.joinToString(",")}"
        if (seenIdLines.add(line)) Diagnostics.add(line)
    }

    override fun onInterrupt() = Unit

    override fun onUnbind(intent: Intent?): Boolean {
        ServiceState.connected = false
        handler.removeCallbacksAndMessages(null)
        runCatching { unregisterReceiver(screenReceiver) }
        if (::overlays.isInitialized) overlays.hideAll()
        Diagnostics.save()
        // Still switched on in Settings means the system stopped us, not the user.
        val listed = android.provider.Settings.Secure.getString(contentResolver, android.provider.Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
            .orEmpty().contains(packageName)
        if (listed) Notifier.stopped(this)
        return super.onUnbind(intent)
    }

    private companion object {
        const val TEST_PACKAGE = "com.rishinnovations.scrollmeter.test"
        const val LOOK_EVERY_MS = 500L
        const val IDS_EVERY_MS = 30_000L
        const val MAX_ID_LINES = 10
        const val MAX_SCAN_NODES = 600
        const val TICK_MS = 1_000L
        const val BACK_EVERY_MS = 1_500L
        const val PANEL_READ_MS = 2_500L
        const val MAX_BACK_TRIES = 3
        const val SESSION_END_MS = 5 * 60_000L
        const val WIDGET_EVERY_MS = 30_000L
    }
}
