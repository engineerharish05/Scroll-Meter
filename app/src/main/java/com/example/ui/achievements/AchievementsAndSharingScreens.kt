package com.example.ui.achievements

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.SelfImprovement
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.model.AchievementType
import com.example.domain.model.ShareCardTheme
import com.example.domain.model.ShareCardType
import com.example.domain.usecase.EvaluateGamificationUseCase
import com.example.domain.usecase.GenerateShareCardUseCase
import com.example.ui.components.LuminousProgressBar
import com.example.ui.components.NeumorphicChip
import com.example.ui.components.NeumorphicGlassCard
import com.example.ui.components.NeumorphicWell
import com.example.ui.theme.AccentPurple
import com.example.ui.theme.CalmGreen
import com.example.ui.theme.LocalNeumorphicGlassPalette
import com.example.ui.theme.MeterAccentBlue
import com.example.ui.theme.WarningAmber
import com.example.ui.viewmodel.ScrollMeterUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AchievementsScreen(
    state: ScrollMeterUiState,
    onBack: () -> Unit
) {
    val unlockedSet = remember(state.unlockedAchievements) {
        state.unlockedAchievements.map { it.achievementType }.toSet()
    }
    val gamification = state.gamification
    val palette = LocalNeumorphicGlassPalette.current
    val levelAccent = when {
        gamification.level >= 10 -> WarningAmber
        gamification.level >= 5 -> AccentPurple
        else -> MeterAccentBlue
    }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                title = { Text("Rank & Trophy Vault") },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("achievements_back_btn")) {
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
            // Focus Rank Crest & XP Ladder Card
            NeumorphicGlassCard(
                cornerRadius = 26.dp,
                accentGlow = levelAccent,
                elevated = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("achievements_rank_card")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier.size(102.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val stroke = 7.dp.toPx()
                            val inset = stroke / 2f
                            val arcSize = Size(size.width - stroke, size.height - stroke)
                            drawArc(
                                color = palette.glassWell,
                                startAngle = -90f,
                                sweepAngle = 360f,
                                useCenter = false,
                                topLeft = Offset(inset, inset),
                                size = arcSize,
                                style = Stroke(width = stroke)
                            )
                            drawArc(
                                color = levelAccent,
                                startAngle = -90f,
                                sweepAngle = (360f * gamification.levelProgress).coerceAtLeast(18f),
                                useCenter = false,
                                topLeft = Offset(inset, inset),
                                size = arcSize,
                                style = Stroke(width = stroke, cap = StrokeCap.Round)
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(76.dp)
                                .clip(CircleShape)
                                .background(levelAccent.copy(alpha = if (palette.isDark) 0.22f else 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = "LEVEL",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                    color = levelAccent,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "${gamification.level}",
                                    style = MaterialTheme.typography.headlineLarge,
                                    fontFamily = MaterialTheme.typography.displayLarge.fontFamily,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = gamification.rankTitle,
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    NeumorphicWell(cornerRadius = 999.dp, accentBorder = levelAccent) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Bolt,
                                contentDescription = "Total XP",
                                tint = levelAccent,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "${gamification.totalXp} Total Focus XP",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = levelAccent
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    LuminousProgressBar(
                        progress = gamification.levelProgress,
                        accentColor = levelAccent,
                        modifier = Modifier.fillMaxWidth(),
                        height = 9.dp
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "${gamification.xpIntoCurrentLevel} / ${gamification.xpRequiredForNextLevel} XP",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "${gamification.xpToNextLevel} XP to Level ${gamification.level + 1}",
                            style = MaterialTheme.typography.labelSmall,
                            color = levelAccent,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        XpSourceWell(
                            icon = Icons.Filled.Flag,
                            tint = MeterAccentBlue,
                            label = "Goal Days",
                            value = "+${gamification.xpBreakdown.goalDaysXp}",
                            modifier = Modifier.weight(1f)
                        )
                        XpSourceWell(
                            icon = Icons.Filled.SelfImprovement,
                            tint = CalmGreen,
                            label = "Detox",
                            value = "+${gamification.xpBreakdown.detoxMinutesXp}",
                            modifier = Modifier.weight(1f)
                        )
                        XpSourceWell(
                            icon = Icons.Filled.LocalFireDepartment,
                            tint = WarningAmber,
                            label = "Streaks",
                            value = "+${gamification.xpBreakdown.streakBonusXp}",
                            modifier = Modifier.weight(1f)
                        )
                        XpSourceWell(
                            icon = Icons.Filled.EmojiEvents,
                            tint = AccentPurple,
                            label = "Badges",
                            value = "+${gamification.xpBreakdown.achievementsXp}",
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Separate Streak Hero Cards: Daily Goal Streak & Detox Streak
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                NeumorphicGlassCard(
                    cornerRadius = 22.dp,
                    accentGlow = if (state.streak.currentStreak > 0) WarningAmber else null,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("achievements_goal_streak_card")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            Icons.Filled.LocalFireDepartment,
                            contentDescription = "Daily goal streak",
                            tint = WarningAmber,
                            modifier = Modifier.size(28.dp)
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "${state.streak.currentStreak}d",
                            style = MaterialTheme.typography.displayMedium
                        )
                        Text("Daily Goal Streak", style = MaterialTheme.typography.labelMedium)
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "Best: ${state.streak.longestStreak}d",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                NeumorphicGlassCard(
                    cornerRadius = 22.dp,
                    accentGlow = if (state.streak.detoxCurrentStreak > 0) CalmGreen else null,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("achievements_detox_streak_card")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            Icons.Filled.SelfImprovement,
                            contentDescription = "Detox streak",
                            tint = CalmGreen,
                            modifier = Modifier.size(28.dp)
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "${state.streak.detoxCurrentStreak}d",
                            style = MaterialTheme.typography.displayMedium
                        )
                        Text("Detox Streak", style = MaterialTheme.typography.labelMedium)
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "Best: ${state.streak.detoxLongestStreak}d",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Text(
                text = "Missing a day never erases your progress—every mindful reset counts.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Text(
                text = "Trophies & Milestones (${unlockedSet.size} / ${AchievementType.entries.size})",
                style = MaterialTheme.typography.titleMedium
            )

            AchievementType.entries.forEach { achievement ->
                val isUnlocked = achievement.name in unlockedSet
                NeumorphicGlassCard(
                    cornerRadius = 20.dp,
                    accentGlow = if (isUnlocked) CalmGreen else null,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(
                                    if (isUnlocked) CalmGreen.copy(alpha = 0.18f)
                                    else palette.glassWell
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (isUnlocked) Icons.Filled.CheckCircle else Icons.Filled.Lock,
                                contentDescription = if (isUnlocked) "Unlocked" else "Locked",
                                tint = if (isUnlocked) CalmGreen else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(achievement.title, style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = achievement.description,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        NeumorphicWell(
                            cornerRadius = 999.dp,
                            accentBorder = if (isUnlocked) CalmGreen else null
                        ) {
                            Text(
                                text = "+${EvaluateGamificationUseCase.XP_PER_ACHIEVEMENT} XP",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (isUnlocked) CalmGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun XpSourceWell(
    icon: ImageVector,
    tint: Color,
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    NeumorphicWell(cornerRadius = 14.dp, modifier = modifier) {
        Column(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = tint,
                modifier = Modifier.size(14.dp)
            )
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ShareCardPreviewScreen(
    state: ScrollMeterUiState,
    buildCardInput: (ShareCardType, ShareCardTheme) -> GenerateShareCardUseCase.ShareCardInput,
    onDisplayNameChange: (String) -> Unit,
    onHideBreakdownChange: (Boolean) -> Unit,
    onShareCard: (android.content.Context, ShareCardType, ShareCardTheme) -> Unit,
    onSaveCard: (android.content.Context, ShareCardType, ShareCardTheme) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var cardType by remember { mutableStateOf(ShareCardType.DAILY_REPORT) }
    var cardTheme by remember { mutableStateOf(ShareCardTheme.INDIGO_CALM) }
    var nameInput by remember(state.settings.displayName) { mutableStateOf(state.settings.displayName) }

    val cardData = buildCardInput(cardType, cardTheme)

    val cardBgColor: Color
    val cardBorderColor: Color
    val badgeBgColor: Color
    val badgeTextColor: Color
    val cardPrimaryText: Color
    val cardSecondaryText: Color
    val cardDividerColor: Color

    when (cardTheme) {
        ShareCardTheme.INDIGO_CALM -> {
            cardBgColor = Color(0xFF0A0A0A)
            cardBorderColor = Color(0xFF333333)
            badgeBgColor = Color.White
            badgeTextColor = Color(0xFF0A0A0A)
            cardPrimaryText = Color.White
            cardSecondaryText = Color(0xFFB3B3B3)
            cardDividerColor = Color(0xFF333333)
        }
        ShareCardTheme.MIDNIGHT_SLATE -> {
            cardBgColor = Color(0xFF262626)
            cardBorderColor = Color(0xFF4D4D4D)
            badgeBgColor = Color(0xFFE5E5E5)
            badgeTextColor = Color(0xFF141414)
            cardPrimaryText = Color(0xFFFAFAFA)
            cardSecondaryText = Color(0xFFC4C4C4)
            cardDividerColor = Color(0xFF4D4D4D)
        }
        ShareCardTheme.SAGE_MINIMAL -> {
            cardBgColor = Color.White
            cardBorderColor = Color(0xFFD4D4D4)
            badgeBgColor = Color(0xFF0A0A0A)
            badgeTextColor = Color.White
            cardPrimaryText = Color(0xFF0A0A0A)
            cardSecondaryText = Color(0xFF525252)
            cardDividerColor = Color(0xFFD4D4D4)
        }
    }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                title = { Text("Share Progress Card") },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("share_back_btn")) {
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
            // Live Card Preview inside frosted frame
            NeumorphicGlassCard(
                cornerRadius = 26.dp,
                elevated = true,
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(10.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(cardBgColor)
                        .border(1.dp, cardBorderColor, RoundedCornerShape(20.dp))
                        .padding(22.dp)
                        .testTag("share_card_preview_box")
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(badgeBgColor)
                                .padding(horizontal = 12.dp, vertical = 5.dp)
                        ) {
                            Text(
                                text = cardType.label.uppercase(),
                                style = MaterialTheme.typography.labelMedium,
                                color = badgeTextColor
                            )
                        }
                        if (cardData.displayName.isNotBlank()) {
                            Text(
                                text = cardData.displayName,
                                style = MaterialTheme.typography.bodyMedium,
                                color = cardSecondaryText
                            )
                        }
                        Text(
                            text = cardData.primaryMetric,
                            style = MaterialTheme.typography.displayLarge,
                            color = cardPrimaryText
                        )
                        Text(
                            text = cardData.headline,
                            style = MaterialTheme.typography.titleLarge,
                            color = cardPrimaryText
                        )
                        Text(
                            text = cardData.subline,
                            style = MaterialTheme.typography.bodyMedium,
                            color = cardSecondaryText
                        )
                        HorizontalDivider(color = cardDividerColor)
                        Text(
                            text = if (cardData.hideBreakdown) "Tracked locally with ScrollMeter" else cardData.footerBreakdown,
                            style = MaterialTheme.typography.labelMedium,
                            color = cardSecondaryText
                        )
                        Text(
                            text = "ScrollMeter • Count every scroll.",
                            style = MaterialTheme.typography.labelLarge,
                            color = cardPrimaryText
                        )
                    }
                }
            }

            // Card Controls
            NeumorphicGlassCard(cornerRadius = 22.dp, modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("Card Style", style = MaterialTheme.typography.titleMedium)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ShareCardType.entries.forEach { type ->
                            NeumorphicChip(
                                label = type.label,
                                selected = cardType == type,
                                onClick = { cardType = type },
                                accentColor = AccentPurple
                            )
                        }
                    }

                    Text("Card Theme", style = MaterialTheme.typography.titleMedium)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ShareCardTheme.entries.forEach { theme ->
                            NeumorphicChip(
                                label = theme.label,
                                selected = cardTheme == theme,
                                onClick = { cardTheme = theme },
                                accentColor = MeterAccentBlue
                            )
                        }
                    }

                    OutlinedTextField(
                        value = nameInput,
                        onValueChange = {
                            nameInput = it
                            onDisplayNameChange(it)
                        },
                        label = { Text("Display name (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Hide per-app breakdown", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "Shares only the headline total without Instagram/YouTube/Facebook counts.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Switch(
                            checked = state.settings.hideExactBreakdownOnShare,
                            onCheckedChange = onHideBreakdownChange
                        )
                    }
                }
            }

            // Share & Save buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = { onShareCard(context, cardType, cardTheme) },
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .testTag("share_card_send_btn")
                ) {
                    Icon(Icons.Filled.Share, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Share via Sheet")
                }
                OutlinedButton(
                    onClick = { onSaveCard(context, cardType, cardTheme) },
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .testTag("share_card_save_btn")
                ) {
                    Icon(Icons.Filled.Download, contentDescription = null, tint = MeterAccentBlue)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Save Image")
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
