package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val FotoAlertaDarkColorScheme = darkColorScheme(
    primary = AlertCrimson,
    onPrimary = Color.White,
    primaryContainer = AlertCrimsonDark,
    onPrimaryContainer = TextPrimary,
    secondary = OperativeOrange,
    onSecondary = Color.Black,
    secondaryContainer = Color(0xFF431407),
    onSecondaryContainer = TextPrimary,
    tertiary = RadarBlue,
    onTertiary = Color.Black,
    background = ObsidianBg,
    onBackground = TextPrimary,
    surface = CharcoalSurface,
    onSurface = TextPrimary,
    surfaceVariant = SlateCard,
    onSurfaceVariant = TextSecondary,
    surfaceContainer = SlateCard,
    surfaceContainerHigh = SlateElevated,
    outline = SlateOutline,
    error = AlertCrimson,
    onError = Color.White
)

@Composable
fun FotoAlertaTheme(
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = FotoAlertaDarkColorScheme,
        typography = AppTypography,
        content = content
    )
}
