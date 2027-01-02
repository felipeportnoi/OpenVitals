package tech.mmarca.openvitals.features.today

import com.google.common.truth.Truth.assertThat
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import org.junit.Test
import tech.mmarca.healthcalculations.model.DailyRestingHR
import tech.mmarca.healthcalculations.model.ExerciseData
import tech.mmarca.healthcalculations.model.HeartRateSample
import tech.mmarca.healthcalculations.model.HrvSample
import tech.mmarca.healthcalculations.model.SleepData
import tech.mmarca.openvitals.R
import tech.mmarca.openvitals.core.period.PersonalDays
import tech.mmarca.openvitals.domain.daily.CoachAdvice
import tech.mmarca.openvitals.domain.daily.DailyMetric
import tech.mmarca.openvitals.domain.daily.JournalAnswer
import tech.mmarca.openvitals.domain.daily.JournalFactor
import tech.mmarca.openvitals.domain.daily.HeartScale
import tech.mmarca.openvitals.domain.daily.RecoveryGap
import tech.mmarca.openvitals.domain.daily.StandingDays

class TodayDisplayStateTest {

    private val date = LocalDate.of(2026, 12, 20)
    private val zone = ZoneOffset.UTC
    private val scale = HeartScale(195, listOf(50, 100, 120, 150, 180))

    @Test fun `strain counts only the selected day and yesterday's strain raises the sleep need`() {
        val yesterdayWorkout = minutes(Instant.parse("2026-12-19T18:00:00Z"), count = 61, bpm = 155)
        val todayWorkout = minutes(Instant.parse("2026-12-20T07:00:00Z"), count = 61, bpm = 125)
        val display = buildTodayDisplay(
            inputs(heartRate = yesterdayWorkout + todayWorkout, sleep = listOf(night("2026-12-19T23:00:00Z", 8))),
        )
        // 61 minutes at half the reserve today.
        assertThat(display.strain!!.load).isWithin(0.01).of(61.0)
        assertThat(display.strainGap).isNull()
        // A hard hour yesterday adds to last night's need.
        assertThat(display.sleep!!.need.strainExtra).isGreaterThan(Duration.ZERO)
    }

    @Test fun `without HRV there is no recovery, and with too little of it the ring is calibrating`() {
        val night = listOf(night("2026-12-19T23:00:00Z", 8))
        val none = buildTodayDisplay(inputs(restingBpm = 56, sleep = night))
        assertThat(none.recovery).isNull()
        assertThat(none.day.rings.recoveryGap).isEqualTo(RecoveryGap.NO_HRV)
        assertThat(buildTodayDisplay(inputs(sleep = night, hrvNights = 5)).isCalibrating).isTrue()
        val scored = buildTodayDisplay(inputs(sleep = night, hrvNights = 20))
        assertThat(scored.recovery).isNotNull()
        assertThat(scored.optimalStrain).isNotNull()
        assertThat(scored.optimalStrain).isEqualTo(scored.coaching!!.strainRange)
    }

    @Test fun `no heart rate, no maximum and no usual rest are told apart`() {
        assertThat(buildTodayDisplay(inputs()).strainGap).isEqualTo(StrainGap.NO_HEART_RATE)
        val samples = minutes(Instant.parse("2026-12-20T07:00:00Z"), count = 10, bpm = 90)
        assertThat(buildTodayDisplay(inputs(heartRate = samples, heartScale = null)).strainGap)
            .isEqualTo(StrainGap.NO_ZONES)
        assertThat(buildTodayDisplay(inputs(heartRate = samples, restingBpm = null)).strainGap).isEqualTo(StrainGap.CALIBRATING)
    }

    @Test fun `a night ending on another day is not last night`() {
        val display = buildTodayDisplay(inputs(sleep = listOf(night("2026-12-17T23:00:00Z", 8))))
        assertThat(display.sleep).isNull()
    }

    @Test fun `the coach reads a short night as sleep debt with the bedtime of tonight's card`() {
        val display = buildTodayDisplay(
            inputs(
                sleep = listOf(night("2026-12-20T01:00:00Z", 5)),
                hrvNights = 20,
            ),
        )
        val coaching = display.coaching!!
        // The strain screen asks for no more than the coach does.
        assertThat(display.optimalStrain).isEqualTo(coaching.strainRange)
        assertThat(coaching.advice).isEqualTo(CoachAdvice.SLEEP_DEBT)
        // Woke at 06:00; 8 h and a third of the 3 h missed.
        assertThat(coaching.suggestedBedtime).isEqualTo(LocalTime.of(21, 0))
        assertThat(display.tonight!!.bedtime).isEqualTo(coaching.suggestedBedtime)
        assertThat(coachCopy(coaching)!!.body).isEqualTo(R.string.today_coach_sleep_debt_body)
    }

    @Test fun `the coach has no advice without recovery`() {
        val coaching = buildTodayDisplay(inputs()).coaching!!
        assertThat(coaching.advice).isEqualTo(CoachAdvice.NO_DATA)
        assertThat(coachCopy(coaching)).isNull()
    }

    @Test fun `the activities are the night then the workouts of the day, each with its own strain`() {
        val start = Instant.parse("2026-12-20T07:00:00Z")
        val run = workout("run", start)
        val display = buildTodayDisplay(
            inputs(
                heartRate = minutes(start, count = 61, bpm = 125),
                sleep = listOf(night("2026-12-19T22:00:00Z", 8)),
                workouts = listOf(run, workout("yesterday", start.minusSeconds(86_400)), workout("later", start.plusSeconds(20_000))),
            ),
        )
        assertThat(display.activities.map { it.workoutId }).containsExactly(null, "run", "later").inOrder()
        assertThat(display.activities[1].strain).isGreaterThan(0.0)
        assertThat(display.activities[2].strain).isNull()
    }

    @Test fun `a workout through the turn of the day is whole in the day it began`() {
        PersonalDays.update(PersonalDays(mapOf(date.plusDays(1) to Instant.parse("2026-12-21T01:30:00Z"))))
        try {
            val late = workout("late", Instant.parse("2026-12-21T01:20:00Z"))
            val display = buildTodayDisplay(inputs(workouts = listOf(late)))
            assertThat(display.activities.single { it.workoutId == "late" }.duration).isEqualTo(Duration.ofHours(1))
            val next = inputs(workouts = listOf(late)).copy(date = date.plusDays(1))
            assertThat(buildTodayDisplay(next).activities.map { it.workoutId }).doesNotContain("late")
        } finally {
            PersonalDays.update(PersonalDays())
        }
    }

    @Test fun `the comparison waits for the figures of the days before`() {
        assertThat(buildTodayDisplay(inputs()).comparison).isNull()
        val steps = (0L..5L).associate { date.minusDays(it) to if (it == 0L) 9_000L else 6_000L }
        val comparison = buildTodayDisplay(inputs().copy(figures = HistoryFigures(steps = steps))).comparison!!
        assertThat(comparison.standings.getValue(DailyMetric.STEPS).average).isEqualTo(6_000.0)
    }

    @Test fun `the journal week runs Monday to Sunday and an answer taken back does not count`() {
        val answers = listOf(
            JournalAnswer(date, JournalFactor.ALCOHOL, true, Instant.EPOCH),
            JournalAnswer(date.minusDays(1), JournalFactor.ALCOHOL, null, Instant.EPOCH),
        )
        val week = buildTodayDisplay(inputs().copy(answers = answers)).journalWeek
        assertThat(week.first().date).isEqualTo(LocalDate.of(2026, 12, 14))
        assertThat(week.filter { it.answered }.map { it.date }).containsExactly(date)
    }

    @Test fun `tonight is only on today's page`() {
        val sleep = listOf(night("2026-12-19T22:00:00Z", 8))
        assertThat(buildTodayDisplay(inputs(sleep = sleep)).tonight).isNotNull()
        val later = inputs(sleep = sleep).copy(now = Instant.parse("2026-12-22T12:00:00Z"))
        assertThat(buildTodayDisplay(later).tonight).isNull()
    }

    @Test fun `a chart line breaks where nothing was read`() {
        val points = listOf(0f, 0.01f, 0.5f).map { LinePoint(it, 0f) }
        assertThat(splitAtGaps(points, gap = 0.05f).map { it.size }).containsExactly(2, 1).inOrder()
    }

    private fun inputs(
        restingBpm: Long? = 55,
        heartRate: List<HeartRateSample> = emptyList(),
        sleep: List<SleepData> = emptyList(),
        heartScale: HeartScale? = scale,
        hrvNights: Int = 0,
        workouts: List<ExerciseData> = emptyList(),
    ) = TodayInputs(
        date = date,
        now = Instant.parse("2026-12-20T20:00:00Z"),
        reads = HistoryReads(
            first = date.minusDays(StandingDays),
            last = date,
            rings = RingReads(
                heartRate = heartRate,
                sleepSessions = sleep,
                observedMaxBpm = 190,
                sleepGoal = Duration.ofHours(8),
                zone = zone,
            ),
            restingHeartRate = restingBpm?.let { bpm ->
                (1L..28L).map { DailyRestingHR(date.minusDays(it), 55) } + DailyRestingHR(date, bpm)
            }.orEmpty(),
            hrv = if (hrvNights == 0) {
                emptyList()
            } else {
                (0L..hrvNights).map { HrvSample(date.minusDays(it).atTime(3, 0).toInstant(zone), 48.0 + it % 5, "test") }
            },
            workouts = workouts,
            heartScale = heartScale,
        ),
    )

    private fun workout(id: String, start: Instant) = ExerciseData(
        id = id,
        title = null,
        exerciseType = 0,
        startTime = start,
        endTime = start.plusSeconds(3_600),
        durationMs = 3_600_000,
        source = "test",
    )

    private fun minutes(start: Instant, count: Int, bpm: Long): List<HeartRateSample> =
        (0 until count).map { HeartRateSample(start.plusSeconds(it * 60L), bpm, "test") }

    private fun night(start: String, hours: Long): SleepData {
        val begin = Instant.parse(start)
        return SleepData(
            id = start,
            startTime = begin,
            endTime = begin.plusSeconds(hours * 3600),
            durationMs = hours * 3_600_000L,
            source = "test",
        )
    }
}
