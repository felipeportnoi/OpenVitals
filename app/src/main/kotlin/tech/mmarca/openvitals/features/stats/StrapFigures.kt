package tech.mmarca.openvitals.features.stats

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Air
import androidx.compose.material.icons.outlined.DirectionsRun
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.FitnessCenter
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import java.time.Instant
import kotlin.math.roundToInt
import tech.mmarca.openvitals.R
import tech.mmarca.openvitals.data.strap.StrapDays
import tech.mmarca.openvitals.domain.strap.LowOxygenPercent
import tech.mmarca.openvitals.domain.strap.StrapDay
import tech.mmarca.openvitals.domain.strap.TimeSpan
import tech.mmarca.openvitals.domain.strap.WorkoutEffect
import tech.mmarca.openvitals.features.rings.DayDetailDisplay

internal suspend fun StrapDays.of(page: DayDetailDisplay): StrapDay =
    of(page.day.date, page.today.activities.firstOrNull { it.isSleep }?.let { TimeSpan(it.start, it.end) })

internal val StrapFigure.icon: ImageVector
    get() = when (this) {
        StrapFigure.SLEEP_OXYGEN -> Icons.Outlined.Air
        StrapFigure.PAI -> Icons.Outlined.Speed
        StrapFigure.TRAINING_EFFECT -> Icons.Outlined.DirectionsRun
        StrapFigure.TRAINING_LOAD -> Icons.Outlined.FitnessCenter
        StrapFigure.RECOVERY -> Icons.Outlined.FavoriteBorder
    }

/** A figure of the strap in words: [caption] says what [value] is. */
internal data class StrapText(val value: Text, val caption: Text, val detail: Text? = null) {
    /** A string resource with its arguments, or the text itself when [res] is null. */
    class Text(val res: Int?, vararg val args: Any) {
        @Composable
        fun resolve(): String = if (res == null) args.joinToString("") else stringResource(res, *args)
    }
}

private fun plain(text: Any) = StrapText.Text(null, text)
private fun text(res: Int, vararg args: Any) = StrapText.Text(res, *args)

internal fun effectText(effect: Double): String = "%.1f".format(effect)

/** Null when the strap gave nothing for it. Of several workouts, the last that has the figure. */
internal fun StrapDay.textOf(figure: StrapFigure): StrapText? {
    fun last(has: (WorkoutEffect) -> Any?) = workouts.lastOrNull { has(it) != null }
    return when (figure) {
        StrapFigure.SLEEP_OXYGEN -> oxygen?.let {
            StrapText(
                text(R.string.strap_percent, it.lowest), text(R.string.strap_oxygen_lowest), text(R.string.strap_oxygen_low, it.low, it.readings, LowOxygenPercent),
            )
        }
        StrapFigure.PAI -> pai?.let {
            StrapText(plain(it.week.roundToInt()), text(R.string.strap_pai_week), text(R.string.strap_pai_day, it.day.roundToInt()))
        }
        StrapFigure.TRAINING_EFFECT -> last { it.aerobic ?: it.anaerobic }?.let {
            val aerobic = it.aerobic?.let(::effectText)
            val anaerobic = it.anaerobic?.let(::effectText)
            if (aerobic != null) {
                StrapText(plain(aerobic), text(R.string.strap_effect_aerobic), anaerobic?.let { value -> text(R.string.strap_effect_anaerobic_value, value) })
            } else {
                StrapText(plain(anaerobic.orEmpty()), text(R.string.strap_effect_anaerobic))
            }
        }
        StrapFigure.TRAINING_LOAD -> last { it.load }?.load?.let { StrapText(plain(it), text(R.string.strap_last_workout)) }
        StrapFigure.RECOVERY -> last { it.recovery }?.recovery?.let {
            StrapText(text(R.string.strap_bpm, it.drop), text(R.string.strap_recovery_drop), text(R.string.strap_recovery_from_to, it.fromBpm, it.toBpm))
        }
    }
}

@Composable
internal fun StrapStatCard(figure: StrapFigure, strap: StrapDay?, onClick: () -> Unit, modifier: Modifier) {
    val text = strap?.textOf(figure)
    VerdictCard(
        icon = figure.icon,
        title = stringResource(figure.labelRes),
        detail = text?.detail?.resolve(),
        value = text?.value?.resolve(),
        word = text?.caption?.resolve() ?: stringResource(if (strap == null) R.string.loading else R.string.today_plan_unknown),
        color = null,
        isGood = false,
        onClick = onClick,
        modifier = modifier,
    )
}

/** The name of the day's workout that was under way at [start]; the strap and Zepp may be a little apart. */
internal fun DayDetailDisplay.workoutAt(start: Instant) =
    workouts.firstOrNull { start >= it.start.minusSeconds(StartSlackSeconds) && start < it.end }

private const val StartSlackSeconds = 120L
