package tech.mmarca.openvitals.domain.daily

import java.time.LocalDate

/*
 * One daily figure over a run of days: its points, its average against the
 * run before, and how its days split. Same placement note as DailyRings.kt.
 */

/** The runs a trend is drawn over, each ending on the day chosen. */
enum class TrendSpan(val days: Long) {
    WEEK(7),
    MONTH(30),

    /** Drawn a week to a point. */
    HALF_YEAR(182),
}

/** The spans [metric] is offered in: half a year of heart rate samples is too much to read. */
fun trendSpans(metric: DailyMetric): List<TrendSpan> =
    if (metric.needsHeartRate) listOf(TrendSpan.WEEK, TrendSpan.MONTH) else TrendSpan.entries

/** A day of the trend, or the mean of the days from [first] to [last]; null with nothing recorded. */
data class TrendPoint(val first: LocalDate, val last: LocalDate, val value: Double?)

/** What a day of the trend counts as. */
enum class TrendSlice { IDEAL, FAIR, POOR, GREEN, YELLOW, RED, ABOVE, INSIDE, BELOW }

data class MetricTrend(
    val metric: DailyMetric,
    val span: TrendSpan,
    val points: List<TrendPoint>,
    /** The mean of the days with a figure; null with none. */
    val average: Double?,
    /** The same over the run just before; null when it was not read or holds nothing. */
    val previousAverage: Double?,
    val typical: ClosedFloatingPointRange<Double>?,
    /** Days per slice, best first, empty slices left in. */
    val breakdown: List<Pair<TrendSlice, Int>>,
) {
    /** The average against the run before, in percent; null without one, or for a figure that has no share. */
    val changePercent: Double?
        get() {
            // Already a difference from a baseline: a share of a number near zero says nothing.
            if (metric == DailyMetric.SKIN_TEMPERATURE) return null
            if (average == null || previousAverage == null || previousAverage == 0.0) return null
            return (average - previousAverage) / kotlin.math.abs(previousAverage) * 100.0
        }

    val recordedDays: Int get() = breakdown.sumOf { it.second }
}

private const val DaysPerWeek = 7

/** [metric] over the [span] ending on [last]; [days] may reach back over the run before it. */
fun metricTrend(metric: DailyMetric, span: TrendSpan, last: LocalDate, days: List<DailyMetricValues>): MetricTrend {
    val first = last.minusDays(span.days - 1)
    val byDate = days.associateBy { it.date }
    val current = (0 until span.days).map { first.plusDays(it) }
    val values = current.mapNotNull { byDate[it]?.get(metric) }
    val before = (1..span.days).mapNotNull { byDate[first.minusDays(it)]?.get(metric) }
    val typical = typicalRange(metric, before + values)
    val chunk = if (span == TrendSpan.HALF_YEAR) DaysPerWeek else 1
    return MetricTrend(
        metric = metric,
        span = span,
        points = current.chunked(chunk).map { dates ->
            TrendPoint(
                first = dates.first(),
                last = dates.last(),
                value = dates.mapNotNull { byDate[it]?.get(metric) }.takeIf { it.isNotEmpty() }?.average(),
            )
        },
        average = values.takeIf { it.isNotEmpty() }?.average(),
        previousAverage = before.takeIf { it.isNotEmpty() }?.average(),
        typical = typical,
        breakdown = breakdownOf(metric, values, typical),
    )
}

private fun breakdownOf(
    metric: DailyMetric,
    values: List<Double>,
    typical: ClosedFloatingPointRange<Double>?,
): List<Pair<TrendSlice, Int>> {
    val bounds = markBounds(metric)
    val slices = when {
        metric == DailyMetric.RECOVERY -> listOf(TrendSlice.GREEN, TrendSlice.YELLOW, TrendSlice.RED)
        bounds != null -> listOf(TrendSlice.IDEAL, TrendSlice.FAIR, TrendSlice.POOR)
        typical != null -> listOf(TrendSlice.ABOVE, TrendSlice.INSIDE, TrendSlice.BELOW)
        else -> return emptyList()
    }
    val counts = values.groupingBy { value ->
        when {
            metric == DailyMetric.RECOVERY -> when (recoveryBand(value.toInt())) {
                RecoveryBand.GREEN -> TrendSlice.GREEN
                RecoveryBand.YELLOW -> TrendSlice.YELLOW
                RecoveryBand.RED -> TrendSlice.RED
            }
            bounds != null -> when (bounds.levelOf(value)) {
                MarkLevel.IDEAL -> TrendSlice.IDEAL
                MarkLevel.FAIR -> TrendSlice.FAIR
                MarkLevel.POOR -> TrendSlice.POOR
            }
            typical == null || value in typical -> TrendSlice.INSIDE
            value > typical.endInclusive -> TrendSlice.ABOVE
            else -> TrendSlice.BELOW
        }
    }.eachCount()
    return slices.map { it to (counts[it] ?: 0) }
}
