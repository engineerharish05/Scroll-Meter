package com.example.ui.dashboard

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.SelfImprovement
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.database.entity.SessionEntity
import com.example.domain.model.ShortVideoPlatform
import com.example.ui.theme.CalmGreen
import com.example.ui.theme.FacebookAccent
import com.example.ui.theme.InstagramAccent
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
    onManualCorrection: (ShortVideoPlatform, Int) -> Unit,
    modifier: Modifier = Modifier
) {
    var showCorrectionDialog by remember { mutableStateOf(false) }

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
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        IconButton(
                            onClick = onOpenShareCard,
                            modifier = Modifier.testTag("dashboard_share_btn")
                        ) {
                            Icon(Icons.Filled.Share, contentDescription = "Share progress card")
                        }
                        IconButton(
                            onClick = onOpenDiagnostics,
                            modifier = Modifier.testTag("dashboard_diagnostics_btn")
                        ) {
                            Icon(Icons.Filled.BugReport, contentDescription = "Open Detection Diagnostics Lab")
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
                                    tint = MaterialTheme.colorScheme.tertiary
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
                                color = MaterialTheme.colorScheme.tertiary
                            )
                        }
                    }
                }
            }

            // Permission setup callout when Accessibility or Overlay is not granted
            if (!state.permissions.allCoreGranted) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Filled.Security,
                                    contentDescription = "Permissions",
                                    tint = MaterialTheme.colorScheme.primary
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

            // Hero Daily Counter Gauge Card
            item {
                HeroCounterCard(
                    todayTotal = todayTotal,
                    goal = goal,
                    progress = progress,
                    estSeconds = estSeconds,
                    deltaYesterday = deltaYesterday,
                    hasYesterdayData = state.yesterdayTotal > 0,
                    correctionTotal = state.todaySummary?.correctionTotal ?: 0,
                    currentStreak = state.streak.currentStreak,
                    longestStreak = state.streak.longestStreak,
                    onManualCorrectionClick = { showCorrectionDialog = true },
                    onGoalClick = onOpenGoals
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
                        modifier = Modifier.weight(1f)
                    )
                    PlatformMetricCard(
                        title = "YT Shorts",
                        count = ytCount,
                        limit = state.goal.youtubeGoal,
                        accent = YouTubeAccent,
                        modifier = Modifier.weight(1f)
                    )
                    PlatformMetricCard(
                        title = "FB Reels",
                        count = fbCount,
                        limit = state.goal.facebookGoal,
                        accent = FacebookAccent,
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
                        title = "Daily Goals",
                        subtitle = "$goal/day limit",
                        tag = "dashboard_goals_tile",
                        onClick = onOpenGoals,
                        modifier = Modifier.weight(1f)
                    )
                    QuickActionTile(
                        icon = Icons.Filled.Shield,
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
                        title = "Streaks & Badges",
                        subtitle = "${state.unlockedAchievements.size}/10 unlocked",
                        tag = "dashboard_achievements_tile",
                        onClick = onOpenAchievements,
                        modifier = Modifier.weight(1f)
                    )
                    QuickActionTile(
                        icon = Icons.Filled.Share,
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
                    SessionRowCard(session = session)
                }
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }

    if (showCorrectionDialog) {
        ManualCorrectionDialog(
            onDismiss = { showCorrectionDialog = false },
            onApply = { platform, delta ->
                onManualCorrection(platform, delta)
                showCorrectionDialog = false
            }
        )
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
    currentStreak: Int,
    longestStreak: Int,
    onManualCorrectionClick: () -> Unit,
    onGoalClick: () -> Unit
) {
    val arcColor = when {
        todayTotal >= goal -> RestrictedCoral
        progress >= 0.8f -> WarningAmber
        else -> MaterialTheme.colorScheme.primary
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
                        sweepAngle = 260f * progress,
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
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                StatMiniPill(
                    icon = Icons.Filled.Timer,
                    label = "Est. Time",
                    value = DateTimeUtils.formatDurationShort(estSeconds)
                )
                StatMiniPill(
                    icon = Icons.Filled.LocalFireDepartment,
                    label = "Streak",
                    value = "${currentStreak}d (best ${longestStreak}d)"
                )
                StatMiniPill(
                    icon = Icons.Filled.Flag,
                    label = "vs Yesterday",
                    value = if (!hasYesterdayData) "—" else if (deltaYesterday > 0) "+$deltaYesterday" else "$deltaYesterday"
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onManualCorrectionClick,
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .testTag("dashboard_manual_correction_btn")
                ) {
                    Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Correct Count")
                }
                OutlinedButton(
                    onClick = onGoalClick,
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .testTag("dashboard_adjust_goal_btn")
                ) {
                    Icon(Icons.Filled.Flag, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Adjust Goal")
                }
            }
        }
    }
}

@Composable
private fun StatMiniPill(icon: ImageVector, label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = MaterialTheme.colorScheme.primary,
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
        }
    }
}

@Composable
private fun QuickActionTile(
    icon: ImageVector,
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
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = MaterialTheme.colorScheme.primary,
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
private fun SessionRowCard(session: SessionEntity) {
    val platform = runCatching { ShortVideoPlatform.valueOf(session.platform) }.getOrNull()
    val accent = when (platform) {
        ShortVideoPlatform.INSTAGRAM -> InstagramAccent
        ShortVideoPlatform.YOUTUBE -> YouTubeAccent
        ShortVideoPlatform.FACEBOOK -> FacebookAccent
        null -> MaterialTheme.colorScheme.primary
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
            Text(
                text = "${session.videoCount} videos",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
private fun ManualCorrectionDialog(
    onDismiss: () -> Unit,
    onApply: (ShortVideoPlatform, Int) -> Unit
) {
    var selectedPlatform by remember { mutableStateOf(ShortVideoPlatform.INSTAGRAM) }
    var delta by remember { mutableIntStateOf(1) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Manual Count Correction") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Corrections are stored separately so your raw automatic detection history is never silently altered.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ShortVideoPlatform.entries.forEach { platform ->
                        FilterChip(
                            selected = selectedPlatform == platform,
                            onClick = { selectedPlatform = platform },
                            label = { Text(platform.displayName) }
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { delta-- },
                        modifier = Modifier.testTag("correction_minus_btn")
                    ) {
                        Icon(Icons.Filled.Remove, contentDescription = "Decrease correction")
                    }
                    Text(
                        text = if (delta > 0) "+$delta" else "$delta",
                        style = MaterialTheme.typography.displayMedium,
                        modifier = Modifier.padding(horizontal = 24.dp)
                    )
                    IconButton(
                        onClick = { delta++ },
                        modifier = Modifier.testTag("correction_plus_btn")
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = "Increase correction")
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onApply(selectedPlatform, delta) },
                enabled = delta != 0,
                modifier = Modifier.testTag("correction_confirm_btn")
            ) {
                Text("Record Correction")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
