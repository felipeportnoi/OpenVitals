package tech.mmarca.openvitals.features.rings

import tech.mmarca.openvitals.core.period.currentDay
import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import tech.mmarca.openvitals.R
import tech.mmarca.openvitals.core.presentation.UnitFormatter
import tech.mmarca.openvitals.core.presentation.resolve
import tech.mmarca.openvitals.domain.daily.DailyMetric
import tech.mmarca.openvitals.domain.daily.MetricTrend
import tech.mmarca.openvitals.features.today.CardAction
import tech.mmarca.openvitals.features.today.CardLabel
import tech.mmarca.openvitals.features.today.ForwardChevron
import tech.mmarca.openvitals.features.today.MetricRow
import tech.mmarca.openvitals.features.today.RingGauge
import tech.mmarca.openvitals.features.today.SectionHeading
import tech.mmarca.openvitals.features.today.format
import tech.mmarca.openvitals.features.today.formatStrain
import tech.mmarca.openvitals.features.today.labelRes
import tech.mmarca.openvitals.healthconnect.HealthConnectFeature
import tech.mmarca.openvitals.ui.components.DayNavigator
import tech.mmarca.openvitals.ui.components.ErrorMessage
import tech.mmarca.openvitals.ui.components.FullScreenLoading
import tech.mmarca.openvitals.ui.components.HealthDatePickerDialog
import tech.mmarca.openvitals.ui.components.OpenVitalsCard
import tech.mmarca.openvitals.ui.components.WithHealthConnectFeatureScreen
import tech.mmarca.openvitals.ui.theme.IconSizes
import tech.mmarca.openvitals.ui.theme.Spacing
import tech.mmarca.openvitals.ui.theme.figureText
import tech.mmarca.openvitals.ui.theme.Strokes
import tech.mmarca.openvitals.ui.theme.microLabelStyle
import tech.mmarca.openvitals.ui.theme.numberStyle
import tech.mmarca.openvitals.ui.theme.uppercaseLabel

/** Where the ring screens, the monitors and the trends lead. */
data class RingsNavigation(
    val onOpenTrend: (DailyMetric, LocalDate) -> Unit,
    /** The metric's own detail screen, with every record behind it. */
    val onOpenAllData: (DailyMetric, LocalDate) -> Unit,
    val onOpenActivity: (String) -> Unit,
    val onOpenJournal: () -> Unit,
    val onOpenBreathing: () -> Unit,
    val onOpenStressDetails: (LocalDate) -> Unit,
)

internal val RingContentMaxWidth = 720.dp
internal val Gutter = Modifier.padding(horizontal = Spacing.lg)
private val BigRingSize = 212.dp
private val RingLabelWidth = 130.dp
private val InfoButtonSize = 40.dp
private val WeekChartHeight = 130.dp

/** The shell of a day's screen: the day navigator over [content], pulled to read again. */
@Composable
internal fun DayDetailScaffold(viewModel: DayDetailViewModel, content: LazyListScope.(DayDetailDisplay) -> Unit) {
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
                display != null -> RingScreenColumn {
                    item(key = "day") {
                        DayNavigator(
                            date = state.selectedDate,
                            canGoForward = state.selectedDate.isBefore(currentDay()),
                            onPreviousDay = viewModel::previousDay,
                            onNextDay = viewModel::nextDay,
                            onOpenCalendar = { showDatePicker = true },
                            modifier = Gutter.padding(vertical = Spacing.sm),
                        )
                    }
                    content(display)
                }
                state.isLoading -> FullScreenLoading()
                else -> ErrorMessage(state.error?.resolve() ?: stringResource(R.string.unknown_error))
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
internal fun RingScreenColumn(content: LazyListScope.() -> Unit) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = RingContentMaxWidth),
            contentPadding = PaddingValues(top = Spacing.sm, bottom = Spacing.xl),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
            content = content,
        )
    }
}

/** Past this many characters a ring holds a word, not a figure. */
private const val LongestFigure = 5

/** The screen's own ring, large, over a button that says what it is. */
@Composable
internal fun BigRing(
    value: String,
    label: String,
    fraction: Float,
    color: Color,
    @StringRes question: Int,
    info: MetricInfo,
    target: ClosedFloatingPointRange<Float>? = null,
) {
    var showInfo by remember { mutableStateOf(false) }
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.lg),
    ) {
        RingGauge(
            fraction = fraction,
            color = color,
            target = target,
            strokeShare = 0.065f,
            modifier = Modifier.size(BigRingSize),
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(text = figureText(value), style = numberStyle(if (value.length > LongestFigure) 30.sp else 52.sp), maxLines = 1)
                Text(
                    text = label.uppercaseLabel(),
                    style = microLabelStyle(10.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.widthIn(max = RingLabelWidth),
                )
            }
        }
        OutlinedButton(
            onClick = { showInfo = true },
            border = BorderStroke(Strokes.hairline, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Icon(Icons.Outlined.Info, contentDescription = null, modifier = Modifier.size(IconSizes.small))
            Text(
                text = stringResource(question),
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.padding(start = Spacing.sm),
            )
        }
    }
    if (showInfo) MetricInfoSheet(info, onDismiss = { showInfo = false })
}

/** What the day's figures come to, in a sentence or two. */
@Composable
internal fun InsightBox(text: String, modifier: Modifier = Modifier) {
    OpenVitalsCard(modifier = modifier.fillMaxWidth()) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(Spacing.lg),
        )
    }
}

@Composable
internal fun SmallNote(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier,
    )
}

/** [metrics] of the day, each beside its average and opening its trend. */
@Composable
internal fun MetricRowsCard(
    metrics: List<DailyMetric>,
    display: DayDetailDisplay,
    unitFormatter: UnitFormatter,
    navigation: RingsNavigation,
) {
    OpenVitalsCard(modifier = Gutter.fillMaxWidth()) {
        Column {
            metrics.forEachIndexed { index, metric ->
                if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                MetricRow(
                    standing = display.standings.getValue(metric),
                    unitFormatter = unitFormatter,
                    description = stringResource(metric.info.what),
                    onClick = { navigation.onOpenTrend(metric, display.day.date) },
                )
            }
        }
    }
}

/** A card with its spaced title, a button that explains [metric], and a way to its trend at the foot. */
@Composable
internal fun ExplainedCard(
    title: String,
    metric: DailyMetric?,
    onOpenTrend: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    var showInfo by remember { mutableStateOf(false) }
    OpenVitalsCard(modifier = Gutter.fillMaxWidth()) {
        Column {
            Column(
                modifier = Modifier
                    .padding(horizontal = Spacing.lg)
                    .padding(top = Spacing.sm, bottom = Spacing.lg),
                verticalArrangement = Arrangement.spacedBy(Spacing.md),
            ) {
                CardTitleRow(title) {
                    if (metric != null) InfoButton(onClick = { showInfo = true })
                }
                content()
            }
            if (onOpenTrend != null) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                CardAction(
                    text = stringResource(R.string.ring_see_trend),
                    icon = null,
                    onClick = onOpenTrend,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
    if (showInfo && metric != null) MetricInfoSheet(metric.info, onDismiss = { showInfo = false })
}

@Composable
internal fun CardTitleRow(title: String, trailing: @Composable RowScope.() -> Unit = {}) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CardLabel(title, Modifier.weight(1f).padding(vertical = Spacing.sm))
        trailing()
    }
}

@Composable
private fun InfoButton(onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.size(InfoButtonSize)) {
        Icon(
            imageVector = Icons.Outlined.Info,
            contentDescription = stringResource(R.string.info_open),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(IconSizes.small),
        )
    }
}

/** The last seven days of [metrics], a small chart each, with nothing drawn for one without data. */
internal fun LazyListScope.weeklyTrends(
    metrics: List<DailyMetric>,
    display: DayDetailDisplay,
    unitFormatter: UnitFormatter,
    navigation: RingsNavigation,
) {
    val trends = metrics.map { display.week.getValue(it) }.filter { it.average != null }
    if (trends.isEmpty()) return
    item(key = "weekHeading") { SectionHeading(stringResource(R.string.ring_weekly_trends), Gutter) }
    trends.forEach { trend ->
        item(key = "week-${trend.metric}") {
            WeekCard(trend, unitFormatter, onClick = { navigation.onOpenTrend(trend.metric, display.day.date) })
        }
    }
}

@Composable
private fun WeekCard(trend: MetricTrend, unitFormatter: UnitFormatter, onClick: () -> Unit) {
    OpenVitalsCard(modifier = Gutter.fillMaxWidth(), onClick = onClick) {
        Column(modifier = Modifier.padding(Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CardLabel(stringResource(trend.metric.labelRes), Modifier.weight(1f))
                ForwardChevron()
            }
            MetricChart(
                trend = trend,
                labels = remember(trend) { dayLabels(trend) },
                valueText = { shortFigure(trend.metric, it) },
                description = trend.description(unitFormatter),
                height = WeekChartHeight,
            )
        }
    }
}

@Composable
internal fun MetricTrend.description(unitFormatter: UnitFormatter): String = stringResource(
    R.string.ring_chart_description,
    stringResource(metric.labelRes),
    average?.let { metric.format(it, unitFormatter) } ?: stringResource(R.string.today_value_missing),
)

/** Each day of a week by its short name. */
internal fun dayLabels(trend: MetricTrend): List<String> =
    trend.points.map { it.first.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault()).trimEnd('.') }

/** A figure short enough to stand on a bar: no unit, hours as 7:30. */
internal fun shortFigure(metric: DailyMetric, value: Double): String = when (metric) {
    DailyMetric.SLEEP_TIME,
    DailyMetric.RESTORATIVE_SLEEP,
    DailyMetric.MODERATE_ZONES,
    DailyMetric.HIGH_ZONES,
    DailyMetric.STRENGTH_TIME -> Math.round(value).let { "%d:%02d".format(it / 60, it % 60) }
    DailyMetric.STRAIN,
    DailyMetric.RESPIRATORY_RATE,
    DailyMetric.SKIN_TEMPERATURE -> formatStrain(value)
    DailyMetric.STEPS -> "%,d".format(Locale.getDefault(), Math.round(value))
    else -> Math.round(value).toString()
}

/** The way from a day's screen to every record behind it. */
@Composable
internal fun AllDataButton(onClick: () -> Unit) {
    OpenVitalsCard(modifier = Gutter.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(Spacing.lg),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CardLabel(stringResource(R.string.ring_see_all_data), Modifier.weight(1f))
            ForwardChevron()
        }
    }
}
