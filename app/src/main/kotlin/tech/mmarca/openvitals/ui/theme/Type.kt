package tech.mmarca.openvitals.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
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

/** The five sizes of DESIGN.md, "Tipografia": the main figure, a second figure, a title, body, a label. */
internal object TypeSizes {
    val hero = 72.sp
    val figure = 28.sp
    val title = 20.sp
    val body = 16.sp
    val label = 13.sp

    /** The one of the five that stands for [size], which a screen asks for whatever the look. */
    fun nearest(size: TextUnit): TextUnit = when {
        size.value <= 14f -> label
        size.value <= 17f -> body
        size.value <= 23f -> title
        size.value < 40f -> figure
        else -> hero
    }
}

private fun fiveSizeTypography(fonts: AppFonts): Typography {
    fun style(size: TextUnit, weight: FontWeight, figures: Boolean = false) = TextStyle(
        fontFamily = if (figures) fonts.numbers else fonts.text,
        fontWeight = weight,
        fontSize = size,
        lineHeight = size * if (size >= TypeSizes.figure) 1.15f else 1.4f,
        fontFeatureSettings = if (figures) "tnum" else null,
    ).withFullLineHeight()

    val hero = style(TypeSizes.hero, FontWeight.SemiBold, figures = true)
    val figure = style(TypeSizes.figure, FontWeight.SemiBold, figures = true)
    val body = style(TypeSizes.body, FontWeight.Normal)
    val rowTitle = style(TypeSizes.body, FontWeight.SemiBold)
    val label = style(TypeSizes.label, FontWeight.Medium)
    return Typography(
        displayLarge = hero,
        // Two and three of these stand side by side while an activity is recorded.
        displayMedium = figure,
        displaySmall = figure,
        headlineLarge = figure,
        headlineMedium = figure,
        headlineSmall = figure,
        titleLarge = style(TypeSizes.title, FontWeight.SemiBold),
        titleMedium = rowTitle,
        titleSmall = rowTitle,
        bodyLarge = body,
        bodyMedium = body,
        bodySmall = label,
        labelLarge = label,
        labelMedium = label,
        labelSmall = label,
    )
}

/** The type scale in the theme's fonts: [AppFonts.numbers] on the headline styles, which hold figures. */
internal fun typographyWith(fonts: AppFonts): Typography = if (fonts.fiveSizes) fiveSizeTypography(fonts) else with(AppTypography) {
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
fun numberStyle(size: TextUnit): TextStyle {
    val fonts = LocalAppFonts.current
    val drawn = if (fonts.fiveSizes) TypeSizes.nearest(size) else size
    return TextStyle(
        fontFamily = fonts.numbers,
        fontWeight = if (fonts.fiveSizes) FontWeight.SemiBold else FontWeight.Bold,
        fontSize = drawn,
        lineHeight = drawn * 1.2f,
        fontFeatureSettings = "tnum",
    ).withFullLineHeight()
}

/** [value] with its units small beside the digits, where the look asks for it: "52 ms", "7h 30m", "82%". */
@Composable
@ReadOnlyComposable
fun figureText(value: String): AnnotatedString =
    if (LocalAppFonts.current.fiveSizes) withSmallUnits(value) else AnnotatedString(value)

/** A text without a digit is a word, not a figure, and stays as it is. */
internal fun withSmallUnits(value: String): AnnotatedString = buildAnnotatedString {
    append(value)
    if (value.none { it.isDigit() }) return@buildAnnotatedString
    UnitLetters.findAll(value).forEach { addStyle(SpanStyle(fontSize = UnitShare.em), it.range.first, it.range.last + 1) }
}

private val UnitLetters = Regex("[\\p{L}%°/₂]+")
private const val UnitShare = 0.45f

/** The small spaced label of the ring screens; the text itself goes in upper case ([uppercaseLabel]). */
@Composable
@ReadOnlyComposable
fun microLabelStyle(size: TextUnit = 11.sp): TextStyle {
    val fonts = LocalAppFonts.current
    val drawn = if (fonts.fiveSizes) TypeSizes.label else size
    return TextStyle(
        fontFamily = fonts.text,
        fontWeight = if (fonts.fiveSizes) FontWeight.Medium else FontWeight.Bold,
        fontSize = drawn,
        lineHeight = drawn * 1.4f,
        letterSpacing = if (fonts.fiveSizes) 0.02.em else 0.08.em,
    ).withFullLineHeight()
}

/** [this] in upper case under the app's language, for [microLabelStyle]. */
fun String.uppercaseLabel(): String = uppercase(Locale.getDefault())
