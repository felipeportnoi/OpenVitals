package tech.mmarca.openvitals.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.text.font.FontFamily
import tech.mmarca.openvitals.domain.preferences.AppColorTheme
import tech.mmarca.openvitals.domain.preferences.AppVisualTheme

/**
 * The fonts of the running theme: [text] for reading, [numbers] for the figures. With [fiveSizes],
 * every text takes one of the five sizes of DESIGN.md ([typographyWith], [numberStyle]).
 */
data class AppFonts(val text: FontFamily, val numbers: FontFamily, val fiveSizes: Boolean = false)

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

/** The default look, DESIGN.md's palette: petrol tones a step apart, light blue on what can be tapped. */
internal val StandardPalette = DarkPalette(
    background = Color(0xFF0F1B1E),
    card = Color(0xFF17272B),
    cardRaised = Color(0xFF20343A),
    line = Color(0xFF2A4149),
    text = Color(0xFFE8EFEC),
    textSecondary = Color(0xFF9DB0AE),
    textMuted = Color(0xFF9DB0AE),
    accent = Color(0xFF8FD3FF),
)

/** The first look of the app: near-black blue, grey-blue cards, a blue accent. */
private val ClassicPalette = DarkPalette(
    background = Color(0xFF0B0F14),
    card = Color(0xFF151B23),
    cardRaised = Color(0xFF1A212B),
    line = Color(0xFF1E2732),
    text = Color(0xFFF5F7FA),
    textSecondary = Color(0xFFC9D1DB),
    textMuted = Color(0xFF8E98A6),
    accent = Color(0xFF4C8DFF),
)

/** Pure black, the most contrast. */
private val OledPalette = DarkPalette(
    background = Color(0xFF000000),
    card = Color(0xFF0A0A0A),
    cardRaised = Color(0xFF161616),
    line = Color(0xFF262626),
    text = Color(0xFFFFFFFF),
    textSecondary = Color(0xFFE0E0E0),
    textMuted = Color(0xFFA3A3A3),
    accent = Color(0xFF5AA2FF),
)

/** Amber and sepia, little blue light. */
private val NightPalette = DarkPalette(
    background = Color(0xFF120D08),
    card = Color(0xFF1C150E),
    cardRaised = Color(0xFF251C13),
    line = Color(0xFF33271A),
    text = Color(0xFFF3E6D3),
    textSecondary = Color(0xFFD9C7AE),
    textMuted = Color(0xFFA8957C),
    accent = Color(0xFFE8A54B),
)

/** Lilac on dark violet. */
private val SoftPalette = DarkPalette(
    background = Color(0xFF13111C),
    card = Color(0xFF1D1A29),
    cardRaised = Color(0xFF262236),
    line = Color(0xFF2F2A42),
    text = Color(0xFFF4F1FB),
    textSecondary = Color(0xFFD3CCE6),
    textMuted = Color(0xFF9E96B8),
    accent = Color(0xFFB794FF),
)

/** Graphite and lime. */
private val SportPalette = DarkPalette(
    background = Color(0xFF0E0F11),
    card = Color(0xFF18191C),
    cardRaised = Color(0xFF212226),
    line = Color(0xFF2C2D32),
    text = Color(0xFFF7F7F5),
    textSecondary = Color(0xFFCFD0CC),
    textMuted = Color(0xFF999A95),
    accent = Color(0xFFC6F432),
)

/** Ink blue and paper. */
private val EditorialPalette = DarkPalette(
    background = Color(0xFF0D1117),
    card = Color(0xFF161B26),
    cardRaised = Color(0xFF1D2331),
    line = Color(0xFF273043),
    text = Color(0xFFF2EFE8),
    textSecondary = Color(0xFFCEC9BE),
    textMuted = Color(0xFF9C988A),
    accent = Color(0xFF7FA7FF),
)

internal val AppVisualTheme.palette: DarkPalette
    get() = when (this) {
        AppVisualTheme.STANDARD -> StandardPalette
        AppVisualTheme.CLASSIC -> ClassicPalette
        AppVisualTheme.OLED -> OledPalette
        AppVisualTheme.NIGHT -> NightPalette
        AppVisualTheme.SOFT -> SoftPalette
        AppVisualTheme.SPORT -> SportPalette
        AppVisualTheme.EDITORIAL -> EditorialPalette
    }

internal val AppVisualTheme.fonts: AppFonts
    get() = when (this) {
        AppVisualTheme.STANDARD -> StandardFonts
        AppVisualTheme.CLASSIC -> ClassicFonts
        AppVisualTheme.OLED -> OledFonts
        AppVisualTheme.NIGHT -> NightFonts
        AppVisualTheme.SOFT -> SoftFonts
        AppVisualTheme.SPORT -> SportFonts
        AppVisualTheme.EDITORIAL -> EditorialFonts
    }

/** Two corners, fields and cards; a main button is round by itself. */
private val StandardShapes = Shapes(
    extraSmall = RoundedCornerShape(Radii.xs),
    small = RoundedCornerShape(Radii.xs),
    medium = RoundedCornerShape(Radii.md),
    large = RoundedCornerShape(Radii.md),
    extraLarge = RoundedCornerShape(Radii.md),
)

private val OtherShapes = Shapes(
    extraSmall = RoundedCornerShape(Radii.xs),
    small = RoundedCornerShape(Radii.sm),
    medium = RoundedCornerShape(Radii.md),
    large = RoundedCornerShape(Radii.lg),
    extraLarge = RoundedCornerShape(Radii.xl),
)

/** The soft look rounds the cards a step further. */
private val SoftShapes = OtherShapes.copy(
    small = RoundedCornerShape(Radii.md),
    medium = RoundedCornerShape(Radii.lg),
)

/** The shape scale, one name per [Radii] step; `medium` is the card corner. */
internal val AppVisualTheme.shapes: Shapes
    get() = when (this) {
        AppVisualTheme.STANDARD -> StandardShapes
        AppVisualTheme.SOFT -> SoftShapes
        else -> OtherShapes
    }

/** [content] in [theme], whatever the app runs in: the picker draws each look in itself. */
@Composable
internal fun VisualThemePreview(theme: AppVisualTheme, content: @Composable () -> Unit) {
    val fonts = theme.fonts
    CompositionLocalProvider(LocalAppFonts provides fonts) {
        MaterialTheme(
            colorScheme = AppColorTheme.DEFAULT.colorScheme(dark = true, visualTheme = theme),
            typography = remember(fonts) { typographyWith(fonts) },
            shapes = theme.shapes,
            content = content,
        )
    }
}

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
