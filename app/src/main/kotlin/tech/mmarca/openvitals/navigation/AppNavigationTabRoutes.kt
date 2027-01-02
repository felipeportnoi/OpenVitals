package tech.mmarca.openvitals.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DonutLarge
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.Restaurant
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import java.time.LocalDate
import tech.mmarca.openvitals.R
import tech.mmarca.openvitals.core.presentation.UnitFormatter
import tech.mmarca.openvitals.features.food.FoodDayScreen
import tech.mmarca.openvitals.features.more.MoreNavigation
import tech.mmarca.openvitals.features.more.MoreScreen
import tech.mmarca.openvitals.features.rings.HealthTabNavigation
import tech.mmarca.openvitals.features.rings.HealthTabScreen
import tech.mmarca.openvitals.features.today.TodayScreen
import tech.mmarca.openvitals.ui.components.OpenVitalsNavigationDestination

/** The bottom bar, in its order. */
internal val TabDestinations = listOf(
    OpenVitalsNavigationDestination(Screen.Today.route, R.string.bottom_nav_today, Icons.Outlined.DonutLarge),
    OpenVitalsNavigationDestination(Screen.Food.route, R.string.food_day_title, Icons.Outlined.Restaurant),
    OpenVitalsNavigationDestination(Screen.Health.route, R.string.health_tab_title, Icons.Outlined.FavoriteBorder),
    OpenVitalsNavigationDestination(Screen.More.route, R.string.more_title, Icons.Outlined.MoreHoriz),
)

/** The four tabs' screens. */
internal fun NavGraphBuilder.tabRoutes(navController: NavController, unitFormatter: UnitFormatter) {
    fun open(screen: Screen) = navController.navigate(screen.route) { launchSingleTop = true }
    fun openDay(screen: Screen, date: LocalDate) = navController.navigate(screen.route.withSelectedDay(date))
    val today = todayNavigation(navController)
    val health = HealthTabNavigation(
        rings = ringsNavigation(navController),
        onOpenSleep = { openDay(Screen.RingSleep, it) },
        onOpenRecovery = { openDay(Screen.RingRecovery, it) },
        onOpenStrain = { openDay(Screen.RingStrain, it) },
        onOpenStress = { openDay(Screen.MonitorStress, it) },
        onOpenAreaSleep = { open(Screen.AreaSleep) },
        onOpenAreaHeart = { open(Screen.AreaHeart) },
        onOpenAreaActivity = { open(Screen.AreaActivity) },
        onOpenAreaBody = { open(Screen.AreaBody) },
    )
    val more = MoreNavigation(
        onAddRecord = { open(Screen.ManualEntry) },
        onOpenJournal = { open(Screen.Journal) },
        onOpenTrends = { open(Screen.Trends) },
        onOpenStats = { open(Screen.Stats) },
        onOpenAchievements = { open(Screen.Achievements) },
        onOpenSensors = { open(Screen.SettingsSensors) },
        onOpenSettings = { open(Screen.Settings) },
    )
    composable(Screen.Today.route) { TodayScreen(hiltViewModel(), unitFormatter, today) }
    composable(Screen.Food.route) { FoodDayScreen(hiltViewModel(), unitFormatter) { open(Screen.FoodEntry) } }
    composable(Screen.Health.route) { HealthTabScreen(hiltViewModel(), unitFormatter, health) }
    composable(Screen.More.route) { MoreScreen(hiltViewModel(), more) }
}
