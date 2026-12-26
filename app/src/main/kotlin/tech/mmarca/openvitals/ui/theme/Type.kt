package tech.mmarca.openvitals.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import java.util.Locale

/**
 * Every style claims its full line-height box, as Flutter's `Text` does.
 * Compose trims a lone line to its glyphs, which made every stacked-text
 * card ~9dp shorter than the design. Applied through one helper.
 */
private val FullLineHeight = LineHeightStyle(
    alignment = LineHeightStyle.Alignment.Center,
    trim = LineHeightStyle.Trim.None,
)

private fun TextStyle.withFullLineHeight(): TextStyle = copy(
    lineHeightStyle = FullLineHeight,
    platformStyle = PlatformTextStyle(includeFontPadding = false),
)

val AppTypography = Typography(
    headlineLarge = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 32.sp,
        lineHeight = 40.sp,
    ).withFullLineHeight(),
    headlineMedium = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 28.sp,
        lineHeight = 36.sp,
        fontFeatureSettings = "tnum",
    ).withFullLineHeight(),
    headlineSmall = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 24.sp,
        lineHeight = 32.sp,
    ).withFullLineHeight(),
    titleLarge = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
    ).withFullLineHeight(),
    titleMedium = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 16.sp,
        lineHeight = 24.sp,
        letterSpacing = 0.15.sp,
    ).withFullLineHeight(),
    titleSmall = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.1.sp,
    ).withFullLineHeight(),
    bodyLarge = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 24.sp,
        letterSpacing = 0.5.sp,
    ).withFullLineHeight(),
    bodyMedium = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.25.sp,
    ).withFullLineHeight(),
    bodySmall = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.4.sp,
    ).withFullLineHeight(),
    labelLarge = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.1.sp,
    ).withFullLineHeight(),
    labelMedium = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.5.sp,
    ).withFullLineHeight(),
    labelSmall = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.5.sp,
    ).withFullLineHeight(),
)

/** The type scale in the theme's fonts: [AppFonts.numbers] on the headline styles, which hold figures. */
internal fun typographyWith(fonts: AppFonts): Typography = with(AppTypography) {
    copy(
        headlineLarge = headlineLarge.copy(fontFamily = fonts.numbers),
        headlineMedium = headlineMedium.copy(fontFamily = fonts.numbers),
        headlineSmall = headlineSmall.copy(fontFamily = fonts.numbers),
        titleLarge = titleLarge.copy(fontFamily = fonts.text),
        titleMedium = titleMedium.copy(fontFamily = fonts.text),
        titleSmall = titleSmall.copy(fontFamily = fonts.text),
        bodyLarge = bodyLarge.copy(fontFamily = fonts.text, letterSpacing = 0.15.sp),
        bodyMedium = bodyMedium.copy(fontFamily = fonts.text, letterSpacing = 0.1.sp),
        bodySmall = bodySmall.copy(fontFamily = fonts.text, letterSpacing = 0.1.sp),
        labelLarge = labelLarge.copy(fontFamily = fonts.text),
        labelMedium = labelMedium.copy(fontFamily = fonts.text),
        labelSmall = labelSmall.copy(fontFamily = fonts.text),
    )
}

/** A big figure in the theme's number font. Tabular, so it does not jump as it changes. */
@Composable
@ReadOnlyComposable
fun numberStyle(size: TextUnit): TextStyle = TextStyle(
    fontFamily = LocalAppFonts.current.numbers,
    fontWeight = FontWeight.Bold,
    fontSize = size,
    lineHeight = size * 1.2f,
    fontFeatureSettings = "tnum",
).withFullLineHeight()

/** The small spaced label of the ring screens; the text itself goes in upper case ([uppercaseLabel]). */
@Composable
@ReadOnlyComposable
fun microLabelStyle(size: TextUnit = 11.sp): TextStyle = TextStyle(
    fontFamily = LocalAppFonts.current.text,
    fontWeight = FontWeight.Bold,
    fontSize = size,
    lineHeight = size * 1.4f,
    letterSpacing = 0.08.em,
).withFullLineHeight()

/** [this] in upper case under the app's language, for [microLabelStyle]. */
fun String.uppercaseLabel(): String = uppercase(Locale.getDefault())
