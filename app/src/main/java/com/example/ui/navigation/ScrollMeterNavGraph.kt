package com.example.ui.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.SelfImprovement
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.SelfImprovement
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.domain.model.BlockTriggerType
import com.example.ui.achievements.AchievementsScreen
import com.example.ui.achievements.ShareCardPreviewScreen
import com.example.ui.components.FloatingGlassBottomNavBar
import com.example.ui.components.FullScreenStreakCelebrationOverlay
import com.example.ui.components.GlassNavTab
import com.example.ui.components.GlassmorphicAtmosphereBackdrop
import com.example.ui.dashboard.DashboardScreen
import com.example.ui.detox.DetoxScreen
import com.example.ui.diagnostics.DiagnosticsLabScreen
import com.example.ui.goals.BlockingConfigScreen
import com.example.ui.goals.GoalsScreen
import com.example.ui.onboarding.OnboardingScreen
import com.example.ui.onboarding.PermissionSetupScreen
import com.example.ui.settings.SettingsScreen
import com.example.ui.statistics.StatisticsScreen
import com.example.ui.theme.AccentPurple
import com.example.ui.theme.CalmGreen
import com.example.ui.theme.MeterAccentBlue
import com.example.ui.theme.WarningAmber
import com.example.ui.viewmodel.ScrollMeterUiState
import com.example.ui.viewmodel.ScrollMeterViewModel

object Routes {
    const val ONBOARDING = "onboarding"
    const val HOME = "home"
    const val STATS = "stats"
    const val DETOX = "detox"
    const val SETTINGS = "settings"
    const val PERMISSIONS = "permissions"
    const val GOALS = "goals"
    const val BLOCKING = "blocking"
    const val ACHIEVEMENTS = "achievements"
    const val SHARE_CARD = "share_card"
    const val DIAGNOSTICS = "diagnostics"
}

@Composable
fun ScrollMeterRoot(
    state: ScrollMeterUiState,
    viewModel: ScrollMeterViewModel
) {
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(state.statusMessage) {
        val msg = state.statusMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusMessage()
        }
    }

    if (!state.isReady) return

    val pendingPermissions = remember { mutableStateOf(false) }

    if (!state.settings.onboardingCompleted) {
        val navController = rememberNavController()
        GlassmorphicAtmosphereBackdrop {
            NavHost(navController = navController, startDestination = Routes.ONBOARDING) {
                composable(Routes.ONBOARDING) {
                    OnboardingScreen(
                        onFinished = {
                            pendingPermissions.value = false
                            viewModel.completeOnboarding()
                        },
                        onSetupPermissions = {
                            pendingPermissions.value = true
                            viewModel.completeOnboarding()
                        }
                    )
                }
            }
        }
        return
    }

    val navController = rememberNavController()
    LaunchedEffect(pendingPermissions.value) {
        if (pendingPermissions.value) {
            pendingPermissions.value = false
            navController.navigate(Routes.PERMISSIONS)
        }
    }
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: Routes.HOME

    val bottomTabs = remember {
        listOf(
            GlassNavTab(Routes.HOME, "Home", Icons.Filled.Home, Icons.Outlined.Home, MeterAccentBlue, "tab_home"),
            GlassNavTab(Routes.STATS, "Stats", Icons.Filled.BarChart, Icons.Outlined.BarChart, AccentPurple, "tab_stats"),
            GlassNavTab(Routes.DETOX, "Detox", Icons.Filled.SelfImprovement, Icons.Outlined.SelfImprovement, CalmGreen, "tab_detox"),
            GlassNavTab(Routes.SETTINGS, "Settings", Icons.Filled.Settings, Icons.Outlined.Settings, WarningAmber, "tab_settings")
        )
    }
    val showBottomBar = currentRoute in bottomTabs.map { it.route }

    GlassmorphicAtmosphereBackdrop {
        Box(modifier = Modifier.fillMaxSize()) {
            Scaffold(
                containerColor = Color.Transparent,
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                snackbarHost = { SnackbarHost(snackbarHostState) },
                bottomBar = {
                    if (showBottomBar) {
                        FloatingGlassBottomNavBar(
                            tabs = bottomTabs,
                            currentRoute = currentRoute,
                            onSelectRoute = { route ->
                                navController.navigate(route) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            }
                        )
                    }
                }
            ) { innerPadding ->
                NavHost(
                    navController = navController,
                    startDestination = Routes.HOME,
                    modifier = Modifier.padding(innerPadding)
                ) {
                    composable(Routes.HOME) {
                        DashboardScreen(
                            state = state,
                            onOpenPermissions = { navController.navigate(Routes.PERMISSIONS) },
                            onOpenGoals = { navController.navigate(Routes.GOALS) },
                            onOpenBlocking = { navController.navigate(Routes.BLOCKING) },
                            onOpenAchievements = { navController.navigate(Routes.ACHIEVEMENTS) },
                            onOpenShareCard = { navController.navigate(Routes.SHARE_CARD) },
                            onOpenDiagnostics = { navController.navigate(Routes.DIAGNOSTICS) },
                            onOpenDetoxTab = { navController.navigate(Routes.DETOX) },
                            onToggleOverlay = viewModel::setOverlayEnabled,
                            onToggleDataUsageTracking = viewModel::setDataUsageTrackingEnabled,
                            onClaimDailyGoal = viewModel::checkInDailyGoal
                        )
                    }

                    composable(Routes.STATS) {
                        StatisticsScreen(state = state)
                    }

                    composable(Routes.DETOX) {
                        DetoxScreen(
                            state = state,
                            onStartDetox = viewModel::startDetox,
                            onEndDetoxEarly = viewModel::endDetoxEarly,
                            onSetDailyDetoxGoal = viewModel::setDailyDetoxGoalMinutes,
                            onToggleScheduleRule = viewModel::toggleBlockRule,
                            onAddScheduleRule = { label, startMin, endMin ->
                                viewModel.addBlockRule(
                                    platform = "ALL",
                                    triggerType = BlockTriggerType.SCHEDULED_BLOCK,
                                    label = label,
                                    startMinute = startMin,
                                    endMinute = endMin
                                )
                            }
                        )
                    }

                    composable(Routes.SETTINGS) {
                        SettingsScreen(
                            state = state,
                            onToggleTrackingPaused = viewModel::setTrackingPaused,
                            onTogglePlatform = viewModel::setPlatformEnabled,
                            onToggleOverlayEnabled = viewModel::setOverlayEnabled,
                            onToggleOverlayExpanded = viewModel::setOverlayExpanded,
                            onOverlayOpacityChange = viewModel::setOverlayOpacity,
                            onToggleOverlaySnapToEdge = viewModel::setOverlaySnapToEdge,
                            onResetOverlayPosition = viewModel::resetOverlayPosition,
                            onToggleOverlayPlatform = viewModel::setOverlayPlatformVisible,
                            onUnhideOverlay = viewModel::clearOverlayTemporaryHide,
                            onToggleDataUsageTracking = viewModel::setDataUsageTrackingEnabled,
                            onVideoQualityPresetChange = viewModel::setVideoQualityPreset,
                            onThemeChange = viewModel::setThemePreference,
                            onOpenPermissions = { navController.navigate(Routes.PERMISSIONS) },
                            onOpenGoals = { navController.navigate(Routes.GOALS) },
                            onOpenBlocking = { navController.navigate(Routes.BLOCKING) },
                            onOpenAchievements = { navController.navigate(Routes.ACHIEVEMENTS) },
                            onOpenShareCard = { navController.navigate(Routes.SHARE_CARD) },
                            onOpenDiagnostics = { navController.navigate(Routes.DIAGNOSTICS) },
                            onExportHistory = viewModel::exportHistoryViaShareSheet,
                            onClearHistory = viewModel::clearTrackingHistory,
                            onDeleteAllData = viewModel::deleteAllData
                        )
                    }

                    composable(Routes.PERMISSIONS) {
                        PermissionSetupScreen(
                            permissions = state.permissions,
                            onOpenAccessibility = viewModel::openAccessibilitySettings,
                            onOpenUsageAccess = viewModel::openUsageAccessSettings,
                            onOpenOverlay = viewModel::openOverlaySettings,
                            onRefreshPermissions = viewModel::refreshPermissions,
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable(Routes.GOALS) {
                        GoalsScreen(
                            state = state,
                            onSaveGoal = viewModel::saveGoal,
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable(Routes.BLOCKING) {
                        BlockingConfigScreen(
                            state = state,
                            onToggleRule = viewModel::toggleBlockRule,
                            onAddManualBlock = { platform ->
                                viewModel.addBlockRule(
                                    platform = platform.name,
                                    triggerType = BlockTriggerType.MANUAL_BLOCK,
                                    label = "Manual lock: ${platform.feedLabel}"
                                )
                            },
                            onDeleteRule = viewModel::deleteBlockRule,
                            onToggleEmergencyOverride = viewModel::setEmergencyOverrideEnabled,
                            onToggleForegroundBlocker = viewModel::setForegroundBlockerEnabled,
                            onForegroundBlockerModeChange = viewModel::setForegroundBlockerMode,
                            onBurstThresholdChange = viewModel::setInfiniteScrollBurstThreshold,
                            onToggleForegroundApp = viewModel::setForegroundBlockerAppEnabled,
                            onPreviewBlockingOverlay = viewModel::previewBlockingOverlay,
                            onOpenAccessibilitySettings = viewModel::openAccessibilitySettings,
                            onOpenOverlaySettings = viewModel::openOverlaySettings,
                            onRefreshPermissions = viewModel::refreshPermissions,
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable(Routes.ACHIEVEMENTS) {
                        AchievementsScreen(
                            state = state,
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable(Routes.SHARE_CARD) {
                        ShareCardPreviewScreen(
                            state = state,
                            buildCardInput = viewModel::buildShareCardInput,
                            onDisplayNameChange = viewModel::setDisplayName,
                            onHideBreakdownChange = viewModel::setHideExactBreakdownOnShare,
                            onShareCard = viewModel::shareCard,
                            onSaveCard = viewModel::saveShareCardToPictures,
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable(Routes.DIAGNOSTICS) {
                        DiagnosticsLabScreen(
                            state = state,
                            onConfidenceThresholdChange = viewModel::setConfidenceThreshold,
                            onSimulateTransition = viewModel::simulateLabShortVideoTransition,
                            onSimulateExclusion = viewModel::simulateLabExcludedScreen,
                            onSimulateForegroundGuard = viewModel::simulateForegroundSocialGuard,
                            onPreviewStreakCelebration = viewModel::previewStreakCelebration,
                            onExportDiagnosticsReport = viewModel::exportDiagnosticsReport,
                            onClearLogs = viewModel::clearDiagnosticLogs,
                            onOpenPermissions = { navController.navigate(Routes.PERMISSIONS) },
                            onBack = { navController.popBackStack() }
                        )
                    }
                }
            }

            FullScreenStreakCelebrationOverlay(
                event = state.activeStreakCelebration,
                onDismiss = viewModel::dismissStreakCelebration
            )
        }
    }
}
