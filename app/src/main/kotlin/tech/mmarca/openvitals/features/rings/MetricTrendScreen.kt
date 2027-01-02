package tech.mmarca.openvitals.features.rings

import tech.mmarca.openvitals.core.period.currentDay
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt
import tech.mmarca.openvitals.R
import tech.mmarca.openvitals.core.presentation.UnitFormatter
import tech.mmarca.openvitals.core.presentation.resolve
import tech.mmarca.openvitals.domain.daily.BetterWhen
import tech.mmarca.openvitals.domain.daily.DailyMetric
import tech.mmarca.openvitals.domain.daily.MetricTrend
import tech.mmarca.openvitals.domain.daily.TrendSlice
import tech.mmarca.openvitals.domain.daily.TrendSpan
import tech.mmarca.openvitals.domain.daily.trendSpans
import tech.mmarca.openvitals.features.today.CardLabel
import tech.mmarca.openvitals.features.today.format
import tech.mmarca.openvitals.features.today.labelRes
import tech.mmarca.openvitals.healthconnect.HealthConnectFeature
import tech.mmarca.openvitals.ui.components.ErrorMessage
import tech.mmarca.openvitals.ui.components.FullScreenLoading
import tech.mmarca.openvitals.ui.components.OpenVitalsCard
import tech.mmarca.openvitals.ui.components.WithHealthConnectFeatureScreen
import tech.mmarca.openvitals.ui.theme.BrandColors
import tech.mmarca.openvitals.ui.theme.Spacing
import tech.mmarca.openvitals.ui.theme.asText
import tech.mmarca.openvitals.ui.theme.figureText
import tech.mmarca.openvitals.ui.theme.numberStyle

private val ChartHeight = 210.dp

/** One daily figure over a week, a month or half a year. */
@Composable
fun MetricTrendScreen(viewModel: MetricTrendViewModel, unitFormatter: UnitFormatter, navigation: RingsNavigation) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    WithHealthConnectFeatureScreen(
        feature = HealthConnectFeature.TODAY,
        isLoading = state.isLoading,
        refreshKey = state.last,
    ) { _ ->
        PullToRefreshBox(
            isRefreshing = state.isLoading && state.trend != null,
            onRefresh = viewModel::refresh,
            modifier = Modifier.fillMaxSize(),
        ) {
            RingScreenColumn {
                metricTrendItems(
                    state = state,
                    unitFormatter = unitFormatter,
                    onMetric = viewModel::selectMetric,
                    onSpan = viewModel::selectSpan,
                    onPrevious = viewModel::previousPeriod,
                    onNext = viewModel::nextPeriod,
                    onOpenAllData = { navigation.onOpenAllData(state.metric, state.last) },
                )
            }
        }
    }
}

internal fun LazyListScope.metricTrendItems(
    state: MetricTrendUiState,
    unitFormatter: UnitFormatter,
    onMetric: (DailyMetric) -> Unit,
    onSpan: (TrendSpan) -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onOpenAllData: () -> Unit,
) {
    val trend = state.trend
    item(key = "chips") { MetricChips(state.metric, onMetric) }
    item(key = "head") { TrendHead(state.metric, trend, unitFormatter) }
    item(key = "spans") { SpanPicker(state.metric, state.span, onSpan) }
    item(key = "period") { PeriodRow(state, onPrevious, onNext) }
    when {
        trend != null && trend.average != null -> {
            item(key = "chart") { ChartCard(trend, unitFormatter) }
            if (trend.recordedDays > 0) item(key = "breakdown") { BreakdownCard(trend) }
        }
        trend != null -> item(key = "empty") { InsightBox(state.gap?.text() ?: stringResource(R.string.trend_empty), Gutter) }
        state.error != null -> item(key = "error") { ErrorMessage(state.error.resolve() ?: stringResource(R.string.unknown_error)) }
        else -> item(key = "loading") { FullScreenLoading(Modifier.padding(vertical = Spacing.xxl)) }
    }
    item(key = "what") { WhatCard(state.metric.info) }
    item(key = "all") { AllDataButton(onOpenAllData) }
}

/** The other metrics of the same ring. */
@Composable
private fun MetricChips(selected: DailyMetric, onMetric: (DailyMetric) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = Spacing.lg),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        DailyMetric.entries.filter { it.group == selected.group }.forEach { metric ->
            FilterChip(
                selected = metric == selected,
                onClick = { onMetric(metric) },
                label = { Text(stringResource(metric.labelRes)) },
            )
        }
    }
}

@Composable
private fun TrendHead(metric: DailyMetric, trend: MetricTrend?, unitFormatter: UnitFormatter) {
    Column(modifier = Gutter.padding(top = Spacing.sm), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        CardLabel(stringResource(R.string.trend_average) + " · " + stringResource(metric.labelRes))
        Text(
            text = figureText(trend?.average?.let { metric.format(it, unitFormatter) } ?: stringResource(R.string.today_value_missing)),
            style = numberStyle(44.sp),
        )
        val change = trend?.changePercent
        if (change == null) {
            SmallNote(stringResource(R.string.trend_no_previous))
        } else {
            val rounded = change.roundToInt()
            val color = when {
                rounded == 0 || metric.betterWhen == BetterWhen.NEITHER -> MaterialTheme.colorScheme.onSurfaceVariant
                (rounded > 0) == (metric.betterWhen == BetterWhen.HIGHER) -> BrandColors.Good.asText()
                else -> BrandColors.Attention.asText()
            }
            Text(
                text = stringResource(R.string.trend_vs_previous, if (rounded > 0) "+$rounded" else rounded.toString()),
                style = MaterialTheme.typography.labelLarge,
                color = color,
            )
        }
    }
}

@Composable
private fun SpanPicker(metric: DailyMetric, selected: TrendSpan, onSpan: (TrendSpan) -> Unit) {
    val spans = trendSpans(metric)
    SingleChoiceSegmentedButtonRow(modifier = Gutter.fillMaxWidth()) {
        spans.forEachIndexed { index, span ->
            val (label, name) = when (span) {
                TrendSpan.WEEK -> R.string.trend_span_week to R.string.trend_cd_week
                TrendSpan.MONTH -> R.string.trend_span_month to R.string.trend_cd_month
                TrendSpan.HALF_YEAR -> R.string.trend_span_half_year to R.string.trend_cd_half_year
            }
            val description = stringResource(name)
            SegmentedButton(
                selected = span == selected,
                onClick = { onSpan(span) },
                shape = SegmentedButtonDefaults.itemShape(index, spans.size),
                icon = {},
                modifier = Modifier.semantics { contentDescription = description },
            ) { Text(stringResource(label)) }
        }
    }
}

@Composable
private fun PeriodRow(state: MetricTrendUiState, onPrevious: () -> Unit, onNext: () -> Unit) {
    val formatter = remember { DateTimeFormatter.ofPattern("d MMM", Locale.getDefault()) }
    Row(modifier = Gutter.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onPrevious) {
            Icon(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, stringResource(R.string.trend_cd_previous))
        }
        Text(
            text = "${state.first.format(formatter)} – ${state.last.format(formatter)}",
            style = MaterialTheme.typography.titleSmall,
            textAlign = TextAlign.Center,
            modifier = Modifier.weight(1f),
        )
        IconButton(onClick = onNext, enabled = state.last.isBefore(currentDay())) {
            Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, stringResource(R.string.trend_cd_next))
        }
    }
}

@Composable
private fun ChartCard(trend: MetricTrend, unitFormatter: UnitFormatter) {
    val metric = trend.metric
    OpenVitalsCard(modifier = Gutter.fillMaxWidth()) {
        Column(modifier = Modifier.padding(Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            MetricChart(
                trend = trend,
                labels = remember(trend) { axisLabels(trend) },
                valueText = { shortFigure(metric, it) },
                description = trend.description(unitFormatter),
                height = ChartHeight,
                detailed = true,
            )
            SmallNote(stringResource(R.string.trend_average_line))
            trend.typical?.let {
                SmallNote(
                    stringResource(
                        R.string.trend_typical_band,
                        metric.format(it.start.floorFor(metric), unitFormatter),
                        metric.format(it.endInclusive, unitFormatter),
                    ),
                )
            }
            if (trend.span == TrendSpan.HALF_YEAR) SmallNote(stringResource(R.string.trend_week_points))
        }
    }
}

/** A spread wider than the average would reach below nothing; only a temperature change does. */
private fun Double.floorFor(metric: DailyMetric): Double =
    if (metric == DailyMetric.SKIN_TEMPERATURE) this else coerceAtLeast(0.0)

/** The days of a week, a date a week in a month, the month's name where one starts in half a year. */
internal fun axisLabels(trend: MetricTrend): List<String> = when (trend.span) {
    TrendSpan.WEEK -> dayLabels(trend)
    TrendSpan.MONTH -> trend.points.mapIndexed { index, point ->
        if (index % 7 == 1) "${point.first.dayOfMonth}/${point.first.monthValue}" else ""
    }
    TrendSpan.HALF_YEAR -> trend.points.mapIndexed { index, point ->
        val starts = index > 0 && point.first.month != trend.points[index - 1].first.month
        if (starts) point.first.month.getDisplayName(TextStyle.SHORT, Locale.getDefault()).trimEnd('.') else ""
    }
}

@Composable
private fun BreakdownCard(trend: MetricTrend) {
    OpenVitalsCard(modifier = Gutter.fillMaxWidth()) {
        Column(modifier = Modifier.padding(Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
            CardLabel(stringResource(R.string.trend_breakdown))
            trend.breakdown.forEach { (slice, days) ->
                BarLine(
                    name = stringResource(slice.labelRes),
                    value = days.toString(),
                    parts = listOf(days / trend.recordedDays.toFloat() to slice.color(trend.metric)),
                )
            }
        }
    }
}

private val TrendSlice.labelRes: Int
    get() = when (this) {
        TrendSlice.IDEAL -> R.string.mark_ideal
        TrendSlice.FAIR -> R.string.mark_fair
        TrendSlice.POOR -> R.string.mark_poor
        TrendSlice.GREEN -> R.string.trend_slice_green
        TrendSlice.YELLOW -> R.string.trend_slice_yellow
        TrendSlice.RED -> R.string.trend_slice_red
        TrendSlice.ABOVE -> R.string.trend_slice_above
        TrendSlice.INSIDE -> R.string.trend_slice_inside
        TrendSlice.BELOW -> R.string.trend_slice_below
    }

private fun TrendSlice.color(metric: DailyMetric): Color {
    fun side(isGood: Boolean) = when {
        metric.betterWhen == BetterWhen.NEITHER -> BrandColors.Sleep
        isGood -> BrandColors.Good
        else -> BrandColors.Attention
    }
    return when (this) {
        TrendSlice.IDEAL, TrendSlice.GREEN -> BrandColors.Good
        TrendSlice.FAIR, TrendSlice.INSIDE -> BrandColors.Sleep
        TrendSlice.YELLOW -> BrandColors.Medium
        TrendSlice.POOR -> BrandColors.Low
        TrendSlice.RED -> BrandColors.Low
        TrendSlice.ABOVE -> side(metric.betterWhen == BetterWhen.HIGHER)
        TrendSlice.BELOW -> side(metric.betterWhen == BetterWhen.LOWER)
    }
}

/** What the figure is and what a good one looks like. */
@Composable
private fun WhatCard(info: MetricInfo) {
    OpenVitalsCard(modifier = Gutter.fillMaxWidth()) {
        Column(modifier = Modifier.padding(Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            CardLabel(stringResource(R.string.info_what))
            Text(text = stringResource(info.what), style = MaterialTheme.typography.bodyMedium)
            CardLabel(stringResource(R.string.info_how))
            Text(text = stringResource(info.how), style = MaterialTheme.typography.bodyMedium)
            CardLabel(stringResource(R.string.info_good))
            Text(
                text = stringResource(info.good),
                style = MaterialTheme.typography.bodyMedium,
                color = BrandColors.Good.asText(),
            )
        }
    }
}
