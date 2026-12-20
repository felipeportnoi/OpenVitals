package tech.mmarca.openvitals.features.today

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import tech.mmarca.openvitals.R
import tech.mmarca.openvitals.ui.theme.Spacing
import tech.mmarca.openvitals.core.presentation.UnitFormatter
import tech.mmarca.openvitals.core.presentation.resolve
import tech.mmarca.openvitals.healthconnect.HealthConnectFeature
import tech.mmarca.openvitals.ui.components.DayNavigator
import tech.mmarca.openvitals.ui.components.ErrorMessage
import tech.mmarca.openvitals.ui.components.FullScreenLoading
import tech.mmarca.openvitals.ui.components.HealthDatePickerDialog
import tech.mmarca.openvitals.ui.components.PullToRefreshBox
import tech.mmarca.openvitals.ui.components.WithHealthConnectFeatureScreen

/** List positions of the cards a ring scrolls to. */
private val ContentMaxWidth = 720.dp

private const val RecoveryCardIndex = 3
private const val StrainCardIndex = 4
private const val SleepCardIndex = 5

/**
 * The home screen: recovery, strain and sleep as three rings, the day's
 * coach recommendation, and one card for each ring under them. Everything else lives behind the other tabs.
 */
@Composable
fun TodayScreen(
    viewModel: TodayViewModel,
    unitFormatter: UnitFormatter,
    onOpenSleep: (LocalDate) -> Unit,
    onOpenRecovery: (LocalDate) -> Unit,
    onOpenStrain: (LocalDate) -> Unit,
    onOpenBodyProfile: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var showDatePicker by remember { mutableStateOf(false) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.resume() }

    WithHealthConnectFeatureScreen(
        feature = HealthConnectFeature.TODAY,
        isLoading = state.isLoading,
        refreshKey = state.selectedDate,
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
                display != null -> TodayContent(
                    date = state.selectedDate,
                    display = display,
                    unitFormatter = unitFormatter,
                    onPreviousDay = viewModel::previousDay,
                    onNextDay = viewModel::nextDay,
                    onOpenCalendar = { showDatePicker = true },
                    onOpenSleep = { onOpenSleep(state.selectedDate) },
                    onOpenRecovery = { onOpenRecovery(state.selectedDate) },
                    onOpenStrain = { onOpenStrain(state.selectedDate) },
                    onOpenBodyProfile = onOpenBodyProfile,
                )
                else -> ErrorMessage(stringResource(R.string.message_no_dashboard_data))
            }
        }
        if (showDatePicker) {
            HealthDatePickerDialog(
                selectedDate = state.selectedDate,
                onDismiss = { showDatePicker = false },
                onConfirm = { date ->
                    showDatePicker = false
                    viewModel.selectDate(date)
                },
            )
        }
    }
}

@Composable
private fun TodayContent(
    date: LocalDate,
    display: TodayDisplay,
    unitFormatter: UnitFormatter,
    onPreviousDay: () -> Unit,
    onNextDay: () -> Unit,
    onOpenCalendar: () -> Unit,
    onOpenSleep: () -> Unit,
    onOpenRecovery: () -> Unit,
    onOpenStrain: () -> Unit,
    onOpenBodyProfile: () -> Unit,
) {
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val cardModifier = Modifier.padding(horizontal = Spacing.lg)
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = ContentMaxWidth),
            contentPadding = PaddingValues(vertical = Spacing.sm),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            item {
                DayNavigator(
                    date = date,
                    canGoForward = date.isBefore(LocalDate.now()),
                    onPreviousDay = onPreviousDay,
                    onNextDay = onNextDay,
                    onOpenCalendar = onOpenCalendar,
                    modifier = Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.sm),
                )
            }
            item {
                TodayRingsRow(
                    display = display,
                    onRecoveryClick = { scope.scrollTo(listState, RecoveryCardIndex) },
                    onStrainClick = { scope.scrollTo(listState, StrainCardIndex) },
                    onSleepClick = { scope.scrollTo(listState, SleepCardIndex) },
                    modifier = Modifier.padding(horizontal = Spacing.xl, vertical = Spacing.sm),
                )
            }
            item { display.coaching?.let { CoachCard(it, modifier = cardModifier) } }
            item { RecoveryCard(display, onClick = onOpenRecovery, modifier = cardModifier) }
            item {
                StrainCard(
                    display = display,
                    onClick = onOpenStrain,
                    onOpenBodyProfile = onOpenBodyProfile,
                    modifier = cardModifier,
                )
            }
            item { SleepCard(display.sleep, unitFormatter, onClick = onOpenSleep, modifier = cardModifier) }
            item {
                Text(
                    text = stringResource(R.string.today_disclaimer),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = Spacing.xxl, vertical = Spacing.sm),
                )
            }
        }
    }
}

private fun CoroutineScope.scrollTo(state: LazyListState, index: Int) {
    launch { state.animateScrollToItem(index) }
}
