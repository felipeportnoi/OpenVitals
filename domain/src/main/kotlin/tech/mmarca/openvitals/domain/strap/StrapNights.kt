package tech.mmarca.openvitals.domain.strap

import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId
import org.openstrap.protocol.history.SkinTemperatureSample

/** The skin temperature of the night that ends on [date], over the part of it in [span]. */
data class NightTemperature(val date: LocalDate, val span: TimeSpan, val celsius: Double)

/** Nights before one that say what is usual for the user. */
const val TemperatureBaselineNights = 30
const val MinTemperatureBaselineNights = 3

/**
 * The middle skin temperature of each night the strap gave whole. A night counts from midnight of the day it
 * ends on, so that it belongs to that day wherever it is shown. A night the strap was off for, or one that
 * began before the readings do, is left out.
 */
fun nightTemperatures(readings: StrapReadings, zone: ZoneId): List<NightTemperature> {
    val samples = readings.records.filterIsInstance<SkinTemperatureSample>()
    val first = samples.minOfOrNull { it.timestamp } ?: return emptyList()
    return StrapRecords(zone, version = 0).mainSleeps(readings).mapNotNull { (date, sleep) ->
        val span = TimeSpan(maxOf(sleep.start, date.atStartOfDay(zone).toInstant()), sleep.end)
        val minutes = Duration.between(span.start, span.end).toMinutes()
        val celsius = samples
            .filter { it.timestamp >= span.start.epochSecond && it.timestamp < span.end.epochSecond }
            .distinctBy { it.timestamp }
            .mapNotNull { it.skinCelsius?.toDouble() }
            .sorted()
        when {
            first > span.start.epochSecond || minutes < ShortestNightMinutes -> null
            celsius.size < minutes * MinCoverage -> null
            else -> NightTemperature(date, span, celsius[celsius.size / 2])
        }
    }.sortedBy { it.date }
}

/** What is usual before [night]; null while too few nights are known. */
fun temperatureBaseline(night: LocalDate, known: Map<LocalDate, Double>): Double? =
    known.filterKeys { it < night && it >= night.minusDays(TemperatureBaselineNights.toLong()) }.values
        .takeIf { it.size >= MinTemperatureBaselineNights }
        ?.average()

/** Why a night has no skin temperature to show. */
sealed interface SkinTemperatureGap {
    /** Health Connect does not let the app read or write it. */
    data object NoPermission : SkinTemperatureGap

    /** The strap gave no temperature for the night, or too little of it. */
    data object NotMeasured : SkinTemperatureGap

    /** Measured, but the first one to show is still [nights] nights away. */
    data class NightsMissing(val nights: Int) : SkinTemperatureGap

    /** One of the first nights, which only say what is usual. */
    data object ReferenceNight : SkinTemperatureGap
}

/**
 * Why [night] has no temperature, going by the nights the strap [measured]; null when it should have one.
 * A night shows once [MinTemperatureBaselineNights] came before it, so the first to show is the one after those.
 */
fun skinTemperatureGap(night: LocalDate, today: LocalDate, measured: Set<LocalDate>): SkinTemperatureGap? {
    if (night !in measured) return SkinTemperatureGap.NotMeasured
    fun before(day: LocalDate) = measured.count { it < day && it >= day.minusDays(TemperatureBaselineNights.toLong()) }
    if (before(night) >= MinTemperatureBaselineNights) return null
    val missing = MinTemperatureBaselineNights + 1 - before(today.plusDays(1))
    return if (missing > 0) SkinTemperatureGap.NightsMissing(missing) else SkinTemperatureGap.ReferenceNight
}

/** The strap gives one reading a minute; with fewer of them than this share, a night is not known. */
private const val MinCoverage = 0.6
private const val ShortestNightMinutes = 60L
