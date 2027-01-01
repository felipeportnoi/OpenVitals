package tech.mmarca.openvitals.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import tech.mmarca.openvitals.domain.daily.RecoveryBand

/** The data colours of the ring screens. The same under every visual theme: they mean the same thing. */
object BrandColors {
    val Sleep = Color(0xFF8FB3D9)
    val Strain = Color(0xFF1E9BF0)

    /** Recovery's three bands; green is also "in range" and "better than usual". */
    val Good = Color(0xFF19E62E)
    val Medium = Color(0xFFFFD23F)
    val Low = Color(0xFFFF7468)

    /** Worse than usual, or a figure to improve. */
    val Attention = Medium

    /** The user's usual range, wherever one is drawn; also what a chart's other days fade to. */
    val Normal = Color(0xFF6B8A90)

    val DeepSleep = Color(0xFF9B6BFF)
    val RemSleep = Color(0xFFE879F9)
    val LightSleep = Color(0xFF8FB3D9)
    val AwakeSleep = Color(0xFFE3E8EE)

    /** Heart rate zones, zone 1 first. */
    val Zones = listOf(
        Color(0xFFC9D1DB),
        Color(0xFF8FB3D9),
        Color(0xFF4C8DFF),
        Color(0xFFF4B27A),
        Color(0xFFF05A2B),
    )

    /** Food: energy eaten and the three macros. */
    val Energy = Color(0xFF2EC4B6)
    val Carbs = Color(0xFF3FA9F5)
    val Protein = Color(0xFF9B6BFF)
    val Fat = Color(0xFFF2A93B)

    /** Ink on a filled data colour: every one of them is light enough for it. */
    val OnData = Color(0xFF0B0F14)
}

/** The colour the top of the home screen takes from the day's recovery. White reads on it: large text at [top], any from the middle down. */
data class DayTone(val top: Color, val bottom: Color)

internal val NoRecoveryTone = DayTone(Color(0xFF55757F), Color(0xFF2A434B))

/** The tone of a day with this recovery, or of one without a score. */
fun RecoveryBand?.dayTone(): DayTone = when (this) {
    RecoveryBand.GREEN -> DayTone(Color(0xFF009E47), Color(0xFF00563A))
    RecoveryBand.YELLOW -> DayTone(Color(0xFFB87000), Color(0xFF6B3E00))
    RecoveryBand.RED -> DayTone(Color(0xFFE2403C), Color(0xFF85182A))
    null -> NoRecoveryTone
}

fun RecoveryBand.color(): Color = when (this) {
    RecoveryBand.GREEN -> BrandColors.Good
    RecoveryBand.YELLOW -> BrandColors.Medium
    RecoveryBand.RED -> BrandColors.Low
}

private const val LightThemeDarkening = 0.5f

/** This data colour as text: as it is on a dark page, darkened on a light one, where it would not read. */
@Composable
@ReadOnlyComposable
fun Color.asText(): Color =
    if (MaterialTheme.colorScheme.background.luminance() > 0.5f) lerp(this, Color.Black, LightThemeDarkening) else this
