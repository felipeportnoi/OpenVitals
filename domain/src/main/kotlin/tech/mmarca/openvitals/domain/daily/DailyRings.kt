package tech.mmarca.openvitals.domain.daily

import java.time.Duration
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.roundToInt

/*
 * The three rings of the Today screen: recovery, strain and sleep.
 *
 * Placement: these formulas belong in the `health-calculations` submodule
 * (AGENTS.md, "One copy of each health calculation"). This fork cannot push to
 * that repository, so they live here, in `:domain`, until the fork has its own
 * copy of the submodule; then this file moves there unchanged. Nothing else in
 * the app computes these three numbers, so there is still one copy of each.
 *
 * Every constant below is an app heuristic chosen to land in the familiar
 * ranges of consumer recovery/strain scores, not a validated model.
 */

/** Recovery colour band: red 0-33, yellow 34-66, green 67-100. */
enum class RecoveryBand { RED, YELLOW, GREEN }

/** Which signals the recovery score was built from. */
enum class RecoveryBasis {
    /** HRV, resting heart rate and sleep. */
    HRV_RHR_SLEEP,

    /** No usable HRV: resting heart rate and sleep only. */
    RHR_SLEEP,

    /** Only one of resting heart rate or sleep: a low-confidence estimate. */
    PARTIAL,
}

data class RecoveryInputs(
    val hrvRmssdMs: Double?,
    val hrvBaselineRmssdMs: Double?,
    val restingHeartRateBpm: Long?,
    val restingHeartRateBaselineBpm: Long?,
    /** Hours asleep over hours needed, 0.0 upward; null without a night. */
    val sleepPerformance: Double?,
)

data class RecoveryScore(
    val score: Int,
    val band: RecoveryBand,
    val basis: RecoveryBasis,
    /** Each component on 0-100, null when it was not used. */
    val hrvComponent: Int?,
    val restingHeartRateComponent: Int?,
    val sleepComponent: Int?,
    /** Signed percent of today's HRV from its baseline. */
    val hrvPercentFromBaseline: Int?,
    /** Signed bpm of today's resting heart rate from its baseline. */
    val restingHeartRateDeltaBpm: Long?,
)

/** A component sitting exactly on its baseline scores this: a normal day reads mid-high yellow/low green. */
private const val BaselineComponentScore = 65.0

/** Points per unit of ln(HRV / baseline): +30 % HRV is about 100, -30 % about 17. */
private const val HrvLogSlope = 135.0

/** Points per unit of ln(baseline / RHR): 10 % above baseline is about 36, 10 % below about 97. */
private const val RestingHeartRateLogSlope = 300.0

/**
 * Recovery 0-100. With HRV: HRV 50 %, resting heart rate 25 %, sleep 25 %.
 * Without HRV: resting heart rate 50 %, sleep 50 %. HRV and resting heart rate
 * count only against a personal baseline, never against a population norm.
 * Null when neither resting heart rate nor sleep is known.
 */
fun calculateRecovery(inputs: RecoveryInputs): RecoveryScore? {
    val hrvRatio = ratioOrNull(inputs.hrvRmssdMs, inputs.hrvBaselineRmssdMs)
    val rhrRatio = ratioOrNull(
        inputs.restingHeartRateBaselineBpm?.toDouble(),
        inputs.restingHeartRateBpm?.toDouble(),
    )
    val hrv = hrvRatio?.let { componentFromLogRatio(it, HrvLogSlope) }
    val rhr = rhrRatio?.let { componentFromLogRatio(it, RestingHeartRateLogSlope) }
    val sleep = inputs.sleepPerformance?.let(::sleepComponent)

    val weighted: List<Pair<Double, Double>> = when {
        hrv != null && rhr != null && sleep != null -> listOf(hrv to 0.5, rhr to 0.25, sleep to 0.25)
        hrv != null && (rhr != null || sleep != null) ->
            listOf(hrv to 0.5, (rhr ?: sleep!!) to 0.5)
        rhr != null && sleep != null -> listOf(rhr to 0.5, sleep to 0.5)
        rhr != null -> listOf(rhr to 1.0)
        sleep != null -> listOf(sleep to 1.0)
        else -> return null
    }
    val score = weighted.sumOf { (value, weight) -> value * weight }.roundToInt().coerceIn(0, 100)
    val basis = when {
        hrv != null && rhr != null && sleep != null -> RecoveryBasis.HRV_RHR_SLEEP
        hrv == null && rhr != null && sleep != null -> RecoveryBasis.RHR_SLEEP
        else -> RecoveryBasis.PARTIAL
    }
    return RecoveryScore(
        score = score,
        band = recoveryBand(score),
        basis = basis,
        hrvComponent = hrv?.roundToInt(),
        restingHeartRateComponent = rhr?.roundToInt(),
        sleepComponent = sleep?.roundToInt(),
        hrvPercentFromBaseline = hrvRatio?.let { ((it - 1.0) * 100.0).roundToInt() },
        restingHeartRateDeltaBpm = if (rhrRatio != null) {
            inputs.restingHeartRateBpm!! - inputs.restingHeartRateBaselineBpm!!
        } else {
            null
        },
    )
}

fun recoveryBand(score: Int): RecoveryBand = when {
    score >= 67 -> RecoveryBand.GREEN
    score >= 34 -> RecoveryBand.YELLOW
    else -> RecoveryBand.RED
}

private fun ratioOrNull(numerator: Double?, denominator: Double?): Double? {
    if (numerator == null || denominator == null || numerator <= 0.0 || denominator <= 0.0) return null
    return numerator / denominator
}

private fun componentFromLogRatio(ratio: Double, slope: Double): Double =
    (BaselineComponentScore + slope * ln(ratio)).coerceIn(0.0, 100.0)

/** 50 % of the need or less scores 0, the full need 100. */
private fun sleepComponent(performance: Double): Double =
    ((performance - 0.5) * 200.0).coerceIn(0.0, 100.0)

// ---------------------------------------------------------------- strain

const val MaxStrain = 21.0

/**
 * Zone weights for the strain load, zone 1 first. Zone 1 (very light, from
 * rest up) weighs nothing, so a day of wear without effort does not climb.
 */
private val StrainZoneWeights = doubleArrayOf(0.0, 1.0, 2.0, 3.0, 4.0)

/**
 * The load at which strain reaches 1 - 1/e of 21 (about 13.3). An hour in zone
 * 3 (load 120) is about 12, two hours in zone 4 (load 360) about 19.
 */
private const val StrainLoadScale = 140.0

data class StrainScore(
    /** 0.0 to 21.0. */
    val strain: Double,
    /** Weighted zone-minutes the strain was derived from. */
    val load: Double,
    /** Minutes in each zone, zone 1 first. */
    val zoneMinutes: List<Double>,
)

/**
 * Strain 0-21 from time in the five heart rate zones: each zone's minutes
 * times its weight ([StrainZoneWeights]), summed, then squashed so each extra
 * minute counts for less the harder the day already was.
 */
fun calculateStrain(timeInZones: List<Duration>): StrainScore {
    val minutes = timeInZones.map { it.toMillis() / 60_000.0 }
    val load = minutes.withIndex().sumOf { (zone, value) -> value * StrainZoneWeights.getOrElse(zone) { 4.0 } }
    return StrainScore(strain = strainFromLoad(load), load = load, zoneMinutes = minutes)
}

fun strainFromLoad(load: Double): Double =
    if (load <= 0.0) 0.0 else MaxStrain * (1.0 - exp(-load / StrainLoadScale))

/** The strain range a recovery suggests for the day: green 14-18, yellow 10-14, red 0-10. */
fun optimalStrainRange(band: RecoveryBand): ClosedFloatingPointRange<Double> = when (band) {
    RecoveryBand.GREEN -> 14.0..18.0
    RecoveryBand.YELLOW -> 10.0..14.0
    RecoveryBand.RED -> 0.0..10.0
}
