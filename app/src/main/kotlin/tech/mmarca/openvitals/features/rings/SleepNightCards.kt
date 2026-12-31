package tech.mmarca.openvitals.features.rings

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.Duration
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt
import tech.mmarca.openvitals.R
import tech.mmarca.openvitals.core.presentation.UnitFormatter
import tech.mmarca.openvitals.domain.daily.DailyMetric
import tech.mmarca.openvitals.domain.daily.DailySleepSummary
import tech.mmarca.openvitals.domain.daily.SleepStress
import tech.mmarca.openvitals.domain.daily.StressLevel
import tech.mmarca.openvitals.features.today.DayLineChart
import tech.mmarca.openvitals.features.today.color
import tech.mmarca.openvitals.features.today.format
import tech.mmarca.openvitals.features.today.labelRes
import tech.mmarca.openvitals.features.today.localTime
import tech.mmarca.openvitals.ui.theme.BrandColors
import tech.mmarca.openvitals.ui.theme.Spacing
import tech.mmarca.openvitals.ui.theme.Strokes
import tech.mmarca.openvitals.ui.theme.asText
import tech.mmarca.openvitals.ui.theme.figureText
import tech.mmarca.openvitals.ui.theme.microLabelStyle
import tech.mmarca.openvitals.ui.theme.numberStyle

private val BarHeight = 10.dp
private val HeartRateHeight = 110.dp
private val NightsHeight = 150.dp
private val StressHeight = 90.dp
private val AxisWidth = 34.dp

/** The share of the night a full stage bar stands for, so the usual shares are easy to tell apart. */
private const val StageBarPercent = 65f

/** The night's heart rate and its stages against what adults usually have. */
@Composable
internal fun NightCard(
    night: NightDetail,
    sleep: DailySleepSummary,
    unitFormatter: UnitFormatter,
    timeFormatter: DateTimeFormatter,
) {
    val minutes = { value: Int -> unitFormatter.duration(Duration.ofMinutes(value.toLong()).toMillis()) }
    ExplainedCard(stringResource(R.string.ring_asleep), DailyMetric.RESTORATIVE_SLEEP) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                text = figureText(unitFormatter.duration(sleep.asleep.toMillis())),
                style = numberStyle(26.sp),
                modifier = Modifier.weight(1f),
            )
            SmallNote(stringResource(R.string.ring_time_in_bed, unitFormatter.duration(sleep.inBed.toMillis())))
        }
        night.heartRateRange?.let { range ->
            Row {
                SmallNote(stringResource(R.string.ring_night_heart_rate), Modifier.weight(1f))
                SmallNote(stringResource(R.string.ring_heart_rate_range, range.start.roundToInt(), range.endInclusive.roundToInt()))
            }
            val description = stringResource(R.string.ring_night_heart_rate)
            DayLineChart(
                points = night.heartRate,
                color = BrandColors.Sleep,
                description = description,
                gridlines = listOf(0f, 0.5f, 1f),
                gridColor = MaterialTheme.colorScheme.outlineVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(HeartRateHeight),
            )
            NightEnds(sleep, timeFormatter)
        }
        night.stages.forEach { StageBar(it, minutes(it.minutes)) }
        sleep.stages?.let { stages ->
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            LegendRow(
                color = BrandColors.DeepSleep,
                name = stringResource(DailyMetric.RESTORATIVE_SLEEP.labelRes),
                value = minutes(stages.deepMinutes + stages.remMinutes),
            )
        }
    }
}

@Composable
private fun NightEnds(sleep: DailySleepSummary, timeFormatter: DateTimeFormatter) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        SmallNote(sleep.bedtime.localTime(timeFormatter))
        SmallNote(sleep.wakeTime.localTime(timeFormatter))
    }
}

private val NightStage.color: Color
    get() = when (this) {
        NightStage.AWAKE -> BrandColors.AwakeSleep
        NightStage.LIGHT -> BrandColors.LightSleep
        NightStage.DEEP -> BrandColors.DeepSleep
        NightStage.REM -> BrandColors.RemSleep
    }

private val NightStage.labelRes: Int
    get() = when (this) {
        NightStage.AWAKE -> R.string.today_stage_awake
        NightStage.LIGHT -> R.string.today_stage_light
        NightStage.DEEP -> R.string.today_stage_deep
        NightStage.REM -> R.string.today_stage_rem
    }

@Composable
private fun StageBar(share: StageShare, time: String) {
    val typical = share.stage.typicalPercent
    val isAwake = share.stage == NightStage.AWAKE
    val (standing, standingColor) = when {
        share.percent < typical.first ->
            R.string.ring_stage_below to if (isAwake) BrandColors.Good else BrandColors.Attention
        share.percent > typical.last ->
            R.string.ring_stage_above to if (isAwake) BrandColors.Attention else BrandColors.Sleep
        else -> R.string.ring_stage_inside to BrandColors.Good
    }
    val track = MaterialTheme.colorScheme.surfaceContainerHighest
    val band = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(text = stringResource(share.stage.labelRes), style = MaterialTheme.typography.titleSmall)
            Text(
                text = stringResource(R.string.today_percent_value, share.percent),
                style = MaterialTheme.typography.titleSmall,
                color = share.stage.color.asText(),
                modifier = Modifier
                    .weight(1f)
                    .padding(start = Spacing.sm),
            )
            Text(text = time, style = numberStyle(15.sp))
        }
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(BarHeight),
        ) {
            fun x(percent: Int) = size.width * (percent / StageBarPercent).coerceAtMost(1f)
            val round = CornerRadius(size.height / 2f)
            drawRoundRect(track, cornerRadius = round)
            // The usual range, hatched, stays readable where the bar does not reach it.
            var hatch = x(typical.first)
            while (hatch < x(typical.last)) {
                drawLine(band, Offset(hatch, 0f), Offset(hatch, size.height), Strokes.line.toPx())
                hatch += Spacing.xs.toPx()
            }
            drawRoundRect(share.stage.color, size = Size(x(share.percent), size.height), cornerRadius = round)
        }
        Row {
            SmallNote(stringResource(R.string.ring_stage_typical, typical.first, typical.last), Modifier.weight(1f))
            Text(
                text = stringResource(standing),
                style = MaterialTheme.typography.bodySmall,
                color = standingColor.asText(),
            )
        }
    }
}

/** Hours slept over the night's need, and what the need is made of. */
@Composable
internal fun NeedCard(sleep: DailySleepSummary, unitFormatter: UnitFormatter, onOpenTrend: () -> Unit) {
    val need = sleep.need
    val longest = maxOf(need.total, sleep.asleep, Duration.ofMinutes(1)).toMillis().toFloat()
    val share = { part: Duration -> part.toMillis() / longest }
    val neutral = MaterialTheme.colorScheme.outline
    ExplainedCard(stringResource(DailyMetric.SLEEP_VS_NEED.labelRes), DailyMetric.SLEEP_VS_NEED, onOpenTrend) {
        Text(
            text = figureText(DailyMetric.SLEEP_VS_NEED.format(sleep.performance * 100.0, unitFormatter)),
            style = numberStyle(26.sp),
        )
        BarLine(
            name = stringResource(R.string.ring_asleep),
            value = unitFormatter.duration(sleep.asleep.toMillis()),
            parts = listOf(share(sleep.asleep) to BrandColors.Sleep),
        )
        BarLine(
            name = stringResource(R.string.ring_need),
            value = unitFormatter.duration(need.total.toMillis()),
            parts = listOf(
                share(need.baseline) to neutral,
                share(need.strainExtra) to BrandColors.Strain,
                share(need.debtExtra) to BrandColors.AwakeSleep,
            ),
        )
        LegendRow(neutral, stringResource(R.string.ring_need_baseline), unitFormatter.duration(need.baseline.toMillis()))
        LegendRow(
            BrandColors.Strain,
            stringResource(R.string.ring_need_strain),
            unitFormatter.duration(need.strainExtra.toMillis()),
        )
        LegendRow(
            BrandColors.AwakeSleep,
            stringResource(R.string.ring_need_debt),
            unitFormatter.duration(need.debtExtra.toMillis()),
        )
    }
}

/** A name and figure over a bar in [parts], each a share of the full width. */
@Composable
internal fun BarLine(name: String, value: String, parts: List<Pair<Float, Color>>) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(text = name, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
            Text(text = value, style = numberStyle(14.sp))
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(BarHeight)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHighest),
        ) {
            val rest = 1f - parts.sumOf { it.first.toDouble() }.toFloat()
            parts.filter { it.first > 0f }.forEach { (share, color) ->
                Box(
                    Modifier
                        .weight(share)
                        .fillMaxHeight()
                        .background(color),
                )
            }
            if (rest > 0.001f) Box(Modifier.weight(rest))
        }
    }
}

/** The last nights side by side: how closely the ends line up is what the mark reads. */
@Composable
internal fun ConsistencyCard(nights: List<NightSpan>, percent: Int?, onOpenTrend: () -> Unit) {
    ExplainedCard(
        stringResource(DailyMetric.SLEEP_CONSISTENCY.labelRes),
        DailyMetric.SLEEP_CONSISTENCY,
        onOpenTrend,
    ) {
        Text(
            text = figureText(
                percent?.let { stringResource(R.string.today_percent_value, it) }
                    ?: stringResource(R.string.today_sleep_consistency_missing),
            ),
            style = numberStyle(26.sp),
        )
        val measurer = rememberTextMeasurer()
        val labelStyle = microLabelStyle(10.sp).copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
        val grid = MaterialTheme.colorScheme.outlineVariant
        val earlier = MaterialTheme.colorScheme.outline
        val description = stringResource(R.string.ring_consistency_chart)
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(NightsHeight)
                .semantics { contentDescription = description },
        ) {
            val left = AxisWidth.toPx()
            val bottom = size.height - Spacing.xl.toPx()
            val from = nights.minOf { it.bedtime } / 60 * 60
            val to = (nights.maxOf { maxOf(it.wakeTime, it.bedtime) } + 59) / 60 * 60
            fun y(minutes: Int) = bottom * (minutes - from) / (to - from).coerceAtLeast(60).toFloat()
            // Three marks at most.
            val step = (((to - from) / 60 + 1) / 2).coerceAtLeast(1) * 60
            (from..to step step).forEach { minutes ->
                drawLine(grid, Offset(left, y(minutes)), Offset(size.width, y(minutes)), Strokes.hairline.toPx())
                val label = measurer.measure("%dh".format((minutes / 60 + 12) % 24), labelStyle)
                val top = (y(minutes) - label.size.height / 2f).coerceIn(0f, bottom - label.size.height / 2f)
                drawText(label, topLeft = Offset(0f, top))
            }
            val slot = (size.width - left) / nights.size
            val width = minOf(slot * 0.5f, Spacing.lg.toPx())
            nights.forEachIndexed { index, night ->
                val center = left + slot * (index + 0.5f)
                drawRoundRect(
                    color = if (index == nights.lastIndex) BrandColors.Sleep else earlier,
                    topLeft = Offset(center - width / 2f, y(night.bedtime)),
                    size = Size(width, (y(night.wakeTime) - y(night.bedtime)).coerceAtLeast(Strokes.line.toPx())),
                    cornerRadius = CornerRadius(Spacing.xs.toPx()),
                )
                val name = measurer.measure(
                    night.date.dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, Locale.getDefault()).trimEnd('.'),
                    labelStyle,
                )
                drawText(name, topLeft = Offset(center - name.size.width / 2f, bottom + Spacing.xs.toPx()))
            }
        }
    }
}

/** Where in the night the user was awake, and how often. */
@Composable
internal fun EfficiencyCard(
    night: NightDetail,
    sleep: DailySleepSummary,
    percent: Double?,
    unitFormatter: UnitFormatter,
    onOpenTrend: () -> Unit,
) {
    ExplainedCard(stringResource(DailyMetric.SLEEP_EFFICIENCY.labelRes), DailyMetric.SLEEP_EFFICIENCY, onOpenTrend) {
        Text(
            text = figureText(
                percent?.let { DailyMetric.SLEEP_EFFICIENCY.format(it, unitFormatter) }
                    ?: stringResource(R.string.today_value_missing),
            ),
            style = numberStyle(26.sp),
        )
        SegmentLine(
            name = stringResource(R.string.ring_asleep_short),
            value = unitFormatter.duration(sleep.asleep.toMillis()),
            segments = night.segments.filter { !it.awake },
            color = BrandColors.Sleep,
        )
        SegmentLine(
            name = stringResource(R.string.today_stage_awake),
            value = unitFormatter.duration(night.awake.toMillis()),
            segments = night.segments.filter { it.awake },
            color = BrandColors.AwakeSleep,
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(R.string.ring_awakenings),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.weight(1f),
            )
            Text(text = night.awakenings.toString(), style = numberStyle(16.sp))
        }
    }
}

@Composable
private fun SegmentLine(name: String, value: String, segments: List<NightSegment>, color: Color) {
    val track = MaterialTheme.colorScheme.surfaceContainerHighest
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(text = name, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
            Text(text = value, style = numberStyle(14.sp))
        }
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(BarHeight)
                .clip(MaterialTheme.shapes.extraSmall),
        ) {
            drawRect(track)
            segments.forEach {
                val width = ((it.to - it.from) * size.width).coerceAtLeast(Strokes.line.toPx())
                drawRect(color, Offset(it.from * size.width, 0f), Size(width, size.height))
            }
        }
    }
}

/** How far over rest the heart beat through the night. */
@Composable
internal fun SleepStressCard(
    night: NightDetail,
    stress: SleepStress,
    unitFormatter: UnitFormatter,
    onOpenTrend: () -> Unit,
) {
    ExplainedCard(stringResource(DailyMetric.SLEEP_STRESS.labelRes), DailyMetric.SLEEP_STRESS, onOpenTrend) {
        Text(text = figureText(DailyMetric.SLEEP_STRESS.format(stress.highPercent, unitFormatter)), style = numberStyle(26.sp))
        val description = stringResource(R.string.ring_stress_night)
        DayLineChart(
            points = night.stress,
            color = BrandColors.Good,
            description = description,
            gridlines = listOf(0f, 1f / 3f, 2f / 3f),
            gridColor = MaterialTheme.colorScheme.outlineVariant,
            modifier = Modifier
                .fillMaxWidth()
                .height(StressHeight),
        )
        listOf(
            StressLevel.HIGH to stress.high,
            StressLevel.MEDIUM to stress.medium,
            StressLevel.LOW to stress.low,
        ).forEach { (level, time) ->
            StressLevelBar(level, time, stress.total, unitFormatter)
        }
    }
}

/** Time at one stress level as a share of [total]. */
@Composable
internal fun StressLevelBar(level: StressLevel, time: Duration, total: Duration, unitFormatter: UnitFormatter) {
    BarLine(
        name = stringResource(level.labelRes),
        value = unitFormatter.duration(time.toMillis()),
        parts = listOf((if (total.isZero) 0f else time.toMillis() / total.toMillis().toFloat()) to level.color),
    )
}
