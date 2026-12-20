package tech.mmarca.openvitals.domain.daily

import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import tech.mmarca.healthcalculations.model.SleepData

/*
 * Two figures of the Sleep area: how much of last night was deep and REM
 * sleep, and how regular the schedule has been. Same placement note as
 * DailyRings.kt.
 */

/** Nights the regularity reads, and the fewest it measures. */
const val RegularityNights = 7
const val MinRegularityNights = 4

private const val MinutesPerDay = 24 * 60

/** The Sleep area's figures beyond the dashboard's: null where there is nothing to show. */
data class SleepQualityFigures(
    /** Whether a main sleep ended today. */
    val hasLastNight: Boolean = false,
    /** Deep plus REM over the time asleep, 0-100; null without a night or without stages. */
    val restorativePercent: Double? = null,
    /** Standard deviation of the sleep midpoint, in minutes; null with fewer than [MinRegularityNights] nights. */
    val midpointSpreadMinutes: Double? = null,
)

/**
 * Deep plus REM as a percentage of the time asleep in [night], or null when
 * the session has no sleep stages.
 */
fun restorativeSleepPercent(night: SleepData): Double? {
    val stages = stageMinutes(night.stages) ?: return null
    if (stages.asleepMinutes == 0) return null
    return (stages.deepMinutes + stages.remMinutes) * 100.0 / stages.asleepMinutes
}

/**
 * The standard deviation, in minutes, of the midpoint of the last
 * [RegularityNights] of [nights] (newest first), or null with fewer than
 * [MinRegularityNights]. The midpoints are clock times, so they are measured
 * from their circular mean: 23:50 and 00:10 sit 20 minutes apart.
 */
fun sleepMidpointSpreadMinutes(nights: List<SleepData>, zone: ZoneId): Double? {
    val recent = nights.take(RegularityNights)
    if (recent.size < MinRegularityNights) return null
    val midpoints = recent.map { midpointMinuteOfDay(it, zone) }
    val angles = midpoints.map { it * 2 * PI / MinutesPerDay }
    val meanAngle = atan2(angles.sumOf { sin(it) }, angles.sumOf { cos(it) })
    val meanMinute = meanAngle * MinutesPerDay / (2 * PI)
    val deviations = midpoints.map { wrapToHalfDay(it - meanMinute) }
    return sqrt(deviations.sumOf { it * it } / deviations.size)
}

/** Both figures for the night that ended on [today], from the main sessions of each night. */
fun sleepQualityFigures(sessions: List<SleepData>, today: LocalDate, zone: ZoneId): SleepQualityFigures {
    val nights = mainSleepPerNight(sessions, zone).filterKeys { !it.isAfter(today) }
    val lastNight = nights[today]
    return SleepQualityFigures(
        hasLastNight = lastNight != null,
        restorativePercent = lastNight?.let(::restorativeSleepPercent),
        midpointSpreadMinutes = sleepMidpointSpreadMinutes(nights.values.toList(), zone),
    )
}

/** The local clock minute, 0 until 1440, halfway between falling asleep and waking. */
private fun midpointMinuteOfDay(night: SleepData, zone: ZoneId): Double {
    val half = Duration.between(night.startTime, night.endTime).dividedBy(2)
    val local = night.startTime.plus(half).atZone(night.endZoneOffset ?: night.startZoneOffset ?: zone)
    return local.hour * 60.0 + local.minute + local.second / 60.0
}

/** [minutes] moved into -720 until 720, the short way round the clock. */
private fun wrapToHalfDay(minutes: Double): Double {
    val wrapped = ((minutes % MinutesPerDay) + MinutesPerDay) % MinutesPerDay
    return if (wrapped >= MinutesPerDay / 2) wrapped - MinutesPerDay else wrapped
}
