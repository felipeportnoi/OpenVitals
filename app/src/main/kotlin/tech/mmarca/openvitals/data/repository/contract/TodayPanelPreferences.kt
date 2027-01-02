package tech.mmarca.openvitals.data.repository.contract

import kotlinx.coroutines.flow.StateFlow
import tech.mmarca.openvitals.domain.daily.DailyMetric

/** Which figures the statistics tab shows first. They were the home screen's panel, and keep its stored choice. */
interface TodayPanelPreferences {

    val panelMetricsFlow: StateFlow<Set<DailyMetric>>

    fun setPanelMetrics(metrics: Set<DailyMetric>)
}

/** The pick before the user changes it. */
val DefaultPanelMetrics: Set<DailyMetric> = setOf(
    DailyMetric.HRV,
    DailyMetric.RESTING_HEART_RATE,
    DailyMetric.RESPIRATORY_RATE,
    DailyMetric.SKIN_TEMPERATURE,
    DailyMetric.SLEEP_TIME,
    DailyMetric.SLEEP_CONSISTENCY,
    DailyMetric.RESTORATIVE_SLEEP,
    DailyMetric.STEPS,
    DailyMetric.CALORIES,
)
