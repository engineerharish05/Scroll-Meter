package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.SelfImprovement
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.usecase.DailyQuest
import com.example.domain.usecase.DailyQuestId
import com.example.domain.usecase.GamificationState
import com.example.ui.theme.AccentPurple
import com.example.ui.theme.CalmGreen
import com.example.ui.theme.LocalNeumorphicGlassPalette
import com.example.ui.theme.MeterAccentBlue
import com.example.ui.theme.WarningAmber

/**
 * Atmospheric monochrome glass backdrop with subtle radial light fields so frosted cards
 * exhibit realistic specular depth in both Light (Alabaster Frost) and Dark (Obsidian Frost).
 */
@Composable
fun GlassmorphicAtmosphereBackdrop(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val palette = LocalNeumorphicGlassPalette.current
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(palette.backdropBase)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height

            // Top-left luminous frost halo
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        palette.backdropMistPrimary.copy(alpha = if (palette.isDark) 0.55f else 0.85f),
                        Color.Transparent
                    ),
                    center = Offset(w * 0.14f, h * 0.08f),
                    radius = w * 0.85f
                ),
                radius = w * 0.85f,
                center = Offset(w * 0.14f, h * 0.08f)
            )

            // Subtle mid-right cool mist orb
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        palette.backdropMistAccent.copy(alpha = if (palette.isDark) 0.24f else 0.14f),
                        Color.Transparent
                    ),
                    center = Offset(w * 0.88f, h * 0.34f),
                    radius = w * 0.72f
                ),
                radius = w * 0.72f,
                center = Offset(w * 0.88f, h * 0.34f)
            )

            // Bottom-left calm depth orb
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        palette.backdropMistSecondary.copy(alpha = if (palette.isDark) 0.45f else 0.65f),
                        Color.Transparent
                    ),
                    center = Offset(w * 0.22f, h * 0.84f),
                    radius = w * 0.82f
                ),
                radius = w * 0.82f,
                center = Offset(w * 0.22f, h * 0.84f)
            )
        }
        content()
    }
}

/**
 * Embossed Neumorphic Glassmorphism Card:
 * - Multi-step soft dual shadows (top-left light highlight + bottom-right cast depth)
 * - Frosted translucent surface gradient
 * - Specular diagonal rim highlight (with optional luminous accent aura)
 * - Tactile spring press scale when clickable
 */
@Composable
fun NeumorphicGlassCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 24.dp,
    accentGlow: Color? = null,
    elevated: Boolean = false,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val palette = LocalNeumorphicGlassPalette.current
    val shape = RoundedCornerShape(cornerRadius)
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (onClick != null && isPressed) 0.975f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "neu_card_scale"
    )

    val baseFill = if (elevated) palette.glassSurfaceElevated else palette.glassSurface
    val fillBrush = remember(palette, elevated, accentGlow) {
        val topLeftColor = if (accentGlow != null) {
            baseFill.copy(alpha = (baseFill.alpha + 0.06f).coerceAtMost(0.96f))
        } else {
            baseFill.copy(alpha = (baseFill.alpha + 0.05f).coerceAtMost(0.95f))
        }
        val bottomRightColor = if (accentGlow != null) {
            Color(
                red = (baseFill.red * 0.92f + accentGlow.red * 0.08f).coerceIn(0f, 1f),
                green = (baseFill.green * 0.92f + accentGlow.green * 0.08f).coerceIn(0f, 1f),
                blue = (baseFill.blue * 0.92f + accentGlow.blue * 0.08f).coerceIn(0f, 1f),
                alpha = baseFill.alpha
            )
        } else {
            baseFill.copy(alpha = (baseFill.alpha - 0.08f).coerceAtLeast(0.65f))
        }
        Brush.linearGradient(
            colors = listOf(topLeftColor, bottomRightColor)
        )
    }

    val rimBrush = remember(palette, accentGlow) {
        if (accentGlow != null) {
            Brush.linearGradient(
                colors = listOf(
                    accentGlow.copy(alpha = if (palette.isDark) 0.58f else 0.52f),
                    palette.glassRimStart.copy(alpha = if (palette.isDark) 0.25f else 0.72f),
                    accentGlow.copy(alpha = if (palette.isDark) 0.22f else 0.26f)
                )
            )
        } else {
            Brush.linearGradient(
                colors = listOf(
                    palette.glassRimStart,
                    palette.glassRimEnd
                )
            )
        }
    }

    val clickModifier = if (onClick != null) {
        Modifier.clickable(
            interactionSource = interactionSource,
            indication = ripple(bounded = true),
            onClick = onClick
        )
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .scale(pressScale)
            .drawBehind {
                val radiusPx = cornerRadius.toPx()
                val cr = CornerRadius(radiusPx, radiusPx)

                // Soft bottom-right neumorphic drop shadow (multi-layered for smooth falloff across all APIs)
                val shadowSteps = 3
                for (i in shadowSteps downTo 1) {
                    val spread = (i * 2.4f).dp.toPx()
                    val offset = (i * 2.2f).dp.toPx()
                    val stepAlpha = (if (palette.isDark) 0.22f else 0.14f) / i
                    drawRoundRect(
                        color = palette.neuShadow.copy(alpha = stepAlpha),
                        topLeft = Offset(offset - spread * 0.35f, offset - spread * 0.35f),
                        size = Size(size.width + spread * 0.7f, size.height + spread * 0.7f),
                        cornerRadius = CornerRadius(radiusPx + spread * 0.4f, radiusPx + spread * 0.4f)
                    )
                }

                // Soft top-left neumorphic bevel highlight
                for (i in 2 downTo 1) {
                    val offset = (i * 1.8f).dp.toPx()
                    val stepAlpha = (if (palette.isDark) 0.08f else 0.42f) / i
                    drawRoundRect(
                        color = palette.neuHighlight.copy(alpha = stepAlpha),
                        topLeft = Offset(-offset, -offset),
                        size = size,
                        cornerRadius = cr
                    )
                }

                // Optional subtle luminous accent halo
                if (accentGlow != null) {
                    drawRoundRect(
                        color = accentGlow.copy(alpha = if (palette.isDark) 0.12f else 0.09f),
                        topLeft = Offset(-2.dp.toPx(), -2.dp.toPx()),
                        size = Size(size.width + 4.dp.toPx(), size.height + 4.dp.toPx()),
                        cornerRadius = CornerRadius(radiusPx + 2.dp.toPx(), radiusPx + 2.dp.toPx())
                    )
                }
            }
            .clip(shape)
            .background(fillBrush)
            .border(width = 1.dp, brush = rimBrush, shape = shape)
            .then(clickModifier)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            content()
        }
    }
}

/**
 * Debossed recessed neumorphic well for stat chips, progress tracks, preset pads, and chart boxes.
 */
@Composable
fun NeumorphicWell(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 16.dp,
    accentBorder: Color? = null,
    contentAlignment: Alignment = Alignment.Center,
    content: @Composable BoxScope.() -> Unit
) {
    val palette = LocalNeumorphicGlassPalette.current
    val shape = RoundedCornerShape(cornerRadius)
    val rimBrush = remember(palette, accentBorder) {
        if (accentBorder != null) {
            Brush.linearGradient(
                colors = listOf(
                    accentBorder.copy(alpha = 0.55f),
                    accentBorder.copy(alpha = 0.22f)
                )
            )
        } else {
            Brush.linearGradient(
                colors = listOf(
                    palette.glassWellInnerShadow,
                    palette.glassWellInnerHighlight
                )
            )
        }
    }

    Box(
        modifier = modifier
            .clip(shape)
            .background(palette.glassWell.copy(alpha = if (palette.isDark) 0.88f else 0.78f))
            .border(width = 1.dp, brush = rimBrush, shape = shape),
        contentAlignment = contentAlignment,
        content = content
    )
}

/**
 * Recessed neumorphic track with spring-animated luminous glowing fill bar.
 */
@Composable
fun LuminousProgressBar(
    progress: Float,
    accentColor: Color,
    modifier: Modifier = Modifier,
    height: Dp = 8.dp
) {
    val palette = LocalNeumorphicGlassPalette.current
    val animatedProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "luminous_bar_progress"
    )
    val radius = height / 2f

    Box(
        modifier = modifier
            .height(height)
            .clip(RoundedCornerShape(radius))
            .background(palette.glassWell.copy(alpha = if (palette.isDark) 0.95f else 0.85f))
            .border(
                width = 0.75.dp,
                brush = Brush.linearGradient(
                    listOf(palette.glassWellInnerShadow, palette.glassWellInnerHighlight)
                ),
                shape = RoundedCornerShape(radius)
            )
    ) {
        if (animatedProgress > 0.005f) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(animatedProgress.coerceAtLeast(0.03f))
                    .clip(RoundedCornerShape(radius))
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                accentColor.copy(alpha = 0.78f),
                                accentColor
                            )
                        )
                    )
            )
        }
    }
}

/**
 * Tactile 48dp circular frosted glass icon button with neumorphic dual shadow.
 */
@Composable
fun NeumorphicGlassIconButton(
    onClick: () -> Unit,
    icon: ImageVector,
    contentDescription: String,
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 48.dp
) {
    val palette = LocalNeumorphicGlassPalette.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.92f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "glass_icon_btn_scale"
    )

    Box(
        modifier = modifier
            .size(size)
            .scale(scale)
            .drawBehind {
                drawCircle(
                    color = palette.neuShadow.copy(alpha = if (palette.isDark) 0.45f else 0.25f),
                    radius = this.size.minDimension / 2f,
                    center = Offset(center.x + 2.dp.toPx(), center.y + 3.dp.toPx())
                )
                drawCircle(
                    color = palette.neuHighlight.copy(alpha = if (palette.isDark) 0.12f else 0.65f),
                    radius = this.size.minDimension / 2f,
                    center = Offset(center.x - 1.5.dp.toPx(), center.y - 1.5.dp.toPx())
                )
            }
            .clip(CircleShape)
            .background(palette.glassSurfaceElevated)
            .border(
                width = 1.dp,
                brush = Brush.linearGradient(listOf(palette.glassRimStart, palette.glassRimEnd)),
                shape = CircleShape
            )
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(bounded = true),
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(21.dp)
        )
    }
}

/**
 * Selectable Neumorphic Glass Chip transitioning between debossed well and luminous embossed pill.
 */
@Composable
fun NeumorphicChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    accentColor: Color = MeterAccentBlue,
    leadingIcon: ImageVector? = null
) {
    val palette = LocalNeumorphicGlassPalette.current
    val containerColor by animateColorAsState(
        targetValue = if (selected) {
            accentColor.copy(alpha = if (palette.isDark) 0.24f else 0.15f)
        } else {
            palette.glassWell.copy(alpha = if (palette.isDark) 0.82f else 0.72f)
        },
        animationSpec = tween(220),
        label = "neu_chip_bg"
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) {
            if (palette.isDark) Color.White else accentColor
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = tween(220),
        label = "neu_chip_fg"
    )
    val borderBrush = remember(selected, accentColor, palette) {
        if (selected) {
            Brush.linearGradient(
                listOf(accentColor.copy(alpha = 0.85f), accentColor.copy(alpha = 0.35f))
            )
        } else {
            Brush.linearGradient(
                listOf(palette.glassWellInnerShadow, palette.glassWellInnerHighlight)
            )
        }
    }

    Box(
        modifier = modifier
            .height(38.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(containerColor)
            .border(width = 1.dp, brush = borderBrush, shape = RoundedCornerShape(999.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = if (selected) accentColor else contentColor,
                    modifier = Modifier.size(15.dp)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = contentColor,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1
            )
        }
    }
}

/**
 * Compact Focus Level & XP Bar HUD Card displayed on the Dashboard and expanded in Rank Vault.
 */
@Composable
fun FocusLevelHudCard(
    gamification: GamificationState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalNeumorphicGlassPalette.current
    val levelAccent = when {
        gamification.level >= 10 -> WarningAmber
        gamification.level >= 5 -> AccentPurple
        else -> MeterAccentBlue
    }

    NeumorphicGlassCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("dashboard_focus_level_hud"),
        cornerRadius = 22.dp,
        accentGlow = levelAccent,
        elevated = true,
        onClick = onClick
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Sculpted Level Crest with sweeping circular XP ring
            Box(
                modifier = Modifier.size(54.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val stroke = 4.dp.toPx()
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
                        style = Stroke(width = stroke, cap = androidx.compose.ui.graphics.StrokeCap.Round)
                    )
                }
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(levelAccent.copy(alpha = if (palette.isDark) 0.2f else 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "LV",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp, lineHeight = 9.sp),
                            color = levelAccent,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${gamification.level}",
                            style = MaterialTheme.typography.labelLarge.copy(lineHeight = 14.sp),
                            fontFamily = MaterialTheme.typography.displayLarge.fontFamily,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.testTag("hud_level_number")
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = gamification.rankTitle,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("hud_rank_title")
                        )
                    }
                    NeumorphicWell(
                        cornerRadius = 999.dp,
                        accentBorder = levelAccent
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Bolt,
                                contentDescription = "Total XP",
                                tint = levelAccent,
                                modifier = Modifier.size(12.dp)
                            )
                            Spacer(modifier = Modifier.width(2.dp))
                            Text(
                                text = "${gamification.totalXp} XP",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = levelAccent,
                                modifier = Modifier.testTag("hud_total_xp")
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                LuminousProgressBar(
                    progress = gamification.levelProgress,
                    accentColor = levelAccent,
                    modifier = Modifier.fillMaxWidth(),
                    height = 8.dp
                )

                Spacer(modifier = Modifier.height(5.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${gamification.xpIntoCurrentLevel} / ${gamification.xpRequiredForNextLevel} XP to Level ${gamification.level + 1}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "Vault",
                            style = MaterialTheme.typography.labelSmall,
                            color = levelAccent,
                            fontWeight = FontWeight.SemiBold
                        )
                        Icon(
                            imageVector = Icons.Filled.ChevronRight,
                            contentDescription = "Open Rank Vault",
                            tint = levelAccent,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Live Daily Quests Card showing today's 3 deterministic quests with XP rewards and real actions.
 */
@Composable
fun DailyQuestsCard(
    quests: List<DailyQuest>,
    completedCount: Int,
    onQuestAction: (DailyQuestId) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalNeumorphicGlassPalette.current
    val allDone = quests.isNotEmpty() && completedCount == quests.size

    NeumorphicGlassCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("dashboard_daily_quests_card"),
        cornerRadius = 24.dp,
        accentGlow = if (allDone) CalmGreen else null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background((if (allDone) CalmGreen else WarningAmber).copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.EmojiEvents,
                            contentDescription = "Daily Quests",
                            tint = if (allDone) CalmGreen else WarningAmber,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "Daily Quests",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (allDone) "All daily quests cleared!" else "Earn Focus XP from real habits",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                NeumorphicWell(
                    cornerRadius = 999.dp,
                    accentBorder = if (allDone) CalmGreen else MeterAccentBlue
                ) {
                    Text(
                        text = "$completedCount/${quests.size} Done",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (allDone) CalmGreen else MeterAccentBlue,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            quests.forEach { quest ->
                val questAccent = when {
                    quest.isCompleted -> CalmGreen
                    quest.id == DailyQuestId.MINDFUL_CAP -> MeterAccentBlue
                    quest.id == DailyQuestId.FOCUS_BLOCK -> CalmGreen
                    else -> WarningAmber
                }
                val questIcon = when (quest.id) {
                    DailyQuestId.MINDFUL_CAP -> Icons.Filled.Flag
                    DailyQuestId.FOCUS_BLOCK -> Icons.Filled.SelfImprovement
                    DailyQuestId.STREAK_KEEPER -> Icons.Filled.LocalFireDepartment
                }
                val questTag = "daily_quest_${quest.id.name.lowercase()}"

                NeumorphicWell(
                    cornerRadius = 18.dp,
                    accentBorder = if (quest.isCompleted) CalmGreen.copy(alpha = 0.7f) else null,
                    contentAlignment = Alignment.CenterStart,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = quest.isActionable || quest.id == DailyQuestId.STREAK_KEEPER) {
                            onQuestAction(quest.id)
                        }
                        .testTag(questTag)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 11.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(30.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (quest.isCompleted) {
                                                CalmGreen
                                            } else {
                                                questAccent.copy(alpha = if (palette.isDark) 0.2f else 0.14f)
                                            }
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = if (quest.isCompleted) Icons.Filled.Check else questIcon,
                                        contentDescription = quest.title,
                                        tint = if (quest.isCompleted) Color.White else questAccent,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = quest.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1
                                    )
                                    Text(
                                        text = quest.subtitle,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.width(8.dp))

                            Column(horizontalAlignment = Alignment.End) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(
                                            questAccent.copy(alpha = if (palette.isDark) 0.22f else 0.14f)
                                        )
                                        .padding(horizontal = 8.dp, vertical = 3.dp)
                                ) {
                                    Text(
                                        text = "+${quest.xpReward} XP",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = questAccent
                                    )
                                }
                                if (quest.actionLabel.isNotBlank() && !quest.isCompleted) {
                                    Spacer(modifier = Modifier.height(3.dp))
                                    Text(
                                        text = quest.actionLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = questAccent,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            LuminousProgressBar(
                                progress = quest.progressFraction,
                                accentColor = questAccent,
                                modifier = Modifier.weight(1f),
                                height = 6.dp
                            )
                            Text(
                                text = quest.progressText,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (quest.isCompleted) CalmGreen else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

data class GlassNavTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val accentTint: Color,
    val tag: String
)

/**
 * Floating Frosted Neumorphic Bottom Navigation Dock hovering cleanly above the system nav bar.
 */
@Composable
fun FloatingGlassBottomNavBar(
    tabs: List<GlassNavTab>,
    currentRoute: String,
    onSelectRoute: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalNeumorphicGlassPalette.current
    val shape = RoundedCornerShape(30.dp)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 18.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp)
                .drawBehind {
                    val r = 30.dp.toPx()
                    for (i in 3 downTo 1) {
                        val spread = (i * 2.5f).dp.toPx()
                        val offset = (i * 2.8f).dp.toPx()
                        drawRoundRect(
                            color = palette.neuShadow.copy(alpha = (if (palette.isDark) 0.30f else 0.16f) / i),
                            topLeft = Offset(-spread * 0.25f, offset),
                            size = Size(size.width + spread * 0.5f, size.height + spread * 0.4f),
                            cornerRadius = CornerRadius(r + spread * 0.3f, r + spread * 0.3f)
                        )
                    }
                }
                .clip(shape)
                .background(
                    Brush.linearGradient(
                        listOf(
                            palette.glassSurfaceElevated.copy(alpha = if (palette.isDark) 0.92f else 0.92f),
                            palette.glassSurface.copy(alpha = if (palette.isDark) 0.88f else 0.86f)
                        )
                    )
                )
                .border(
                    width = 1.dp,
                    brush = Brush.linearGradient(listOf(palette.glassRimStart, palette.glassRimEnd)),
                    shape = shape
                )
                .padding(horizontal = 8.dp, vertical = 6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                tabs.forEach { tab ->
                    val selected = currentRoute == tab.route
                    val pillBg by animateColorAsState(
                        targetValue = if (selected) {
                            tab.accentTint.copy(alpha = if (palette.isDark) 0.22f else 0.14f)
                        } else {
                            Color.Transparent
                        },
                        animationSpec = tween(220),
                        label = "nav_pill_bg"
                    )
                    val iconTint by animateColorAsState(
                        targetValue = if (selected) {
                            tab.accentTint
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        animationSpec = tween(220),
                        label = "nav_icon_tint"
                    )

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .clip(RoundedCornerShape(22.dp))
                            .background(pillBg)
                            .then(
                                if (selected) {
                                    Modifier.border(
                                        width = 1.dp,
                                        color = tab.accentTint.copy(alpha = if (palette.isDark) 0.45f else 0.35f),
                                        shape = RoundedCornerShape(22.dp)
                                    )
                                } else {
                                    Modifier
                                }
                            )
                            .clickable(onClick = { onSelectRoute(tab.route) })
                            .testTag(tab.tag),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                contentDescription = tab.label,
                                tint = iconTint,
                                modifier = Modifier.size(21.dp)
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = tab.label,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}
