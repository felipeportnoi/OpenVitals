package tech.mmarca.openvitals.features.more

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ShowChart
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Sensors
import androidx.compose.material.icons.outlined.WorkspacePremium
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import tech.mmarca.openvitals.R
import tech.mmarca.openvitals.domain.preferences.AppVisualTheme
import tech.mmarca.openvitals.features.appearance.AppearanceViewModel
import tech.mmarca.openvitals.features.appearance.VisualThemePicker
import tech.mmarca.openvitals.ui.components.OpenVitalsListRow
import tech.mmarca.openvitals.ui.theme.Spacing

/** Where the last tab leads. */
data class MoreNavigation(
    val onAddRecord: () -> Unit,
    val onOpenJournal: () -> Unit,
    val onOpenTrends: () -> Unit,
    val onOpenStats: () -> Unit,
    val onOpenAchievements: () -> Unit,
    val onOpenSensors: () -> Unit,
    val onOpenSettings: () -> Unit,
)

private val MoreContentMaxWidth = 720.dp

/** The last tab: what the others do not hold. */
@Composable
fun MoreScreen(appearance: AppearanceViewModel, navigation: MoreNavigation) {
    val visualTheme by appearance.visualTheme.collectAsStateWithLifecycle()
    MoreContent(visualTheme, appearance::select, navigation)
}

@Composable
internal fun MoreContent(
    visualTheme: AppVisualTheme,
    onVisualThemeSelect: (AppVisualTheme) -> Unit,
    navigation: MoreNavigation,
) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = MoreContentMaxWidth),
            contentPadding = PaddingValues(Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            link(R.string.screen_manual_entry, Icons.Outlined.Add, navigation.onAddRecord)
            link(R.string.journal_title, Icons.Outlined.CheckCircle, navigation.onOpenJournal)
            link(R.string.trends_title, Icons.AutoMirrored.Outlined.ShowChart, navigation.onOpenTrends)
            link(R.string.area_all_stats, Icons.Outlined.BarChart, navigation.onOpenStats)
            link(R.string.screen_achievements, Icons.Outlined.WorkspacePremium, navigation.onOpenAchievements)
            link(R.string.settings_sensors_group_title, Icons.Outlined.Sensors, navigation.onOpenSensors)
            link(R.string.screen_settings, Icons.Outlined.Settings, navigation.onOpenSettings)
            item(key = "appearance") {
                VisualThemePicker(
                    selected = visualTheme,
                    onSelect = onVisualThemeSelect,
                    modifier = Modifier.padding(top = Spacing.md),
                )
            }
        }
    }
}

private fun LazyListScope.link(@StringRes title: Int, icon: ImageVector, onClick: () -> Unit) {
    item(key = title) { OpenVitalsListRow(title = stringResource(title), icon = icon, onClick = onClick) }
}
