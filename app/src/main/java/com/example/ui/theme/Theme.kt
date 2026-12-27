package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val LightLabColorScheme = lightColorScheme(
    primary = LabCobaltPrimary,
    onPrimary = Color.White,
    primaryContainer = LabCobaltContainer,
    onPrimaryContainer = LabOnCobaltContainer,
    secondary = LabTealSecondary,
    onSecondary = Color.White,
    secondaryContainer = LabTealContainer,
    onSecondaryContainer = LabOnTealContainer,
    tertiary = LabAmberTertiary,
    onTertiary = Color.White,
    tertiaryContainer = LabAmberContainer,
    onTertiaryContainer = LabOnAmberContainer,
    error = LabCoralError,
    onError = Color.White,
    errorContainer = LabCoralContainer,
    onErrorContainer = LabOnCoralContainer,
    background = LabPaperBackground,
    onBackground = LabInkPrimary,
    surface = LabCardSurface,
    onSurface = LabInkPrimary,
    surfaceVariant = LabSurfaceVariant,
    onSurfaceVariant = LabInkSecondary,
    surfaceContainerLowest = LabCardSurface,
    surfaceContainerLow = LabSurfaceContainerLow,
    surfaceContainer = LabSurfaceVariant,
    surfaceContainerHigh = LabSurfaceContainerHigh,
    outline = LabOutlineStrong,
    outlineVariant = LabOutlineHairline,
)

private val DarkLabColorScheme = darkColorScheme(
    primary = DarkCobaltPrimary,
    onPrimary = DarkOnCobalt,
    primaryContainer = DarkCobaltContainer,
    onPrimaryContainer = DarkOnCobaltContainer,
    secondary = DarkTealSecondary,
    onSecondary = DarkOnTeal,
    secondaryContainer = DarkTealContainer,
    onSecondaryContainer = DarkOnTealContainer,
    tertiary = DarkAmberTertiary,
    onTertiary = DarkOnAmber,
    tertiaryContainer = DarkAmberContainer,
    onTertiaryContainer = DarkOnAmberContainer,
    error = DarkCoralError,
    onError = Color.Black,
    errorContainer = DarkCoralContainer,
    onErrorContainer = DarkOnCoralContainer,
    background = DarkLabBackground,
    onBackground = DarkLabInkPrimary,
    surface = DarkLabSurface,
    onSurface = DarkLabInkPrimary,
    surfaceVariant = DarkLabSurfaceVariant,
    onSurfaceVariant = DarkLabInkSecondary,
    surfaceContainerLowest = DarkLabBackground,
    surfaceContainerLow = DarkLabSurface,
    surfaceContainer = DarkLabSurfaceVariant,
    surfaceContainerHigh = DarkLabSurfaceHigh,
    outline = DarkLabOutline,
    outlineVariant = DarkLabOutline,
)

val LabShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp),
)

object AILabTheme {
    val labColors: LabSemanticColors
        @Composable
        @ReadOnlyComposable
        get() = LocalLabColors.current
}

@Composable
fun AILabTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    // Intentionally disable Android dynamic wallpaper colors so the Modern Research Lab
    // scientific palette (Cobalt Blue + Quantum Teal + Crisp Paper) stays consistent.
    val colorScheme = if (darkTheme) DarkLabColorScheme else LightLabColorScheme
    val semanticColors = if (darkTheme) DarkLabSemanticColors else LightLabSemanticColors

    CompositionLocalProvider(LocalLabColors provides semanticColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            shapes = LabShapes,
            content = content,
        )
    }
}
