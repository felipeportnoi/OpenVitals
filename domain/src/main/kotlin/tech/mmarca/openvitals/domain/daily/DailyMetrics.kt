package tech.mmarca.openvitals.domain.daily

import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.sqrt

/*
 * One figure per day for each metric the ring screens show, and how a day's
 * figure stands against the user's own last days. Same placement note as
 * DailyRings.kt; the thresholds are app heuristics.
 */

/** Which ring a metric belongs to, and the trend screen groups it by. */
enum class DailyMetricGroup { SLEEP, RECOVERY, STRAIN }

/** Which way a metric gets better; [NEITHER] when only a change says something. */
enum class BetterWhen { HIGHER, LOWER, NEITHER }

/**
 * A daily figure. Times are in minutes, shares in percent. A metric that
 * [needsHeartRate] is worked out from every heart rate sample of the day, so
 * a long run of days of it is not read.
 */
enum class DailyMetric(
    val group: DailyMetricGroup,
    val betterWhen: BetterWhen = BetterWhen.HIGHER,
    val needsHeartRate: Boolean = false,
) {
    /** The night's overall mark: [sleepScore]. */
    SLEEP_SCORE(DailyMetricGroup.SLEEP),
    SLEEP_TIME(DailyMetricGroup.SLEEP),

    /** Asleep over need, in percent. */
    SLEEP_VS_NEED(DailyMetricGroup.SLEEP),
    SLEEP_CONSISTENCY(DailyMetricGroup.SLEEP),
    SLEEP_EFFICIENCY(DailyMetricGroup.SLEEP),

    /** Deep plus REM, in minutes. */
    RESTORATIVE_SLEEP(DailyMetricGroup.SLEEP),

    /** Share of the night with a high heart rate for sleep: [sleepStress]. */
    SLEEP_STRESS(DailyMetricGroup.SLEEP, BetterWhen.LOWER, needsHeartRate = true),
    RECOVERY(DailyMetricGroup.RECOVERY),
    HRV(DailyMetricGroup.RECOVERY),
    RESTING_HEART_RATE(DailyMetricGroup.RECOVERY, BetterWhen.LOWER),
    RESPIRATORY_RATE(DailyMetricGroup.RECOVERY, BetterWhen.NEITHER),
    OXYGEN_SATURATION(DailyMetricGroup.RECOVERY),

    /** The night's skin temperature against its own baseline, in degrees. */
    SKIN_TEMPERATURE(DailyMetricGroup.RECOVERY, BetterWhen.NEITHER),
    STRAIN(DailyMetricGroup.STRAIN, needsHeartRate = true),

    /** Minutes in heart rate zones 2 and 3. Zone 1 starts at rest, so a day of sitting would fill it. */
    MODERATE_ZONES(DailyMetricGroup.STRAIN, needsHeartRate = true),

    /** Minutes in heart rate zones 4 and 5. */
    HIGH_ZONES(DailyMetricGroup.STRAIN, needsHeartRate = true),
    STRENGTH_TIME(DailyMetricGroup.STRAIN),
    STEPS(DailyMetricGroup.STRAIN),
    CALORIES(DailyMetricGroup.STRAIN, BetterWhen.NEITHER),
}

/** A day's figures: a metric with nothing recorded is missing, never zero. */
data class DailyMetricValues(
    val date: LocalDate,
    val values: Map<DailyMetric, Double> = emptyMap(),
) {
    operator fun get(metric: DailyMetric): Double? = values[metric]
}

/** How a day's figure compares with the average before it. */
enum class MetricChange { BETTER, WORSE, SAME, CHANGED }

data class MetricStanding(
    val metric: DailyMetric,
    val value: Double?,
    /** The mean of the days before, the day itself left out; null with none. */
    val average: Double?,
    /** Where most of the user's days fall; null with fewer than [MinTypicalDays]. */
    val typical: ClosedFloatingPointRange<Double>?,
) {
    /** Above, below or level with the average, by more than [SameShare] of it. */
    val direction: Int
        get() {
            if (value == null || average == null) return 0
            val margin = abs(average) * SameShare
            return when {
                value > average + margin -> 1
                value < average - margin -> -1
                else -> 0
            }
        }

    val change: MetricChange?
        get() = when {
            value == null || average == null -> null
            direction == 0 -> MetricChange.SAME
            metric.betterWhen == BetterWhen.NEITHER -> MetricChange.CHANGED
            (direction > 0) == (metric.betterWhen == BetterWhen.HIGHER) -> MetricChange.BETTER
            else -> MetricChange.WORSE
        }

    /**
     * Whether the figure is inside the typical range, or past it on the good side; null when
     * either is missing.
     */
    val inRange: Boolean?
        get() {
            if (value == null || typical == null) return null
            return when (metric.betterWhen) {
                BetterWhen.HIGHER -> value >= typical.start
                BetterWhen.LOWER -> value <= typical.endInclusive
                BetterWhen.NEITHER -> value in typical
            }
        }
}

/** Days before a day that its average and typical range are taken over. */
const val StandingDays = 30L

/** The fewest recorded days a typical range is drawn from. */
const val MinTypicalDays = 5

/** A figure within this share of the average reads as unchanged. */
private const val SameShare = 0.02

/** Standard deviations on each side of the mean that the typical range spans. */
private const val TypicalSpread = 1.5

/** [metric] on [date] against the [StandingDays] days before it in [days]. */
fun standingOf(metric: DailyMetric, date: LocalDate, days: List<DailyMetricValues>): MetricStanding {
    val first = date.minusDays(StandingDays)
    val before = days
        .filter { it.date.isBefore(date) && !it.date.isBefore(first) }
        .mapNotNull { it[metric] }
    return MetricStanding(
        metric = metric,
        value = days.firstOrNull { it.date == date }?.get(metric),
        average = before.takeIf { it.isNotEmpty() }?.average(),
        typical = typicalRange(metric, before),
    )
}

/** Where most of [values] fall: the mean and [TypicalSpread] deviations each way, no narrower than the device can tell. */
fun typicalRange(metric: DailyMetric, values: List<Double>): ClosedFloatingPointRange<Double>? {
    if (values.size < MinTypicalDays) return null
    val mean = values.average()
    val deviation = sqrt(values.sumOf { (it - mean) * (it - mean) } / values.size)
    val reach = maxOf(deviation * TypicalSpread, metric.smallestReach)
    return (mean - reach)..(mean + reach)
}

/** A change smaller than this is noise, so a very steady metric does not leave its range over it. */
private val DailyMetric.smallestReach: Double
    get() = when (this) {
        DailyMetric.HRV -> 3.0
        DailyMetric.RESTING_HEART_RATE -> 2.0
        DailyMetric.RESPIRATORY_RATE -> 0.8
        DailyMetric.OXYGEN_SATURATION -> 1.5
        DailyMetric.SKIN_TEMPERATURE -> 0.5
        else -> 0.0
    }

/** The figures the health monitor watches, in its order. */
val HealthMonitorMetrics: List<DailyMetric> = listOf(
    DailyMetric.HRV,
    DailyMetric.RESTING_HEART_RATE,
    DailyMetric.RESPIRATORY_RATE,
    DailyMetric.OXYGEN_SATURATION,
    DailyMetric.SKIN_TEMPERATURE,
)

/** The day's vital signs against the user's own range. */
data class HealthMonitor(val standings: List<MetricStanding>) {
    /** Only the figures with both a value and a range can be judged. */
    val judged: Int get() = standings.count { it.inRange != null }
    val inRange: Int get() = standings.count { it.inRange == true }
}

fun healthMonitor(date: LocalDate, days: List<DailyMetricValues>): HealthMonitor =
    HealthMonitor(HealthMonitorMetrics.map { standingOf(it, date, days) })

/** Three steps for a mark that has a goal, worst first. */
enum class MarkLevel { POOR, FAIR, IDEAL }

/** The lowest value that is ideal and the lowest that is fair; the highest ones for a metric better low. */
data class MarkBounds(val ideal: Double, val fair: Double, val betterWhen: BetterWhen = BetterWhen.HIGHER) {
    fun levelOf(value: Double): MarkLevel = if (betterWhen == BetterWhen.LOWER) {
        when {
            value <= ideal -> MarkLevel.IDEAL
            value <= fair -> MarkLevel.FAIR
            else -> MarkLevel.POOR
        }
    } else {
        when {
            value >= ideal -> MarkLevel.IDEAL
            value >= fair -> MarkLevel.FAIR
            else -> MarkLevel.POOR
        }
    }
}

/** The marks with fixed goals, all in percent; null for a metric judged only against the user's own days. */
fun markBounds(metric: DailyMetric): MarkBounds? = when (metric) {
    DailyMetric.SLEEP_SCORE, DailyMetric.SLEEP_VS_NEED -> MarkBounds(ideal = 85.0, fair = 70.0)
    DailyMetric.SLEEP_CONSISTENCY -> MarkBounds(ideal = 80.0, fair = 70.0)
    DailyMetric.SLEEP_EFFICIENCY -> MarkBounds(ideal = 90.0, fair = 80.0)
    DailyMetric.SLEEP_STRESS -> MarkBounds(ideal = 5.0, fair = 15.0, betterWhen = BetterWhen.LOWER)
    else -> null
}
