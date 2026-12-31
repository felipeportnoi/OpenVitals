package tech.mmarca.openvitals.domain.daily

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.ln1p
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt
import tech.mmarca.healthcalculations.insights.HeartRateZones
import tech.mmarca.healthcalculations.insights.StrengthAnalysis
import tech.mmarca.healthcalculations.model.ExerciseData
import tech.mmarca.healthcalculations.model.HeartRateSample

/*
 * Recovery and strain, two of the three rings of the Today screen.
 *
 * Placement: these formulas belong in the `health-calculations` submodule
 * (AGENTS.md, "One copy of each health calculation"). This fork cannot push to
 * that repository, so they live here, in `:domain`, until the fork has its own
 * copy of the submodule; then this file moves there unchanged. Nothing else in
 * the app computes these numbers, so there is still one copy of each.
 *
 * Ported from formulas.py of github.com/majcheradam/whoop-formulas (MIT, see
 * THIRD_PARTY_NOTICES.md); what this app adds to it says so. The constants
 * are in ScoreConstants.kt.
 */

/** Recovery colour band: red 0-33, yellow 34-66, green 67-100. */
enum class RecoveryBand { RED, YELLOW, GREEN }

/** Why a day has no recovery. */
enum class RecoveryGap {
    /** No HRV recorded in the night. */
    NO_HRV,

    /** Fewer than [CalibrationNights] earlier nights with HRV: too few to know what is usual. */
    CALIBRATING,

    /** HRV, but no night of sleep to score. */
    NO_SLEEP,
}

/** Nights with HRV before a night, out of the [HrvHistoryDays] days before it, that recovery needs. */
const val CalibrationNights = 14

/** How many days back recovery looks for what is usual. */
const val HrvHistoryDays = 30L

private const val RecentNights = 7

data class RecoveryInputs(
    /** The night's RMSSD, in ms. */
    val hrvRmssdMs: Double,
    /** The RMSSD of the nights before, oldest first, at least [CalibrationNights]. */
    val earlierHrvRmssdMs: List<Double>,
    /** The night's sleep mark, 0-100 ([sleepScore]). */
    val sleepScore: Double,
    /** 0-100; null while there are too few nights. */
    val sleepConsistencyPercent: Double?,
)

data class RecoveryScore(
    val score: Int,
    val band: RecoveryBand,
    /** The HRV is more than [HrvSpikeDeviations] deviations above the usual, which is not always a better recovery. */
    val hrvSpike: Boolean = false,
)

const val HrvSpikeDeviations = 2.0

/**
 * Recovery 0-100, from the night's HRV against the medians of the last 7 and 30 nights, how much HRV varies,
 * and the night's sleep. Resting heart rate, breathing and temperature do not count.
 *
 * The fitted curve is a parabola in ln(HRV), so far below the usual HRV it would turn and rise again. This app
 * keeps it at its lowest there: a worse night never scores more.
 */
fun calculateRecovery(inputs: RecoveryInputs): RecoveryScore {
    val score = recoveryPercent(inputs).roundToInt().coerceIn(0, 100)
    val past = inputs.earlierHrvRmssdMs.takeLast(HrvHistoryDays.toInt()).map(::ln)
    return RecoveryScore(
        score = score,
        band = recoveryBand(score),
        hrvSpike = ln(inputs.hrvRmssdMs) - median(past) > HrvSpikeDeviations * variability(past),
    )
}

internal fun recoveryPercent(inputs: RecoveryInputs): Double = with(RecoveryConstants) {
    val past = inputs.earlierHrvRmssdMs.takeLast(HrvHistoryDays.toInt()).map(::ln)
    val median7 = median(past.takeLast(RecentNights))
    val median30 = median(past)
    val variability = variability(past)
    // Where the parabola turns: the zero of its slope in ln(HRV).
    val lowest = (
        2 * (HrvVs7NightsSquared * median7 + HrvVs30NightsSquared * median30) -
            HrvVs7Nights - HrvVs30NightsOverVariability / variability
        ) / (2 * (HrvVs7NightsSquared + HrvVs30NightsSquared))
    val tonight = max(ln(inputs.hrvRmssdMs), lowest)
    val vs7 = tonight - median7
    val vs30 = tonight - median30
    val sleep = (inputs.sleepScore - 75) / 10
    val consistency = inputs.sleepConsistencyPercent?.takeIf { it > 0.0 } ?: UnknownConsistency
    val z = Intercept +
        HrvVs7Nights * vs7 + HrvVs7NightsSquared * vs7 * vs7 +
        HrvVs30NightsSquared * vs30 * vs30 + HrvVs30NightsOverVariability * vs30 / variability +
        Median7BelowMedian30 * max(median30 - median7, 0.0) +
        LogHrvVariability * ln(variability / 0.15) +
        Sleep * sleep + SleepBelow65 * min(sleep + 1, 0.0) +
        SleepConsistency * (consistency - 60) / 20
    100 / (1 + exp(-z))
}

private fun median(values: List<Double>): Double {
    val sorted = values.sorted()
    val middle = sorted.size / 2
    return if (sorted.size % 2 == 1) sorted[middle] else (sorted[middle - 1] + sorted[middle]) / 2
}

/** The sample standard deviation, kept off zero. */
private fun variability(values: List<Double>): Double {
    val mean = values.average()
    return max(sqrt(values.sumOf { (it - mean) * (it - mean) } / (values.size - 1)), 1e-3)
}

fun recoveryBand(score: Int): RecoveryBand = when {
    score >= 67 -> RecoveryBand.GREEN
    score >= 34 -> RecoveryBand.YELLOW
    else -> RecoveryBand.RED
}

// ---------------------------------------------------------------- strain

const val MaxStrain = 21.0

/** What the user's heart rates are measured against, beside the resting rate. */
data class HeartScale(
    val maxBpm: Int,
    /** The lowest bpm of each zone, zone 1 first; the user's own limits or the ones worked out. */
    val zoneLowerBpm: List<Int>,
)

data class StrainScore(
    /** 0.0 to 21.0. */
    val strain: Double,
    /** The load the strain was derived from: 1 is a minute at half the heart rate reserve. */
    val load: Double,
    /** Minutes in each zone, zone 1 first. */
    val zoneMinutes: List<Double>,
)

/**
 * The strain of a day or of a workout, 0-21: each minute counts by its share of the heart rate reserve,
 * steeply more the harder it is and next to nothing below 31 %, and the sum climbs ever slower. [strengthMinutes]
 * add this app's allowance for the muscles. A day with no effort at all reads 3.8, the curve's floor.
 *
 * A reading counts until the next, or for a minute when the next is further than [HeartRateZones.MaxSampleGap]:
 * time without readings adds nothing and is not guessed. Null with fewer than two readings, or when the
 * resting rate is not below the maximum.
 */
fun calculateStrain(
    samples: List<HeartRateSample>,
    restingBpm: Double,
    scale: HeartScale,
    strengthMinutes: Double = 0.0,
): StrainScore? {
    if (samples.size < 2 || restingBpm >= scale.maxBpm) return null
    val ordered = samples.sortedBy { it.time }
    val heartLoad = ordered.withIndex().sumOf { (index, sample) ->
        val gap = ordered.getOrNull(index + 1)?.let { Duration.between(sample.time, it.time) }
        val held = gap?.takeIf { it <= HeartRateZones.MaxSampleGap } ?: ReadingLength
        loadPerMinute((sample.beatsPerMinute - restingBpm) / (scale.maxBpm - restingBpm)) * held.toMillis() / 60_000.0
    }
    val load = heartLoad + strengthMinutes * StrainConstants.StrengthLoadPerMinute
    return StrainScore(
        strain = strainFromLoad(load),
        load = load,
        zoneMinutes = HeartRateZones.timeInZones(ordered, scale.zoneLowerBpm).map { it.toMillis() / 60_000.0 },
    )
}

private val ReadingLength: Duration = Duration.ofMinutes(1)

/** The load of a minute at [reserve], the share of the heart rate reserve: 1 at half of it. */
private fun loadPerMinute(reserve: Double): Double = with(StrainConstants) {
    val share = reserve.coerceIn(-0.29, 1.1)
    val counts = 1 / (1 + exp(-((share - Threshold) / ThresholdSoftness).coerceIn(-50.0, 50.0)))
    exp(Steepness * (share - 0.5)) * counts
}

fun strainFromLoad(load: Double): Double = with(StrainConstants) {
    (Floor + LogFactor * ln1p(LoadFactor * load)).coerceIn(0.0, MaxStrain)
}

/** The strength training of each day: one the band and this app both recorded is one session. */
data class StrengthDay(
    val minutes: Double,
    /** The minutes that add to strain, each session at most [StrainConstants.MaxStrengthMinutes]. */
    val loadMinutes: Double,
)

fun strengthByDay(workouts: List<ExerciseData>, zone: ZoneId): Map<LocalDate, StrengthDay> {
    val sessions = mutableListOf<Pair<Instant, Instant>>()
    for (workout in workouts.filter { it.exerciseType in StrengthAnalysis.EXERCISE_TYPES }.sortedBy { it.startTime }) {
        val last = sessions.lastOrNull()
        if (last != null && workout.startTime < last.second) {
            sessions[sessions.lastIndex] = last.first to maxOf(last.second, workout.endTime)
        } else {
            sessions += workout.startTime to workout.endTime
        }
    }
    return sessions.groupBy({ it.first.atZone(zone).toLocalDate() }) { (start, end) ->
        Duration.between(start, end).toMillis() / 60_000.0
    }.mapValues { (_, minutes) ->
        StrengthDay(minutes.sum(), minutes.sumOf { min(it, StrainConstants.MaxStrengthMinutes) })
    }
}

/** The strain range a recovery suggests for the day: green 14-18, yellow 10-14, red 0-10. */
fun optimalStrainRange(band: RecoveryBand): ClosedFloatingPointRange<Double> = when (band) {
    RecoveryBand.GREEN -> 14.0..18.0
    RecoveryBand.YELLOW -> 10.0..14.0
    RecoveryBand.RED -> 0.0..10.0
}
