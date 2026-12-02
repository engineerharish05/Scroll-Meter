package com.example

import android.app.Application
import com.example.data.database.ScrollMeterDatabase
import com.example.data.preferences.SettingsDataStore
import com.example.data.repository.ScrollMeterRepository
import com.example.domain.usecase.ApplyBlockRuleUseCase
import com.example.domain.usecase.CalculateDailyUsageUseCase
import com.example.domain.usecase.CalculateUsageByAppUseCase
import com.example.domain.usecase.CountVideoConsumptionUseCase
import com.example.domain.usecase.DetectShortVideoFeedUseCase
import com.example.domain.usecase.DetectVideoTransitionUseCase
import com.example.domain.usecase.EndDetoxUseCase
import com.example.domain.usecase.EvaluateAchievementUseCase
import com.example.domain.usecase.EvaluateDailyLimitUseCase
import com.example.domain.usecase.EvaluateGamificationUseCase
import com.example.domain.usecase.EvaluateStreakUseCase
import com.example.domain.usecase.GenerateShareCardUseCase
import com.example.domain.usecase.StartDetoxUseCase
import com.example.services.notification.ScrollMeterNotificationManager
import com.example.services.permissions.PermissionManager
import com.example.tracking.accessibility.AccessibilityEventProcessor
import com.example.tracking.accessibility.SocialMediaForegroundMonitor
import com.example.tracking.deduplication.EventDeduplicator
import com.example.tracking.detection.ConfidenceScorer
import com.example.tracking.detection.DetectionDiagnosticsLogger
import com.example.tracking.network.ShortVideoDataUsageTracker
import com.example.tracking.transition.TransitionDetector
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class AppContainer(application: Application) {
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val database = ScrollMeterDatabase.getInstance(application)
    val settingsDataStore = SettingsDataStore(application)
    val repository = ScrollMeterRepository(database, settingsDataStore)

    val permissionManager = PermissionManager(application)
    val notificationManager = ScrollMeterNotificationManager(application)
    val diagnosticsLogger = DetectionDiagnosticsLogger()
    val foregroundMonitor = SocialMediaForegroundMonitor()
    val dataUsageTracker = ShortVideoDataUsageTracker(application)

    val detectShortVideoFeedUseCase = DetectShortVideoFeedUseCase()
    val transitionDetector = TransitionDetector()
    val confidenceScorer = ConfidenceScorer()
    val deduplicator = EventDeduplicator()
    val detectVideoTransitionUseCase = DetectVideoTransitionUseCase(transitionDetector, confidenceScorer)
    val countVideoConsumptionUseCase = CountVideoConsumptionUseCase(repository)
    val calculateDailyUsageUseCase = CalculateDailyUsageUseCase(repository)
    val calculateUsageByAppUseCase = CalculateUsageByAppUseCase()
    val evaluateDailyLimitUseCase = EvaluateDailyLimitUseCase()
    val startDetoxUseCase = StartDetoxUseCase(repository)
    val endDetoxUseCase = EndDetoxUseCase(repository)
    val evaluateStreakUseCase = EvaluateStreakUseCase()
    val evaluateAchievementUseCase = EvaluateAchievementUseCase(repository)
    val evaluateGamificationUseCase = EvaluateGamificationUseCase()
    val applyBlockRuleUseCase = ApplyBlockRuleUseCase()
    val generateShareCardUseCase = GenerateShareCardUseCase()

    val eventProcessor = AccessibilityEventProcessor(
        repository = repository,
        detectShortVideoFeed = detectShortVideoFeedUseCase,
        detectVideoTransition = detectVideoTransitionUseCase,
        deduplicator = deduplicator,
        countVideoConsumption = countVideoConsumptionUseCase,
        evaluateDailyLimit = evaluateDailyLimitUseCase,
        evaluateStreak = evaluateStreakUseCase,
        evaluateAchievement = evaluateAchievementUseCase,
        applyBlockRule = applyBlockRuleUseCase,
        diagnosticsLogger = diagnosticsLogger,
        dataUsageTracker = dataUsageTracker
    )

    init {
        notificationManager.createChannels()
        appScope.launch {
            repository.ensureDefaultsInitialized()
        }
    }
}

class ScrollMeterApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
