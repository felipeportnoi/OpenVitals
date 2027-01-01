package tech.mmarca.openvitals.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.sp
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import org.junit.Test
import tech.mmarca.openvitals.domain.daily.RecoveryBand
import tech.mmarca.openvitals.domain.preferences.AppVisualTheme

/** The default look: its five sizes, its small units, and colours that read on its three surfaces. */
class StandardLookTest {

    private val surfaces = with(StandardPalette) { listOf(background, card, cardRaised) }

    @Test
    fun `every text style is one of the five sizes`() {
        val type = typographyWith(AppVisualTheme.STANDARD.fonts)
        val sizes = with(type) {
            listOf(
                displayLarge, displayMedium, displaySmall, headlineLarge, headlineMedium, headlineSmall,
                titleLarge, titleMedium, titleSmall, bodyLarge, bodyMedium, bodySmall, labelLarge, labelMedium, labelSmall,
            )
        }.map { it.fontSize }.toSet()
        assertThat(sizes).containsExactly(72.sp, 28.sp, 20.sp, 16.sp, 13.sp)
        assertThat(listOf(10, 16, 22, 26, 52).map { TypeSizes.nearest(it.sp) })
            .containsExactly(13.sp, 16.sp, 20.sp, 28.sp, 72.sp).inOrder()
    }

    @Test
    fun `the units of a figure are small, its digits and a plain word are not`() {
        fun small(value: String) = withSmallUnits(value).run { spanStyles.map { text.substring(it.start, it.end) } }
        assertThat(small("7h 30m")).containsExactly("h", "m").inOrder()
        assertThat(small("52 ms")).containsExactly("ms")
        assertThat(small("82%")).containsExactly("%")
        assertThat(small("Aprendendo")).isEmpty()
    }

    @Test
    fun `status reads as text and the normal range as a shape on every surface`() {
        val status = listOf(BrandColors.Good, BrandColors.Medium, BrandColors.Low, StandardPalette.accent)
        surfaces.forEach { surface ->
            status.forEach { assertWithMessage("$it on $surface").that(contrast(it, surface)).isAtLeast(4.5) }
            assertWithMessage("range on $surface").that(contrast(BrandColors.Normal, surface)).isAtLeast(3.0)
        }
    }

    @Test
    fun `white reads on the day's tone, large at the top and small from the middle down`() {
        (RecoveryBand.entries + null).forEach { band ->
            val tone = band.dayTone()
            assertWithMessage("$band, top").that(contrast(Color.White, tone.top)).isAtLeast(3.0)
            assertWithMessage("$band, middle").that(contrast(Color.White, lerp(tone.top, tone.bottom, 0.35f))).isAtLeast(4.5)
        }
    }

    private fun contrast(a: Color, b: Color): Double {
        val (hi, lo) = listOf(a.luminance(), b.luminance()).sortedDescending()
        return (hi + 0.05) / (lo + 0.05)
    }
}
