package com.example.ui.achievements

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.SelfImprovement
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.domain.model.AchievementType
import com.example.domain.model.ShareCardTheme
import com.example.domain.model.ShareCardType
import com.example.domain.usecase.GenerateShareCardUseCase
import com.example.ui.theme.CalmGreen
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

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Streaks & Achievements") },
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
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Separate Streak Hero Cards: Daily Goal Streak & Detox Streak
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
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
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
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
                text = "Milestones (${unlockedSet.size} / ${AchievementType.entries.size})",
                style = MaterialTheme.typography.titleMedium
            )

            AchievementType.entries.forEach { achievement ->
                val isUnlocked = achievement.name in unlockedSet
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = if (isUnlocked) MaterialTheme.colorScheme.surface
                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                    ),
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
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(
                                    if (isUnlocked) CalmGreen.copy(alpha = 0.16f)
                                    else MaterialTheme.colorScheme.outlineVariant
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
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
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
        topBar = {
            TopAppBar(
                title = { Text("Share Progress Card") },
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
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Live Card Preview (strictly flat monochrome, no gradient)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.large)
                    .background(cardBgColor)
                    .border(1.dp, cardBorderColor, MaterialTheme.shapes.large)
                    .padding(24.dp)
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

            // Card Type selector
            Text("Card Style", style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ShareCardType.entries.take(2).forEach { type ->
                    FilterChip(
                        selected = cardType == type,
                        onClick = { cardType = type },
                        label = { Text(type.label) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ShareCardType.entries.drop(2).forEach { type ->
                    FilterChip(
                        selected = cardType == type,
                        onClick = { cardType = type },
                        label = { Text(type.label) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Theme selector
            Text("Card Theme", style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ShareCardTheme.entries.forEach { theme ->
                    FilterChip(
                        selected = cardTheme == theme,
                        onClick = { cardTheme = theme },
                        label = { Text(theme.label) }
                    )
                }
            }

            // Display name & privacy toggle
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
                    Text("Hide per-app breakdown", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "Shares only the headline total without Instagram/YouTube/Facebook counts.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = state.settings.hideExactBreakdownOnShare,
                    onCheckedChange = onHideBreakdownChange
                )
            }

            // Share & Save buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = { onShareCard(context, cardType, cardTheme) },
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("share_card_send_btn")
                ) {
                    Icon(Icons.Filled.Share, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Share via Sheet")
                }
                OutlinedButton(
                    onClick = { onSaveCard(context, cardType, cardTheme) },
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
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
