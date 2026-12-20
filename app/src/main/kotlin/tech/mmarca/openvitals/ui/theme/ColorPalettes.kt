package tech.mmarca.openvitals.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import tech.mmarca.openvitals.domain.preferences.AppColorTheme

/*
 * The accent palettes behind [AppColorTheme]. Each one changes only the accent roles (primary,
 * secondary, tertiary and their containers) of the default schemes below; backgrounds and surfaces
 * stay the default near-neutral ones, so a palette tints the controls and never the page. Graphite
 * also takes the blue tint out of the variant surfaces and outlines.
 */

internal val DefaultDarkColorScheme = darkColorScheme(
    primary = Blue80,
    onPrimary = Color(0xFF003547),
    primaryContainer = Color(0xFF004E66),
    onPrimaryContainer = Color(0xFFBDEAFF),
    secondary = BlueGrey80,
    onSecondary = Color(0xFF30313A),
    secondaryContainer = Color(0xFF474852),
    onSecondaryContainer = Color(0xFFE2E1EC),
    tertiary = Teal80,
    onTertiary = Color(0xFF00382B),
    tertiaryContainer = Color(0xFF00513F),
    onTertiaryContainer = Color(0xFF9CF3D9),
    error = Color(0xFFFFB4AB),
    errorContainer = Color(0xFF93000A),
    onError = Color(0xFF690005),
    onErrorContainer = Color(0xFFFFDAD6),
    // background == surface, as M3 prescribes; a darker value made every card float.
    background = SurfaceDark,
    onBackground = Color(0xFFE0E3E6),
    surface = SurfaceDark,
    onSurface = Color(0xFFE0E3E6),
    surfaceVariant = Color(0xFF40484D),
    onSurfaceVariant = Color(0xFFC0C8CE),
    outline = Color(0xFF8A9298),
    outlineVariant = Color(0xFF40484D),
    surfaceContainerLowest = Color(0xFF0B0F11),
    surfaceContainerLow = Color(0xFF15191B),
    surfaceContainer = SurfaceContainerDark,
    surfaceContainerHigh = Color(0xFF303437),
    surfaceContainerHighest = Color(0xFF3B3F42),
)

internal val DefaultLightColorScheme = lightColorScheme(
    primary = Blue40,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFC3E8FF),
    onPrimaryContainer = Color(0xFF001F2A),
    secondary = BlueGrey40,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE2E1EC),
    onSecondaryContainer = Color(0xFF1B1B23),
    tertiary = Teal40,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFF9CF3D9),
    onTertiaryContainer = Color(0xFF002117),
    error = Color(0xFFBA1A1A),
    errorContainer = Color(0xFFFFDAD6),
    onError = Color.White,
    onErrorContainer = Color(0xFF410002),
    background = Color(0xFFFCFCFF),
    onBackground = Color(0xFF1A1C1E),
    surface = Color(0xFFFCFCFF),
    onSurface = Color(0xFF1A1C1E),
    surfaceVariant = Color(0xFFDCE3E9),
    onSurfaceVariant = Color(0xFF40484D),
    outline = Color(0xFF70787E),
    outlineVariant = Color(0xFFC0C8CE),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF4F6F8),
    surfaceContainer = Color(0xFFEFF1F4),
    surfaceContainerHigh = Color(0xFFE9ECEF),
    surfaceContainerHighest = Color(0xFFE3E6E9),
)

/** The scheme [this] palette gives in light or dark mode. Built once per palette and mode. */
internal fun AppColorTheme.colorScheme(dark: Boolean): ColorScheme =
    if (dark) darkSchemes.getValue(this) else lightSchemes.getValue(this)

/** One mode's accent roles: everything a palette changes. */
private data class Accent(
    val primary: Long,
    val onPrimary: Long,
    val primaryContainer: Long,
    val onPrimaryContainer: Long,
    val secondary: Long,
    val onSecondary: Long,
    val secondaryContainer: Long,
    val onSecondaryContainer: Long,
    val tertiary: Long,
    val onTertiary: Long,
    val tertiaryContainer: Long,
    val onTertiaryContainer: Long,
)

private class Palette(val light: Accent, val dark: Accent)

private const val OnAccentWhite = 0xFFFFFFFF

private val palettes: Map<AppColorTheme, Palette> = mapOf(
    AppColorTheme.OCEAN to Palette(
        light = Accent(
            0xFF2A5EA8, OnAccentWhite, 0xFFD6E3FF, 0xFF001B3E,
            0xFF555F71, OnAccentWhite, 0xFFD9E3F8, 0xFF121C2B,
            0xFF00687A, OnAccentWhite, 0xFFACEDFF, 0xFF001F26,
        ),
        dark = Accent(
            0xFFA9C7FF, 0xFF003063, 0xFF07468C, 0xFFD6E3FF,
            0xFFBDC7DC, 0xFF273141, 0xFF3E4758, 0xFFD9E3F8,
            0xFF54D7F3, 0xFF003640, 0xFF004E5C, 0xFFACEDFF,
        ),
    ),
    AppColorTheme.FOREST to Palette(
        light = Accent(
            0xFF2E6B3F, OnAccentWhite, 0xFFB1F1BC, 0xFF00210C,
            0xFF516351, OnAccentWhite, 0xFFD4E8D1, 0xFF0F1F11,
            0xFF3A656F, OnAccentWhite, 0xFFBEEAF6, 0xFF001F25,
        ),
        dark = Accent(
            0xFF96D5A2, 0xFF00391A, 0xFF12512A, 0xFFB1F1BC,
            0xFFB8CCB6, 0xFF243425, 0xFF3A4B3A, 0xFFD4E8D1,
            0xFFA2CED9, 0xFF02363F, 0xFF214D56, 0xFFBEEAF6,
        ),
    ),
    AppColorTheme.SUNSET to Palette(
        light = Accent(
            0xFFA43D22, OnAccentWhite, 0xFFFFDBD1, 0xFF3B0900,
            0xFF77574E, OnAccentWhite, 0xFFFFDBD1, 0xFF2C150F,
            0xFF8B5000, OnAccentWhite, 0xFFFFDCBE, 0xFF2C1600,
        ),
        dark = Accent(
            0xFFFFB5A0, 0xFF5F1500, 0xFF842710, 0xFFFFDBD1,
            0xFFE7BDB2, 0xFF442A22, 0xFF5D4037, 0xFFFFDBD1,
            0xFFFFB870, 0xFF4A2800, 0xFF693C00, 0xFFFFDCBE,
        ),
    ),
    AppColorTheme.GRAPE to Palette(
        light = Accent(
            0xFF6B4EA2, OnAccentWhite, 0xFFEBDCFF, 0xFF25005A,
            0xFF635B70, OnAccentWhite, 0xFFE9DEF8, 0xFF1F182B,
            0xFF8A4A6B, OnAccentWhite, 0xFFFFD8E8, 0xFF390727,
        ),
        dark = Accent(
            0xFFD4BBFF, 0xFF3B1D71, 0xFF533589, 0xFFEBDCFF,
            0xFFCDC2DB, 0xFF342D40, 0xFF4B4358, 0xFFE9DEF8,
            0xFFFFAFD3, 0xFF541D3B, 0xFF6F3352, 0xFFFFD8E8,
        ),
    ),
    AppColorTheme.GRAPHITE to Palette(
        light = Accent(
            0xFF44474A, OnAccentWhite, 0xFFDDDFE2, 0xFF1A1C1E,
            0xFF5D5F62, OnAccentWhite, 0xFFE2E2E5, 0xFF1A1C1E,
            0xFF5C5E66, OnAccentWhite, 0xFFE1E2EC, 0xFF191B22,
        ),
        dark = Accent(
            0xFFC6C7CA, 0xFF2E3133, 0xFF45484B, 0xFFE2E3E6,
            0xFFC5C6C9, 0xFF2F3033, 0xFF454749, 0xFFE2E2E5,
            0xFFC4C6D0, 0xFF2D3038, 0xFF44464F, 0xFFE1E2EC,
        ),
    ),
)

private val lightSchemes: Map<AppColorTheme, ColorScheme> =
    AppColorTheme.entries.associateWith { theme ->
        val palette = palettes[theme] ?: return@associateWith DefaultLightColorScheme
        DefaultLightColorScheme.withAccent(palette.light, inverse = palette.dark)
            .let { if (theme == AppColorTheme.GRAPHITE) it.neutralLight() else it }
    }

private val darkSchemes: Map<AppColorTheme, ColorScheme> =
    AppColorTheme.entries.associateWith { theme ->
        val palette = palettes[theme] ?: return@associateWith DefaultDarkColorScheme
        DefaultDarkColorScheme.withAccent(palette.dark, inverse = palette.light)
            .let { if (theme == AppColorTheme.GRAPHITE) it.neutralDark() else it }
    }

private fun ColorScheme.withAccent(accent: Accent, inverse: Accent): ColorScheme =
    copy(
        primary = Color(accent.primary),
        onPrimary = Color(accent.onPrimary),
        primaryContainer = Color(accent.primaryContainer),
        onPrimaryContainer = Color(accent.onPrimaryContainer),
        inversePrimary = Color(inverse.primary),
        secondary = Color(accent.secondary),
        onSecondary = Color(accent.onSecondary),
        secondaryContainer = Color(accent.secondaryContainer),
        onSecondaryContainer = Color(accent.onSecondaryContainer),
        tertiary = Color(accent.tertiary),
        onTertiary = Color(accent.onTertiary),
        tertiaryContainer = Color(accent.tertiaryContainer),
        onTertiaryContainer = Color(accent.onTertiaryContainer),
        surfaceTint = Color(accent.primary),
    )

private fun ColorScheme.neutralLight(): ColorScheme =
    copy(
        surfaceVariant = Color(0xFFE1E2E5),
        onSurfaceVariant = Color(0xFF45474A),
        outline = Color(0xFF75777A),
        outlineVariant = Color(0xFFC5C6C9),
    )

private fun ColorScheme.neutralDark(): ColorScheme =
    copy(
        surfaceVariant = Color(0xFF45474A),
        onSurfaceVariant = Color(0xFFC5C6C9),
        outline = Color(0xFF8F9194),
        outlineVariant = Color(0xFF45474A),
    )
