package tech.mmarca.openvitals.features.rings

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.DirectionsRun
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.MonitorHeart
import androidx.compose.material.icons.outlined.MonitorWeight
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import java.time.LocalDate
import tech.mmarca.openvitals.R
import tech.mmarca.openvitals.core.presentation.UnitFormatter
import tech.mmarca.openvitals.features.today.SectionHeading
import tech.mmarca.openvitals.ui.components.OpenVitalsListRow

/** Where the health tab leads past the vital signs. */
data class HealthTabNavigation(
    val rings: RingsNavigation,
    val onOpenSleep: (LocalDate) -> Unit,
    val onOpenRecovery: (LocalDate) -> Unit,
    val onOpenStrain: (LocalDate) -> Unit,
    val onOpenStress: (LocalDate) -> Unit,
    val onOpenAreaSleep: () -> Unit,
    val onOpenAreaHeart: () -> Unit,
    val onOpenAreaActivity: () -> Unit,
    val onOpenAreaBody: () -> Unit,
)

/** The health tab: the night's vital signs on the user's own range, then every screen about the body. */
@Composable
fun HealthTabScreen(viewModel: DayDetailViewModel, unitFormatter: UnitFormatter, navigation: HealthTabNavigation) {
    DayDetailScaffold(viewModel) { display ->
        healthMonitorItems(display, unitFormatter, navigation.rings)
        healthTabLinks(display.day.date, navigation)
    }
}

internal fun LazyListScope.healthTabLinks(date: LocalDate, navigation: HealthTabNavigation) {
    item(key = "dayHeading") { SectionHeading(stringResource(R.string.health_tab_day), Gutter) }
    link("sleep", R.string.metric_sleep, Icons.Outlined.Bedtime) { navigation.onOpenSleep(date) }
    link("recovery", R.string.metric_recovery, Icons.Outlined.Bolt) { navigation.onOpenRecovery(date) }
    link("strain", R.string.metric_strain, Icons.Outlined.Speed) { navigation.onOpenStrain(date) }
    link("stress", R.string.monitor_stress_title, Icons.Outlined.MonitorHeart) { navigation.onOpenStress(date) }
    item(key = "areaHeading") { SectionHeading(stringResource(R.string.health_tab_areas), Gutter) }
    link("areaSleep", R.string.area_sleep_title, Icons.Outlined.Bedtime, navigation.onOpenAreaSleep)
    link("areaHeart", R.string.area_heart_title, Icons.Outlined.FavoriteBorder, navigation.onOpenAreaHeart)
    link("areaActivity", R.string.area_activity_title, Icons.AutoMirrored.Outlined.DirectionsRun, navigation.onOpenAreaActivity)
    link("areaBody", R.string.area_body_title, Icons.Outlined.MonitorWeight, navigation.onOpenAreaBody)
}

private fun LazyListScope.link(key: String, title: Int, icon: ImageVector, onClick: () -> Unit) {
    item(key = "link-$key") {
        OpenVitalsListRow(title = stringResource(title), icon = icon, onClick = onClick, modifier = Gutter)
    }
}
