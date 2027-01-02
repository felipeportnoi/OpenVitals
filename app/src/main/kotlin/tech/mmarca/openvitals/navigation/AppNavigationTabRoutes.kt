package tech.mmarca.openvitals.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.DonutLarge
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.Restaurant
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import tech.mmarca.openvitals.R
import tech.mmarca.openvitals.core.presentation.UnitFormatter
import tech.mmarca.openvitals.features.food.FoodDayScreen
import tech.mmarca.openvitals.features.more.MoreNavigation
import tech.mmarca.openvitals.features.more.MoreScreen
import tech.mmarca.openvitals.features.stats.StatsCustomizeScreen
import tech.mmarca.openvitals.features.stats.StatsNavigation
import tech.mmarca.openvitals.features.stats.StatsScreen
import tech.mmarca.openvitals.features.stats.StatsSection
import tech.mmarca.openvitals.features.today.TodayScreen
import tech.mmarca.openvitals.ui.components.OpenVitalsNavigationDestination

/** The bottom bar, in its order. */
internal val TabDestinations = listOf(
    OpenVitalsNavigationDestination(Screen.Today.route, R.string.bottom_nav_today, Icons.Outlined.DonutLarge),
    OpenVitalsNavigationDestination(Screen.Food.route, R.string.food_day_title, Icons.Outlined.Restaurant),
    OpenVitalsNavigationDestination(Screen.Stats.route, R.string.stats_title, Icons.Outlined.BarChart),
    OpenVitalsNavigationDestination(Screen.More.route, R.string.more_title, Icons.Outlined.MoreHoriz),
)

/** The four tabs' screens. */
internal fun NavGraphBuilder.tabRoutes(navController: NavController, unitFormatter: UnitFormatter) {
    fun open(screen: Screen) = navController.navigate(screen.route) { launchSingleTop = true }
    val today = todayNavigation(navController)
    val stats = StatsNavigation(
        onOpenTile = { widget, date -> navController.navigate(dashboardTileDestination(widget, date)) },
        onOpenTrend = today.onOpenMetric,
        onOpenHealthMonitor = today.onOpenHealthMonitor,
        onOpenSleep = today.onOpenSleep,
        onOpenRecovery = today.onOpenRecovery,
        onOpenStrain = today.onOpenStrain,
        onOpenStress = today.onOpenStress,
        onOpenStrap = { navController.navigate(Screen.StrapDay.route.withSelectedDay(it)) },
        onOpenArea = { section ->
            open(
                when (section) {
                    StatsSection.SLEEP -> Screen.AreaSleep
                    StatsSection.HEART -> Screen.AreaHeart
                    StatsSection.ACTIVITY -> Screen.AreaActivity
                    StatsSection.BODY -> Screen.AreaBody
                },
            )
        },
        onOpenSummary = { open(Screen.Dashboard) },
        onCustomize = { open(Screen.StatsCustomize) },
    )
    val more = MoreNavigation(
        onAddRecord = { open(Screen.ManualEntry) },
        onOpenJournal = { open(Screen.Journal) },
        onOpenTrends = { open(Screen.Trends) },
        onOpenAchievements = { open(Screen.Achievements) },
        onOpenSensors = { open(Screen.SettingsSensors) },
        onOpenSettings = { open(Screen.Settings) },
    )
    composable(Screen.Today.route) { TodayScreen(hiltViewModel(), unitFormatter, today) }
    composable(Screen.Food.route) { FoodDayScreen(hiltViewModel(), unitFormatter) { open(Screen.FoodEntry) } }
    composable(Screen.Stats.route) { StatsScreen(hiltViewModel(), hiltViewModel(), unitFormatter, stats) }
    composable(Screen.StatsCustomize.route) { StatsCustomizeScreen(hiltViewModel()) }
    composable(Screen.More.route) { MoreScreen(hiltViewModel(), more) }
}
