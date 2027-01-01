package tech.mmarca.openvitals.features.today

import android.content.res.Resources
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalResources
import java.util.Locale
import kotlin.math.roundToInt
import tech.mmarca.openvitals.R
import tech.mmarca.openvitals.core.presentation.UnitFormatter
import tech.mmarca.openvitals.domain.daily.DailyMetric
import tech.mmarca.openvitals.domain.daily.DailyMetricGroup
import tech.mmarca.openvitals.domain.daily.MetricChange
import tech.mmarca.openvitals.domain.daily.MetricStanding
import tech.mmarca.openvitals.domain.daily.StressLevel
import tech.mmarca.openvitals.domain.daily.StressScale
import tech.mmarca.openvitals.ui.theme.BrandColors

@get:StringRes
internal val DailyMetric.labelRes: Int
    get() = when (this) {
        DailyMetric.SLEEP_SCORE -> R.string.metric_sleep_score
        DailyMetric.SLEEP_TIME -> R.string.metric_sleep_time
        DailyMetric.SLEEP_VS_NEED -> R.string.metric_sleep_vs_need
        DailyMetric.SLEEP_CONSISTENCY -> R.string.metric_sleep_consistency
        DailyMetric.SLEEP_EFFICIENCY -> R.string.metric_sleep_efficiency
        DailyMetric.RESTORATIVE_SLEEP -> R.string.metric_restorative_sleep
        DailyMetric.SLEEP_STRESS -> R.string.metric_sleep_stress
        DailyMetric.RECOVERY -> R.string.metric_recovery
        DailyMetric.HRV -> R.string.metric_hrv
        DailyMetric.RESTING_HEART_RATE -> R.string.metric_resting_heart_rate
        DailyMetric.RESPIRATORY_RATE -> R.string.metric_respiratory_rate
        DailyMetric.OXYGEN_SATURATION -> R.string.metric_oxygen_saturation
        DailyMetric.SKIN_TEMPERATURE -> R.string.metric_skin_temperature
        DailyMetric.STRAIN -> R.string.metric_strain
        DailyMetric.MODERATE_ZONES -> R.string.metric_moderate_zones
        DailyMetric.HIGH_ZONES -> R.string.metric_high_zones
        DailyMetric.STRENGTH_TIME -> R.string.metric_strength_time
        DailyMetric.STEPS -> R.string.metric_steps
        DailyMetric.CALORIES -> R.string.metric_calories
    }

/** [value] of this metric with its unit. */
@Composable
internal fun DailyMetric.format(value: Double, unitFormatter: UnitFormatter): String =
    format(value, unitFormatter, LocalResources.current)

/** The same outside a screen. */
internal fun DailyMetric.format(value: Double, unitFormatter: UnitFormatter, resources: Resources): String = when (this) {
    DailyMetric.SLEEP_SCORE,
    DailyMetric.SLEEP_VS_NEED,
    DailyMetric.SLEEP_CONSISTENCY,
    DailyMetric.SLEEP_EFFICIENCY,
    DailyMetric.SLEEP_STRESS,
    DailyMetric.RECOVERY,
    DailyMetric.OXYGEN_SATURATION -> resources.getString(R.string.today_percent_value, value.roundToInt())
    DailyMetric.SLEEP_TIME,
    DailyMetric.RESTORATIVE_SLEEP,
    DailyMetric.MODERATE_ZONES,
    DailyMetric.HIGH_ZONES,
    DailyMetric.STRENGTH_TIME -> unitFormatter.duration((value * MillisPerMinute).toLong())
    DailyMetric.HRV -> resources.getString(R.string.today_ms_value, value.roundToInt())
    DailyMetric.RESTING_HEART_RATE -> resources.getString(R.string.today_bpm_value, value.roundToInt())
    DailyMetric.RESPIRATORY_RATE -> resources.getString(R.string.metric_breaths_value, unitFormatter.decimal(value, 1))
    DailyMetric.SKIN_TEMPERATURE -> unitFormatter.temperatureDelta(value).text.replace("deg ", "°")
    DailyMetric.STRAIN -> formatStrain(value)
    DailyMetric.STEPS -> unitFormatter.count(value.roundToInt())
    DailyMetric.CALORIES -> unitFormatter.energy(value).text
}

/** The ring colour the metric's group is drawn in. */
internal val DailyMetricGroup.color: Color
    get() = when (this) {
        DailyMetricGroup.SLEEP -> BrandColors.Sleep
        DailyMetricGroup.RECOVERY -> BrandColors.Good
        DailyMetricGroup.STRAIN -> BrandColors.Strain
    }

/** The arrow beside a figure: which way it moved. Empty when it did not, or nothing says. */
internal val MetricStanding.arrow: String
    get() = when (direction) {
        1 -> "▲"
        -1 -> "▼"
        else -> ""
    }

/** The arrow's colour is the verdict: a resting heart rate that went up is worse. */
internal val MetricChange.color: Color
    get() = when (this) {
        MetricChange.BETTER -> BrandColors.Good
        MetricChange.WORSE -> BrandColors.Attention
        MetricChange.SAME, MetricChange.CHANGED -> BrandColors.Sleep
    }

@get:StringRes
internal val MetricChange.descriptionRes: Int?
    get() = when (this) {
        MetricChange.BETTER -> R.string.metric_cd_better
        MetricChange.WORSE -> R.string.metric_cd_worse
        MetricChange.CHANGED -> R.string.metric_cd_changed
        MetricChange.SAME -> null
    }

/** A score in its own scale: 0.0 to 3.0 worked out, a whole number to 100 measured. */
internal fun StressScale.format(score: Double, unitFormatter: UnitFormatter): String =
    unitFormatter.decimal(score, if (this == StressScale.MEASURED) 0 else 1)

@get:StringRes
internal val StressLevel.labelRes: Int
    get() = when (this) {
        StressLevel.LOW -> R.string.today_stress_low
        StressLevel.MEDIUM -> R.string.today_stress_medium
        StressLevel.HIGH -> R.string.today_stress_high
    }

internal val StressLevel.color: Color
    get() = when (this) {
        StressLevel.LOW -> BrandColors.Sleep
        StressLevel.MEDIUM -> BrandColors.Medium
        StressLevel.HIGH -> BrandColors.Low
    }

internal fun formatStrain(strain: Double): String = String.format(Locale.getDefault(), "%.1f", strain)

private const val MillisPerMinute = 60_000.0
