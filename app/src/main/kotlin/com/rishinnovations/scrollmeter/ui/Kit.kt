package com.rishinnovations.scrollmeter.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rishinnovations.scrollmeter.R

/** [ink] is text, [line] is borders and shadows. Coloured cards force a dark ink and a white card. */
data class Palette(val bg: Color, val card: Color, val ink: Color, val line: Color, val accent: Color, val dark: Boolean)

val Orange = Color(0xFFFF5206)
val Blue = Color(0xFF1B70ED)
val Green = Color(0xFF1CAD68)
val Yellow = Color(0xFFFEC207)
val Black = Color(0xFF010100)
val Cream = Color(0xFFF5EFDF)

val Grotesk = FontFamily(
    Font(R.font.space_grotesk_medium, FontWeight.Normal),
    Font(R.font.space_grotesk_bold, FontWeight.Bold),
)

val LocalPalette = staticCompositionLocalOf { Palette(Cream, Color.White, Black, Black, Orange, false) }

@Composable
fun AppTheme(theme: Int, accent: Int, content: @Composable () -> Unit) {
    val dark = theme == 2 || (theme == 0 && isSystemInDarkTheme())
    val tint = listOf(Orange, Color(0xFF4D94FF), Green).getOrElse(accent) { Orange }
    val palette = if (dark) {
        Palette(Color(0xFF17171A), Color(0xFF2A2A30), Cream, Cream, tint, true)
    } else {
        Palette(Cream, Color.White, Black, Black, tint, false)
    }
    val scheme = if (dark) darkColorScheme(primary = tint) else lightColorScheme(primary = tint)
    MaterialTheme(colorScheme = scheme) { CompositionLocalProvider(LocalPalette provides palette, content = content) }
}

@Composable
fun Label(
    text: String,
    size: Int = 14,
    bold: Boolean = false,
    color: Color = LocalPalette.current.ink,
    center: Boolean = false,
    modifier: Modifier = Modifier,
    oneLine: Boolean = false,
) {
    // One line labels shrink a little until they fit, so a word is never split.
    var scale by remember(text, size) { mutableStateOf(1f) }
    val fontSize = (size * scale).sp
    Text(
        text,
        modifier,
        color = color,
        fontFamily = Grotesk,
        fontSize = fontSize,
        lineHeight = (size * scale * 1.25f).sp,
        fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
        textAlign = if (center) TextAlign.Center else TextAlign.Start,
        maxLines = if (oneLine) 1 else Int.MAX_VALUE,
        softWrap = !oneLine,
        onTextLayout = { if (oneLine && it.hasVisualOverflow && scale > 0.6f) scale -= 0.05f },
    )
}

/** A box with a thick border and a hard shadow. The caller leaves [shadow] of space at the end and bottom. */
private fun Modifier.brutal(fill: Color, line: Color, radius: Dp, border: Dp, shadow: Dp): Modifier {
    val shape = RoundedCornerShape(radius)
    return this
        .drawBehind {
            if (shadow > 0.dp) {
                drawRoundRect(line, Offset(shadow.toPx(), shadow.toPx()), size, CornerRadius(radius.toPx()))
            }
        }
        .background(fill, shape)
        .border(border, line, shape)
}

/** A card. Pass [fill] for a coloured card; text inside turns dark and inner cards turn white. */
@Composable
fun Panel(
    fill: Color? = null,
    modifier: Modifier = Modifier,
    gap: Int = 8,
    content: @Composable ColumnScope.() -> Unit,
) {
    val palette = LocalPalette.current
    val inner = if (fill == null) palette else palette.copy(ink = Black, card = Color.White)
    CompositionLocalProvider(LocalPalette provides inner) {
        Column(
            modifier.fillMaxWidth().padding(end = 5.dp, bottom = 5.dp)
                .brutal(fill ?: palette.card, palette.line, 8.dp, 3.dp, 5.dp)
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(gap.dp),
            content = content,
        )
    }
}

@Composable
fun PressBox(
    modifier: Modifier,
    background: Color,
    enabled: Boolean = true,
    selected: Boolean? = null,
    description: String? = null,
    shadow: Boolean = true,
    minHeight: Int = 44,
    onClick: () -> Unit,
    content: @Composable BoxScope.() -> Unit,
) {
    val palette = LocalPalette.current
    val edge = if (shadow) 3.dp else 0.dp
    Box(
        modifier.padding(end = edge, bottom = edge).heightIn(min = minHeight.dp)
            .brutal(background, palette.line, 6.dp, 3.dp, edge)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics {
                if (selected != null) this.selected = selected
                if (description != null) contentDescription = description
            }
            .padding(horizontal = 8.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center,
        content = content,
    )
}

/**
 * A button. [selected] uses [selectedFill] (the accent by default); [fill] always paints it.
 */
@Composable
fun Press(
    label: String,
    modifier: Modifier = Modifier.fillMaxWidth(),
    fill: Color? = null,
    selected: Boolean? = null,
    selectedFill: Color? = null,
    description: String? = null,
    enabled: Boolean = true,
    size: Int = 14,
    shadow: Boolean = true,
    onClick: () -> Unit,
) {
    val palette = LocalPalette.current
    val coloured = fill != null || selected == true
    val background = when {
        selected == true -> selectedFill ?: palette.accent
        fill != null -> fill
        else -> palette.card
    }
    PressBox(modifier, background, enabled, selected, description, shadow, onClick = onClick) {
        Label(label, size, bold = true, color = if (coloured) Black else palette.ink, center = true, oneLine = true)
    }
}

/** Equal width choices, [perRow] to a row. The chosen one is painted [selectedFill]. */
@Composable
fun Choices(
    options: List<String>,
    chosen: Int,
    perRow: Int = options.size,
    selectedFill: Color? = null,
    size: Int = 14,
    onChoose: (Int) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        options.indices.chunked(perRow).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                row.forEach { i ->
                    Press(options[i], Modifier.weight(1f), selected = i == chosen, selectedFill = selectedFill, size = size) { onChoose(i) }
                }
            }
        }
    }
}

@Composable
fun Stepper(label: String, value: String, wide: Boolean = false, onMinus: () -> Unit, onPlus: () -> Unit) {
    val button = if (wide) 51.dp else 47.dp
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Label(label, if (wide) 15 else 14, bold = true, modifier = Modifier.weight(1f))
        Press("−", Modifier.width(button), description = "Lower $label", onClick = onMinus)
        Label(value, if (wide) 18 else 20, bold = true, center = true, modifier = Modifier.width(if (wide) 46.dp else 48.dp))
        Press("+", Modifier.width(button), description = "Raise $label", onClick = onPlus)
    }
}

@Composable
fun Bar(fraction: Float, fill: Color, label: String? = null) {
    val palette = LocalPalette.current
    Box(
        Modifier.fillMaxWidth().height(16.dp).clip(RoundedCornerShape(4.dp))
            .background(palette.card).border(3.dp, palette.line, RoundedCornerShape(4.dp))
            .semantics { if (label != null) contentDescription = label },
    ) {
        Box(Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).height(16.dp).background(fill))
    }
}

/** The settings button in the corner of every main screen. */
@Composable
fun GearButton(onClick: () -> Unit) {
    val palette = LocalPalette.current
    PressBox(Modifier.size(47.dp), palette.card, description = "Settings", onClick = onClick) {
        Canvas(Modifier.size(24.dp)) {
            val u = size.width / 24f
            val stroke = 2.5f * u
            drawLine(palette.ink, Offset(4 * u, 7 * u), Offset(20 * u, 7 * u), stroke, StrokeCap.Butt)
            drawLine(palette.ink, Offset(4 * u, 17 * u), Offset(20 * u, 17 * u), stroke, StrokeCap.Butt)
            drawCircle(palette.card, 2.5f * u, Offset(9 * u, 7 * u))
            drawCircle(palette.ink, 2.5f * u, Offset(9 * u, 7 * u), style = androidx.compose.ui.graphics.drawscope.Stroke(stroke))
            drawCircle(palette.card, 2.5f * u, Offset(15 * u, 17 * u))
            drawCircle(palette.ink, 2.5f * u, Offset(15 * u, 17 * u), style = androidx.compose.ui.graphics.drawscope.Stroke(stroke))
        }
    }
}

@Composable
fun Header(title: String, onSettings: (() -> Unit)?) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        Label(title, 28, bold = true, modifier = Modifier.weight(1f))
        if (onSettings != null) GearButton(onSettings)
    }
}
