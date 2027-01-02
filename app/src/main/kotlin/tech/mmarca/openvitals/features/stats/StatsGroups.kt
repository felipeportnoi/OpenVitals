package tech.mmarca.openvitals.features.stats

import androidx.annotation.StringRes
import tech.mmarca.openvitals.R
import tech.mmarca.openvitals.domain.daily.DailyMetric
import tech.mmarca.openvitals.features.dashboard.DashboardWidgetId

/** One statistic of the tab. */
sealed interface StatEntry {

    /** A figure of the day that is held against the user's own days. */
    data class Daily(val metric: DailyMetric) : StatEntry

    /** A figure only the day summary has; rated where a published reference fits. */
    data class Tile(val widget: DashboardWidgetId) : StatEntry

    data object Stress : StatEntry
}

/** One group of the statistics tab. [links] are the screens with no single figure of the day to show. */
data class StatsGroup(
    @param:StringRes val titleRes: Int,
    val entries: List<StatEntry>,
    val links: List<DashboardWidgetId> = emptyList(),
)

private fun daily(vararg metrics: DailyMetric) = metrics.map(StatEntry::Daily)
private fun tiles(vararg widgets: DashboardWidgetId) = widgets.map(StatEntry::Tile)

/**
 * Every metric the app shows, grouped. Each [DailyMetric] is in one group, and each dashboard tile too,
 * as an entry, a link or the [detailWidget] of a daily figure, but for [StatsExcludedWidgets].
 */
val StatsGroups: List<StatsGroup> = listOf(
    StatsGroup(
        R.string.stats_group_sleep_recovery,
        daily(
            DailyMetric.SLEEP_SCORE,
            DailyMetric.SLEEP_TIME,
            DailyMetric.SLEEP_VS_NEED,
            DailyMetric.SLEEP_CONSISTENCY,
            DailyMetric.SLEEP_EFFICIENCY,
            DailyMetric.RESTORATIVE_SLEEP,
            DailyMetric.SLEEP_STRESS,
            DailyMetric.RECOVERY,
            DailyMetric.HRV,
            DailyMetric.RESTING_HEART_RATE,
        ) + StatEntry.Stress,
        links = listOf(DashboardWidgetId.BODY_ENERGY),
    ),
    StatsGroup(
        R.string.stats_group_activity,
        daily(
            DailyMetric.STRAIN,
            DailyMetric.STEPS,
            DailyMetric.CALORIES,
            DailyMetric.MODERATE_ZONES,
            DailyMetric.HIGH_ZONES,
            DailyMetric.STRENGTH_TIME,
        ) + tiles(
            DashboardWidgetId.WORKOUT,
            DashboardWidgetId.WEEKLY_CARDIO_LOAD,
            DashboardWidgetId.DISTANCE,
            DashboardWidgetId.ACTIVE_CALORIES,
            DashboardWidgetId.FLOORS,
            DashboardWidgetId.ELEVATION,
            DashboardWidgetId.WHEELCHAIR_PUSHES,
        ),
    ),
    StatsGroup(
        R.string.stats_group_heart_vitals,
        daily(
            DailyMetric.RESPIRATORY_RATE,
            DailyMetric.OXYGEN_SATURATION,
            DailyMetric.SKIN_TEMPERATURE,
        ) + tiles(
            DashboardWidgetId.AVG_HEART_RATE,
            DashboardWidgetId.VO2_MAX,
            DashboardWidgetId.BODY_TEMPERATURE,
            DashboardWidgetId.BLOOD_PRESSURE,
            DashboardWidgetId.BLOOD_GLUCOSE,
        ),
    ),
    StatsGroup(
        R.string.stats_group_body,
        tiles(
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
        tiles(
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
        tiles(DashboardWidgetId.MINDFULNESS),
        links = listOf(DashboardWidgetId.CYCLE, DashboardWidgetId.MEDICATIONS, DashboardWidgetId.MEDICAL_RECORDS),
    ),
)

/** The tiles left out of [StatsGroups] on purpose: device state, and a second way into the cardio load. */
val StatsExcludedWidgets: Set<DashboardWidgetId> = setOf(DashboardWidgetId.OPENWATCH, DashboardWidgetId.CARDIO_LOAD)

/** The tile whose full screen, with every record, a daily figure opens. Null opens the figure's trend. */
internal val DailyMetric.detailWidget: DashboardWidgetId?
    get() = when (this) {
        DailyMetric.SLEEP_TIME -> DashboardWidgetId.SLEEP
        DailyMetric.HRV -> DashboardWidgetId.HRV
        DailyMetric.RESTING_HEART_RATE -> DashboardWidgetId.RESTING_HEART_RATE
        DailyMetric.RESPIRATORY_RATE -> DashboardWidgetId.RESPIRATORY_RATE
        DailyMetric.OXYGEN_SATURATION -> DashboardWidgetId.SPO2
        DailyMetric.SKIN_TEMPERATURE -> DashboardWidgetId.SKIN_TEMPERATURE
        DailyMetric.STEPS -> DashboardWidgetId.STEPS
        DailyMetric.CALORIES -> DashboardWidgetId.CALORIES_OUT
        else -> null
    }

/** The user's own pick, then every group without what the pick already shows. */
internal fun statsSections(highlights: Set<DailyMetric>): Pair<List<StatEntry>, List<StatsGroup>> {
    val picked = DailyMetric.entries.filter { it in highlights }.map(StatEntry::Daily)
    return picked to StatsGroups.map { it.copy(entries = it.entries - picked.toSet()) }
}
