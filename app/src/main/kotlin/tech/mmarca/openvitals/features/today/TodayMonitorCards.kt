package tech.mmarca.openvitals.features.today

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.format.DateTimeFormatter
import tech.mmarca.openvitals.R
import tech.mmarca.openvitals.core.presentation.UnitFormatter
import tech.mmarca.openvitals.domain.daily.HealthMonitor
import tech.mmarca.openvitals.domain.daily.StressDay
import tech.mmarca.openvitals.domain.daily.stressLevel
import tech.mmarca.openvitals.ui.components.OpenVitalsCard
import tech.mmarca.openvitals.ui.theme.BrandColors
import tech.mmarca.openvitals.ui.theme.IconSizes
import tech.mmarca.openvitals.ui.theme.Spacing
import tech.mmarca.openvitals.ui.theme.asText
import tech.mmarca.openvitals.ui.theme.microLabelStyle
import tech.mmarca.openvitals.ui.theme.numberStyle
import tech.mmarca.openvitals.ui.theme.uppercaseLabel

/** The health and stress monitors, side by side and as tall as each other. */
@Composable
internal fun MonitorCards(
    display: TodayDisplay,
    navigation: TodayNavigation,
    unitFormatter: UnitFormatter,
    timeFormatter: DateTimeFormatter,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(top = Spacing.sm).height(IntrinsicSize.Max),
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        val share = Modifier.weight(1f).fillMaxHeight()
        HealthMonitorCard(display.comparison?.monitor, share) { navigation.onOpenHealthMonitor(display.day.date) }
        StressMonitorCard(display.stress, timeFormatter, unitFormatter, share) { navigation.onOpenStress(display.day.date) }
    }
}

@Composable
private fun HealthMonitorCard(monitor: HealthMonitor?, modifier: Modifier, onClick: () -> Unit) {
    val noFigures = monitor != null && monitor.standings.all { it.value == null }
    MonitorCard(
        title = stringResource(R.string.today_monitor_health),
        caption = when {
            monitor == null -> stringResource(R.string.today_history_loading)
            // The usual ranges are known, but the day has nothing to hold against them.
            noFigures -> stringResource(R.string.today_plan_unknown)
            monitor.judged == 0 -> stringResource(R.string.today_monitor_learning_body)
            else -> stringResource(R.string.today_monitor_count, monitor.inRange, monitor.judged)
        },
        modifier = modifier,
        onClick = onClick,
    ) {
        when {
            monitor == null || noFigures -> Text(stringResource(R.string.today_value_missing), style = MaterialTheme.typography.titleMedium)
            monitor.judged == 0 -> Text(stringResource(R.string.today_monitor_learning), style = MaterialTheme.typography.titleMedium)
            monitor.inRange == monitor.judged -> StatusWord(stringResource(R.string.today_monitor_in_range), BrandColors.Good, Icons.Outlined.CheckCircle)
            else -> StatusWord(stringResource(R.string.today_monitor_attention), BrandColors.Attention, Icons.Outlined.ErrorOutline)
        }
    }
}

@Composable
private fun StressMonitorCard(stress: StressDay?, timeFormatter: DateTimeFormatter, unitFormatter: UnitFormatter, modifier: Modifier, onClick: () -> Unit) {
    val latest = stress?.latest
    MonitorCard(
        title = stringResource(R.string.today_monitor_stress),
        caption = latest?.let { stringResource(R.string.today_stress_updated, it.time.localTime(timeFormatter)) }
            ?: stringResource(R.string.today_stress_missing),
        modifier = modifier,
        onClick = onClick,
    ) {
        if (latest == null) {
            Text(text = stringResource(R.string.today_value_missing), style = MaterialTheme.typography.titleMedium)
        } else {
            val level = stressLevel(latest.score)
            Text(text = unitFormatter.decimal(latest.score, 1), style = numberStyle(18.sp))
            Text(text = stringResource(level.labelRes), style = MaterialTheme.typography.titleMedium, color = level.color.asText())
        }
    }
}

@Composable
private fun StatusWord(text: String, color: Color, icon: ImageVector) {
    Icon(imageVector = icon, contentDescription = null, tint = color.asText(), modifier = Modifier.size(IconSizes.small))
    Text(text = text, style = MaterialTheme.typography.titleMedium, color = color.asText())
}

@Composable
private fun MonitorCard(title: String, caption: String, modifier: Modifier, onClick: () -> Unit, status: @Composable RowScope.() -> Unit) {
    OpenVitalsCard(modifier = modifier, onClick = onClick) {
        Column(modifier = Modifier.fillMaxHeight().padding(Spacing.md)) {
            Text(text = title.uppercaseLabel(), style = microLabelStyle())
            // A title on two lines beside one on a single line: what is under them still lines up.
            Spacer(Modifier.weight(1f).heightIn(min = Spacing.md))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.xs), content = status)
            Text(
                text = caption,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = Spacing.xs),
            )
        }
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
