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
 * network to fetch them from. Each file is one variable font, so one resource
 * gives every weight. Their licences are in THIRD_PARTY_NOTICES.md.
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

internal val StandardFonts = AppFonts(
    text = variableFamily(R.font.inter),
    numbers = variableFamily(R.font.space_grotesk, maxWeight = FontWeight.Bold.weight),
)
