package tech.mmarca.openvitals.domain.daily

import java.time.Duration
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import tech.mmarca.healthcalculations.model.SleepData
import tech.mmarca.healthcalculations.model.asleepDurationMs

/*
 * The home screen's plan: a few goals followed from what is recorded, and
 * tonight's bedtime. Same placement note as DailyRings.kt.
 */

enum class PlanGoalKind {
    /** Last night's sleep, in minutes. */
    SLEEP,

    /** Minutes in zones 4 and 5 over the last seven days. */
    HIGH_ZONES,

    /** The day's steps. */
    STEPS,

    /** The hour before last night's sleep without the phone's screen: 1 or 0. */
    NO_NIGHT_SCREEN,
}

data class PlanGoal(val kind: PlanGoalKind, val value: Double?, val target: Double) {
    /** 0 to 1; 0 while nothing is recorded. */
    val progress: Double get() = if (value == null || target <= 0.0) 0.0 else (value / target).coerceIn(0.0, 1.0)
    val done: Boolean get() = value != null && value >= target
}

data class DayPlan(val goals: List<PlanGoal>) {
    /** The mean progress of the goals that something is known about. */
    val percent: Int
        get() = goals.filter { it.value != null }
            .takeIf { it.isNotEmpty() }
            ?.let { known -> (known.sumOf { it.progress } / known.size * 100).toInt() }
            ?: 0
}

/** The World Health Organization's weekly minimum of vigorous activity for an adult. */
const val WeeklyHighZoneMinutes = 75.0

/** Days the zone goal counts, the day itself included. */
const val PlanWeekDays = 7L

/** [day]'s plan; [recent] holds the days before it too. [nightScreen] is null when nobody knows. */
fun dayPlan(
    day: DailyMetricValues,
    recent: List<DailyMetricValues>,
    sleepGoal: Duration,
    stepsGoal: Double,
    nightScreen: Boolean?,
): DayPlan {
    val weekStart = day.date.minusDays(PlanWeekDays - 1)
    val highZones = recent
        .filter { !it.date.isBefore(weekStart) && !it.date.isAfter(day.date) }
        .mapNotNull { it[DailyMetric.HIGH_ZONES] }
    return DayPlan(
        listOf(
            PlanGoal(PlanGoalKind.SLEEP, day[DailyMetric.SLEEP_TIME], sleepGoal.toMinutes().toDouble()),
            PlanGoal(PlanGoalKind.HIGH_ZONES, highZones.takeIf { it.isNotEmpty() }?.sum(), WeeklyHighZoneMinutes),
            PlanGoal(PlanGoalKind.STEPS, day[DailyMetric.STEPS], stepsGoal),
            PlanGoal(PlanGoalKind.NO_NIGHT_SCREEN, nightScreen?.let { if (it) 0.0 else 1.0 }, 1.0),
        ),
    )
}

/** Tonight: when to be in bed to have slept the need by the wake time. */
data class TonightSleep(
    val bedtime: LocalTime,
    val wakeTime: LocalTime,
    val need: Duration,
    /** The wake time is the phone's next alarm, not the usual one. */
    val wakeIsAlarm: Boolean,
)

/** An alarm further away than this is not tomorrow morning's. */
private val AlarmReach: Duration = Duration.ofHours(20)

/** Nights the usual wake time is taken over. */
private const val WakeTimeNights = 7

/**
 * The need is [calculateSleepNeed]'s for tonight, with today's strain so far.
 * The wake time is [nextAlarm] when it is close enough to be tomorrow's, else
 * the mean of the last nights. Null without either. [nights] are the main
 * sleeps, in any order.
 */
fun tonightSleep(
    now: Instant,
    nextAlarm: Instant?,
    nights: List<SleepData>,
    sleepGoal: Duration,
    todayStrain: Double?,
    zone: ZoneId,
): TonightSleep? {
    val recent = nights.sortedByDescending { it.endTime }
    val alarm = nextAlarm?.takeIf { it.isAfter(now) && Duration.between(now, it) <= AlarmReach }
    val wakeTime = alarm?.atZone(zone)?.toLocalTime()
        ?: recent.take(WakeTimeNights)
            .map { it.endTime.atZone(zone).toLocalTime().toSecondOfDay().toLong() }
            .takeIf { it.isNotEmpty() }
            ?.average()
            ?.let { LocalTime.ofSecondOfDay(it.toLong()) }
        ?: return null
    val need = calculateSleepNeed(sleepGoal, todayStrain, recent.map { Duration.ofMillis(it.asleepDurationMs()) }).total
    return TonightSleep(
        bedtime = wakeTime.minus(need).withSecond(0).withNano(0),
        wakeTime = wakeTime.withSecond(0).withNano(0),
        need = need,
        wakeIsAlarm = alarm != null,
    )
}
