package tech.mmarca.openvitals.features.today

import tech.mmarca.openvitals.ui.components.axisFractionOf
import tech.mmarca.openvitals.core.period.personalEnd
import tech.mmarca.openvitals.core.period.personalStart
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId
import tech.mmarca.openvitals.R
import tech.mmarca.openvitals.core.presentation.UnitFormatter
import tech.mmarca.openvitals.domain.daily.MetricStanding
import tech.mmarca.openvitals.domain.daily.StressDay
import tech.mmarca.openvitals.ui.theme.Spacing
import tech.mmarca.openvitals.ui.theme.asText
import tech.mmarca.openvitals.ui.theme.microLabelStyle
import tech.mmarca.openvitals.ui.theme.numberStyle
import tech.mmarca.openvitals.ui.theme.uppercaseLabel

/** A figure's name, value, arrow and average on one line. */
@Composable
internal fun MetricRow(
    standing: MetricStanding,
    unitFormatter: UnitFormatter,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    description: String? = null,
) {
    val metric = standing.metric
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = Spacing.lg, vertical = Spacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = Spacing.md)) {
            Text(text = stringResource(metric.labelRes).uppercaseLabel(), style = microLabelStyle())
            description?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Column(horizontalAlignment = Alignment.End) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = standing.value?.let { metric.format(it, unitFormatter) }
                        ?: stringResource(R.string.today_value_missing),
                    style = numberStyle(18.sp),
                )
                StandingArrow(standing)
            }
            standing.average?.let {
                Text(
                    text = stringResource(R.string.today_panel_average, metric.format(it, unitFormatter)),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

private val ArrowSlot = 20.dp

/** Always as wide, so the figures of a card line up whether or not they have an arrow. */
@Composable
internal fun StandingArrow(standing: MetricStanding) {
    val change = standing.change
    val description = change?.descriptionRes?.let { stringResource(it) }
    Text(
        text = standing.arrow,
        style = MaterialTheme.typography.labelMedium,
        color = (change?.color ?: MaterialTheme.colorScheme.onSurfaceVariant).asText(),
        modifier = Modifier
            .width(ArrowSlot)
            .padding(start = Spacing.xs)
            .semantics { description?.let { contentDescription = it } },
    )
}

/** The day's stress on a line from the day's start to its end. */
internal fun StressDay.linePoints(date: LocalDate, zone: ZoneId): List<LinePoint> {
    val start = date.personalStart(zone)
    val end = date.personalEnd(zone)
    return points.map {
        LinePoint(
            x = axisFractionOf(start, end, it.time),
            y = shareOf(it),
        )
    }
}
