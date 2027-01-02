package tech.mmarca.openvitals.features.trends

import androidx.compose.runtime.Immutable
import java.time.LocalDate
import kotlin.math.roundToInt
import tech.mmarca.openvitals.domain.daily.DayRings
import tech.mmarca.openvitals.domain.daily.RecoveryBand
import tech.mmarca.openvitals.domain.daily.meanOfOrNull

/** One day of the trend, ready to draw. A null figure is a day without it, not a zero. */
@Immutable
data class TrendDay(
    val date: LocalDate,
    val recovery: Int?,
    val band: RecoveryBand?,
    val strain: Double?,
    val sleepHours: Double?,
    val sleepNeedHours: Double?,
    val sleepPerformancePercent: Int?,
    val hrvMs: Double?,
    val restingHeartRateBpm: Long?,
)

/** The period's averages over the days that have each figure, and its recovery bands. */
@Immutable
data class TrendsSummary(
    val averageRecovery: Int? = null,
    val averageStrain: Double? = null,
    val averageSleepHours: Double? = null,
    val averageSleepNeedHours: Double? = null,
    val averageSleepPerformance: Int? = null,
    val averageHrvMs: Double? = null,
    val averageRestingHeartRate: Int? = null,
    val greenDays: Int = 0,
    val yellowDays: Int = 0,
    val redDays: Int = 0,
)

@Immutable
data class TrendsDisplay(
    val days: List<TrendDay> = emptyList(),
    val summary: TrendsSummary = TrendsSummary(),
    val sleepGoalHours: Double? = null,
    /** No zones, so no day has a strain. */
    val strainNeedsZones: Boolean = false,
)

fun DayRings.toTrendDay(): TrendDay = TrendDay(
    date = date,
    recovery = recovery?.score,
    band = recovery?.band,
    strain = strain?.strain,
    sleepHours = sleep?.asleep?.toMinutes()?.div(60.0),
    sleepNeedHours = sleep?.need?.total?.toMinutes()?.div(60.0),
    sleepPerformancePercent = sleep?.let { (it.performance * 100).roundToInt() },
    hrvMs = vitals.hrvRmssdMs,
    restingHeartRateBpm = vitals.restingHeartRateBpm,
)

fun summarizeTrend(days: List<TrendDay>): TrendsSummary = TrendsSummary(
    averageRecovery = days.meanOfOrNull { it.recovery?.toDouble() }?.roundToInt(),
    averageStrain = days.meanOfOrNull { it.strain },
    averageSleepHours = days.meanOfOrNull { it.sleepHours },
    averageSleepNeedHours = days.meanOfOrNull { it.sleepNeedHours },
    averageSleepPerformance = days.meanOfOrNull { it.sleepPerformancePercent?.toDouble() }?.roundToInt(),
    averageHrvMs = days.meanOfOrNull { it.hrvMs },
    averageRestingHeartRate = days.meanOfOrNull { it.restingHeartRateBpm?.toDouble() }?.roundToInt(),
    greenDays = days.count { it.band == RecoveryBand.GREEN },
    yellowDays = days.count { it.band == RecoveryBand.YELLOW },
    redDays = days.count { it.band == RecoveryBand.RED },
)

/** Hours on the sleep chart, with the decimal mark of the user's language. */
internal fun formatChartHours(hours: Double): String = "%.1f".format(java.util.Locale.getDefault(), hours)
