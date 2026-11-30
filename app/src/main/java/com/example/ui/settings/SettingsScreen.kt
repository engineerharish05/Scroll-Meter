package com.example.ui.settings

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.DataUsage
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.domain.model.ShortVideoPlatform
import com.example.domain.model.ThemePreference
import com.example.domain.model.VideoQualityPreset
import com.example.tracking.network.DataUsageFormatter
import com.example.ui.theme.AccentPurple
import com.example.ui.theme.CalmGreen
import com.example.ui.theme.MeterAccentBlue
import com.example.ui.theme.RestrictedCoral
import com.example.ui.theme.WarningAmber
import com.example.ui.viewmodel.ScrollMeterUiState

@Composable
fun SettingsScreen(
    state: ScrollMeterUiState,
    onToggleTrackingPaused: (Boolean) -> Unit,
    onTogglePlatform: (ShortVideoPlatform, Boolean) -> Unit,
    onToggleOverlayEnabled: (Boolean) -> Unit,
    onToggleOverlayExpanded: (Boolean) -> Unit,
    onOverlayOpacityChange: (Float) -> Unit,
    onToggleOverlaySnapToEdge: (Boolean) -> Unit,
    onResetOverlayPosition: () -> Unit,
    onToggleOverlayPlatform: (ShortVideoPlatform, Boolean) -> Unit,
    onUnhideOverlay: () -> Unit,
    onToggleDataUsageTracking: (Boolean) -> Unit,
    onVideoQualityPresetChange: (VideoQualityPreset) -> Unit,
    onThemeChange: (ThemePreference) -> Unit,
    onOpenPermissions: () -> Unit,
    onOpenGoals: () -> Unit,
    onOpenBlocking: () -> Unit,
    onOpenAchievements: () -> Unit,
    onOpenShareCard: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    onExportHistory: (android.content.Context) -> Unit,
    onClearHistory: () -> Unit,
    onDeleteAllData: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var showDeleteAllConfirm by remember { mutableStateOf(false) }
    var showClearHistoryConfirm by remember { mutableStateOf(false) }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Text("Settings & Privacy", style = MaterialTheme.typography.headlineMedium)
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Local-first configuration. Zero cloud accounts or remote tracking.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Floating Scroll Meter Controls
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Layers, contentDescription = null, tint = MeterAccentBlue)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Floating Scroll Meter", style = MaterialTheme.typography.titleMedium)
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Enable Floating Counter", style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    text = if (state.overlayServiceRunning) "Live overlay active • Drag to reposition"
                                    else "Shows live count over supported apps",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = state.settings.overlayEnabled,
                                onCheckedChange = onToggleOverlayEnabled,
                                modifier = Modifier.testTag("settings_overlay_switch")
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Expanded Progress Layout", style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    text = if (state.settings.overlayExpandedMode) "Shows progress (e.g. 42 / 100) + Quick Detox"
                                    else "Compact pill (e.g. 42 videos)",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = state.settings.overlayExpandedMode,
                                onCheckedChange = onToggleOverlayExpanded
                            )
                        }

                        Column {
                            Text(
                                text = "Overlay Opacity: ${(state.settings.overlayOpacity * 100).toInt()}%",
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Slider(
                                value = state.settings.overlayOpacity,
                                onValueChange = onOverlayOpacityChange,
                                valueRange = 0.35f..1.0f
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Snap to Nearest Edge", style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    text = "Automatically docks pill cleanly to the left or right edge after dragging.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = state.settings.overlaySnapToEdge,
                                onCheckedChange = onToggleOverlaySnapToEdge,
                                modifier = Modifier.testTag("settings_overlay_snap_switch")
                            )
                        }

                        OutlinedButton(
                            onClick = onResetOverlayPosition,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_overlay_reset_pos_btn")
                        ) {
                            Text("Reset Pill to Safe Corner")
                        }

                        Text("Show floating meter inside:", style = MaterialTheme.typography.labelLarge)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ShortVideoPlatform.entries.forEach { platform ->
                                FilterChip(
                                    selected = platform in state.settings.overlayVisiblePlatforms,
                                    onClick = {
                                        onToggleOverlayPlatform(
                                            platform,
                                            platform !in state.settings.overlayVisiblePlatforms
                                        )
                                    },
                                    label = { Text(platform.displayName) }
                                )
                            }
                        }

                        if (state.settings.overlayTemporarilyHiddenUntil > System.currentTimeMillis()) {
                            OutlinedButton(onClick = onUnhideOverlay, modifier = Modifier.fillMaxWidth()) {
                                Text("Show Temporarily Hidden Overlay Now")
                            }
                        }
                    }
                }
            }

            // Optional Internet Data Meter Controls
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.DataUsage, contentDescription = null, tint = AccentPurple)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Internet Data Meter (Optional)", style = MaterialTheme.typography.titleMedium)
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Measure Reels & Shorts Data", style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    text = if (state.settings.dataUsageTrackingEnabled) {
                                        "Showing Wi-Fi & mobile data (${DataUsageFormatter.format(state.todayDataBytes)} today) alongside counts"
                                    } else {
                                        "Off by default • Show internet consumed alongside video counts"
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (state.settings.dataUsageTrackingEnabled) {
                                        AccentPurple
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Switch(
                                checked = state.settings.dataUsageTrackingEnabled,
                                onCheckedChange = onToggleDataUsageTracking,
                                modifier = Modifier.testTag("settings_data_usage_switch")
                            )
                        }

                        AnimatedVisibility(visible = state.settings.dataUsageTrackingEnabled) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(
                                    text = if (state.permissions.usageAccessGranted) {
                                        "Live OS NetworkStats telemetry active (Wi-Fi + Mobile per app UID)."
                                    } else {
                                        "Using calibrated bitrate estimate. Grant Usage Access for direct OS NetworkStats byte telemetry."
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (state.permissions.usageAccessGranted) {
                                        CalmGreen
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )

                                if (!state.permissions.usageAccessGranted) {
                                    OutlinedButton(
                                        onClick = onOpenPermissions,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("settings_data_usage_grant_usage_btn")
                                    ) {
                                        Text("Grant Usage Access for Live OS Measurement")
                                    }
                                }

                                Text(
                                    text = "Fallback Bitrate Calibration (${state.settings.videoQualityPreset.subtitle})",
                                    style = MaterialTheme.typography.labelLarge
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    VideoQualityPreset.entries.forEach { preset ->
                                        FilterChip(
                                            selected = state.settings.videoQualityPreset == preset,
                                            onClick = { onVideoQualityPresetChange(preset) },
                                            label = { Text(preset.label) },
                                            modifier = Modifier.testTag("settings_quality_chip_${preset.name.lowercase()}")
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Tracking & App Selection
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Tracking & Monitored Apps", style = MaterialTheme.typography.titleMedium)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Pause All Tracking", style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    text = "Temporarily stop counting without disabling your system service.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = state.settings.trackingPaused,
                                onCheckedChange = onToggleTrackingPaused,
                                modifier = Modifier.testTag("settings_pause_tracking_switch")
                            )
                        }

                        ShortVideoPlatform.entries.forEach { platform ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(platform.feedLabel, style = MaterialTheme.typography.bodyLarge)
                                Switch(
                                    checked = platform in state.settings.enabledPlatforms,
                                    onCheckedChange = { onTogglePlatform(platform, it) }
                                )
                            }
                        }
                    }
                }
            }

            // Appearance Theme
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Appearance", style = MaterialTheme.typography.titleMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ThemePreference.entries.forEach { pref ->
                                FilterChip(
                                    selected = state.settings.themePreference == pref,
                                    onClick = { onThemeChange(pref) },
                                    label = { Text(pref.label) },
                                    modifier = Modifier.testTag("theme_chip_${pref.name.lowercase()}")
                                )
                            }
                        }
                    }
                }
            }

            // Navigation Links to Feature Screens
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                        SettingsNavRow(Icons.Filled.Security, CalmGreen, "Permissions & Privacy Status", "Manage Accessibility, Overlay, Usage Access", "settings_nav_permissions", onOpenPermissions)
                        SettingsNavRow(Icons.Filled.Flag, MeterAccentBlue, "Daily Goals & Adaptive Reduction", "Configure global and per-app limits", "settings_nav_goals", onOpenGoals)
                        SettingsNavRow(Icons.Filled.Shield, WarningAmber, "Reels/Shorts Blocking Rules", "Feed-only triggers & override settings", "settings_nav_blocking", onOpenBlocking)
                        SettingsNavRow(Icons.Filled.EmojiEvents, WarningAmber, "Streaks & Achievements", "${state.unlockedAchievements.size} badges unlocked", "settings_nav_achievements", onOpenAchievements)
                        SettingsNavRow(Icons.Filled.Share, AccentPurple, "Share Card Studio", "Generate local wellbeing summary cards", "settings_nav_share", onOpenShareCard)
                        SettingsNavRow(Icons.Filled.BugReport, MeterAccentBlue, "Detection Diagnostics Lab", "Inspect live signals, confidence & run tests", "settings_nav_diagnostics", onOpenDiagnostics)
                    }
                }
            }

            // Privacy & Local Data Management
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Local Data Ownership", style = MaterialTheme.typography.titleMedium)
                        OutlinedButton(
                            onClick = { onExportHistory(context) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_export_btn")
                        ) {
                            Icon(Icons.Filled.Download, contentDescription = null, tint = MeterAccentBlue)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Export Local History (JSON)")
                        }
                        OutlinedButton(
                            onClick = { showClearHistoryConfirm = true },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_clear_history_btn")
                        ) {
                            Text("Clear Tracking History")
                        }
                        Button(
                            onClick = { showDeleteAllConfirm = true },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.onSurface,
                                contentColor = MaterialTheme.colorScheme.surface
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_delete_all_btn")
                        ) {
                            Icon(Icons.Filled.DeleteForever, contentDescription = null, tint = RestrictedCoral)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Delete All User Data")
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }

    if (showClearHistoryConfirm) {
        AlertDialog(
            onDismissRequest = { showClearHistoryConfirm = false },
            title = { Text("Clear Tracking History?") },
            text = { Text("This deletes recorded video counts, sessions, and daily summaries while keeping your goals and rules.") },
            confirmButton = {
                Button(onClick = {
                    onClearHistory()
                    showClearHistoryConfirm = false
                }) { Text("Clear History") }
            },
            dismissButton = {
                TextButton(onClick = { showClearHistoryConfirm = false }) { Text("Cancel") }
            }
        )
    }

    if (showDeleteAllConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteAllConfirm = false },
            title = { Text("Delete All ScrollMeter Data?") },
            text = { Text("Permanently erases all local history, goals, detox records, achievements, rules, and preferences from this device.") },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.onSurface,
                        contentColor = MaterialTheme.colorScheme.surface
                    ),
                    onClick = {
                        onDeleteAllData()
                        showDeleteAllConfirm = false
                    }
                ) { Text("Delete Everything") }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteAllConfirm = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun SettingsNavRow(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    subtitle: String,
    tag: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = title, tint = iconTint)
        Spacer(modifier = Modifier.width(14.dp))
        Column {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
