package com.example.ui.dashboard

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.DataUsage
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.SelfImprovement
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.database.entity.SessionEntity
import com.example.domain.model.ShortVideoPlatform
import com.example.domain.model.VideoQualityPreset
import com.example.tracking.network.DataUsageFormatter
import com.example.tracking.network.ShortVideoDataUsageCalculator
import com.example.ui.components.GoalAchievedAnimationBadge
import com.example.ui.components.SeparateStreakWidgetsRow
import com.example.ui.theme.AccentPurple
import com.example.ui.theme.CalmGreen
import com.example.ui.theme.FacebookAccent
import com.example.ui.theme.InstagramAccent
import com.example.ui.theme.MeterAccentBlue
import com.example.ui.theme.RestrictedCoral
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.YouTubeAccent
import com.example.ui.viewmodel.ScrollMeterUiState
import com.example.utils.DateTimeUtils

@Composable
fun DashboardScreen(
    state: ScrollMeterUiState,
    onOpenPermissions: () -> Unit,
    onOpenGoals: () -> Unit,
    onOpenBlocking: () -> Unit,
    onOpenAchievements: () -> Unit,
    onOpenShareCard: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    onOpenDetoxTab: () -> Unit,
    onToggleOverlay: (Boolean) -> Unit,
    onToggleDataUsageTracking: (Boolean) -> Unit,
    onClaimDailyGoal: () -> Unit,
    modifier: Modifier = Modifier
) {
    val todayTotal = state.todaySummary?.totalVideos ?: 0
    val goal = state.effectiveDailyGoal.coerceAtLeast(1)
    val igCount = state.todaySummary?.instagramCount ?: 0
    val ytCount = state.todaySummary?.youtubeCount ?: 0
    val fbCount = state.todaySummary?.facebookCount ?: 0
    val estSeconds = state.todaySummary?.estimatedDurationSeconds ?: 0L
    val deltaYesterday = todayTotal - state.yesterdayTotal
    val progress = (todayTotal.toFloat() / goal.toFloat()).coerceIn(0f, 1f)
    val hasAnyData = todayTotal > 0 || state.recentSessions.isNotEmpty() || state.recentSummaries.isNotEmpty()

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Image(
                            painter = painterResource(id = R.drawable.app_logo),
                            contentDescription = "ScrollMeter logo",
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .border(
                                    width = 1.dp,
                                    color = MaterialTheme.colorScheme.outlineVariant,
                                    shape = RoundedCornerShape(10.dp)
                                )
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "ScrollMeter",
                                style = MaterialTheme.typography.headlineMedium
                            )
                            Text(
                                text = when {
                                    state.settings.trackingPaused -> "Tracking paused"
                                    state.permissions.accessibilityServiceRunning -> "Accessibility Guard connected"
                                    state.permissions.accessibilityEnabled -> "Accessibility Service enabled"
                                    else -> "Accessibility check: disabled"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (state.permissions.accessibilityEnabled && !state.settings.trackingPaused) {
                                    CalmGreen
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        IconButton(
                            onClick = onOpenShareCard,
                            modifier = Modifier.testTag("dashboard_share_btn")
                        ) {
                            Icon(
                                Icons.Filled.Share,
                                contentDescription = "Share progress card",
                                tint = AccentPurple
                            )
                        }
                        IconButton(
                            onClick = onOpenDiagnostics,
                            modifier = Modifier.testTag("dashboard_diagnostics_btn")
                        ) {
                            Icon(
                                Icons.Filled.BugReport,
                                contentDescription = "Open Detection Diagnostics Lab",
                                tint = MeterAccentBlue
                            )
                        }
                    }
                }
            }

            // Active Detox Banner (if running)
            if (state.activeDetox != null && state.detoxRemainingMillis > 0L) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onOpenDetoxTab)
                            .testTag("dashboard_active_detox_banner")
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Icon(
                                    Icons.Filled.SelfImprovement,
                                    contentDescription = "Active Detox",
                                    tint = CalmGreen
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Text("Detox Session Active", style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        "Short-video feeds paused • Tap to manage",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onTertiaryContainer
                                    )
                                }
                            }
                            Text(
                                text = DateTimeUtils.formatCountdown(state.detoxRemainingMillis),
                                style = MaterialTheme.typography.titleLarge,
                                fontFamily = MaterialTheme.typography.displayLarge.fontFamily,
                                color = CalmGreen
                            )
                        }
                    }
                }
            }

            // Permission setup callout when Accessibility or Overlay is not granted
            if (!state.permissions.allCoreGranted) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Filled.Security,
                                    contentDescription = "Permissions",
                                    tint = MeterAccentBlue
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = "Activate Automatic Counting",
                                    style = MaterialTheme.typography.titleMedium
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Grant the scoped Accessibility Detector to count Instagram Reels, YouTube Shorts, and Facebook Reels locally. No private content is ever collected.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Button(
                                    onClick = onOpenPermissions,
                                    modifier = Modifier.testTag("dashboard_setup_permissions_btn")
                                ) {
                                    Text("Setup Permissions")
                                }
                                OutlinedButton(
                                    onClick = onOpenDiagnostics,
                                    modifier = Modifier.testTag("dashboard_open_lab_btn")
                                ) {
                                    Text("Diagnostics Lab")
                                }
                            }
                        }
                    }
                }
            }

            // Hero Daily Counter Gauge Card with smooth Goal Achieved animation
            item {
                HeroCounterCard(
                    todayTotal = todayTotal,
                    goal = goal,
                    progress = progress,
                    estSeconds = estSeconds,
                    deltaYesterday = deltaYesterday,
                    hasYesterdayData = state.yesterdayTotal > 0,
                    correctionTotal = state.todaySummary?.correctionTotal ?: 0,
                    isTodayGoalAchieved = state.isTodayDailyGoalAchieved,
                    goalAchievementPulseToken = state.goalAchievementPulseToken,
                    showDataUsage = state.settings.dataUsageTrackingEnabled,
                    todayDataBytes = state.todayDataBytes,
                    isDataUsageOsMeasured = state.isDataUsageOsMeasured
                )
            }

            // Separate Streak Count Widgets (Daily Goal Achievement & Detox)
            item {
                SeparateStreakWidgetsRow(
                    goalCurrentStreak = state.streak.currentStreak,
                    goalLongestStreak = state.streak.longestStreak,
                    isTodayGoalAchieved = state.isTodayDailyGoalAchieved,
                    canClaimTodayGoal = todayTotal <= goal && !state.isTodayDailyGoalAchieved,
                    isOverDailyGoal = todayTotal > goal,
                    goalAchievementPulseToken = state.goalAchievementPulseToken,
                    detoxCurrentStreak = state.streak.detoxCurrentStreak,
                    detoxLongestStreak = state.streak.detoxLongestStreak,
                    todayCompletedDetoxMinutes = state.todayCompletedDetoxMinutes,
                    dailyDetoxGoalMinutes = state.settings.dailyDetoxGoalMinutes,
                    isTodayDetoxCompleted = state.isTodayDetoxCompleted,
                    onClaimDailyGoal = onClaimDailyGoal,
                    onOpenGoalStreak = onOpenAchievements,
                    onOpenDetoxStreak = onOpenDetoxTab
                )
            }

            // Floating Counter Service Quick Toggle & Live Pill Preview
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Floating Scroll Meter",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = if (state.overlayServiceRunning) {
                                    "Live overlay active over other apps • Drag to dock"
                                } else if (!state.permissions.overlayGranted) {
                                    "Requires 'Display over other apps' permission"
                                } else {
                                    "Non-intrusive floating pill showing live scroll count"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (state.overlayServiceRunning) CalmGreen else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        androidx.compose.material3.Switch(
                            checked = state.settings.overlayEnabled && state.overlayServiceRunning,
                            onCheckedChange = onToggleOverlay,
                            modifier = Modifier.testTag("dashboard_overlay_switch")
                        )
                    }
                }
            }

            // Optional Internet Data Meter Quick Toggle
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(AccentPurple.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.DataUsage,
                                    contentDescription = "Internet data meter",
                                    tint = AccentPurple,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = "Internet Data Meter",
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Surface(
                                        color = MaterialTheme.colorScheme.surfaceVariant,
                                        shape = RoundedCornerShape(999.dp)
                                    ) {
                                        Text(
                                            text = "Optional",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = if (state.settings.dataUsageTrackingEnabled) {
                                        val sourceTag = if (state.isDataUsageOsMeasured) {
                                            "OS Measured"
                                        } else {
                                            "${state.settings.videoQualityPreset.label} Est."
                                        }
                                        "${DataUsageFormatter.format(state.todayDataBytes)} used today • $sourceTag"
                                    } else {
                                        "Measure internet consumed by Reels & Shorts alongside counts"
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (state.settings.dataUsageTrackingEnabled) {
                                        AccentPurple
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        androidx.compose.material3.Switch(
                            checked = state.settings.dataUsageTrackingEnabled,
                            onCheckedChange = onToggleDataUsageTracking,
                            modifier = Modifier.testTag("dashboard_data_usage_switch")
                        )
                    }
                }
            }

            // Honest empty state when zero tracking data exists
            if (!hasAnyData) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "Your scroll journey starts today.",
                                style = MaterialTheme.typography.titleLarge
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "ScrollMeter never fabricates sample numbers. Once you watch Reels or Shorts with the Feed Detector enabled—or run a validation check in the Diagnostics Lab—your real stats will appear here.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Per-App Breakdown
            item {
                Text(
                    text = "Today by Platform",
                    style = MaterialTheme.typography.titleMedium
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    PlatformMetricCard(
                        title = "IG Reels",
                        count = igCount,
                        limit = state.goal.instagramGoal,
                        accent = InstagramAccent,
                        showDataUsage = state.settings.dataUsageTrackingEnabled,
                        dataBytes = state.todayInstagramDataBytes,
                        modifier = Modifier.weight(1f)
                    )
                    PlatformMetricCard(
                        title = "YT Shorts",
                        count = ytCount,
                        limit = state.goal.youtubeGoal,
                        accent = YouTubeAccent,
                        showDataUsage = state.settings.dataUsageTrackingEnabled,
                        dataBytes = state.todayYoutubeDataBytes,
                        modifier = Modifier.weight(1f)
                    )
                    PlatformMetricCard(
                        title = "FB Reels",
                        count = fbCount,
                        limit = state.goal.facebookGoal,
                        accent = FacebookAccent,
                        showDataUsage = state.settings.dataUsageTrackingEnabled,
                        dataBytes = state.todayFacebookDataBytes,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Quick Actions Grid
            item {
                Text(
                    text = "Wellbeing Controls",
                    style = MaterialTheme.typography.titleMedium
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    QuickActionTile(
                        icon = Icons.Filled.Flag,
                        iconTint = MeterAccentBlue,
                        title = "Daily Goals",
                        subtitle = "$goal/day limit",
                        tag = "dashboard_goals_tile",
                        onClick = onOpenGoals,
                        modifier = Modifier.weight(1f)
                    )
                    QuickActionTile(
                        icon = Icons.Filled.Shield,
                        iconTint = CalmGreen,
                        title = "Social Guard",
                        subtitle = if (state.settings.foregroundBlockerEnabled) {
                            "Overlay ON • ${state.settings.foregroundBlockerApps.size} apps"
                        } else {
                            "${state.blockRules.count { it.enabled }} rules on"
                        },
                        tag = "dashboard_blocking_tile",
                        onClick = onOpenBlocking,
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    QuickActionTile(
                        icon = Icons.Filled.EmojiEvents,
                        iconTint = WarningAmber,
                        title = "Streaks & Badges",
                        subtitle = "${state.unlockedAchievements.size}/10 unlocked",
                        tag = "dashboard_achievements_tile",
                        onClick = onOpenAchievements,
                        modifier = Modifier.weight(1f)
                    )
                    QuickActionTile(
                        icon = Icons.Filled.Share,
                        iconTint = AccentPurple,
                        title = "Share Card",
                        subtitle = "Local image",
                        tag = "dashboard_share_tile",
                        onClick = onOpenShareCard,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Recent Sessions
            item {
                Text(
                    text = "Recent Sessions",
                    style = MaterialTheme.typography.titleMedium
                )
            }

            if (state.recentSessions.isEmpty()) {
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "No short-video sessions recorded yet.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            } else {
                items(state.recentSessions.take(6), key = { it.id }) { session ->
                    SessionRowCard(
                        session = session,
                        showDataUsage = state.settings.dataUsageTrackingEnabled,
                        qualityPreset = state.settings.videoQualityPreset
                    )
                }
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun HeroCounterCard(
    todayTotal: Int,
    goal: Int,
    progress: Float,
    estSeconds: Long,
    deltaYesterday: Int,
    hasYesterdayData: Boolean,
    correctionTotal: Int,
    isTodayGoalAchieved: Boolean,
    goalAchievementPulseToken: Long,
    showDataUsage: Boolean,
    todayDataBytes: Long,
    isDataUsageOsMeasured: Boolean
) {
    val targetArcColor = when {
        todayTotal > goal -> RestrictedCoral
        isTodayGoalAchieved -> CalmGreen
        progress >= 0.8f -> WarningAmber
        else -> MeterAccentBlue
    }
    val arcColor by animateColorAsState(
        targetValue = targetArcColor,
        animationSpec = tween(durationMillis = 420),
        label = "hero_arc_color"
    )
    val animatedProgress by animateFloatAsState(
        targetValue = progress,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioLowBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "hero_arc_progress"
    )
    val goalPulseRing = remember { Animatable(0f) }
    LaunchedEffect(isTodayGoalAchieved, goalAchievementPulseToken) {
        if (isTodayGoalAchieved) {
            goalPulseRing.snapTo(0f)
            goalPulseRing.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 900, easing = FastOutSlowInEasing)
            )
        }
    }
    val trackColor = MaterialTheme.colorScheme.outlineVariant

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(22.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier.size(190.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val strokeWidth = 14.dp.toPx()
                    val diameter = size.minDimension - strokeWidth
                    val topLeft = Offset((size.width - diameter) / 2f, (size.height - diameter) / 2f)
                    val arcSize = Size(diameter, diameter)

                    // Subtle expanding celebration ripple ring when goal is achieved (flat solid stroke)
                    if (isTodayGoalAchieved && goalPulseRing.value in 0.01f..0.99f) {
                        val pulseRadius = (diameter / 2f) * (0.92f + goalPulseRing.value * 0.16f)
                        drawCircle(
                            color = CalmGreen.copy(alpha = (1f - goalPulseRing.value) * 0.5f),
                            radius = pulseRadius,
                            center = Offset(size.width / 2f, size.height / 2f),
                            style = Stroke(width = 3.dp.toPx())
                        )
                    }

                    drawArc(
                        color = trackColor,
                        startAngle = 140f,
                        sweepAngle = 260f,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                    )
                    drawArc(
                        color = arcColor,
                        startAngle = 140f,
                        sweepAngle = 260f * animatedProgress,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                    )
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "$todayTotal",
                        style = MaterialTheme.typography.displayLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.testTag("dashboard_today_count")
                    )
                    Text(
                        text = "of $goal daily goal",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (correctionTotal != 0) {
                        Text(
                            text = "incl. ${if (correctionTotal > 0) "+$correctionTotal" else "$correctionTotal"} manual",
                            style = MaterialTheme.typography.labelSmall,
                            color = MeterAccentBlue
                        )
                    }
                    if (showDataUsage) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.testTag("dashboard_hero_data_usage")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.DataUsage,
                                contentDescription = "Internet consumed today",
                                tint = AccentPurple,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = DataUsageFormatter.format(todayDataBytes),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = AccentPurple
                            )
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = showDataUsage,
                enter = fadeIn(tween(220)) + expandVertically(),
                exit = fadeOut(tween(180)) + shrinkVertically()
            ) {
                Surface(
                    color = AccentPurple.copy(alpha = 0.12f),
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier
                        .padding(top = 6.dp)
                        .testTag("dashboard_hero_data_pill")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DataUsage,
                            contentDescription = "Internet data consumed",
                            tint = AccentPurple,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Internet Used: ${DataUsageFormatter.format(todayDataBytes)} • ${if (isDataUsageOsMeasured) "Measured" else "Est."}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = AccentPurple
                        )
                    }
                }
            }

            AnimatedVisibility(
                visible = isTodayGoalAchieved,
                enter = fadeIn(tween(260)) + expandVertically(
                    animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy)
                ),
                exit = fadeOut(tween(180)) + shrinkVertically()
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Spacer(modifier = Modifier.height(6.dp))
                    GoalAchievedAnimationBadge(
                        label = "Daily Goal Achieved",
                        pulseToken = goalAchievementPulseToken,
                        modifier = Modifier.testTag("dashboard_goal_achieved_badge")
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                StatMiniPill(
                    icon = Icons.Filled.Timer,
                    iconTint = MeterAccentBlue,
                    label = "Est. Time",
                    value = DateTimeUtils.formatDurationShort(estSeconds)
                )
                StatMiniPill(
                    icon = Icons.Filled.LocalFireDepartment,
                    iconTint = when {
                        todayTotal > goal -> RestrictedCoral
                        isTodayGoalAchieved -> CalmGreen
                        else -> WarningAmber
                    },
                    label = "Goal Status",
                    value = when {
                        todayTotal > goal -> "Over Limit"
                        isTodayGoalAchieved -> "Achieved"
                        else -> "On Track"
                    }
                )
                StatMiniPill(
                    icon = Icons.Filled.Flag,
                    iconTint = if (!hasYesterdayData || deltaYesterday <= 0) CalmGreen else RestrictedCoral,
                    label = "vs Yesterday",
                    value = if (!hasYesterdayData) "—" else if (deltaYesterday > 0) "+$deltaYesterday" else "$deltaYesterday"
                )
            }
        }
    }
}

@Composable
private fun StatMiniPill(icon: ImageVector, iconTint: Color, label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = iconTint,
                modifier = Modifier.size(14.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun PlatformMetricCard(
    title: String,
    count: Int,
    limit: Int,
    accent: Color,
    showDataUsage: Boolean,
    dataBytes: Long,
    modifier: Modifier = Modifier
) {
    val ratio = if (limit > 0) (count.toFloat() / limit.toFloat()).coerceIn(0f, 1f) else 0f
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(accent)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(text = title, style = MaterialTheme.typography.labelSmall)
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "$count",
                style = MaterialTheme.typography.headlineMedium,
                fontFamily = MaterialTheme.typography.displayLarge.fontFamily
            )
            Spacer(modifier = Modifier.height(6.dp))
            LinearProgressIndicator(
                progress = { ratio },
                color = accent,
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .clip(RoundedCornerShape(4.dp))
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = if (limit > 0) "Limit $limit" else "No cap",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (showDataUsage) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = DataUsageFormatter.format(dataBytes),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = AccentPurple
                )
            }
        }
    }
}

@Composable
private fun QuickActionTile(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    subtitle: String,
    tag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = modifier
            .clickable(onClick = onClick)
            .testTag(tag)
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(iconTint.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = iconTint,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column {
                Text(text = title, style = MaterialTheme.typography.titleMedium)
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun SessionRowCard(
    session: SessionEntity,
    showDataUsage: Boolean,
    qualityPreset: VideoQualityPreset
) {
    val platform = runCatching { ShortVideoPlatform.valueOf(session.platform) }.getOrNull()
    val accent = when (platform) {
        ShortVideoPlatform.INSTAGRAM -> InstagramAccent
        ShortVideoPlatform.YOUTUBE -> YouTubeAccent
        ShortVideoPlatform.FACEBOOK -> FacebookAccent
        null -> MeterAccentBlue
    }
    val sessionBytes = if (session.dataBytes > 0L) {
        session.dataBytes
    } else if (platform != null) {
        session.videoCount.coerceAtLeast(0) *
            ShortVideoDataUsageCalculator.estimateBytesPerVideo(platform, qualityPreset)
    } else {
        0L
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(accent)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = platform?.feedLabel ?: session.platform,
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = "${DateTimeUtils.formatTimeOfDay(session.startTime)} • ${DateTimeUtils.formatDurationShort(session.durationSeconds)}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "${session.videoCount} videos",
                    style = MaterialTheme.typography.labelLarge,
                    color = accent
                )
                if (showDataUsage) {
                    Text(
                        text = DataUsageFormatter.format(sessionBytes),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = AccentPurple
                    )
                }
            }
        }
    }
}
