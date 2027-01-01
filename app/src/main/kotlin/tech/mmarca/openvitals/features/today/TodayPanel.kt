package tech.mmarca.openvitals.features.today

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.DirectionsWalk
import androidx.compose.material.icons.outlined.Air
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DeviceThermostat
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.EventRepeat
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.FitnessCenter
import androidx.compose.material.icons.outlined.LocalFireDepartment
import androidx.compose.material.icons.outlined.MonitorHeart
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.SelfImprovement
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import tech.mmarca.openvitals.R
import tech.mmarca.openvitals.core.presentation.UnitFormatter
import tech.mmarca.openvitals.domain.daily.BetterWhen
import tech.mmarca.openvitals.domain.daily.DailyMetric
import tech.mmarca.openvitals.domain.daily.DailyMetricGroup
import tech.mmarca.openvitals.domain.daily.MarkLevel
import tech.mmarca.openvitals.domain.daily.MetricStanding
import tech.mmarca.openvitals.domain.daily.StressLevel
import tech.mmarca.openvitals.domain.daily.markBounds
import tech.mmarca.openvitals.domain.daily.stressLevel
import tech.mmarca.openvitals.ui.components.OpenVitalsCard
import tech.mmarca.openvitals.ui.theme.BrandColors
import tech.mmarca.openvitals.ui.theme.IconSizes
import tech.mmarca.openvitals.ui.theme.Spacing
import tech.mmarca.openvitals.ui.theme.asText
import tech.mmarca.openvitals.ui.theme.figureText
import tech.mmarca.openvitals.ui.theme.numberStyle

/** What the panel says of a figure, in a word and a colour; a null colour is a word that judges nothing. */
internal enum class Verdict(@StringRes val labelRes: Int, val color: Color?) {
    EXCELLENT(R.string.today_verdict_excellent, BrandColors.Good),
    NORMAL(R.string.today_verdict_normal, BrandColors.Good),
    WATCH(R.string.today_verdict_watch, BrandColors.Attention),
    POOR(R.string.mark_poor, BrandColors.Low),

    /** More effort or sleep than usual: neither good nor bad on its own. */
    ABOVE(R.string.today_verdict_above, null),

    /** The day is not over, so a low count says nothing yet. */
    IN_PROGRESS(R.string.today_verdict_in_progress, null),
    LEARNING(R.string.today_monitor_learning, null),
    NO_DATA(R.string.today_plan_unknown, null),
}

/**
 * A mark with fixed goals is judged by them, any other figure by the user's
 * usual range. [dayIsOver] is false on today's page, where what adds up
 * through the day is still low.
 */
internal fun MetricStanding.verdict(dayIsOver: Boolean): Verdict {
    val figure = value ?: return Verdict.NO_DATA
    markBounds(metric)?.let { bounds ->
        return when (bounds.levelOf(figure)) {
            MarkLevel.IDEAL -> Verdict.EXCELLENT
            MarkLevel.FAIR -> Verdict.WATCH
            MarkLevel.POOR -> Verdict.POOR
        }
    }
    val usual = typical ?: return Verdict.LEARNING
    val above = figure > usual.endInclusive
    val below = figure < usual.start
    return when {
        !above && !below -> Verdict.NORMAL
        metric.group == DailyMetricGroup.STRAIN -> if (above) Verdict.ABOVE else if (dayIsOver) Verdict.WATCH else Verdict.IN_PROGRESS
        above && metric == DailyMetric.SLEEP_TIME -> Verdict.ABOVE
        metric.betterWhen == BetterWhen.NEITHER -> Verdict.WATCH
        above == (metric.betterWhen == BetterWhen.HIGHER) -> Verdict.EXCELLENT
        else -> Verdict.WATCH
    }
}

/** The figures the user chose and the day's stress, a card each with its verdict. */
@Composable
internal fun PanelSection(
    display: TodayDisplay,
    metrics: Set<DailyMetric>,
    navigation: TodayNavigation,
    unitFormatter: UnitFormatter,
    modifier: Modifier = Modifier,
) {
    val comparison = display.comparison ?: return
    val date = display.day.date
    val dayIsOver = date.isBefore(LocalDate.now())
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        DailyMetric.entries.filter { it in metrics }.forEach { metric ->
            val standing = comparison.standings.getValue(metric)
            val verdict = standing.verdict(dayIsOver)
            VerdictCard(
                icon = metric.icon,
                title = stringResource(metric.labelRes),
                detail = standing.average?.let { stringResource(R.string.today_panel_average, metric.format(it, unitFormatter)) },
                value = standing.value?.let { metric.format(it, unitFormatter) },
                word = stringResource(verdict.labelRes),
                color = verdict.color,
                onClick = { navigation.onOpenMetric(metric, date) },
            )
        }
        display.stress?.latest?.let { latest ->
            val level = stressLevel(latest.score)
            VerdictCard(
                icon = Icons.Outlined.SelfImprovement,
                title = stringResource(R.string.today_panel_stress),
                detail = null,
                value = unitFormatter.decimal(latest.score, 1),
                word = stringResource(level.labelRes),
                color = if (level == StressLevel.LOW) BrandColors.Good else level.color,
                onClick = { navigation.onOpenStress(date) },
            )
        }
    }
}

/** A figure with its name on the left and its verdict under it, the card's end tinted in the verdict's colour. */
@Composable
private fun VerdictCard(
    icon: ImageVector,
    title: String,
    detail: String?,
    value: String?,
    word: String,
    color: Color?,
    onClick: () -> Unit,
) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    OpenVitalsCard(modifier = Modifier.fillMaxWidth(), onClick = onClick) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Brush.horizontalGradient(TintStart to Color.Transparent, 1f to (color?.copy(alpha = TintAlpha) ?: Color.Transparent)))
                .heightIn(min = CardHeight)
                .padding(horizontal = Spacing.lg, vertical = Spacing.md),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = muted, modifier = Modifier.size(MetricIconSize))
            Column(modifier = Modifier.weight(1f)) {
                CardLabel(title)
                detail?.let { Text(text = it, style = MaterialTheme.typography.bodySmall, color = muted) }
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(text = figureText(value ?: stringResource(R.string.today_value_missing)), style = numberStyle(CardFigureSize))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    if (color != null) {
                        Icon(
                            imageVector = if (color == BrandColors.Good) Icons.Outlined.CheckCircle else Icons.Outlined.ErrorOutline,
                            contentDescription = null,
                            tint = color.asText(),
                            modifier = Modifier.size(IconSizes.tiny),
                        )
                    }
                    Text(text = word, style = MaterialTheme.typography.labelMedium, color = color?.asText() ?: muted)
                }
            }
        }
    }
}

private val CardHeight = 72.dp
private val MetricIconSize = 28.dp
private const val TintStart = 0.5f
private const val TintAlpha = 0.16f

private val DailyMetric.icon: ImageVector
    get() = when (this) {
        DailyMetric.SLEEP_SCORE, DailyMetric.RESTORATIVE_SLEEP -> Icons.Outlined.Bedtime
        DailyMetric.SLEEP_TIME, DailyMetric.SLEEP_VS_NEED, DailyMetric.SLEEP_EFFICIENCY -> Icons.Outlined.Schedule
        DailyMetric.SLEEP_CONSISTENCY -> Icons.Outlined.EventRepeat
        DailyMetric.SLEEP_STRESS -> Icons.Outlined.SelfImprovement
        DailyMetric.RECOVERY -> Icons.Outlined.Bolt
        DailyMetric.HRV -> Icons.Outlined.MonitorHeart
        DailyMetric.RESTING_HEART_RATE, DailyMetric.MODERATE_ZONES, DailyMetric.HIGH_ZONES -> Icons.Outlined.FavoriteBorder
        DailyMetric.RESPIRATORY_RATE -> Icons.Outlined.Air
        DailyMetric.OXYGEN_SATURATION -> Icons.Outlined.WaterDrop
        DailyMetric.SKIN_TEMPERATURE -> Icons.Outlined.DeviceThermostat
        DailyMetric.STRAIN -> Icons.Outlined.Speed
        DailyMetric.STRENGTH_TIME -> Icons.Outlined.FitnessCenter
        DailyMetric.STEPS -> Icons.AutoMirrored.Outlined.DirectionsWalk
        DailyMetric.CALORIES -> Icons.Outlined.LocalFireDepartment
    }
