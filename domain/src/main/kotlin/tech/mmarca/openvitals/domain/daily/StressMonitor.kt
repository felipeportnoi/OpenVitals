package tech.mmarca.openvitals.domain.daily

import java.time.Duration
import java.time.Instant
import tech.mmarca.healthcalculations.model.HeartRateSample

/*
 * The stress monitor. What the band measured, 0 to 100 as Zepp shows it, when
 * the band was read directly. Otherwise how far above rest the heart beats
 * through the day, on a scale of 0 to 3, workouts and sleep left out: an app
 * heuristic from heart rate alone; same placement note as DailyRings.kt. It is
 * not the 0-100 readiness stress of `StressTracking`, which reads a whole
 * day's signals.
 */

enum class StressLevel { LOW, MEDIUM, HIGH }

/** What a day's scores are counted in: the top of the scale, and from where up a moment is medium, and high. */
enum class StressScale(val max: Double, val mediumFrom: Double, val highFrom: Double) {
    /** Worked out from the heart rate. */
    ESTIMATED(max = 3.0, mediumFrom = 1.7, highFrom = 2.4),

    /** Measured by the band, with Zepp's own limits. */
    MEASURED(max = 100.0, mediumFrom = 60.0, highFrom = 80.0),
}

data class StressPoint(val time: Instant, val score: Double)

/** A day holds one scale alone, never a mix. */
data class StressDay(val points: List<StressPoint>, val scale: StressScale = StressScale.ESTIMATED) {
    val latest: StressPoint? get() = points.lastOrNull()

    fun levelOf(point: StressPoint): StressLevel = when {
        point.score >= scale.highFrom -> StressLevel.HIGH
        point.score >= scale.mediumFrom -> StressLevel.MEDIUM
        else -> StressLevel.LOW
    }

    /** How high up the scale, 0 to 1. */
    fun shareOf(point: StressPoint): Float = (point.score / scale.max).toFloat()
}

/** One reading of the band, 1 to 100. */
data class MeasuredStress(val time: Instant, val stress: Int)

/** One point of the day's line covers this long. */
val StressBucket: Duration = Duration.ofMinutes(10)

/** Heart rate this share over rest reads as the top of the scale for a body that is not exercising. */
private const val TopReserveShare = 0.45

/** After a workout the heart takes a while to come down; that is not stress. */
private val WorkoutTail: Duration = Duration.ofMinutes(30)

/**
 * The stress line of a day. Each ten minutes' mean heart rate is placed
 * between [restingBpm] (0) and [TopReserveShare] of the way to
 * [maxBpm] (3). [excluded] are the workouts and the night, whose heart rate
 * is not stress. Null without a resting rate.
 */
fun stressDay(
    samples: List<HeartRateSample>,
    restingBpm: Long?,
    maxBpm: Int?,
    workouts: List<ClosedRange<Instant>>,
    sleep: List<ClosedRange<Instant>>,
): StressDay? {
    if (restingBpm == null || restingBpm <= 0) return null
    val ceiling = (maxBpm ?: DefaultMaxBpm).takeIf { it > restingBpm + MinReserveBpm } ?: return null
    val span = (ceiling - restingBpm) * TopReserveShare
    val excluded = workouts.map { it.start..it.endInclusive.plus(WorkoutTail) } + sleep
    val points = samples
        .filter { sample -> excluded.none { sample.time in it } }
        .groupBy { it.time.epochSecond / StressBucket.seconds }
        .toSortedMap()
        .map { (bucket, readings) ->
            val mean = readings.map { it.beatsPerMinute }.average()
            StressPoint(
                time = Instant.ofEpochSecond(bucket * StressBucket.seconds),
                score = ((mean - restingBpm) / span * StressScale.ESTIMATED.max).coerceIn(0.0, StressScale.ESTIMATED.max),
            )
        }
    return StressDay(points)
}

/**
 * The stress line the band measured, a mean for each ten minutes, sleep and workouts in it as in Zepp. Null
 * when it covers less than half an hour, or less than half of the day's [heartRate]: a band last read in the
 * morning says nothing of an evening that Zepp brought.
 */
fun measuredStressDay(measured: List<MeasuredStress>, heartRate: List<HeartRateSample>): StressDay? {
    val points = measured.groupBy { it.time.epochSecond / StressBucket.seconds }.toSortedMap().map { (bucket, readings) ->
        StressPoint(Instant.ofEpochSecond(bucket * StressBucket.seconds), readings.map { it.stress }.average())
    }
    val heartBuckets = heartRate.mapTo(HashSet()) { it.time.epochSecond / StressBucket.seconds }.size
    return StressDay(points, StressScale.MEASURED).takeIf { points.size >= MinMeasuredBuckets && points.size * 2 >= heartBuckets }
}

/** Time spent at each level, a bucket at a time. */
fun StressDay.timeAt(level: StressLevel): Duration =
    StressBucket.multipliedBy(points.count { levelOf(it) == level }.toLong())

/** The [count] highest separate moments of the day at medium or above, highest first, two never within an hour. */
fun StressDay.peaks(count: Int = 3): List<StressPoint> {
    val chosen = mutableListOf<StressPoint>()
    points.sortedByDescending { it.score }.forEach { point ->
        if (chosen.size < count && point.score >= scale.mediumFrom &&
            chosen.none { Duration.between(it.time, point.time).abs() < PeakSpacing }
        ) {
            chosen += point
        }
    }
    return chosen
}

private const val MinMeasuredBuckets = 3
private val PeakSpacing: Duration = Duration.ofHours(1)
private const val DefaultMaxBpm = 190
private const val MinReserveBpm = 40
