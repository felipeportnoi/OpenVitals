package tech.mmarca.openvitals.features.today

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.format.DateTimeFormatter
import tech.mmarca.openvitals.R
import tech.mmarca.openvitals.core.presentation.UnitFormatter
import tech.mmarca.openvitals.domain.daily.HealthMonitor
import tech.mmarca.openvitals.domain.daily.StressDay
import tech.mmarca.openvitals.domain.daily.stressLevel
import tech.mmarca.openvitals.ui.theme.BrandColors
import tech.mmarca.openvitals.ui.theme.Spacing
import tech.mmarca.openvitals.ui.theme.numberStyle

/** The health and stress monitors, a line each. */
@Composable
internal fun MonitorRows(
    display: TodayDisplay,
    navigation: TodayNavigation,
    unitFormatter: UnitFormatter,
    timeFormatter: DateTimeFormatter,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth().padding(top = Spacing.md)) {
        HealthMonitorRow(display.comparison?.monitor, onClick = { navigation.onOpenHealthMonitor(display.day.date) })
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        StressMonitorRow(display.stress, timeFormatter, unitFormatter, onClick = { navigation.onOpenStress(display.day.date) })
    }
}

@Composable
private fun HealthMonitorRow(monitor: HealthMonitor?, onClick: () -> Unit) {
    val noFigures = monitor != null && monitor.standings.all { it.value == null }
    MonitorRow(
        title = stringResource(R.string.today_monitor_health),
        caption = when {
            monitor == null -> stringResource(R.string.today_history_loading)
            // The usual ranges are known, but the day has nothing to hold against them.
            noFigures -> stringResource(R.string.today_plan_unknown)
            monitor.judged == 0 -> stringResource(R.string.today_monitor_learning_body)
            else -> stringResource(R.string.today_monitor_count, monitor.inRange, monitor.judged)
        },
        onClick = onClick,
    ) {
        when {
            monitor == null || noFigures -> Text(stringResource(R.string.today_value_missing), style = MaterialTheme.typography.titleMedium)
            monitor.judged == 0 -> Text(stringResource(R.string.today_monitor_learning), style = MaterialTheme.typography.titleMedium)
            monitor.inRange == monitor.judged -> StatusWord(stringResource(R.string.today_monitor_in_range), BrandColors.Good)
            else -> StatusWord(stringResource(R.string.today_monitor_attention), BrandColors.Attention)
        }
    }
}

@Composable
private fun StressMonitorRow(stress: StressDay?, timeFormatter: DateTimeFormatter, unitFormatter: UnitFormatter, onClick: () -> Unit) {
    val latest = stress?.latest
    MonitorRow(
        title = stringResource(R.string.today_monitor_stress),
        caption = latest?.let { stringResource(R.string.today_stress_updated, it.time.localTime(timeFormatter)) }
            ?: stringResource(R.string.today_stress_missing),
        onClick = onClick,
    ) {
        if (latest == null) {
            Text(text = stringResource(R.string.today_value_missing), style = MaterialTheme.typography.titleMedium)
        } else {
            val level = stressLevel(latest.score)
            StatusWord(stringResource(level.labelRes), level.color)
            Text(text = unitFormatter.decimal(latest.score, 1), style = numberStyle(16.sp))
        }
    }
}

@Composable
private fun StatusWord(text: String, color: Color) {
    Dot(color)
    Text(text = text, style = MaterialTheme.typography.titleMedium)
}

@Composable
private fun MonitorRow(title: String, caption: String, onClick: () -> Unit, status: @Composable RowScope.() -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = Spacing.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.bodyLarge)
            Text(text = caption, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        status()
        ForwardChevron()
    }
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
