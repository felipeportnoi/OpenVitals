package tech.mmarca.openvitals.features.today

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToInt
import tech.mmarca.openvitals.R
import tech.mmarca.openvitals.core.presentation.UnitFormatter
import tech.mmarca.openvitals.domain.daily.DailyMetric
import tech.mmarca.openvitals.domain.daily.DayPlan
import tech.mmarca.openvitals.domain.daily.MaxStress
import tech.mmarca.openvitals.domain.daily.MetricStanding
import tech.mmarca.openvitals.domain.daily.PlanGoal
import tech.mmarca.openvitals.domain.daily.PlanGoalKind
import tech.mmarca.openvitals.domain.daily.StressDay
import tech.mmarca.openvitals.domain.daily.stressLevel
import tech.mmarca.openvitals.ui.components.OpenVitalsCard
import tech.mmarca.openvitals.ui.theme.BrandColors
import tech.mmarca.openvitals.ui.theme.IconSizes
import tech.mmarca.openvitals.ui.theme.Spacing
import tech.mmarca.openvitals.ui.theme.asText
import tech.mmarca.openvitals.ui.theme.numberStyle

/** The goals followed from the day's own records. */
@Composable
internal fun PlanCard(
    plan: DayPlan,
    unitFormatter: UnitFormatter,
    onOpenGoal: (PlanGoalKind) -> Unit,
    modifier: Modifier = Modifier,
) {
    OpenVitalsCard(modifier = modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(vertical = Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            Row(
                modifier = Modifier.padding(horizontal = Spacing.lg),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CardLabel(stringResource(R.string.today_plan_title), Modifier.weight(1f))
                CardLabel(stringResource(R.string.today_plan_percent, plan.percent))
            }
            LinearProgressIndicator(
                progress = { plan.percent / 100f },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Spacing.lg)
                    .height(ProgressHeight),
                color = BrandColors.Good,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                gapSize = Dp.Hairline,
                drawStopIndicator = {},
            )
            plan.goals.forEach { goal -> GoalRow(goal, unitFormatter, onClick = { onOpenGoal(goal.kind) }) }
        }
    }
}

@Composable
private fun GoalRow(goal: PlanGoal, unitFormatter: UnitFormatter, onClick: () -> Unit) {
    val minutes = { value: Double -> unitFormatter.duration(Duration.ofMinutes(value.toLong()).toMillis()) }
    val title = when (goal.kind) {
        PlanGoalKind.SLEEP -> stringResource(R.string.today_plan_sleep, minutes(goal.target))
        PlanGoalKind.HIGH_ZONES -> stringResource(R.string.today_plan_zones, goal.target.roundToInt())
        PlanGoalKind.STEPS -> stringResource(R.string.today_plan_steps, unitFormatter.count(goal.target.roundToInt()))
        PlanGoalKind.NO_NIGHT_SCREEN -> stringResource(R.string.today_plan_screen)
    }
    val value = goal.value
    val status = when {
        value == null -> stringResource(R.string.today_plan_unknown)
        goal.kind == PlanGoalKind.NO_NIGHT_SCREEN ->
            stringResource(if (goal.done) R.string.today_plan_done else R.string.today_plan_missed)
        goal.kind == PlanGoalKind.STEPS -> stringResource(
            R.string.today_plan_progress,
            unitFormatter.count(value.roundToInt()),
            unitFormatter.count(goal.target.roundToInt()),
        )
        else -> stringResource(R.string.today_plan_progress, minutes(value), minutes(goal.target))
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = Spacing.lg, vertical = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = if (goal.done) Icons.Outlined.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
            contentDescription = null,
            tint = if (goal.done) BrandColors.Good else MaterialTheme.colorScheme.outline,
            modifier = Modifier.size(IconSizes.medium),
        )
        Column(modifier = Modifier.padding(start = Spacing.md)) {
            Text(text = title, style = MaterialTheme.typography.bodyMedium)
            Text(
                text = status,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** The figures the user chose, each beside its own average, and the day's stress line. */
@Composable
internal fun PanelCard(
    display: TodayDisplay,
    metrics: Set<DailyMetric>,
    navigation: TodayNavigation,
    unitFormatter: UnitFormatter,
    modifier: Modifier = Modifier,
) {
    val comparison = display.comparison ?: return
    OpenVitalsCard(modifier = modifier.fillMaxWidth()) {
        Column {
            DailyMetric.entries.filter { it in metrics }.forEach { metric ->
                MetricRow(
                    standing = comparison.standings.getValue(metric),
                    unitFormatter = unitFormatter,
                    onClick = { navigation.onOpenMetric(metric, display.day.date) },
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
            display.stress?.let { stress ->
                StressRow(
                    stress = stress,
                    date = display.day.date,
                    unitFormatter = unitFormatter,
                    onClick = { navigation.onOpenStress(display.day.date) },
                )
            }
        }
    }
}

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
            Text(text = stringResource(metric.labelRes), style = MaterialTheme.typography.titleSmall)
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
private val StressLineHeight = 72.dp
private val ProgressHeight = 6.dp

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

@Composable
private fun StressRow(stress: StressDay, date: LocalDate, unitFormatter: UnitFormatter, onClick: () -> Unit) {
    val latest = stress.latest ?: return
    val level = stressLevel(latest.score)
    val points = remember(stress, date) { stress.linePoints(date, ZoneId.systemDefault()) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(Spacing.lg),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(R.string.today_panel_stress),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.weight(1f),
            )
            Text(text = unitFormatter.decimal(latest.score, 1), style = numberStyle(18.sp))
            Text(
                text = stringResource(level.labelRes),
                style = MaterialTheme.typography.labelMedium,
                color = level.color.asText(),
                modifier = Modifier.padding(start = Spacing.sm),
            )
        }
        DayLineChart(
            points = points,
            color = BrandColors.Sleep,
            gridlines = listOf(0f, 1f / 3f, 2f / 3f, 1f),
            gridColor = MaterialTheme.colorScheme.outlineVariant,
            description = stringResource(R.string.monitor_stress_line),
            modifier = Modifier
                .fillMaxWidth()
                .height(StressLineHeight),
        )
    }
}

private const val SecondsPerDay = 86_400f

/** The day's stress on a midnight-to-midnight line. */
internal fun StressDay.linePoints(date: LocalDate, zone: ZoneId): List<LinePoint> {
    val start = date.atStartOfDay(zone).toInstant()
    return points.map {
        LinePoint(
            x = (Duration.between(start, it.time).seconds / SecondsPerDay).coerceIn(0f, 1f),
            y = (it.score / MaxStress).toFloat(),
        )
    }
}

/** Which figures the panel lists. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PanelMetricsSheet(
    selected: Set<DailyMetric>,
    onChange: (Set<DailyMetric>) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Text(
            text = stringResource(R.string.today_panel_customize_body),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(horizontal = Spacing.xxl, vertical = Spacing.sm),
        )
        LazyColumn(modifier = Modifier.navigationBarsPadding()) {
            items(DailyMetric.entries) { metric ->
                val isSelected = metric in selected
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .toggleable(value = isSelected, role = Role.Checkbox) { checked ->
                            onChange(if (checked) selected + metric else selected - metric)
                        }
                        .padding(horizontal = Spacing.xxl, vertical = Spacing.md),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(metric.labelRes),
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.weight(1f),
                    )
                    Checkbox(checked = isSelected, onCheckedChange = null)
                }
            }
        }
    }
}
