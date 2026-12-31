package tech.mmarca.openvitals.features.today

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.AlarmClock
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import tech.mmarca.openvitals.R
import tech.mmarca.openvitals.core.presentation.DateTimeFormatterProvider
import tech.mmarca.openvitals.core.presentation.UnitFormatter
import tech.mmarca.openvitals.core.presentation.resolve
import tech.mmarca.openvitals.domain.daily.DailyMetric
import tech.mmarca.openvitals.domain.daily.PlanGoalKind
import tech.mmarca.openvitals.healthconnect.HealthConnectFeature
import tech.mmarca.openvitals.ui.components.DayNavigator
import tech.mmarca.openvitals.ui.components.ErrorMessage
import tech.mmarca.openvitals.ui.components.FullScreenLoading
import tech.mmarca.openvitals.ui.components.HealthDatePickerDialog
import tech.mmarca.openvitals.ui.components.OpenVitalsCard
import tech.mmarca.openvitals.ui.components.OpenVitalsTextButton
import tech.mmarca.openvitals.ui.components.PullToRefreshBox
import tech.mmarca.openvitals.ui.components.WithHealthConnectFeatureScreen
import tech.mmarca.openvitals.ui.theme.Spacing

/** Where the home screen's parts lead. */
data class TodayNavigation(
    val onOpenSleep: (LocalDate) -> Unit,
    val onOpenRecovery: (LocalDate) -> Unit,
    val onOpenStrain: (LocalDate) -> Unit,
    val onOpenHealthMonitor: (LocalDate) -> Unit,
    val onOpenStress: (LocalDate) -> Unit,
    val onOpenMetric: (DailyMetric, LocalDate) -> Unit,
    val onOpenActivity: (String) -> Unit,
    val onStartStrength: () -> Unit,
    val onStartCardio: () -> Unit,
    val onAddActivity: () -> Unit,
    val onAddRecord: () -> Unit,
    val onOpenJournal: () -> Unit,
    val onOpenBodyProfile: () -> Unit,
)

private val ContentMaxWidth = 720.dp

/** The rings' place in the list; past it the small ones take over. */
private const val RingsIndex = 1

/**
 * The home screen: sleep, recovery and strain as three rings, the two
 * monitors, the day itself (what the coach says, activities, tonight, the
 * journal), the plan and the user's own panel. The rings come first; what
 * compares with the days before follows once those are read.
 */
@Composable
fun TodayScreen(viewModel: TodayViewModel, unitFormatter: UnitFormatter, navigation: TodayNavigation) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val panelMetrics by viewModel.panelMetrics.collectAsStateWithLifecycle()
    var showDatePicker by remember { mutableStateOf(false) }
    var showPanelSheet by rememberSaveable { mutableStateOf(false) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.resume() }

    WithHealthConnectFeatureScreen(
        feature = HealthConnectFeature.TODAY,
        isLoading = state.isLoading,
        refreshKey = state.selectedDate,
    ) { _ ->
        PullToRefreshBox(
            isRefreshing = (state.isLoading || state.isPulling) && state.display != null,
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
                    panelMetrics = panelMetrics,
                    unitFormatter = unitFormatter,
                    navigation = navigation,
                    dayNavigator = { modifier ->
                        Column(modifier) {
                            DayNavigator(
                                date = state.selectedDate,
                                canGoForward = state.selectedDate.isBefore(LocalDate.now()),
                                onPreviousDay = viewModel::previousDay,
                                onNextDay = viewModel::nextDay,
                                onOpenCalendar = { showDatePicker = true },
                            )
                            DataTimeLine(state.latestRecord, state.isPulling, state.strapFailed, onRefresh = viewModel::refresh)
                        }
                    },
                    onCustomizePanel = { showPanelSheet = true },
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
        if (showPanelSheet) {
            PanelMetricsSheet(
                selected = panelMetrics,
                onChange = viewModel::setPanelMetrics,
                onDismiss = { showPanelSheet = false },
            )
        }
    }
}

@Composable
internal fun TodayContent(
    date: LocalDate,
    display: TodayDisplay,
    panelMetrics: Set<DailyMetric>,
    unitFormatter: UnitFormatter,
    navigation: TodayNavigation,
    dayNavigator: @Composable (Modifier) -> Unit,
    onCustomizePanel: () -> Unit,
) {
    val listState = rememberLazyListState()
    val timeFormatter = remember { DateTimeFormatterProvider().shortTime() }
    val ringsGone by remember { derivedStateOf { listState.firstVisibleItemIndex > RingsIndex } }
    val gutter = Modifier.padding(horizontal = Spacing.lg)
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = ContentMaxWidth),
            contentPadding = PaddingValues(top = Spacing.sm, bottom = Spacing.xl),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            item(key = "day") { dayNavigator(gutter.padding(vertical = Spacing.sm)) }
            item(key = "rings") {
                TodayRingsRow(display, navigation, gutter.padding(vertical = Spacing.sm))
            }
            if (display.strainGap == StrainGap.NO_ZONES) {
                item(key = "zones") { MissingZonesCard(navigation.onOpenBodyProfile, gutter) }
            }
            item(key = "monitors") { MonitorsRow(display, navigation, unitFormatter, timeFormatter, gutter) }
            dayItems(date, display, unitFormatter, timeFormatter, navigation, gutter)
            comparisonItems(display, panelMetrics, unitFormatter, navigation, onCustomizePanel, gutter)
            item(key = "disclaimer") {
                Text(
                    text = stringResource(R.string.today_disclaimer),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = Spacing.xl, vertical = Spacing.sm),
                )
            }
        }
        AnimatedVisibility(visible = ringsGone, enter = fadeIn(), exit = fadeOut()) {
            MiniRingsBar(display, Modifier.widthIn(max = ContentMaxWidth))
        }
    }
}

private fun LazyListScope.dayItems(
    date: LocalDate,
    display: TodayDisplay,
    unitFormatter: UnitFormatter,
    timeFormatter: DateTimeFormatter,
    navigation: TodayNavigation,
    gutter: Modifier,
) {
    item(key = "myDay") {
        SectionHeading(stringResource(R.string.today_my_day), gutter) {
            FilledTonalIconButton(onClick = navigation.onAddRecord) {
                Icon(Icons.Outlined.Add, contentDescription = stringResource(R.string.today_cd_add))
            }
        }
    }
    display.coaching?.let { coaching -> item(key = "coach") { CoachCard(coaching, modifier = gutter) } }
    item(key = "activities") {
        ActivitiesCard(
            activities = display.activities,
            date = date,
            canStart = date == LocalDate.now(),
            navigation = navigation,
            unitFormatter = unitFormatter,
            timeFormatter = timeFormatter,
            modifier = gutter,
        )
    }
    display.tonight?.let { tonight ->
        item(key = "tonight") {
            val context = LocalContext.current
            TonightCard(tonight, unitFormatter, timeFormatter, onEditAlarm = context::openAlarms, modifier = gutter)
        }
    }
    item(key = "journal") {
        JournalCard(display.journalWeek, today = LocalDate.now(), onOpen = navigation.onOpenJournal, modifier = gutter)
    }
}

private fun LazyListScope.comparisonItems(
    display: TodayDisplay,
    panelMetrics: Set<DailyMetric>,
    unitFormatter: UnitFormatter,
    navigation: TodayNavigation,
    onCustomizePanel: () -> Unit,
    gutter: Modifier,
) {
    val comparison = display.comparison
    if (comparison == null) {
        item(key = "comparing") {
            Text(
                text = stringResource(R.string.today_history_loading),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = gutter.padding(vertical = Spacing.lg),
            )
        }
        return
    }
    val date = display.day.date
    item(key = "planHeading") { SectionHeading(stringResource(R.string.today_plan_section), gutter) }
    item(key = "plan") {
        PlanCard(
            plan = comparison.plan,
            unitFormatter = unitFormatter,
            onOpenGoal = { goal ->
                when (goal) {
                    PlanGoalKind.SLEEP -> navigation.onOpenMetric(DailyMetric.SLEEP_TIME, date)
                    PlanGoalKind.HIGH_ZONES -> navigation.onOpenMetric(DailyMetric.HIGH_ZONES, date)
                    PlanGoalKind.STEPS -> navigation.onOpenMetric(DailyMetric.STEPS, date)
                    PlanGoalKind.NO_NIGHT_SCREEN -> navigation.onOpenJournal()
                }
            },
            modifier = gutter,
        )
    }
    item(key = "panelHeading") {
        SectionHeading(stringResource(R.string.today_panel_section), gutter) {
            OpenVitalsTextButton(onClick = onCustomizePanel) { Text(stringResource(R.string.today_panel_customize)) }
        }
    }
    item(key = "panel") { PanelCard(display, panelMetrics, navigation, unitFormatter, gutter) }
    item(key = "legend") {
        Text(
            text = stringResource(R.string.today_panel_legend),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = gutter,
        )
    }
}

/** Strain needs an age or a maximum heart rate: says so where the ring is empty. */
@Composable
private fun MissingZonesCard(onOpenBodyProfile: () -> Unit, modifier: Modifier = Modifier) {
    OpenVitalsCard(modifier = modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(Spacing.lg)) {
            Text(
                text = stringResource(R.string.today_strain_missing_zones),
                style = MaterialTheme.typography.bodyMedium,
            )
            OpenVitalsTextButton(onClick = onOpenBodyProfile) { Text(stringResource(R.string.today_open_body_profile)) }
        }
    }
}

private fun Context.openAlarms() {
    try {
        startActivity(Intent(AlarmClock.ACTION_SHOW_ALARMS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: ActivityNotFoundException) {
        // A phone whose clock app does not answer this has nowhere to go.
    }
}
