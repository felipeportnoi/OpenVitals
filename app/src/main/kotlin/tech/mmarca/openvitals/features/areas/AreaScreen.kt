package tech.mmarca.openvitals.features.areas

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import tech.mmarca.openvitals.R
import tech.mmarca.openvitals.core.presentation.UnitFormatter
import tech.mmarca.openvitals.core.presentation.resolve
import tech.mmarca.openvitals.features.dashboard.DashboardWidgetId
import tech.mmarca.openvitals.healthconnect.HealthConnectFeature
import tech.mmarca.openvitals.ui.components.ErrorMessage
import tech.mmarca.openvitals.ui.components.FullScreenLoading
import tech.mmarca.openvitals.ui.components.PullToRefreshBox
import tech.mmarca.openvitals.ui.components.WithHealthConnectFeatureScreen
import tech.mmarca.openvitals.ui.theme.Spacing

private val ContentMaxWidth = 720.dp

/** Where an area tab's rows lead, beside each metric's own detail screen. */
class AreaNavigation(
    val onOpenMetric: (DashboardWidgetId) -> Unit,
    val onOpenBodyProfile: () -> Unit,
    val onOpenStats: () -> Unit,
    val onOpenTrends: () -> Unit,
    val onOpenJournal: () -> Unit,
)

/** An area tab: the area's main metrics today, each against the user's population. */
@Composable
fun AreaScreen(
    tab: AreaTab,
    viewModel: AreaViewModel,
    unitFormatter: UnitFormatter,
    navigation: AreaNavigation,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.show(tab) }

    WithHealthConnectFeatureScreen(
        feature = tab.healthConnectFeature,
        isLoading = state.isLoading,
        refreshKey = tab,
    ) { _ ->
        PullToRefreshBox(
            isRefreshing = state.isLoading && state.display != null,
            onRefresh = viewModel::refresh,
            modifier = Modifier.fillMaxSize(),
        ) {
            val display = state.display
            when {
                state.isLoading && display == null -> FullScreenLoading()
                state.error != null && display == null ->
                    ErrorMessage(state.error?.resolve() ?: stringResource(R.string.unknown_error))
                display != null -> AreaContent(display, unitFormatter, navigation)
                else -> ErrorMessage(stringResource(R.string.message_no_dashboard_data))
            }
        }
    }
}

@Composable
private fun AreaContent(display: AreaDisplay, unitFormatter: UnitFormatter, navigation: AreaNavigation) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = ContentMaxWidth),
            contentPadding = PaddingValues(horizontal = Spacing.lg, vertical = Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            items(display.cards, key = { it.metric.name }) { card ->
                AreaMetricCard(
                    card = card,
                    unitFormatter = unitFormatter,
                    onOpen = { navigation.onOpenMetric(card.metric.widget) },
                    onOpenBodyProfile = navigation.onOpenBodyProfile,
                )
            }
            if (display.tab == AreaTab.HEART_RECOVERY) {
                item { AreaLinkRow(stringResource(R.string.trends_title), navigation.onOpenTrends) }
                item { AreaLinkRow(stringResource(R.string.journal_title), navigation.onOpenJournal) }
            }
            item { AreaLinkRow(stringResource(R.string.area_all_stats), navigation.onOpenStats) }
        }
    }
}

private val AreaTab.healthConnectFeature: HealthConnectFeature
    get() = when (this) {
        AreaTab.SLEEP -> HealthConnectFeature.SLEEP
        AreaTab.HEART_RECOVERY -> HealthConnectFeature.HEART
        AreaTab.ACTIVITY -> HealthConnectFeature.ACTIVITY
        AreaTab.BODY_NUTRITION -> HealthConnectFeature.BODY
    }
