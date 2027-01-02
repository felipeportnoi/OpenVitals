package tech.mmarca.openvitals.features.stats

import androidx.annotation.StringRes
import tech.mmarca.openvitals.R
import tech.mmarca.openvitals.domain.daily.DailyMetric
import tech.mmarca.openvitals.features.dashboard.DashboardWidgetId

/** One statistic of the tab. [id] is what the user's layout is stored by, so it must not change. */
sealed interface StatEntry {
    val id: String

    /** A figure of the day that is held against the user's own days. */
    data class Daily(val metric: DailyMetric) : StatEntry {
        override val id get() = metric.name
    }

    /** A figure only the day summary has; rated where a published reference fits. */
    data class Tile(val widget: DashboardWidgetId) : StatEntry {
        override val id get() = "tile:${widget.name}"
    }

    /** A screen with no single figure of the day to show. */
    data class Link(val widget: DashboardWidgetId) : StatEntry {
        override val id get() = "tile:${widget.name}"
    }

    /** A figure only the strap gives, which Health Connect does not keep. */
    data class Strap(val figure: StrapFigure) : StatEntry {
        override val id get() = "strap:${figure.name}"
    }

    data object Stress : StatEntry {
        override val id get() = "STRESS"
    }
}

/** The strap's own figures, each on the screen of them all. */
enum class StrapFigure(@param:StringRes val labelRes: Int) {
    SLEEP_OXYGEN(R.string.strap_figure_oxygen),
    PAI(R.string.strap_figure_pai),
    TRAINING_EFFECT(R.string.strap_figure_effect),
    TRAINING_LOAD(R.string.strap_figure_load),
    RECOVERY(R.string.strap_figure_recovery),
}

/** The sections of the tab, named as the area screens their headings open. */
enum class StatsSection(@param:StringRes val titleRes: Int) {
    SLEEP(R.string.area_sleep_title),
    HEART(R.string.area_heart_title),
    ACTIVITY(R.string.area_activity_title),
    BODY(R.string.area_body_title),
}

private fun daily(vararg metrics: DailyMetric) = metrics.map(StatEntry::Daily)
private fun tiles(vararg widgets: DashboardWidgetId) = widgets.map(StatEntry::Tile)
private fun links(vararg widgets: DashboardWidgetId) = widgets.map(StatEntry::Link)

/**
 * Every metric the app shows, by section and in the order it starts with. Each [DailyMetric] is in one
 * section, and each dashboard tile too, as an entry or the [detailWidget] of a daily figure, but for
 * [StatsExcludedWidgets].
 */
val StatsCatalog: Map<StatsSection, List<StatEntry>> = mapOf(
    StatsSection.SLEEP to daily(
        DailyMetric.SLEEP_SCORE,
        DailyMetric.SLEEP_TIME,
        DailyMetric.RESTORATIVE_SLEEP,
        DailyMetric.SLEEP_CONSISTENCY,
        DailyMetric.SLEEP_VS_NEED,
        DailyMetric.SLEEP_EFFICIENCY,
        DailyMetric.SLEEP_STRESS,
    ) + StatEntry.Strap(StrapFigure.SLEEP_OXYGEN),
    StatsSection.HEART to daily(
        DailyMetric.RECOVERY,
        DailyMetric.HRV,
        DailyMetric.RESTING_HEART_RATE,
    ) + StatEntry.Stress + daily(
        DailyMetric.OXYGEN_SATURATION,
        DailyMetric.RESPIRATORY_RATE,
        DailyMetric.SKIN_TEMPERATURE,
    ) + tiles(
        DashboardWidgetId.VO2_MAX,
        DashboardWidgetId.AVG_HEART_RATE,
        DashboardWidgetId.BODY_TEMPERATURE,
        DashboardWidgetId.BLOOD_PRESSURE,
        DashboardWidgetId.BLOOD_GLUCOSE,
        DashboardWidgetId.MINDFULNESS,
    ) + links(DashboardWidgetId.BODY_ENERGY),
    StatsSection.ACTIVITY to daily(
        DailyMetric.STRAIN,
        DailyMetric.STEPS,
        DailyMetric.CALORIES,
    ) + tiles(
        DashboardWidgetId.WORKOUT,
        DashboardWidgetId.WEEKLY_CARDIO_LOAD,
        DashboardWidgetId.DISTANCE,
        DashboardWidgetId.ACTIVE_CALORIES,
    ) + listOf(
        StrapFigure.TRAINING_EFFECT,
        StrapFigure.TRAINING_LOAD,
        StrapFigure.RECOVERY,
        StrapFigure.PAI,
    ).map(StatEntry::Strap) + daily(
        DailyMetric.MODERATE_ZONES,
        DailyMetric.HIGH_ZONES,
        DailyMetric.STRENGTH_TIME,
    ) + tiles(
        DashboardWidgetId.FLOORS,
        DashboardWidgetId.ELEVATION,
        DashboardWidgetId.WHEELCHAIR_PUSHES,
    ),
    StatsSection.BODY to tiles(
        DashboardWidgetId.WEIGHT,
        DashboardWidgetId.BODY_FAT,
        DashboardWidgetId.CALORIES_IN,
        DashboardWidgetId.PROTEIN,
        DashboardWidgetId.HYDRATION,
        DashboardWidgetId.CARBS,
        DashboardWidgetId.FAT,
        DashboardWidgetId.CAFFEINE,
        DashboardWidgetId.BMI,
        DashboardWidgetId.LEAN_MASS,
        DashboardWidgetId.FFMI,
        DashboardWidgetId.BMR,
        DashboardWidgetId.BONE_MASS,
        DashboardWidgetId.BODY_WATER_MASS,
        DashboardWidgetId.HEIGHT,
    ) + links(DashboardWidgetId.CYCLE, DashboardWidgetId.MEDICATIONS, DashboardWidgetId.MEDICAL_RECORDS),
)

/** The tiles left out of [StatsCatalog] on purpose: device state, and a second way into the cardio load. */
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
