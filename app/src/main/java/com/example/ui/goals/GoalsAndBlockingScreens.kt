package com.example.ui.goals

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.database.entity.BlockRuleEntity
import com.example.domain.model.BlockTriggerType
import com.example.domain.model.ForegroundBlockerMode
import com.example.domain.model.ShortVideoPlatform
import com.example.domain.model.SocialMediaApp
import com.example.ui.components.NeumorphicChip
import com.example.ui.components.NeumorphicGlassCard
import com.example.ui.components.NeumorphicWell
import com.example.ui.theme.CalmGreen
import com.example.ui.theme.MeterAccentBlue
import com.example.ui.theme.RestrictedCoral
import com.example.ui.theme.WarningAmber
import com.example.ui.viewmodel.ScrollMeterUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GoalsScreen(
    state: ScrollMeterUiState,
    onSaveGoal: (
        globalGoal: Int,
        instagramGoal: Int,
        youtubeGoal: Int,
        facebookGoal: Int,
        adaptiveEnabled: Boolean,
        adaptivePaused: Boolean,
        baseline: Int,
        reductionPct: Int,
        warningThresholdPct: Int
    ) -> Unit,
    onBack: () -> Unit
) {
    var globalGoal by remember(state.goal.globalGoal) { mutableIntStateOf(state.goal.globalGoal) }
    var igGoal by remember(state.goal.instagramGoal) { mutableIntStateOf(state.goal.instagramGoal) }
    var ytGoal by remember(state.goal.youtubeGoal) { mutableIntStateOf(state.goal.youtubeGoal) }
    var fbGoal by remember(state.goal.facebookGoal) { mutableIntStateOf(state.goal.facebookGoal) }
    var adaptiveEnabled by remember(state.goal.adaptiveGoalEnabled) { mutableStateOf(state.goal.adaptiveGoalEnabled) }
    var adaptivePaused by remember(state.goal.adaptivePaused) { mutableStateOf(state.goal.adaptivePaused) }
    var baseline by remember(state.goal.baseline) { mutableIntStateOf(state.goal.baseline) }
    var reductionPct by remember(state.goal.reductionPercentage) { mutableIntStateOf(state.goal.reductionPercentage) }
    var warningPct by remember(state.settings.warningThresholdPercent) {
        mutableFloatStateOf(state.settings.warningThresholdPercent.toFloat())
    }

    val presets = listOf(50, 100, 150, 200)

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                title = { Text("Daily Goals & Reduction") },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("goals_back_btn")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Global Daily Goal
            NeumorphicGlassCard(
                cornerRadius = 24.dp,
                accentGlow = MeterAccentBlue,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Daily Short-Video Limit", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "$globalGoal short videos / day",
                        style = MaterialTheme.typography.headlineMedium,
                        fontFamily = MaterialTheme.typography.displayLarge.fontFamily,
                        fontWeight = FontWeight.Bold,
                        color = MeterAccentBlue
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        presets.forEach { preset ->
                            NeumorphicChip(
                                label = "$preset",
                                selected = globalGoal == preset,
                                onClick = { globalGoal = preset },
                                accentColor = MeterAccentBlue,
                                modifier = Modifier.testTag("goal_preset_$preset")
                            )
                        }
                    }
                    Slider(
                        value = globalGoal.toFloat(),
                        onValueChange = { globalGoal = (it.toInt() / 5) * 5 },
                        valueRange = 10f..400f
                    )
                }
            }

            // Per-App Caps
            NeumorphicGlassCard(cornerRadius = 22.dp, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Per-App Goals", style = MaterialTheme.typography.titleMedium)
                    GoalSliderRow("Instagram Reels", igGoal) { igGoal = it }
                    GoalSliderRow("YouTube Shorts", ytGoal) { ytGoal = it }
                    GoalSliderRow("Facebook Reels", fbGoal) { fbGoal = it }
                }
            }

            // Warning Threshold
            NeumorphicGlassCard(cornerRadius = 22.dp, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Mindful Warning Threshold", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "Notify gently at ${warningPct.toInt()}% of daily limit (${(globalGoal * warningPct.toInt()) / 100} videos)",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Slider(
                        value = warningPct,
                        onValueChange = { warningPct = it },
                        valueRange = 50f..95f
                    )
                }
            }

            // Adaptive Gradual Reduction
            NeumorphicGlassCard(
                cornerRadius = 22.dp,
                accentGlow = if (adaptiveEnabled) CalmGreen else null,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Adaptive Gradual Reduction", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "Step down weekly from your baseline toward your target without aggressive cuts.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = adaptiveEnabled,
                            onCheckedChange = { adaptiveEnabled = it },
                            modifier = Modifier.testTag("adaptive_goal_switch")
                        )
                    }

                    if (adaptiveEnabled) {
                        GoalSliderRow("Starting Baseline", baseline, range = 50f..500f) { baseline = it }
                        GoalSliderRow("Weekly Reduction %", reductionPct, range = 5f..20f, step = 1, suffix = "%") {
                            reductionPct = it
                        }

                        val weeklyStep = ((baseline * reductionPct) / 100.0).toInt().coerceAtLeast(5)
                        val w1 = (baseline - weeklyStep).coerceAtLeast(globalGoal)
                        val w2 = (baseline - 2 * weeklyStep).coerceAtLeast(globalGoal)
                        val w3 = (baseline - 3 * weeklyStep).coerceAtLeast(globalGoal)
                        val w4 = (baseline - 4 * weeklyStep).coerceAtLeast(globalGoal)
                        NeumorphicWell(cornerRadius = 14.dp, accentBorder = CalmGreen, modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = "4-week gentle plan: Wk 1: $w1 → Wk 2: $w2 → Wk 3: $w3 → Wk 4: $w4 videos/day",
                                style = MaterialTheme.typography.labelMedium,
                                color = CalmGreen,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Pause Adaptive Reduction", style = MaterialTheme.typography.bodyMedium)
                            Switch(checked = adaptivePaused, onCheckedChange = { adaptivePaused = it })
                        }
                    }
                }
            }

            Button(
                onClick = {
                    onSaveGoal(
                        globalGoal,
                        igGoal,
                        ytGoal,
                        fbGoal,
                        adaptiveEnabled,
                        adaptivePaused,
                        baseline,
                        reductionPct,
                        warningPct.toInt()
                    )
                    onBack()
                },
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("save_goals_btn")
            ) {
                Text("Save Daily Goals")
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun GoalSliderRow(
    label: String,
    value: Int,
    range: ClosedFloatingPointRange<Float> = 0f..250f,
    step: Int = 5,
    suffix: String = "",
    onChange: (Int) -> Unit
) {
    Column {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.bodyMedium)
            Text(
                text = "$value$suffix",
                style = MaterialTheme.typography.labelLarge,
                color = MeterAccentBlue
            )
        }
        Slider(
            value = value.toFloat().coerceIn(range.start, range.endInclusive),
            onValueChange = { raw ->
                val snapped = if (step > 1) (raw.toInt() / step) * step else raw.toInt()
                onChange(snapped)
            },
            valueRange = range
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun BlockingConfigScreen(
    state: ScrollMeterUiState,
    onToggleRule: (BlockRuleEntity, Boolean) -> Unit,
    onAddManualBlock: (ShortVideoPlatform) -> Unit,
    onDeleteRule: (Long) -> Unit,
    onToggleEmergencyOverride: (Boolean) -> Unit,
    onToggleForegroundBlocker: (Boolean) -> Unit,
    onForegroundBlockerModeChange: (ForegroundBlockerMode) -> Unit,
    onBurstThresholdChange: (Int) -> Unit,
    onToggleForegroundApp: (SocialMediaApp, Boolean) -> Unit,
    onPreviewBlockingOverlay: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onOpenOverlaySettings: () -> Unit,
    onRefreshPermissions: () -> Unit,
    onBack: () -> Unit
) {
    var showA11yDisclosure by remember { mutableStateOf(false) }
    if (showA11yDisclosure) {
        com.example.ui.components.AccessibilityDisclosureDialog(
            onAgree = {
                showA11yDisclosure = false
                onOpenAccessibilitySettings()
            },
            onDismiss = { showA11yDisclosure = false }
        )
    }
    val a11yEnabled = state.permissions.accessibilityEnabled
    val a11yRunning = state.permissions.accessibilityServiceRunning
    val overlayGranted = state.permissions.overlayGranted
    val fgState = state.foregroundSocialState

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                title = { Text("Social Guard & Blocking") },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("blocking_back_btn")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(
                        onClick = onRefreshPermissions,
                        modifier = Modifier.testTag("blocking_refresh_status_btn")
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Re-check Accessibility service status")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Live Accessibility Service & Foreground Detection Check Card
            NeumorphicGlassCard(
                cornerRadius = 22.dp,
                accentGlow = if (a11yEnabled && overlayGranted) CalmGreen else WarningAmber,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("accessibility_check_card")
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.AccessibilityNew,
                            contentDescription = "Accessibility check",
                            tint = if (a11yEnabled) CalmGreen else WarningAmber
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text("Accessibility Service Check", style = MaterialTheme.typography.titleMedium)
                    }

                    ServiceStatusRow(
                        label = "Accessibility Detector",
                        status = when {
                            a11yRunning -> "Connected & Monitoring"
                            a11yEnabled -> "Enabled (Ready)"
                            else -> "Disabled"
                        },
                        isHealthy = a11yEnabled
                    )
                    ServiceStatusRow(
                        label = "Blocking Overlay Permission",
                        status = if (overlayGranted) "Granted" else "Not Granted",
                        isHealthy = overlayGranted
                    )
                    ServiceStatusRow(
                        label = "Detected Foreground App",
                        status = fgState.activeApp?.let {
                            "${it.displayName} (${fgState.scrollInteractionsInBurst} scrolls)"
                        } ?: "No social app in foreground",
                        isHealthy = a11yEnabled
                    )

                    if (!a11yEnabled || !overlayGranted) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (!a11yEnabled) {
                                Button(
                                    onClick = { showA11yDisclosure = true },
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("blocking_enable_a11y_btn")
                                ) {
                                    Text("Enable Accessibility", maxLines = 1)
                                }
                            }
                            if (!overlayGranted) {
                                OutlinedButton(
                                    onClick = onOpenOverlaySettings,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("blocking_enable_overlay_btn")
                                ) {
                                    Text("Allow Overlay", maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }

            // Optional Foreground Social Media Anti-Infinite-Scroll Guard
            NeumorphicGlassCard(
                cornerRadius = 22.dp,
                accentGlow = if (state.settings.foregroundBlockerEnabled) MeterAccentBlue else null,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("foreground_blocker_card")
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Filled.Layers, contentDescription = null, tint = MeterAccentBlue)
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text("Anti-Infinite-Scroll Overlay", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = "Optional frosted glass pause curtain when a monitored social app stays active.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Switch(
                            checked = state.settings.foregroundBlockerEnabled,
                            onCheckedChange = onToggleForegroundBlocker,
                            modifier = Modifier.testTag("foreground_blocker_switch")
                        )
                    }

                    Text("Trigger Mode", style = MaterialTheme.typography.labelLarge)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ForegroundBlockerMode.entries.forEach { mode ->
                            NeumorphicChip(
                                label = mode.label,
                                selected = state.settings.foregroundBlockerMode == mode,
                                onClick = { onForegroundBlockerModeChange(mode) },
                                accentColor = MeterAccentBlue,
                                modifier = Modifier.testTag("fg_mode_${mode.name.lowercase()}")
                            )
                        }
                    }
                    Text(
                        text = state.settings.foregroundBlockerMode.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    if (state.settings.foregroundBlockerMode == ForegroundBlockerMode.AFTER_SCROLL_BURST) {
                        Column {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Scroll Burst Threshold", style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    text = "${state.settings.infiniteScrollBurstThreshold} scrolls",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MeterAccentBlue
                                )
                            }
                            Slider(
                                value = state.settings.infiniteScrollBurstThreshold.toFloat(),
                                onValueChange = { onBurstThresholdChange(it.toInt()) },
                                valueRange = 5f..30f,
                                modifier = Modifier.testTag("fg_burst_threshold_slider")
                            )
                        }
                    }

                    Text("Monitored Social Media Apps", style = MaterialTheme.typography.labelLarge)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SocialMediaApp.entries.forEach { app ->
                            val selected = app in state.settings.foregroundBlockerApps
                            NeumorphicChip(
                                label = app.displayName,
                                selected = selected,
                                onClick = { onToggleForegroundApp(app, !selected) },
                                accentColor = CalmGreen,
                                modifier = Modifier.testTag("fg_app_${app.name.lowercase()}")
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = onPreviewBlockingOverlay,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("preview_blocking_overlay_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Visibility,
                            contentDescription = null,
                            tint = MeterAccentBlue,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Preview Blocking Overlay")
                    }
                }
            }

            // Honest technical disclosure card
            NeumorphicGlassCard(
                cornerRadius = 20.dp,
                accentGlow = MeterAccentBlue,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.Top) {
                    Icon(Icons.Filled.Info, contentDescription = null, tint = MeterAccentBlue)
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text("Privacy & Honest Limits", style = MaterialTheme.typography.titleMedium)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Foreground detection checks only which social media app package is active and scroll cadence—never reading messages, passwords, or unrelated apps. For Instagram, YouTube, and Facebook, feed-only rules keep DMs, search, and long-form videos accessible.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Emergency Override Toggle
            NeumorphicGlassCard(cornerRadius = 20.dp, modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Allow 5-Minute Snooze / Override", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "Shows an optional 5-minute snooze button on the blocking overlay (always disabled during Hard Detox).",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = state.settings.emergencyOverrideEnabled,
                        onCheckedChange = onToggleEmergencyOverride,
                        modifier = Modifier.testTag("blocking_override_switch")
                    )
                }
            }

            // Quick Manual Feed Lock Buttons
            Text("Quick Manual Feed Locks", style = MaterialTheme.typography.titleMedium)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ShortVideoPlatform.entries.forEach { platform ->
                    OutlinedButton(
                        onClick = { onAddManualBlock(platform) },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("manual_lock_${platform.name.lowercase()}")
                    ) {
                        Text("Lock ${platform.displayName}", maxLines = 1)
                    }
                }
            }

            // Active Rules List
            Text("Configured Feed Block Rules", style = MaterialTheme.typography.titleMedium)
            state.blockRules.forEach { rule ->
                NeumorphicGlassCard(
                    cornerRadius = 20.dp,
                    accentGlow = if (rule.enabled) CalmGreen else null,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Filled.Shield, contentDescription = null, tint = CalmGreen)
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(rule.label.ifBlank { rule.triggerType }, style = MaterialTheme.typography.titleMedium)
                                val triggerLabel = runCatching { BlockTriggerType.valueOf(rule.triggerType).label }
                                    .getOrDefault(rule.triggerType)
                                Text(
                                    text = "$triggerLabel • ${rule.platform}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Switch(
                            checked = rule.enabled,
                            onCheckedChange = { onToggleRule(rule, it) }
                        )
                        if (rule.triggerType == BlockTriggerType.MANUAL_BLOCK.name ||
                            rule.triggerType == BlockTriggerType.SCHEDULED_BLOCK.name
                        ) {
                            IconButton(onClick = { onDeleteRule(rule.id) }) {
                                Icon(Icons.Filled.Delete, contentDescription = "Delete block rule", tint = RestrictedCoral)
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun ServiceStatusRow(
    label: String,
    status: String,
    isHealthy: Boolean
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = if (isHealthy) Icons.Filled.CheckCircle else Icons.Filled.Warning,
                contentDescription = status,
                tint = if (isHealthy) CalmGreen else WarningAmber,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = status,
                style = MaterialTheme.typography.labelMedium,
                color = if (isHealthy) CalmGreen else WarningAmber
            )
        }
    }
}
