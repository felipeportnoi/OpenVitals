package tech.mmarca.openvitals.features.today

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.AlarmClock
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.delay
import tech.mmarca.openvitals.R
import tech.mmarca.openvitals.core.presentation.DateTimeFormatterProvider
import tech.mmarca.openvitals.core.presentation.UnitFormatter
import tech.mmarca.openvitals.core.presentation.resolve
import tech.mmarca.openvitals.domain.daily.DailyMetric
import tech.mmarca.openvitals.domain.daily.PlanGoalKind
import tech.mmarca.openvitals.healthconnect.HealthConnectFeature
import tech.mmarca.openvitals.ui.components.DeclareAppBar
import tech.mmarca.openvitals.ui.components.ErrorMessage
import tech.mmarca.openvitals.ui.components.HealthDatePickerDialog
import tech.mmarca.openvitals.ui.components.OpenVitalsTextButton
import tech.mmarca.openvitals.ui.components.PullToRefreshBox
import tech.mmarca.openvitals.ui.components.ScreenAppBar
import tech.mmarca.openvitals.ui.components.WithHealthConnectFeatureScreen
import tech.mmarca.openvitals.ui.theme.DayTone
import tech.mmarca.openvitals.ui.theme.Motion
import tech.mmarca.openvitals.ui.theme.Spacing
import tech.mmarca.openvitals.ui.theme.animationDuration

/** Where the home screen's parts lead. */
data class TodayNavigation(
    val onOpenSleep: (LocalDate) -> Unit,
    val onOpenRecovery: (LocalDate) -> Unit,
    val onOpenStrain: (LocalDate) -> Unit,
    val onOpenHealthMonitor: (LocalDate) -> Unit,
    val onOpenStress: (LocalDate) -> Unit,
    val onOpenHeartRate: (LocalDate) -> Unit,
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

/** How often an open screen asks whether the band is due for a read. */
private const val StrapCheckMillis = 60_000L

/** How little of the coloured top may be left before the small rings take over. */
private val HeroLeft = 120.dp

/**
 * The home screen: the day's recovery as the colour of its top, with one tip and the three rings on it; HRV, stress,
 * the day's heart rate and the health monitor; the day itself (activities, tonight, the journal), the plan and the user's own panel. The figures come first; what
 * compares with the days before follows once those are read.
 */
@Composable
fun TodayScreen(viewModel: TodayViewModel, unitFormatter: UnitFormatter, navigation: TodayNavigation) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val liveHeartRate = viewModel.liveHeartRate.collectAsStateWithLifecycle()
    val movement = viewModel.movement.collectAsStateWithLifecycle()
    val panelMetrics by viewModel.panelMetrics.collectAsStateWithLifecycle()
    var showDatePicker by remember { mutableStateOf(false) }
    var showPanelSheet by rememberSaveable { mutableStateOf(false) }
    val tone = animatedDayTone(state.display)
    if (state.display != null || state.isLoading) DeclareAppBar(ScreenAppBar(containerColor = tone.top, contentColor = Color.White))
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.resume() }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle, viewModel) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            viewModel.refreshStrapIfDue(opened = true)
            while (true) {
                delay(StrapCheckMillis)
                viewModel.refreshStrapIfDue(opened = false)
            }
        }
    }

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
                state.isLoading && display == null -> TodaySkeleton(tone)
                state.error != null && display == null ->
                    ErrorMessage(state.error?.resolve() ?: stringResource(R.string.unknown_error))
                display != null -> TodayContent(
                    date = state.selectedDate,
                    display = display,
                    tone = tone,
                    panelMetrics = panelMetrics,
                    unitFormatter = unitFormatter,
                    navigation = navigation,
                    dayNavigator = {
                        DayPill(
                            date = state.selectedDate,
                            canGoForward = state.selectedDate.isBefore(LocalDate.now()),
                            onPreviousDay = viewModel::previousDay,
                            onNextDay = viewModel::nextDay,
                            onOpenCalendar = { showDatePicker = true },
                        )
                    },
                    dataTime = {
                        Column {
                            DataTimeLine(state.latestRecord, state.isPulling || state.isReadingStrap, state.strapFailed, onRefresh = viewModel::refresh)
                            state.strapLowBattery?.let { LowStrapBattery(it.percent) }
                        }
                    },
                    onCustomizePanel = { showPanelSheet = true },
                    liveBpm = { liveHeartRate.value },
                    movement = if (state.hasStrap && state.selectedDate == LocalDate.now()) ({ movement.value }) else null,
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
    tone: DayTone,
    panelMetrics: Set<DailyMetric>,
    unitFormatter: UnitFormatter,
    navigation: TodayNavigation,
    dayNavigator: @Composable () -> Unit,
    dataTime: @Composable () -> Unit,
    onCustomizePanel: () -> Unit,
    liveBpm: () -> Long? = { null },
    movement: (() -> MovementNow?)? = null,
) {
    val listState = rememberLazyListState()
    val timeFormatter = remember { DateTimeFormatterProvider().shortTime() }
    val heroLeft = with(LocalDensity.current) { HeroLeft.roundToPx() }
    val summaryGone by remember(heroLeft) {
        derivedStateOf {
            val first = listState.layoutInfo.visibleItemsInfo.firstOrNull()
            first != null && (first.index > 0 || first.offset + first.size < heroLeft)
        }
    }
    val gutter = Modifier.padding(horizontal = Spacing.lg)
    Box(modifier = Modifier.fillMaxSize().clipToBounds(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = ContentMaxWidth),
            contentPadding = PaddingValues(bottom = Spacing.xl),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            item(key = "hero") { TodayHero(display, tone, unitFormatter, navigation, day = dayNavigator, dataTime = dataTime) }
            item(key = "figures") {
                FigureCards(display, navigation, unitFormatter, timeFormatter, gutter.climbing(HeroOverlap + Spacing.md))
            }
            item(key = "heartRate") {
                HeartRateCard(display.heartRate, liveBpm, unitFormatter, timeFormatter, onClick = { navigation.onOpenHeartRate(date) }, modifier = gutter.fillMaxWidth())
            }
            if (movement != null) {
                item(key = "movement") {
                    MovementCard(movement, unitFormatter, onClick = { navigation.onOpenMetric(DailyMetric.STEPS, date) }, modifier = gutter.fillMaxWidth())
                }
            }
            item(key = "monitor") {
                HealthMonitorCard(display.comparison?.monitor, onClick = { navigation.onOpenHealthMonitor(date) }, modifier = gutter)
            }
            dayItems(date, display, unitFormatter, timeFormatter, navigation, gutter)
            comparisonItems(display, panelMetrics, unitFormatter, navigation, onCustomizePanel, gutter)
            item(key = "disclaimer") {
                Text(
                    text = stringResource(R.string.today_disclaimer),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = gutter.padding(vertical = Spacing.sm),
                )
            }
        }
        val slide = tween<IntOffset>(animationDuration(Motion.standardMillis))
        AnimatedVisibility(
            visible = summaryGone,
            enter = slideInVertically(slide) { -it },
            exit = slideOutVertically(slide) { -it },
        ) {
            SummaryBar(display, tone.top, unitFormatter, Modifier.widthIn(max = ContentMaxWidth))
        }
    }
}

/** Drawn [by] higher than its place, over the end of what comes before it. */
private fun Modifier.climbing(by: Dp): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    val up = by.roundToPx()
    layout(placeable.width, placeable.height - up) { placeable.place(0, -up) }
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
    item(key = "activities") {
        ActivitiesSection(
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
            TonightSection(tonight, unitFormatter, timeFormatter, onEditAlarm = context::openAlarms, modifier = gutter)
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
        PlanSection(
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
    item(key = "panel") { PanelSection(display, panelMetrics, navigation, unitFormatter, gutter) }
    item(key = "legend") {
        Text(
            text = stringResource(R.string.today_panel_legend),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = gutter,
        )
    }
}

private fun Context.openAlarms() {
    try {
        startActivity(Intent(AlarmClock.ACTION_SHOW_ALARMS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: ActivityNotFoundException) {
        // A phone whose clock app does not answer this has nowhere to go.
    }
}
