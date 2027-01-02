package tech.mmarca.openvitals.features.rings

import tech.mmarca.openvitals.core.period.personalEnd
import tech.mmarca.openvitals.core.period.personalStart
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.SelfImprovement
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.Duration
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import tech.mmarca.openvitals.R
import tech.mmarca.openvitals.core.presentation.DateTimeFormatterProvider
import tech.mmarca.openvitals.core.presentation.UnitFormatter
import tech.mmarca.openvitals.domain.daily.DailyMetric
import tech.mmarca.openvitals.domain.daily.MetricStanding
import tech.mmarca.openvitals.domain.daily.StressDay
import tech.mmarca.openvitals.domain.daily.StressLevel
import tech.mmarca.openvitals.domain.daily.StressScale
import tech.mmarca.openvitals.domain.daily.peaks
import tech.mmarca.openvitals.domain.daily.timeAt
import tech.mmarca.openvitals.domain.strap.SkinTemperatureGap
import tech.mmarca.openvitals.features.today.CardAction
import tech.mmarca.openvitals.features.today.DayLineChart
import tech.mmarca.openvitals.features.today.StandingArrow
import tech.mmarca.openvitals.features.today.color
import tech.mmarca.openvitals.features.today.format
import tech.mmarca.openvitals.features.today.labelRes
import tech.mmarca.openvitals.features.today.linePoints
import tech.mmarca.openvitals.features.today.localTime
import tech.mmarca.openvitals.ui.components.OpenVitalsCard
import tech.mmarca.openvitals.ui.theme.BrandColors
import tech.mmarca.openvitals.ui.theme.Spacing
import tech.mmarca.openvitals.ui.theme.asText
import tech.mmarca.openvitals.ui.theme.numberStyle

private val LineHeight = 150.dp

/** The day's vital signs, each on its own usual range. */
@Composable
fun HealthMonitorScreen(viewModel: DayDetailViewModel, unitFormatter: UnitFormatter, navigation: RingsNavigation) {
    DayDetailScaffold(viewModel) { display -> healthMonitorItems(display, unitFormatter, navigation) }
}

internal fun LazyListScope.healthMonitorItems(
    display: DayDetailDisplay,
    unitFormatter: UnitFormatter,
    navigation: RingsNavigation,
) {
    val monitor = display.monitor
    item(key = "status") {
        OpenVitalsCard(modifier = Gutter.fillMaxWidth()) {
            Column(modifier = Modifier.padding(Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                Text(
                    text = if (monitor.judged == 0) {
                        stringResource(R.string.today_value_missing)
                    } else {
                        "${monitor.inRange}/${monitor.judged}"
                    },
                    style = numberStyle(44.sp),
                    color = when {
                        monitor.judged == 0 -> MaterialTheme.colorScheme.onSurface
                        monitor.inRange == monitor.judged -> BrandColors.Good.asText()
                        else -> BrandColors.Attention.asText()
                    },
                )
                Text(
                    text = stringResource(
                        when {
                            monitor.judged == 0 -> R.string.monitor_health_learning
                            monitor.inRange == monitor.judged -> R.string.monitor_health_all_in
                            else -> R.string.monitor_health_some_out
                        },
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
    item(key = "vitals") {
        OpenVitalsCard(modifier = Gutter.fillMaxWidth()) {
            Column {
                monitor.standings.forEachIndexed { index, standing ->
                    if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    VitalRow(standing, unitFormatter, display.gapOf(standing.metric), onClick = { navigation.onOpenTrend(standing.metric, display.day.date) })
                }
            }
        }
    }
    item(key = "note") { SmallNote(stringResource(R.string.monitor_health_note), Gutter) }
}

@Composable
private fun VitalRow(standing: MetricStanding, unitFormatter: UnitFormatter, gap: SkinTemperatureGap?, onClick: () -> Unit) {
    val metric = standing.metric
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(Spacing.lg),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(metric.labelRes),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = standing.value?.let { metric.format(it, unitFormatter) } ?: stringResource(R.string.today_value_missing),
                style = numberStyle(18.sp),
            )
            StandingArrow(standing)
        }
        val typical = standing.typical
        if (typical != null && standing.value != null) RangeBar(standing.value!!, typical, inRange = standing.inRange != false)
        Row {
            SmallNote(
                when {
                    standing.value == null -> gap?.text() ?: stringResource(R.string.monitor_health_no_value)
                    typical == null -> stringResource(R.string.monitor_health_learning)
                    else -> stringResource(
                        R.string.trend_typical_band,
                        metric.format(typical.start, unitFormatter),
                        metric.format(typical.endInclusive, unitFormatter),
                    )
                },
                Modifier.weight(1f),
            )
            if (standing.inRange == false) {
                Text(
                    text = stringResource(R.string.monitor_health_out),
                    style = MaterialTheme.typography.bodySmall,
                    color = BrandColors.Attention.asText(),
                )
            }
        }
    }
}

/** The usual range as the middle half of a bar, the day's value a mark on it. */
@Composable
private fun RangeBar(value: Double, typical: ClosedFloatingPointRange<Double>, inRange: Boolean) {
    val track = MaterialTheme.colorScheme.surfaceContainerHighest
    val mark = if (inRange) MaterialTheme.colorScheme.onSurface else BrandColors.Attention
    Canvas(
        Modifier
            .fillMaxWidth()
            .height(Spacing.lg),
    ) {
        val width = typical.endInclusive - typical.start
        val share = (0.25 + (value - typical.start) / width * 0.5).coerceIn(0.01, 0.99).toFloat()
        val bar = Spacing.sm.toPx()
        val top = (size.height - bar) / 2f
        val round = CornerRadius(bar / 2f)
        drawRoundRect(track, Offset(0f, top), Size(size.width, bar), round)
        drawRoundRect(BrandColors.Normal, Offset(size.width * 0.25f, top), Size(size.width * 0.5f, bar), round)
        val stick = Spacing.xs.toPx()
        drawRoundRect(mark, Offset(size.width * share - stick / 2f, 0f), Size(stick, size.height), CornerRadius(stick / 2f))
    }
}

/** The stress line of the day, how long at each level, and its peaks. */
@Composable
fun StressMonitorScreen(viewModel: DayDetailViewModel, unitFormatter: UnitFormatter, navigation: RingsNavigation) {
    DayDetailScaffold(viewModel) { display -> stressMonitorItems(display, unitFormatter, navigation) }
}

internal fun LazyListScope.stressMonitorItems(
    display: DayDetailDisplay,
    unitFormatter: UnitFormatter,
    navigation: RingsNavigation,
) {
    val stress = display.stress
    val latest = stress?.latest
    val level = latest?.let(stress::levelOf)
    item(key = "ring") {
        BigRing(
            value = latest?.let { stress.scale.format(it.score, unitFormatter) } ?: stringResource(R.string.today_value_missing),
            label = stringResource(level?.labelRes ?: R.string.today_monitor_stress),
            fraction = latest?.let(stress::shareOf) ?: 0f,
            color = level?.color ?: BrandColors.Sleep,
            question = R.string.info_open,
            info = if (stress?.scale == StressScale.MEASURED) MeasuredStressInfo else StressInfo,
        )
    }
    if (stress == null) {
        item(key = "missing") { InsightBox(stringResource(R.string.today_stress_missing), Gutter) }
    } else {
        item(key = "line") {
            val timeFormatter = remember { DateTimeFormatterProvider().shortTime() }
            StressLineCard(stress, display, timeFormatter, unitFormatter)
        }
        item(key = "split") {
            ExplainedCard(stringResource(R.string.monitor_stress_split), metric = null) {
                val total = StressLevel.entries.fold(Duration.ZERO) { sum, level -> sum + stress.timeAt(level) }
                StressLevel.entries.reversed().forEach { StressLevelBar(it, stress.timeAt(it), total, unitFormatter) }
            }
        }
    }
    item(key = "ways") {
        OpenVitalsCard(modifier = Gutter.fillMaxWidth()) {
            Column {
                CardAction(
                    text = stringResource(R.string.monitor_stress_breathe),
                    icon = Icons.Outlined.SelfImprovement,
                    onClick = navigation.onOpenBreathing,
                    modifier = Modifier.fillMaxWidth(),
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                CardAction(
                    text = stringResource(R.string.monitor_stress_readiness),
                    icon = null,
                    onClick = { navigation.onOpenStressDetails(display.day.date) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun StressLineCard(stress: StressDay, display: DayDetailDisplay, timeFormatter: DateTimeFormatter, unitFormatter: UnitFormatter) {
    val date = display.day.date
    val points = remember(stress, date) { stress.linePoints(date, ZoneId.systemDefault()) }
    val peaks = remember(stress) { stress.peaks().sortedBy { it.time } }
    val description = stringResource(R.string.monitor_stress_line)
    ExplainedCard(description, metric = null) {
        DayLineChart(
            points = points,
            color = BrandColors.Good,
            description = description,
            gridlines = stress.scale.let { listOf(0f, (it.mediumFrom / it.max).toFloat(), (it.highFrom / it.max).toFloat()) },
            gridColor = MaterialTheme.colorScheme.outlineVariant,
            modifier = Modifier
                .fillMaxWidth()
                .height(LineHeight),
        )
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            val start = date.personalStart()
            val quarter = Duration.between(start, date.personalEnd()).dividedBy(4)
            (0L..4L).forEach { SmallNote(start.plus(quarter.multipliedBy(it)).localTime(timeFormatter)) }
        }
        Text(text = stringResource(R.string.monitor_stress_peaks), style = MaterialTheme.typography.titleSmall)
        if (peaks.isEmpty()) SmallNote(stringResource(R.string.monitor_stress_no_peaks))
        peaks.forEach { peak ->
            LegendRow(stress.levelOf(peak).color, peak.time.localTime(timeFormatter), stress.scale.format(peak.score, unitFormatter))
        }
    }
}
