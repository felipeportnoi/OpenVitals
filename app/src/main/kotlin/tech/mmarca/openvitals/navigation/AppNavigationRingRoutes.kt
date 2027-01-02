package tech.mmarca.openvitals.navigation

import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import tech.mmarca.openvitals.core.presentation.UnitFormatter
import tech.mmarca.openvitals.features.rings.HealthMonitorScreen
import tech.mmarca.openvitals.features.rings.MetricTrendScreen
import tech.mmarca.openvitals.features.rings.RecoveryRingScreen
import tech.mmarca.openvitals.features.rings.RingsNavigation
import tech.mmarca.openvitals.features.rings.SleepRingScreen
import tech.mmarca.openvitals.features.rings.StrainRingScreen
import tech.mmarca.openvitals.features.rings.StressMonitorScreen
import tech.mmarca.openvitals.features.stats.StrapDayScreen

internal val DayArgument = navArgument(SELECTED_DAY_ARG) {
    type = NavType.StringType
    nullable = true
    defaultValue = null
}

internal fun ringsNavigation(navController: NavController) = RingsNavigation(
    onOpenTrend = { metric, date -> navController.navigate(Screen.MetricTrend.createRoute(metric.name).withSelectedDay(date)) },
    onOpenAllData = { metric, date -> navController.navigate(dashboardTileDestination(metric.widget, date)) },
    onOpenActivity = { navController.navigate(Screen.ActivityDetail.createRoute(it)) },
    onOpenJournal = { navController.navigate(Screen.Journal.route) },
    onOpenBreathing = { navController.navigate(Screen.MindfulnessEntry.route) },
    onOpenStressDetails = { navController.navigate(Screen.StressDetails.createRoute(it.toString())) },
)

/** The three rings' screens, the two monitors, the strap's day and a metric's trend, each on the day it was opened from. */
internal fun NavGraphBuilder.ringRoutes(navController: NavController, unitFormatter: UnitFormatter) {
    val navigation = ringsNavigation(navController)
    composable(Screen.RingSleep.route + SELECTED_DAY_QUERY_PATTERN, arguments = listOf(DayArgument)) {
        SleepRingScreen(hiltViewModel(), unitFormatter, navigation)
    }
    composable(Screen.RingRecovery.route + SELECTED_DAY_QUERY_PATTERN, arguments = listOf(DayArgument)) {
        RecoveryRingScreen(hiltViewModel(), unitFormatter, navigation)
    }
    composable(Screen.RingStrain.route + SELECTED_DAY_QUERY_PATTERN, arguments = listOf(DayArgument)) {
        StrainRingScreen(hiltViewModel(), unitFormatter, navigation)
    }
    composable(Screen.MonitorHealth.route + SELECTED_DAY_QUERY_PATTERN, arguments = listOf(DayArgument)) {
        HealthMonitorScreen(hiltViewModel(), unitFormatter, navigation)
    }
    composable(Screen.MonitorStress.route + SELECTED_DAY_QUERY_PATTERN, arguments = listOf(DayArgument)) {
        StressMonitorScreen(hiltViewModel(), unitFormatter, navigation)
    }
    composable(Screen.StrapDay.route + SELECTED_DAY_QUERY_PATTERN, arguments = listOf(DayArgument)) {
        StrapDayScreen(hiltViewModel(), hiltViewModel())
    }
    composable(
        Screen.MetricTrend.route + SELECTED_DAY_QUERY_PATTERN,
        arguments = listOf(navArgument(TREND_METRIC_ARG) { type = NavType.StringType }, DayArgument),
    ) {
        MetricTrendScreen(hiltViewModel(), unitFormatter, navigation)
    }
}
