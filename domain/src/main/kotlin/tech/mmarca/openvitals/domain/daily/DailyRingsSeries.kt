package tech.mmarca.openvitals.domain.daily

import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId
import tech.mmarca.healthcalculations.insights.ageMaxHeartRate
import tech.mmarca.healthcalculations.model.DailyRestingHR
import tech.mmarca.healthcalculations.model.ExerciseData
import tech.mmarca.healthcalculations.model.HeartRateSample
import tech.mmarca.healthcalculations.model.HrvSample
import tech.mmarca.healthcalculations.model.SleepData
import tech.mmarca.healthcalculations.preferences.BodyProfile
import tech.mmarca.healthcalculations.stats.lowerMedianOrNull

/*
 * The three rings for a run of days: the Today screen asks for one, the
 * trends for a week or a month. Same placement note as DailyRings.kt.
 */

/** The heart figures the rings read for one day. */
data class DayVitals(
    val restingHeartRateBpm: Long? = null,
    /** The lower median of the [BaselineDays] days before, as on the dashboard. */
    val restingHeartRateBaselineBpm: Long? = null,
    /** The mean resting heart rate strain is measured from; null with under [StrainRestingDays] days of it. */
    val strainRestingBpm: Double? = null,
    /** The night's HRV, not the day's. */
    val hrvRmssdMs: Double? = null,
    /** That of the nights in the [HrvHistoryDays] days before, oldest first. */
    val earlierHrvRmssdMs: List<Double> = emptyList(),
)

data class DayRings(
    val date: LocalDate,
    val vitals: DayVitals,
    val recovery: RecoveryScore?,
    /** Why [recovery] is null. */
    val recoveryGap: RecoveryGap?,
    /** Null without a [HeartScale], a usual resting rate or two heart rate readings in the day. */
    val strain: StrainScore?,
    /** Heart rate readings inside the day. */
    val heartRateSampleCount: Int,
    val sleep: DailySleepSummary?,
    /** Null without the night's heart rate. */
    val sleepStress: SleepStress?,
    /** The day before's strain, which adds to the night's need; null as [strain] is. */
    val previousDayStrain: StrainScore? = null,
)

/** Days before a day that its usual resting heart rate is taken over, as on the dashboard. */
const val BaselineDays = 28L

/** Days with a resting heart rate, out of the [BaselineDays] before, that strain needs. */
const val StrainRestingDays = 7

/** How far before the first day asked for the resting rates, the HRV and the sleep should reach: the day before it has a strain too. */
const val VitalsHistoryDays = 31L

/**
 * The rings of each of [dates]. [heartRate] and [workouts] should start the day
 * before the first date, so its strain can add to that night's need;
 * [sleepSessions] should reach back a week before it, for the debt and the
 * consistency.
 */
fun calculateDayRings(
    dates: List<LocalDate>,
    vitals: (LocalDate) -> DayVitals,
    heartRate: List<HeartRateSample>,
    heartScale: HeartScale?,
    workouts: List<ExerciseData>,
    sleepSessions: List<SleepData>,
    sleepGoal: Duration,
    zone: ZoneId,
): List<DayRings> {
    val samplesByDay = heartRate
        .sortedBy { it.time }
        .groupBy { it.time.atZone(zone).toLocalDate() }
    val strength = strengthByDay(workouts, zone)
    val strainCache = HashMap<LocalDate, StrainScore?>()
    fun strainOf(date: LocalDate): StrainScore? = strainCache.getOrPut(date) {
        val resting = vitals(date).strainRestingBpm
        if (heartScale == null || resting == null) {
            null
        } else {
            calculateStrain(samplesByDay[date].orEmpty(), resting, heartScale, strength[date]?.loadMinutes ?: 0.0)
        }
    }
    val nights = mainSleepPerNight(sleepSessions, zone)

    return dates.map { date ->
        val dayVitals = vitals(date)
        val previousDayStrain = strainOf(date.minusDays(1))
        val sleep = summarizeSleep(
            lastNight = nights[date],
            earlierNights = nights.filterKeys { it.isBefore(date) }.values.toList(),
            baselineNeed = sleepGoal,
            previousDayStrain = previousDayStrain?.strain,
            zone = zone,
        )
        val stress = sleep?.let {
            // A night spans two dates at most.
            sleepStress(
                samples = samplesByDay[date.minusDays(1)].orEmpty() + samplesByDay[date].orEmpty(),
                start = it.bedtime,
                end = it.wakeTime,
                restingBpm = dayVitals.restingHeartRateBpm ?: dayVitals.restingHeartRateBaselineBpm,
            )
        }
        val gap = recoveryGap(dayVitals, sleep)
        DayRings(
            date = date,
            vitals = dayVitals,
            recovery = if (gap != null) {
                null
            } else {
                calculateRecovery(
                    RecoveryInputs(
                        hrvRmssdMs = dayVitals.hrvRmssdMs!!,
                        earlierHrvRmssdMs = dayVitals.earlierHrvRmssdMs,
                        sleepScore = sleepScore(sleep, stress?.highPercent)!!.toDouble(),
                        sleepConsistencyPercent = sleep!!.consistencyPercent?.toDouble(),
                    ),
                )
            },
            recoveryGap = gap,
            strain = strainOf(date),
            heartRateSampleCount = samplesByDay[date]?.size ?: 0,
            sleep = sleep,
            sleepStress = stress,
            previousDayStrain = previousDayStrain,
        )
    }
}

private fun recoveryGap(vitals: DayVitals, sleep: DailySleepSummary?): RecoveryGap? = when {
    vitals.hrvRmssdMs == null && vitals.earlierHrvRmssdMs.isEmpty() -> RecoveryGap.NO_HRV
    vitals.earlierHrvRmssdMs.size < CalibrationNights -> RecoveryGap.CALIBRATING
    vitals.hrvRmssdMs == null -> RecoveryGap.NO_HRV
    sleep == null -> RecoveryGap.NO_SLEEP
    else -> null
}

/**
 * Each day's resting heart rate and night HRV with what came before them. The
 * series should reach back [VitalsHistoryDays] before the first day asked for.
 */
fun dailyVitals(
    restingHeartRate: List<DailyRestingHR>,
    hrv: List<HrvSample>,
    sleepSessions: List<SleepData>,
    zone: ZoneId,
): (LocalDate) -> DayVitals {
    val rhrByDay = restingHeartRate.filter { it.bpm > 0 }.associate { it.date to it.bpm }
    val hrvByNight = nightHrv(hrv, sleepSessions, zone)
    val cache = HashMap<LocalDate, DayVitals>()
    return { date ->
        cache.getOrPut(date) {
            val resting = (1..BaselineDays).mapNotNull { rhrByDay[date.minusDays(it)] }
            DayVitals(
                restingHeartRateBpm = rhrByDay[date],
                restingHeartRateBaselineBpm = resting.lowerMedianOrNull(),
                strainRestingBpm = resting.takeIf { it.size >= StrainRestingDays }?.average(),
                hrvRmssdMs = hrvByNight[date],
                earlierHrvRmssdMs = (HrvHistoryDays downTo 1L).mapNotNull { hrvByNight[date.minusDays(it)] },
            )
        }
    }
}

/**
 * The HRV of each night, by the day it ended on: the mean of the readings inside the main sleep. A band that
 * writes one figure a day may stamp it outside the night, so a day's only reading counts as its night's;
 * several readings by day alone say nothing of the night.
 */
fun nightHrv(samples: List<HrvSample>, sleepSessions: List<SleepData>, zone: ZoneId): Map<LocalDate, Double> {
    val readings = samples.filter { it.rmssdMs > 0.0 }
    val inside = mainSleepPerNight(sleepSessions, zone).mapNotNull { (date, night) ->
        readings.filter { it.time >= night.startTime && it.time <= night.endTime }
            .meanOfOrNull { it.rmssdMs }
            ?.let { date to it }
    }.toMap()
    val single = readings.groupBy { it.time.atZone(zone).toLocalDate() }
        .filterValues { it.size == 1 }
        .mapValues { (_, day) -> day.single().rmssdMs }
    return single + inside
}

/**
 * The year's highest measured heart rate, when it says more than the age does: one below the age-predicted
 * maximum only means that the year had no all-out effort.
 */
fun measuredMaxAbovePredicted(measuredMaxBpm: Int?, profile: BodyProfile, today: LocalDate = LocalDate.now()): Int? {
    val normalized = profile.normalized(today)
    val predicted = normalized.ageYears(today)?.let { ageMaxHeartRate(it, normalized.sex) }
    return measuredMaxBpm?.takeIf { predicted == null || it > predicted }
}

/** The mean of the values that are there; null when none is. */
fun <T> List<T>.meanOfOrNull(selector: (T) -> Double?): Double? =
    mapNotNull(selector).takeIf { it.isNotEmpty() }?.average()
