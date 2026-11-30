package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.SelfImprovement
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.AccentPurple
import com.example.ui.theme.CalmGreen
import com.example.ui.theme.InstagramAccent
import com.example.ui.theme.MeterAccentBlue
import com.example.ui.theme.RestrictedCoral
import com.example.ui.theme.WarningAmber
import com.example.ui.viewmodel.StreakCelebrationEvent
import com.example.ui.viewmodel.StreakCelebrationType
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Side-by-side dedicated streak count widgets for:
 * 1) Daily Goal Achievement Streak
 * 2) Detox Streak
 */
@Composable
fun SeparateStreakWidgetsRow(
    goalCurrentStreak: Int,
    goalLongestStreak: Int,
    isTodayGoalAchieved: Boolean,
    canClaimTodayGoal: Boolean,
    isOverDailyGoal: Boolean,
    goalAchievementPulseToken: Long,
    detoxCurrentStreak: Int,
    detoxLongestStreak: Int,
    todayCompletedDetoxMinutes: Int,
    dailyDetoxGoalMinutes: Int,
    isTodayDetoxCompleted: Boolean,
    onClaimDailyGoal: () -> Unit,
    onOpenGoalStreak: () -> Unit,
    onOpenDetoxStreak: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        DailyGoalStreakWidget(
            currentStreak = goalCurrentStreak,
            longestStreak = goalLongestStreak,
            isTodayGoalAchieved = isTodayGoalAchieved,
            canClaimTodayGoal = canClaimTodayGoal,
            isOverDailyGoal = isOverDailyGoal,
            pulseToken = goalAchievementPulseToken,
            onClaimTodayGoal = onClaimDailyGoal,
            onClick = onOpenGoalStreak,
            modifier = Modifier.weight(1f)
        )
        DetoxStreakWidget(
            currentStreak = detoxCurrentStreak,
            longestStreak = detoxLongestStreak,
            todayCompletedMinutes = todayCompletedDetoxMinutes,
            dailyTargetMinutes = dailyDetoxGoalMinutes,
            isTodayDetoxCompleted = isTodayDetoxCompleted,
            onClick = onOpenDetoxStreak,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
fun DailyGoalStreakWidget(
    currentStreak: Int,
    longestStreak: Int,
    isTodayGoalAchieved: Boolean,
    canClaimTodayGoal: Boolean,
    isOverDailyGoal: Boolean,
    pulseToken: Long,
    onClaimTodayGoal: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val borderColor by animateColorAsState(
        targetValue = when {
            isTodayGoalAchieved -> CalmGreen
            isOverDailyGoal -> RestrictedCoral.copy(alpha = 0.55f)
            else -> MaterialTheme.colorScheme.outlineVariant
        },
        animationSpec = tween(durationMillis = 360),
        label = "goal_widget_border"
    )

    val ringPulse = remember { Animatable(0f) }
    val scalePulse = remember { Animatable(1f) }
    LaunchedEffect(isTodayGoalAchieved, pulseToken) {
        if (isTodayGoalAchieved) {
            ringPulse.snapTo(0f)
            launch {
                ringPulse.animateTo(1f, animationSpec = tween(durationMillis = 750, easing = FastOutSlowInEasing))
            }
            launch {
                scalePulse.animateTo(1.06f, animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy))
                scalePulse.animateTo(1f, animationSpec = spring(dampingRatio = Spring.DampingRatioLowBouncy))
            }
        }
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        shape = MaterialTheme.shapes.large,
        modifier = modifier
            .border(width = 1.dp, color = borderColor, shape = MaterialTheme.shapes.large)
            .clickable(onClick = onClick)
            .testTag("widget_goal_streak")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier.size(34.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isTodayGoalAchieved && ringPulse.value in 0.01f..0.99f) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val radius = (size.minDimension / 2f) * (0.85f + ringPulse.value * 0.55f)
                                drawCircle(
                                    color = CalmGreen.copy(alpha = (1f - ringPulse.value) * 0.65f),
                                    radius = radius,
                                    style = Stroke(width = 2.dp.toPx())
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .scale(scalePulse.value)
                                .clip(CircleShape)
                                .background(WarningAmber.copy(alpha = 0.15f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.LocalFireDepartment,
                                contentDescription = "Daily goal streak",
                                tint = WarningAmber,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Goal Streak",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                AnimatedStreakNumber(
                    count = currentStreak,
                    accentColor = if (currentStreak > 0) WarningAmber else MaterialTheme.colorScheme.onSurface,
                    tag = "goal_streak_count"
                )
                Text(
                    text = if (currentStreak == 1) "day" else "days",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 4.dp)
                )
            }

            Text(
                text = "Best: ${longestStreak}d",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            when {
                isTodayGoalAchieved -> {
                    GoalAchievedAnimationBadge(
                        label = "Goal Achieved",
                        pulseToken = pulseToken,
                        compact = true
                    )
                }
                canClaimTodayGoal -> {
                    Surface(
                        color = CalmGreen.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(999.dp))
                            .clickable(onClick = onClaimTodayGoal)
                            .testTag("goal_streak_checkin_btn")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Check,
                                contentDescription = "Claim today's daily goal",
                                tint = CalmGreen,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Claim Today",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = CalmGreen
                            )
                        }
                    }
                }
                else -> {
                    Surface(
                        color = RestrictedCoral.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Over Limit Today",
                            style = MaterialTheme.typography.labelMedium,
                            color = RestrictedCoral,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun DetoxStreakWidget(
    currentStreak: Int,
    longestStreak: Int,
    todayCompletedMinutes: Int,
    dailyTargetMinutes: Int,
    isTodayDetoxCompleted: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val safeTarget = dailyTargetMinutes.coerceAtLeast(1)
    val rawProgress = (todayCompletedMinutes.toFloat() / safeTarget.toFloat()).coerceIn(0f, 1f)
    val animatedProgress by animateFloatAsState(
        targetValue = rawProgress,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "detox_widget_progress"
    )
    val borderColor by animateColorAsState(
        targetValue = if (isTodayDetoxCompleted) CalmGreen else MaterialTheme.colorScheme.outlineVariant,
        animationSpec = tween(durationMillis = 360),
        label = "detox_widget_border"
    )

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        shape = MaterialTheme.shapes.large,
        modifier = modifier
            .border(width = 1.dp, color = borderColor, shape = MaterialTheme.shapes.large)
            .clickable(onClick = onClick)
            .testTag("widget_detox_streak")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(CalmGreen.copy(alpha = 0.15f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.SelfImprovement,
                        contentDescription = "Detox streak",
                        tint = CalmGreen,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Detox Streak",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
            }

            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                AnimatedStreakNumber(
                    count = currentStreak,
                    accentColor = if (currentStreak > 0) CalmGreen else MaterialTheme.colorScheme.onSurface,
                    tag = "detox_streak_count"
                )
                Text(
                    text = if (currentStreak == 1) "day" else "days",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 4.dp)
                )
            }

            Text(
                text = "Best: ${longestStreak}d • ${todayCompletedMinutes}m/${safeTarget}m",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )

            if (isTodayDetoxCompleted) {
                GoalAchievedAnimationBadge(
                    label = "Detox Done",
                    pulseToken = currentStreak.toLong(),
                    compact = true
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    LinearProgressIndicator(
                        progress = { animatedProgress },
                        color = CalmGreen,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(4.dp))
                    )
                    Text(
                        text = "Tap to start detox",
                        style = MaterialTheme.typography.labelSmall,
                        color = MeterAccentBlue
                    )
                }
            }
        }
    }
}

@Composable
private fun AnimatedStreakNumber(
    count: Int,
    accentColor: Color,
    tag: String
) {
    AnimatedContent(
        targetState = count,
        transitionSpec = {
            (slideInVertically { -it } + fadeIn(tween(240))) togetherWith
                (slideOutVertically { it } + fadeOut(tween(180)))
        },
        label = "streak_number_roll"
    ) { targetCount ->
        Text(
            text = "$targetCount",
            style = MaterialTheme.typography.headlineLarge,
            fontFamily = MaterialTheme.typography.displayLarge.fontFamily,
            fontWeight = FontWeight.Bold,
            color = accentColor,
            modifier = Modifier.testTag(tag)
        )
    }
}

/**
 * Smooth Goal Achieved animation pill with drawn Canvas checkmark stroke, spring bounce,
 * and expanding solid-stroke pulse ring (zero gradients).
 */
@Composable
fun GoalAchievedAnimationBadge(
    label: String,
    pulseToken: Long = 0L,
    compact: Boolean = false,
    modifier: Modifier = Modifier
) {
    val checkProgress = remember { Animatable(0f) }
    val scale = remember { Animatable(0.82f) }
    val ringExpand = remember { Animatable(0f) }

    LaunchedEffect(pulseToken, label) {
        checkProgress.snapTo(0f)
        scale.snapTo(0.84f)
        ringExpand.snapTo(0f)
        launch {
            scale.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            )
        }
        launch {
            checkProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 480, easing = FastOutSlowInEasing)
            )
        }
        launch {
            ringExpand.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 720, easing = LinearOutSlowInEasing)
            )
        }
    }

    val iconBoxSize: Dp = if (compact) 18.dp else 22.dp
    Surface(
        color = CalmGreen.copy(alpha = 0.14f),
        shape = RoundedCornerShape(999.dp),
        modifier = modifier
            .scale(scale.value)
            .border(1.dp, CalmGreen.copy(alpha = 0.45f), RoundedCornerShape(999.dp))
    ) {
        Row(
            modifier = Modifier.padding(
                horizontal = if (compact) 10.dp else 14.dp,
                vertical = if (compact) 6.dp else 8.dp
            ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier.size(iconBoxSize),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    val baseRadius = size.minDimension / 2f

                    // Expanding solid-stroke ripple ring
                    if (ringExpand.value in 0.02f..0.98f) {
                        drawCircle(
                            color = CalmGreen.copy(alpha = (1f - ringExpand.value) * 0.5f),
                            radius = baseRadius * (1f + ringExpand.value * 0.55f),
                            center = Offset(cx, cy),
                            style = Stroke(width = 1.6.dp.toPx())
                        )
                    }

                    // Solid circle background for checkmark
                    drawCircle(
                        color = CalmGreen,
                        radius = baseRadius * 0.88f,
                        center = Offset(cx, cy)
                    )

                    // Animated checkmark path drawn cleanly in two segments
                    val p = checkProgress.value
                    val start = Offset(size.width * 0.27f, size.height * 0.52f)
                    val mid = Offset(size.width * 0.44f, size.height * 0.68f)
                    val end = Offset(size.width * 0.74f, size.height * 0.35f)

                    val path = Path().apply {
                        moveTo(start.x, start.y)
                        val seg1 = (p / 0.42f).coerceIn(0f, 1f)
                        lineTo(
                            start.x + (mid.x - start.x) * seg1,
                            start.y + (mid.y - start.y) * seg1
                        )
                        if (p > 0.42f) {
                            val seg2 = ((p - 0.42f) / 0.58f).coerceIn(0f, 1f)
                            lineTo(
                                mid.x + (end.x - mid.x) * seg2,
                                mid.y + (end.y - mid.y) * seg2
                            )
                        }
                    }
                    drawPath(
                        path = path,
                        color = Color.White,
                        style = Stroke(
                            width = (if (compact) 1.8.dp else 2.2.dp).toPx(),
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round
                        )
                    )
                }
            }
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = if (compact) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = CalmGreen,
                maxLines = 1
            )
        }
    }
}

private data class CelebrationParticle(
    val angleRad: Float,
    val speedFactor: Float,
    val sizeDp: Float,
    val color: Color,
    val shapeType: Int, // 0 = circle, 1 = pill, 2 = diamond
    val spinDeg: Float
)

/**
 * Full-screen choreographed celebration overlay for Daily Goal Streak or Detox Streak updates.
 * Honors pure Black/White theme surfaces with zero gradients and crisp solid accent colors.
 */
@Composable
fun FullScreenStreakCelebrationOverlay(
    event: StreakCelebrationEvent?,
    onDismiss: () -> Unit
) {
    AnimatedVisibility(
        visible = event != null,
        enter = fadeIn(animationSpec = tween(220)) + scaleIn(
            initialScale = 0.94f,
            animationSpec = spring(dampingRatio = Spring.DampingRatioLowBouncy)
        ),
        exit = fadeOut(animationSpec = tween(200))
    ) {
        val currentEvent = event ?: return@AnimatedVisibility
        BackHandler(onBack = onDismiss)

        val isDetox = currentEvent.type == StreakCelebrationType.DETOX
        val accentColor = if (isDetox) CalmGreen else WarningAmber
        val emblemIcon = if (isDetox) Icons.Filled.SelfImprovement else Icons.Filled.LocalFireDepartment

        val burstProgress = remember(currentEvent.id) { Animatable(0f) }
        val ringSweep = remember(currentEvent.id) { Animatable(0f) }
        val emblemScale = remember(currentEvent.id) { Animatable(0.35f) }
        val contentAlpha = remember(currentEvent.id) { Animatable(0f) }
        var displayedStreak by remember(currentEvent.id) { mutableIntStateOf(currentEvent.previousStreak) }

        val particles = remember(currentEvent.id) {
            val palette = listOf(
                accentColor,
                MeterAccentBlue,
                CalmGreen,
                WarningAmber,
                AccentPurple,
                InstagramAccent
            )
            List(36) { index ->
                val angle = ((index * (360f / 36f)) + (index % 3) * 5.5f) * (PI.toFloat() / 180f)
                CelebrationParticle(
                    angleRad = angle,
                    speedFactor = 0.55f + ((index * 17) % 10) * 0.055f,
                    sizeDp = 6f + ((index * 13) % 7),
                    color = palette[index % palette.size],
                    shapeType = index % 3,
                    spinDeg = if (index % 2 == 0) 180f else -180f
                )
            }
        }

        LaunchedEffect(currentEvent.id) {
            launch {
                burstProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 1550, easing = FastOutSlowInEasing)
                )
            }
            launch {
                emblemScale.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMediumLow
                    )
                )
            }
            launch {
                delay(120L)
                ringSweep.animateTo(
                    targetValue = 360f,
                    animationSpec = tween(durationMillis = 720, easing = FastOutSlowInEasing)
                )
            }
            launch {
                delay(320L)
                displayedStreak = currentEvent.newStreak
            }
            launch {
                delay(240L)
                contentAlpha.animateTo(1f, animationSpec = tween(durationMillis = 360))
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background.copy(alpha = 0.96f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .testTag("fullscreen_streak_celebration"),
            contentAlignment = Alignment.Center
        ) {
            // Full-screen geometric shockwaves + confetti burst Canvas (strictly flat solid shapes)
            Canvas(modifier = Modifier.fillMaxSize()) {
                val center = Offset(size.width / 2f, size.height * 0.40f)
                val maxRadius = size.minDimension * 0.62f
                val p = burstProgress.value

                // 3 staggered expanding solid-stroke shockwave rings
                for (wave in 0..2) {
                    val waveProgress = ((p - wave * 0.11f) / 0.72f).coerceIn(0f, 1f)
                    if (waveProgress in 0.01f..0.99f) {
                        val ringRadius = 42.dp.toPx() + maxRadius * waveProgress
                        val ringAlpha = (1f - waveProgress) * (0.42f - wave * 0.1f)
                        drawCircle(
                            color = accentColor.copy(alpha = ringAlpha.coerceAtLeast(0f)),
                            radius = ringRadius,
                            center = center,
                            style = Stroke(width = (3.dp.toPx() * (1f - waveProgress * 0.6f)).coerceAtLeast(1f))
                        )
                    }
                }

                // Confetti burst particles with smooth deceleration + subtle gravity
                val particleAlpha = if (p < 0.72f) 1f else ((1f - p) / 0.28f).coerceIn(0f, 1f)
                if (particleAlpha > 0.01f) {
                    particles.forEach { particle ->
                        val dist = maxRadius * 1.15f * particle.speedFactor * p
                        val gravityDrop = 74.dp.toPx() * p * p
                        val px = center.x + cos(particle.angleRad) * dist
                        val py = center.y + sin(particle.angleRad) * dist + gravityDrop
                        val dim = particle.sizeDp.dp.toPx()
                        val particleColor = particle.color.copy(alpha = particleAlpha)

                        rotate(degrees = particle.spinDeg * p, pivot = Offset(px, py)) {
                            when (particle.shapeType) {
                                0 -> drawCircle(
                                    color = particleColor,
                                    radius = dim * 0.5f,
                                    center = Offset(px, py)
                                )
                                1 -> drawRoundRect(
                                    color = particleColor,
                                    topLeft = Offset(px - dim * 0.75f, py - dim * 0.35f),
                                    size = Size(dim * 1.5f, dim * 0.7f),
                                    cornerRadius = CornerRadius(dim * 0.35f, dim * 0.35f)
                                )
                                else -> {
                                    val diamond = Path().apply {
                                        moveTo(px, py - dim * 0.65f)
                                        lineTo(px + dim * 0.55f, py)
                                        lineTo(px, py + dim * 0.65f)
                                        lineTo(px - dim * 0.55f, py)
                                        close()
                                    }
                                    drawPath(path = diamond, color = particleColor)
                                }
                            }
                        }
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 460.dp)
                    .padding(horizontal = 28.dp, vertical = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                // Streak type label chip
                Surface(
                    color = accentColor.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier
                        .alpha(contentAlpha.value)
                        .border(1.dp, accentColor.copy(alpha = 0.45f), RoundedCornerShape(999.dp))
                ) {
                    Text(
                        text = currentEvent.type.badgeLabel,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = accentColor,
                        letterSpacing = 1.sp,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 7.dp)
                    )
                }

                Spacer(modifier = Modifier.height(28.dp))

                // Central emblem with sweeping 360-degree progress ring
                Box(
                    modifier = Modifier
                        .size(148.dp)
                        .scale(emblemScale.value),
                    contentAlignment = Alignment.Center
                ) {
                    val trackColor = MaterialTheme.colorScheme.outlineVariant
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val stroke = 8.dp.toPx()
                        val inset = stroke / 2f
                        val arcSize = Size(size.width - stroke, size.height - stroke)
                        drawArc(
                            color = trackColor,
                            startAngle = -90f,
                            sweepAngle = 360f,
                            useCenter = false,
                            topLeft = Offset(inset, inset),
                            size = arcSize,
                            style = Stroke(width = stroke, cap = StrokeCap.Round)
                        )
                        drawArc(
                            color = accentColor,
                            startAngle = -90f,
                            sweepAngle = ringSweep.value,
                            useCenter = false,
                            topLeft = Offset(inset, inset),
                            size = arcSize,
                            style = Stroke(width = stroke, cap = StrokeCap.Round)
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(112.dp)
                            .clip(CircleShape)
                            .background(accentColor.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = emblemIcon,
                            contentDescription = currentEvent.type.title,
                            tint = accentColor,
                            modifier = Modifier.size(56.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))

                // Animated slot transition from previous streak -> new streak
                AnimatedContent(
                    targetState = displayedStreak,
                    transitionSpec = {
                        (slideInVertically(
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                stiffness = Spring.StiffnessMediumLow
                            )
                        ) { it } + fadeIn(tween(260))) togetherWith
                            (slideOutVertically(animationSpec = tween(220)) { -it } + fadeOut(tween(180)))
                    },
                    label = "fullscreen_streak_count_flip"
                ) { count ->
                    Text(
                        text = "$count",
                        style = MaterialTheme.typography.displayLarge.copy(fontSize = 68.sp),
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.testTag("streak_celebration_count")
                    )
                }

                Text(
                    text = if (currentEvent.newStreak == 1) "DAY STREAK" else "DAYS STREAK",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.6.sp,
                    color = accentColor
                )

                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.alpha(contentAlpha.value)
                ) {
                    val delta = (currentEvent.newStreak - currentEvent.previousStreak).coerceAtLeast(1)
                    Surface(
                        color = accentColor,
                        shape = RoundedCornerShape(999.dp)
                    ) {
                        Text(
                            text = "+$delta DAY",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                        )
                    }
                    if (currentEvent.isNewBest) {
                        Surface(
                            color = WarningAmber.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier.border(
                                1.dp,
                                WarningAmber.copy(alpha = 0.55f),
                                RoundedCornerShape(999.dp)
                            )
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.EmojiEvents,
                                    contentDescription = "New personal best",
                                    tint = WarningAmber,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "NEW PERSONAL BEST",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = WarningAmber
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                Text(
                    text = currentEvent.subtitle,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.alpha(contentAlpha.value)
                )

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = "Personal Best: ${currentEvent.longestStreak} ${if (currentEvent.longestStreak == 1) "day" else "days"}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.alpha(contentAlpha.value)
                )

                Spacer(modifier = Modifier.height(34.dp))

                Button(
                    onClick = onDismiss,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.onBackground,
                        contentColor = MaterialTheme.colorScheme.background
                    ),
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .alpha(contentAlpha.value)
                        .testTag("streak_celebration_continue_btn")
                ) {
                    Text(
                        text = "Keep Going",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}
