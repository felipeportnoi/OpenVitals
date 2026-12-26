package tech.mmarca.openvitals.features.rings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.Duration
import tech.mmarca.openvitals.R
import tech.mmarca.openvitals.core.presentation.DateTimeFormatterProvider
import tech.mmarca.openvitals.core.presentation.UnitFormatter
import tech.mmarca.openvitals.domain.daily.DailyMetric
import tech.mmarca.openvitals.domain.daily.DailySleepSummary
import tech.mmarca.openvitals.domain.daily.MarkLevel
import tech.mmarca.openvitals.domain.daily.markBounds
import tech.mmarca.openvitals.features.today.Dot
import tech.mmarca.openvitals.features.today.SectionHeading
import tech.mmarca.openvitals.features.today.format
import tech.mmarca.openvitals.features.today.labelRes
import tech.mmarca.openvitals.ui.components.OpenVitalsCard
import tech.mmarca.openvitals.ui.theme.BrandColors
import tech.mmarca.openvitals.ui.theme.Spacing
import tech.mmarca.openvitals.ui.theme.numberStyle

/** The parts of the sleep mark, heaviest first. */
private val MarkParts = listOf(
    DailyMetric.SLEEP_VS_NEED,
    DailyMetric.SLEEP_CONSISTENCY,
    DailyMetric.SLEEP_EFFICIENCY,
    DailyMetric.SLEEP_STRESS,
)

private val WeekMetrics = listOf(
    DailyMetric.SLEEP_SCORE,
    DailyMetric.SLEEP_TIME,
    DailyMetric.RESTORATIVE_SLEEP,
    DailyMetric.SLEEP_CONSISTENCY,
)

/** A night in full: its mark, what went into it, how it went, and the week. */
@Composable
fun SleepRingScreen(viewModel: DayDetailViewModel, unitFormatter: UnitFormatter, navigation: RingsNavigation) {
    DayDetailScaffold(viewModel) { display -> sleepRing(display, unitFormatter, navigation) }
}

internal fun LazyListScope.sleepRing(
    display: DayDetailDisplay,
    unitFormatter: UnitFormatter,
    navigation: RingsNavigation,
) {
    val date = display.day.date
    val sleep = display.today.sleep
    val score = display.day.sleepScore
    item(key = "ring") {
        BigRing(
            value = score?.let { stringResource(R.string.today_percent_value, it) }
                ?: stringResource(R.string.today_value_missing),
            label = stringResource(DailyMetric.SLEEP_SCORE.labelRes),
            fraction = (score ?: 0) / 100f,
            color = BrandColors.Sleep,
            question = R.string.ring_what_is_sleep,
            info = DailyMetric.SLEEP_SCORE.info,
        )
    }
    if (sleep == null) {
        item(key = "noNight") { InsightBox(stringResource(R.string.ring_no_night), Gutter) }
    } else {
        item(key = "hint") {
            SmallNote(stringResource(R.string.ring_items_hint), Gutter.fillMaxWidth())
        }
        item(key = "marks") {
            MarksCard(display, unitFormatter, onOpen = { navigation.onOpenTrend(it, date) })
        }
        item(key = "insight") { InsightBox(sleepInsight(sleep, score ?: 0, unitFormatter), Gutter) }
        item(key = "nightHeading") { SectionHeading(stringResource(R.string.ring_last_night), Gutter) }
        nightItems(display, sleep, unitFormatter, navigation)
    }
    weeklyTrends(WeekMetrics, display, unitFormatter, navigation)
    item(key = "all") { AllDataButton(onClick = { navigation.onOpenAllData(DailyMetric.SLEEP_SCORE, date) }) }
}

private fun LazyListScope.nightItems(
    display: DayDetailDisplay,
    sleep: DailySleepSummary,
    unitFormatter: UnitFormatter,
    navigation: RingsNavigation,
) {
    val date = display.day.date
    val night = display.night
    if (night != null) {
        item(key = "night") {
            val timeFormatter = remember { DateTimeFormatterProvider().shortTime() }
            NightCard(night, sleep, unitFormatter, timeFormatter)
        }
    }
    item(key = "need") {
        NeedCard(sleep, unitFormatter, onOpenTrend = { navigation.onOpenTrend(DailyMetric.SLEEP_VS_NEED, date) })
    }
    if (display.nights.size > 1) {
        item(key = "consistency") {
            ConsistencyCard(
                nights = display.nights,
                percent = sleep.consistencyPercent,
                onOpenTrend = { navigation.onOpenTrend(DailyMetric.SLEEP_CONSISTENCY, date) },
            )
        }
    }
    if (night != null && night.segments.isNotEmpty()) {
        item(key = "efficiency") {
            EfficiencyCard(
                night = night,
                sleep = sleep,
                percent = display.day.metrics[DailyMetric.SLEEP_EFFICIENCY],
                unitFormatter = unitFormatter,
                onOpenTrend = { navigation.onOpenTrend(DailyMetric.SLEEP_EFFICIENCY, date) },
            )
        }
    }
    val stress = display.day.sleepStress
    if (night != null && stress != null) {
        item(key = "sleepStress") {
            SleepStressCard(
                night = night,
                stress = stress,
                unitFormatter = unitFormatter,
                onOpenTrend = { navigation.onOpenTrend(DailyMetric.SLEEP_STRESS, date) },
            )
        }
    }
}

@Composable
private fun sleepInsight(sleep: DailySleepSummary, score: Int, unitFormatter: UnitFormatter): String {
    val level = markBounds(DailyMetric.SLEEP_SCORE)?.levelOf(score.toDouble())
    val missing = sleep.need.total.minus(sleep.asleep)
    return when {
        level == MarkLevel.IDEAL -> stringResource(R.string.ring_insight_sleep_ideal)
        missing > Duration.ofMinutes(MissingWorthNaming) -> stringResource(
            if (level == MarkLevel.FAIR) R.string.ring_insight_sleep_fair_short else R.string.ring_insight_sleep_poor,
            unitFormatter.duration(missing.toMillis()),
        )
        level == MarkLevel.FAIR -> stringResource(R.string.ring_insight_sleep_fair)
        else -> stringResource(R.string.ring_insight_sleep_poor_quality)
    }
}

/** Fewer minutes short than this are not what kept a night from being ideal. */
private const val MissingWorthNaming = 30L

/** The four parts of the mark, each with a stripe for how good it was. */
@Composable
private fun MarksCard(display: DayDetailDisplay, unitFormatter: UnitFormatter, onOpen: (DailyMetric) -> Unit) {
    OpenVitalsCard(modifier = Gutter.fillMaxWidth()) {
        Column {
            MarkParts.forEach { metric ->
                MarkRow(metric, display.day.metrics[metric], unitFormatter, onClick = { onOpen(metric) })
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(Spacing.md),
                horizontalArrangement = Arrangement.spacedBy(Spacing.lg, Alignment.CenterHorizontally),
            ) {
                MarkLevel.entries.forEach { level ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Stripe(level.color, width = 12)
                        SmallNote(stringResource(level.labelRes), Modifier.padding(start = Spacing.xs))
                    }
                }
            }
        }
    }
}

@Composable
private fun MarkRow(metric: DailyMetric, value: Double?, unitFormatter: UnitFormatter, onClick: () -> Unit) {
    val level = value?.let { markBounds(metric)?.levelOf(it) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = Spacing.lg, vertical = Spacing.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = stringResource(metric.labelRes), style = MaterialTheme.typography.titleSmall)
            SmallNote(stringResource(metric.info.what))
        }
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            Text(
                text = value?.let { metric.format(it, unitFormatter) } ?: stringResource(R.string.today_value_missing),
                style = numberStyle(18.sp),
                textAlign = TextAlign.End,
            )
            if (level != null) {
                Stripe(level.color, width = 28)
            }
        }
    }
}

@Composable
private fun Stripe(color: Color, width: Int) {
    Box(
        Modifier
            .width(width.dp)
            .height(Spacing.xs)
            .clip(CircleShape)
            .background(color),
    )
}

internal val MarkLevel.color: Color
    get() = when (this) {
        MarkLevel.IDEAL -> BrandColors.Good
        MarkLevel.FAIR -> BrandColors.Sleep
        MarkLevel.POOR -> BrandColors.Attention
    }

internal val MarkLevel.labelRes: Int
    get() = when (this) {
        MarkLevel.IDEAL -> R.string.mark_ideal
        MarkLevel.FAIR -> R.string.mark_fair
        MarkLevel.POOR -> R.string.mark_poor
    }

/** A coloured dot, what it stands for, and its figure at the end. */
@Composable
internal fun LegendRow(color: Color, name: String, value: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Dot(color)
        Text(
            text = name,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier
                .weight(1f)
                .padding(start = Spacing.sm),
        )
        Text(text = value, style = numberStyle(14.sp))
    }
}
