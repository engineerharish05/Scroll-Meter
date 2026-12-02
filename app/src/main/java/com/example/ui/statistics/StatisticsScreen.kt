package com.example.ui.statistics

import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.database.entity.DailySummaryEntity
import com.example.domain.model.ShortVideoPlatform
import com.example.tracking.network.DataUsageFormatter
import com.example.tracking.network.ShortVideoDataUsageCalculator
import com.example.ui.components.LuminousProgressBar
import com.example.ui.components.NeumorphicChip
import com.example.ui.components.NeumorphicGlassCard
import com.example.ui.components.NeumorphicWell
import com.example.ui.theme.AccentPurple
import com.example.ui.theme.CalmGreen
import com.example.ui.theme.FacebookAccent
import com.example.ui.theme.InstagramAccent
import com.example.ui.theme.LocalNeumorphicGlassPalette
import com.example.ui.theme.MeterAccentBlue
import com.example.ui.theme.RestrictedCoral
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.YouTubeAccent
import com.example.ui.viewmodel.ScrollMeterUiState
import com.example.utils.DateTimeUtils

@Composable
fun StatisticsScreen(
    state: ScrollMeterUiState,
    modifier: Modifier = Modifier
) {
    var selectedRange by remember { mutableIntStateOf(1) } // 0 = Today, 1 = 7 Days, 2 = 30 Days
    val rangeLabels = listOf("Today", "7 Days", "30 Days")

    val summariesDesc = state.recentSummaries
    val activeSummaries = remember(summariesDesc, selectedRange) {
        when (selectedRange) {
            0 -> summariesDesc.take(1)
            1 -> summariesDesc.take(7).reversed()
            else -> summariesDesc.take(30).reversed()
        }
    }

    val totalVideos = activeSummaries.sumOf { it.totalVideos }
    val igTotal = activeSummaries.sumOf { it.instagramCount }
    val ytTotal = activeSummaries.sumOf { it.youtubeCount }
    val fbTotal = activeSummaries.sumOf { it.facebookCount }
    val trackedDays = activeSummaries.count { it.totalVideos > 0 }
    val avgPerDay = if (trackedDays > 0) totalVideos / trackedDays else 0
    val goalSuccessDays = activeSummaries.count { it.totalVideos > 0 && it.goalAchieved }
    val goalSuccessRate = if (trackedDays > 0) (goalSuccessDays * 100) / trackedDays else 0
    val baseline = state.goal.baseline.coerceAtLeast(1)
    val reductionFromBaselinePct = if (trackedDays > 0) {
        (((baseline - avgPerDay).toFloat() / baseline.toFloat()) * 100f).toInt()
    } else {
        0
    }

    val showDataUsage = state.settings.dataUsageTrackingEnabled
    val qualityPreset = state.settings.videoQualityPreset
    val totalDataBytes = activeSummaries.sumOf {
        ShortVideoDataUsageCalculator.resolveSummaryTotalBytes(it, qualityPreset)
    }
    val igDataBytes = activeSummaries.sumOf {
        ShortVideoDataUsageCalculator.resolveSummaryPlatformBytes(it, ShortVideoPlatform.INSTAGRAM, qualityPreset)
    }
    val ytDataBytes = activeSummaries.sumOf {
        ShortVideoDataUsageCalculator.resolveSummaryPlatformBytes(it, ShortVideoPlatform.YOUTUBE, qualityPreset)
    }
    val fbDataBytes = activeSummaries.sumOf {
        ShortVideoDataUsageCalculator.resolveSummaryPlatformBytes(it, ShortVideoPlatform.FACEBOOK, qualityPreset)
    }
    val avgDataPerDay = if (trackedDays > 0) totalDataBytes / trackedDays else 0L
    val avgDataPerVideo = if (totalVideos > 0) totalDataBytes / totalVideos else 0L
    val hasOsMeasuredData = activeSummaries.any { it.hasOsMeasuredData }

    val avgVideosPerSession = if (state.recentSessions.isNotEmpty()) {
        state.recentSessions.sumOf { it.videoCount } / state.recentSessions.size
    } else {
        0
    }
    val avgSessionDurationSec = if (state.recentSessions.isNotEmpty()) {
        state.recentSessions.sumOf { it.durationSeconds } / state.recentSessions.size
    } else {
        0L
    }

    val hourlyBuckets = remember(state.hourlyBuckets, state.todayEvents, selectedRange) {
        val todayKey = DateTimeUtils.dayKey(System.currentTimeMillis())
        val sinceKey = when (selectedRange) {
            0 -> todayKey
            1 -> DateTimeUtils.dayKeyOffset(todayKey, -6)
            else -> DateTimeUtils.dayKeyOffset(todayKey, -29)
        }
        val fromBuckets = com.example.data.repository.ScrollAnalyticsAggregator.aggregateHourlyArray(
            buckets = state.hourlyBuckets,
            sinceDate = sinceKey
        )
        if (fromBuckets.any { it > 0 }) {
            fromBuckets
        } else {
            IntArray(24).also { arr ->
                state.todayEvents.filter { !it.isManualCorrection }.forEach { ev ->
                    val hour = DateTimeUtils.hourOfDay(ev.timestamp).coerceIn(0, 23)
                    arr[hour]++
                }
            }
        }
    }
    val peakHour = remember(hourlyBuckets) {
        val maxVal = hourlyBuckets.maxOrNull() ?: 0
        if (maxVal == 0) null else hourlyBuckets.indexOfFirst { it == maxVal }
    }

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
                    text = "Statistics",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Calculated strictly from locally recorded database events.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    rangeLabels.forEachIndexed { idx, label ->
                        NeumorphicChip(
                            label = label,
                            selected = selectedRange == idx,
                            onClick = { selectedRange = idx },
                            accentColor = AccentPurple,
                            modifier = Modifier.testTag("stats_range_$idx")
                        )
                    }
                }
            }

            if (activeSummaries.isEmpty() || totalVideos == 0) {
                item {
                    NeumorphicGlassCard(
                        cornerRadius = 24.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.Filled.BarChart,
                                contentDescription = "Empty statistics",
                                tint = MeterAccentBlue
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = "No history recorded yet",
                                style = MaterialTheme.typography.titleLarge
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Charts, hourly activity, and baseline trends remain empty until real sessions are tracked on your device.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                // Summary KPI Grid
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        KpiCard("Total Videos", "$totalVideos", "Avg $avgPerDay/day", MeterAccentBlue, Modifier.weight(1f))
                        KpiCard("Goal Success", "$goalSuccessRate%", "$goalSuccessDays/$trackedDays days", CalmGreen, Modifier.weight(1f))
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        KpiCard(
                            "Avg Session",
                            "$avgVideosPerSession vids",
                            DateTimeUtils.formatDurationShort(avgSessionDurationSec),
                            AccentPurple,
                            Modifier.weight(1f)
                        )
                        KpiCard(
                            "vs Baseline",
                            if (reductionFromBaselinePct >= 0) "-$reductionFromBaselinePct%" else "+${-reductionFromBaselinePct}%",
                            "Base: $baseline/day",
                            if (reductionFromBaselinePct >= 0) CalmGreen else RestrictedCoral,
                            Modifier.weight(1f)
                        )
                    }
                    if (showDataUsage) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("stats_data_usage_kpi_row"),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            KpiCard(
                                title = "Internet Used",
                                value = DataUsageFormatter.format(totalDataBytes),
                                subtitle = "Avg ${DataUsageFormatter.format(avgDataPerDay)}/day",
                                accentColor = AccentPurple,
                                modifier = Modifier.weight(1f)
                            )
                            KpiCard(
                                title = "Per Video Avg",
                                value = DataUsageFormatter.format(avgDataPerVideo),
                                subtitle = if (hasOsMeasuredData) "OS NetworkStats" else "${qualityPreset.label} Est.",
                                accentColor = MeterAccentBlue,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                // Daily Consumption Bar Chart inside Recessed Glass Well
                item {
                    DailyHistoryChartCard(summaries = activeSummaries)
                }

                // Per-App Breakdown Bar
                item {
                    NeumorphicGlassCard(
                        cornerRadius = 24.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(
                                text = if (showDataUsage) "Per-Platform Videos & Data" else "Per-Platform Breakdown",
                                style = MaterialTheme.typography.titleMedium
                            )
                            val denom = totalVideos.coerceAtLeast(1).toFloat()
                            PlatformShareRow(
                                label = "Instagram Reels",
                                count = igTotal,
                                fraction = igTotal / denom,
                                color = InstagramAccent,
                                dataLabel = if (showDataUsage) DataUsageFormatter.format(igDataBytes) else null
                            )
                            PlatformShareRow(
                                label = "YouTube Shorts",
                                count = ytTotal,
                                fraction = ytTotal / denom,
                                color = YouTubeAccent,
                                dataLabel = if (showDataUsage) DataUsageFormatter.format(ytDataBytes) else null
                            )
                            PlatformShareRow(
                                label = "Facebook Reels",
                                count = fbTotal,
                                fraction = fbTotal / denom,
                                color = FacebookAccent,
                                dataLabel = if (showDataUsage) DataUsageFormatter.format(fbDataBytes) else null
                            )
                        }
                    }
                }

                // Most Active Hours
                item {
                    HourlyActivityCard(
                        hourlyBuckets = hourlyBuckets,
                        peakHour = peakHour,
                        rangeLabel = rangeLabels[selectedRange]
                    )
                }
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun KpiCard(
    title: String,
    value: String,
    subtitle: String,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    NeumorphicGlassCard(
        cornerRadius = 20.dp,
        accentGlow = accentColor,
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(5.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.headlineMedium,
                fontFamily = MaterialTheme.typography.displayLarge.fontFamily,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = accentColor,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun DailyHistoryChartCard(summaries: List<DailySummaryEntity>) {
    val achievedColor = CalmGreen
    val exceededColor = RestrictedCoral
    val maxCount = (summaries.maxOfOrNull { maxOf(it.totalVideos, it.goal) } ?: 10).coerceAtLeast(10)

    NeumorphicGlassCard(
        cornerRadius = 24.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text("Usage Trend", style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Emerald bars stayed within your daily goal; coral bars exceeded it.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(12.dp))

            NeumorphicWell(
                cornerRadius = 18.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(150.dp)
                        .padding(horizontal = 10.dp, vertical = 12.dp)
                ) {
                    val count = summaries.size.coerceAtLeast(1)
                    val slotWidth = size.width / count
                    val barWidth = (slotWidth * 0.56f).coerceIn(6.dp.toPx(), 28.dp.toPx())

                    summaries.forEachIndexed { idx, summary ->
                        val ratio = (summary.totalVideos.toFloat() / maxCount.toFloat()).coerceIn(0.04f, 1f)
                        val barHeight = size.height * ratio
                        val x = idx * slotWidth + (slotWidth - barWidth) / 2f
                        val y = size.height - barHeight
                        val color = if (summary.goalAchieved) achievedColor else exceededColor
                        // Soft luminous glow behind bar
                        drawRoundRect(
                            color = color.copy(alpha = 0.22f),
                            topLeft = Offset(x - 2.dp.toPx(), y - 2.dp.toPx()),
                            size = Size(barWidth + 4.dp.toPx(), barHeight + 2.dp.toPx()),
                            cornerRadius = CornerRadius(7.dp.toPx(), 7.dp.toPx())
                        )
                        drawRoundRect(
                            color = color,
                            topLeft = Offset(x, y),
                            size = Size(barWidth, barHeight),
                            cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = summaries.first().date,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = summaries.last().date,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun PlatformShareRow(
    label: String,
    count: Int,
    fraction: Float,
    color: Color,
    dataLabel: String? = null
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, style = MaterialTheme.typography.bodyMedium)
            Text(
                text = if (dataLabel != null) {
                    "$count • $dataLabel (${(fraction * 100).toInt()}%)"
                } else {
                    "$count (${(fraction * 100).toInt()}%)"
                },
                style = MaterialTheme.typography.labelLarge
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        LuminousProgressBar(
            progress = fraction,
            accentColor = color,
            modifier = Modifier.fillMaxWidth(),
            height = 8.dp
        )
    }
}

@Composable
private fun HourlyActivityCard(hourlyBuckets: IntArray, peakHour: Int?, rangeLabel: String) {
    val palette = LocalNeumorphicGlassPalette.current
    val activeColor = MeterAccentBlue
    val peakColor = WarningAmber
    val emptyColor = if (palette.isDark) Color(0xFF1F2430) else Color(0xFFCDD5E1)
    val maxBucket = (hourlyBuckets.maxOrNull() ?: 1).coerceAtLeast(1)

    NeumorphicGlassCard(
        cornerRadius = 24.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Most Active Hours ($rangeLabel)", style = MaterialTheme.typography.titleMedium)
                NeumorphicWell(cornerRadius = 999.dp, accentBorder = if (peakHour != null) WarningAmber else null) {
                    Text(
                        text = peakHour?.let { String.format("%02d:00", it) } ?: "—",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = WarningAmber,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            NeumorphicWell(
                cornerRadius = 16.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(80.dp)
                        .padding(horizontal = 10.dp, vertical = 10.dp)
                ) {
                    val slot = size.width / 24f
                    val barW = (slot * 0.65f).coerceAtLeast(3.dp.toPx())
                    hourlyBuckets.forEachIndexed { hr, value ->
                        val h = if (value == 0) 6.dp.toPx() else (size.height * (value.toFloat() / maxBucket)).coerceAtLeast(10.dp.toPx())
                        val barTint = when {
                            value == 0 -> emptyColor
                            hr == peakHour -> peakColor
                            else -> activeColor
                        }
                        drawRoundRect(
                            color = barTint,
                            topLeft = Offset(hr * slot + (slot - barW) / 2f, size.height - h),
                            size = Size(barW, h),
                            cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("00:00", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("06:00", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("12:00", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("18:00", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("23:00", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
