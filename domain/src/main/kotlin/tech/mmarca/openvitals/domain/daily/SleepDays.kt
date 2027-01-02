package tech.mmarca.openvitals.domain.daily

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import tech.mmarca.healthcalculations.insights.OvernightHrvInput
import tech.mmarca.healthcalculations.insights.SleepScoreEstimate
import tech.mmarca.healthcalculations.insights.SleepScoreLookbackDays
import tech.mmarca.healthcalculations.insights.calculateSleepScore
import tech.mmarca.healthcalculations.model.MERGED_NIGHT_ID_PREFIX
import tech.mmarca.healthcalculations.model.SleepData
import tech.mmarca.healthcalculations.model.SleepNapGap
import tech.mmarca.healthcalculations.model.asleepDurationMs
import tech.mmarca.healthcalculations.model.dailySleepSummary
import tech.mmarca.healthcalculations.model.sleepSessionsUnionMs
import tech.mmarca.healthcalculations.preferences.SleepWindow
import tech.mmarca.openvitals.core.period.DayTurn
import tech.mmarca.openvitals.core.period.PersonalDays

/*
 * Which sleep is a day's night and which are its naps, at any hour: what the source (Zepp, the strap, a watch)
 * recorded is filed on the day it ended, and the longest stretch of that day is its night. One rule for every
 * screen, widget and report. The limits below are app heuristics.
 */

/** Waking for up to this long never ends a stretch of sleep. */
private val ShortWaking: Duration = Duration.ofHours(1)

/** Up to [SleepNapGap] awake still leaves one night, when both parts are at least this long and sleep resumed before [MorningEnd]. */
private val NightPart: Duration = Duration.ofMinutes(90)
private val MorningEnd: LocalTime = LocalTime.of(10, 0)

/** Less sleep than this is a nap, whatever the hour: too little to call it the night. */
private val ShortestNight: Duration = Duration.ofHours(1)

/** The sleep that ended on [date]; [night] is null when none of it was long enough. */
data class SleepDay(
    val date: LocalDate,
    /** The night as one, a night slept in parts included. */
    val night: SleepData?,
    val nightSessions: List<SleepData>,
    val naps: List<SleepData>,
)

/** Every day some sleep ended on. Each session is in one day, once. */
fun sleepDays(sessions: List<SleepData>, zone: ZoneId): Map<LocalDate, SleepDay> =
    stretches(sessions, zone)
        .groupBy { stretch -> stretch.maxBy { it.endTime }.let { it.endTime.atZone(it.endZoneOffset ?: zone).toLocalDate() } }
        .mapValues { (date, stretches) ->
            val nights = stretches.associateWith { nightOf(it, date, zone) }
            val main = nights.entries
                .filter { (_, night) -> night != null && night.asleepDurationMs() >= ShortestNight.toMillis() }
                .maxByOrNull { (_, night) -> checkNotNull(night).asleepDurationMs() }
            SleepDay(
                date = date,
                night = main?.value,
                nightSessions = main?.key.orEmpty(),
                naps = stretches.filterNot { it === main?.key }.flatten().sortedBy { it.startTime },
            )
        }

/** The night of each day, newest first, keyed by the day it ended on. */
fun mainSleepPerNight(sessions: List<SleepData>, zone: ZoneId): Map<LocalDate, SleepData> =
    sleepDays(sessions, zone).values
        .mapNotNull { day -> day.night?.let { day.date to it } }
        .toMap()
        .toSortedMap(compareByDescending { it })

/** When the night of [date] began; the evening before when it is not known. Where a day's overnight readings start. */
fun nightStart(date: LocalDate, night: SleepData?, zone: ZoneId): Instant =
    night?.startTime ?: date.minusDays(1).atTime(18, 0).atZone(zone).toInstant()

/** [date]'s sleep score from its night and those of the week before. */
fun nightScore(
    date: LocalDate,
    nights: Map<LocalDate, SleepData>,
    zone: ZoneId,
    ageYears: Int? = null,
    overnightHrv: OvernightHrvInput? = null,
): SleepScoreEstimate = calculateSleepScore(
    session = nights[date],
    previousSessions = (SleepScoreLookbackDays - 1 downTo 1).mapNotNull { nights[date.minusDays(it)] },
    zone = zone,
    ageYears = ageYears,
    overnightHrv = overnightHrv,
)

private fun stretches(sessions: List<SleepData>, zone: ZoneId): List<List<SleepData>> {
    val stretches = mutableListOf<MutableList<SleepData>>()
    sessions.sortedWith(compareBy<SleepData> { it.startTime }.thenBy { it.endTime }).forEach { session ->
        val open = stretches.lastOrNull()
        if (open != null && continues(open, session, zone)) open += session else stretches += mutableListOf(session)
    }
    return stretches
}

private fun continues(stretch: List<SleepData>, next: SleepData, zone: ZoneId): Boolean {
    val awake = Duration.between(stretch.maxOf { it.endTime }, next.startTime)
    return when {
        awake <= ShortWaking -> true
        awake > SleepNapGap -> false
        next.startTime.atZone(next.startZoneOffset ?: zone).toLocalTime() >= MorningEnd -> false
        else -> sleepSessionsUnionMs(stretch) >= NightPart.toMillis() && sleepSessionsUnionMs(listOf(next)) >= NightPart.toMillis()
    }
}

/** [stretch] as one session, joined by the shared calculation; its window is the day from the hour the stretch began. */
private fun nightOf(stretch: List<SleepData>, date: LocalDate, zone: ZoneId): SleepData? {
    val start: LocalDateTime = stretch.minOf { it.startTime }.atZone(zone).toLocalDateTime()
    return dailySleepSummary(stretch, start.toLocalDate().plusDays(1), SleepWindow(start.hour, start.hour), zone)
        ?.let { if (it.id.startsWith(MERGED_NIGHT_ID_PREFIX)) it.copy(id = MERGED_NIGHT_ID_PREFIX + date) else it }
}

/** The user's days, from the sleep that ends each of them. */
fun personalDays(sessions: List<SleepData>, turn: DayTurn, zone: ZoneId): PersonalDays =
    PersonalDays(mainSleepPerNight(sessions, zone).mapValues { (_, night) -> night.startTime }, turn)
