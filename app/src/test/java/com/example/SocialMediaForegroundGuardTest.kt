package com.example

import com.example.domain.model.AppSettings
import com.example.domain.model.BlockTriggerType
import com.example.domain.model.ForegroundBlockerMode
import com.example.domain.model.SocialMediaApp
import com.example.tracking.accessibility.SocialMediaForegroundMonitor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SocialMediaForegroundGuardTest {

    private val ownPkg = "com.rishinnovations.scrollmeter"

    @Test
    fun detectsSocialMediaAppsInForeground_andClearsOnExitToNonSocialApp() {
        val monitor = SocialMediaForegroundMonitor(scrollDebounceMillis = 400L)
        val settings = AppSettings(foregroundBlockerEnabled = false)

        // Open Instagram
        val enterEval = monitor.onAccessibilitySignal(
            packageName = "com.instagram.android",
            isWindowStateChanged = true,
            isScrollEvent = false,
            timestampMillis = 1_000L,
            settings = settings,
            ownPackageName = ownPkg
        )
        assertEquals(SocialMediaApp.INSTAGRAM, enterEval.detectedSocialApp)
        assertFalse(enterEval.exitedSocialApp)
        assertEquals(SocialMediaApp.INSTAGRAM, monitor.state.value.activeApp)

        // System UI notification shade or keyboard should NOT clear foreground social app
        val sysUiEval = monitor.onAccessibilitySignal(
            packageName = "com.android.systemui",
            isWindowStateChanged = true,
            isScrollEvent = false,
            timestampMillis = 1_500L,
            settings = settings,
            ownPackageName = ownPkg
        )
        assertTrue(sysUiEval.isTransientPackage)
        assertEquals(SocialMediaApp.INSTAGRAM, monitor.state.value.activeApp)

        val keyboardEval = monitor.onAccessibilitySignal(
            packageName = "com.google.android.inputmethod.latin",
            isWindowStateChanged = true,
            isScrollEvent = false,
            timestampMillis = 2_000L,
            settings = settings,
            ownPackageName = ownPkg
        )
        assertTrue(keyboardEval.isTransientPackage)
        assertEquals(SocialMediaApp.INSTAGRAM, monitor.state.value.activeApp)

        // Switch to launcher / browser (non-social app) -> exits foreground social app
        val exitEval = monitor.onAccessibilitySignal(
            packageName = "com.android.chrome",
            isWindowStateChanged = true,
            isScrollEvent = false,
            timestampMillis = 3_000L,
            settings = settings,
            ownPackageName = ownPkg
        )
        assertTrue(exitEval.exitedSocialApp)
        assertNull(exitEval.detectedSocialApp)
        assertNull(monitor.state.value.activeApp)
    }

    @Test
    fun optionalBlockerOff_neverTriggersOverlayEvenDuringHeavyScrolling() {
        val monitor = SocialMediaForegroundMonitor(scrollDebounceMillis = 300L)
        val settings = AppSettings(
            foregroundBlockerEnabled = false,
            foregroundBlockerMode = ForegroundBlockerMode.AFTER_SCROLL_BURST,
            infiniteScrollBurstThreshold = 5
        )

        var lastEval = monitor.onAccessibilitySignal(
            packageName = "com.zhiliaoapp.musically",
            isWindowStateChanged = true,
            isScrollEvent = false,
            timestampMillis = 1_000L,
            settings = settings,
            ownPackageName = ownPkg
        )
        for (i in 1..10) {
            lastEval = monitor.onAccessibilitySignal(
                packageName = "com.zhiliaoapp.musically",
                isWindowStateChanged = false,
                isScrollEvent = true,
                timestampMillis = 1_000L + i * 500L,
                settings = settings,
                ownPackageName = ownPkg
            )
        }

        assertEquals(SocialMediaApp.TIKTOK, lastEval.detectedSocialApp)
        assertEquals(10, lastEval.scrollBurstCount)
        assertFalse(lastEval.blockDecision.shouldBlock)
    }

    @Test
    fun afterScrollBurstMode_debouncesNoisyEventsAndTriggersAtThreshold() {
        val monitor = SocialMediaForegroundMonitor(scrollDebounceMillis = 450L)
        val settings = AppSettings(
            foregroundBlockerEnabled = true,
            foregroundBlockerMode = ForegroundBlockerMode.AFTER_SCROLL_BURST,
            infiniteScrollBurstThreshold = 4,
            foregroundBlockerApps = setOf(SocialMediaApp.REDDIT, SocialMediaApp.INSTAGRAM)
        )

        // Enter Reddit
        monitor.onAccessibilitySignal(
            packageName = "com.reddit.frontpage",
            isWindowStateChanged = true,
            isScrollEvent = false,
            timestampMillis = 1_000L,
            settings = settings,
            ownPackageName = ownPkg
        )

        // Scroll 1 at t=1500, plus noisy duplicate at t=1600 (within 450ms debounce -> ignored)
        val s1 = monitor.onAccessibilitySignal("com.reddit.frontpage", false, true, 1_500L, settings, ownPkg)
        val s1Noise = monitor.onAccessibilitySignal("com.reddit.frontpage", false, true, 1_600L, settings, ownPkg)
        assertEquals(1, s1.scrollBurstCount)
        assertEquals(1, s1Noise.scrollBurstCount)
        assertFalse(s1Noise.blockDecision.shouldBlock)

        // Scrolls 2 and 3 (still below threshold 4)
        monitor.onAccessibilitySignal("com.reddit.frontpage", false, true, 2_100L, settings, ownPkg)
        val s3 = monitor.onAccessibilitySignal("com.reddit.frontpage", false, true, 2_700L, settings, ownPkg)
        assertEquals(3, s3.scrollBurstCount)
        assertFalse(s3.blockDecision.shouldBlock)

        // Scroll 4 reaches threshold -> blocking overlay triggers!
        val s4 = monitor.onAccessibilitySignal("com.reddit.frontpage", false, true, 3_300L, settings, ownPkg)
        assertEquals(4, s4.scrollBurstCount)
        assertTrue(s4.blockDecision.shouldBlock)
        assertEquals(BlockTriggerType.INFINITE_SCROLL_GUARD, s4.blockDecision.triggerType)
        assertTrue(s4.blockDecision.reasonMessage.contains("Reddit"))
    }

    @Test
    fun onAppOpenMode_blocksMonitoredAppImmediatelyAndRespectsSnooze() {
        val monitor = SocialMediaForegroundMonitor()
        val settings = AppSettings(
            foregroundBlockerEnabled = true,
            foregroundBlockerMode = ForegroundBlockerMode.ON_APP_OPEN,
            foregroundBlockerApps = setOf(SocialMediaApp.X_TWITTER)
        )

        // Unselected app (Snapchat) should not trigger overlay
        val unselectedEval = monitor.onAccessibilitySignal(
            packageName = "com.snapchat.android",
            isWindowStateChanged = true,
            isScrollEvent = false,
            timestampMillis = 1_000L,
            settings = settings,
            ownPackageName = ownPkg
        )
        assertEquals(SocialMediaApp.SNAPCHAT, unselectedEval.detectedSocialApp)
        assertFalse(unselectedEval.blockDecision.shouldBlock)

        // Selected app (X) triggers immediately on open
        val openEval = monitor.onAccessibilitySignal(
            packageName = "com.twitter.android",
            isWindowStateChanged = true,
            isScrollEvent = false,
            timestampMillis = 2_000L,
            settings = settings,
            ownPackageName = ownPkg
        )
        assertTrue(openEval.blockDecision.shouldBlock)
        assertEquals(BlockTriggerType.FOREGROUND_APP_PAUSE, openEval.blockDecision.triggerType)

        // After snoozing for 5 minutes, blocking overlay is suppressed until expiry
        monitor.onSnoozed(2_500L)
        val snoozedSettings = settings.copy(foregroundSnoozeUntilMillis = 2_500L + 300_000L)
        val duringSnooze = monitor.onAccessibilitySignal(
            packageName = "com.twitter.android",
            isWindowStateChanged = false,
            isScrollEvent = true,
            timestampMillis = 10_000L,
            settings = snoozedSettings,
            ownPackageName = ownPkg
        )
        assertFalse(duringSnooze.blockDecision.shouldBlock)

        // After snooze expires, overlay triggers again
        val afterSnooze = monitor.onAccessibilitySignal(
            packageName = "com.twitter.android",
            isWindowStateChanged = false,
            isScrollEvent = true,
            timestampMillis = 305_000L,
            settings = snoozedSettings,
            ownPackageName = ownPkg
        )
        assertTrue(afterSnooze.blockDecision.shouldBlock)
    }

    @Test
    fun feedOnlyRulesMode_doesNotTriggerFullAppOverlay() {
        val monitor = SocialMediaForegroundMonitor()
        val settings = AppSettings(
            foregroundBlockerEnabled = true,
            foregroundBlockerMode = ForegroundBlockerMode.FEED_ONLY_RULES,
            foregroundBlockerApps = SocialMediaApp.entries.toSet()
        )

        val eval = monitor.onAccessibilitySignal(
            packageName = "com.instagram.android",
            isWindowStateChanged = true,
            isScrollEvent = true,
            timestampMillis = 5_000L,
            settings = settings,
            ownPackageName = ownPkg
        )
        assertEquals(SocialMediaApp.INSTAGRAM, eval.detectedSocialApp)
        assertFalse(eval.blockDecision.shouldBlock)
    }
}
