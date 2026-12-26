package tech.mmarca.openvitals.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.platform.LocalContext
import tech.mmarca.openvitals.domain.preferences.AppColorTheme
import tech.mmarca.openvitals.domain.preferences.AppThemeMode
import tech.mmarca.openvitals.domain.preferences.AppVisualTheme

@Composable
fun OpenVitalsTheme(
    themeMode: AppThemeMode = AppThemeMode.DARK,
    dynamicColor: Boolean = false,
    colorTheme: AppColorTheme = AppColorTheme.DEFAULT,
    visualTheme: AppVisualTheme = AppVisualTheme.STANDARD,
    content: @Composable () -> Unit,
) {
    val systemInDarkTheme = isSystemInDarkTheme()
    val darkTheme = when (themeMode) {
        AppThemeMode.SYSTEM -> systemInDarkTheme
        AppThemeMode.LIGHT -> false
        AppThemeMode.DARK,
        AppThemeMode.AMOLED -> true
    }
    val colorScheme = when {
        themeMode == AppThemeMode.AMOLED -> {
            val baseColorScheme = if (dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                dynamicDarkColorScheme(LocalContext.current)
            } else {
                colorTheme.colorScheme(dark = true, visualTheme = visualTheme)
            }
            baseColorScheme.toAmoledColorScheme()
        }
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        else -> colorTheme.colorScheme(dark = darkTheme, visualTheme = visualTheme)
    }

    // Resolved once, so every screen reads the same answer.
    val reducedMotion = !animatorsEnabled()

    val fonts = visualTheme.fonts
    val typography = remember(fonts) { typographyWith(fonts) }

    CompositionLocalProvider(
        LocalReducedMotion provides reducedMotion,
        LocalAppFonts provides fonts,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typography,
            shapes = visualTheme.shapes,
            content = content,
        )
    }
}

private fun ColorScheme.toAmoledColorScheme(): ColorScheme =
    copy(
        background = Color.Black,
        surface = Color.Black,
        surfaceContainerLowest = Color.Black,
        surfaceContainerLow = Color(0xFF030303),
        surfaceContainer = Color(0xFF080808),
        surfaceContainerHigh = Color(0xFF101010),
        surfaceContainerHighest = Color(0xFF181818),
        surfaceVariant = Color(0xFF242424),
        outlineVariant = Color(0xFF3A3A3A),
    )

/** Whether the running scheme is the AMOLED one, told from its defining property. */
@Composable
fun isAmoledColorScheme(): Boolean {
    val colorScheme = MaterialTheme.colorScheme
    return colorScheme.background == Color.Black && colorScheme.surface == Color.Black
}

@Composable
fun accentSurfaceContainerColor(
    accentColor: Color,
    amoledAlpha: Float = 0.10f,
    fallback: Color? = null,
): Color =
    if (isAmoledColorScheme()) {
        accentColor.copy(alpha = amoledAlpha).compositeOver(Color.Black)
    } else {
        fallback ?: MaterialTheme.colorScheme.surfaceContainer
    }
