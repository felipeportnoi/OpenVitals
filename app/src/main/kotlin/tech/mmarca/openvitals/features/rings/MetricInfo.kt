package tech.mmarca.openvitals.features.rings

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import tech.mmarca.openvitals.R
import tech.mmarca.openvitals.domain.daily.DailyMetric
import tech.mmarca.openvitals.features.today.CardLabel
import tech.mmarca.openvitals.ui.theme.Spacing

/** What a figure is, how the app gets it, and what a good one looks like. */
internal data class MetricInfo(
    @param:StringRes val title: Int,
    @param:StringRes val what: Int,
    @param:StringRes val how: Int,
    @param:StringRes val good: Int,
)

internal val StressInfo =
    MetricInfo(R.string.today_monitor_stress, R.string.info_stress_what, R.string.info_stress_how, R.string.info_stress_good)

internal val MeasuredStressInfo =
    MetricInfo(R.string.today_monitor_stress, R.string.info_stress_measured_what, R.string.info_stress_measured_how, R.string.info_stress_measured_good)

internal val DailyMetric.info: MetricInfo
    get() = when (this) {
        DailyMetric.SLEEP_SCORE ->
            MetricInfo(R.string.metric_sleep_score, R.string.info_sleep_score_what, R.string.info_sleep_score_how, R.string.info_sleep_score_good)
        DailyMetric.SLEEP_TIME ->
            MetricInfo(R.string.metric_sleep_time, R.string.info_sleep_time_what, R.string.info_sleep_time_how, R.string.info_sleep_time_good)
        DailyMetric.SLEEP_VS_NEED ->
            MetricInfo(R.string.metric_sleep_vs_need, R.string.info_sleep_vs_need_what, R.string.info_sleep_vs_need_how, R.string.info_sleep_vs_need_good)
        DailyMetric.SLEEP_CONSISTENCY ->
            MetricInfo(R.string.metric_sleep_consistency, R.string.info_sleep_consistency_what, R.string.info_sleep_consistency_how, R.string.info_sleep_consistency_good)
        DailyMetric.SLEEP_EFFICIENCY ->
            MetricInfo(R.string.metric_sleep_efficiency, R.string.info_sleep_efficiency_what, R.string.info_sleep_efficiency_how, R.string.info_sleep_efficiency_good)
        DailyMetric.RESTORATIVE_SLEEP ->
            MetricInfo(R.string.metric_restorative_sleep, R.string.info_restorative_sleep_what, R.string.info_restorative_sleep_how, R.string.info_restorative_sleep_good)
        DailyMetric.SLEEP_STRESS ->
            MetricInfo(R.string.metric_sleep_stress, R.string.info_sleep_stress_what, R.string.info_sleep_stress_how, R.string.info_sleep_stress_good)
        DailyMetric.RECOVERY ->
            MetricInfo(R.string.metric_recovery, R.string.info_recovery_what, R.string.info_recovery_how, R.string.info_recovery_good)
        DailyMetric.HRV ->
            MetricInfo(R.string.metric_hrv, R.string.info_hrv_what, R.string.info_hrv_how, R.string.info_hrv_good)
        DailyMetric.RESTING_HEART_RATE ->
            MetricInfo(R.string.metric_resting_heart_rate, R.string.info_resting_heart_rate_what, R.string.info_resting_heart_rate_how, R.string.info_resting_heart_rate_good)
        DailyMetric.RESPIRATORY_RATE ->
            MetricInfo(R.string.metric_respiratory_rate, R.string.info_respiratory_rate_what, R.string.info_respiratory_rate_how, R.string.info_respiratory_rate_good)
        DailyMetric.OXYGEN_SATURATION ->
            MetricInfo(R.string.metric_oxygen_saturation, R.string.info_oxygen_saturation_what, R.string.info_oxygen_saturation_how, R.string.info_oxygen_saturation_good)
        DailyMetric.SKIN_TEMPERATURE ->
            MetricInfo(R.string.metric_skin_temperature, R.string.info_skin_temperature_what, R.string.info_skin_temperature_how, R.string.info_skin_temperature_good)
        DailyMetric.STRAIN ->
            MetricInfo(R.string.metric_strain, R.string.info_strain_what, R.string.info_strain_how, R.string.info_strain_good)
        DailyMetric.MODERATE_ZONES ->
            MetricInfo(R.string.metric_moderate_zones, R.string.info_moderate_zones_what, R.string.info_moderate_zones_how, R.string.info_moderate_zones_good)
        DailyMetric.HIGH_ZONES ->
            MetricInfo(R.string.metric_high_zones, R.string.info_high_zones_what, R.string.info_high_zones_how, R.string.info_high_zones_good)
        DailyMetric.STRENGTH_TIME ->
            MetricInfo(R.string.metric_strength_time, R.string.info_strength_time_what, R.string.info_strength_time_how, R.string.info_strength_time_good)
        DailyMetric.STEPS ->
            MetricInfo(R.string.metric_steps, R.string.info_steps_what, R.string.info_steps_how, R.string.info_steps_good)
        DailyMetric.CALORIES ->
            MetricInfo(R.string.metric_calories, R.string.info_calories_what, R.string.info_calories_how, R.string.info_calories_good)
    }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MetricInfoSheet(info: MetricInfo, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = Spacing.xl)
                .padding(bottom = Spacing.xl),
            verticalArrangement = Arrangement.spacedBy(Spacing.lg),
        ) {
            Text(text = stringResource(info.title), style = MaterialTheme.typography.titleLarge)
            InfoPart(R.string.info_what, info.what)
            InfoPart(R.string.info_how, info.how)
            InfoPart(R.string.info_good, info.good)
        }
    }
}

@Composable
private fun InfoPart(@StringRes title: Int, @StringRes body: Int) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        CardLabel(stringResource(title))
        Text(text = stringResource(body), style = MaterialTheme.typography.bodyMedium)
    }
}
