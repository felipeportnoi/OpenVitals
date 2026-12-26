package tech.mmarca.openvitals.domain.daily

import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId
import tech.mmarca.healthcalculations.insights.StrengthAnalysis
import tech.mmarca.healthcalculations.model.ExerciseData
import tech.mmarca.healthcalculations.model.HeartRateSample
import tech.mmarca.healthcalculations.model.SleepData

/** What was recorded over a run of days, each figure keyed by its day; a day missing from a map has none. */
data class DailyHistoryInputs(
    /** The days wanted, oldest first. */
    val dates: List<LocalDate>,
    /** Each day's resting heart rate and HRV with their baselines. */
    val vitals: (LocalDate) -> DayVitals,
    val respiratoryRate: Map<LocalDate, Double> = emptyMap(),
    val oxygenSaturation: Map<LocalDate, Double> = emptyMap(),
    val skinTemperature: Map<LocalDate, Double> = emptyMap(),
    val steps: Map<LocalDate, Long> = emptyMap(),
    val calories: Map<LocalDate, Double> = emptyMap(),
    val workouts: List<ExerciseData> = emptyList(),
    /** Reaching back a week before the first date, for the debt and the consistency. */
    val sleepSessions: List<SleepData>,
    /** Empty when the run is too long to read every sample; the metrics that need them stay empty. */
    val heartRate: List<HeartRateSample> = emptyList(),
    val zoneLowerBpm: List<Int>? = null,
    val sleepGoal: Duration,
    val zone: ZoneId,
)

/** Everything about one day: its rings and its figures. */
data class HistoryDay(
    val rings: DayRings,
    val sleepStress: SleepStress?,
    val metrics: DailyMetricValues,
) {
    val date: LocalDate get() = rings.date
    val sleepScore: Int? get() = metrics[DailyMetric.SLEEP_SCORE]?.toInt()
}

/**
 * Each of the days' rings and figures, oldest first. The one place a daily
 * figure is worked out, so the home screen, a ring's screen and a trend show
 * the same number for the same day. One step apart: without the heart rate
 * samples a night's need has no strain extra and its mark no stress.
 */
fun buildDailyHistory(inputs: DailyHistoryInputs): List<HistoryDay> {
    val rings = calculateDayRings(
        dates = inputs.dates,
        vitals = inputs.vitals,
        heartRate = inputs.heartRate,
        zoneLowerBpm = inputs.zoneLowerBpm,
        sleepSessions = inputs.sleepSessions,
        sleepGoal = inputs.sleepGoal,
        zone = inputs.zone,
    )
    val strengthMinutes = inputs.workouts
        .filter { it.exerciseType in StrengthAnalysis.EXERCISE_TYPES }
        .groupBy { it.startTime.atZone(inputs.zone).toLocalDate() }
        .mapValues { (_, sessions) -> sessions.sumOf { it.durationMs } / MillisPerMinute }
    val samplesByNight = inputs.heartRate.groupBy { it.time.atZone(inputs.zone).toLocalDate() }
    return rings.map { day ->
        val stress = day.sleep?.let { sleep ->
            // A night spans two dates at most.
            sleepStress(
                samples = samplesByNight[day.date.minusDays(1)].orEmpty() + samplesByNight[day.date].orEmpty(),
                start = sleep.bedtime,
                end = sleep.wakeTime,
                restingBpm = day.vitals.restingHeartRateBpm ?: day.vitals.restingHeartRateBaselineBpm,
            )
        }
        HistoryDay(
            rings = day,
            sleepStress = stress,
            metrics = DailyMetricValues(
                date = day.date,
                values = buildMap {
                    putSleep(day.sleep, stress)
                    putRecovery(day, inputs)
                    putStrain(day, inputs, strengthMinutes[day.date])
                },
            ),
        )
    }
}

private fun MutableMap<DailyMetric, Double>.putSleep(sleep: DailySleepSummary?, stress: SleepStress?) {
    if (sleep == null) return
    sleepScore(sleep, stress?.highPercent)?.let { put(DailyMetric.SLEEP_SCORE, it.toDouble()) }
    put(DailyMetric.SLEEP_TIME, sleep.asleep.seconds / 60.0)
    put(DailyMetric.SLEEP_VS_NEED, sleep.performance * 100.0)
    sleep.consistencyPercent?.let { put(DailyMetric.SLEEP_CONSISTENCY, it.toDouble()) }
    sleep.efficiencyPercent?.let { put(DailyMetric.SLEEP_EFFICIENCY, it) }
    sleep.stages?.let { put(DailyMetric.RESTORATIVE_SLEEP, (it.deepMinutes + it.remMinutes).toDouble()) }
    stress?.let { put(DailyMetric.SLEEP_STRESS, it.highPercent) }
}

private fun MutableMap<DailyMetric, Double>.putRecovery(day: DayRings, inputs: DailyHistoryInputs) {
    day.recovery?.let { put(DailyMetric.RECOVERY, it.score.toDouble()) }
    day.vitals.hrvRmssdMs?.takeIf { it > 0.0 }?.let { put(DailyMetric.HRV, it) }
    day.vitals.restingHeartRateBpm?.takeIf { it > 0 }?.let { put(DailyMetric.RESTING_HEART_RATE, it.toDouble()) }
    inputs.respiratoryRate[day.date]?.takeIf { it > 0.0 }?.let { put(DailyMetric.RESPIRATORY_RATE, it) }
    inputs.oxygenSaturation[day.date]?.takeIf { it > 0.0 }?.let { put(DailyMetric.OXYGEN_SATURATION, it) }
    // A difference from a baseline: zero and below are real values.
    inputs.skinTemperature[day.date]?.let { put(DailyMetric.SKIN_TEMPERATURE, it) }
}

private fun MutableMap<DailyMetric, Double>.putStrain(
    day: DayRings,
    inputs: DailyHistoryInputs,
    strengthMinutes: Double?,
) {
    day.strain?.let { strain ->
        put(DailyMetric.STRAIN, strain.strain)
        put(DailyMetric.MODERATE_ZONES, strain.zoneMinutes.moderateMinutes())
        put(DailyMetric.HIGH_ZONES, strain.zoneMinutes.highMinutes())
    }
    strengthMinutes?.let { put(DailyMetric.STRENGTH_TIME, it) }
    inputs.steps[day.date]?.takeIf { it > 0 }?.let { put(DailyMetric.STEPS, it.toDouble()) }
    inputs.calories[day.date]?.takeIf { it > 0.0 }?.let { put(DailyMetric.CALORIES, it) }
}

private fun List<Double>.moderateMinutes(): Double = getOrElse(1) { 0.0 } + getOrElse(2) { 0.0 }
private fun List<Double>.highMinutes(): Double = getOrElse(3) { 0.0 } + getOrElse(4) { 0.0 }

private const val MillisPerMinute = 60_000.0
