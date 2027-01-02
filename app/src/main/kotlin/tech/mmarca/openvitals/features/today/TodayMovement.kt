package tech.mmarca.openvitals.features.today

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import org.openstrap.protocol.services.StepTotals
import tech.mmarca.openvitals.R
import tech.mmarca.openvitals.core.period.personalDay
import tech.mmarca.openvitals.core.period.personalStart
import tech.mmarca.openvitals.core.presentation.UnitFormatter
import tech.mmarca.openvitals.domain.daily.DailyMetric
import tech.mmarca.openvitals.domain.strap.KnownSteps
import tech.mmarca.openvitals.domain.strap.LiveStepCount
import tech.mmarca.openvitals.ui.components.OpenVitalsCard
import tech.mmarca.openvitals.ui.theme.Spacing
import tech.mmarca.openvitals.ui.theme.figureText
import tech.mmarca.openvitals.ui.theme.numberStyle

/** What the band last said of a day; [isLive] while it goes on saying it. */
internal data class StrapTotals(val totals: StepTotals, val date: LocalDate, val isLive: Boolean)

/**
 * The steps of the page's day in the history. The band counts from midnight, the day from when the user slept:
 * [sinceMidnight] is what the day has before the band's zero, or, below zero, what the band counted before the day began.
 */
data class StepsHistory(
    val known: KnownSteps,
    /** The calendar day the band counts. */
    val bandDay: LocalDate,
    val sinceMidnight: Long,
)

/** Today's steps; null while they are not known. */
@Immutable
data class MovementNow(val steps: Long?, val isLive: Boolean)

/** Today's steps for a page that shows today with the band read directly; null on any other. */
internal fun LiveStepCount.movement(state: TodayUiState, strap: StrapTotals?, now: Instant, zone: ZoneId): MovementNow? {
    if (!state.hasStrap || state.selectedDate != now.personalDay(zone)) return null
    val bandDay = now.atZone(zone).toLocalDate()
    val midnight = bandDay.atStartOfDay(zone).toInstant()
    val read = state.stepsHistory
    // Read before midnight: what it holds ends at the band's zero, and the rest is not known until it is read again.
    if (read != null && read.bandDay != bandDay) return MovementNow(read.known.count, isLive = false)
    // The day is not the band's, and how far they are apart is not known.
    if (read == null && state.selectedDate.personalStart(zone) != midnight) return MovementNow(null, isLive = false)
    val offset = read?.sinceMidnight ?: 0L
    val history = read?.let { KnownSteps((it.known.count - offset).coerceAtLeast(0), it.known.until.coerceAtLeast(midnight)) }
    val isLive = strap != null && strap.date == bandDay && strap.isLive
    // An old total says nothing about a history read since.
    val steps = if (isLive) live(strap!!.totals, history, midnight, now) else resting(history, midnight)
    return MovementNow(steps?.let { (it + offset).coerceAtLeast(0) }, isLive)
}

/** Today's steps. [movement] is read here alone: it changes at each step. */
@Composable
internal fun MovementCard(movement: () -> MovementNow?, unitFormatter: UnitFormatter, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val now = movement() ?: return
    OpenVitalsCard(modifier = modifier, onClick = onClick) {
        Column(modifier = Modifier.padding(Spacing.lg)) {
            CardLabel(stringResource(R.string.metric_steps))
            Text(
                text = figureText(now.steps?.let { DailyMetric.STEPS.format(it.toDouble(), unitFormatter) } ?: stringResource(R.string.today_value_missing)),
                style = numberStyle(CardFigureSize),
            )
            Text(
                text = stringResource(if (now.isLive) R.string.today_heart_rate_live else R.string.today_movement_waiting),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
