package tech.mmarca.openvitals.features.stats

import androidx.annotation.StringRes
import tech.mmarca.openvitals.R
import tech.mmarca.openvitals.features.dashboard.DashboardWidgetId

/** One group of the statistics tab: a title and the metrics under it, each opening its detail screen. */
data class StatsGroup(
    @param:StringRes val titleRes: Int,
    val metrics: List<DashboardWidgetId>,
)

/**
 * Every metric the app shows, grouped. The main tabs keep only recovery, strain and sleep; the
 * rest is here. Each dashboard tile is in exactly one group, but for the watch tile (device
 * state, not a metric) and the daily cardio load, which opens the same screen as the weekly one.
 */
val StatsGroups: List<StatsGroup> = listOf(
    StatsGroup(
        R.string.stats_group_sleep_recovery,
        listOf(
            DashboardWidgetId.SLEEP,
            DashboardWidgetId.HRV,
            DashboardWidgetId.RESTING_HEART_RATE,
            DashboardWidgetId.BODY_ENERGY,
        ),
    ),
    StatsGroup(
        R.string.stats_group_activity,
        listOf(
            DashboardWidgetId.WORKOUT,
            DashboardWidgetId.WEEKLY_CARDIO_LOAD,
            DashboardWidgetId.STEPS,
            DashboardWidgetId.DISTANCE,
            DashboardWidgetId.CALORIES_OUT,
            DashboardWidgetId.ACTIVE_CALORIES,
            DashboardWidgetId.FLOORS,
            DashboardWidgetId.ELEVATION,
            DashboardWidgetId.WHEELCHAIR_PUSHES,
        ),
    ),
    StatsGroup(
        R.string.stats_group_heart_vitals,
        listOf(
            DashboardWidgetId.AVG_HEART_RATE,
            DashboardWidgetId.VO2_MAX,
            DashboardWidgetId.SPO2,
            DashboardWidgetId.RESPIRATORY_RATE,
            DashboardWidgetId.SKIN_TEMPERATURE,
            DashboardWidgetId.BODY_TEMPERATURE,
            DashboardWidgetId.BLOOD_PRESSURE,
            DashboardWidgetId.BLOOD_GLUCOSE,
        ),
    ),
    StatsGroup(
        R.string.stats_group_body,
        listOf(
            DashboardWidgetId.WEIGHT,
            DashboardWidgetId.BODY_FAT,
            DashboardWidgetId.LEAN_MASS,
            DashboardWidgetId.BMI,
            DashboardWidgetId.FFMI,
            DashboardWidgetId.BMR,
            DashboardWidgetId.BONE_MASS,
            DashboardWidgetId.BODY_WATER_MASS,
            DashboardWidgetId.HEIGHT,
        ),
    ),
    StatsGroup(
        R.string.stats_group_nutrition,
        listOf(
            DashboardWidgetId.CALORIES_IN,
            DashboardWidgetId.PROTEIN,
            DashboardWidgetId.CARBS,
            DashboardWidgetId.FAT,
            DashboardWidgetId.HYDRATION,
            DashboardWidgetId.CAFFEINE,
        ),
    ),
    StatsGroup(
        R.string.stats_group_mind_health,
        listOf(
            DashboardWidgetId.MINDFULNESS,
            DashboardWidgetId.CYCLE,
            DashboardWidgetId.MEDICATIONS,
            DashboardWidgetId.MEDICAL_RECORDS,
        ),
    ),
)

/** The tiles left out of [StatsGroups] on purpose. */
val StatsExcludedWidgets: Set<DashboardWidgetId> = setOf(DashboardWidgetId.OPENWATCH, DashboardWidgetId.CARDIO_LOAD)
