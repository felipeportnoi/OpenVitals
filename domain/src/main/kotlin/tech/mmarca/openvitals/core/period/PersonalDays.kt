package tech.mmarca.openvitals.core.period

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

/** When one day ends and the next begins. */
enum class DayTurn { WHEN_I_SLEEP, AT_MIDNIGHT }

/** What the user chose, for code below the preferences. */
fun interface DayTurnChoice {
    fun chosen(): DayTurn
}

/**
 * Where each of the user's days begins. A day starts when its night did, when that was after midnight, and
 * at [LatestTurn] at most: with no sleep the evening goes on until then. A night begun before midnight, and
 * days nobody tracked sleep on, start at midnight. So the days follow one another without a gap or an
 * overlap, and the days' sums are the sum of the records.
 *
 * A start is moved up to the whole hour, so that it falls between the hour totals: whoever it moves is asleep.
 */
data class PersonalDays(
    /** When the night that ended on each day began. */
    val nights: Map<LocalDate, Instant> = emptyMap(),
    val turn: DayTurn = DayTurn.WHEN_I_SLEEP,
) {
    fun startOf(date: LocalDate, zone: ZoneId = ZoneId.systemDefault(), now: Instant? = null): Instant {
        val midnight = date.atStartOfDay(zone).toInstant()
        if (turn == DayTurn.AT_MIDNIGHT || nights.isEmpty()) return midnight
        val latest = date.atTime(LatestTurn).atZone(zone).toInstant()
        val night = nights[date]
        return when {
            night != null && !night.isAfter(midnight) -> midnight
            night != null -> minOf(wholeHourAfter(midnight, night), latest)
            // A day to come has no night yet; it starts at midnight until that midnight passes.
            (now ?: Instant.now()).isBefore(midnight) -> midnight
            isTracked(date) -> latest
            else -> midnight
        }
    }

    /** The start of the day after. */
    fun endOf(date: LocalDate, zone: ZoneId = ZoneId.systemDefault(), now: Instant? = null): Instant =
        startOf(date.plusDays(1), zone, now)

    /** The day [moment] belongs to. */
    fun dayOf(moment: Instant, zone: ZoneId = ZoneId.systemDefault(), now: Instant? = null): LocalDate {
        val date = moment.atZone(zone).toLocalDate()
        return if (moment.isBefore(startOf(date, zone, now))) date.minusDays(1) else date
    }

    /** The day it is at [now]: still yesterday for who has not slept. */
    fun today(now: Instant = Instant.now(), zone: ZoneId = ZoneId.systemDefault()): LocalDate = dayOf(now, zone, now)

    /** True when [date] is a calendar day, from one midnight to the next. */
    fun isCalendarDay(date: LocalDate, zone: ZoneId = ZoneId.systemDefault()): Boolean =
        startOf(date, zone) == date.atStartOfDay(zone).toInstant() &&
            endOf(date, zone) == date.plusDays(1).atStartOfDay(zone).toInstant()

    /** True while the day at [now] depends on sleep nobody has read yet. */
    fun isTodayUnknown(now: Instant = Instant.now(), zone: ZoneId = ZoneId.systemDefault()): Boolean =
        turn == DayTurn.WHEN_I_SLEEP && nights.isEmpty() && now.atZone(zone).toLocalTime().isBefore(LatestTurn)

    private fun isTracked(date: LocalDate): Boolean = (1..TrackedWithinDays).any { date.minusDays(it) in nights }

    private fun wholeHourAfter(midnight: Instant, moment: Instant): Instant {
        val hour = Duration.ofHours(1).toMillis()
        val past = Duration.between(midnight, moment).toMillis()
        return midnight.plusMillis((past + hour - 1) / hour * hour)
    }

    companion object {
        /** Without sleep the day goes on until this whole hour and no further. The one place to change it. */
        val LatestTurn: LocalTime = LocalTime.of(6, 0)

        /** Without a night in this many days before, a day without one says nothing of being awake. */
        private const val TrackedWithinDays = 7L

        /** Every day from midnight to midnight. */
        val Calendar = PersonalDays(turn = DayTurn.AT_MIDNIGHT)

        private val state = MutableStateFlow(PersonalDays())

        /** The user's days as far as their sleep is known; every screen reads them here. */
        val flow: StateFlow<PersonalDays> = state.asStateFlow()
        val current: PersonalDays get() = state.value

        fun update(days: PersonalDays) {
            state.value = days
        }
    }
}

/** The day it is for the user. */
fun currentDay(): LocalDate = PersonalDays.current.today()

/** The user's day this moment belongs to. */
fun Instant.personalDay(zone: ZoneId = ZoneId.systemDefault()): LocalDate = PersonalDays.current.dayOf(this, zone)

fun LocalDate.personalStart(zone: ZoneId = ZoneId.systemDefault()): Instant = PersonalDays.current.startOf(this, zone)

fun LocalDate.personalEnd(zone: ZoneId = ZoneId.systemDefault()): Instant = PersonalDays.current.endOf(this, zone)

private class CalendarDaysElement : AbstractCoroutineContextElement(CalendarDaysElement) {
    companion object Key : CoroutineContext.Key<CalendarDaysElement>
}

/**
 * Reads days from midnight to midnight, whatever the user's setting: for what is written to Health Connect
 * or kept by the calendar day, and for other apps.
 */
suspend fun <T> withCalendarDays(block: suspend CoroutineScope.() -> T): T = withContext(CalendarDaysElement(), block)

/** The days a read should use here: the user's, or the calendar's under [withCalendarDays]. */
suspend fun daysForReading(): PersonalDays =
    if (currentCoroutineContext()[CalendarDaysElement] != null) PersonalDays.Calendar else PersonalDays.current
