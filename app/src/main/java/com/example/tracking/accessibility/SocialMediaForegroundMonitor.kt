package com.example.tracking.accessibility

import com.example.domain.model.AppSettings
import com.example.domain.model.BlockDecision
import com.example.domain.model.BlockTriggerType
import com.example.domain.model.ForegroundBlockerMode
import com.example.domain.model.ForegroundSocialAppState
import com.example.domain.model.SocialMediaApp
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class ForegroundGuardEvaluation(
    val detectedSocialApp: SocialMediaApp? = null,
    val isTransientPackage: Boolean = false,
    val exitedSocialApp: Boolean = false,
    val scrollBurstCount: Int = 0,
    val blockDecision: BlockDecision = BlockDecision(shouldBlock = false)
)

/**
 * Pure, testable foreground social-media detector & optional anti-infinite-scroll guard.
 *
 * Inspects ONLY the foreground window package name and scroll gesture cadence—never
 * screen text, passwords, or private message content.
 */
class SocialMediaForegroundMonitor(
    private val scrollDebounceMillis: Long = 450L
) {
    private val _state = MutableStateFlow(ForegroundSocialAppState())
    val state: StateFlow<ForegroundSocialAppState> = _state.asStateFlow()

    private var lastCountedScrollMillis: Long = 0L

    fun isTransientSystemPackage(packageName: String, ownPackageName: String): Boolean {
        if (packageName.isBlank()) return true
        if (packageName == ownPackageName) return true
        if (packageName == "android" || packageName == "com.android.systemui") return true
        val lower = packageName.lowercase()
        return lower.contains("inputmethod") ||
            lower.contains("keyboard") ||
            lower.contains("gboard") ||
            lower.contains("swiftkey") ||
            lower.contains("honeyboard")
    }

    /**
     * Processes an incoming Accessibility window/scroll signal to track whether a social media
     * app is currently in the foreground and evaluate the optional infinite-scroll blocking overlay.
     */
    fun onAccessibilitySignal(
        packageName: String,
        isWindowStateChanged: Boolean,
        isScrollEvent: Boolean,
        timestampMillis: Long,
        settings: AppSettings,
        ownPackageName: String
    ): ForegroundGuardEvaluation {
        if (isTransientSystemPackage(packageName, ownPackageName)) {
            val current = _state.value
            return ForegroundGuardEvaluation(
                detectedSocialApp = current.activeApp,
                isTransientPackage = true,
                scrollBurstCount = current.scrollInteractionsInBurst
            )
        }

        val detectedApp = SocialMediaApp.fromPackage(packageName)
        val previous = _state.value

        if (detectedApp == null) {
            // Only clear foreground social app on explicit window state switches to another app
            if (isWindowStateChanged && previous.activeApp != null) {
                lastCountedScrollMillis = 0L
                _state.value = ForegroundSocialAppState(
                    activeApp = null,
                    packageName = null,
                    enteredForegroundAtMillis = 0L,
                    scrollInteractionsInBurst = 0,
                    isBlockedByForegroundGuard = false,
                    lastCheckedAtMillis = timestampMillis
                )
                return ForegroundGuardEvaluation(
                    detectedSocialApp = null,
                    exitedSocialApp = true,
                    scrollBurstCount = 0,
                    blockDecision = BlockDecision(shouldBlock = false)
                )
            }
            return ForegroundGuardEvaluation(
                detectedSocialApp = previous.activeApp,
                scrollBurstCount = previous.scrollInteractionsInBurst,
                blockDecision = BlockDecision(shouldBlock = false)
            )
        }

        val appSwitched = previous.activeApp != detectedApp
        val enteredAt = if (appSwitched) timestampMillis else previous.enteredForegroundAtMillis
        var burstCount = if (appSwitched) 0 else previous.scrollInteractionsInBurst
        if (appSwitched) {
            lastCountedScrollMillis = 0L
        }

        if (isScrollEvent) {
            val elapsedSinceLastScroll = timestampMillis - lastCountedScrollMillis
            if (lastCountedScrollMillis == 0L || elapsedSinceLastScroll >= scrollDebounceMillis) {
                burstCount++
                lastCountedScrollMillis = timestampMillis
            }
        }

        val decision = evaluateGuardDecision(
            app = detectedApp,
            scrollBurstCount = burstCount,
            timestampMillis = timestampMillis,
            settings = settings
        )

        _state.value = ForegroundSocialAppState(
            activeApp = detectedApp,
            packageName = packageName,
            enteredForegroundAtMillis = enteredAt,
            scrollInteractionsInBurst = burstCount,
            isBlockedByForegroundGuard = decision.shouldBlock,
            lastCheckedAtMillis = timestampMillis
        )

        return ForegroundGuardEvaluation(
            detectedSocialApp = detectedApp,
            exitedSocialApp = false,
            scrollBurstCount = burstCount,
            blockDecision = decision
        )
    }

    fun onSnoozed(timestampMillis: Long) {
        lastCountedScrollMillis = 0L
        val current = _state.value
        _state.value = current.copy(
            scrollInteractionsInBurst = 0,
            isBlockedByForegroundGuard = false,
            lastCheckedAtMillis = timestampMillis
        )
    }

    fun onExitedForeground(timestampMillis: Long = System.currentTimeMillis()) {
        lastCountedScrollMillis = 0L
        _state.value = ForegroundSocialAppState(
            activeApp = null,
            packageName = null,
            enteredForegroundAtMillis = 0L,
            scrollInteractionsInBurst = 0,
            isBlockedByForegroundGuard = false,
            lastCheckedAtMillis = timestampMillis
        )
    }

    private fun evaluateGuardDecision(
        app: SocialMediaApp,
        scrollBurstCount: Int,
        timestampMillis: Long,
        settings: AppSettings
    ): BlockDecision {
        // Strictly optional opt-in guard
        if (!settings.foregroundBlockerEnabled || settings.trackingPaused) {
            return BlockDecision(shouldBlock = false)
        }
        if (app !in settings.foregroundBlockerApps) {
            return BlockDecision(shouldBlock = false)
        }
        if (timestampMillis < settings.foregroundSnoozeUntilMillis ||
            timestampMillis < settings.emergencyOverrideUntil
        ) {
            return BlockDecision(shouldBlock = false)
        }

        return when (settings.foregroundBlockerMode) {
            ForegroundBlockerMode.FEED_ONLY_RULES -> BlockDecision(shouldBlock = false)

            ForegroundBlockerMode.ON_APP_OPEN -> BlockDecision(
                shouldBlock = true,
                triggerType = BlockTriggerType.FOREGROUND_APP_PAUSE,
                reasonMessage = "You opened ${app.displayName}. Pause for a breath before diving into the feed.",
                allowEmergencyOverride = settings.emergencyOverrideEnabled
            )

            ForegroundBlockerMode.AFTER_SCROLL_BURST -> {
                val threshold = settings.infiniteScrollBurstThreshold.coerceAtLeast(3)
                if (scrollBurstCount >= threshold) {
                    BlockDecision(
                        shouldBlock = true,
                        triggerType = BlockTriggerType.INFINITE_SCROLL_GUARD,
                        reasonMessage = "You scrolled $scrollBurstCount times in ${app.displayName}. Ready to break the infinite scroll loop?",
                        allowEmergencyOverride = settings.emergencyOverrideEnabled
                    )
                } else {
                    BlockDecision(shouldBlock = false)
                }
            }
        }
    }
}
