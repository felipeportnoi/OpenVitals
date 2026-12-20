package tech.mmarca.openvitals.domain.daily

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import tech.mmarca.healthcalculations.model.SleepData

/*
 * The journal's "screen in the hour before bed", worked out from the phone's
 * own screen-on and screen-off events and the main sleep Health Connect holds.
 * Nothing here is stored: the journal works it out each time it loads.
 */

/**
 * Screen-on minutes in the hour before falling asleep from which the night
 * counts as a screen night. Half the hour, since a band's sleep onset can be
 * off by a good part of it.
 */
const val NightScreenMinutes = 30L

/** How long before falling asleep the screen is watched. */
val NightScreenWindow: Duration = Duration.ofMinutes(60)

/**
 * How far before the window a screen change is looked for, to know whether
 * the screen was already on when the window opened. With no change at all
 * in this span and the window, the phone kept no events for it: nothing is
 * detected rather than a screen-free night.
 */
val ScreenStateLookback: Duration = Duration.ofHours(12)

/** The screen turning on ([interactive]) or off at [time]. */
data class ScreenStateChange(val time: Instant, val interactive: Boolean)

/**
 * The journal day a sleep starting at [start] belongs to: the evening it
 * starts on, so a sleep from 00:30 to noon belongs to the day before.
 */
fun journalEveningOf(start: Instant, zone: ZoneId): LocalDate {
    val local = start.atZone(zone)
    return if (local.hour < 12) local.toLocalDate().minusDays(1) else local.toLocalDate()
}

/**
 * Screen-on time between [from] and [to], from [changes] in any order. The
 * state at [from] is the last change before it, or, with none in the
 * lookback, the opposite of the first change inside the span. Null when
 * there is no change from [ScreenStateLookback] before [from] up to [to].
 */
fun screenOnDuration(changes: List<ScreenStateChange>, from: Instant, to: Instant): Duration? {
    val relevant = changes
        .filter { !it.time.isBefore(from.minus(ScreenStateLookback)) && it.time.isBefore(to) }
        .sortedBy { it.time }
    if (relevant.isEmpty()) return null
    val (before, inside) = relevant.partition { !it.time.isAfter(from) }
    var onSince: Instant? = when {
        before.isNotEmpty() -> from.takeIf { before.last().interactive }
        else -> from.takeIf { !inside.first().interactive }
    }
    var total = Duration.ZERO
    inside.forEach { change ->
        val since = onSince
        if (change.interactive) {
            if (since == null) onSince = change.time
        } else if (since != null) {
            total += Duration.between(since, change.time)
            onSince = null
        }
    }
    onSince?.let { total += Duration.between(it, to) }
    return total
}

/**
 * Screen-on minutes in the [NightScreenWindow] before each main sleep, by
 * the journal day the sleep belongs to ([journalEveningOf]). A night with no
 * main sleep, or no screen events for it, is left out.
 */
fun nightScreenMinutesByEvening(
    sleepSessions: List<SleepData>,
    changes: List<ScreenStateChange>,
    zone: ZoneId,
): Map<LocalDate, Long> = mainSleepPerNight(sleepSessions, zone).values
    .mapNotNull { sleep ->
        val minutes = screenOnDuration(changes, sleep.startTime.minus(NightScreenWindow), sleep.startTime)
            ?.toMinutes() ?: return@mapNotNull null
        journalEveningOf(sleep.startTime, sleep.startZoneOffset ?: zone) to minutes
    }
    .toMap()

/** Whether [minutes] of screen before bed make a screen night. */
fun isNightScreen(minutes: Long): Boolean = minutes >= NightScreenMinutes
