package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

private val DarkColorScheme = darkColorScheme(
    primary = SsiCoralGlow,
    onPrimary = SsiBurgundy950,
    primaryContainer = SsiCrimsonContainerDark,
    onPrimaryContainer = Color(0xFFFFD9E0),
    secondary = SsiIceBlue300,
    onSecondary = SsiIceBlue900,
    secondaryContainer = SsiIceBlue900,
    onSecondaryContainer = SsiIceBlue100,
    tertiary = Amber400,
    onTertiary = SsiBurgundy950,
    tertiaryContainer = AmberContainerDark,
    onTertiaryContainer = Amber400,
    error = Coral500,
    onError = SsiBurgundy950,
    errorContainer = CoralContainerDark,
    onErrorContainer = Coral500,
    background = SsiBurgundy950,
    onBackground = Slate50,
    surface = SsiBurgundy900,
    onSurface = Slate50,
    surfaceVariant = SsiBurgundy850,
    onSurfaceVariant = Slate400,
    surfaceContainerLowest = SsiBurgundy950,
    surfaceContainerLow = SsiBurgundy900,
    surfaceContainer = SsiBurgundy850,
    surfaceContainerHigh = SsiBurgundy800,
    outline = SsiBurgundy700,
    outlineVariant = Color(0xFF3E1827),
)

private val LightColorScheme = lightColorScheme(
    primary = SsiCrimson500,
    onPrimary = Color.White,
    primaryContainer = SsiCrimsonContainerLight,
    onPrimaryContainer = SsiBurgundy800,
    secondary = SsiIceBlue700,
    onSecondary = Color.White,
    secondaryContainer = SsiIceBlue100,
    onSecondaryContainer = SsiIceBlue900,
    tertiary = Amber500,
    onTertiary = Color.White,
    tertiaryContainer = AmberContainerLight,
    onTertiaryContainer = Color(0xFF78350F),
    error = Coral700,
    onError = Color.White,
    errorContainer = CoralContainerLight,
    onErrorContainer = Coral700,
    background = SsiIceFrostBg,
    onBackground = LightOnSurface,
    surface = SsiIceSurface,
    onSurface = LightOnSurface,
    surfaceVariant = SsiIceSurfaceVariant,
    onSurfaceVariant = LightOnSurfaceVariant,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = SsiIceFrostBg,
    surfaceContainer = SsiIceSurface,
    surfaceContainerHigh = SsiIceSurfaceVariant,
    outline = SsiIceOutline,
    outlineVariant = Color(0xFFD2E2EC),
)

@Composable
fun PantauTimTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val view = LocalView.current
    if (!view.isInEditMode) {
        LaunchedEffect(darkTheme, view) {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !darkTheme
                controller.isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = PantauTimTypography,
        shapes = PantauTimShapes,
        content = content,
    )
}
