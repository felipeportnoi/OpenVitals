package tech.mmarca.openvitals.features.sleep

import tech.mmarca.healthcalculations.model.asleepDurationMs
import tech.mmarca.openvitals.domain.daily.sleepDays
import tech.mmarca.openvitals.domain.daily.nightScore
import tech.mmarca.openvitals.domain.daily.mainSleepPerNight
import tech.mmarca.openvitals.domain.daily.SleepDay
import tech.mmarca.healthcalculations.model.DatePeriod
import tech.mmarca.openvitals.core.period.PeriodLoadQuery
import tech.mmarca.openvitals.core.period.baselinePeriodBefore
import tech.mmarca.openvitals.core.period.displayPeriodFor
import tech.mmarca.openvitals.core.period.previousPeriodFor
import tech.mmarca.healthcalculations.insights.CrossMetricValue
import tech.mmarca.healthcalculations.insights.SleepScoreConfidence
import tech.mmarca.healthcalculations.insights.SleepScoreLookbackDays
import tech.mmarca.healthcalculations.insights.overnightHrvInputsFromDaily
import tech.mmarca.healthcalculations.model.DailyHrv
import tech.mmarca.healthcalculations.model.DailySleepDuration
import tech.mmarca.healthcalculations.model.AwakeStageTypes
import tech.mmarca.healthcalculations.model.CoreStageTypes
import tech.mmarca.healthcalculations.model.SleepData
import tech.mmarca.healthcalculations.model.SleepStage
import tech.mmarca.healthcalculations.model.SleepNapGap
import tech.mmarca.healthcalculations.model.combineNightStages
import tech.mmarca.healthcalculations.model.durationMsForTypes
import tech.mmarca.healthcalculations.model.sleepDurationMsFromStages
import tech.mmarca.healthcalculations.model.sleepSessionsUnionMs
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import tech.mmarca.healthcalculations.stats.circularMeanMinutes


object SleepPresentationMapper {

    fun build(
        query: PeriodLoadQuery,
        sessions: List<SleepData>,
        previousSessions: List<SleepData>,
        baselineSessions: List<SleepData>,
        dailyDurations: List<DailySleepDuration> = emptyList(),
        previousDailyDurations: List<DailySleepDuration> = emptyList(),
        baselineDailyDurations: List<DailySleepDuration> = emptyList(),
        crossDailyHrv: List<DailyHrv>,
        ageYears: Int? = null,
    ): SleepDisplayState {
        val selectedPeriod = displayPeriodFor(
            range = query.range,
            anchorDate = query.selectedDate,
            weekPeriodMode = query.weekPeriodMode,
        )
        val previousPeriod = previousPeriodFor(
            range = query.range,
            anchorDate = query.selectedDate,
            weekPeriodMode = query.weekPeriodMode,
        )
        val baselinePeriod = baselinePeriodBefore(selectedPeriod)
        val zone = ZoneId.systemDefault()
        val days = sleepDays(sessions, zone)
        val day = days[query.selectedDate]
        val durationPoints = sleepDurationPoints(
            nights = days.nights(),
            period = selectedPeriod,
        )
        val previousDurationPoints = sleepDurationPoints(
            nights = sleepDays(previousSessions, zone).nights(),
            period = previousPeriod,
        )
        val baselineDurationPoints = sleepDurationPoints(
            nights = sleepDays(baselineSessions, zone).nights(),
            period = baselinePeriod,
        )
        val sleepScoreSessions = (baselineSessions + sessions).distinctBy { it.id }
        val overviewDays = sleepOverviewDays(
            days = days,
            scoreNights = mainSleepPerNight(sleepScoreSessions, zone),
            dailyDurations = dailyDurations,
            period = selectedPeriod,
            crossDailyHrv = crossDailyHrv,
            ageYears = ageYears,
        )

        return SleepDisplayState(
            dailySessions = day?.nightSessions.orEmpty(),
            dailySummary = day?.night,
            dayNaps = day?.naps.orEmpty(),
            selectedPeriod = selectedPeriod,
            previousPeriod = previousPeriod,
            baselinePeriod = baselinePeriod,
            durationPoints = durationPoints,
            previousDurationPoints = previousDurationPoints,
            baselineDurationPoints = baselineDurationPoints,
            overviewDays = overviewDays,
            overviewSummary = overviewDays.toSleepOverviewSummary(),
            crossMetricHrvValues = crossDailyHrv.map { CrossMetricValue(it.date, it.rmssdMs) },
        )
    }
}

private fun Map<LocalDate, SleepDay>.nights(): Map<LocalDate, SleepData> =
    values.mapNotNull { day -> day.night?.let { day.date to it } }.toMap()

private fun sleepDurationPoints(nights: Map<LocalDate, SleepData>, period: DatePeriod): List<SleepDurationPoint> =
    datesInPeriod(period).map { date ->
        SleepDurationPoint(date = date, hours = (nights[date]?.asleepDurationMs() ?: 0L) / 3_600_000.0)
    }

private fun sleepOverviewDays(
    days: Map<LocalDate, SleepDay>,
    scoreNights: Map<LocalDate, SleepData>,
    dailyDurations: List<DailySleepDuration>,
    period: DatePeriod,
    crossDailyHrv: List<DailyHrv>,
    ageYears: Int?,
): List<SleepOverviewDay> {
    val zone = ZoneId.systemDefault()
    val dates = datesInPeriod(period)
    val durationsByDate = dailyDurations.associateBy { it.date }
    val overnightHrvByDate = overnightHrvInputsFromDaily(
        dailyHrv = crossDailyHrv,
        start = period.start.minusDays(SleepScoreLookbackDays - 1),
        end = period.end,
    )

    return dates.map { date ->
        SleepOverviewDay(
            date = date,
            sessions = days[date]?.nightSessions.orEmpty(),
            naps = days[date]?.naps.orEmpty(),
            aggregateDurationMs = durationsByDate[date]?.durationMs,
            sleepScore = nightScore(
                date = date,
                nights = scoreNights,
                zone = zone,
                ageYears = ageYears,
                overnightHrv = overnightHrvByDate[date],
            ),
        )
    }
}

private fun datesInPeriod(period: DatePeriod): List<LocalDate> =
    generateSequence(period.start) { current ->
        current.plusDays(1).takeUnless { it.isAfter(period.end) }
    }.toList()

/**
 * One [SleepScheduleDay] per overview day: the in-bed window plus stages
 * through [combineNightStages], so a night slept in two goes shows its
 * out-of-bed stretch. Bridging is capped at the 3 h nap gap.
 */
fun List<SleepOverviewDay>.toSleepScheduleDays(): List<SleepScheduleDay> = map { day ->
    val sessions = day.sessions.sortedBy { it.startTime }
    SleepScheduleDay(
        date = day.date,
        inBedStart = sessions.minOfOrNull { it.startTime },
        inBedEnd = sessions.maxOfOrNull { it.endTime },
        stages = combineNightStages(sessions, maxGap = SleepNapGap),
    )
}

fun List<SleepOverviewDay>.toSleepOverviewSummary(): SleepOverviewSummary {
    val nights = filter { it.sleepDurationMs > 0L }
    val scoredDays = filter { it.sleepScore.confidence != SleepScoreConfidence.NO_DATA }
    val mainSessions = nights.mapNotNull { it.mainSleepSession }
    val averageByNight = size > 1
    val durationSource = if (averageByNight) nights else this

    return SleepOverviewSummary(
        dates = map { it.date },
        sleepScore = scoredDays
            .takeIf { it.isNotEmpty() }
            ?.map { it.sleepScore.score }
            ?.average()
            ?.roundToInt(),
        sleepScoreConfidence = scoredDays.sleepScoreConfidence(),
        sleepDurationMs = durationSource.averageDurationMs { it.sleepDurationMs },
        timeInBedMs = durationSource.averageDurationMs { it.timeInBedMs },
        schedule = mainSessions.averageSchedule(),
        awakeDurationMs = durationSource.averageDurationMs { it.awakeDurationMs },
        outOfBedDurationMs = durationSource.averageDurationMs { it.outOfBedDurationMs },
        remDurationMs = durationSource.averageDurationMs { it.remDurationMs },
        coreDurationMs = durationSource.averageDurationMs { it.coreDurationMs },
        deepDurationMs = durationSource.averageDurationMs { it.deepDurationMs },
        sleepEfficiencyPercent = scoredDays
            .takeIf { it.isNotEmpty() }
            ?.map { it.sleepScore.sleepEfficiencyPercent }
            ?.average(),
        remValues = map { it.remDurationMs.toDouble() },
        deepValues = map { it.deepDurationMs.toDouble() },
        efficiencyValues = map { day ->
            if (day.sleepScore.confidence == SleepScoreConfidence.NO_DATA) {
                0.0
            } else {
                day.sleepScore.sleepEfficiencyPercent
            }
        },
    )
}

private val SleepOverviewDay.nightSessions: List<SleepData>
    get() = sessions

private val SleepOverviewDay.sleepDurationMs: Long
    get() = nightSessions.let { night ->
        sleepDurationMsFromStages(
            stages = combineNightStages(night, maxGap = SleepNapGap),
            fallbackDurationMs = sleepSessionsUnionMs(night),
        )
    }

private val SleepOverviewDay.timeInBedMs: Long
    get() = nightSessions.let { night ->
        val start = night.minOfOrNull { it.startTime } ?: return@let 0L
        val end = night.maxOfOrNull { it.endTime } ?: return@let 0L
        (end.toEpochMilli() - start.toEpochMilli()).coerceAtLeast(0L)
    }

private val SleepOverviewDay.awakeDurationMs: Long
    get() = combineNightStages(nightSessions, maxGap = SleepNapGap).durationMsForTypes(AwakeStageTypes)

private val SleepOverviewDay.outOfBedDurationMs: Long
    get() = combineNightStages(nightSessions, maxGap = SleepNapGap)
        .durationMsForTypes(setOf(SleepStage.STAGE_OUT_OF_BED))

private val SleepOverviewDay.remDurationMs: Long
    get() = sessions.stageDurationMs(setOf(SleepStage.STAGE_REM))

private val SleepOverviewDay.coreDurationMs: Long
    get() = sessions.stageDurationMs(CoreStageTypes)

private val SleepOverviewDay.deepDurationMs: Long
    get() = sessions.stageDurationMs(setOf(SleepStage.STAGE_DEEP))

private val SleepOverviewDay.mainSleepSession: SleepData?
    get() = sessions.mainSleepSession()

private fun List<SleepOverviewDay>.averageDurationMs(selector: (SleepOverviewDay) -> Long): Long {
    val values = map(selector).filter { it > 0L }
    return values
        .takeIf { it.isNotEmpty() }
        ?.let { (it.sum().toDouble() / it.size).roundToLong() }
        ?: 0L
}

private fun List<SleepOverviewDay>.sleepScoreConfidence(): SleepScoreConfidence = when {
    isEmpty() -> SleepScoreConfidence.NO_DATA
    all { it.sleepScore.confidence == SleepScoreConfidence.HIGH } -> SleepScoreConfidence.HIGH
    any {
        it.sleepScore.confidence == SleepScoreConfidence.HIGH ||
            it.sleepScore.confidence == SleepScoreConfidence.MEDIUM
    } -> SleepScoreConfidence.MEDIUM
    else -> SleepScoreConfidence.LOW
}

private fun List<SleepData>.averageSchedule(): SleepOverviewSchedule? {
    if (isEmpty()) return null
    val zone = ZoneId.systemDefault()
    val startMinute = circularMeanMinutes(
        map { session -> session.startTime.atZone(zone).toLocalTime().toMinuteOfDay() },
    ) ?: return null
    val endMinute = circularMeanMinutes(
        map { session -> session.endTime.atZone(zone).toLocalTime().toMinuteOfDay() },
    ) ?: return null
    return SleepOverviewSchedule(startMinute = startMinute, endMinute = endMinute)
}

private fun List<SleepData>.mainSleepSession(): SleepData? =
    maxByOrNull { sleepDurationMsFromStages(it.stages, it.durationMs) }

private fun List<SleepData>.stageDurationMs(stageTypes: Set<Int>): Long =
    sumOf { session -> session.stages.durationMsForTypes(stageTypes) }

private fun java.time.LocalTime.toMinuteOfDay(): Int = hour * 60 + minute
