package tech.mmarca.openvitals.features.areas

import androidx.annotation.StringRes
import tech.mmarca.openvitals.R
import tech.mmarca.openvitals.domain.daily.NormMetric
import tech.mmarca.openvitals.domain.model.DashboardMetric
import tech.mmarca.openvitals.features.dashboard.DashboardWidgetId

/**
 * One of the area tabs beside Today: only the main metrics of the area, each
 * rated against the user's population. Everything else stays in Statistics.
 */
enum class AreaTab(
    @param:StringRes val titleRes: Int,
    val metrics: List<AreaMetric>,
) {
    SLEEP(
        R.string.area_sleep_title,
        listOf(
            AreaMetric.SLEEP_DURATION,
            AreaMetric.SLEEP_SCORE,
            AreaMetric.RESTORATIVE_SLEEP,
            AreaMetric.SLEEP_REGULARITY,
        ),
    ),
    HEART_RECOVERY(
        R.string.area_heart_title,
        listOf(AreaMetric.RESTING_HEART_RATE, AreaMetric.HRV, AreaMetric.VO2_MAX, AreaMetric.SPO2),
    ),
    ACTIVITY(R.string.area_activity_title, listOf(AreaMetric.STEPS, AreaMetric.CARDIO_LOAD, AreaMetric.WORKOUTS)),
    BODY_NUTRITION(
        R.string.area_body_title,
        listOf(AreaMetric.WEIGHT_BMI, AreaMetric.BODY_FAT, AreaMetric.CALORIES_IN, AreaMetric.PROTEIN),
    ),
    ;

    /** What the dashboard loader reads for this tab. */
    val dashboardMetrics: Set<DashboardMetric> get() = metrics.flatMapTo(mutableSetOf()) { it.reads }
}

/** A metric on an area tab: its title, the detail screen it opens, what it reads and its reference. */
enum class AreaMetric(
    @param:StringRes val titleRes: Int,
    val widget: DashboardWidgetId,
    val reads: Set<DashboardMetric>,
    val norm: NormMetric? = null,
) {
    SLEEP_DURATION(R.string.area_metric_sleep_duration, DashboardWidgetId.SLEEP, setOf(DashboardMetric.SLEEP), NormMetric.SLEEP_HOURS),
    SLEEP_SCORE(R.string.area_metric_sleep_score, DashboardWidgetId.SLEEP, setOf(DashboardMetric.SLEEP)),
    RESTORATIVE_SLEEP(
        R.string.area_metric_restorative_sleep,
        DashboardWidgetId.SLEEP,
        setOf(DashboardMetric.SLEEP),
        NormMetric.RESTORATIVE_SLEEP_PERCENT,
    ),
    SLEEP_REGULARITY(
        R.string.area_metric_sleep_regularity,
        DashboardWidgetId.SLEEP,
        setOf(DashboardMetric.SLEEP),
        NormMetric.SLEEP_REGULARITY,
    ),
    RESTING_HEART_RATE(
        R.string.area_metric_resting_hr,
        DashboardWidgetId.RESTING_HEART_RATE,
        setOf(DashboardMetric.RESTING_HEART_RATE),
        NormMetric.RESTING_HEART_RATE,
    ),
    HRV(R.string.area_metric_hrv, DashboardWidgetId.HRV, setOf(DashboardMetric.HRV)),
    VO2_MAX(R.string.area_metric_vo2max, DashboardWidgetId.VO2_MAX, setOf(DashboardMetric.VO2_MAX), NormMetric.VO2_MAX),
    SPO2(R.string.area_metric_spo2, DashboardWidgetId.SPO2, setOf(DashboardMetric.SPO2), NormMetric.SPO2),
    STEPS(R.string.area_metric_steps, DashboardWidgetId.STEPS, setOf(DashboardMetric.STEPS), NormMetric.DAILY_STEPS),
    CARDIO_LOAD(R.string.area_metric_cardio_load, DashboardWidgetId.WEEKLY_CARDIO_LOAD, setOf(DashboardMetric.WEEKLY_CARDIO_LOAD)),
    WORKOUTS(R.string.area_metric_workouts, DashboardWidgetId.WORKOUT, setOf(DashboardMetric.WORKOUT)),
    WEIGHT_BMI(
        R.string.area_metric_weight_bmi,
        DashboardWidgetId.WEIGHT,
        setOf(DashboardMetric.WEIGHT, DashboardMetric.HEIGHT, DashboardMetric.BMI),
        NormMetric.BMI,
    ),
    BODY_FAT(R.string.area_metric_body_fat, DashboardWidgetId.BODY_FAT, setOf(DashboardMetric.BODY_FAT), NormMetric.BODY_FAT_PERCENT),
    CALORIES_IN(R.string.area_metric_calories_in, DashboardWidgetId.CALORIES_IN, setOf(DashboardMetric.CALORIES_IN)),
    PROTEIN(R.string.area_metric_protein, DashboardWidgetId.PROTEIN, setOf(DashboardMetric.PROTEIN)),
}
