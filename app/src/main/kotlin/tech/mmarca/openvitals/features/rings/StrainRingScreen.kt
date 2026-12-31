package tech.mmarca.openvitals.features.rings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.sp
import java.time.Duration
import tech.mmarca.openvitals.R
import tech.mmarca.openvitals.core.presentation.UnitFormatter
import tech.mmarca.openvitals.domain.daily.DailyMetric
import tech.mmarca.openvitals.domain.daily.MaxStrain
import tech.mmarca.openvitals.features.activity.exerciseTypeLabel
import tech.mmarca.openvitals.features.today.CardLabel
import tech.mmarca.openvitals.features.today.DayActivity
import tech.mmarca.openvitals.features.today.StrainGap
import tech.mmarca.openvitals.features.today.formatStrain
import tech.mmarca.openvitals.features.today.labelRes
import tech.mmarca.openvitals.ui.components.OpenVitalsCard
import tech.mmarca.openvitals.ui.theme.BrandColors
import tech.mmarca.openvitals.ui.theme.Spacing
import tech.mmarca.openvitals.ui.theme.numberStyle

private val Rows = listOf(
    DailyMetric.MODERATE_ZONES,
    DailyMetric.HIGH_ZONES,
    DailyMetric.STRENGTH_TIME,
    DailyMetric.STEPS,
    DailyMetric.CALORIES,
)

private val WeekMetrics = listOf(DailyMetric.STRAIN, DailyMetric.MODERATE_ZONES, DailyMetric.STEPS, DailyMetric.CALORIES)

/** The day's strain: how it stands against the one suggested, where it came from, and the week. */
@Composable
fun StrainRingScreen(viewModel: DayDetailViewModel, unitFormatter: UnitFormatter, navigation: RingsNavigation) {
    DayDetailScaffold(viewModel) { display -> strainRing(display, unitFormatter, navigation) }
}

internal fun LazyListScope.strainRing(
    display: DayDetailDisplay,
    unitFormatter: UnitFormatter,
    navigation: RingsNavigation,
) {
    val strain = display.today.strain
    val optimal = display.today.optimalStrain
    item(key = "ring") {
        BigRing(
            value = strain?.let { formatStrain(it.strain) } ?: stringResource(R.string.today_value_missing),
            label = stringResource(DailyMetric.STRAIN.labelRes),
            fraction = ((strain?.strain ?: 0.0) / MaxStrain).toFloat(),
            color = BrandColors.Strain,
            question = R.string.ring_what_is_strain,
            info = DailyMetric.STRAIN.info,
            target = optimal?.let { (it.start / MaxStrain).toFloat()..(it.endInclusive / MaxStrain).toFloat() },
        )
    }
    strainInsight(display)
    if (strain != null) {
        item(key = "zones") { ZonesCard(strain.zoneMinutes, unitFormatter) }
    }
    item(key = "rows") { MetricRowsCard(Rows, display, unitFormatter, navigation) }
    item(key = "legend") { SmallNote(stringResource(R.string.ring_legend_strain), Gutter) }
    if (display.workouts.isNotEmpty()) {
        item(key = "workouts") { WorkoutsCard(display.workouts, unitFormatter, navigation.onOpenActivity) }
    }
    weeklyTrends(WeekMetrics, display, unitFormatter, navigation)
    item(key = "all") {
        AllDataButton(onClick = { navigation.onOpenAllData(DailyMetric.STRAIN, display.day.date) })
    }
}

private fun LazyListScope.strainInsight(display: DayDetailDisplay) {
    val strain = display.today.strain?.strain
    val optimal = display.today.optimalStrain
    if (strain == null && display.today.strainGap == null) return
    if (strain != null && optimal == null) return
    item(key = "insight") {
        val text = when {
            strain == null || optimal == null -> stringResource(
                when (display.today.strainGap) {
                    StrainGap.NO_ZONES -> R.string.today_strain_missing_zones
                    StrainGap.CALIBRATING -> R.string.today_strain_calibrating
                    else -> R.string.today_strain_missing_samples
                },
            )
            else -> {
                val from = formatStrain(optimal.start)
                val to = formatStrain(optimal.endInclusive)
                when {
                    strain < optimal.start ->
                        stringResource(R.string.ring_insight_strain_below, formatStrain(optimal.start - strain), from, to)
                    strain > optimal.endInclusive -> stringResource(R.string.ring_insight_strain_above, from, to)
                    else -> stringResource(R.string.ring_insight_strain_inside, from, to)
                }
            }
        }
        InsightBox(text, Gutter)
    }
}

/** Time in each zone, the hardest first. */
@Composable
private fun ZonesCard(zoneMinutes: List<Double>, unitFormatter: UnitFormatter) {
    val longest = zoneMinutes.maxOrNull()?.coerceAtLeast(1.0) ?: return
    ExplainedCard(stringResource(R.string.ring_zones_title), DailyMetric.MODERATE_ZONES) {
        zoneMinutes.withIndex().reversed().forEach { (index, minutes) ->
            BarLine(
                name = stringResource(R.string.today_zone_label, index + 1),
                value = unitFormatter.duration(Duration.ofSeconds((minutes * 60).toLong()).toMillis()),
                parts = listOf((minutes / longest).toFloat() to BrandColors.Zones[index.coerceIn(BrandColors.Zones.indices)]),
            )
        }
    }
}

@Composable
private fun WorkoutsCard(workouts: List<DayActivity>, unitFormatter: UnitFormatter, onOpen: (String) -> Unit) {
    OpenVitalsCard(modifier = Gutter.fillMaxWidth()) {
        Column {
            CardLabel(stringResource(R.string.ring_day_activities), Modifier.padding(Spacing.lg))
            workouts.forEach { workout ->
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { workout.workoutId?.let(onOpen) }
                        .padding(horizontal = Spacing.lg, vertical = Spacing.md),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = workout.title ?: exerciseTypeLabel(workout.exerciseType ?: 0),
                            style = MaterialTheme.typography.titleSmall,
                        )
                        SmallNote(unitFormatter.duration(workout.duration.toMillis()))
                    }
                    Text(
                        text = workout.strain?.let(::formatStrain) ?: stringResource(R.string.today_value_missing),
                        style = numberStyle(18.sp),
                    )
                }
            }
        }
    }
}
