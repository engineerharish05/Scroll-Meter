package com.example.ui.diagnostics

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.domain.model.ConfidenceLevel
import com.example.domain.model.DiagnosticLogEntry
import com.example.domain.model.ShortVideoPlatform
import com.example.domain.model.SocialMediaApp
import com.example.ui.components.NeumorphicChip
import com.example.ui.components.NeumorphicGlassCard
import com.example.ui.theme.CalmGreen
import com.example.ui.theme.MeterAccentBlue
import com.example.ui.theme.WarningAmber
import com.example.ui.viewmodel.ScrollMeterUiState
import com.example.ui.viewmodel.StreakCelebrationType
import com.example.utils.DateTimeUtils

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DiagnosticsLabScreen(
    state: ScrollMeterUiState,
    onConfidenceThresholdChange: (ConfidenceLevel) -> Unit,
    onSimulateTransition: (ShortVideoPlatform) -> Unit,
    onSimulateExclusion: (ShortVideoPlatform, String) -> Unit,
    onSimulateForegroundGuard: (SocialMediaApp) -> Unit,
    onPreviewStreakCelebration: (StreakCelebrationType) -> Unit,
    onExportDiagnosticsReport: (Context) -> Unit,
    onClearLogs: () -> Unit,
    onOpenPermissions: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val diag = state.diagnostics
    val fg = state.foregroundSocialState

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                title = { Text("Detection Diagnostics Lab") },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("diag_back_btn")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(
                        onClick = { onExportDiagnosticsReport(context) },
                        modifier = Modifier.testTag("diag_export_report_btn")
                    ) {
                        Icon(Icons.Filled.Share, contentDescription = "Export sanitized local debug report")
                    }
                    IconButton(onClick = onClearLogs, modifier = Modifier.testTag("diag_clear_logs_btn")) {
                        Icon(Icons.Filled.DeleteSweep, contentDescription = "Clear diagnostic logs")
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Live Detector State Snapshot
            item {
                NeumorphicGlassCard(
                    cornerRadius = 22.dp,
                    accentGlow = if (diag.serviceConnected) CalmGreen else null,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Live Engine Telemetry", style = MaterialTheme.typography.titleMedium)
                        DiagRow("Service Status", if (diag.serviceConnected) "Connected" else "Inactive", diag.serviceConnected)
                        DiagRow("Accessibility Perm", if (state.permissions.accessibilityEnabled) "Granted" else "Not Granted", state.permissions.accessibilityEnabled)
                        DiagRow("Overlay Perm", if (state.permissions.overlayGranted) "Granted" else "Not Granted", state.permissions.overlayGranted)
                        DiagRow(
                            "Foreground Social App",
                            fg.activeApp?.let { "${it.displayName} (${fg.scrollInteractionsInBurst} scrolls)" } ?: "None",
                            if (fg.activeApp != null) true else null
                        )
                        DiagRow(
                            "Foreground Guard State",
                            if (fg.isBlockedByForegroundGuard) "BLOCKING OVERLAY TRIGGERED"
                            else if (state.settings.foregroundBlockerEnabled) "Armed (${state.settings.foregroundBlockerMode.label})"
                            else "Optional (Off)",
                            if (fg.isBlockedByForegroundGuard) false else null
                        )
                        DiagRow("Foreground Package", diag.foregroundPackage)
                        DiagRow("Active Detector", diag.activeDetector)
                        DiagRow("Detected Screen", diag.detectedScreen.label)
                        DiagRow("Feed State", if (diag.inShortVideoFeed) "CONFIRMED SHORT FEED" else "Outside / Unconfirmed", diag.inShortVideoFeed)
                        DiagRow("State Machine", diag.stateMachineState.label)
                        DiagRow("Last Reason Code", diag.lastReasonCode.label)
                        DiagRow("Last Event Type", diag.lastEventType)
                        DiagRow("Last Transition", diag.lastTransitionSummary)
                        DiagRow(
                            "Last Count Increment",
                            if (diag.lastCountIncrementMillis > 0L) DateTimeUtils.formatTimeOfDay(diag.lastCountIncrementMillis) else "None"
                        )
                        DiagRow("Confidence Score", "${diag.lastConfidence.label} (${(diag.lastConfidence.score * 100).toInt()}%)")
                        DiagRow("Deduplication", diag.lastDeduplicationResult)
                        DiagRow("Detector Status", diag.detectorStatus)

                        if (!state.permissions.accessibilityEnabled) {
                            Spacer(modifier = Modifier.height(6.dp))
                            OutlinedButton(
                                onClick = onOpenPermissions,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Enable Accessibility Detector")
                            }
                        }
                    }
                }
            }

            // Confidence Threshold Control
            item {
                NeumorphicGlassCard(cornerRadius = 22.dp, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Confidence Threshold Gate", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "Events below this confidence level are conservatively discarded to avoid false positives.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ConfidenceLevel.entries.forEach { level ->
                                NeumorphicChip(
                                    label = level.label,
                                    selected = state.settings.minConfidenceThreshold == level,
                                    onClick = { onConfidenceThresholdChange(level) },
                                    accentColor = MeterAccentBlue,
                                    modifier = Modifier.testTag("diag_conf_${level.name.lowercase()}")
                                )
                            }
                        }
                    }
                }
            }

            // Pipeline Validation Test Controls
            item {
                NeumorphicGlassCard(
                    cornerRadius = 22.dp,
                    accentGlow = MeterAccentBlue,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Pipeline Validation Controls (Dev Lab)", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "Dispatch synthetic structural Accessibility signals through the real detector, transition state machine, confidence gate, deduplicator, and Room pipeline. First tap enters and stabilizes the feed (0 counted by design); subsequent taps simulate confirmed video transitions. Real-device testing on Instagram/YouTube/Facebook builds is still required to validate vendor UI IDs.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = { onSimulateTransition(ShortVideoPlatform.INSTAGRAM) },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("lab_sim_ig")
                            ) {
                                Text("IG Reel")
                            }
                            Button(
                                onClick = { onSimulateTransition(ShortVideoPlatform.YOUTUBE) },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("lab_sim_yt")
                            ) {
                                Text("YT Short")
                            }
                            Button(
                                onClick = { onSimulateTransition(ShortVideoPlatform.FACEBOOK) },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("lab_sim_fb")
                            ) {
                                Text("FB Reel")
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(
                                onClick = { onSimulateExclusion(ShortVideoPlatform.INSTAGRAM, "COMMENTS") },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("lab_sim_comments")
                            ) {
                                Text("Comments (0)")
                            }
                            OutlinedButton(
                                onClick = { onSimulateExclusion(ShortVideoPlatform.YOUTUBE, "LONG_FORM") },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("lab_sim_longform")
                            ) {
                                Text("Long Video (0)")
                            }
                        }
                        OutlinedButton(
                            onClick = { onSimulateForegroundGuard(SocialMediaApp.TIKTOK) },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("lab_sim_foreground_guard")
                        ) {
                            Text("Test Foreground Social Guard (TikTok Scroll Burst)")
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(
                                onClick = { onPreviewStreakCelebration(StreakCelebrationType.DAILY_GOAL) },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("lab_preview_goal_streak")
                            ) {
                                Text("Goal Streak Anim", maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = { onPreviewStreakCelebration(StreakCelebrationType.DETOX) },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("lab_preview_detox_streak")
                            ) {
                                Text("Detox Streak Anim", maxLines = 1)
                            }
                        }
                    }
                }
            }

            // Recent Privacy-Safe Diagnostic Log
            item {
                Text(
                    text = "Recent Diagnostic Events (${diag.recentLogs.size})",
                    style = MaterialTheme.typography.titleMedium
                )
            }

            if (diag.recentLogs.isEmpty()) {
                item {
                    Text(
                        text = "No diagnostic events logged yet. Private text, messages, and credentials are never recorded here.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                items(diag.recentLogs, key = { it.id }) { entry ->
                    DiagnosticLogCard(entry)
                }
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun DiagRow(label: String, value: String, highlightPositive: Boolean? = null) {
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
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium,
            color = when (highlightPositive) {
                true -> CalmGreen
                false -> WarningAmber
                null -> MaterialTheme.colorScheme.onSurface
            }
        )
    }
}

@Composable
private fun DiagnosticLogCard(entry: DiagnosticLogEntry) {
    NeumorphicGlassCard(
        cornerRadius = 18.dp,
        accentGlow = if (entry.countIncremented) CalmGreen else null,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "${DateTimeUtils.formatTimeOfDay(entry.timestampMillis)} • ${entry.detectorName}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MeterAccentBlue
                )
                Text(
                    text = if (entry.countIncremented) "+1 COUNTED" else "IGNORED",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (entry.countIncremented) CalmGreen else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = "${entry.screenClassification.label} (${entry.confidence.label}) • ${entry.stateMachineState.label}",
                style = MaterialTheme.typography.bodyMedium
            )
            Text(
                text = "Reason: ${entry.reasonCode.label} • ${entry.deduplicationStatus}",
                style = MaterialTheme.typography.labelSmall,
                color = MeterAccentBlue
            )
            Text(
                text = entry.detailNote,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
