package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val DarkHospitalityColorScheme = darkColorScheme(
    primary = AmberGold,
    onPrimary = EspressoDeep,
    primaryContainer = AmberContainerDark,
    onPrimaryContainer = OnAmberContainerDark,
    secondary = CopperSpice,
    onSecondary = EspressoDeep,
    secondaryContainer = CopperContainerDark,
    onSecondaryContainer = OnCopperContainerDark,
    tertiary = OliveSuccess,
    onTertiary = EspressoDeep,
    tertiaryContainer = OliveContainerDark,
    onTertiaryContainer = OnOliveContainerDark,
    background = EspressoDeep,
    onBackground = WarmIvory,
    surface = EspressoSurface,
    onSurface = WarmIvory,
    surfaceVariant = EspressoCard,
    onSurfaceVariant = WarmSand,
    surfaceContainerLow = EspressoSurface,
    surfaceContainer = EspressoCard,
    surfaceContainerHigh = EspressoElevated,
    outline = EspressoBorder,
    outlineVariant = EspressoBorder,
    error = CrimsonError,
    onError = EspressoDeep,
    errorContainer = CrimsonContainerDark,
    onErrorContainer = OnCrimsonContainerDark
)

private val LightHospitalityColorScheme = lightColorScheme(
    primary = AmberPrimaryLight,
    onPrimary = Color.White,
    primaryContainer = AmberContainerLight,
    onPrimaryContainer = OnAmberContainerLight,
    secondary = CopperSpice,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFE0CF),
    onSecondaryContainer = Color(0xFF421A05),
    tertiary = Color(0xFF2D7D53),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFCFF5DF),
    onTertiaryContainer = Color(0xFF0A301D),
    background = CreamBackground,
    onBackground = EspressoText,
    surface = CreamSurface,
    onSurface = EspressoText,
    surfaceVariant = CreamCard,
    onSurfaceVariant = EspressoMuted,
    surfaceContainerLow = CreamBackground,
    surfaceContainer = CreamCard,
    surfaceContainerHigh = Color(0xFFEDE2D6),
    outline = CreamBorder,
    outlineVariant = CreamBorder,
    error = Color(0xFFB9373B),
    onError = Color.White,
    errorContainer = Color(0xFFFFDAD9),
    onErrorContainer = Color(0xFF410004)
)

val AppShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun IraqRestaurantJobsTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkHospitalityColorScheme else LightHospitalityColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = AppTypography,
        shapes = AppShapes,
        content = content
    )
}
