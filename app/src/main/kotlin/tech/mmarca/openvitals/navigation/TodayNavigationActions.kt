package tech.mmarca.openvitals.navigation

import androidx.navigation.NavController
import java.time.LocalDate
import tech.mmarca.openvitals.domain.daily.DailyMetric
import tech.mmarca.openvitals.features.dashboard.DashboardWidgetId
import tech.mmarca.openvitals.features.manualentry.activity.CardioActivityTypeId
import tech.mmarca.openvitals.features.manualentry.activity.StrengthActivityTypeId
import tech.mmarca.openvitals.features.today.TodayNavigation

/** Where the home screen's parts lead. */
internal fun todayNavigation(navController: NavController): TodayNavigation {
    fun open(screen: Screen, date: LocalDate) = navController.navigate(screen.route.withSelectedDay(date))
    fun record(activityTypeId: String) = navController.navigate(
        Screen.ActivityEntry.createRoute(mode = Screen.ActivityEntryMode.RECORD, activityTypeId = activityTypeId),
    )
    return TodayNavigation(
        onOpenSleep = { open(Screen.RingSleep, it) },
        onOpenRecovery = { open(Screen.RingRecovery, it) },
        onOpenStrain = { open(Screen.RingStrain, it) },
        onOpenHealthMonitor = { open(Screen.MonitorHealth, it) },
        onOpenStress = { open(Screen.MonitorStress, it) },
        onOpenHeartRate = { navController.navigate(Screen.Metric.createRoute(DashboardWidgetId.AVG_HEART_RATE.name).withSelectedDay(it)) },
        onOpenMetric = { metric, date -> navController.navigate(Screen.MetricTrend.createRoute(metric.name).withSelectedDay(date)) },
        onOpenActivity = { navController.navigate(Screen.ActivityDetail.createRoute(it)) },
        onStartStrength = { record(StrengthActivityTypeId) },
        onStartCardio = { record(CardioActivityTypeId) },
        onAddActivity = { navController.navigate(Screen.ActivityEntry.createRoute()) },
        onAddRecord = { navController.navigate(Screen.ManualEntry.route) },
        onOpenJournal = { navController.navigate(Screen.Journal.route) },
        onOpenBodyProfile = { navController.navigate(Screen.SettingsBodyProfile.route) },
    )
}

/** The metric screen that holds this daily figure. */
internal val DailyMetric.widget: DashboardWidgetId
    get() = when (this) {
        DailyMetric.SLEEP_SCORE,
        DailyMetric.SLEEP_TIME,
        DailyMetric.SLEEP_VS_NEED,
        DailyMetric.SLEEP_CONSISTENCY,
        DailyMetric.SLEEP_EFFICIENCY,
        DailyMetric.RESTORATIVE_SLEEP,
        DailyMetric.SLEEP_STRESS -> DashboardWidgetId.SLEEP
        DailyMetric.RECOVERY,
        DailyMetric.HRV -> DashboardWidgetId.HRV
        DailyMetric.RESTING_HEART_RATE -> DashboardWidgetId.RESTING_HEART_RATE
        DailyMetric.RESPIRATORY_RATE -> DashboardWidgetId.RESPIRATORY_RATE
        DailyMetric.OXYGEN_SATURATION -> DashboardWidgetId.SPO2
        DailyMetric.SKIN_TEMPERATURE -> DashboardWidgetId.SKIN_TEMPERATURE
        DailyMetric.STRAIN,
        DailyMetric.MODERATE_ZONES,
        DailyMetric.HIGH_ZONES -> DashboardWidgetId.CARDIO_LOAD
        DailyMetric.STRENGTH_TIME -> DashboardWidgetId.WORKOUT
        DailyMetric.STEPS -> DashboardWidgetId.STEPS
        DailyMetric.CALORIES -> DashboardWidgetId.CALORIES_OUT
    }
