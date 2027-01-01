package tech.mmarca.openvitals.data.repository.contract

import kotlinx.coroutines.flow.StateFlow
import tech.mmarca.openvitals.domain.daily.DailyMetric

/** Which figures the home screen's panel lists. */
interface TodayPanelPreferences {

    val panelMetricsFlow: StateFlow<Set<DailyMetric>>

    fun setPanelMetrics(metrics: Set<DailyMetric>)
}

/** The panel before the user changes it. */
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
