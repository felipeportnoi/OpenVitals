package tech.mmarca.openvitals.features.today

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import tech.mmarca.openvitals.R
import tech.mmarca.openvitals.core.presentation.UnitFormatter
import tech.mmarca.openvitals.domain.daily.DailyMetric
import tech.mmarca.openvitals.domain.daily.HealthMonitor
import tech.mmarca.openvitals.domain.daily.HealthMonitorMetrics
import tech.mmarca.openvitals.domain.daily.stressLevel
import tech.mmarca.openvitals.ui.components.OpenVitalsCard
import tech.mmarca.openvitals.ui.theme.BrandColors
import tech.mmarca.openvitals.ui.theme.IconSizes
import tech.mmarca.openvitals.ui.theme.Spacing
import tech.mmarca.openvitals.ui.theme.asText
import tech.mmarca.openvitals.ui.theme.figureText
import tech.mmarca.openvitals.ui.theme.numberStyle

/** The night's HRV over the last nights and the day's stress, side by side and as tall as each other. */
@Composable
internal fun FigureCards(
    display: TodayDisplay,
    navigation: TodayNavigation,
    unitFormatter: UnitFormatter,
    timeFormatter: DateTimeFormatter,
    modifier: Modifier = Modifier,
) {
    Row(modifier = modifier.fillMaxWidth().height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
        val share = Modifier.weight(1f).fillMaxHeight()
        HrvCard(display, unitFormatter, share) { navigation.onOpenMetric(DailyMetric.HRV, display.day.date) }
        StressCard(display, timeFormatter, unitFormatter, share) { navigation.onOpenStress(display.day.date) }
    }
}

@Composable
private fun HrvCard(display: TodayDisplay, unitFormatter: UnitFormatter, modifier: Modifier, onClick: () -> Unit) {
    val value = display.day.metrics[DailyMetric.HRV]
    val average = display.comparison?.standings?.get(DailyMetric.HRV)?.average
    val nights = display.day.rings.vitals.earlierHrvRmssdMs
    val points = remember(nights, value) { value?.let { nightLine(nights.takeLast(LineNights - 1) + it) }.orEmpty() }
    FigureCard(
        title = stringResource(DailyMetric.HRV.labelRes),
        caption = when {
            value == null -> stringResource(R.string.today_plan_unknown)
            average != null -> stringResource(R.string.today_panel_average, DailyMetric.HRV.format(average, unitFormatter))
            else -> stringResource(R.string.today_normal_learning)
        },
        modifier = modifier,
        onClick = onClick,
        figure = { Text(figureText(value?.let { DailyMetric.HRV.format(it, unitFormatter) } ?: stringResource(R.string.today_value_missing)), style = numberStyle(CardFigureSize)) },
    ) {
        // The nights have no gaps between them: one without a reading is not in the list.
        DayLineChart(points, BrandColors.Good, stringResource(R.string.today_hrv_line), it, gap = 1f)
    }
}

@Composable
private fun StressCard(display: TodayDisplay, timeFormatter: DateTimeFormatter, unitFormatter: UnitFormatter, modifier: Modifier, onClick: () -> Unit) {
    val stress = display.stress
    val latest = stress?.latest
    val points = remember(stress) { stress?.linePoints(display.day.date, ZoneId.systemDefault()).orEmpty() }
    FigureCard(
        title = stringResource(R.string.today_panel_stress),
        caption = latest?.let { stringResource(R.string.today_stress_updated, it.time.localTime(timeFormatter)) }
            ?: stringResource(R.string.today_stress_missing),
        modifier = modifier,
        onClick = onClick,
        figure = {
            Text(latest?.let { unitFormatter.decimal(it.score, 1) } ?: stringResource(R.string.today_value_missing), style = numberStyle(CardFigureSize), modifier = Modifier.alignByBaseline())
            latest?.let {
                val level = stressLevel(it.score)
                Text(stringResource(level.labelRes), style = MaterialTheme.typography.titleMedium, color = level.color.asText(), modifier = Modifier.alignByBaseline())
            }
        },
    ) {
        DayLineChart(points, BrandColors.DeepSleep, stringResource(R.string.monitor_stress_line), it)
    }
}

/** A figure with the line behind it. */
@Composable
internal fun FigureCard(
    title: String,
    caption: String,
    modifier: Modifier,
    onClick: () -> Unit,
    figure: @Composable RowScope.() -> Unit,
    line: @Composable (Modifier) -> Unit,
) {
    OpenVitalsCard(modifier = modifier, onClick = onClick) {
        Column(modifier = Modifier.padding(Spacing.lg)) {
            CardLabel(title)
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm), content = figure)
            Text(text = caption, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            line(Modifier.fillMaxWidth().padding(top = Spacing.md).height(LineHeight))
        }
    }
}

internal val CardFigureSize = 28.sp
private val LineHeight = 44.dp
private const val LineNights = 7
private const val LineRoom = 0.1f

/** [values] evenly spaced, the lowest near the foot and the highest near the top. */
internal fun nightLine(values: List<Double>): List<LinePoint> {
    val low = values.min()
    val spread = values.max() - low
    return values.mapIndexed { place, value ->
        LinePoint(
            x = if (values.size == 1) 0.5f else place / (values.size - 1f),
            y = if (spread == 0.0) 0.5f else LineRoom + (1 - 2 * LineRoom) * ((value - low) / spread).toFloat(),
        )
    }
}

/** How many of the body's signs are where they usually are, a segment each. */
@Composable
internal fun HealthMonitorCard(monitor: HealthMonitor?, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val noFigures = monitor != null && monitor.standings.all { it.value == null }
    OpenVitalsCard(modifier = modifier.fillMaxWidth(), onClick = onClick) {
        Column(modifier = Modifier.padding(Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                CardLabel(stringResource(R.string.today_monitor_health), Modifier.weight(1f))
                when {
                    monitor == null || noFigures -> Text(stringResource(R.string.today_value_missing), style = MaterialTheme.typography.titleMedium)
                    monitor.judged == 0 -> Text(stringResource(R.string.today_monitor_learning), style = MaterialTheme.typography.titleMedium)
                    monitor.inRange == monitor.judged -> StatusWord(stringResource(R.string.today_monitor_in_range), BrandColors.Good, Icons.Outlined.CheckCircle)
                    else -> StatusWord(stringResource(R.string.today_monitor_attention), BrandColors.Attention, Icons.Outlined.ErrorOutline)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                (monitor?.standings?.map { it.inRange } ?: List(HealthMonitorMetrics.size) { null }).forEach { inRange ->
                    val color = when (inRange) {
                        true -> BrandColors.Good
                        false -> BrandColors.Attention
                        null -> MaterialTheme.colorScheme.surfaceContainerHighest
                    }
                    Box(Modifier.weight(1f).height(SegmentHeight).background(color, CircleShape))
                }
            }
            Text(
                text = when {
                    monitor == null -> stringResource(R.string.today_history_loading)
                    // The usual ranges are known, but the day has nothing to hold against them.
                    noFigures -> stringResource(R.string.today_plan_unknown)
                    monitor.judged == 0 -> stringResource(R.string.today_monitor_learning_body)
                    else -> stringResource(R.string.today_monitor_count, monitor.inRange, monitor.judged)
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private val SegmentHeight = 8.dp

@Composable
private fun StatusWord(text: String, color: Color, icon: ImageVector) {
    Icon(imageVector = icon, contentDescription = null, tint = color.asText(), modifier = Modifier.size(IconSizes.small))
    Text(text = text, style = MaterialTheme.typography.titleMedium, color = color.asText())
}

private val DotSize = 10.dp

@Composable
internal fun Dot(color: Color, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(DotSize)
            .clip(CircleShape)
            .background(color),
    )
}
