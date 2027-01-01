package tech.mmarca.openvitals.testing

import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlin.math.sin
import tech.mmarca.healthcalculations.model.HeartRateSample
import tech.mmarca.openvitals.domain.daily.CoachAdvice
import tech.mmarca.openvitals.domain.daily.DailyCoaching
import tech.mmarca.openvitals.domain.daily.DailyMetric
import tech.mmarca.openvitals.domain.daily.DailyMetricValues
import tech.mmarca.openvitals.domain.daily.DayPlan
import tech.mmarca.openvitals.domain.daily.DayRings
import tech.mmarca.openvitals.domain.daily.DayVitals
import tech.mmarca.openvitals.domain.daily.HealthMonitor
import tech.mmarca.openvitals.domain.daily.HealthMonitorMetrics
import tech.mmarca.openvitals.domain.daily.HistoryDay
import tech.mmarca.openvitals.domain.daily.MetricStanding
import tech.mmarca.openvitals.domain.daily.PlanGoal
import tech.mmarca.openvitals.domain.daily.PlanGoalKind
import tech.mmarca.openvitals.domain.daily.RecoveryGap
import tech.mmarca.openvitals.domain.daily.RecoveryScore
import tech.mmarca.openvitals.domain.daily.StrainScore
import tech.mmarca.openvitals.domain.daily.StressDay
import tech.mmarca.openvitals.domain.daily.StressPoint
import tech.mmarca.openvitals.domain.daily.TonightSleep
import tech.mmarca.openvitals.domain.daily.recoveryBand
import tech.mmarca.openvitals.features.today.DayActivity
import tech.mmarca.openvitals.features.today.JournalDay
import tech.mmarca.openvitals.features.today.StrainGap
import tech.mmarca.openvitals.features.today.TodayComparison
import tech.mmarca.openvitals.features.today.TodayDisplay
import tech.mmarca.openvitals.features.today.TodayNavigation
import tech.mmarca.openvitals.features.today.heartRateDay

/** Made-up days for the home screen, in the states DESIGN.md asks to see. */
internal object TodayFixtures {
    private val date: LocalDate = LocalDate.of(2026, 6, 29)
    private val zone: ZoneId = ZoneId.systemDefault()
    private fun at(hour: Int, minute: Int = 0, day: LocalDate = date) = day.atTime(hour, minute).atZone(zone).toInstant()

    private val figures = mapOf(
        DailyMetric.RECOVERY to 72.0,
        DailyMetric.SLEEP_SCORE to 81.0,
        DailyMetric.STRAIN to 9.4,
        DailyMetric.HRV to 58.0,
        DailyMetric.RESTING_HEART_RATE to 54.0,
        DailyMetric.STEPS to 6200.0,
    )
    private val usual = mapOf(
        DailyMetric.RECOVERY to 48.0..70.0,
        DailyMetric.SLEEP_SCORE to 68.0..104.0,
        DailyMetric.STRAIN to 8.0..15.0,
        DailyMetric.HRV to 45.0..61.0,
        DailyMetric.RESTING_HEART_RATE to 52.0..58.0,
        DailyMetric.STEPS to 5000.0..9000.0,
    )
    val panel = setOf(DailyMetric.HRV, DailyMetric.RESTING_HEART_RATE, DailyMetric.STEPS)

    private fun comparison(typical: Map<DailyMetric, ClosedFloatingPointRange<Double>>, values: Map<DailyMetric, Double>): TodayComparison {
        val standings = DailyMetric.entries.associateWith { metric ->
            val range = typical[metric]
            MetricStanding(metric, values[metric], range?.let { (it.start + it.endInclusive) / 2 }, range)
        }
        return TodayComparison(
            standings = standings,
            monitor = HealthMonitor(HealthMonitorMetrics.map { standings.getValue(it) }),
            plan = DayPlan(
                listOf(
                    PlanGoal(PlanGoalKind.SLEEP, values[DailyMetric.SLEEP_SCORE]?.let { 435.0 }, 480.0),
                    PlanGoal(PlanGoalKind.STEPS, values[DailyMetric.STEPS], 8000.0),
                ),
            ),
        )
    }

    private fun day(values: Map<DailyMetric, Double>, earlierNights: Int, gap: RecoveryGap? = null, calibrating: Boolean = false) = HistoryDay(
        rings = DayRings(
            date = date,
            vitals = DayVitals(hrvRmssdMs = values[DailyMetric.HRV], earlierHrvRmssdMs = List(earlierNights) { 52.0 }),
            recovery = values[DailyMetric.RECOVERY]?.toInt()?.let { RecoveryScore(it, recoveryBand(it), isCalibrating = calibrating) },
            recoveryGap = gap,
            strain = values[DailyMetric.STRAIN]?.let { StrainScore(it, 60.0, listOf(300.0, 40.0, 20.0, 8.0, 0.0)) },
            heartRateSampleCount = 900,
            sleep = null,
            sleepStress = null,
        ),
        metrics = DailyMetricValues(date, values),
    )

    private val week = (0L..6L).map { JournalDay(date.plusDays(it), answered = it == 0L) }

    val full = TodayDisplay(
        day = day(figures, earlierNights = 30),
        coaching = DailyCoaching(CoachAdvice.PUSH, 14.0..18.0),
        activities = listOf(
            DayActivity(null, null, null, at(23, 10, date.minusDays(1)), at(6, 50), null, Duration.ofMinutes(435)),
            DayActivity("run", "Morning run", 56, at(7, 30), at(8, 10), 7.8, Duration.ofMinutes(40)),
        ),
        stress = StressDay(listOf(StressPoint(at(9), 0.6), StressPoint(at(10), 1.1), StressPoint(at(11), 0.8))),
        heartRate = heartRateDay(
            (0 until 130).map { HeartRateSample(at(0).plusSeconds(it * 600L), (62 + 14 * sin(it / 9.0) + it / 6 + it % 4 * 3).toLong(), "test") },
            date,
            zone,
        ),
        journalWeek = week,
        tonight = TonightSleep(LocalTime.of(22, 50), LocalTime.of(6, 45), Duration.ofMinutes(475), wakeIsAlarm = false),
        comparison = comparison(usual, figures),
    )

    /** A score, but too few scored days to know what is usual. */
    val learning = full.copy(
        day = day(figures + (DailyMetric.RECOVERY to 41.0), earlierNights = 9, calibrating = true),
        comparison = comparison(emptyMap(), figures),
        coaching = DailyCoaching(CoachAdvice.SLEEP_DEBT, 10.0..14.0, sleepPerformance = 0.71, suggestedBedtime = LocalTime.of(22, 50)),
    )

    /** The band was not worn: nothing from the night and no heart rate. */
    val missing = TodayDisplay(
        day = day(mapOf(DailyMetric.STEPS to 3100.0), earlierNights = 30, gap = RecoveryGap.NO_SLEEP),
        strainGap = StrainGap.NO_HEART_RATE,
        coaching = DailyCoaching(CoachAdvice.NO_DATA, null),
        journalWeek = week,
        comparison = comparison(usual, mapOf(DailyMetric.STEPS to 3100.0)),
    )

    val firstDay = TodayDisplay(
        day = day(mapOf(DailyMetric.HRV to 55.0, DailyMetric.SLEEP_SCORE to 77.0), earlierNights = 1, gap = RecoveryGap.CALIBRATING),
        strainGap = StrainGap.NO_ZONES,
        coaching = DailyCoaching(CoachAdvice.NO_DATA, null),
        journalWeek = week.map { it.copy(answered = false) },
        comparison = comparison(emptyMap(), mapOf(DailyMetric.HRV to 55.0, DailyMetric.SLEEP_SCORE to 77.0)),
    )

    val navigation = TodayNavigation(
        onOpenSleep = {},
        onOpenRecovery = {},
        onOpenStrain = {},
        onOpenHealthMonitor = {},
        onOpenStress = {},
        onOpenHeartRate = {},
        onOpenMetric = { _, _ -> },
        onOpenActivity = {},
        onStartStrength = {},
        onStartCardio = {},
        onAddActivity = {},
        onAddRecord = {},
        onOpenJournal = {},
        onOpenBodyProfile = {},
    )
}
