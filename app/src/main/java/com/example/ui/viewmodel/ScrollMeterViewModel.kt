package com.example.ui.viewmodel

import android.app.Application
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import android.os.Environment
import android.os.SystemClock
import android.provider.MediaStore
import android.view.accessibility.AccessibilityEvent
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ScrollMeterApp
import com.example.data.database.entity.AchievementEntity
import com.example.data.database.entity.BlockRuleEntity
import com.example.data.database.entity.DailyScrollInteractionEntity
import com.example.data.database.entity.DailySummaryEntity
import com.example.data.database.entity.DetoxSessionEntity
import com.example.data.database.entity.GoalEntity
import com.example.data.database.entity.HourlyScrollBucketEntity
import com.example.data.database.entity.SessionEntity
import com.example.data.database.entity.StreakRecordEntity
import com.example.data.database.entity.VideoEventEntity
import com.example.domain.model.AccessibilitySignalSnapshot
import com.example.domain.model.AppSettings
import com.example.domain.model.BlockDecision
import com.example.domain.model.BlockTriggerType
import com.example.domain.model.ConfidenceLevel
import com.example.domain.model.DecisionReasonCode
import com.example.domain.model.DetoxMode
import com.example.domain.model.DiagnosticSnapshot
import com.example.domain.model.ForegroundBlockerMode
import com.example.domain.model.ForegroundSocialAppState
import com.example.domain.model.PermissionStatusSnapshot
import com.example.domain.model.ShareCardTheme
import com.example.domain.model.ShareCardType
import com.example.domain.model.ShortVideoPlatform
import com.example.domain.model.SocialMediaApp
import com.example.domain.model.ThemePreference
import com.example.domain.model.VideoQualityPreset
import com.example.domain.usecase.GamificationState
import com.example.domain.usecase.GenerateShareCardUseCase
import com.example.services.blocker.BlockerOverlayManager
import com.example.services.overlay.FloatingCounterService
import com.example.tracking.network.DataUsageFormatter
import com.example.tracking.network.ShortVideoDataUsageCalculator
import com.example.utils.DateTimeUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

enum class StreakCelebrationType(val title: String, val badgeLabel: String) {
    DAILY_GOAL("Daily Goal Streak", "DAILY GOAL STREAK UPDATED"),
    DETOX("Detox Streak", "DETOX STREAK UPDATED")
}

data class StreakCelebrationEvent(
    val id: Long = System.currentTimeMillis(),
    val type: StreakCelebrationType,
    val previousStreak: Int,
    val newStreak: Int,
    val longestStreak: Int,
    val isNewBest: Boolean,
    val subtitle: String
)

data class ScrollMeterUiState(
    val isReady: Boolean = false,
    val settings: AppSettings = AppSettings(),
    val permissions: PermissionStatusSnapshot = PermissionStatusSnapshot(),
    val todaySummary: DailySummaryEntity? = null,
    val yesterdayTotal: Int = 0,
    val recentSummaries: List<DailySummaryEntity> = emptyList(),
    val dailyScrollInteractions: List<DailyScrollInteractionEntity> = emptyList(),
    val hourlyBuckets: List<HourlyScrollBucketEntity> = emptyList(),
    val recentSessions: List<SessionEntity> = emptyList(),
    val todayEvents: List<VideoEventEntity> = emptyList(),
    val goal: GoalEntity = GoalEntity(),
    val effectiveDailyGoal: Int = 100,
    val activeDetox: DetoxSessionEntity? = null,
    val detoxRemainingMillis: Long = 0L,
    val detoxHistory: List<DetoxSessionEntity> = emptyList(),
    val todayCompletedDetoxMinutes: Int = 0,
    val isTodayDailyGoalAchieved: Boolean = false,
    val isTodayDetoxCompleted: Boolean = false,
    val isTodayDetoxGoalAchieved: Boolean = false,
    val goalAchievementPulseToken: Long = 0L,
    val streak: StreakRecordEntity = StreakRecordEntity(),
    val activeStreakCelebration: StreakCelebrationEvent? = null,
    val blockRules: List<BlockRuleEntity> = emptyList(),
    val unlockedAchievements: List<AchievementEntity> = emptyList(),
    val diagnostics: DiagnosticSnapshot = DiagnosticSnapshot(),
    val foregroundSocialState: ForegroundSocialAppState = ForegroundSocialAppState(),
    val overlayServiceRunning: Boolean = false,
    val todayDataBytes: Long = 0L,
    val todayInstagramDataBytes: Long = 0L,
    val todayYoutubeDataBytes: Long = 0L,
    val todayFacebookDataBytes: Long = 0L,
    val isDataUsageOsMeasured: Boolean = false,
    val gamification: GamificationState = GamificationState(),
    val statusMessage: String? = null
)

class ScrollMeterViewModel(application: Application) : AndroidViewModel(application) {

    private val container = (application as ScrollMeterApp).container
    private val repository = container.repository
    private val permissionManager = container.permissionManager
    private var previewBlockerManager: BlockerOverlayManager? = null

    private val _permissions = MutableStateFlow(permissionManager.getStatusSnapshot())
    private val _detoxRemainingMillis = MutableStateFlow(0L)
    private val _overlayRunning = MutableStateFlow(FloatingCounterService.isRunning)
    private val _statusMessage = MutableStateFlow<String?>(null)
    private val _goalAchievementPulseToken = MutableStateFlow(0L)
    private val _activeStreakCelebration = MutableStateFlow<StreakCelebrationEvent?>(null)

    private var labSequenceCounter = 1
    private var hasInitializedStreakObserver = false
    private var lastObservedGoalStreak = 0
    private var lastObservedDetoxStreak = 0

    private val primaryFlow = combine(
        repository.settingsFlow,
        _permissions,
        repository.observeTodaySummary(),
        repository.observeRecentSummaries(30),
        repository.observeRecentSessions(15)
    ) { settings, perms, today, summaries, sessions ->
        PrimaryData(settings, perms, today, summaries, sessions)
    }

    private val secondaryFlow = combine(
        repository.observeGoal(),
        repository.observeActiveDetox(),
        repository.observeDetoxHistory(20),
        repository.observeStreak(),
        repository.observeBlockRules()
    ) { goal, activeDetox, detoxHistory, streak, blockRules ->
        SecondaryData(goal, activeDetox, detoxHistory, streak, blockRules)
    }

    private val tertiaryFlow = combine(
        repository.observeAchievements(),
        repository.observeTodayEvents(),
        container.diagnosticsLogger.snapshot,
        _detoxRemainingMillis,
        combine(_overlayRunning, _statusMessage) { running, msg -> running to msg }
    ) { achievements, events, diag, detoxRemaining, overlayAndMsg ->
        TertiaryData(
            achievements = achievements,
            todayEvents = events,
            diagnostics = diag,
            detoxRemainingMillis = detoxRemaining,
            overlayRunning = overlayAndMsg.first,
            statusMessage = overlayAndMsg.second
        )
    }

    private val analyticsFlow = combine(
        repository.observeDailyScrollInteractions(30),
        repository.observeHourlyScrollBuckets(30),
        container.foregroundMonitor.state,
        _goalAchievementPulseToken,
        _activeStreakCelebration
    ) { interactions, buckets, foregroundState, pulseToken, celebration ->
        AnalyticsAndForegroundData(interactions, buckets, foregroundState, pulseToken, celebration)
    }

    val uiState: StateFlow<ScrollMeterUiState> = combine(
        primaryFlow,
        secondaryFlow,
        tertiaryFlow,
        analyticsFlow
    ) { primary, secondary, tertiary, analytics ->
        val todayKey = DateTimeUtils.dayKey(System.currentTimeMillis())
        val yesterdayKey = DateTimeUtils.dayKeyOffset(todayKey, -1)
        val yesterdayTotal = primary.summaries.firstOrNull { it.date == yesterdayKey }?.totalVideos ?: 0
        val effectiveGoal = repository.computeEffectiveDailyGoal(secondary.goal, todayKey)
        val todayCompletedDetoxMinutes = secondary.detoxHistory
            .filter { session ->
                session.completed &&
                    DateTimeUtils.dayKey(
                        if (session.endTime > 0L) session.endTime else session.startTime
                    ) == todayKey
            }
            .sumOf { session ->
                val dur = if (session.actualDurationMillis > 0L) session.actualDurationMillis else session.plannedDurationMillis
                (dur / 60_000L).toInt().coerceAtLeast(1)
            }
        val todaySummary = primary.todaySummary
        val isTodayDailyGoalAchieved =
            (todaySummary != null && todaySummary.goalAchieved) ||
                (secondary.streak.lastSuccessfulDate == todayKey && (todaySummary?.totalVideos ?: 0) <= effectiveGoal)
        val isTodayDetoxCompleted =
            secondary.streak.lastDetoxCompletedDate == todayKey || todayCompletedDetoxMinutes > 0
        val isTodayDetoxGoalAchieved =
            todayCompletedDetoxMinutes >= primary.settings.dailyDetoxGoalMinutes.coerceAtLeast(1)
        val qualityPreset = primary.settings.videoQualityPreset
        val todayDataBytes = ShortVideoDataUsageCalculator.resolveSummaryTotalBytes(todaySummary, qualityPreset)
        val todayIgDataBytes = ShortVideoDataUsageCalculator.resolveSummaryPlatformBytes(
            todaySummary,
            ShortVideoPlatform.INSTAGRAM,
            qualityPreset
        )
        val todayYtDataBytes = ShortVideoDataUsageCalculator.resolveSummaryPlatformBytes(
            todaySummary,
            ShortVideoPlatform.YOUTUBE,
            qualityPreset
        )
        val todayFbDataBytes = ShortVideoDataUsageCalculator.resolveSummaryPlatformBytes(
            todaySummary,
            ShortVideoPlatform.FACEBOOK,
            qualityPreset
        )

        val gamification = container.evaluateGamificationUseCase.evaluate(
            summaries = primary.summaries,
            detoxHistory = secondary.detoxHistory,
            streak = secondary.streak,
            unlockedAchievements = tertiary.achievements,
            todaySummary = todaySummary,
            effectiveDailyGoal = effectiveGoal,
            todayCompletedDetoxMinutes = todayCompletedDetoxMinutes,
            dailyDetoxGoalMinutes = primary.settings.dailyDetoxGoalMinutes,
            isTodayDailyGoalAchieved = isTodayDailyGoalAchieved,
            isTodayDetoxCompleted = isTodayDetoxCompleted
        )

        ScrollMeterUiState(
            isReady = true,
            settings = primary.settings,
            permissions = primary.permissions,
            todaySummary = todaySummary,
            yesterdayTotal = yesterdayTotal,
            recentSummaries = primary.summaries,
            dailyScrollInteractions = analytics.interactions,
            hourlyBuckets = analytics.buckets,
            recentSessions = primary.sessions,
            todayEvents = tertiary.todayEvents,
            goal = secondary.goal,
            effectiveDailyGoal = effectiveGoal,
            activeDetox = secondary.activeDetox,
            detoxRemainingMillis = tertiary.detoxRemainingMillis,
            detoxHistory = secondary.detoxHistory,
            todayCompletedDetoxMinutes = todayCompletedDetoxMinutes,
            isTodayDailyGoalAchieved = isTodayDailyGoalAchieved,
            isTodayDetoxCompleted = isTodayDetoxCompleted,
            isTodayDetoxGoalAchieved = isTodayDetoxGoalAchieved,
            goalAchievementPulseToken = analytics.goalAchievementPulseToken,
            streak = secondary.streak,
            activeStreakCelebration = analytics.activeStreakCelebration,
            blockRules = secondary.blockRules,
            unlockedAchievements = tertiary.achievements,
            diagnostics = tertiary.diagnostics,
            foregroundSocialState = analytics.foregroundState,
            overlayServiceRunning = tertiary.overlayRunning,
            todayDataBytes = todayDataBytes,
            todayInstagramDataBytes = todayIgDataBytes,
            todayYoutubeDataBytes = todayYtDataBytes,
            todayFacebookDataBytes = todayFbDataBytes,
            isDataUsageOsMeasured = todaySummary?.hasOsMeasuredData == true,
            gamification = gamification,
            statusMessage = tertiary.statusMessage
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = ScrollMeterUiState()
    )

    init {
        startDetoxCountdownTicker()
        observeStreakUpdatesForCelebration()
    }

    private fun observeStreakUpdatesForCelebration() {
        viewModelScope.launch {
            repository.observeStreak().collect { streak ->
                if (!hasInitializedStreakObserver) {
                    hasInitializedStreakObserver = true
                    lastObservedGoalStreak = streak.currentStreak
                    lastObservedDetoxStreak = streak.detoxCurrentStreak
                    return@collect
                }
                val prevDetox = lastObservedDetoxStreak
                val prevGoal = lastObservedGoalStreak
                lastObservedDetoxStreak = streak.detoxCurrentStreak
                lastObservedGoalStreak = streak.currentStreak

                when {
                    streak.detoxCurrentStreak > prevDetox -> {
                        _goalAchievementPulseToken.value += 1L
                        _activeStreakCelebration.value = StreakCelebrationEvent(
                            type = StreakCelebrationType.DETOX,
                            previousStreak = prevDetox,
                            newStreak = streak.detoxCurrentStreak,
                            longestStreak = streak.detoxLongestStreak,
                            isNewBest = streak.detoxCurrentStreak >= streak.detoxLongestStreak && streak.detoxCurrentStreak > 0,
                            subtitle = "Another focused detox day completed without short-form video."
                        )
                    }
                    streak.currentStreak > prevGoal -> {
                        _goalAchievementPulseToken.value += 1L
                        _activeStreakCelebration.value = StreakCelebrationEvent(
                            type = StreakCelebrationType.DAILY_GOAL,
                            previousStreak = prevGoal,
                            newStreak = streak.currentStreak,
                            longestStreak = streak.longestStreak,
                            isNewBest = streak.currentStreak >= streak.longestStreak && streak.currentStreak > 0,
                            subtitle = "Daily short-video goal achieved! Your mindful consistency is growing."
                        )
                    }
                }
            }
        }
    }

    private fun startDetoxCountdownTicker() {
        viewModelScope.launch {
            while (true) {
                val active = repository.getActiveDetox()
                val now = System.currentTimeMillis()
                if (active != null && active.isActive) {
                    val remaining = active.endTime - now
                    if (remaining <= 0L) {
                        val finished = container.endDetoxUseCase(reason = "Completed", forceCompleted = true)
                        _detoxRemainingMillis.value = 0L
                        if (finished != null) {
                            val mins = (finished.plannedDurationMillis / 60_000L).toInt().coerceAtLeast(1)
                            container.notificationManager.showDetoxCompleted(mins)
                            refreshAchievementsAndStreak()
                            postStatus("Detox session completed!")
                        }
                    } else {
                        _detoxRemainingMillis.value = remaining
                    }
                } else {
                    _detoxRemainingMillis.value = 0L
                }
                _overlayRunning.value = FloatingCounterService.isRunning
                delay(1000L)
            }
        }
    }

    fun refreshPermissions() {
        _permissions.value = permissionManager.getStatusSnapshot()
        _overlayRunning.value = FloatingCounterService.isRunning
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    fun dismissStreakCelebration() {
        _activeStreakCelebration.value = null
    }

    fun checkInDailyGoal() = viewModelScope.launch {
        val todayKey = DateTimeUtils.dayKey(System.currentTimeMillis())
        val summary = repository.recordDailyGoalCheckIn(todayKey)
        if (summary.goalAchieved) {
            _goalAchievementPulseToken.value += 1L
            refreshAchievementsAndStreak()
            postStatus("Daily goal achieved! Streak updated.")
        } else {
            postStatus("Today's count (${summary.totalVideos}) exceeds your ${summary.goal} daily limit.")
        }
    }

    fun previewStreakCelebration(type: StreakCelebrationType) {
        val currentStreak = uiState.value.streak
        val (prev, best, subtitle) = if (type == StreakCelebrationType.DETOX) {
            val p = currentStreak.detoxCurrentStreak
            val next = p + 1
            Triple(
                p,
                maxOf(currentStreak.detoxLongestStreak, next),
                "Another focused detox day completed without short-form video."
            )
        } else {
            val p = currentStreak.currentStreak
            val next = p + 1
            Triple(
                p,
                maxOf(currentStreak.longestStreak, next),
                "Daily short-video goal achieved! Your mindful consistency is growing."
            )
        }
        val nextVal = prev + 1
        _goalAchievementPulseToken.value += 1L
        _activeStreakCelebration.value = StreakCelebrationEvent(
            type = type,
            previousStreak = prev,
            newStreak = nextVal,
            longestStreak = best,
            isNewBest = nextVal >= best,
            subtitle = subtitle
        )
    }

    private fun postStatus(message: String) {
        _statusMessage.value = message
    }

    // --- Onboarding & Permissions ---
    fun completeOnboarding() = viewModelScope.launch {
        repository.settingsDataStore.setOnboardingCompleted(true)
    }

    fun openAccessibilitySettings() = permissionManager.openAccessibilitySettings()
    fun openUsageAccessSettings() = permissionManager.openUsageAccessSettings()
    fun openOverlaySettings() = permissionManager.openOverlaySettings()
    fun openNotificationSettings() = permissionManager.openAppNotificationSettings()

    // --- Manual Correction ---
    fun addManualCorrection(platform: ShortVideoPlatform, delta: Int) = viewModelScope.launch {
        if (delta == 0) return@launch
        repository.recordManualCorrection(platform = platform, delta = delta)
        refreshAchievementsAndStreak()
        val sign = if (delta > 0) "+$delta" else "$delta"
        postStatus("Recorded separate manual correction ($sign ${platform.feedLabel})")
    }

    // --- Goals ---
    fun saveGoal(
        globalGoal: Int,
        instagramGoal: Int,
        youtubeGoal: Int,
        facebookGoal: Int,
        adaptiveEnabled: Boolean,
        adaptivePaused: Boolean,
        baseline: Int,
        reductionPct: Int,
        warningThresholdPct: Int
    ) = viewModelScope.launch {
        val current = repository.getGoalSnapshot()
        val todayEpochDay = System.currentTimeMillis() / 86_400_000L
        val updated = current.copy(
            globalGoal = globalGoal.coerceAtLeast(5),
            instagramGoal = instagramGoal.coerceAtLeast(0),
            youtubeGoal = youtubeGoal.coerceAtLeast(0),
            facebookGoal = facebookGoal.coerceAtLeast(0),
            adaptiveGoalEnabled = adaptiveEnabled,
            adaptivePaused = adaptivePaused,
            baseline = baseline.coerceAtLeast(globalGoal),
            reductionPercentage = reductionPct.coerceIn(5, 25),
            adaptiveStartEpochDay = if (adaptiveEnabled && current.adaptiveStartEpochDay == 0L) {
                todayEpochDay
            } else if (!adaptiveEnabled) {
                0L
            } else {
                current.adaptiveStartEpochDay
            }
        )
        repository.saveGoal(updated)
        repository.settingsDataStore.setWarningThresholdPercent(warningThresholdPct)
        refreshAchievementsAndStreak()
        postStatus("Daily goals saved locally")
    }

    // --- Detox ---
    fun startDetox(mode: DetoxMode, durationMinutes: Int, platforms: Set<ShortVideoPlatform>) = viewModelScope.launch {
        if (platforms.isEmpty()) {
            postStatus("Select at least one platform to restrict")
            return@launch
        }
        val session = container.startDetoxUseCase(mode, durationMinutes, platforms)
        _detoxRemainingMillis.value = (session.endTime - System.currentTimeMillis()).coerceAtLeast(0L)
        postStatus("${mode.label} started for $durationMinutes min")
    }

    fun endDetoxEarly() = viewModelScope.launch {
        container.endDetoxUseCase(reason = "Ended early by user", forceCompleted = false)
        _detoxRemainingMillis.value = 0L
        postStatus("Detox session ended")
    }

    fun setDailyDetoxGoalMinutes(minutes: Int) = viewModelScope.launch {
        repository.settingsDataStore.setDailyDetoxGoalMinutes(minutes)
        postStatus("Daily detox target updated to $minutes min")
    }

    // --- Blocking Configuration ---
    fun toggleBlockRule(rule: BlockRuleEntity, enabled: Boolean) = viewModelScope.launch {
        repository.updateBlockRule(rule.copy(enabled = enabled))
    }

    fun addBlockRule(
        platform: String,
        triggerType: BlockTriggerType,
        label: String,
        startMinute: Int = 21 * 60,
        endMinute: Int = 7 * 60
    ) = viewModelScope.launch {
        repository.insertBlockRule(
            BlockRuleEntity(
                platform = platform,
                feedType = if (platform == ShortVideoPlatform.YOUTUBE.name) "SHORTS" else "REELS",
                triggerType = triggerType.name,
                scheduleStartMinute = startMinute,
                scheduleEndMinute = endMinute,
                label = label.ifBlank { triggerType.label },
                enabled = true
            )
        )
        postStatus("Block rule added")
    }

    fun deleteBlockRule(id: Long) = viewModelScope.launch {
        repository.deleteBlockRule(id)
    }

    fun setEmergencyOverrideEnabled(enabled: Boolean) = viewModelScope.launch {
        repository.settingsDataStore.setEmergencyOverrideEnabled(enabled)
    }

    // --- Optional Foreground Social Media Blocking Overlay ---
    fun setForegroundBlockerEnabled(enabled: Boolean) = viewModelScope.launch {
        refreshPermissions()
        if (enabled && !permissionManager.isAccessibilityServiceEnabled()) {
            postStatus("Enable the Accessibility Service first to detect foreground social apps")
            permissionManager.openAccessibilitySettings()
            return@launch
        }
        if (enabled && !permissionManager.canDrawOverlays()) {
            postStatus("Grant 'Display over other apps' permission to show the blocking overlay")
            permissionManager.openOverlaySettings()
            return@launch
        }
        repository.settingsDataStore.setForegroundBlockerEnabled(enabled)
        postStatus(
            if (enabled) "Anti-infinite-scroll blocking overlay enabled"
            else "Foreground blocking overlay disabled"
        )
    }

    fun setForegroundBlockerMode(mode: ForegroundBlockerMode) = viewModelScope.launch {
        repository.settingsDataStore.setForegroundBlockerMode(mode)
        postStatus("Blocking mode set to ${mode.label}")
    }

    fun setInfiniteScrollBurstThreshold(threshold: Int) = viewModelScope.launch {
        repository.settingsDataStore.setInfiniteScrollBurstThreshold(threshold)
    }

    fun setForegroundBlockerAppEnabled(app: SocialMediaApp, enabled: Boolean) = viewModelScope.launch {
        repository.settingsDataStore.setForegroundBlockerAppEnabled(app, enabled)
    }

    fun previewBlockingOverlay() = viewModelScope.launch {
        refreshPermissions()
        val ctx = getApplication<Application>()
        if (!permissionManager.canDrawOverlays()) {
            postStatus("Grant 'Display over other apps' permission to preview the blocking overlay")
            permissionManager.openOverlaySettings()
            return@launch
        }
        val state = uiState.value
        val sampleApp = state.settings.foregroundBlockerApps.firstOrNull() ?: SocialMediaApp.INSTAGRAM
        val mode = state.settings.foregroundBlockerMode
        val trigger = if (mode == ForegroundBlockerMode.ON_APP_OPEN) {
            BlockTriggerType.FOREGROUND_APP_PAUSE
        } else {
            BlockTriggerType.INFINITE_SCROLL_GUARD
        }
        val threshold = state.settings.infiniteScrollBurstThreshold
        val reason = if (mode == ForegroundBlockerMode.ON_APP_OPEN) {
            "You opened ${sampleApp.displayName}. Pause for a breath before diving into the feed."
        } else {
            "You scrolled $threshold times in ${sampleApp.displayName}. Ready to break the infinite scroll loop?"
        }
        val manager = previewBlockerManager ?: BlockerOverlayManager(
            context = ctx,
            onExitFeedRequested = { previewBlockerManager?.dismiss() },
            onExitAppRequested = { previewBlockerManager?.dismiss() },
            onEmergencyOverrideRequested = { previewBlockerManager?.dismiss() },
            onForegroundSnoozeRequested = { previewBlockerManager?.dismiss() }
        ).also { previewBlockerManager = it }

        manager.showForSocialApp(
            app = sampleApp,
            decision = BlockDecision(
                shouldBlock = true,
                triggerType = trigger,
                reasonMessage = reason,
                allowEmergencyOverride = state.settings.emergencyOverrideEnabled
            ),
            scrollBurstCount = if (mode == ForegroundBlockerMode.ON_APP_OPEN) 0 else threshold,
            todayCount = state.todaySummary?.totalVideos ?: 0,
            dailyGoal = state.effectiveDailyGoal,
            isPreview = true
        )
    }

    override fun onCleared() {
        previewBlockerManager?.destroy()
        previewBlockerManager = null
        super.onCleared()
    }

    // --- Floating Overlay & Settings ---
    fun setOverlayEnabled(enabled: Boolean) = viewModelScope.launch {
        val ctx = getApplication<Application>()
        if (enabled && !permissionManager.canDrawOverlays()) {
            postStatus("Grant 'Display over other apps' permission first")
            permissionManager.openOverlaySettings()
            return@launch
        }
        repository.settingsDataStore.setOverlayEnabled(enabled)
        if (enabled) {
            FloatingCounterService.start(ctx)
        } else {
            FloatingCounterService.stop(ctx)
        }
        delay(250L)
        _overlayRunning.value = FloatingCounterService.isRunning
    }

    fun setOverlayExpanded(expanded: Boolean) = viewModelScope.launch {
        repository.settingsDataStore.setOverlayExpandedMode(expanded)
    }

    fun setOverlayOpacity(opacity: Float) = viewModelScope.launch {
        repository.settingsDataStore.setOverlayOpacity(opacity)
    }

    fun clearOverlayTemporaryHide() = viewModelScope.launch {
        repository.settingsDataStore.setOverlayHiddenUntil(0L)
        postStatus("Floating meter visible again")
    }

    fun setOverlaySnapToEdge(snap: Boolean) = viewModelScope.launch {
        repository.settingsDataStore.setOverlaySnapToEdge(snap)
    }

    fun resetOverlayPosition() = viewModelScope.launch {
        repository.settingsDataStore.setOverlayPosition(-1, -1)
        FloatingCounterService.resetPosition(getApplication())
        postStatus("Overlay reset to safe upper-left corner")
    }

    fun setPlatformEnabled(platform: ShortVideoPlatform, enabled: Boolean) = viewModelScope.launch {
        repository.settingsDataStore.setPlatformEnabled(platform, enabled)
    }

    fun setOverlayPlatformVisible(platform: ShortVideoPlatform, visible: Boolean) = viewModelScope.launch {
        repository.settingsDataStore.setOverlayPlatformVisible(platform, visible)
    }

    fun setTrackingPaused(paused: Boolean) = viewModelScope.launch {
        repository.settingsDataStore.setTrackingPaused(paused)
        postStatus(if (paused) "Tracking paused" else "Tracking resumed")
    }

    fun setThemePreference(theme: ThemePreference) = viewModelScope.launch {
        repository.settingsDataStore.setThemePreference(theme)
    }

    fun setConfidenceThreshold(level: ConfidenceLevel) = viewModelScope.launch {
        repository.settingsDataStore.setMinConfidenceThreshold(level)
    }

    fun setDisplayName(name: String) = viewModelScope.launch {
        repository.settingsDataStore.setDisplayName(name)
    }

    fun setHideExactBreakdownOnShare(hide: Boolean) = viewModelScope.launch {
        repository.settingsDataStore.setHideExactBreakdownOnShare(hide)
    }

    fun setDataUsageTrackingEnabled(enabled: Boolean) = viewModelScope.launch {
        repository.settingsDataStore.setDataUsageTrackingEnabled(enabled)
        postStatus(
            if (enabled) "Internet data meter enabled for Reels & Shorts"
            else "Internet data meter disabled"
        )
    }

    fun setVideoQualityPreset(preset: VideoQualityPreset) = viewModelScope.launch {
        repository.settingsDataStore.setVideoQualityPreset(preset)
        postStatus("Bitrate calibration set to ${preset.label} (${preset.subtitle})")
    }

    // --- Privacy & Local Data ---
    fun clearTrackingHistory() = viewModelScope.launch {
        repository.clearTrackingHistory()
        container.eventProcessor.resetTrackingSession()
        container.diagnosticsLogger.clearLogs()
        postStatus("Tracking history cleared")
    }

    fun deleteAllData() = viewModelScope.launch {
        FloatingCounterService.stop(getApplication())
        repository.deleteAllUserData()
        container.eventProcessor.resetTrackingSession()
        container.diagnosticsLogger.clearLogs()
        postStatus("All local ScrollMeter data deleted")
    }

    fun exportHistoryViaShareSheet(context: Context) = viewModelScope.launch {
        val json = withContext(Dispatchers.IO) { repository.exportLocalHistoryJson() }
        val file = withContext(Dispatchers.IO) {
            val dir = File(context.cacheDir, "share_cards").apply { mkdirs() }
            val out = File(dir, "scrollmeter_export_${System.currentTimeMillis()}.json")
            FileOutputStream(out).use { it.write(json.toByteArray()) }
            out
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/json"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "ScrollMeter Local History Export")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        runCatching {
            context.startActivity(Intent.createChooser(intent, "Export ScrollMeter History"))
        }.onFailure {
            postStatus("Unable to open share sheet for export")
        }
    }

    // --- Social Share Card ---
    fun buildShareCardInput(
        type: ShareCardType,
        theme: ShareCardTheme
    ): GenerateShareCardUseCase.ShareCardInput {
        val state = uiState.value
        val total = state.todaySummary?.totalVideos ?: 0
        val goal = state.effectiveDailyGoal
        val ig = state.todaySummary?.instagramCount ?: 0
        val yt = state.todaySummary?.youtubeCount ?: 0
        val fb = state.todaySummary?.facebookCount ?: 0
        val baseline = state.goal.baseline.coerceAtLeast(1)
        val reductionPct = (((baseline - total).toFloat() / baseline.toFloat()) * 100f).toInt().coerceIn(0, 99)
        val latestCompletedDetoxMins = state.detoxHistory
            .firstOrNull { it.completed }
            ?.let { (it.plannedDurationMillis / 60_000L).toInt() }
            ?: state.settings.dailyDetoxGoalMinutes

        val dataSublineSuffix = if (state.settings.dataUsageTrackingEnabled && state.todayDataBytes > 0L) {
            " • Data: ${DataUsageFormatter.format(state.todayDataBytes)}"
        } else {
            ""
        }

        val (metric, headline, subline) = when (type) {
            ShareCardType.DAILY_REPORT -> Triple(
                "$total",
                "Today I watched $total short videos.",
                "Daily goal: $goal videos • Streak: ${state.streak.currentStreak} days$dataSublineSuffix"
            )
            ShareCardType.REDUCTION_ACHIEVEMENT -> Triple(
                "-$reductionPct%",
                "Reduced my scrolling by $reductionPct% vs baseline.",
                "Baseline: $baseline/day • Today: $total short videos"
            )
            ShareCardType.DETOX_ACHIEVEMENT -> Triple(
                "${latestCompletedDetoxMins}m",
                "Completed $latestCompletedDetoxMins minutes without short-form video.",
                "Reclaiming focus one detox block at a time."
            )
            ShareCardType.CHALLENGE_CARD -> Triple(
                "$total/$goal",
                "Today's goal: $goal videos. My result: $total.",
                if (total <= goal) "Goal achieved — mindful scrolling wins." else "Tracking honestly and resetting tomorrow."
            )
        }

        return GenerateShareCardUseCase.ShareCardInput(
            type = type,
            theme = theme,
            displayName = state.settings.displayName,
            headline = headline,
            primaryMetric = metric,
            subline = subline,
            footerBreakdown = "IG Reels: $ig  •  YT Shorts: $yt  •  FB Reels: $fb",
            hideBreakdown = state.settings.hideExactBreakdownOnShare
        )
    }

    fun shareCard(context: Context, cardType: ShareCardType, theme: ShareCardTheme) = viewModelScope.launch {
        val input = buildShareCardInput(cardType, theme)
        val file = withContext(Dispatchers.IO) {
            container.generateShareCardUseCase.writeShareCardToCache(context, input)
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            setType("image/png")
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, input.headline)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        runCatching {
            context.startActivity(Intent.createChooser(intent, "Share ScrollMeter Card"))
        }.onFailure {
            postStatus("No share destination available")
        }
    }

    fun saveShareCardToPictures(context: Context, type: ShareCardType, theme: ShareCardTheme) = viewModelScope.launch {
        val input = buildShareCardInput(type, theme)
        val saved = withContext(Dispatchers.IO) {
            runCatching {
                val bitmap = container.generateShareCardUseCase.renderBitmap(input)
                val filename = "ScrollMeter_${type.name.lowercase()}_${System.currentTimeMillis()}.png"
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, filename)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/ScrollMeter")
                    }
                }
                val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: return@runCatching false
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                }
                bitmap.recycle()
                true
            }.getOrDefault(false)
        }
        postStatus(if (saved) "Saved card to Pictures/ScrollMeter" else "Could not save card image")
    }

    // --- Diagnostics Lab Validation Controls ---
    fun clearDiagnosticLogs() {
        container.diagnosticsLogger.clearLogs()
    }

    fun exportDiagnosticsReport(context: Context) = viewModelScope.launch {
        val report = withContext(Dispatchers.IO) {
            container.diagnosticsLogger.exportSanitizedReport()
        }
        val file = withContext(Dispatchers.IO) {
            val dir = File(context.cacheDir, "share_cards").apply { mkdirs() }
            val out = File(dir, "scrollmeter_diagnostics_${System.currentTimeMillis()}.txt")
            FileOutputStream(out).use { it.write(report.toByteArray()) }
            out
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "ScrollMeter Sanitized Local Diagnostics Report")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        runCatching {
            context.startActivity(Intent.createChooser(intent, "Export Sanitized Debug Report"))
        }.onFailure {
            postStatus("Unable to open share sheet for diagnostics report")
        }
    }

    fun simulateLabShortVideoTransition(platform: ShortVideoPlatform) = viewModelScope.launch {
        val seq = labSequenceCounter++
        val (pkg, ids, tabs, hints) = when (platform) {
            ShortVideoPlatform.INSTAGRAM -> LabSignalSpec(
                pkg = "com.instagram.android",
                ids = setOf("clips_viewer_view_pager", "clips_video_container", "clips_ufi"),
                tabs = setOf("reels"),
                hints = setOf("vertical_pager", "clips_fullscreen")
            )
            ShortVideoPlatform.YOUTUBE -> LabSignalSpec(
                pkg = "com.google.android.youtube",
                ids = setOf("reel_watch_fragment_root", "reel_recycler", "reel_player_page_container"),
                tabs = setOf("shorts"),
                hints = setOf("vertical_pager", "shorts_fullscreen")
            )
            ShortVideoPlatform.FACEBOOK -> LabSignalSpec(
                pkg = "com.facebook.katana",
                ids = setOf("reels_viewer", "fb_shorts", "reels_pager"),
                tabs = setOf("reels"),
                hints = setOf("vertical_pager", "fb_reels_fullscreen")
            )
        }
        val counted = container.eventProcessor.processSignal(
            AccessibilitySignalSnapshot(
                packageName = pkg,
                eventType = AccessibilityEvent.TYPE_VIEW_SCROLLED,
                eventTypeName = "TYPE_VIEW_SCROLLED",
                className = "androidx.viewpager2.widget.ViewPager2",
                viewResourceIds = ids,
                selectedTabLabels = tabs,
                structuralHints = hints,
                activeContainerSignature = "",
                scrollIndex = seq,
                toIndex = seq,
                itemCount = seq + 10,
                scrollDeltaY = 480,
                videoStructuralToken = "${platform.name.lowercase()}_clip_$seq",
                timestampMillis = System.currentTimeMillis(),
                monotonicTimeMillis = SystemClock.elapsedRealtime(),
                isSimulated = true
            )
        )
        val reason = container.eventProcessor.liveState.value.lastReasonCode
        postStatus(
            when {
                counted -> "Lab test: +1 ${platform.feedLabel} counted (${reason.label})"
                reason == DecisionReasonCode.FEED_ENTRY_STABILIZING ->
                    "Lab test: entered ${platform.feedLabel} (stabilizing, 0 counted — tap again to simulate swipe)"
                else -> "Lab test: ignored (${reason.label})"
            }
        )
    }

    fun simulateLabExcludedScreen(platform: ShortVideoPlatform, scenario: String) = viewModelScope.launch {
        val (pkg, ids, hints) = when (scenario) {
            "COMMENTS" -> Triple(
                platform.packageNames.first(),
                setOf("comment_composer", "caption_sheet"),
                setOf("comments_sheet")
            )
            "LONG_FORM" -> Triple(
                "com.google.android.youtube",
                setOf("watch_while_time_bar_view", "next_gen_watch_layout"),
                setOf("long_form_player")
            )
            else -> Triple(
                "com.instagram.android",
                setOf("direct_thread", "direct_inbox"),
                setOf("direct_messages")
            )
        }
        container.eventProcessor.processSignal(
            AccessibilitySignalSnapshot(
                packageName = pkg,
                eventType = AccessibilityEvent.TYPE_VIEW_SCROLLED,
                eventTypeName = "TYPE_VIEW_SCROLLED",
                viewResourceIds = ids,
                structuralHints = hints,
                activeContainerSignature = "excluded_$scenario",
                scrollDeltaY = 300,
                timestampMillis = System.currentTimeMillis(),
                isSimulated = true
            )
        )
        postStatus("Lab exclusion tested ($scenario) — 0 videos counted")
    }

    fun simulateForegroundSocialGuard(app: SocialMediaApp) = viewModelScope.launch {
        val state = uiState.value
        val now = System.currentTimeMillis()
        val pkg = app.packageNames.first()
        val simulatedSettings = state.settings.copy(
            foregroundBlockerEnabled = true,
            foregroundBlockerApps = state.settings.foregroundBlockerApps + app,
            foregroundSnoozeUntilMillis = 0L,
            emergencyOverrideUntil = 0L
        )
        var eval = container.foregroundMonitor.onAccessibilitySignal(
            packageName = pkg,
            isWindowStateChanged = true,
            isScrollEvent = false,
            timestampMillis = now,
            settings = simulatedSettings,
            ownPackageName = getApplication<Application>().packageName
        )
        val steps = if (simulatedSettings.foregroundBlockerMode == ForegroundBlockerMode.ON_APP_OPEN) {
            0
        } else {
            simulatedSettings.infiniteScrollBurstThreshold
        }
        for (i in 1..steps) {
            eval = container.foregroundMonitor.onAccessibilitySignal(
                packageName = pkg,
                isWindowStateChanged = false,
                isScrollEvent = true,
                timestampMillis = now + i * 600L,
                settings = simulatedSettings,
                ownPackageName = getApplication<Application>().packageName
            )
        }
        postStatus(
            if (eval.blockDecision.shouldBlock) {
                "Foreground guard triggered for ${app.displayName} (${eval.scrollBurstCount} scrolls)"
            } else {
                "Detected ${app.displayName} in foreground (Feed Rules Only mode)"
            }
        )
    }

    private suspend fun refreshAchievementsAndStreak() {
        val todayKey = DateTimeUtils.dayKey(System.currentTimeMillis())
        val allSummaries = repository.getAllSummaries()
        val completedDetoxSessions = repository.getCompletedDetoxSessions()
        val streak = container.evaluateStreakUseCase.calculate(allSummaries, todayKey, completedDetoxSessions)
        repository.saveStreak(streak)
        container.evaluateAchievementUseCase(
            summaries = allSummaries,
            goal = repository.getGoalSnapshot(),
            streak = streak,
            completedDetoxCount = completedDetoxSessions.size
        )
    }

    private data class PrimaryData(
        val settings: AppSettings,
        val permissions: PermissionStatusSnapshot,
        val todaySummary: DailySummaryEntity?,
        val summaries: List<DailySummaryEntity>,
        val sessions: List<SessionEntity>
    )

    private data class SecondaryData(
        val goal: GoalEntity,
        val activeDetox: DetoxSessionEntity?,
        val detoxHistory: List<DetoxSessionEntity>,
        val streak: StreakRecordEntity,
        val blockRules: List<BlockRuleEntity>
    )

    private data class TertiaryData(
        val achievements: List<AchievementEntity>,
        val todayEvents: List<VideoEventEntity>,
        val diagnostics: DiagnosticSnapshot,
        val detoxRemainingMillis: Long,
        val overlayRunning: Boolean,
        val statusMessage: String?
    )

    private data class AnalyticsAndForegroundData(
        val interactions: List<DailyScrollInteractionEntity>,
        val buckets: List<HourlyScrollBucketEntity>,
        val foregroundState: ForegroundSocialAppState,
        val goalAchievementPulseToken: Long,
        val activeStreakCelebration: StreakCelebrationEvent?
    )

    private data class LabSignalSpec(
        val pkg: String,
        val ids: Set<String>,
        val tabs: Set<String>,
        val hints: Set<String>
    )
}
