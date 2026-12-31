@file:OptIn(ExperimentalTextApi::class)

package tech.mmarca.openvitals.ui.theme

import androidx.annotation.FontRes
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import tech.mmarca.openvitals.R

/*
 * The fonts ship inside the app, cut to the Latin alphabet: there is no
 * network to fetch them from. Most files are one variable font, so one
 * resource gives every weight; Barlow's are a file per weight. Their licences are in THIRD_PARTY_NOTICES.md.
 */

private val Weights = listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold, FontWeight.ExtraBold)

/** Every weight of the variable font [resource]; one above [maxWeight], its heaviest, is drawn as that. */
internal fun variableFamily(@FontRes resource: Int, maxWeight: Int = FontWeight.ExtraBold.weight): FontFamily =
    FontFamily(
        Weights.map { weight ->
            Font(
                resId = resource,
                weight = weight,
                variationSettings = FontVariation.Settings(FontVariation.weight(minOf(weight.weight, maxWeight))),
            )
        },
    )

private val Barlow = FontFamily(
    Font(R.font.sport_text_regular, FontWeight.Normal),
    Font(R.font.standard_text_medium, FontWeight.Medium),
    Font(R.font.sport_text_semibold, FontWeight.SemiBold),
    Font(R.font.sport_text_bold, FontWeight.Bold),
)

/** Barlow, and Barlow Semi Condensed for the figures. */
internal val StandardFonts = AppFonts(
    text = Barlow,
    numbers = FontFamily(Font(R.font.standard_numbers, FontWeight.SemiBold)),
    fiveSizes = true,
)

internal val ClassicFonts = AppFonts(
    text = variableFamily(R.font.inter),
    numbers = variableFamily(R.font.space_grotesk, maxWeight = FontWeight.Bold.weight),
)

internal val OledFonts = AppFonts(
    text = variableFamily(R.font.oled_text, maxWeight = FontWeight.Bold.weight),
    numbers = variableFamily(R.font.oled_numbers),
)

/** One serif for both. */
internal val NightFonts = variableFamily(R.font.night_text, maxWeight = FontWeight.Bold.weight)
    .let { AppFonts(text = it, numbers = it) }

internal val SoftFonts = AppFonts(
    text = variableFamily(R.font.soft_text),
    numbers = variableFamily(R.font.soft_numbers, maxWeight = FontWeight.Bold.weight),
)

internal val SportFonts = AppFonts(
    text = FontFamily(
        Font(R.font.sport_text_regular, FontWeight.Normal),
        Font(R.font.sport_text_semibold, FontWeight.SemiBold),
        Font(R.font.sport_text_bold, FontWeight.Bold),
    ),
    numbers = FontFamily(
        Font(R.font.sport_numbers_semibold, FontWeight.SemiBold),
        Font(R.font.sport_numbers_bold, FontWeight.Bold),
    ),
)

internal val EditorialFonts = AppFonts(
    text = variableFamily(R.font.editorial_text),
    numbers = variableFamily(R.font.editorial_numbers),
)
