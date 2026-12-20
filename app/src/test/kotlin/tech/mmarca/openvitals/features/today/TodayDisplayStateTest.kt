package tech.mmarca.openvitals.features.today

import com.google.common.truth.Truth.assertThat
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import org.junit.Test
import tech.mmarca.healthcalculations.model.HeartRateSample
import tech.mmarca.healthcalculations.model.SleepData
import tech.mmarca.openvitals.R
import tech.mmarca.openvitals.domain.daily.CoachAdvice
import tech.mmarca.openvitals.domain.daily.RecoveryBasis
import tech.mmarca.openvitals.domain.model.DashboardData

class TodayDisplayStateTest {

    private val date = LocalDate.of(2026, 12, 20)
    private val zone = ZoneOffset.UTC
    private val bounds = listOf(50, 100, 120, 150, 180)

    @Test fun `strain counts only the selected day and yesterday's strain raises the sleep need`() {
        val yesterdayWorkout = minutes(Instant.parse("2026-12-19T18:00:00Z"), count = 61, bpm = 155)
        val todayWorkout = minutes(Instant.parse("2026-12-20T07:00:00Z"), count = 61, bpm = 125)
        val display = buildTodayDisplay(
            inputs(heartRate = yesterdayWorkout + todayWorkout, sleep = listOf(night("2026-12-19T23:00:00Z", 8))),
        )
        // An hour in zone 3 today: load 120.
        assertThat(display.strain!!.load).isWithin(1e-6).of(120.0)
        assertThat(display.strainGap).isNull()
        // An hour in zone 4 yesterday adds to last night's need.
        assertThat(display.sleep!!.need.strainExtra).isGreaterThan(Duration.ZERO)
    }

    @Test fun `without HRV recovery uses resting heart rate and sleep`() {
        val display = buildTodayDisplay(
            inputs(
                data = DashboardData(date = date, restingHeartRateBpm = 56, restingHeartRateBaselineBpm = 55),
                sleep = listOf(night("2026-12-19T23:00:00Z", 8)),
            ),
        )
        assertThat(display.recovery!!.basis).isEqualTo(RecoveryBasis.RHR_SLEEP)
        assertThat(display.optimalStrain).isNotNull()
    }

    @Test fun `no zones and no heart rate are told apart`() {
        assertThat(buildTodayDisplay(inputs()).strainGap).isEqualTo(StrainGap.NO_HEART_RATE)
        val samples = minutes(Instant.parse("2026-12-20T07:00:00Z"), count = 10, bpm = 90)
        assertThat(buildTodayDisplay(inputs(heartRate = samples, zoneLowerBpm = null)).strainGap)
            .isEqualTo(StrainGap.NO_ZONES)
    }

    @Test fun `a night ending on another day is not last night`() {
        val display = buildTodayDisplay(inputs(sleep = listOf(night("2026-12-17T23:00:00Z", 8))))
        assertThat(display.sleep).isNull()
    }

    @Test fun `the coach reads a short night as sleep debt with a bedtime from the wake time`() {
        val display = buildTodayDisplay(
            inputs(
                data = DashboardData(date = date, restingHeartRateBpm = 55, restingHeartRateBaselineBpm = 55),
                sleep = listOf(night("2026-12-20T01:00:00Z", 5)),
            ),
        )
        val coaching = display.coaching!!
        assertThat(coaching.advice).isEqualTo(CoachAdvice.SLEEP_DEBT)
        // Woke at 06:00 with an 8 h need.
        assertThat(coaching.suggestedBedtime).isEqualTo(LocalTime.of(22, 0))
        assertThat(coachCopy(coaching)!!.body).isEqualTo(R.string.today_coach_sleep_debt_body)
    }

    @Test fun `the coach has no advice without recovery`() {
        val coaching = buildTodayDisplay(inputs()).coaching!!
        assertThat(coaching.advice).isEqualTo(CoachAdvice.NO_DATA)
        assertThat(coachCopy(coaching)).isNull()
    }

    private fun inputs(
        data: DashboardData = DashboardData(date = date),
        heartRate: List<HeartRateSample> = emptyList(),
        sleep: List<SleepData> = emptyList(),
        zoneLowerBpm: List<Int>? = bounds,
    ) = TodayInputs(
        date = date,
        data = data,
        heartRate = heartRate,
        sleepSessions = sleep,
        zoneLowerBpm = zoneLowerBpm,
        sleepGoal = Duration.ofHours(8),
        zone = zone,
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
