package tech.mmarca.openvitals.features.trends

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlin.math.roundToInt
import tech.mmarca.healthcalculations.model.DatePeriod
import tech.mmarca.openvitals.R
import tech.mmarca.openvitals.core.period.TimeRange
import tech.mmarca.openvitals.core.presentation.DateTimeFormatterProvider
import tech.mmarca.openvitals.core.presentation.UnitFormatter
import tech.mmarca.openvitals.features.today.StrainColor
import tech.mmarca.openvitals.features.today.formatStrain
import tech.mmarca.openvitals.healthconnect.HealthConnectFeature
import tech.mmarca.openvitals.ui.components.DetailRow
import tech.mmarca.openvitals.ui.components.MetricBarChart
import tech.mmarca.openvitals.ui.components.MetricDetailScaffold
import tech.mmarca.openvitals.ui.components.OpenVitalsCard
import tech.mmarca.openvitals.ui.components.WithHealthConnectFeatureScreen
import tech.mmarca.openvitals.ui.theme.SleepColor
import tech.mmarca.openvitals.ui.theme.Spacing
import tech.mmarca.openvitals.features.today.RecoveryGreen

/**
 * The trends tab: recovery, strain and sleep day by day over a week or a
 * month, with the period's averages above the charts.
 */
@Composable
fun TrendsScreen(
    viewModel: TrendsViewModel,
    unitFormatter: UnitFormatter,
    dateTimeFormatterProvider: DateTimeFormatterProvider,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.resume() }

    WithHealthConnectFeatureScreen(
        feature = HealthConnectFeature.TODAY,
        isLoading = state.isLoading,
        showInlineSyncBanner = false,
    ) { hcUx ->
        MetricDetailScaffold(
            isLoading = state.isLoading,
            selectedRange = state.selectedRange,
            selectedDate = state.selectedDate,
            screenError = state.error,
            onRefresh = viewModel::refresh,
            onSelectRange = viewModel::selectRange,
            onPreviousPeriod = viewModel::previousPeriod,
            onNextPeriod = viewModel::nextPeriod,
            onSelectDate = viewModel::selectDate,
            // A day is the Today tab's job; the trends keep their range.
            onSelectDay = {},
            weekPeriodMode = state.weekPeriodMode,
            availableRanges = TrendRanges,
            syncPaused = hcUx.syncPaused,
        ) { period ->
            val display = state.display ?: return@MetricDetailScaffold
            trendsContent(display, state.selectedRange, period, unitFormatter, dateTimeFormatterProvider)
        }
    }
}

private fun LazyListScope.trendsContent(
    display: TrendsDisplay,
    range: TimeRange,
    period: DatePeriod,
    unitFormatter: UnitFormatter,
    dateTimeFormatterProvider: DateTimeFormatterProvider,
) {
    val cardModifier = Modifier.padding(horizontal = Spacing.lg)
    val hours = { value: Double -> unitFormatter.duration((value * 3_600_000).toLong()) }
    item { TrendsSummaryCard(display.summary, hours, modifier = cardModifier) }
    item {
        MetricBarChart(
            title = stringResource(R.string.today_ring_recovery),
            data = display.days.filter { it.recovery != null },
            selectedRange = range,
            period = period,
            accentColor = RecoveryGreen,
            summaryValue = display.summary.averageRecovery
                ?.let { stringResource(R.string.trends_average_percent, it) }
                ?: stringResource(R.string.today_value_missing),
            dateTimeFormatterProvider = dateTimeFormatterProvider,
            date = { it.date },
            value = { it.recovery!!.toDouble() },
            modifier = cardModifier,
            valueFormatter = { "${it.roundToInt()}" },
        )
    }
    item {
        Column(modifier = cardModifier, verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            MetricBarChart(
                title = stringResource(R.string.today_ring_strain),
                data = display.days.filter { it.strain != null },
                selectedRange = range,
                period = period,
                accentColor = StrainColor,
                summaryValue = display.summary.averageStrain
                    ?.let { stringResource(R.string.trends_average_value, formatStrain(it)) }
                    ?: stringResource(R.string.today_value_missing),
                dateTimeFormatterProvider = dateTimeFormatterProvider,
                date = { it.date },
                value = { it.strain!! },
                valueFormatter = ::formatStrain,
            )
            if (display.strainNeedsZones) {
                Text(
                    text = stringResource(R.string.today_strain_missing_zones),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
    item {
        MetricBarChart(
            title = stringResource(R.string.trends_sleep_hours),
            data = display.days.filter { it.sleepHours != null },
            selectedRange = range,
            period = period,
            accentColor = SleepColor,
            summaryValue = display.summary.averageSleepHours
                ?.let { stringResource(R.string.trends_average_value, hours(it)) }
                ?: stringResource(R.string.today_value_missing),
            dateTimeFormatterProvider = dateTimeFormatterProvider,
            date = { it.date },
            value = { it.sleepHours!! },
            modifier = cardModifier,
            goal = display.sleepGoalHours,
            valueFormatter = { String.format(java.util.Locale.ROOT, "%.1f", it) },
        )
    }
}

@Composable
private fun TrendsSummaryCard(summary: TrendsSummary, hours: (Double) -> String, modifier: Modifier = Modifier) {
    val missing = stringResource(R.string.today_value_missing)
    OpenVitalsCard(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            Text(text = stringResource(R.string.trends_averages_title), style = MaterialTheme.typography.titleMedium)
            DetailRow(
                label = stringResource(R.string.today_ring_recovery),
                value = summary.averageRecovery?.let { stringResource(R.string.today_percent_value, it) } ?: missing,
            )
            DetailRow(
                label = stringResource(R.string.trends_recovery_days),
                value = stringResource(R.string.trends_recovery_days_value, summary.greenDays, summary.yellowDays, summary.redDays),
            )
            DetailRow(
                label = stringResource(R.string.today_ring_strain),
                value = summary.averageStrain?.let(::formatStrain) ?: missing,
            )
            DetailRow(
                label = stringResource(R.string.trends_sleep_hours),
                value = summary.averageSleepHours?.let { asleep ->
                    summary.averageSleepNeedHours?.let { need ->
                        stringResource(R.string.today_sleep_asleep_vs_need, hours(asleep), hours(need))
                    } ?: hours(asleep)
                } ?: missing,
            )
            DetailRow(
                label = stringResource(R.string.today_sleep_performance_label),
                value = summary.averageSleepPerformance?.let { stringResource(R.string.today_percent_value, it) } ?: missing,
            )
            DetailRow(
                label = stringResource(R.string.today_hrv_label),
                value = summary.averageHrvMs?.let { stringResource(R.string.today_ms_value, it.roundToInt()) } ?: missing,
            )
            DetailRow(
                label = stringResource(R.string.today_resting_hr_label),
                value = summary.averageRestingHeartRate?.let { stringResource(R.string.today_bpm_value, it) } ?: missing,
            )
        }
    }
}
