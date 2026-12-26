package tech.mmarca.openvitals.domain.daily

import java.time.Duration
import java.time.Instant
import kotlin.math.roundToInt
import tech.mmarca.healthcalculations.model.HeartRateSample

/*
 * The sleep ring's mark, and the night's stress it reads. Same placement note
 * as DailyRings.kt; the weights and thresholds are app heuristics.
 */

private const val HoursWeight = 0.5
private const val ConsistencyWeight = 0.2
private const val EfficiencyWeight = 0.2
private const val StressWeight = 0.1

/** A night this stressed, in percent, takes the whole stress part of the mark away. */
private const val WorstStressPercent = 40.0

/**
 * The night's overall mark, 0-100: hours against need count for half, then
 * consistency and efficiency for a fifth each and a calm night for a tenth.
 * A part that is not known drops out and the others share its weight. Null
 * without a night. Recovery does not read this mark: it reads the hours
 * against need alone.
 */
fun sleepScore(sleep: DailySleepSummary?, stressPercent: Double? = null): Int? {
    if (sleep == null) return null
    val parts = buildList {
        add((sleep.performance * 100.0).coerceIn(0.0, 100.0) to HoursWeight)
        sleep.consistencyPercent?.let { add(it.toDouble() to ConsistencyWeight) }
        sleep.efficiencyPercent?.let { add(it to EfficiencyWeight) }
        stressPercent?.let {
            add((100.0 * (1.0 - it / WorstStressPercent)).coerceIn(0.0, 100.0) to StressWeight)
        }
    }
    return (parts.sumOf { (value, weight) -> value * weight } / parts.sumOf { it.second }).roundToInt()
}

/** Time asleep over time in bed, in percent; null for a session of no length. */
val DailySleepSummary.efficiencyPercent: Double?
    get() = if (inBed.isZero || inBed.isNegative) {
        null
    } else {
        (asleep.seconds * 100.0 / inBed.seconds).coerceIn(0.0, 100.0)
    }

/** Heart rate over the resting rate from which a sleeping body counts as on alert, and as half on alert. */
private const val HighSleepRatio = 1.30
private const val MediumSleepRatio = 1.15

/** The night split by how alert the body was. */
data class SleepStress(val high: Duration, val medium: Duration, val low: Duration) {
    val total: Duration get() = high + medium + low
    val highPercent: Double get() = if (total.isZero) 0.0 else high.seconds * 100.0 / total.seconds
}

/**
 * How much of the night from [start] to [end] the heart beat fast for sleep,
 * against [restingBpm]. Each reading counts until the next, at most
 * [MaxReadingGap]. Null without a resting rate or with fewer than two readings.
 */
fun sleepStress(
    samples: List<HeartRateSample>,
    start: Instant,
    end: Instant,
    restingBpm: Long?,
): SleepStress? {
    if (restingBpm == null || restingBpm <= 0) return null
    val night = samples.filter { !it.time.isBefore(start) && !it.time.isAfter(end) }.sortedBy { it.time }
    if (night.size < 2) return null
    var high = Duration.ZERO
    var medium = Duration.ZERO
    var low = Duration.ZERO
    night.zipWithNext { reading, next ->
        val held = minOf(Duration.between(reading.time, next.time), MaxReadingGap)
        val ratio = reading.beatsPerMinute.toDouble() / restingBpm
        when {
            ratio >= HighSleepRatio -> high += held
            ratio >= MediumSleepRatio -> medium += held
            else -> low += held
        }
    }
    return SleepStress(high, medium, low).takeUnless { it.total.isZero }
}

/** A reading further from the next one than this counts for this long only: the band was off. */
internal val MaxReadingGap: Duration = Duration.ofMinutes(5)
