package com.example.domain.model

enum class ShortVideoPlatform(
    val displayName: String,
    val feedLabel: String,
    val packageNames: Set<String>
) {
    INSTAGRAM(
        displayName = "Instagram",
        feedLabel = "Instagram Reels",
        packageNames = setOf("com.instagram.android")
    ),
    YOUTUBE(
        displayName = "YouTube",
        feedLabel = "YouTube Shorts",
        packageNames = setOf("com.google.android.youtube")
    ),
    FACEBOOK(
        displayName = "Facebook",
        feedLabel = "Facebook Reels",
        packageNames = setOf("com.facebook.katana", "com.facebook.lite")
    );

    companion object {
        fun fromPackage(packageName: String?): ShortVideoPlatform? {
            if (packageName.isNullOrBlank()) return null
            return entries.firstOrNull { packageName in it.packageNames }
        }
    }
}

enum class SocialMediaApp(
    val displayName: String,
    val packageNames: Set<String>,
    val shortVideoPlatform: ShortVideoPlatform? = null
) {
    INSTAGRAM(
        displayName = "Instagram",
        packageNames = setOf("com.instagram.android"),
        shortVideoPlatform = ShortVideoPlatform.INSTAGRAM
    ),
    YOUTUBE(
        displayName = "YouTube",
        packageNames = setOf("com.google.android.youtube"),
        shortVideoPlatform = ShortVideoPlatform.YOUTUBE
    ),
    FACEBOOK(
        displayName = "Facebook",
        packageNames = setOf("com.facebook.katana", "com.facebook.lite"),
        shortVideoPlatform = ShortVideoPlatform.FACEBOOK
    ),
    TIKTOK(
        displayName = "TikTok",
        packageNames = setOf("com.zhiliaoapp.musically", "com.ss.android.ugc.trill")
    ),
    X_TWITTER(
        displayName = "X",
        packageNames = setOf("com.twitter.android")
    ),
    REDDIT(
        displayName = "Reddit",
        packageNames = setOf("com.reddit.frontpage")
    ),
    SNAPCHAT(
        displayName = "Snapchat",
        packageNames = setOf("com.snapchat.android")
    ),
    THREADS(
        displayName = "Threads",
        packageNames = setOf("com.instagram.barcelona")
    );

    companion object {
        val defaultGuardedApps: Set<SocialMediaApp> = setOf(
            INSTAGRAM,
            YOUTUBE,
            FACEBOOK,
            TIKTOK,
            X_TWITTER,
            REDDIT
        )

        fun fromPackage(packageName: String?): SocialMediaApp? {
            if (packageName.isNullOrBlank()) return null
            return entries.firstOrNull { packageName in it.packageNames }
        }
    }
}

enum class ForegroundBlockerMode(val label: String, val subtitle: String) {
    AFTER_SCROLL_BURST(
        label = "Scroll Burst",
        subtitle = "Shows a pause overlay after continuous scrolling to break infinite loops"
    ),
    ON_APP_OPEN(
        label = "On App Open",
        subtitle = "Shows a mindful pause overlay as soon as a selected social app opens"
    ),
    FEED_ONLY_RULES(
        label = "Feed Rules Only",
        subtitle = "Only blocks Reels & Shorts when daily limits, schedules, or detox are active"
    )
}

data class ForegroundSocialAppState(
    val activeApp: SocialMediaApp? = null,
    val packageName: String? = null,
    val enteredForegroundAtMillis: Long = 0L,
    val scrollInteractionsInBurst: Int = 0,
    val isBlockedByForegroundGuard: Boolean = false,
    val lastCheckedAtMillis: Long = 0L
)

enum class FeedType(val label: String) {
    REELS("Reels"),
    SHORTS("Shorts"),
    NON_SHORT_FEED("Standard Feed"),
    UNKNOWN("Unknown")
}

/**
 * Explicit four-state feed classification contract.
 * Only CONFIRMED_FEED may trigger counting or feed-specific blocking.
 * PROBABLE_FEED and UNKNOWN always fail safe (no count, no feed-only block).
 */
enum class FeedClassificationState(val label: String) {
    CONFIRMED_FEED("Confirmed Feed"),
    PROBABLE_FEED("Probable Feed"),
    NOT_FEED("Not Short-Video Feed"),
    UNKNOWN("Unknown")
}

/**
 * Explicit transition state machine states per monitored platform.
 */
enum class TransitionMachineState(val label: String) {
    OUTSIDE_FEED("Outside Feed"),
    FEED_ENTERING("Feed Entering"),
    STABILIZING("Stabilizing"),
    IN_FEED_VIDEO_UNKNOWN("In Feed (Video Unknown)"),
    VIDEO_CONFIRMED("Video Confirmed"),
    TRANSITION_PENDING("Transition Pending"),
    FEED_EXITING("Feed Exiting"),
    RECOVERING_AFTER_SERVICE_RESTART("Recovering After Restart")
}

/**
 * Auditable reason codes explaining every count, suppression, or block decision.
 */
enum class DecisionReasonCode(val label: String) {
    FEED_CONFIRMED("Feed Confirmed"),
    FEED_ENTRY_STABILIZING("Feed Entry Stabilizing"),
    NEW_VIDEO_CONFIRMED("New Video Confirmed"),
    SAME_VIDEO_REFRESH("Same Video Refresh"),
    SAME_VIDEO_REVISIT("Same Video Revisit"),
    WEAK_TRANSITION_SIGNAL("Weak Transition Signal"),
    UNKNOWN_VIDEO_IDENTITY("Unknown Video Identity"),
    UNCERTAIN_FEED("Uncertain Feed"),
    EXCLUDED_CONTEXT("Excluded Context"),
    FEED_EXITED("Feed Exited"),
    SERVICE_RECOVERY_GRACE("Service Recovery Grace"),
    BELOW_CONFIDENCE_THRESHOLD("Below Confidence Threshold"),
    DUPLICATE_EVENT("Duplicate Event"),
    OUT_OF_ORDER_EVENT("Out-of-Order Event"),
    TRACKING_PAUSED("Tracking Paused"),
    PLATFORM_DISABLED("Platform Disabled"),
    PERSISTENCE_ERROR("Persistence Error")
}

enum class ConfidenceLevel(val score: Float, val label: String) {
    HIGH(0.90f, "High"),
    MEDIUM(0.65f, "Medium"),
    LOW(0.30f, "Low");

    fun meetsThreshold(minRequired: ConfidenceLevel): Boolean = score >= minRequired.score
}

enum class DetectionMethod(val label: String) {
    ACCESSIBILITY_STRUCTURAL("Accessibility Structural"),
    DIAGNOSTIC_SIMULATION("Diagnostics Lab Test"),
    MANUAL_CORRECTION("Manual Correction")
}

enum class ScreenClassification(val label: String, val isShortVideoFeed: Boolean) {
    INSTAGRAM_REELS_VIEWER("Instagram Reels Viewer", true),
    INSTAGRAM_REELS_TAB("Instagram Reels Tab", true),
    INSTAGRAM_HOME_FEED("Instagram Home Feed", false),
    INSTAGRAM_PROFILE("Instagram Profile", false),
    INSTAGRAM_DIRECT_MESSAGES("Instagram Direct Messages", false),
    INSTAGRAM_COMMENTS("Instagram Comments Sheet", false),
    INSTAGRAM_EXPLORE_OR_SEARCH("Instagram Explore / Search", false),

    YOUTUBE_SHORTS_VIEWER("YouTube Shorts Viewer", true),
    YOUTUBE_SHORTS_TAB("YouTube Shorts Feed", true),
    YOUTUBE_LONG_FORM_PLAYER("YouTube Long-Form Video", false),
    YOUTUBE_HOME_FEED("YouTube Home Feed", false),
    YOUTUBE_SEARCH_RESULTS("YouTube Search Results", false),
    YOUTUBE_COMMENTS("YouTube Comments Sheet", false),

    FACEBOOK_REELS_VIEWER("Facebook Reels Viewer", true),
    FACEBOOK_REELS_TAB("Facebook Reels Feed", true),
    FACEBOOK_HOME_FEED("Facebook News Feed", false),
    FACEBOOK_GROUPS("Facebook Groups", false),
    FACEBOOK_PROFILE("Facebook Profile", false),
    FACEBOOK_COMMENTS("Facebook Comments Sheet", false),
    FACEBOOK_LONG_FORM_WATCH("Facebook Watch / Long Video", false),

    UNSUPPORTED_APP("Unsupported App", false),
    EXCLUDED_OVERLAY("Excluded Dialog / Overlay", false),
    UNCERTAIN("Uncertain Screen", false)
}

enum class BlockTriggerType(val label: String) {
    DAILY_LIMIT_REACHED("Daily Limit Reached"),
    SCHEDULED_BLOCK("Scheduled Restriction"),
    DETOX_SESSION("Active Detox Session"),
    MANUAL_BLOCK("Manual Feed Lock"),
    CHALLENGE_RESTRICTION("Challenge Restriction"),
    INFINITE_SCROLL_GUARD("Anti-Infinite-Scroll Guard"),
    FOREGROUND_APP_PAUSE("Mindful App Pause")
}

enum class DetoxMode(val label: String) {
    QUICK("Quick Detox"),
    SCHEDULED("Scheduled Detox"),
    HARD("Hard Detox"),
    DAILY_GOAL("Daily Detox Goal")
}

enum class OverlayMode(val label: String) {
    COMPACT("Compact"),
    PROGRESS("Progress"),
    WARNING("Warning"),
    DETOX("Detox"),
    BLOCKED("Blocked")
}

enum class ThemePreference(val label: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark")
}

enum class VideoQualityPreset(
    val label: String,
    val subtitle: String,
    val avgMbPerClip: Float
) {
    DATA_SAVER("Data Saver", "~1.8 MB / video", 1.8f),
    STANDARD("Standard", "~3.4 MB / video", 3.4f),
    HIGH_HD("High / HD", "~5.8 MB / video", 5.8f)
}

enum class AchievementType(
    val title: String,
    val description: String,
    val badgeIconName: String
) {
    FIRST_TRACKING_DAY("First Tracking Day", "Recorded your very first day of mindful tracking.", "flag"),
    MINDFUL_START("Mindful Start", "Set a personalized daily short-video goal.", "eco"),
    STREAK_3_DAYS("3-Day Streak", "Stayed within your daily goal for 3 consecutive days.", "local_fire_department"),
    STREAK_7_DAYS("7-Day Streak", "One full week of intentional scrolling.", "workspace_premium"),
    STREAK_30_DAYS("30-Day Streak", "A month of sustained digital wellbeing.", "military_tech"),
    DETOX_COMPLETED("Detox Completed", "Finished a short-video detox session without breaking it.", "self_improvement"),
    REDUCTION_MILESTONE("Reduction Milestone", "Reduced daily short-video intake by at least 20% below baseline.", "trending_down"),
    REDUCTION_50_PERCENT("50% Reduction", "Cut daily short-video consumption in half compared to baseline.", "auto_awesome"),
    WEEKLY_GOAL_ACHIEVED("Weekly Goal Achieved", "Met your daily goal on at least 5 days in a single week.", "calendar_today"),
    PERSONAL_BEST("Personal Best", "Finished a tracked day under 50% of your daily goal.", "star")
}

enum class ShareCardType(val label: String) {
    DAILY_REPORT("Daily Report"),
    REDUCTION_ACHIEVEMENT("Reduction"),
    DETOX_ACHIEVEMENT("Detox"),
    CHALLENGE_CARD("Challenge")
}

enum class ShareCardTheme(val label: String) {
    INDIGO_CALM("Pure Black"),
    MIDNIGHT_SLATE("Charcoal"),
    SAGE_MINIMAL("Pure White")
}

data class PermissionStatusSnapshot(
    val accessibilityEnabled: Boolean = false,
    val accessibilityServiceRunning: Boolean = false,
    val usageAccessGranted: Boolean = false,
    val overlayGranted: Boolean = false,
    val notificationsGranted: Boolean = true
) {
    val allCoreGranted: Boolean
        get() = accessibilityEnabled && overlayGranted
}

data class AppSettings(
    val onboardingCompleted: Boolean = false,
    val trackingPaused: Boolean = false,
    val themePreference: ThemePreference = ThemePreference.SYSTEM,
    val minConfidenceThreshold: ConfidenceLevel = ConfidenceLevel.MEDIUM,
    val overlayEnabled: Boolean = false,
    val overlayExpandedMode: Boolean = false,
    val overlayOpacity: Float = 0.92f,
    val overlayTemporarilyHiddenUntil: Long = 0L,
    val overlayPosX: Int = -1,
    val overlayPosY: Int = -1,
    val overlaySnapToEdge: Boolean = true,
    val enabledPlatforms: Set<ShortVideoPlatform> = ShortVideoPlatform.entries.toSet(),
    val overlayVisiblePlatforms: Set<ShortVideoPlatform> = ShortVideoPlatform.entries.toSet(),
    val warningThresholdPercent: Int = 80,
    val emergencyOverrideEnabled: Boolean = true,
    val emergencyOverrideUntil: Long = 0L,
    val foregroundBlockerEnabled: Boolean = false,
    val foregroundBlockerMode: ForegroundBlockerMode = ForegroundBlockerMode.AFTER_SCROLL_BURST,
    val infiniteScrollBurstThreshold: Int = 10,
    val foregroundBlockerApps: Set<SocialMediaApp> = SocialMediaApp.defaultGuardedApps,
    val foregroundSnoozeUntilMillis: Long = 0L,
    val dailyDetoxGoalMinutes: Int = 60,
    val displayName: String = "",
    val hideExactBreakdownOnShare: Boolean = false,
    val dataUsageTrackingEnabled: Boolean = false,
    val videoQualityPreset: VideoQualityPreset = VideoQualityPreset.STANDARD
)

/**
 * Privacy-safe structural snapshot extracted from AccessibilityEvent + rootInActiveWindow.
 * Never captures private message bodies, captions, usernames, password fields, or arbitrary personal text.
 */
data class AccessibilitySignalSnapshot(
    val packageName: String,
    val eventType: Int,
    val eventTypeName: String,
    val className: String = "",
    val windowTitle: String = "",
    val viewResourceIds: Set<String> = emptySet(),
    val selectedTabLabels: Set<String> = emptySet(),
    val structuralHints: Set<String> = emptySet(),
    val activeContainerSignature: String = "",
    val scrollIndex: Int = -1,
    val toIndex: Int = -1,
    val itemCount: Int = -1,
    val scrollDeltaY: Int = 0,
    val scrollDeltaX: Int = 0,
    val windowId: Int = -1,
    val videoStructuralToken: String = "",
    val timestampMillis: Long = System.currentTimeMillis(),
    val monotonicTimeMillis: Long = -1L,
    val isSimulated: Boolean = false
) {
    /**
     * Effective monotonic timestamp for elapsed-time math (falls back to timestampMillis in pure unit tests).
     */
    val effectiveMonotonicMillis: Long
        get() = if (monotonicTimeMillis >= 0L) monotonicTimeMillis else timestampMillis
}

data class DiagnosticLogEntry(
    val id: Long,
    val timestampMillis: Long,
    val packageName: String,
    val detectorName: String,
    val screenClassification: ScreenClassification,
    val eventTypeName: String,
    val transitionDetected: Boolean,
    val countIncremented: Boolean,
    val confidence: ConfidenceLevel,
    val deduplicationStatus: String,
    val detailNote: String,
    val reasonCode: DecisionReasonCode = DecisionReasonCode.UNCERTAIN_FEED,
    val stateMachineState: TransitionMachineState = TransitionMachineState.OUTSIDE_FEED
)

data class DiagnosticSnapshot(
    val foregroundPackage: String = "None",
    val activeDetector: String = "Idle",
    val detectedScreen: ScreenClassification = ScreenClassification.UNSUPPORTED_APP,
    val inShortVideoFeed: Boolean = false,
    val lastEventType: String = "None",
    val lastTransitionSummary: String = "None",
    val lastCountIncrementMillis: Long = 0L,
    val lastConfidence: ConfidenceLevel = ConfidenceLevel.LOW,
    val lastDeduplicationResult: String = "Idle",
    val lastReasonCode: DecisionReasonCode = DecisionReasonCode.UNCERTAIN_FEED,
    val stateMachineState: TransitionMachineState = TransitionMachineState.OUTSIDE_FEED,
    val detectorStatus: String = "Waiting for service",
    val serviceConnected: Boolean = false,
    val recentLogs: List<DiagnosticLogEntry> = emptyList()
)

data class BlockDecision(
    val shouldBlock: Boolean,
    val triggerType: BlockTriggerType? = null,
    val reasonMessage: String = "",
    val remainingDetoxMillis: Long = 0L,
    val allowEmergencyOverride: Boolean = true
)

data class DailyLimitEvaluation(
    val todayTotal: Int,
    val globalGoal: Int,
    val progressFraction: Float,
    val isWarningReached: Boolean,
    val isLimitReached: Boolean,
    val platformLimitReached: ShortVideoPlatform? = null
)
