package com.example.ui.detox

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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.SelfImprovement
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.database.entity.BlockRuleEntity
import com.example.domain.model.BlockTriggerType
import com.example.domain.model.DetoxMode
import com.example.domain.model.ShortVideoPlatform
import com.example.ui.components.DetoxStreakWidget
import com.example.ui.components.GoalAchievedAnimationBadge
import com.example.ui.theme.CalmGreen
import com.example.ui.theme.MeterAccentBlue
import com.example.ui.theme.RestrictedCoral
import com.example.ui.viewmodel.ScrollMeterUiState
import com.example.utils.DateTimeUtils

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
                .widthIn(max = 640.dp),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Text("Detox & Focus", style = MaterialTheme.typography.headlineMedium)
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Pause Reels and Shorts for a chosen period while keeping normal app features usable.",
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

            // Active Detox Session Card
            val active = state.activeDetox
            if (active != null && state.detoxRemainingMillis > 0L) {
                item {
                    val isHard = active.mode == DetoxMode.HARD.name
                    val progress = 1f - (state.detoxRemainingMillis.toFloat() / active.plannedDurationMillis.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer),
                        shape = MaterialTheme.shapes.large,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("active_detox_card")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = if (isHard) Icons.Filled.Lock else Icons.Filled.SelfImprovement,
                                contentDescription = "Detox Active",
                                tint = if (isHard) RestrictedCoral else CalmGreen
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = if (isHard) "HARD DETOX ACTIVE" else "QUICK DETOX ACTIVE",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (isHard) RestrictedCoral else CalmGreen
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = DateTimeUtils.formatCountdown(state.detoxRemainingMillis),
                                style = MaterialTheme.typography.displayLarge,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.testTag("detox_countdown_text")
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            LinearProgressIndicator(
                                progress = { progress },
                                color = CalmGreen,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = "Restricted feeds: ${active.appsRestricted.replace(",", ", ")}",
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Text(
                                text = if (isHard) "Exit policy: Emergency override disabled during Hard Detox."
                                else "Exit policy: You may end early honestly at any time.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(14.dp))
                            OutlinedButton(
                                onClick = onEndDetoxEarly,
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
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text("Start a Detox Session", style = MaterialTheme.typography.titleMedium)

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            presets.forEach { mins ->
                                FilterChip(
                                    selected = !useCustom && selectedDuration == mins,
                                    onClick = {
                                        useCustom = false
                                        selectedDuration = mins
                                    },
                                    label = { Text("${mins}m") },
                                    modifier = Modifier.testTag("detox_preset_$mins")
                                )
                            }
                            FilterChip(
                                selected = useCustom,
                                onClick = { useCustom = true },
                                label = { Text("Custom") },
                                modifier = Modifier.testTag("detox_preset_custom")
                            )
                        }

                        if (useCustom) {
                            Column {
                                Text(
                                    text = "Custom duration: ${customSliderMinutes.toInt()} minutes",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                Slider(
                                    value = customSliderMinutes,
                                    onValueChange = { customSliderMinutes = it },
                                    valueRange = 10f..180f
                                )
                            }
                        }

                        Text("Short-video feeds to pause:", style = MaterialTheme.typography.labelLarge)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ShortVideoPlatform.entries.forEach { platform ->
                                val selected = platform in selectedPlatforms
                                FilterChip(
                                    selected = selected,
                                    onClick = {
                                        selectedPlatforms = if (selected) {
                                            selectedPlatforms - platform
                                        } else {
                                            selectedPlatforms + platform
                                        }
                                    },
                                    label = { Text(platform.displayName) }
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Hard Detox Mode", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "Disables the 5-minute emergency override on the feed blocker curtain.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = hardDetox,
                                onCheckedChange = { hardDetox = it },
                                modifier = Modifier.testTag("hard_detox_switch")
                            )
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
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("start_detox_button")
                        ) {
                            Text("Start ${if (hardDetox) "Hard" else "Quick"} Detox ($effectiveDuration min)")
                        }
                    }
                }
            }

            // Daily Detox Goal
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(30, 60, 120, 180).forEach { target ->
                                FilterChip(
                                    selected = state.settings.dailyDetoxGoalMinutes == target,
                                    onClick = { onSetDailyDetoxGoal(target) },
                                    label = { Text("${target}m") }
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
                        Spacer(modifier = Modifier.padding(horizontal = 4.dp))
                        Text("Scheduled Detox Windows", style = MaterialTheme.typography.titleMedium)
                    }
                    OutlinedButton(
                        onClick = { onAddScheduleRule("Study / Work Focus (9 AM - 12 PM)", 9 * 60, 12 * 60) },
                        modifier = Modifier.testTag("add_study_schedule_btn")
                    ) {
                        Text("+ Study Block")
                    }
                }
            }

            items(scheduleRules, key = { it.id }) { rule ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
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
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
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
                            Text(
                                text = if (session.completed) "COMPLETED" else if (session.isActive) "ACTIVE" else "ENDED",
                                style = MaterialTheme.typography.labelMedium,
                                color = when {
                                    session.completed -> CalmGreen
                                    session.isActive -> MeterAccentBlue
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}
