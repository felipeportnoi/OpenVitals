package tech.mmarca.openvitals.features.stats

import tech.mmarca.openvitals.core.presentation.DisplayValue
import tech.mmarca.openvitals.core.presentation.UnitFormatter
import tech.mmarca.openvitals.domain.daily.NormMetric
import tech.mmarca.openvitals.domain.daily.NormProfile
import tech.mmarca.openvitals.domain.daily.RatingLevel
import tech.mmarca.openvitals.domain.daily.rateAgainstPopulation
import tech.mmarca.openvitals.domain.model.DashboardData
import tech.mmarca.openvitals.domain.model.DashboardMetric
import tech.mmarca.openvitals.features.dashboard.DashboardWidgetDisplayModel
import tech.mmarca.openvitals.features.dashboard.DashboardWidgetId
import tech.mmarca.openvitals.features.dashboard.toDashboardMetricOrNull

/** What the day summary has to read for the tab's tiles. */
internal val StatsTileMetrics: Set<DashboardMetric> = StatsGroups
    .flatMap { it.entries }
    .filterIsInstance<StatEntry.Tile>()
    .mapNotNullTo(mutableSetOf()) { it.widget.toDashboardMetricOrNull() }

/** The day's figure of [widget] as text, or null when nothing was recorded: a tile's own zero is not a reading. */
internal fun tileValue(
    widget: DashboardWidgetId,
    data: DashboardData,
    model: DashboardWidgetDisplayModel?,
    unitFormatter: UnitFormatter,
): String? {
    val recorded = when (widget) {
        DashboardWidgetId.DISTANCE -> data.distanceMeters > 0.0
        DashboardWidgetId.HYDRATION -> data.hydrationLiters > 0.0
        DashboardWidgetId.BODY_FAT -> data.bodyFatPercent > 0.0
        DashboardWidgetId.AVG_HEART_RATE -> data.avgHeartRateBpm > 0
        DashboardWidgetId.MINDFULNESS -> (data.mindfulnessMinutes ?: 0) > 0
        DashboardWidgetId.WORKOUT -> data.workouts.isNotEmpty()
        DashboardWidgetId.WEEKLY_CARDIO_LOAD -> data.weeklyCardioLoad != null
        else -> model?.hasValue == true
    }
    if (!recorded) return null
    return when (widget) {
        DashboardWidgetId.WORKOUT -> unitFormatter.duration(data.workouts.sumOf { it.durationMs })
        DashboardWidgetId.WEEKLY_CARDIO_LOAD -> data.weeklyCardioLoad?.let { "${it.currentScore} / ${it.targetScore}" }
        else -> model?.value?.let(DisplayValue::text)
    }
}

/** Where a tile's figure stands on a published reference; null where none fits it or the user's profile. */
internal fun tileRating(widget: DashboardWidgetId, data: DashboardData, profile: NormProfile): RatingLevel? {
    val (norm, value) = when (widget) {
        DashboardWidgetId.VO2_MAX -> NormMetric.VO2_MAX to data.latestVo2Max
        DashboardWidgetId.BMI -> NormMetric.BMI to data.bmi
        DashboardWidgetId.BODY_FAT -> NormMetric.BODY_FAT_PERCENT to data.bodyFatPercent.takeIf { it > 0.0 }
        else -> return null
    }
    return value?.let { rateAgainstPopulation(norm, it, profile)?.level }
}
