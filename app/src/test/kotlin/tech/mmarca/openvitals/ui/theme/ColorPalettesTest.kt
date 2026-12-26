package tech.mmarca.openvitals.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.google.common.truth.Truth.assertWithMessage
import org.junit.Test
import tech.mmarca.openvitals.domain.preferences.AppColorTheme
import tech.mmarca.openvitals.domain.preferences.AppVisualTheme

class ColorPalettesTest {

    @Test
    fun `every palette has its own light and dark scheme`() {
        AppColorTheme.entries.forEach { theme ->
            val light = theme.colorScheme(dark = false)
            val dark = theme.colorScheme(dark = true)
            assertWithMessage("$theme light is light").that(light.background.luminance()).isGreaterThan(0.5f)
            assertWithMessage("$theme dark is dark").that(dark.background.luminance()).isLessThan(0.5f)
            assertWithMessage("$theme primary differs by mode").that(light.primary).isNotEqualTo(dark.primary)
        }
        val primaries = AppColorTheme.entries.map { it.colorScheme(dark = false).primary }
        assertWithMessage("each palette has its own accent").that(primaries.toSet()).hasSize(primaries.size)
    }

    @Test
    fun `a palette changes the accents and keeps the default page`() {
        AppColorTheme.entries.forEach { theme ->
            listOf(false, true).forEach { dark ->
                val scheme = theme.colorScheme(dark)
                val default = AppColorTheme.DEFAULT.colorScheme(dark)
                assertWithMessage("$theme dark=$dark background").that(scheme.background).isEqualTo(default.background)
                assertWithMessage("$theme dark=$dark surface").that(scheme.surface).isEqualTo(default.surface)
                assertWithMessage("$theme dark=$dark tint follows primary").that(scheme.surfaceTint).isEqualTo(scheme.primary)
            }
        }
    }

    @Test
    fun `text on every accent role is readable`() {
        val failures = AppColorTheme.entries.flatMap { theme ->
            listOf(false, true).flatMap { dark -> theme.colorScheme(dark).accentPairs("$theme dark=$dark") }
        }.filter { (_, ratio) -> ratio < TextContrastFloor }

        assertWithMessage("accent text pairs under 4.5:1").that(failures).isEmpty()
    }

    @Test
    fun `every look is readable with every palette`() {
        val failures = AppVisualTheme.entries.flatMap { look ->
            AppColorTheme.entries.flatMap { theme ->
                val scheme = theme.colorScheme(dark = true, visualTheme = look)
                scheme.accentPairs("$look $theme") + scheme.pagePairs("$look $theme")
            }
        }.filter { (_, ratio) -> ratio < TextContrastFloor }

        assertWithMessage("text pairs under 4.5:1").that(failures).isEmpty()
    }

    private fun ColorScheme.pagePairs(name: String): List<Pair<String, Double>> =
        listOf(background, surfaceContainer, surfaceContainerHigh, surfaceContainerHighest).flatMapIndexed { index, page ->
            listOf("text" to contrast(onSurface, page), "muted" to contrast(onSurfaceVariant, page))
                .map { (role, ratio) -> "$name $role on surface $index" to ratio }
        }

    private fun ColorScheme.accentPairs(name: String): List<Pair<String, Double>> =
        listOf(
            "primary" to contrast(onPrimary, primary),
            "primaryContainer" to contrast(onPrimaryContainer, primaryContainer),
            "secondary" to contrast(onSecondary, secondary),
            "secondaryContainer" to contrast(onSecondaryContainer, secondaryContainer),
            "tertiary" to contrast(onTertiary, tertiary),
            "tertiaryContainer" to contrast(onTertiaryContainer, tertiaryContainer),
        ).map { (role, ratio) -> "$name $role" to ratio }

    private fun contrast(a: Color, b: Color): Double {
        val (hi, lo) = listOf(a.luminance(), b.luminance()).sortedDescending()
        return (hi + 0.05) / (lo + 0.05)
    }

    private companion object {
        const val TextContrastFloor = 4.5
    }
}
