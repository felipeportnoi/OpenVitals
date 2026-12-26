package tech.mmarca.openvitals.features.today

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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
import tech.mmarca.openvitals.ui.theme.Spacing
import tech.mmarca.openvitals.ui.theme.asText
import tech.mmarca.openvitals.ui.theme.microLabelStyle
import tech.mmarca.openvitals.ui.theme.numberStyle
import tech.mmarca.openvitals.ui.theme.uppercaseLabel

/** The health and stress monitors side by side. */
@Composable
internal fun MonitorsRow(
    display: TodayDisplay,
    navigation: TodayNavigation,
    unitFormatter: UnitFormatter,
    timeFormatter: DateTimeFormatter,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        HealthMonitorCard(
            monitor = display.comparison?.monitor,
            onClick = { navigation.onOpenHealthMonitor(display.day.date) },
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
        )
        StressMonitorCard(
            stress = display.stress,
            timeFormatter = timeFormatter,
            unitFormatter = unitFormatter,
            onClick = { navigation.onOpenStress(display.day.date) },
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
        )
    }
}

@Composable
private fun HealthMonitorCard(monitor: HealthMonitor?, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val (headline, color) = when {
        monitor == null -> stringResource(R.string.today_value_missing) to MaterialTheme.colorScheme.outline
        monitor.judged == 0 -> stringResource(R.string.today_monitor_learning) to MaterialTheme.colorScheme.outline
        monitor.inRange == monitor.judged -> stringResource(R.string.today_monitor_in_range) to BrandColors.Good
        else -> stringResource(R.string.today_monitor_attention) to BrandColors.Attention
    }
    MonitorCard(
        title = stringResource(R.string.today_monitor_health),
        caption = when {
            monitor == null -> stringResource(R.string.today_history_loading)
            monitor.judged == 0 -> stringResource(R.string.today_monitor_learning_body)
            else -> stringResource(R.string.today_monitor_count, monitor.inRange, monitor.judged)
        },
        onClick = onClick,
        modifier = modifier,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Dot(color)
            Text(
                text = headline,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(start = Spacing.sm),
            )
        }
    }
}

@Composable
private fun StressMonitorCard(
    stress: StressDay?,
    timeFormatter: DateTimeFormatter,
    unitFormatter: UnitFormatter,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val latest = stress?.latest
    MonitorCard(
        title = stringResource(R.string.today_monitor_stress),
        caption = latest?.let { stringResource(R.string.today_stress_updated, it.time.localTime(timeFormatter)) }
            ?: stringResource(R.string.today_stress_missing),
        onClick = onClick,
        modifier = modifier,
    ) {
        if (latest == null) {
            Text(text = stringResource(R.string.today_value_missing), style = numberStyle(22.sp))
        } else {
            val level = stressLevel(latest.score)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(text = unitFormatter.decimal(latest.score, 1), style = numberStyle(22.sp))
                Text(
                    text = stringResource(level.labelRes),
                    style = MaterialTheme.typography.labelLarge,
                    color = level.color.asText(),
                    modifier = Modifier.padding(start = Spacing.sm),
                )
            }
        }
    }
}

@Composable
private fun MonitorCard(
    title: String,
    caption: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    headline: @Composable () -> Unit,
) {
    OpenVitalsCard(modifier = modifier, onClick = onClick) {
        Column(modifier = Modifier.padding(Spacing.md), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            Text(
                text = title.uppercaseLabel(),
                style = microLabelStyle(10.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            headline()
            Text(
                text = caption,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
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
