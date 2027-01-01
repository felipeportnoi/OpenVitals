package tech.mmarca.openvitals.features.today

import androidx.compose.runtime.Immutable
import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import tech.mmarca.healthcalculations.model.ExerciseData
import tech.mmarca.openvitals.domain.daily.DailyCoaching
import tech.mmarca.openvitals.domain.daily.DailyMetric
import tech.mmarca.openvitals.domain.daily.DayPlan
import tech.mmarca.openvitals.domain.daily.HealthMonitor
import tech.mmarca.openvitals.domain.daily.HistoryDay
import tech.mmarca.openvitals.domain.daily.JournalAnswer
import tech.mmarca.openvitals.domain.daily.JournalFactor
import tech.mmarca.openvitals.domain.daily.MetricStanding
import tech.mmarca.openvitals.domain.daily.RecoveryGap
import tech.mmarca.openvitals.domain.daily.RecoveryScore
import tech.mmarca.openvitals.domain.daily.StrainScore
import tech.mmarca.openvitals.domain.daily.DailySleepSummary
import tech.mmarca.openvitals.domain.daily.StressDay
import tech.mmarca.openvitals.domain.daily.TonightSleep
import tech.mmarca.openvitals.domain.daily.buildDailyHistory
import tech.mmarca.openvitals.domain.daily.calculateStrain
import tech.mmarca.openvitals.domain.daily.coachDay
import tech.mmarca.openvitals.domain.daily.dayPlan
import tech.mmarca.openvitals.domain.daily.healthMonitor
import tech.mmarca.openvitals.domain.daily.isNightScreen
import tech.mmarca.openvitals.domain.daily.latestByDayAndFactor
import tech.mmarca.openvitals.domain.daily.mainSleepPerNight
import tech.mmarca.openvitals.domain.daily.measuredStressDay
import tech.mmarca.openvitals.domain.daily.optimalStrainRange
import tech.mmarca.openvitals.domain.daily.resolveJournalValue
import tech.mmarca.openvitals.domain.daily.standingOf
import tech.mmarca.openvitals.domain.daily.strengthByDay
import tech.mmarca.openvitals.domain.daily.stressDay
import tech.mmarca.openvitals.domain.daily.tonightSleep

/** Why the strain ring is empty. */
enum class StrainGap {
    /** No heart rate in the day. */
    NO_HEART_RATE,

    /** Neither an age nor a maximum heart rate. */
    NO_ZONES,

    /** Too few days with a resting heart rate to know what is usual. */
    CALIBRATING,
}

/** One line of the day's activities: the night or a workout. */
@Immutable
data class DayActivity(
    /** The workout to open; null for the night. */
    val workoutId: String?,
    val title: String?,
    val exerciseType: Int?,
    val start: Instant,
    val end: Instant,
    /** The workout's own strain; null for the night, or with no heart rate in it. */
    val strain: Double?,
    val duration: Duration,
)

/** A day of the journal's week strip. */
@Immutable
data class JournalDay(val date: LocalDate, val answered: Boolean)

/** What the home screen compares, once the days before are read. */
@Immutable
data class TodayComparison(
    val standings: Map<DailyMetric, MetricStanding>,
    val monitor: HealthMonitor,
    val plan: DayPlan,
)

/** The home screen: the day's three rings and what sits under them, ready to draw. */
@Immutable
data class TodayDisplay(
    val day: HistoryDay,
    val strainGap: StrainGap? = null,
    val optimalStrain: ClosedFloatingPointRange<Double>? = null,
    val coaching: DailyCoaching? = null,
    val activities: List<DayActivity> = emptyList(),
    val stress: StressDay? = null,
    val heartRate: HeartRateDay? = null,
    val journalWeek: List<JournalDay> = emptyList(),
    /** Only on today's page. */
    val tonight: TonightSleep? = null,
    val comparison: TodayComparison? = null,
) {
    val isCalibrating: Boolean get() = day.rings.recoveryGap == RecoveryGap.CALIBRATING
    val recovery: RecoveryScore? get() = day.rings.recovery
    val strain: StrainScore? get() = day.rings.strain
    val sleep: DailySleepSummary? get() = day.rings.sleep
}

/** What [buildTodayDisplay] reads. */
data class TodayInputs(
    val date: LocalDate,
    val now: Instant,
    val reads: HistoryReads,
    /** Null until the second step of the load has them. */
    val figures: HistoryFigures? = null,
    val answers: List<JournalAnswer> = emptyList(),
    /** Screen minutes before bed by the evening they belong to; without an evening nobody could tell. */
    val nightScreenMinutes: Map<LocalDate, Long> = emptyMap(),
    val nextAlarm: Instant? = null,
    val stepsGoal: Double,
)

/**
 * The night that ends on [TodayInputs.date] feeds the sleep ring and, through
 * its mark and HRV, recovery; the heart rate of the day feeds strain, and the
 * day before's strain adds to the night's sleep need.
 */
fun buildTodayDisplay(inputs: TodayInputs): TodayDisplay {
    val reads = inputs.reads
    val zone = reads.rings.zone
    val dates = if (inputs.figures == null) listOf(inputs.date) else daysBetween(reads.first, inputs.date)
    val history = buildDailyHistory(reads.toInputs(dates, inputs.figures))
    val day = history.last()
    val rings = day.rings
    val isToday = inputs.date == inputs.now.atZone(zone).toLocalDate()
    val workouts = reads.workouts.filter { it.startTime.atZone(zone).toLocalDate() == inputs.date }
    val dayStart = inputs.date.atStartOfDay(zone).toInstant()
    val nights = mainSleepPerNight(reads.rings.sleepSessions, zone)
    val dayHeartRate = reads.rings.heartRate.filter { !it.time.isBefore(dayStart) }
    val tonight = if (!isToday) {
        null
    } else {
        tonightSleep(
            now = inputs.now,
            nextAlarm = inputs.nextAlarm,
            nights = nights.filterKeys { !it.isAfter(inputs.date) }.values.toList(),
            sleepGoal = reads.rings.sleepGoal,
            todayStrain = rings.strain?.strain,
            zone = zone,
        )
    }
    return TodayDisplay(
        day = day,
        strainGap = when {
            rings.heartRateSampleCount < 2 -> StrainGap.NO_HEART_RATE
            reads.heartScale == null -> StrainGap.NO_ZONES
            rings.vitals.strainRestingBpm == null -> StrainGap.CALIBRATING
            else -> null
        },
        optimalStrain = rings.recovery?.let { optimalStrainRange(it.band) },
        coaching = coachDay(
            recoveryScore = rings.recovery?.score,
            previousDayStrain = rings.previousDayStrain?.strain,
            sleepPerformance = rings.sleep?.performance,
            wakeTime = rings.sleep?.wakeTime?.atZone(zone)?.toLocalTime(),
            sleepNeed = rings.sleep?.need?.total,
        ).let { advice ->
            // One bedtime on the screen: tonight's card also knows the alarm and today's strain.
            if (advice.suggestedBedtime == null || tonight == null) advice else advice.copy(suggestedBedtime = tonight.bedtime)
        },
        activities = dayActivities(rings.sleep, workouts, reads, rings.vitals.strainRestingBpm),
        stress = measuredStressDay(reads.measuredStress, dayHeartRate) ?: stressDay(
            samples = dayHeartRate,
            restingBpm = rings.vitals.restingHeartRateBpm ?: rings.vitals.restingHeartRateBaselineBpm,
            maxBpm = reads.rings.observedMaxBpm,
            workouts = workouts.map { it.startTime..it.endTime },
            sleep = reads.rings.sleepSessions.map { it.startTime..it.endTime },
        )?.takeIf { it.points.isNotEmpty() },
        heartRate = heartRateDay(reads.rings.heartRate, inputs.date, zone),
        journalWeek = journalWeek(inputs.date, inputs.answers),
        tonight = tonight,
        comparison = inputs.figures?.let { comparisonOf(inputs, history) },
    )
}

private fun comparisonOf(inputs: TodayInputs, history: List<HistoryDay>): TodayComparison {
    val days = history.map { it.metrics }
    val evening = inputs.date.minusDays(1)
    val manual = inputs.answers.latestByDayAndFactor()[evening to JournalFactor.NIGHT_SCREEN]?.value
    return TodayComparison(
        standings = DailyMetric.entries.associateWith { standingOf(it, inputs.date, days) },
        monitor = healthMonitor(inputs.date, days),
        plan = dayPlan(
            day = days.last(),
            recent = days,
            sleepGoal = inputs.reads.rings.sleepGoal,
            stepsGoal = inputs.stepsGoal,
            nightScreen = resolveJournalValue(manual, inputs.nightScreenMinutes[evening]?.let(::isNightScreen))?.value,
        ),
    )
}

/** The night first, then the workouts as they came. */
private fun dayActivities(
    sleep: DailySleepSummary?,
    workouts: List<ExerciseData>,
    reads: HistoryReads,
    restingBpm: Double?,
): List<DayActivity> {
    val night = sleep?.let {
        DayActivity(
            workoutId = null,
            title = null,
            exerciseType = null,
            start = it.bedtime,
            end = it.wakeTime,
            strain = null,
            duration = it.asleep,
        )
    }
    return listOfNotNull(night) + workouts.sortedBy { it.startTime }.map { workout ->
        DayActivity(
            workoutId = workout.id,
            title = workout.title?.takeIf { it.isNotBlank() },
            exerciseType = workout.exerciseType,
            start = workout.startTime,
            end = workout.endTime,
            strain = workoutStrain(workout, reads, restingBpm),
            duration = Duration.ofMillis(workout.durationMs),
        )
    }
}

/** The strain [workout] alone adds up to; null without two heart rate readings in it. */
internal fun workoutStrain(workout: ExerciseData, reads: HistoryReads, restingBpm: Double?): Double? {
    val scale = reads.heartScale ?: return null
    val zone = reads.rings.zone
    val samples = reads.rings.heartRate
        .filter { !it.time.isBefore(workout.startTime) && !it.time.isAfter(workout.endTime) }
    val strength = strengthByDay(listOf(workout), zone).values.singleOrNull()?.loadMinutes ?: 0.0
    return calculateStrain(samples, restingBpm ?: return null, scale, strength)?.strain
}

/** Monday to Sunday of [date]'s week: a day counts once one of its questions was answered by hand. */
private fun journalWeek(date: LocalDate, answers: List<JournalAnswer>): List<JournalDay> {
    val answered = answers.latestByDayAndFactor().values.filter { it.value != null }.map { it.date }.toSet()
    val monday = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    return (0L..6L).map { monday.plusDays(it) }.map { JournalDay(it, it in answered) }
}
