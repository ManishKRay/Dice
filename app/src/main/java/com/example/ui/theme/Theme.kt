package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

@Immutable
data class DiceBotColors(
    val winGreen: Color,
    val onWinGreen: Color,
    val lossGreyPill: Color,
    val onLossGreyPill: Color,
    val sliderLossTrack: Color,
    val sliderWinTrack: Color,
    val profitSteady: Color,
    val chartLine: Color,
    val chartFill: Color,
    val inputSurface: Color,
    val mutedText: Color,
    val stopActionBg: Color,
    val warningAccent: Color,
)

private val DarkExtraColors = DiceBotColors(
    winGreen = WinGreen,
    onWinGreen = WinGreenDarkText,
    lossGreyPill = LossGreyPillDark,
    onLossGreyPill = Color(0xFFE5ECF3),
    sliderLossTrack = SliderCrimson,
    sliderWinTrack = WinGreen,
    profitSteady = ProfitSteadyDark,
    chartLine = ChartLineDark,
    chartFill = ChartLineDark.copy(alpha = 0.22f),
    inputSurface = DarkInputBg,
    mutedText = DarkOnSurfaceMuted,
    stopActionBg = StopButtonAmber,
    warningAccent = WarningAmber,
)

private val LightExtraColors = DiceBotColors(
    winGreen = WinGreenLightMode,
    onWinGreen = Color.White,
    lossGreyPill = LossGreyPillLight,
    onLossGreyPill = Color(0xFF1F3445),
    sliderLossTrack = SliderCrimson,
    sliderWinTrack = WinGreenLightMode,
    profitSteady = ProfitSteadyLight,
    chartLine = ChartLineLight,
    chartFill = ChartLineLight.copy(alpha = 0.20f),
    inputSurface = LightInputBg,
    mutedText = LightOnSurfaceMuted,
    stopActionBg = StopButtonAmber,
    warningAccent = WarningAmber,
)

val LocalDiceBotColors = staticCompositionLocalOf { DarkExtraColors }

private val DarkColorScheme = darkColorScheme(
    primary = PrimaryBlue,
    onPrimary = Color.White,
    primaryContainer = PrimaryBlueContainerDark,
    onPrimaryContainer = Color(0xFFD5E9FF),
    secondary = ProfitSteadyDark,
    onSecondary = Color(0xFF042114),
    secondaryContainer = Color(0xFF15382B),
    onSecondaryContainer = Color(0xFFB7F7D8),
    tertiary = ChartLineDark,
    onTertiary = Color(0xFF04222A),
    background = DarkBg,
    onBackground = DarkOnSurface,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceMuted,
    outline = DarkOutline,
    outlineVariant = Color(0xFF263B48),
    error = Color(0xFFE9113C),
    onError = Color.White,
)

private val LightColorScheme = lightColorScheme(
    primary = PrimaryBlue,
    onPrimary = Color.White,
    primaryContainer = PrimaryBlueContainerLight,
    onPrimaryContainer = Color(0xFF0A2E5C),
    secondary = ProfitSteadyLight,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD5F5E5),
    onSecondaryContainer = Color(0xFF063720),
    tertiary = ChartLineLight,
    onTertiary = Color.White,
    background = LightBg,
    onBackground = LightOnSurface,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightOnSurfaceMuted,
    outline = LightOutline,
    outlineVariant = Color(0xFFDCE6EE),
    error = Color(0xFFD6133B),
    onError = Color.White,
)

@Composable
fun DiceBotTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val extraColors = if (darkTheme) DarkExtraColors else LightExtraColors

    CompositionLocalProvider(LocalDiceBotColors provides extraColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            content = content,
        )
    }
}
