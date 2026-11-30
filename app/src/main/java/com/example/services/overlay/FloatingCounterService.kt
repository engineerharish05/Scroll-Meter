package com.example.services.overlay

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.ScrollMeterApp
import com.example.domain.model.AppSettings
import com.example.domain.model.DetoxMode
import com.example.domain.model.OverlayMode
import com.example.domain.model.ShortVideoPlatform
import com.example.services.notification.ScrollMeterNotificationManager
import com.example.tracking.network.ShortVideoDataUsageCalculator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Service-based UI host for the non-intrusive floating scroll counter overlay.
 * Runs as an Android 14+/15/16 compliant specialUse foreground service, observes
 * live Accessibility/Room scroll counts + active detox countdowns, and delegates
 * rendering and touch/drag geometry to FloatingCounterOverlayController.
 */
class FloatingCounterService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var overlayController: FloatingCounterOverlayController? = null
    private var observerJob: Job? = null
    private var tickerJob: Job? = null
    private val secondTick = MutableStateFlow(System.currentTimeMillis())

    companion object {
        const val ACTION_START = "com.example.action.OVERLAY_START"
        const val ACTION_STOP = "com.example.action.OVERLAY_STOP"
        const val ACTION_SYNC = "com.example.action.OVERLAY_SYNC"
        const val ACTION_HIDE_10M = "com.example.action.OVERLAY_HIDE_10M"
        const val ACTION_RESET_POS = "com.example.action.OVERLAY_RESET_POS"

        @Volatile
        var isRunning: Boolean = false
            private set

        fun start(context: Context) {
            if (!Settings.canDrawOverlays(context)) return
            val intent = Intent(context, FloatingCounterService::class.java).apply {
                action = ACTION_START
            }
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    ContextCompat.startForegroundService(context, intent)
                } else {
                    context.startService(intent)
                }
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, FloatingCounterService::class.java).apply {
                action = ACTION_STOP
            }
            runCatching { context.stopService(intent) }
        }

        fun syncIfRunning(context: Context) {
            if (!Settings.canDrawOverlays(context)) return
            if (!isRunning) {
                start(context)
                return
            }
            val intent = Intent(context, FloatingCounterService::class.java).apply {
                action = ACTION_SYNC
            }
            runCatching { context.startService(intent) }
        }

        fun resetPosition(context: Context) {
            if (!isRunning) return
            val intent = Intent(context, FloatingCounterService::class.java).apply {
                action = ACTION_RESET_POS
            }
            runCatching { context.startService(intent) }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val container = (application as ScrollMeterApp).container

        when (intent?.action) {
            ACTION_STOP -> {
                serviceScope.launch {
                    container.repository.settingsDataStore.setOverlayEnabled(false)
                    stopSelf()
                }
                return START_NOT_STICKY
            }
            ACTION_HIDE_10M -> {
                serviceScope.launch {
                    val hideUntil = System.currentTimeMillis() + 10 * 60_000L
                    container.repository.settingsDataStore.setOverlayHiddenUntil(hideUntil)
                }
                return START_STICKY
            }
            ACTION_RESET_POS -> {
                overlayController?.resetToSafePosition()
                return START_STICKY
            }
        }

        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return START_NOT_STICKY
        }

        val live = container.eventProcessor.liveState.value
        val notification = container.notificationManager.buildOverlayForegroundNotification(
            todayTotal = live.todayTotal,
            goal = live.dailyGoal,
            statusText = "Non-intrusive floating counter active"
        )

        val foregroundStarted = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(
                    ScrollMeterNotificationManager.NOTIFICATION_ID_OVERLAY,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                )
            } else {
                startForeground(ScrollMeterNotificationManager.NOTIFICATION_ID_OVERLAY, notification)
            }
            true
        }.getOrDefault(false)

        if (!foregroundStarted) {
            stopSelf()
            return START_NOT_STICKY
        }

        isRunning = true

        if (overlayController == null) {
            initOverlayController()
            startLiveObservation()
            startDetoxTicker()
        }

        return START_STICKY
    }

    private fun initOverlayController() {
        val container = (application as ScrollMeterApp).container
        val controller = FloatingCounterOverlayController(
            context = this,
            onPositionSettled = { x, y ->
                serviceScope.launch {
                    container.repository.settingsDataStore.setOverlayPosition(x, y)
                }
            },
            onSingleTap = {
                serviceScope.launch {
                    val current = container.repository.settingsFlow.first()
                    container.repository.settingsDataStore.setOverlayExpandedMode(!current.overlayExpandedMode)
                }
            },
            onOpenDashboard = {
                val openApp = Intent(this, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                }
                runCatching { startActivity(openApp) }
            },
            onStartQuickDetox = {
                serviceScope.launch {
                    container.startDetoxUseCase(
                        mode = DetoxMode.QUICK,
                        durationMinutes = 15,
                        platforms = ShortVideoPlatform.entries.toSet()
                    )
                }
            },
            onHideTemporarily = {
                serviceScope.launch {
                    val hideUntil = System.currentTimeMillis() + 10 * 60_000L
                    container.repository.settingsDataStore.setOverlayHiddenUntil(hideUntil)
                }
            },
            onToggleExpanded = {
                serviceScope.launch {
                    val current = container.repository.settingsFlow.first()
                    container.repository.settingsDataStore.setOverlayExpandedMode(!current.overlayExpandedMode)
                }
            }
        )
        overlayController = controller

        serviceScope.launch {
            val initialSettings = container.repository.settingsFlow.first()
            val attached = controller.attach(
                savedX = initialSettings.overlayPosX,
                savedY = initialSettings.overlayPosY,
                snapToEdge = initialSettings.overlaySnapToEdge
            )
            if (!attached) {
                stopSelf()
            }
        }
    }

    private fun startLiveObservation() {
        val container = (application as ScrollMeterApp).container
        observerJob?.cancel()
        observerJob = serviceScope.launch {
            val coreFlow = combine(
                container.eventProcessor.liveState,
                container.repository.observeTodaySummary(),
                container.repository.observeGoal(),
                container.repository.observeActiveDetox(),
                container.repository.settingsFlow
            ) { live, today, goal, detox, settings ->
                OverlaySourceData(
                    total = today?.totalVideos ?: live.todayTotal,
                    todayDataBytes = if (today != null) {
                        ShortVideoDataUsageCalculator.resolveSummaryTotalBytes(today, settings.videoQualityPreset)
                    } else {
                        live.todayDataBytes
                    },
                    goal = goal.globalGoal,
                    isBlocked = live.blockDecision.shouldBlock || live.overlayMode == OverlayMode.BLOCKED,
                    foregroundPlatform = live.foregroundPlatform,
                    detoxEndTime = if (detox != null && detox.isActive) detox.endTime else 0L,
                    settings = settings
                )
            }

            combine(coreFlow, secondTick) { data, now ->
                data to now
            }.collect { (data, now) ->
                if (!Settings.canDrawOverlays(this@FloatingCounterService) || !data.settings.overlayEnabled) {
                    stopSelf()
                    return@collect
                }

                val isTemporarilyHidden = data.settings.overlayTemporarilyHiddenUntil > now
                val platformAllowed = data.foregroundPlatform == null ||
                    data.foregroundPlatform in data.settings.overlayVisiblePlatforms
                val detoxRemaining = (data.detoxEndTime - now).coerceAtLeast(0L)

                val effectiveMode = OverlayGeometry.resolveOverlayMode(
                    isBlocked = data.isBlocked,
                    detoxRemainingMillis = detoxRemaining,
                    todayTotal = data.total,
                    dailyGoal = data.goal,
                    warningThresholdPercent = data.settings.warningThresholdPercent,
                    expanded = data.settings.overlayExpandedMode
                )

                overlayController?.updateState(
                    renderState = FloatingCounterRenderState(
                        todayTotal = data.total,
                        dailyGoal = data.goal,
                        mode = effectiveMode,
                        expanded = data.settings.overlayExpandedMode,
                        foregroundPlatform = data.foregroundPlatform,
                        detoxRemainingMillis = detoxRemaining,
                        opacity = data.settings.overlayOpacity,
                        showDataUsage = data.settings.dataUsageTrackingEnabled,
                        todayDataBytes = data.todayDataBytes
                    ),
                    visible = !isTemporarilyHidden && platformAllowed,
                    snapToEdge = data.settings.overlaySnapToEdge
                )
            }
        }
    }

    private fun startDetoxTicker() {
        tickerJob?.cancel()
        tickerJob = serviceScope.launch {
            while (true) {
                delay(1000L)
                secondTick.value = System.currentTimeMillis()
            }
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        overlayController?.onConfigurationChanged()
    }

    override fun onDestroy() {
        isRunning = false
        observerJob?.cancel()
        tickerJob?.cancel()
        overlayController?.detach()
        overlayController = null
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private data class OverlaySourceData(
        val total: Int,
        val todayDataBytes: Long,
        val goal: Int,
        val isBlocked: Boolean,
        val foregroundPlatform: ShortVideoPlatform?,
        val detoxEndTime: Long,
        val settings: AppSettings
    )
}
