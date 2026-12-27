package com.example.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

// Light Research Lab Palette (Modern Research Notebook)
val LabCobaltPrimary = Color(0xFF1D4ED8)
val LabCobaltDeep = Color(0xFF1E3A8A)
val LabCobaltContainer = Color(0xFFDBEAFE)
val LabOnCobaltContainer = Color(0xFF172554)

val LabTealSecondary = Color(0xFF0D9488)
val LabTealContainer = Color(0xFFCCFBF1)
val LabOnTealContainer = Color(0xFF115E59)

val LabAmberTertiary = Color(0xFFD97706)
val LabAmberContainer = Color(0xFFFEF3C7)
val LabOnAmberContainer = Color(0xFF78350F)

val LabCoralError = Color(0xFFDC2626)
val LabCoralContainer = Color(0xFFFEE2E2)
val LabOnCoralContainer = Color(0xFF7F1D1D)

val LabPaperBackground = Color(0xFFF7F9FC)
val LabCardSurface = Color(0xFFFFFFFF)
val LabSurfaceVariant = Color(0xFFEEF2F8)
val LabSurfaceContainerLow = Color(0xFFF1F5FB)
val LabSurfaceContainerHigh = Color(0xFFE5ECF6)

val LabInkPrimary = Color(0xFF0F172A)
val LabInkSecondary = Color(0xFF475569)
val LabOutlineHairline = Color(0xFFE2E8F0)
val LabOutlineStrong = Color(0xFFCBD5E1)

// Dark Research Console Palette
val DarkCobaltPrimary = Color(0xFF60A5FA)
val DarkOnCobalt = Color(0xFF0F172A)
val DarkCobaltContainer = Color(0xFF1E3A8A)
val DarkOnCobaltContainer = Color(0xFFDBEAFE)

val DarkTealSecondary = Color(0xFF2DD4BF)
val DarkOnTeal = Color(0xFF042F2E)
val DarkTealContainer = Color(0xFF115E59)
val DarkOnTealContainer = Color(0xFFCCFBF1)

val DarkAmberTertiary = Color(0xFFFBBF24)
val DarkOnAmber = Color(0xFF451A03)
val DarkAmberContainer = Color(0xFF78350F)
val DarkOnAmberContainer = Color(0xFFFEF3C7)

val DarkCoralError = Color(0xFFF87171)
val DarkCoralContainer = Color(0xFF7F1D1D)
val DarkOnCoralContainer = Color(0xFFFEE2E2)

val DarkLabBackground = Color(0xFF0B1120)
val DarkLabSurface = Color(0xFF131C31)
val DarkLabSurfaceVariant = Color(0xFF1E293B)
val DarkLabSurfaceHigh = Color(0xFF273549)
val DarkLabInkPrimary = Color(0xFFF1F5F9)
val DarkLabInkSecondary = Color(0xFF94A3B8)
val DarkLabOutline = Color(0xFF283548)

/**
 * Extended domain-specific colors for scientific charts, heatmaps, and token capsules.
 */
@Immutable
data class LabSemanticColors(
    val chartPrimary: Color,
    val chartSecondary: Color,
    val chartAccent: Color,
    val chartGrid: Color,
    val positive: Color,
    val positiveContainer: Color,
    val warning: Color,
    val warningContainer: Color,
    val danger: Color,
    val dangerContainer: Color,
    val cardBorder: Color,
    val codeSurface: Color,
    val tokenPalette: List<Color>,
)

val LightLabSemanticColors = LabSemanticColors(
    chartPrimary = LabCobaltPrimary,
    chartSecondary = LabTealSecondary,
    chartAccent = LabAmberTertiary,
    chartGrid = Color(0xFFE2E8F0),
    positive = LabTealSecondary,
    positiveContainer = LabTealContainer,
    warning = LabAmberTertiary,
    warningContainer = LabAmberContainer,
    danger = LabCoralError,
    dangerContainer = LabCoralContainer,
    cardBorder = LabOutlineHairline,
    codeSurface = Color(0xFFF1F5F9),
    tokenPalette = listOf(
        Color(0xFFDBEAFE),
        Color(0xFFCCFBF1),
        Color(0xFFFEF3C7),
        Color(0xFFE0E7FF),
        Color(0xFFFCE7F3),
        Color(0xFFDCFCE7),
    ),
)

val DarkLabSemanticColors = LabSemanticColors(
    chartPrimary = DarkCobaltPrimary,
    chartSecondary = DarkTealSecondary,
    chartAccent = DarkAmberTertiary,
    chartGrid = Color(0xFF253247),
    positive = DarkTealSecondary,
    positiveContainer = DarkTealContainer,
    warning = DarkAmberTertiary,
    warningContainer = DarkAmberContainer,
    danger = DarkCoralError,
    dangerContainer = DarkCoralContainer,
    cardBorder = DarkLabOutline,
    codeSurface = Color(0xFF1A253A),
    tokenPalette = listOf(
        Color(0xFF1E3A8A),
        Color(0xFF115E59),
        Color(0xFF78350F),
        Color(0xFF312E81),
        Color(0xFF831843),
        Color(0xFF14532D),
    ),
)

val LocalLabColors = staticCompositionLocalOf { LightLabSemanticColors }
