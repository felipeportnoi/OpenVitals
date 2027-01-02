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
import tech.mmarca.openvitals.core.presentation.UnitFormatter
import tech.mmarca.openvitals.domain.daily.DailyMetric
import tech.mmarca.openvitals.domain.strap.LiveStepCount
import tech.mmarca.openvitals.ui.components.OpenVitalsCard
import tech.mmarca.openvitals.ui.theme.Spacing
import tech.mmarca.openvitals.ui.theme.figureText
import tech.mmarca.openvitals.ui.theme.numberStyle

/** What the band last said of a day; [isLive] while it goes on saying it. */
internal data class StrapTotals(val totals: StepTotals, val date: LocalDate, val isLive: Boolean)

/** How much the user has moved today. What is null is not known. */
@Immutable
data class MovementNow(val steps: Long?, val distanceMeters: Int?, val calories: Int?, val isLive: Boolean)

/** Today's movement for a page that shows today with the band read directly; null on any other. */
internal fun LiveStepCount.movement(state: TodayUiState, strap: StrapTotals?, now: Instant, zone: ZoneId): MovementNow? {
    val today = now.atZone(zone).toLocalDate()
    if (!state.hasStrap || state.selectedDate != today) return null
    val history = state.stepsHistory
    val dayStart = today.atStartOfDay(zone).toInstant()
    if (strap == null || strap.date != today) return MovementNow(resting(history, dayStart), null, null, isLive = false)
    return MovementNow(
        // An old total says nothing about a history read since.
        steps = if (strap.isLive) live(strap.totals, history, dayStart, now) else resting(history, dayStart),
        distanceMeters = strap.totals.distanceMeters,
        calories = strap.totals.calories,
        isLive = strap.isLive,
    )
}

/** Today's steps with the distance and calories beside them. [movement] is read here alone: it changes at each step. */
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
            val caption = listOfNotNull(
                if (now.isLive) stringResource(R.string.today_heart_rate_live) else null,
                now.distanceMeters?.let { unitFormatter.distance(it.toDouble()).text },
                now.calories?.let { stringResource(R.string.today_movement_calories, unitFormatter.energy(it.toDouble()).text) },
            ).joinToString(" · ")
            Text(
                text = caption.ifEmpty { stringResource(R.string.today_movement_waiting) },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
