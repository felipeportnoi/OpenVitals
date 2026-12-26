package tech.mmarca.openvitals.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.text.font.FontFamily

/** The fonts of the running theme: [text] for reading, [numbers] for the figures. */
data class AppFonts(val text: FontFamily, val numbers: FontFamily)

val LocalAppFonts = staticCompositionLocalOf { StandardFonts }

/** The eight colours a dark theme is made of, from the page up. */
internal data class DarkPalette(
    val background: Color,
    val card: Color,
    val cardRaised: Color,
    val line: Color,
    val text: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val accent: Color,
)

/** The default look: near-black blue, grey-blue cards, a blue accent. */
internal val StandardPalette = DarkPalette(
    background = Color(0xFF0B0F14),
    card = Color(0xFF151B23),
    cardRaised = Color(0xFF1A212B),
    line = Color(0xFF1E2732),
    text = Color(0xFFF5F7FA),
    textSecondary = Color(0xFFC9D1DB),
    textMuted = Color(0xFF8E98A6),
    accent = Color(0xFF4C8DFF),
)

private const val AccentContainerAlpha = 0.24f

/** [this] palette on the Material roles, so every screen of the app takes the look. */
internal fun DarkPalette.toColorScheme(): ColorScheme {
    val accentContainer = accent.copy(alpha = AccentContainerAlpha).compositeOver(card)
    return darkColorScheme(
        primary = accent,
        onPrimary = background,
        primaryContainer = accentContainer,
        onPrimaryContainer = text,
        inversePrimary = accentContainer,
        secondary = textSecondary,
        onSecondary = background,
        secondaryContainer = line,
        onSecondaryContainer = text,
        tertiary = accent,
        onTertiary = background,
        tertiaryContainer = accentContainer,
        onTertiaryContainer = text,
        error = Color(0xFFFFB4AB),
        errorContainer = Color(0xFF5C1A1A),
        onError = Color(0xFF690005),
        onErrorContainer = Color(0xFFFFDAD6),
        background = background,
        onBackground = text,
        surface = background,
        onSurface = text,
        surfaceVariant = cardRaised,
        onSurfaceVariant = textMuted,
        surfaceTint = accent,
        outline = textMuted,
        outlineVariant = line,
        surfaceContainerLowest = background,
        surfaceContainerLow = card,
        surfaceContainer = card,
        surfaceContainerHigh = cardRaised,
        surfaceContainerHighest = line,
    )
}
