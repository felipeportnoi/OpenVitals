package tech.mmarca.openvitals.features.rings

import androidx.compose.runtime.Immutable
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import tech.mmarca.healthcalculations.model.HeartRateSample
import tech.mmarca.healthcalculations.model.SleepData
import tech.mmarca.healthcalculations.model.SleepStage
import tech.mmarca.openvitals.domain.daily.DailyMetric
import tech.mmarca.openvitals.domain.daily.DailyMetricValues
import tech.mmarca.openvitals.domain.daily.HealthMonitor
import tech.mmarca.openvitals.domain.daily.HistoryDay
import tech.mmarca.openvitals.domain.daily.MetricStanding
import tech.mmarca.openvitals.domain.daily.MetricTrend
import tech.mmarca.openvitals.domain.daily.SleepStageMinutes
import tech.mmarca.openvitals.domain.daily.StressDay
import tech.mmarca.openvitals.domain.daily.TrendSpan
import tech.mmarca.openvitals.domain.daily.buildDailyHistory
import tech.mmarca.openvitals.domain.daily.healthMonitor
import tech.mmarca.openvitals.domain.daily.mainSleepPerNight
import tech.mmarca.openvitals.domain.daily.metricTrend
import tech.mmarca.openvitals.domain.daily.standingOf
import tech.mmarca.openvitals.domain.strap.SkinTemperatureGap
import tech.mmarca.openvitals.features.today.DayActivity
import tech.mmarca.openvitals.features.today.HistoryFigures
import tech.mmarca.openvitals.features.today.HistoryReads
import tech.mmarca.openvitals.features.today.LinePoint
import tech.mmarca.openvitals.features.today.TodayDisplay
import tech.mmarca.openvitals.features.today.TodayInputs
import tech.mmarca.openvitals.features.today.buildTodayDisplay
import tech.mmarca.openvitals.features.today.toInputs
import tech.mmarca.openvitals.features.today.daysBetween

/** A stretch of the night, from 0 at bedtime to 1 at waking. */
@Immutable
data class NightSegment(val from: Float, val to: Float, val awake: Boolean)

/** A night of the consistency chart, in minutes after noon. */
@Immutable
data class NightSpan(val date: LocalDate, val bedtime: Int, val wakeTime: Int)

/** One stage of the night against what adults usually have. */
@Immutable
data class StageShare(val stage: NightStage, val minutes: Int, val percent: Int)

/** The stages with the share of the night an adult usually spends in each, in percent. */
enum class NightStage(val typicalPercent: IntRange) {
    AWAKE(2..10),
    LIGHT(40..55),
    DEEP(15..22),
    REM(20..26),
}

/** The sleep screen's own part: the night as it went. */
@Immutable
data class NightDetail(
    val heartRate: List<LinePoint>,
    val heartRateRange: ClosedFloatingPointRange<Double>?,
    val stress: List<LinePoint>,
    val stages: List<StageShare>,
    val segments: List<NightSegment>,
    val awake: Duration,
    val awakenings: Int,
)

/** What a ring's screen and the two monitors show of one day. */
@Immutable
data class DayDetailDisplay(
    val today: TodayDisplay,
    val standings: Map<DailyMetric, MetricStanding>,
    val monitor: HealthMonitor,
    val week: Map<DailyMetric, MetricTrend>,
    val night: NightDetail?,
    val nights: List<NightSpan>,
    /** Why the night has no skin temperature; null when it has one or the reason is not known. */
    val skinTemperatureGap: SkinTemperatureGap? = null,
) {
    val day: HistoryDay get() = today.day
    val stress: StressDay? get() = today.stress
    /** Why [metric] has no figure, when that is known. */
    fun gapOf(metric: DailyMetric): SkinTemperatureGap? = skinTemperatureGap.takeIf { metric == DailyMetric.SKIN_TEMPERATURE }
    val workouts: List<DayActivity> get() = today.activities.filter { it.workoutId != null }
}

/** [reads] and [figures] end on [date] and reach back over the comparison's days. */
fun buildDayDetail(date: LocalDate, now: Instant, reads: HistoryReads, figures: HistoryFigures): DayDetailDisplay {
    val zone = reads.rings.zone
    val today = buildTodayDisplay(TodayInputs(date = date, now = now, reads = reads))
    val days: List<DailyMetricValues> =
        buildDailyHistory(reads.toInputs(daysBetween(reads.first, date), figures)).map { it.metrics }
    val nights = mainSleepPerNight(reads.rings.sleepSessions, zone)
    return DayDetailDisplay(
        today = today,
        standings = DailyMetric.entries.associateWith { standingOf(it, date, days) },
        monitor = healthMonitor(date, days),
        week = DailyMetric.entries.associateWith { metricTrend(it, TrendSpan.WEEK, date, days) },
        night = nights[date]?.let { night ->
            nightDetail(night, reads.rings.heartRate, today.day.rings.vitals.let { it.restingHeartRateBpm ?: it.restingHeartRateBaselineBpm }, today.sleep?.stages)
        },
        nights = daysBetween(date.minusDays(NightsShown - 1), date).mapNotNull { day ->
            nights[day]?.let { NightSpan(day, minutesAfterNoon(it.startTime, zone), minutesAfterNoon(it.endTime, zone)) }
        },
    )
}

private const val NightsShown = 7L

private fun minutesAfterNoon(time: Instant, zone: ZoneId): Int {
    val local = time.atZone(zone).toLocalTime()
    return (local.hour * 60 + local.minute - NoonMinute + MinutesPerDay) % MinutesPerDay
}

private const val NoonMinute = 12 * 60
private const val MinutesPerDay = 24 * 60

/** Heart rate over rest at the top of the night's stress line; its thirds are the levels' thresholds. */
private const val StressTopRatio = 0.45

internal fun nightDetail(
    night: SleepData,
    heartRate: List<HeartRateSample>,
    restingBpm: Long?,
    stages: SleepStageMinutes?,
): NightDetail {
    val length = Duration.between(night.startTime, night.endTime).toMillis().coerceAtLeast(1L).toFloat()
    fun at(time: Instant) = (Duration.between(night.startTime, time).toMillis() / length).coerceIn(0f, 1f)
    val samples = heartRate
        .filter { !it.time.isBefore(night.startTime) && !it.time.isAfter(night.endTime) }
        .sortedBy { it.time }
    val low = samples.minOfOrNull { it.beatsPerMinute }?.toDouble()
    val high = samples.maxOfOrNull { it.beatsPerMinute }?.toDouble()
    val segments = night.stages.sortedBy { it.startTime }.map {
        NightSegment(at(it.startTime), at(it.endTime), awake = it.stageType in AwakeStages)
    }
    val awakeMs = night.stages.filter { it.stageType in AwakeStages }.sumOf { it.durationMs }
    return NightDetail(
        heartRate = if (low == null || high == null) {
            emptyList()
        } else {
            samples.map { LinePoint(at(it.time), ((it.beatsPerMinute - low) / (high - low).coerceAtLeast(1.0)).toFloat()) }
        },
        heartRateRange = if (low == null || high == null) null else low..high,
        stress = if (restingBpm == null || restingBpm <= 0) {
            emptyList()
        } else {
            samples.map {
                val over = it.beatsPerMinute.toDouble() / restingBpm - 1.0
                LinePoint(at(it.time), (over / StressTopRatio).coerceIn(0.0, 1.0).toFloat())
            }
        },
        stages = stages?.shares().orEmpty(),
        segments = segments,
        awake = Duration.ofMillis(awakeMs),
        // Lying awake before the first sleep or after the last is not waking up.
        awakenings = segments.dropWhile { it.awake }.dropLastWhile { it.awake }
            .let { inside -> inside.indices.count { inside[it].awake && !inside[it - 1].awake } },
    )
}

private val AwakeStages = setOf(SleepStage.STAGE_AWAKE, SleepStage.STAGE_AWAKE_IN_BED, SleepStage.STAGE_OUT_OF_BED)

private fun SleepStageMinutes.shares(): List<StageShare> {
    val total = (asleepMinutes + awakeMinutes).coerceAtLeast(1)
    fun share(stage: NightStage, minutes: Int) = StageShare(stage, minutes, Math.round(minutes * 100f / total))
    return listOf(
        share(NightStage.AWAKE, awakeMinutes),
        share(NightStage.LIGHT, lightMinutes),
        share(NightStage.DEEP, deepMinutes),
        share(NightStage.REM, remMinutes),
    )
}
