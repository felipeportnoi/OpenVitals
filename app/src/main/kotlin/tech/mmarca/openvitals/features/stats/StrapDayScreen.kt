package tech.mmarca.openvitals.features.stats

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlin.math.roundToInt
import tech.mmarca.openvitals.R
import tech.mmarca.openvitals.core.presentation.DateTimeFormatterProvider
import tech.mmarca.openvitals.domain.strap.LowOxygenPercent
import tech.mmarca.openvitals.domain.strap.StrapDay
import tech.mmarca.openvitals.domain.strap.WorkoutEffect
import tech.mmarca.openvitals.features.activity.exerciseTypeLabel
import tech.mmarca.openvitals.features.rings.DayDetailDisplay
import tech.mmarca.openvitals.features.rings.DayDetailScaffold
import tech.mmarca.openvitals.features.rings.DayDetailViewModel
import tech.mmarca.openvitals.features.rings.Gutter
import tech.mmarca.openvitals.features.rings.SmallNote
import tech.mmarca.openvitals.features.today.CardFigureSize
import tech.mmarca.openvitals.features.today.CardLabel
import tech.mmarca.openvitals.features.today.localTime
import tech.mmarca.openvitals.ui.components.OpenVitalsCard
import tech.mmarca.openvitals.ui.theme.Spacing
import tech.mmarca.openvitals.ui.theme.numberStyle

/** Everything the strap says of a day that Health Connect does not keep; what is missing says so. */
@Composable
fun StrapDayScreen(day: DayDetailViewModel, viewModel: StrapDayViewModel) {
    val page = day.uiState.collectAsStateWithLifecycle().value.display
    val strap by viewModel.day.collectAsStateWithLifecycle()
    LaunchedEffect(page) { page?.let(viewModel::load) }
    DayDetailScaffold(day) { display -> strap?.takeIf { it.date == display.day.date }?.let { strapDayItems(it, display) } }
}

internal fun LazyListScope.strapDayItems(strap: StrapDay, display: DayDetailDisplay) {
    if (!strap.isRead) item(key = "off") { SmallNote(stringResource(R.string.strap_day_off), Gutter) }
    item(key = "oxygen") { OxygenCard(strap) }
    item(key = "pai") { PaiCard(strap) }
    if (strap.workouts.isEmpty()) {
        item(key = "workouts") {
            StrapCard(stringResource(R.string.strap_day_workouts)) { Missing(R.string.strap_day_no_workouts) }
        }
    }
    strap.workouts.forEach { workout -> item(key = workout.start.epochSecond) { WorkoutCard(workout, strap.offersRecovery, display) } }
    item(key = "note") { SmallNote(stringResource(R.string.strap_day_note), Gutter) }
}

@Composable
private fun OxygenCard(strap: StrapDay) = StrapCard(stringResource(R.string.strap_figure_oxygen)) {
    val oxygen = strap.oxygen ?: return@StrapCard Missing(R.string.strap_oxygen_missing)
    Figure(R.string.strap_oxygen_lowest, stringResource(R.string.strap_percent, oxygen.lowest))
    Explanation(stringResource(R.string.strap_oxygen_low, oxygen.low, oxygen.readings, LowOxygenPercent))
    oxygen.drops?.let { Figure(R.string.strap_oxygen_drops, it.toString()) }
    Explanation(stringResource(R.string.strap_oxygen_note))
}

@Composable
private fun PaiCard(strap: StrapDay) = StrapCard(stringResource(R.string.strap_figure_pai)) {
    val pai = strap.pai ?: return@StrapCard Missing(R.string.strap_pai_missing)
    Figure(R.string.strap_pai_week, pai.week.roundToInt().toString())
    Figure(R.string.strap_pai_of_day, pai.day.roundToInt().toString())
    Explanation(stringResource(R.string.strap_pai_note))
}

@Composable
private fun WorkoutCard(workout: WorkoutEffect, offersRecovery: Boolean?, display: DayDetailDisplay) {
    val known = display.workoutAt(workout.start)
    val name = known?.let { it.title ?: exerciseTypeLabel(it.exerciseType ?: 0) } ?: stringResource(R.string.strap_day_workout)
    val time = workout.start.localTime(remember { DateTimeFormatterProvider().shortTime() })
    StrapCard("$name, $time") {
        Figure(R.string.strap_effect_aerobic, workout.aerobic?.let(::effectText))
        Figure(R.string.strap_effect_anaerobic, workout.anaerobic?.let(::effectText))
        Figure(R.string.strap_figure_load, workout.load?.toString())
        Explanation(stringResource(R.string.strap_effect_note))
        val recovery = workout.recovery
        Figure(R.string.strap_figure_recovery, recovery?.let { stringResource(R.string.strap_bpm, it.drop) })
        Explanation(
            when {
                recovery != null -> stringResource(R.string.strap_recovery_from_to, recovery.fromBpm, recovery.toBpm)
                offersRecovery == false -> stringResource(R.string.strap_recovery_not_offered)
                else -> stringResource(R.string.strap_recovery_missing)
            },
        )
    }
}

@Composable
private fun StrapCard(title: String, content: @Composable () -> Unit) {
    OpenVitalsCard(modifier = Gutter.fillMaxWidth()) {
        Column(modifier = Modifier.padding(Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            CardLabel(title)
            content()
        }
    }
}

/** A null [value] shows as missing, never as zero. */
@Composable
private fun Figure(label: Int, value: String?) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(label), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Text(value ?: stringResource(R.string.today_value_missing), style = numberStyle(CardFigureSize))
    }
}

@Composable
private fun Explanation(text: String) = SmallNote(text)

@Composable
private fun Missing(text: Int) = Text(stringResource(text), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
