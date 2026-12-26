package tech.mmarca.openvitals.domain.daily

import java.time.Duration
import java.time.Instant
import tech.mmarca.healthcalculations.model.HeartRateSample

/*
 * The stress monitor: how far above rest the heart beats through the day, on
 * a scale of 0 to 3, workouts and sleep left out. An app heuristic from heart
 * rate alone; same placement note as DailyRings.kt. It is not the 0-100
 * readiness stress of `StressTracking`, which reads a whole day's signals.
 */

const val MaxStress = 3.0

/** From these scores up a moment is medium, and high. */
const val MediumStressFrom = 1.7
const val HighStressFrom = 2.4

enum class StressLevel { LOW, MEDIUM, HIGH }

fun stressLevel(score: Double): StressLevel = when {
    score >= HighStressFrom -> StressLevel.HIGH
    score >= MediumStressFrom -> StressLevel.MEDIUM
    else -> StressLevel.LOW
}

data class StressPoint(val time: Instant, val score: Double)

data class StressDay(val points: List<StressPoint>) {
    val latest: StressPoint? get() = points.lastOrNull()
}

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
                score = ((mean - restingBpm) / span * MaxStress).coerceIn(0.0, MaxStress),
            )
        }
    return StressDay(points)
}

/** Time spent at each level, a bucket at a time. */
fun StressDay.timeAt(level: StressLevel): Duration =
    StressBucket.multipliedBy(points.count { stressLevel(it.score) == level }.toLong())

/** The [count] highest separate moments of the day at medium or above, highest first, two never within an hour. */
fun StressDay.peaks(count: Int = 3): List<StressPoint> {
    val chosen = mutableListOf<StressPoint>()
    points.sortedByDescending { it.score }.forEach { point ->
        if (chosen.size < count && point.score >= MediumStressFrom &&
            chosen.none { Duration.between(it.time, point.time).abs() < PeakSpacing }
        ) {
            chosen += point
        }
    }
    return chosen
}

private val PeakSpacing: Duration = Duration.ofHours(1)
private const val DefaultMaxBpm = 190
private const val MinReserveBpm = 40
