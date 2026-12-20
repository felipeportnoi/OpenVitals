package tech.mmarca.openvitals.features.today

import androidx.compose.runtime.Immutable
import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId
import tech.mmarca.healthcalculations.model.HeartRateSample
import tech.mmarca.healthcalculations.model.SleepData
import tech.mmarca.openvitals.domain.daily.DailyCoaching
import tech.mmarca.openvitals.domain.daily.DailySleepSummary
import tech.mmarca.openvitals.domain.daily.DayVitals
import tech.mmarca.openvitals.domain.daily.RecoveryScore
import tech.mmarca.openvitals.domain.daily.StrainScore
import tech.mmarca.openvitals.domain.daily.calculateDayRings
import tech.mmarca.openvitals.domain.daily.coachDay
import tech.mmarca.openvitals.domain.daily.optimalStrainRange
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
    val coaching: DailyCoaching? = null,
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
    val data = inputs.data
    val restingHeartRate = data.restingHeartRateBpm.takeIf { it > 0 }
    val vitals = DayVitals(
        restingHeartRateBpm = restingHeartRate,
        restingHeartRateBaselineBpm = data.restingHeartRateBaselineBpm,
        hrvRmssdMs = data.hrvRmssdMs,
        hrvBaselineRmssdMs = data.hrvBaselineRmssdMs,
    )
    val day = calculateDayRings(
        dates = listOf(inputs.date),
        vitals = { vitals },
        heartRate = inputs.heartRate,
        zoneLowerBpm = inputs.zoneLowerBpm,
        sleepSessions = inputs.sleepSessions,
        sleepGoal = inputs.sleepGoal,
        zone = inputs.zone,
    ).single()
    return TodayDisplay(
        recovery = day.recovery,
        hrvRmssdMs = data.hrvRmssdMs,
        restingHeartRateBpm = restingHeartRate,
        strain = day.strain,
        strainGap = when {
            day.heartRateSampleCount < 2 -> StrainGap.NO_HEART_RATE
            inputs.zoneLowerBpm == null -> StrainGap.NO_ZONES
            else -> null
        },
        optimalStrain = day.recovery?.let { optimalStrainRange(it.band) },
        sleep = day.sleep,
        coaching = coachDay(
            recoveryScore = day.recovery?.score,
            previousDayStrain = day.previousDayStrain?.strain,
            sleepPerformance = day.sleep?.performance,
            wakeTime = day.sleep?.wakeTime?.atZone(inputs.zone)?.toLocalTime(),
            sleepNeed = day.sleep?.need?.total,
        ),
    )
}
