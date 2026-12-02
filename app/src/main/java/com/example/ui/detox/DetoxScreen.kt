package com.example.ui.detox

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.SelfImprovement
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.database.entity.BlockRuleEntity
import com.example.domain.model.BlockTriggerType
import com.example.domain.model.DetoxMode
import com.example.domain.model.ShortVideoPlatform
import com.example.ui.components.DetoxStreakWidget
import com.example.ui.components.GoalAchievedAnimationBadge
import com.example.ui.components.LuminousProgressBar
import com.example.ui.components.NeumorphicChip
import com.example.ui.components.NeumorphicGlassCard
import com.example.ui.components.NeumorphicWell
import com.example.ui.theme.CalmGreen
import com.example.ui.theme.LocalNeumorphicGlassPalette
import com.example.ui.theme.MeterAccentBlue
import com.example.ui.theme.RestrictedCoral
import com.example.ui.viewmodel.ScrollMeterUiState
import com.example.utils.DateTimeUtils

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DetoxScreen(
    state: ScrollMeterUiState,
    onStartDetox: (DetoxMode, Int, Set<ShortVideoPlatform>) -> Unit,
    onEndDetoxEarly: () -> Unit,
    onSetDailyDetoxGoal: (Int) -> Unit,
    onToggleScheduleRule: (BlockRuleEntity, Boolean) -> Unit,
    onAddScheduleRule: (String, Int, Int) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedDuration by remember { mutableIntStateOf(15) }
    var customSliderMinutes by remember { mutableFloatStateOf(45f) }
    var useCustom by remember { mutableStateOf(false) }
    var hardDetox by remember { mutableStateOf(false) }
    var selectedPlatforms by remember { mutableStateOf(ShortVideoPlatform.entries.toSet()) }

    val presets = listOf(5, 15, 30, 60)
    val effectiveDuration = if (useCustom) customSliderMinutes.toInt() else selectedDuration
    val scheduleRules = state.blockRules.filter { it.triggerType == BlockTriggerType.SCHEDULED_BLOCK.name }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .widthIn(max = 640.dp),
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Text(
                    "Detox & Focus",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Pause Reels and Shorts for a focused block (+2 XP/min) while keeping normal app features usable.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Dedicated Detox Streak Count Widget
            item {
                DetoxStreakWidget(
                    currentStreak = state.streak.detoxCurrentStreak,
                    longestStreak = state.streak.detoxLongestStreak,
                    todayCompletedMinutes = state.todayCompletedDetoxMinutes,
                    dailyTargetMinutes = state.settings.dailyDetoxGoalMinutes,
                    isTodayDetoxCompleted = state.isTodayDetoxCompleted,
                    onClick = {},
                    modifier = Modifier.fillMaxWidth()
                )
            }

            // Active Detox Session Sculpted Countdown Orb Card
            val active = state.activeDetox
            if (active != null && state.detoxRemainingMillis > 0L) {
                item {
                    val palette = LocalNeumorphicGlassPalette.current
                    val isHard = active.mode == DetoxMode.HARD.name
                    val accent = if (isHard) RestrictedCoral else CalmGreen
                    val progress = 1f - (state.detoxRemainingMillis.toFloat() / active.plannedDurationMillis.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)

                    NeumorphicGlassCard(
                        cornerRadius = 28.dp,
                        accentGlow = accent,
                        elevated = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("active_detox_card")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(22.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            NeumorphicWell(cornerRadius = 999.dp, accentBorder = accent) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isHard) Icons.Filled.Lock else Icons.Filled.SelfImprovement,
                                        contentDescription = "Detox Active",
                                        tint = accent,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = if (isHard) "HARD DETOX ACTIVE" else "QUICK DETOX ACTIVE",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = accent
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(18.dp))

                            // Sculpted Circular Countdown Orb
                            Box(
                                modifier = Modifier.size(196.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    val center = Offset(size.width / 2f, size.height / 2f)
                                    val radius = size.minDimension / 2f - 4.dp.toPx()
                                    drawCircle(
                                        brush = Brush.radialGradient(
                                            colors = listOf(accent.copy(alpha = 0.22f), Color.Transparent),
                                            center = center,
                                            radius = radius * 1.08f
                                        ),
                                        radius = radius * 1.08f,
                                        center = center
                                    )
                                    drawCircle(
                                        color = palette.glassWell,
                                        radius = radius - 2.dp.toPx(),
                                        center = center
                                    )
                                    val stroke = 11.dp.toPx()
                                    val d = size.minDimension - stroke - 16.dp.toPx()
                                    val tl = Offset((size.width - d) / 2f, (size.height - d) / 2f)
                                    val arcSz = Size(d, d)
                                    drawArc(
                                        color = if (palette.isDark) Color(0xFF1F2532) else Color(0xFFD0D7E2),
                                        startAngle = -90f,
                                        sweepAngle = 360f,
                                        useCenter = false,
                                        topLeft = tl,
                                        size = arcSz,
                                        style = Stroke(width = stroke, cap = StrokeCap.Round)
                                    )
                                    drawArc(
                                        color = accent,
                                        startAngle = -90f,
                                        sweepAngle = (360f * progress).coerceAtLeast(10f),
                                        useCenter = false,
                                        topLeft = tl,
                                        size = arcSz,
                                        style = Stroke(width = stroke, cap = StrokeCap.Round)
                                    )
                                }

                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        text = DateTimeUtils.formatCountdown(state.detoxRemainingMillis),
                                        style = MaterialTheme.typography.displayMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.testTag("detox_countdown_text")
                                    )
                                    Text(
                                        text = "${(progress * 100).toInt()}% complete",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = accent
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(14.dp))
                            LuminousProgressBar(
                                progress = progress,
                                accentColor = accent,
                                modifier = Modifier.fillMaxWidth(),
                                height = 7.dp
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = "Restricted feeds: ${active.appsRestricted.replace(",", ", ")}",
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = if (isHard) "Exit policy: Emergency override disabled during Hard Detox."
                                else "Exit policy: You may end early honestly at any time.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            OutlinedButton(
                                onClick = onEndDetoxEarly,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.testTag("end_detox_button")
                            ) {
                                Text("End Detox Early")
                            }
                        }
                    }
                }
            }

            // Start Quick / Hard Detox Card
            item {
                NeumorphicGlassCard(
                    cornerRadius = 24.dp,
                    accentGlow = if (hardDetox) RestrictedCoral else CalmGreen,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Start a Detox Session", style = MaterialTheme.typography.titleMedium)
                            NeumorphicWell(cornerRadius = 999.dp, accentBorder = CalmGreen) {
                                Text(
                                    text = "+${effectiveDuration * 2} XP",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = CalmGreen,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                                )
                            }
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            presets.forEach { mins ->
                                NeumorphicChip(
                                    label = "${mins}m",
                                    selected = !useCustom && selectedDuration == mins,
                                    onClick = {
                                        useCustom = false
                                        selectedDuration = mins
                                    },
                                    accentColor = CalmGreen,
                                    modifier = Modifier.testTag("detox_preset_$mins")
                                )
                            }
                            NeumorphicChip(
                                label = "Custom",
                                selected = useCustom,
                                onClick = { useCustom = true },
                                accentColor = MeterAccentBlue,
                                modifier = Modifier.testTag("detox_preset_custom")
                            )
                        }

                        if (useCustom) {
                            NeumorphicWell(
                                cornerRadius = 16.dp,
                                contentAlignment = Alignment.CenterStart,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                                    Text(
                                        text = "Custom duration: ${customSliderMinutes.toInt()} minutes",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Slider(
                                        value = customSliderMinutes,
                                        onValueChange = { customSliderMinutes = it },
                                        valueRange = 10f..180f
                                    )
                                }
                            }
                        }

                        Text("Short-video feeds to pause:", style = MaterialTheme.typography.labelLarge)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ShortVideoPlatform.entries.forEach { platform ->
                                val selected = platform in selectedPlatforms
                                NeumorphicChip(
                                    label = platform.displayName,
                                    selected = selected,
                                    onClick = {
                                        selectedPlatforms = if (selected) {
                                            selectedPlatforms - platform
                                        } else {
                                            selectedPlatforms + platform
                                        }
                                    },
                                    accentColor = MeterAccentBlue
                                )
                            }
                        }

                        NeumorphicWell(
                            cornerRadius = 18.dp,
                            contentAlignment = Alignment.CenterStart,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Hard Detox Mode", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        "Disables the 5-minute emergency override on the feed blocker curtain.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Switch(
                                    checked = hardDetox,
                                    onCheckedChange = { hardDetox = it },
                                    modifier = Modifier.testTag("hard_detox_switch")
                                )
                            }
                        }

                        Button(
                            onClick = {
                                onStartDetox(
                                    if (hardDetox) DetoxMode.HARD else DetoxMode.QUICK,
                                    effectiveDuration,
                                    selectedPlatforms
                                )
                            },
                            enabled = selectedPlatforms.isNotEmpty(),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (hardDetox) RestrictedCoral else CalmGreen,
                                contentColor = Color.White
                            ),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("start_detox_button")
                        ) {
                            Text(
                                "Start ${if (hardDetox) "Hard" else "Quick"} Detox ($effectiveDuration min)",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            // Daily Detox Goal
            item {
                NeumorphicGlassCard(
                    cornerRadius = 22.dp,
                    accentGlow = if (state.isTodayDetoxGoalAchieved) CalmGreen else null,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Daily Short-Video-Free Goal", style = MaterialTheme.typography.titleMedium)
                            if (state.isTodayDetoxGoalAchieved) {
                                GoalAchievedAnimationBadge(
                                    label = "Goal Achieved",
                                    pulseToken = state.goalAchievementPulseToken,
                                    compact = true
                                )
                            }
                        }
                        Text(
                            text = "Today: ${state.todayCompletedDetoxMinutes}m / ${state.settings.dailyDetoxGoalMinutes}m without Reels or Shorts.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(30, 60, 120, 180).forEach { target ->
                                NeumorphicChip(
                                    label = "${target}m",
                                    selected = state.settings.dailyDetoxGoalMinutes == target,
                                    onClick = { onSetDailyDetoxGoal(target) },
                                    accentColor = CalmGreen
                                )
                            }
                        }
                    }
                }
            }

            // Scheduled Detox Windows
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Schedule, contentDescription = null, tint = MeterAccentBlue)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Scheduled Detox Windows", style = MaterialTheme.typography.titleMedium)
                    }
                    OutlinedButton(
                        onClick = { onAddScheduleRule("Study / Work Focus (9 AM - 12 PM)", 9 * 60, 12 * 60) },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.testTag("add_study_schedule_btn")
                    ) {
                        Text("+ Study Block")
                    }
                }
            }

            items(scheduleRules, key = { it.id }) { rule ->
                NeumorphicGlassCard(
                    cornerRadius = 20.dp,
                    accentGlow = if (rule.enabled) MeterAccentBlue else null,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(rule.label.ifBlank { "Scheduled Detox" }, style = MaterialTheme.typography.titleMedium)
                            val startStr = String.format("%02d:%02d", rule.scheduleStartMinute / 60, rule.scheduleStartMinute % 60)
                            val endStr = String.format("%02d:%02d", rule.scheduleEndMinute / 60, rule.scheduleEndMinute % 60)
                            Text(
                                text = "$startStr – $endStr • ${rule.platform}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = rule.enabled,
                            onCheckedChange = { onToggleScheduleRule(rule, it) }
                        )
                    }
                }
            }

            // Recent Detox History
            if (state.detoxHistory.isNotEmpty()) {
                item {
                    Text("Recent Detox Sessions", style = MaterialTheme.typography.titleMedium)
                }
                items(state.detoxHistory.take(5), key = { it.id }) { session ->
                    NeumorphicGlassCard(
                        cornerRadius = 18.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "${session.mode} • ${(session.plannedDurationMillis / 60_000L)}m",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = session.exitReason.ifBlank { if (session.isActive) "In progress" else "Finished" },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            NeumorphicWell(
                                cornerRadius = 999.dp,
                                accentBorder = when {
                                    session.completed -> CalmGreen
                                    session.isActive -> MeterAccentBlue
                                    else -> null
                                }
                            ) {
                                Text(
                                    text = if (session.completed) "COMPLETED" else if (session.isActive) "ACTIVE" else "ENDED",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = when {
                                        session.completed -> CalmGreen
                                        session.isActive -> MeterAccentBlue
                                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}
