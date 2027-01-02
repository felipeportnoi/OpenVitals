package tech.mmarca.openvitals.domain.daily

import tech.mmarca.openvitals.core.period.personalDay
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlin.math.roundToInt

/*
 * The journal: a few yes/no questions about a day, set beside the next
 * morning's recovery. Same placement note as DailyRings.kt.
 */

/**
 * One question about a day. [storageKey] is what the database and a sync
 * hold, so it never changes once shipped. A [detectable] factor is answered
 * from Health Connect (or, for [NIGHT_SCREEN], the phone's screen use once
 * Usage access is granted) until the user answers it by hand.
 */
enum class JournalFactor(val storageKey: String, val detectable: Boolean) {
    WORKOUT("workout", detectable = true),
    LATE_CAFFEINE("late_caffeine", detectable = true),
    NIGHT_SCREEN("night_screen", detectable = true),
    ALCOHOL("alcohol", detectable = false),
    ;

    companion object {
        fun fromStorageKey(key: String): JournalFactor? = entries.firstOrNull { it.storageKey == key }
    }
}

/**
 * The user's answer to [factor] for [date]. A null [value] is an answer
 * taken back: it stays, with its time, so a sync does not bring the old one
 * back, and the day falls back to what Health Connect shows.
 */
data class JournalAnswer(
    val date: LocalDate,
    val factor: JournalFactor,
    val value: Boolean?,
    val updatedAt: Instant,
)

/** Where a day's answer to a factor came from. */
enum class JournalSource { MANUAL, DETECTED }

data class JournalValue(val value: Boolean, val source: JournalSource)

/** Caffeine from this time of day on counts as late: about the half-life before a usual bedtime. */
val LateCaffeineFrom: LocalTime = LocalTime.of(14, 0)

/**
 * What Health Connect says about the [detectable][JournalFactor.detectable]
 * factors on each day: a workout when a session starts that day, otherwise
 * none; late caffeine when a drink is logged from [LateCaffeineFrom] on, no
 * late caffeine when drinks are logged only earlier, and nothing when none
 * is logged, since most people do not log their coffee; a screen night from
 * [nightScreenMinutes] (see [nightScreenMinutesByEvening]), and nothing for
 * a day missing from it.
 */
fun detectJournalFactors(
    workoutStarts: List<Instant>,
    caffeineTimes: List<Instant>,
    zone: ZoneId,
    nightScreenMinutes: Map<LocalDate, Long> = emptyMap(),
): (LocalDate, JournalFactor) -> Boolean? {
    val workoutDays = workoutStarts.map { it.personalDay(zone) }.toSet()
    val caffeineByDay = caffeineTimes.groupBy { it.personalDay(zone) }
    return { date, factor ->
        when (factor) {
            JournalFactor.WORKOUT -> date in workoutDays
            JournalFactor.LATE_CAFFEINE -> caffeineByDay[date]?.any { drink ->
                // A drink after midnight, before the day turned, is later still.
                !drink.isBefore(date.atTime(LateCaffeineFrom).atZone(zone).toInstant())
            }
            JournalFactor.NIGHT_SCREEN -> nightScreenMinutes[date]?.let(::isNightScreen)
            JournalFactor.ALCOHOL -> null
        }
    }
}

/** The day's value for [factor]: the user's answer, else what was detected, else none. */
fun resolveJournalValue(manual: Boolean?, detected: Boolean?): JournalValue? = when {
    manual != null -> JournalValue(manual, JournalSource.MANUAL)
    detected != null -> JournalValue(detected, JournalSource.DETECTED)
    else -> null
}

/** The newest answer per day and factor, taken-back answers included. */
fun List<JournalAnswer>.latestByDayAndFactor(): Map<Pair<LocalDate, JournalFactor>, JournalAnswer> =
    groupBy { it.date to it.factor }.mapValues { (_, answers) -> answers.maxBy { it.updatedAt } }

/**
 * How the next morning's recovery differs between days with [factor] and
 * days without. [differencePoints] is null until each side has
 * [MinDaysPerSide] days: a difference from fewer says little.
 */
data class JournalImpact(
    val factor: JournalFactor,
    val daysWith: Int,
    val daysWithout: Int,
    val meanRecoveryWith: Int?,
    val meanRecoveryWithout: Int?,
) {
    val differencePoints: Int?
        get() = if (daysWith >= MinDaysPerSide && daysWithout >= MinDaysPerSide &&
            meanRecoveryWith != null && meanRecoveryWithout != null
        ) {
            meanRecoveryWith - meanRecoveryWithout
        } else {
            null
        }

    companion object {
        const val MinDaysPerSide = 3
    }
}

/**
 * Each factor against the recovery of the morning after: a day's habits
 * show in the night that follows it. [values] gives a day's value for a
 * factor; [recoveryByDate] the recovery percent of each morning.
 */
fun journalImpacts(
    dates: List<LocalDate>,
    values: (LocalDate, JournalFactor) -> JournalValue?,
    recoveryByDate: Map<LocalDate, Int>,
): List<JournalImpact> = JournalFactor.entries.map { factor ->
    val with = mutableListOf<Int>()
    val without = mutableListOf<Int>()
    dates.forEach { date ->
        val value = values(date, factor) ?: return@forEach
        val recovery = recoveryByDate[date.plusDays(1)] ?: return@forEach
        if (value.value) with += recovery else without += recovery
    }
    JournalImpact(
        factor = factor,
        daysWith = with.size,
        daysWithout = without.size,
        meanRecoveryWith = with.takeIf { it.isNotEmpty() }?.average()?.roundToInt(),
        meanRecoveryWithout = without.takeIf { it.isNotEmpty() }?.average()?.roundToInt(),
    )
}
