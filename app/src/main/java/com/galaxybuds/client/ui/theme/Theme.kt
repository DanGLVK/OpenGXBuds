package com.galaxybuds.client.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

private val LightColors = lightColorScheme(
    primary = Color(0xFF0B57D0),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD7E3FF),
    onPrimaryContainer = Color(0xFF001A41),
    secondary = Color(0xFF565E71),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFDAE2F9),
    onSecondaryContainer = Color(0xFF131C2B),
    tertiary = Color(0xFF006782),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFBDE9FF),
    onTertiaryContainer = Color(0xFF001F29),
    background = Color(0xFFFAF9FD),
    onBackground = Color(0xFF1A1C20),
    surface = Color(0xFFFAF9FD),
    onSurface = Color(0xFF1A1C20),
    surfaceVariant = Color(0xFFE0E2EC),
    onSurfaceVariant = Color(0xFF44474E),
    outline = Color(0xFF74777F),
    surfaceContainerHighest = Color(0xFFE0E2EC),
    surfaceContainer = Color(0xFFEDEFF8),
    surfaceContainerHigh = Color(0xFFE7E9F2),
    surfaceContainerLow = Color(0xFFF3F2F9),
    surfaceContainerLowest = Color.White,
    error = Color(0xFFBA1A1A),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFAAC7FF),
    onPrimary = Color(0xFF002E69),
    primaryContainer = Color(0xFF004494),
    onPrimaryContainer = Color(0xFFD7E3FF),
    secondary = Color(0xFFBEC6DC),
    onSecondary = Color(0xFF283141),
    secondaryContainer = Color(0xFF3E4759),
    onSecondaryContainer = Color(0xFFDAE2F9),
    tertiary = Color(0xFF66CFF1),
    onTertiary = Color(0xFF003544),
    tertiaryContainer = Color(0xFF004E62),
    onTertiaryContainer = Color(0xFFBDE9FF),
    background = Color(0xFF111318),
    onBackground = Color(0xFFE2E2E9),
    surface = Color(0xFF111318),
    onSurface = Color(0xFFE2E2E9),
    surfaceVariant = Color(0xFF44474E),
    onSurfaceVariant = Color(0xFFC4C6D0),
    outline = Color(0xFF8E9099),
    surfaceContainerHighest = Color(0xFF44474E),
    surfaceContainer = Color(0xFF1D2024),
    surfaceContainerHigh = Color(0xFF272A2F),
    surfaceContainerLow = Color(0xFF191C20),
    surfaceContainerLowest = Color(0xFF0C0E12),
    error = Color(0xFFFFB4AB),
)

@Composable
fun GalaxyBudsTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    amoled: Boolean = false,
    content: @Composable () -> Unit
) {
    // Built once per scheme change. Constructing this in the composable body made
    // a fresh 40-slot ColorScheme on every recomposition, which invalidated every
    // MaterialTheme.colorScheme reader in the app.
    val context = LocalContext.current
    val view = LocalView.current
    val colorScheme = remember(dynamicColor, darkTheme, amoled, context) {
        val base = when {
            dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
                if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            }
            darkTheme -> DarkColors
            else -> LightColors
        }

        if (darkTheme && amoled) {
            base.copy(
                background = Color.Black,
                surface = Color.Black,
                surfaceContainer = Color.Black,
                surfaceContainerLow = Color.Black,
                surfaceContainerHigh = Color(0xFF161616),
                surfaceContainerHighest = Color(0xFF202020),
                surfaceVariant = Color(0xFF202020),
            )
        } else {
            base
        }
    }

    if (!view.isInEditMode) {
        // DisposableEffect rather than SideEffect: this must run when the scheme
        // changes, not after every recomposition of the theme.
        DisposableEffect(darkTheme, amoled, context, view) {
            // activity 1.14 deprecated SystemBarStyle in favour of driving the
            // insets controller directly.
            (context as? Activity)?.let { activity ->
                WindowCompat.enableEdgeToEdge(activity.window)
                WindowCompat.getInsetsController(activity.window, view).apply {
                    isAppearanceLightStatusBars = !darkTheme
                    // AMOLED only darkens the palette when darkTheme is true;
                    // combining !amoled in light mode turned nav icons white on white.
                    isAppearanceLightNavigationBars = !darkTheme
                }
            }
            onDispose { }
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}
