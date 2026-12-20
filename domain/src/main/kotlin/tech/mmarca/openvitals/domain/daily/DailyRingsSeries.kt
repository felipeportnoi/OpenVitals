package tech.mmarca.openvitals.domain.daily

import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId
import tech.mmarca.healthcalculations.insights.HeartRateZones
import tech.mmarca.healthcalculations.model.DailyHrv
import tech.mmarca.healthcalculations.model.DailyRestingHR
import tech.mmarca.healthcalculations.model.HeartRateSample
import tech.mmarca.healthcalculations.model.SleepData
import tech.mmarca.healthcalculations.stats.lowerMedianOrNull
import tech.mmarca.openvitals.domain.dashboard.DashboardAggregator

/*
 * The three rings for a run of days: the Today screen asks for one, the
 * trends for a week or a month. Same placement note as DailyRings.kt.
 */

/** The heart figures recovery reads for one day. */
data class DayVitals(
    val restingHeartRateBpm: Long? = null,
    val restingHeartRateBaselineBpm: Long? = null,
    val hrvRmssdMs: Double? = null,
    val hrvBaselineRmssdMs: Double? = null,
)

data class DayRings(
    val date: LocalDate,
    val vitals: DayVitals,
    val recovery: RecoveryScore?,
    /** Null without zones or without two heart rate readings in the day. */
    val strain: StrainScore?,
    /** Heart rate readings inside the day. */
    val heartRateSampleCount: Int,
    val sleep: DailySleepSummary?,
    /** The day before's strain, which adds to the night's need; null as [strain] is. */
    val previousDayStrain: StrainScore? = null,
)

/** Days before a day that its resting heart rate and HRV baselines are taken over, as on the dashboard. */
const val BaselineDays = 28L

/**
 * The rings of each of [dates]. [heartRate] should start the day before the
 * first date, so its strain can add to that night's need; [sleepSessions]
 * should reach back a week before it, for the debt and the consistency.
 */
fun calculateDayRings(
    dates: List<LocalDate>,
    vitals: (LocalDate) -> DayVitals,
    heartRate: List<HeartRateSample>,
    zoneLowerBpm: List<Int>?,
    sleepSessions: List<SleepData>,
    sleepGoal: Duration,
    zone: ZoneId,
): List<DayRings> {
    val samplesByDay = heartRate
        .sortedBy { it.time }
        .groupBy { it.time.atZone(zone).toLocalDate() }
    val strainCache = HashMap<LocalDate, StrainScore?>()
    fun strainOf(date: LocalDate): StrainScore? = strainCache.getOrPut(date) {
        val samples = samplesByDay[date].orEmpty()
        if (zoneLowerBpm == null || samples.size < 2) null
        else calculateStrain(HeartRateZones.timeInZones(samples, zoneLowerBpm))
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
        DayRings(
            date = date,
            vitals = dayVitals,
            recovery = calculateRecovery(
                RecoveryInputs(
                    hrvRmssdMs = dayVitals.hrvRmssdMs,
                    hrvBaselineRmssdMs = dayVitals.hrvBaselineRmssdMs,
                    restingHeartRateBpm = dayVitals.restingHeartRateBpm,
                    restingHeartRateBaselineBpm = dayVitals.restingHeartRateBaselineBpm,
                    sleepPerformance = sleep?.performance,
                ),
            ),
            strain = strainOf(date),
            heartRateSampleCount = samplesByDay[date]?.size ?: 0,
            sleep = sleep,
            previousDayStrain = previousDayStrain,
        )
    }
}

/**
 * Each day's resting heart rate and HRV with its baseline: the lower median of
 * the resting rates and the median of the HRV values of the [BaselineDays]
 * days before, the dashboard's rule. The series should reach back that far
 * before the first day asked for.
 */
fun dailyVitalsWithBaselines(
    restingHeartRate: List<DailyRestingHR>,
    hrv: List<DailyHrv>,
): (LocalDate) -> DayVitals {
    val rhrByDay = restingHeartRate.filter { it.bpm > 0 }.associate { it.date to it.bpm }
    val hrvByDay = hrv.filter { it.rmssdMs > 0.0 }.associate { it.date to it.rmssdMs }
    return { date ->
        val window = (1..BaselineDays).map { date.minusDays(it) }
        DayVitals(
            restingHeartRateBpm = rhrByDay[date],
            restingHeartRateBaselineBpm = window.mapNotNull { rhrByDay[it] }.lowerMedianOrNull(),
            hrvRmssdMs = hrvByDay[date],
            hrvBaselineRmssdMs = with(DashboardAggregator) {
                window.mapNotNull { hrvByDay[it] }.medianDoubleValuesOrNull()
            },
        )
    }
}

/** The mean of the values that are there; null when none is. */
fun <T> List<T>.meanOfOrNull(selector: (T) -> Double?): Double? =
    mapNotNull(selector).takeIf { it.isNotEmpty() }?.average()
