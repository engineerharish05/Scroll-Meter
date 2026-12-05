package com.rishinnovations.scrollmeter.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

data class Palette(val bg: Color, val card: Color, val ink: Color, val accent: Color, val dark: Boolean)

val Orange = Color(0xFFFF5206)
val Blue = Color(0xFF4D94FF)
val Green = Color(0xFF1CAD68)
val Yellow = Color(0xFFFEC207)
val Black = Color(0xFF010100)
private val Cream = Color(0xFFF5EFDF)

val LocalPalette = staticCompositionLocalOf { Palette(Cream, Color.White, Black, Orange, false) }

@Composable
fun AppTheme(theme: Int, accent: Int, content: @Composable () -> Unit) {
    val dark = theme == 2 || (theme == 0 && isSystemInDarkTheme())
    val tint = listOf(Orange, Blue, Green).getOrElse(accent) { Orange }
    val palette = if (dark) {
        Palette(Color(0xFF17171A), Color(0xFF2A2A30), Cream, tint, true)
    } else {
        Palette(Cream, Color.White, Black, tint, false)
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
) = Text(
    text,
    modifier,
    color = color,
    fontSize = size.sp,
    lineHeight = (size * 1.3f).sp,
    fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
    textAlign = if (center) TextAlign.Center else TextAlign.Start,
)

/** A neubrutalist card. Pass [fill] for a coloured card; its text should then use [Black]. */
@Composable
fun Panel(fill: Color? = null, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val palette = LocalPalette.current
    val shape = RoundedCornerShape(8.dp)
    Box(modifier.fillMaxWidth().padding(end = 5.dp, bottom = 5.dp)) {
        Box(Modifier.matchParentSize().offset(5.dp, 5.dp).background(palette.ink, shape))
        val base = if (fill == null) palette else palette.copy(ink = Black)
        CompositionLocalProvider(LocalPalette provides base) {
            Column(
                Modifier.fillMaxWidth().background(fill ?: palette.card, shape).border(3.dp, palette.ink, shape).padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                content = content,
            )
        }
    }
}

@Composable
fun Press(
    label: String,
    modifier: Modifier = Modifier.fillMaxWidth(),
    fill: Color? = null,
    selected: Boolean? = null,
    description: String? = null,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val palette = LocalPalette.current
    val shape = RoundedCornerShape(6.dp)
    val background = when {
        selected == true -> palette.accent
        fill != null -> fill
        else -> palette.card
    }
    Box(
        modifier.heightIn(min = 48.dp)
            .background(background, shape)
            .border(3.dp, palette.ink, shape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics {
                if (selected != null) this.selected = selected
                if (description != null) contentDescription = description
            }
            .padding(horizontal = 8.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        val onColour = selected == true || fill != null
        Label(label, 14, bold = true, color = if (onColour) Black else palette.ink, center = true)
    }
}

/** Choices that wrap onto more rows, so large fonts and narrow screens still fit. */
@Composable
fun Choices(options: List<String>, chosen: Int, perRow: Int = options.size, onChoose: (Int) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        options.indices.chunked(perRow).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { i ->
                    Press(options[i], Modifier.weight(1f), selected = i == chosen) { onChoose(i) }
                }
            }
        }
    }
}

@Composable
fun Stepper(label: String, value: String, onMinus: () -> Unit, onPlus: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Label(label, 15, bold = true, modifier = Modifier.weight(1f))
        Press("-", Modifier.size(48.dp), description = "Lower $label", onClick = onMinus)
        Label(value, 16, bold = true, center = true, modifier = Modifier.padding(horizontal = 4.dp).widthIn(min = 52.dp))
        Press("+", Modifier.size(48.dp), description = "Raise $label", onClick = onPlus)
    }
}

@Composable
fun Progress(label: String, value: Int, limit: Int) {
    val palette = LocalPalette.current
    val part = if (limit > 0) (value.toFloat() / limit).coerceIn(0f, 1f) else 0f
    Label(label, 14, bold = true)
    Box(Modifier.fillMaxWidth().height(20.dp).border(3.dp, palette.ink, RoundedCornerShape(4.dp)).padding(3.dp)) {
        Box(Modifier.fillMaxWidth(part).height(14.dp).background(palette.accent))
    }
}
