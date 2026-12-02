package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.example.domain.model.ThemePreference

@Immutable
data class NeumorphicGlassPalette(
    val isDark: Boolean,
    val backdropBase: Color,
    val backdropMistPrimary: Color,
    val backdropMistSecondary: Color,
    val backdropMistAccent: Color,
    val glassSurface: Color,
    val glassSurfaceElevated: Color,
    val glassWell: Color,
    val glassWellInnerShadow: Color,
    val glassWellInnerHighlight: Color,
    val glassRimStart: Color,
    val glassRimEnd: Color,
    val neuHighlight: Color,
    val neuShadow: Color,
    val scrim: Color
)

val LightNeumorphicGlassPalette = NeumorphicGlassPalette(
    isDark = false,
    backdropBase = BackgroundLight,
    backdropMistPrimary = Color(0xFFFFFFFF),
    backdropMistSecondary = Color(0xFFD9E1EE),
    backdropMistAccent = Color(0x183B82F6),
    glassSurface = GlassSurfaceLight,
    glassSurfaceElevated = GlassSurfaceElevatedLight,
    glassWell = GlassWellLight,
    glassWellInnerShadow = Color(0x3696A2B5),
    glassWellInnerHighlight = Color(0xD9FFFFFF),
    glassRimStart = GlassRimStartLight,
    glassRimEnd = GlassRimEndLight,
    neuHighlight = NeuHighlightLight,
    neuShadow = NeuShadowLight,
    scrim = GlassScrimLight
)

val DarkNeumorphicGlassPalette = NeumorphicGlassPalette(
    isDark = true,
    backdropBase = BackgroundDark,
    backdropMistPrimary = Color(0xFF1A202D),
    backdropMistSecondary = Color(0xFF12151D),
    backdropMistAccent = Color(0x1F3B82F6),
    glassSurface = GlassSurfaceDark,
    glassSurfaceElevated = GlassSurfaceElevatedDark,
    glassWell = GlassWellDark,
    glassWellInnerShadow = Color(0xCC000000),
    glassWellInnerHighlight = Color(0x1AFFFFFF),
    glassRimStart = GlassRimStartDark,
    glassRimEnd = GlassRimEndDark,
    neuHighlight = NeuHighlightDark,
    neuShadow = NeuShadowDark,
    scrim = GlassScrimDark
)

val LocalNeumorphicGlassPalette = staticCompositionLocalOf { LightNeumorphicGlassPalette }

private val LightColorScheme = lightColorScheme(
    primary = IndigoPrimaryLight,
    onPrimary = OnIndigoPrimaryLight,
    primaryContainer = IndigoContainerLight,
    onPrimaryContainer = OnIndigoContainerLight,
    secondary = SlateSecondaryLight,
    onSecondary = OnSlateSecondaryLight,
    secondaryContainer = SlateContainerLight,
    onSecondaryContainer = OnSlateContainerLight,
    tertiary = CalmTealTertiaryLight,
    onTertiary = OnCalmTealTertiaryLight,
    tertiaryContainer = CalmTealContainerLight,
    onTertiaryContainer = OnCalmTealContainerLight,
    background = BackgroundLight,
    onBackground = OnBackgroundLight,
    surface = SurfaceLight,
    onSurface = OnSurfaceLight,
    surfaceVariant = SurfaceVariantLight,
    onSurfaceVariant = OnSurfaceVariantLight,
    surfaceTint = Color.Transparent,
    inverseSurface = Color(0xFF12141A),
    inverseOnSurface = Color(0xFFFFFFFF),
    inversePrimary = Color(0xFFE5E9F0),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF6F8FB),
    surfaceContainer = Color(0xFFECEFF4),
    surfaceContainerHigh = Color(0xFFE4E8EF),
    surfaceContainerHighest = Color(0xFFDCE1EA),
    outline = OutlineLight,
    outlineVariant = OutlineVariantLight,
    scrim = Color(0xFF000000),
    error = ErrorLight,
    onError = OnErrorLight,
    errorContainer = ErrorContainerLight,
    onErrorContainer = OnErrorContainerLight
)

private val DarkColorScheme = darkColorScheme(
    primary = IndigoPrimaryDark,
    onPrimary = OnIndigoPrimaryDark,
    primaryContainer = IndigoContainerDark,
    onPrimaryContainer = OnIndigoContainerDark,
    secondary = SlateSecondaryDark,
    onSecondary = OnSlateSecondaryDark,
    secondaryContainer = SlateContainerDark,
    onSecondaryContainer = OnSlateContainerDark,
    tertiary = CalmTealTertiaryDark,
    onTertiary = OnCalmTealTertiaryDark,
    tertiaryContainer = CalmTealContainerDark,
    onTertiaryContainer = OnCalmTealContainerDark,
    background = BackgroundDark,
    onBackground = OnBackgroundDark,
    surface = SurfaceDark,
    onSurface = OnSurfaceDark,
    surfaceVariant = SurfaceVariantDark,
    onSurfaceVariant = OnSurfaceVariantDark,
    surfaceTint = Color.Transparent,
    inverseSurface = Color(0xFFF5F7FA),
    inverseOnSurface = Color(0xFF0A0B0E),
    inversePrimary = Color(0xFF232732),
    surfaceContainerLowest = Color(0xFF08090C),
    surfaceContainerLow = Color(0xFF101217),
    surfaceContainer = Color(0xFF151820),
    surfaceContainerHigh = Color(0xFF1C202A),
    surfaceContainerHighest = Color(0xFF252A36),
    outline = OutlineDark,
    outlineVariant = OutlineVariantDark,
    scrim = Color(0xFF000000),
    error = ErrorDark,
    onError = OnErrorDark,
    errorContainer = ErrorContainerDark,
    onErrorContainer = OnErrorContainerDark
)

val ScrollMeterShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun ScrollMeterTheme(
    themePreference: ThemePreference = ThemePreference.SYSTEM,
    content: @Composable () -> Unit
) {
    val darkTheme = when (themePreference) {
        ThemePreference.SYSTEM -> isSystemInDarkTheme()
        ThemePreference.LIGHT -> false
        ThemePreference.DARK -> true
    }

    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val glassPalette = if (darkTheme) DarkNeumorphicGlassPalette else LightNeumorphicGlassPalette

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !darkTheme
                WindowCompat.getInsetsController(window, view).isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }

    CompositionLocalProvider(LocalNeumorphicGlassPalette provides glassPalette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = ScrollMeterTypography,
            shapes = ScrollMeterShapes,
            content = content
        )
    }
}
