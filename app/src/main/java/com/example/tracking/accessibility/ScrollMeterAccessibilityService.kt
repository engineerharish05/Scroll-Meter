package com.example.tracking.accessibility

import android.accessibilityservice.AccessibilityService
import android.os.Build
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.example.ScrollMeterApp
import com.example.domain.model.AccessibilitySignalSnapshot
import com.example.domain.model.AppSettings
import com.example.domain.model.BlockDecision
import com.example.domain.model.ConfidenceLevel
import com.example.domain.model.DecisionReasonCode
import com.example.domain.model.ScreenClassification
import com.example.domain.model.ShortVideoPlatform
import com.example.domain.model.SocialMediaApp
import com.example.domain.model.TransitionMachineState
import com.example.services.blocker.BlockerOverlayManager
import com.example.services.overlay.FloatingCounterService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/**
 * Privacy-first, serialized AccessibilityService that:
 * 1. Detects when a monitored social media app enters or leaves the foreground (via package name
 *    on window state changes — NEVER inspects UI nodes or text for non-supported apps).
 * 2. Optionally displays a non-punitive blocking overlay to discourage infinite scrolling when
 *    enabled by the user (kept strictly separate from feed-only Reels/Shorts rules).
 * 3. Inspects only bounded structural metadata (resource IDs, whitelisted selected tab labels,
 *    pager/scroll/surface signals) for Instagram, YouTube, and Facebook to count Reels/Shorts locally.
 * 4. Serializes all state transitions through a bounded FIFO queue to avoid race conditions,
 *    drops noisy content-change bursts with monotonic timestamps, and recycles AccessibilityNodeInfo
 *    instances cleanly on API < 33.
 */
class ScrollMeterAccessibilityService : AccessibilityService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val workChannel = Channel<ServiceWorkItem>(
        capacity = WORK_QUEUE_CAPACITY,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    private val cachedSettings = MutableStateFlow(AppSettings())

    private var blockerManager: BlockerOverlayManager? = null
    private var lastContentEventMonotonicMillis: Long = 0L

    private var ownedBlockCallback: ((BlockDecision, ShortVideoPlatform?) -> Unit)? = null
    private var ownedWarningCallback: ((Int, Int) -> Unit)? = null

    companion object {
        private const val MIN_CONTENT_EVENT_INTERVAL_MS = 160L
        private const val MAX_TRAVERSAL_NODES = 65
        private const val WORK_QUEUE_CAPACITY = 64
        private const val SNOOZE_DURATION_MS = 5 * 60_000L
        private val ALLOWED_TAB_KEYWORDS = setOf("reels", "shorts", "home", "search", "profile", "groups")

        @Volatile
        var activeInstance: ScrollMeterAccessibilityService? = null
            private set
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        activeInstance = this
        val container = (application as ScrollMeterApp).container
        container.diagnosticsLogger.setServiceConnected(true)

        // Observe settings reactively instead of calling settingsFlow.first() on every accessibility event
        serviceScope.launch {
            container.repository.settingsFlow.collect { latest ->
                cachedSettings.value = latest
            }
        }

        // Single serialized consumer guarantees FIFO ordering and zero concurrent state races
        serviceScope.launch {
            for (item in workChannel) {
                runCatching { processWorkItem(container, item) }
            }
        }

        // Enter recovery grace state so connecting/reconnecting while inside a feed never phantom-counts
        workChannel.trySend(ServiceWorkItem.Recover(SystemClock.elapsedRealtime()))

        blockerManager?.destroy()
        blockerManager = BlockerOverlayManager(
            context = this,
            onExitFeedRequested = {
                performGlobalAction(GLOBAL_ACTION_BACK)
                blockerManager?.dismiss()
            },
            onExitAppRequested = {
                container.foregroundMonitor.onExitedForeground()
                performGlobalAction(GLOBAL_ACTION_HOME)
                blockerManager?.dismiss()
            },
            onEmergencyOverrideRequested = {
                serviceScope.launch {
                    val until = System.currentTimeMillis() + SNOOZE_DURATION_MS
                    container.repository.settingsDataStore.setEmergencyOverrideUntil(until)
                    blockerManager?.dismiss()
                }
            },
            onForegroundSnoozeRequested = {
                serviceScope.launch {
                    val now = System.currentTimeMillis()
                    val until = now + SNOOZE_DURATION_MS
                    container.repository.settingsDataStore.setForegroundSnoozeUntil(until)
                    container.foregroundMonitor.onSnoozed(now)
                    blockerManager?.dismiss()
                }
            }
        )

        val blockCallback: (BlockDecision, ShortVideoPlatform?) -> Unit = { decision, platform ->
            if (decision.shouldBlock && platform != null) {
                val state = container.eventProcessor.liveState.value
                blockerManager?.show(
                    platform = platform,
                    decision = decision,
                    todayCount = state.todayTotal,
                    dailyGoal = state.dailyGoal
                )
            } else if (!container.foregroundMonitor.state.value.isBlockedByForegroundGuard) {
                blockerManager?.dismiss()
            }
        }
        val warningCallback: (Int, Int) -> Unit = { count, goal ->
            container.notificationManager.showLimitWarning(count, goal)
        }

        ownedBlockCallback = blockCallback
        ownedWarningCallback = warningCallback
        container.eventProcessor.onBlockStateChanged = blockCallback
        container.eventProcessor.onWarningReached = warningCallback
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val pkg = event.packageName?.toString() ?: return
        val eventType = event.eventType
        val isWindowStateChanged = eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
        val isScrollEvent = eventType == AccessibilityEvent.TYPE_VIEW_SCROLLED
        val isContentChanged = eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED

        val socialApp = SocialMediaApp.fromPackage(pkg)

        // Strict privacy fast-path: NEVER inspect UI hierarchy for non-social-media apps.
        // Only evaluate package switches on TYPE_WINDOW_STATE_CHANGED so we cleanly detect
        // when the user leaves a social media app and auto-dismiss any active blocking overlay.
        if (socialApp == null) {
            if (!isWindowStateChanged) return
            workChannel.trySend(
                ServiceWorkItem.NonSocialWindowChange(
                    packageName = pkg,
                    wallTimeMillis = System.currentTimeMillis()
                )
            )
            return
        }

        val monotonicNow = SystemClock.elapsedRealtime()
        // Lightweight battery-friendly debounce ONLY for noisy TYPE_WINDOW_CONTENT_CHANGED storms.
        // Never drop TYPE_WINDOW_STATE_CHANGED or TYPE_VIEW_SCROLLED here.
        if (isContentChanged && (monotonicNow - lastContentEventMonotonicMillis) < MIN_CONTENT_EVENT_INTERVAL_MS) {
            return
        }
        if (isContentChanged) {
            lastContentEventMonotonicMillis = monotonicNow
        }

        val wallNow = System.currentTimeMillis()
        val shortVideoPlatform = ShortVideoPlatform.fromPackage(pkg)
        val snapshot = if (shortVideoPlatform != null) {
            extractPrivacySafeSnapshot(
                event = event,
                packageName = pkg,
                wallTimeMillis = wallNow,
                monotonicTimeMillis = monotonicNow
            )
        } else {
            null
        }

        workChannel.trySend(
            ServiceWorkItem.SocialSignal(
                packageName = pkg,
                socialApp = socialApp,
                eventType = eventType,
                isWindowStateChanged = isWindowStateChanged,
                isScrollEvent = isScrollEvent,
                wallTimeMillis = wallNow,
                snapshot = snapshot
            )
        )
    }

    private suspend fun processWorkItem(
        container: com.example.AppContainer,
        item: ServiceWorkItem
    ) {
        when (item) {
            is ServiceWorkItem.Recover -> {
                container.eventProcessor.onServiceConnectedOrRecovered(item.monotonicTimeMillis)
            }
            is ServiceWorkItem.Interrupted -> {
                container.foregroundMonitor.onExitedForeground()
                container.eventProcessor.onServiceInterrupted()
            }
            is ServiceWorkItem.NonSocialWindowChange -> {
                val settings = cachedSettings.value
                val guardEval = container.foregroundMonitor.onAccessibilitySignal(
                    packageName = item.packageName,
                    isWindowStateChanged = true,
                    isScrollEvent = false,
                    timestampMillis = item.wallTimeMillis,
                    settings = settings,
                    ownPackageName = packageName
                )
                if (guardEval.exitedSocialApp) {
                    blockerManager?.dismiss()
                    container.eventProcessor.onLeftSupportedApps()
                }
            }
            is ServiceWorkItem.SocialSignal -> {
                val settings = cachedSettings.value

                // 1. Foreground social media detection & optional anti-infinite-scroll guard
                val guardEval = container.foregroundMonitor.onAccessibilitySignal(
                    packageName = item.packageName,
                    isWindowStateChanged = item.isWindowStateChanged,
                    isScrollEvent = item.isScrollEvent,
                    timestampMillis = item.wallTimeMillis,
                    settings = settings,
                    ownPackageName = packageName
                )

                // 2. Run structural Reels/Shorts feed counting & feed-only rules for supported platforms
                if (item.snapshot != null) {
                    container.eventProcessor.processSignal(
                        snapshot = item.snapshot,
                        settingsOverride = settings
                    )
                    if (settings.overlayEnabled && container.permissionManager.canDrawOverlays()) {
                        FloatingCounterService.syncIfRunning(this@ScrollMeterAccessibilityService)
                    }
                } else if (item.isWindowStateChanged || item.isScrollEvent) {
                    container.diagnosticsLogger.recordEvent(
                        packageName = item.packageName,
                        detectorName = "ForegroundSocialMonitor",
                        screenClassification = ScreenClassification.UNSUPPORTED_APP,
                        inShortVideoFeed = false,
                        eventTypeName = AccessibilityEvent.eventTypeToString(item.eventType),
                        transitionDetected = item.isScrollEvent,
                        transitionSummary = if (item.isScrollEvent) {
                            "Scroll burst ${guardEval.scrollBurstCount}/${settings.infiniteScrollBurstThreshold} in ${item.socialApp.displayName}"
                        } else {
                            "${item.socialApp.displayName} active in foreground"
                        },
                        countIncremented = false,
                        confidence = ConfidenceLevel.HIGH,
                        deduplicationStatus = if (guardEval.blockDecision.shouldBlock) "Guard triggered" else "Foreground monitored",
                        detailNote = if (guardEval.blockDecision.shouldBlock) {
                            guardEval.blockDecision.reasonMessage
                        } else {
                            "Package-only check (no screen text read)"
                        },
                        timestampMillis = item.wallTimeMillis,
                        reasonCode = DecisionReasonCode.EXCLUDED_CONTEXT,
                        stateMachineState = TransitionMachineState.OUTSIDE_FEED
                    )
                }

                // 3. Display optional foreground blocking overlay if triggered (unless a feed-only block is already active)
                val feedBlockActive = container.eventProcessor.liveState.value.blockDecision.shouldBlock
                if (!feedBlockActive) {
                    if (guardEval.blockDecision.shouldBlock && container.permissionManager.canDrawOverlays()) {
                        val live = container.eventProcessor.liveState.value
                        blockerManager?.showForSocialApp(
                            app = item.socialApp,
                            decision = guardEval.blockDecision,
                            scrollBurstCount = guardEval.scrollBurstCount,
                            todayCount = live.todayTotal,
                            dailyGoal = live.dailyGoal
                        )
                    } else if (!guardEval.blockDecision.shouldBlock) {
                        blockerManager?.dismiss()
                    }
                }
            }
        }
    }

    override fun onInterrupt() {
        blockerManager?.dismiss()
        (application as? ScrollMeterApp)?.container?.foregroundMonitor?.onExitedForeground()
        workChannel.trySend(ServiceWorkItem.Interrupted)
    }

    override fun onDestroy() {
        blockerManager?.destroy()
        blockerManager = null
        if (activeInstance === this) {
            activeInstance = null
        }
        (application as? ScrollMeterApp)?.container?.apply {
            diagnosticsLogger.setServiceConnected(false)
            foregroundMonitor.onExitedForeground()
            if (eventProcessor.onBlockStateChanged === ownedBlockCallback) {
                eventProcessor.onBlockStateChanged = null
            }
            if (eventProcessor.onWarningReached === ownedWarningCallback) {
                eventProcessor.onWarningReached = null
            }
        }
        ownedBlockCallback = null
        ownedWarningCallback = null
        workChannel.close()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun extractPrivacySafeSnapshot(
        event: AccessibilityEvent,
        packageName: String,
        wallTimeMillis: Long,
        monotonicTimeMillis: Long
    ): AccessibilitySignalSnapshot {
        val resourceIds = LinkedHashSet<String>(16)
        val selectedTabs = LinkedHashSet<String>(4)
        val structuralHints = LinkedHashSet<String>(8)

        val root = runCatching { rootInActiveWindow }.getOrNull()
        if (root != null) {
            val queue = ArrayDeque<AccessibilityNodeInfo>()
            queue.add(root)
            var visited = 0

            try {
                while (queue.isNotEmpty() && visited < MAX_TRAVERSAL_NODES) {
                    val node = queue.removeFirst()
                    visited++
                    try {
                        // Skip password fields completely for strict privacy
                        if (node.isPassword) continue

                        val viewId = node.viewIdResourceName
                        if (!viewId.isNullOrBlank()) {
                            val shortId = viewId.substringAfterLast('/')
                            resourceIds.add(shortId)
                        }

                        val cls = node.className?.toString().orEmpty()
                        if (cls.contains("ViewPager2", ignoreCase = true) ||
                            cls.contains("ViewPager", ignoreCase = true)
                        ) {
                            structuralHints.add("vertical_pager")
                        }
                        if (cls.contains("SurfaceView", ignoreCase = true) ||
                            cls.contains("TextureView", ignoreCase = true) ||
                            cls.contains("PlayerView", ignoreCase = true)
                        ) {
                            structuralHints.add("video_player_surface")
                        }

                        // Match ONLY exact whitelisted navigation tab labels (never arbitrary user text)
                        if (node.isSelected) {
                            val desc = node.contentDescription?.toString()?.trim()?.lowercase().orEmpty()
                            val txt = node.text?.toString()?.trim()?.lowercase().orEmpty()
                            for (kw in ALLOWED_TAB_KEYWORDS) {
                                val matchesKeyword = desc == kw ||
                                    txt == kw ||
                                    desc.startsWith("$kw ") ||
                                    txt.startsWith("$kw ") ||
                                    (kw == "reels" && desc.contains("reels")) ||
                                    (kw == "shorts" && desc.contains("shorts"))
                                if (matchesKeyword) {
                                    selectedTabs.add(kw)
                                }
                            }
                        }

                        val childCount = node.childCount
                        for (i in 0 until childCount) {
                            if (visited + queue.size >= MAX_TRAVERSAL_NODES) break
                            node.getChild(i)?.let { queue.add(it) }
                        }
                    } finally {
                        recycleNodeSafely(node)
                    }
                }
            } finally {
                // Recycle any remaining unvisited nodes left in the queue
                while (queue.isNotEmpty()) {
                    recycleNodeSafely(queue.removeFirst())
                }
            }
        }

        val eventTypeName = AccessibilityEvent.eventTypeToString(event.eventType)
        val scrollDeltaY = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            event.scrollDeltaY
        } else {
            0
        }
        val scrollDeltaX = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            event.scrollDeltaX
        } else {
            0
        }

        // Preserve exact AccessibilityEvent indices without confusing itemCount for fromIndex
        // and without fabricating synthetic container signatures from generic pager IDs.
        return AccessibilitySignalSnapshot(
            packageName = packageName,
            eventType = event.eventType,
            eventTypeName = eventTypeName,
            className = event.className?.toString().orEmpty(),
            viewResourceIds = resourceIds,
            selectedTabLabels = selectedTabs,
            structuralHints = structuralHints,
            activeContainerSignature = "",
            scrollIndex = event.fromIndex,
            toIndex = event.toIndex,
            itemCount = event.itemCount,
            scrollDeltaY = scrollDeltaY,
            scrollDeltaX = scrollDeltaX,
            windowId = event.windowId,
            videoStructuralToken = "",
            timestampMillis = wallTimeMillis,
            monotonicTimeMillis = monotonicTimeMillis,
            isSimulated = false
        )
    }

    @Suppress("DEPRECATION")
    private fun recycleNodeSafely(node: AccessibilityNodeInfo) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            runCatching { node.recycle() }
        }
    }

    private sealed interface ServiceWorkItem {
        data class Recover(val monotonicTimeMillis: Long) : ServiceWorkItem
        data object Interrupted : ServiceWorkItem
        data class NonSocialWindowChange(
            val packageName: String,
            val wallTimeMillis: Long
        ) : ServiceWorkItem

        data class SocialSignal(
            val packageName: String,
            val socialApp: SocialMediaApp,
            val eventType: Int,
            val isWindowStateChanged: Boolean,
            val isScrollEvent: Boolean,
            val wallTimeMillis: Long,
            val snapshot: AccessibilitySignalSnapshot?
        ) : ServiceWorkItem
    }
}
