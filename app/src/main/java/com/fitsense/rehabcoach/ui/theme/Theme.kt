package com.fitsense.rehabcoach.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

/**
 * FitSense dark color scheme.
 *
 * Maps the FitSense brand palette to Material3 color roles.
 * This is a dark-mode-only theme designed for high contrast
 * and readability during physical exercise.
 */
private val FitSenseDarkColorScheme = darkColorScheme(
    primary = Cyan400,
    onPrimary = TextOnPrimary,
    primaryContainer = Cyan600,
    onPrimaryContainer = TextPrimary,

    secondary = DeepPurple,
    onSecondary = TextPrimary,
    secondaryContainer = DeepPurpleDark,
    onSecondaryContainer = TextPrimary,

    tertiary = GreenA400,
    onTertiary = TextOnPrimary,
    tertiaryContainer = GreenDark,
    onTertiaryContainer = TextPrimary,

    error = RedA400,
    onError = TextPrimary,
    errorContainer = RedDark,
    onErrorContainer = TextPrimary,

    background = DeepNavy,
    onBackground = TextPrimary,

    surface = DarkNavy,
    onSurface = TextPrimary,
    surfaceVariant = CardBackground,
    onSurfaceVariant = TextSecondary,

    outline = GlassBorder,
    outlineVariant = TextTertiary,

    inverseSurface = TextPrimary,
    inverseOnSurface = DeepNavy,
    inversePrimary = Cyan600,

    surfaceTint = Cyan400,
    scrim = Color.Black
)

/**
 * FitSense Rehab Coach application theme.
 *
 * Applies the dark Material3 color scheme, custom typography,
 * and configures system bars for an immersive edge-to-edge experience.
 *
 * @param content The composable content to be themed.
 */
@Composable
fun FitSenseTheme(
    content: @Composable () -> Unit
) {
    val colorScheme = FitSenseDarkColorScheme
    val view = LocalView.current

    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            window.statusBarColor = Color.Transparent.toArgb()
            window.navigationBarColor = Color.Transparent.toArgb()
            val insetsController = WindowCompat.getInsetsController(window, view)
            insetsController.isAppearanceLightStatusBars = false
            insetsController.isAppearanceLightNavigationBars = false
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = FitSenseTypography,
        content = content
    )
}
