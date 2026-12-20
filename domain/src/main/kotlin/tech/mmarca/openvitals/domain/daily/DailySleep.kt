package tech.mmarca.openvitals.domain.daily

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import kotlin.math.roundToInt
import kotlin.math.sqrt
import tech.mmarca.healthcalculations.model.SleepData
import tech.mmarca.healthcalculations.model.SleepStage
import tech.mmarca.healthcalculations.model.asleepDurationMs

/*
 * The sleep ring: hours asleep against tonight's need, the stages, and how
 * regular the schedule has been. Same placement note as DailyRings.kt: these
 * move to `health-calculations` when the fork has its own copy. The constants
 * are app heuristics.
 */

/** Strain above this the day before adds sleep need. */
private const val StrainNeedThreshold = 8.0

/** Extra need at a strain of 21. */
private val MaxStrainExtra: Duration = Duration.ofMinutes(45)

/** How many earlier nights count toward the debt, and the share of their shortfall repaid tonight. */
private const val DebtNights = 3
private const val DebtRepayShare = 1.0 / 3.0
private val MaxDebtExtra: Duration = Duration.ofMinutes(90)

/** Nights the consistency reads, and the fewest it scores. */
private const val ConsistencyNights = 7
private const val MinConsistencyNights = 3

data class SleepNeed(
    val total: Duration,
    val baseline: Duration,
    val strainExtra: Duration,
    val debtExtra: Duration,
)

data class SleepStageMinutes(
    val lightMinutes: Int,
    val deepMinutes: Int,
    val remMinutes: Int,
    val awakeMinutes: Int,
) {
    val asleepMinutes: Int get() = lightMinutes + deepMinutes + remMinutes
}

data class DailySleepSummary(
    val asleep: Duration,
    val inBed: Duration,
    val need: SleepNeed,
    /** Asleep over need, 0.0 upward (1.0 is the full need). */
    val performance: Double,
    /** Null when the night has no stages. */
    val stages: SleepStageMinutes?,
    /** 0-100: how close bedtimes and wake times have been over the last nights. Null with too few nights. */
    val consistencyPercent: Int?,
    val bedtime: Instant,
    val wakeTime: Instant,
)

/**
 * Tonight's sleep need: the [baseline] (the user's sleep goal), plus up to
 * 45 minutes for yesterday's strain, plus a third of the shortfall of the
 * [DebtNights] nights before, at most 90 minutes.
 */
fun calculateSleepNeed(
    baseline: Duration,
    previousDayStrain: Double?,
    earlierNightsAsleep: List<Duration>,
): SleepNeed {
    val strainExtra = previousDayStrain
        ?.let { ((it - StrainNeedThreshold) / (MaxStrain - StrainNeedThreshold)).coerceIn(0.0, 1.0) }
        ?.let { Duration.ofSeconds((MaxStrainExtra.seconds * it).roundToLong()) }
        ?: Duration.ZERO
    val shortfallSeconds = earlierNightsAsleep
        .take(DebtNights)
        .sumOf { (baseline.seconds - it.seconds).coerceAtLeast(0L) }
    val debtExtra = Duration.ofSeconds(
        (shortfallSeconds * DebtRepayShare).roundToLong().coerceAtMost(MaxDebtExtra.seconds),
    )
    return SleepNeed(
        total = baseline + strainExtra + debtExtra,
        baseline = baseline,
        strainExtra = strainExtra,
        debtExtra = debtExtra,
    )
}

/**
 * The sleep ring's figures for [lastNight]. [earlierNights] are the main
 * sessions of the nights before it, newest first; they feed the debt and the
 * consistency. Null without a night.
 */
fun summarizeSleep(
    lastNight: SleepData?,
    earlierNights: List<SleepData>,
    baselineNeed: Duration,
    previousDayStrain: Double?,
    zone: ZoneId,
): DailySleepSummary? {
    if (lastNight == null) return null
    val asleep = Duration.ofMillis(lastNight.asleepDurationMs())
    val need = calculateSleepNeed(
        baseline = baselineNeed,
        previousDayStrain = previousDayStrain,
        earlierNightsAsleep = earlierNights.map { Duration.ofMillis(it.asleepDurationMs()) },
    )
    val performance = if (need.total.isZero) 0.0 else asleep.seconds.toDouble() / need.total.seconds
    return DailySleepSummary(
        asleep = asleep,
        inBed = Duration.between(lastNight.startTime, lastNight.endTime),
        need = need,
        performance = performance,
        stages = stageMinutes(lastNight.stages),
        consistencyPercent = sleepConsistency(listOf(lastNight) + earlierNights, zone),
        bedtime = lastNight.startTime,
        wakeTime = lastNight.endTime,
    )
}

fun stageMinutes(stages: List<SleepStage>): SleepStageMinutes? {
    var light = 0L
    var deep = 0L
    var rem = 0L
    var awake = 0L
    for (stage in stages) {
        val ms = stage.durationMs.coerceAtLeast(0L)
        when (stage.stageType) {
            SleepStage.STAGE_LIGHT -> light += ms
            SleepStage.STAGE_DEEP -> deep += ms
            SleepStage.STAGE_REM -> rem += ms
            SleepStage.STAGE_AWAKE, SleepStage.STAGE_AWAKE_IN_BED, SleepStage.STAGE_OUT_OF_BED -> awake += ms
        }
    }
    if (light + deep + rem == 0L) return null
    return SleepStageMinutes(
        lightMinutes = (light / 60_000L).toInt(),
        deepMinutes = (deep / 60_000L).toInt(),
        remMinutes = (rem / 60_000L).toInt(),
        awakeMinutes = (awake / 60_000L).toInt(),
    )
}

/**
 * 100 minus the mean of the standard deviations, in minutes, of bedtime and
 * wake time over the last [ConsistencyNights] nights: a schedule that drifts
 * 15 minutes scores about 85, one that drifts an hour about 40.
 */
fun sleepConsistency(nights: List<SleepData>, zone: ZoneId): Int? {
    val recent = nights.take(ConsistencyNights)
    if (recent.size < MinConsistencyNights) return null
    val bedtimes = recent.map { minutesFromNoon(it.startTime, it.startZoneOffset, zone) }
    val wakeTimes = recent.map { minutesFromNoon(it.endTime, it.endZoneOffset, zone) }
    val drift = (standardDeviation(bedtimes) + standardDeviation(wakeTimes)) / 2.0
    return (100.0 - drift).roundToInt().coerceIn(0, 100)
}

/**
 * The main session of each night, newest first, keyed by the day it ended on:
 * the longest session ending that day, so a nap does not stand in for a night.
 */
fun mainSleepPerNight(sessions: List<SleepData>, zone: ZoneId): Map<LocalDate, SleepData> =
    sessions
        .groupBy { it.endTime.atZone(it.endZoneOffset ?: zone).toLocalDate() }
        .mapValues { (_, daySessions) -> daySessions.maxBy { it.asleepDurationMs() } }
        .toSortedMap(compareByDescending { it })

/** Minutes after the local noon before, so 23:30 and 00:30 sit an hour apart, not 23. */
private fun minutesFromNoon(time: Instant, offset: ZoneOffset?, zone: ZoneId): Double {
    val local = time.atZone(offset ?: zone).toLocalTime()
    val minutes = local.hour * 60 + local.minute
    return ((minutes - 12 * 60 + 24 * 60) % (24 * 60)).toDouble()
}

private fun standardDeviation(values: List<Double>): Double {
    val mean = values.average()
    return sqrt(values.sumOf { (it - mean) * (it - mean) } / values.size)
}

private fun Double.roundToLong(): Long = kotlin.math.round(this).toLong()
