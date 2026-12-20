package tech.mmarca.openvitals.features.today

import androidx.compose.runtime.Immutable
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import tech.mmarca.healthcalculations.insights.HeartRateZones
import tech.mmarca.healthcalculations.model.HeartRateSample
import tech.mmarca.healthcalculations.model.SleepData
import tech.mmarca.openvitals.domain.daily.DailySleepSummary
import tech.mmarca.openvitals.domain.daily.RecoveryInputs
import tech.mmarca.openvitals.domain.daily.RecoveryScore
import tech.mmarca.openvitals.domain.daily.StrainScore
import tech.mmarca.openvitals.domain.daily.calculateRecovery
import tech.mmarca.openvitals.domain.daily.calculateStrain
import tech.mmarca.openvitals.domain.daily.mainSleepPerNight
import tech.mmarca.openvitals.domain.daily.optimalStrainRange
import tech.mmarca.openvitals.domain.daily.summarizeSleep
import tech.mmarca.openvitals.domain.model.DashboardData

/** Why the strain ring is empty. */
enum class StrainGap {
    /** No heart rate in the day. */
    NO_HEART_RATE,

    /** No zones: neither the user's limits nor an age or maximum to derive them from. */
    NO_ZONES,
}

/** The Today screen's three rings and what sits under them, ready to draw. */
@Immutable
data class TodayDisplay(
    val recovery: RecoveryScore? = null,
    val hrvRmssdMs: Double? = null,
    val restingHeartRateBpm: Long? = null,
    val strain: StrainScore? = null,
    val strainGap: StrainGap? = null,
    val optimalStrain: ClosedFloatingPointRange<Double>? = null,
    val sleep: DailySleepSummary? = null,
)

/** What [buildTodayDisplay] reads. */
data class TodayInputs(
    val date: LocalDate,
    val data: DashboardData,
    /** Heart rate from the start of the day before [date] to the end of [date] (or now). */
    val heartRate: List<HeartRateSample>,
    /** Sleep sessions of the nights up to and including the one ending on [date]. */
    val sleepSessions: List<SleepData>,
    /** The zones' lower bounds, zone 1 first; null when there are none. */
    val zoneLowerBpm: List<Int>?,
    val sleepGoal: Duration,
    val zone: ZoneId,
)

/**
 * The night that ends on [TodayInputs.date] feeds the sleep ring and, through
 * its performance, recovery; the heart rate of the day feeds strain, and the
 * day before's strain adds to tonight's sleep need.
 */
fun buildTodayDisplay(inputs: TodayInputs): TodayDisplay {
    val dayStart = inputs.date.atStartOfDay(inputs.zone).toInstant()
    val dayEnd = inputs.date.plusDays(1).atStartOfDay(inputs.zone).toInstant()
    val previousStart = inputs.date.minusDays(1).atStartOfDay(inputs.zone).toInstant()

    val strain = inputs.zoneLowerBpm?.let { bounds -> strainBetween(inputs.heartRate, bounds, dayStart, dayEnd) }
    val previousStrain = inputs.zoneLowerBpm?.let { bounds ->
        strainBetween(inputs.heartRate, bounds, previousStart, dayStart)
    }

    val nights = mainSleepPerNight(inputs.sleepSessions, inputs.zone)
    val lastNight = nights[inputs.date]
    val earlierNights = nights.filterKeys { it.isBefore(inputs.date) }.values.toList()
    val sleep = summarizeSleep(
        lastNight = lastNight,
        earlierNights = earlierNights,
        baselineNeed = inputs.sleepGoal,
        previousDayStrain = previousStrain?.strain,
        zone = inputs.zone,
    )

    val data = inputs.data
    val restingHeartRate = data.restingHeartRateBpm.takeIf { it > 0 }
    val recovery = calculateRecovery(
        RecoveryInputs(
            hrvRmssdMs = data.hrvRmssdMs,
            hrvBaselineRmssdMs = data.hrvBaselineRmssdMs,
            restingHeartRateBpm = restingHeartRate,
            restingHeartRateBaselineBpm = data.restingHeartRateBaselineBpm,
            sleepPerformance = sleep?.performance,
        ),
    )
    val samplesToday = inputs.heartRate.count { !it.time.isBefore(dayStart) && it.time.isBefore(dayEnd) }
    return TodayDisplay(
        recovery = recovery,
        hrvRmssdMs = data.hrvRmssdMs,
        restingHeartRateBpm = restingHeartRate,
        strain = strain?.takeIf { samplesToday >= 2 },
        strainGap = when {
            samplesToday < 2 -> StrainGap.NO_HEART_RATE
            inputs.zoneLowerBpm == null -> StrainGap.NO_ZONES
            else -> null
        },
        optimalStrain = recovery?.let { optimalStrainRange(it.band) },
        sleep = sleep,
    )
}

private fun strainBetween(
    samples: List<HeartRateSample>,
    lowerBpm: List<Int>,
    start: Instant,
    end: Instant,
): StrainScore {
    val window = samples.filter { !it.time.isBefore(start) && it.time.isBefore(end) }
    return calculateStrain(HeartRateZones.timeInZones(window, lowerBpm))
}
