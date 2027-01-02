package tech.mmarca.openvitals.domain.daily

import java.time.Duration
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import tech.mmarca.healthcalculations.model.SleepData
import tech.mmarca.healthcalculations.model.asleepDurationMs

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
