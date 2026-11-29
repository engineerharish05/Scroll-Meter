package com.example.tracking.accessibility

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.example.ScrollMeterApp
import com.example.domain.model.AccessibilitySignalSnapshot
import com.example.domain.model.ConfidenceLevel
import com.example.domain.model.ScreenClassification
import com.example.domain.model.ShortVideoPlatform
import com.example.domain.model.SocialMediaApp
import com.example.services.blocker.BlockerOverlayManager
import com.example.services.overlay.FloatingCounterService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Privacy-first AccessibilityService that:
 * 1. Detects when a monitored social media app enters or leaves the foreground (via package name
 *    on window state changes — NEVER inspects UI nodes or text for non-social-media apps).
 * 2. Optionally displays a non-punitive blocking overlay to discourage infinite scrolling when
 *    enabled by the user.
 * 3. Inspects only structural metadata (resource IDs, selected tab labels, pager/scroll signals)
 *    for Instagram, YouTube, and Facebook to count Reels/Shorts locally.
 */
class ScrollMeterAccessibilityService : AccessibilityService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var blockerManager: BlockerOverlayManager? = null
    private var lastProcessedTimeMillis: Long = 0L

    companion object {
        private const val MIN_EVENT_INTERVAL_MS = 140L
        private const val MAX_TRAVERSAL_NODES = 65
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

        blockerManager = BlockerOverlayManager(
            context = this,
            onExitFeedRequested = {
                // Exit ONLY the short-video feed (e.g., leave Reels/Shorts back to app)
                performGlobalAction(GLOBAL_ACTION_BACK)
                blockerManager?.dismiss()
            },
            onExitAppRequested = {
                // Leave the foreground social media app back to Home screen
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

        container.eventProcessor.onBlockStateChanged = { decision, platform ->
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

        container.eventProcessor.onWarningReached = { count, goal ->
            container.notificationManager.showLimitWarning(count, goal)
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val pkg = event.packageName?.toString() ?: return
        val eventType = event.eventType
        val isWindowStateChanged = eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
        val isScrollEvent = eventType == AccessibilityEvent.TYPE_VIEW_SCROLLED

        val container = (application as? ScrollMeterApp)?.container ?: return
        val socialApp = SocialMediaApp.fromPackage(pkg)

        // Privacy fast-path: NEVER inspect UI hierarchy for non-social-media apps.
        // Only evaluate package switches on TYPE_WINDOW_STATE_CHANGED so we cleanly detect
        // when the user leaves a social media app and auto-dismiss any active blocking overlay.
        if (socialApp == null) {
            if (!isWindowStateChanged) return
            val now = System.currentTimeMillis()
            serviceScope.launch {
                val settings = container.repository.settingsFlow.first()
                val guardEval = container.foregroundMonitor.onAccessibilitySignal(
                    packageName = pkg,
                    isWindowStateChanged = true,
                    isScrollEvent = false,
                    timestampMillis = now,
                    settings = settings,
                    ownPackageName = packageName
                )
                if (guardEval.exitedSocialApp) {
                    blockerManager?.dismiss()
                    container.eventProcessor.onLeftSupportedApps()
                }
            }
            return
        }

        val now = System.currentTimeMillis()
        // Lightweight battery-friendly debounce for noisy TYPE_WINDOW_CONTENT_CHANGED storms
        if (eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED &&
            (now - lastProcessedTimeMillis) < MIN_EVENT_INTERVAL_MS
        ) {
            return
        }
        lastProcessedTimeMillis = now

        val shortVideoPlatform = ShortVideoPlatform.fromPackage(pkg)
        val snapshot = if (shortVideoPlatform != null) {
            extractPrivacySafeSnapshot(event, pkg, now)
        } else {
            null
        }

        serviceScope.launch {
            val settings = container.repository.settingsFlow.first()

            // 1. Foreground social media detection & optional anti-infinite-scroll guard
            val guardEval = container.foregroundMonitor.onAccessibilitySignal(
                packageName = pkg,
                isWindowStateChanged = isWindowStateChanged,
                isScrollEvent = isScrollEvent,
                timestampMillis = now,
                settings = settings,
                ownPackageName = packageName
            )

            // 2. Run structural Reels/Shorts feed counting & feed-only rules for supported platforms
            if (snapshot != null) {
                container.eventProcessor.processSignal(snapshot)
                if (settings.overlayEnabled && container.permissionManager.canDrawOverlays()) {
                    FloatingCounterService.syncIfRunning(this@ScrollMeterAccessibilityService)
                }
            } else if (isWindowStateChanged || isScrollEvent) {
                // Log privacy-safe foreground metadata for non-Reels/Shorts social apps (e.g., TikTok, Reddit, X)
                container.diagnosticsLogger.recordEvent(
                    packageName = pkg,
                    detectorName = "ForegroundSocialMonitor",
                    screenClassification = ScreenClassification.UNSUPPORTED_APP,
                    inShortVideoFeed = false,
                    eventTypeName = AccessibilityEvent.eventTypeToString(eventType),
                    transitionDetected = isScrollEvent,
                    transitionSummary = if (isScrollEvent) {
                        "Scroll burst ${guardEval.scrollBurstCount}/${settings.infiniteScrollBurstThreshold} in ${socialApp.displayName}"
                    } else {
                        "${socialApp.displayName} active in foreground"
                    },
                    countIncremented = false,
                    confidence = ConfidenceLevel.HIGH,
                    deduplicationStatus = if (guardEval.blockDecision.shouldBlock) "Guard triggered" else "Foreground monitored",
                    detailNote = if (guardEval.blockDecision.shouldBlock) {
                        guardEval.blockDecision.reasonMessage
                    } else {
                        "Package-only check (no screen text read)"
                    },
                    timestampMillis = now
                )
            }

            // 3. Display optional foreground blocking overlay if triggered (unless a feed-only block is already active)
            val feedBlockActive = container.eventProcessor.liveState.value.blockDecision.shouldBlock
            if (!feedBlockActive) {
                if (guardEval.blockDecision.shouldBlock && container.permissionManager.canDrawOverlays()) {
                    val live = container.eventProcessor.liveState.value
                    blockerManager?.showForSocialApp(
                        app = socialApp,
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

    override fun onInterrupt() {
        blockerManager?.dismiss()
        (application as? ScrollMeterApp)?.container?.foregroundMonitor?.onExitedForeground()
    }

    override fun onDestroy() {
        blockerManager?.dismiss()
        activeInstance = null
        (application as? ScrollMeterApp)?.container?.apply {
            diagnosticsLogger.setServiceConnected(false)
            foregroundMonitor.onExitedForeground()
        }
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun extractPrivacySafeSnapshot(
        event: AccessibilityEvent,
        packageName: String,
        timestampMillis: Long
    ): AccessibilitySignalSnapshot {
        val resourceIds = LinkedHashSet<String>(16)
        val selectedTabs = LinkedHashSet<String>(4)
        val structuralHints = LinkedHashSet<String>(8)
        var containerSignature = ""

        val root = runCatching { rootInActiveWindow }.getOrNull()
        if (root != null) {
            val queue = ArrayDeque<AccessibilityNodeInfo>()
            queue.add(root)
            var visited = 0

            while (queue.isNotEmpty() && visited < MAX_TRAVERSAL_NODES) {
                val node = queue.removeFirst()
                visited++

                // Skip password fields completely for strict privacy
                if (node.isPassword) continue

                val viewId = node.viewIdResourceName
                if (!viewId.isNullOrBlank()) {
                    val shortId = viewId.substringAfterLast('/')
                    resourceIds.add(shortId)
                    if (containerSignature.isEmpty() &&
                        (shortId.contains("pager") || shortId.contains("recycler") || shortId.contains("clips") || shortId.contains("reel"))
                    ) {
                        containerSignature = "$shortId#${node.childCount}"
                    }
                }

                val cls = node.className?.toString().orEmpty()
                if (cls.contains("ViewPager2", ignoreCase = true) || cls.contains("ViewPager", ignoreCase = true)) {
                    structuralHints.add("vertical_pager")
                }

                // Only match strictly whitelisted navigation tab labels (never arbitrary user text)
                if (node.isSelected) {
                    val desc = node.contentDescription?.toString()?.lowercase().orEmpty()
                    val txt = node.text?.toString()?.lowercase().orEmpty()
                    for (kw in ALLOWED_TAB_KEYWORDS) {
                        if (desc == kw || txt == kw || desc.startsWith("$kw ") || desc.contains("reels") || desc.contains("shorts")) {
                            selectedTabs.add(kw)
                        }
                    }
                }

                val childCount = node.childCount
                for (i in 0 until childCount) {
                    if (visited + queue.size >= MAX_TRAVERSAL_NODES) break
                    node.getChild(i)?.let { queue.add(it) }
                }
            }
        }

        val eventTypeName = AccessibilityEvent.eventTypeToString(event.eventType)
        val scrollIndex = if (event.fromIndex >= 0) event.fromIndex else event.itemCount
        val scrollDeltaY = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
            event.scrollDeltaY
        } else {
            0
        }

        if (containerSignature.isEmpty() && scrollIndex >= 0) {
            containerSignature = "scroll_idx_$scrollIndex"
        }

        return AccessibilitySignalSnapshot(
            packageName = packageName,
            eventType = event.eventType,
            eventTypeName = eventTypeName,
            className = event.className?.toString().orEmpty(),
            viewResourceIds = resourceIds,
            selectedTabLabels = selectedTabs,
            structuralHints = structuralHints,
            activeContainerSignature = containerSignature,
            scrollIndex = scrollIndex,
            scrollDeltaY = scrollDeltaY,
            timestampMillis = timestampMillis,
            isSimulated = false
        )
    }
}
