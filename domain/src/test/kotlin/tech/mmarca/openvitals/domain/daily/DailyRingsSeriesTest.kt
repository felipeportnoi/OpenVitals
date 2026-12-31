package tech.mmarca.openvitals.domain.daily

import com.google.common.truth.Truth.assertThat
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Test
import tech.mmarca.healthcalculations.model.DailyRestingHR
import tech.mmarca.healthcalculations.model.HeartRateSample
import tech.mmarca.healthcalculations.model.HrvSample
import tech.mmarca.healthcalculations.model.SleepData

class DailyRingsSeriesTest {

    private val first = LocalDate.of(2026, 12, 14)

    private val zone = ZoneOffset.UTC

    private fun night(day: LocalDate) = SleepData(
        id = "$day",
        startTime = day.minusDays(1).atTime(23, 0).toInstant(zone),
        endTime = day.atTime(7, 0).toInstant(zone),
        durationMs = 8 * 3_600_000L,
        source = "t",
    )

    private fun hrv(day: LocalDate, hour: Int, rmssd: Double) = HrvSample(day.atTime(hour, 0).toInstant(zone), rmssd, "t")

    private fun daysBefore(count: Int) = (count downTo 1).map { first.minusDays(it.toLong()) }

    @Test fun `what is usual comes from the days before, not the day itself`() {
        val resting = daysBefore(28).mapIndexed { index, day -> DailyRestingHR(day, if (index % 2 == 0) 54 else 57) } +
            DailyRestingHR(first, 70)
        val vitals = dailyVitals(resting, (daysBefore(40) + first).map { hrv(it, 3, 50.0) }, emptyList(), zone)(first)
        assertThat(vitals).isEqualTo(DayVitals(70, 54, 55.5, 50.0, List(30) { 50.0 }))
    }

    @Test fun `strain has no resting rate to start from before seven days of it`() {
        fun rest(days: Int) = dailyVitals(daysBefore(days).map { DailyRestingHR(it, 55) }, emptyList(), emptyList(), zone)(first)
        assertThat(rest(6).strainRestingBpm).isNull()
        assertThat(rest(7).strainRestingBpm).isEqualTo(55.0)
        assertThat(rest(0)).isEqualTo(DayVitals())
    }

    @Test fun `a night's HRV leaves the day's readings out`() {
        val byNight = nightHrv(
            samples = listOf(hrv(first, 2, 60.0), hrv(first, 5, 50.0), hrv(first, 15, 20.0), hrv(first.plusDays(1), 12, 44.0)) +
                listOf(10, 20).map { hrv(first.plusDays(2), it, 30.0) },
            sleepSessions = listOf(night(first), night(first.plusDays(1))),
            zone = zone,
        )
        // The second day's only reading is its night's; the third day's two, with no night, are nobody's.
        assertThat(byNight).containsExactly(first, 55.0, first.plusDays(1), 44.0)
    }

    private fun rings(hrvNights: Int, today: Double? = 50.0, sleep: List<SleepData> = listOf(night(first))) = calculateDayRings(
        dates = listOf(first),
        vitals = { DayVitals(hrvRmssdMs = today, earlierHrvRmssdMs = List(hrvNights) { 48.0 + it % 5 }) },
        heartRate = emptyList(),
        heartScale = null,
        workouts = emptyList(),
        sleepSessions = sleep,
        sleepGoal = Duration.ofHours(8),
        zone = zone,
    ).single()

    @Test fun `recovery waits for seven nights, for HRV and for a night`() {
        assertThat(rings(6).recoveryGap).isEqualTo(RecoveryGap.CALIBRATING)
        assertThat(rings(0, today = null).recoveryGap).isEqualTo(RecoveryGap.NO_HRV)
        assertThat(rings(14, today = null).recoveryGap).isEqualTo(RecoveryGap.NO_HRV)
        assertThat(rings(14, sleep = emptyList()).recoveryGap).isEqualTo(RecoveryGap.NO_SLEEP)
        assertThat(rings(14, today = null).recovery).isNull()
        assertThat(rings(7).recovery!!.isCalibrating).isTrue()
        assertThat(rings(14).recoveryGap).isNull()
        assertThat(rings(14).recovery).isNotNull()
    }

    @Test fun `each day gets its own strain and night, and a day without either stays empty`() {
        val workout = (0..60).map { HeartRateSample(Instant.parse("2026-12-14T07:00:00Z").plusSeconds(it * 60L), 125, "t") }
        val days = calculateDayRings(
            dates = listOf(first, first.plusDays(1)),
            vitals = { DayVitals(strainRestingBpm = 55.0) },
            heartRate = workout,
            heartScale = HeartScale(195, listOf(50, 100, 120, 150, 180)),
            workouts = emptyList(),
            sleepSessions = listOf(night(first)),
            sleepGoal = Duration.ofHours(8),
            zone = zone,
        )
        assertThat(days.map { it.date }).containsExactly(first, first.plusDays(1)).inOrder()
        // 61 minutes at half the reserve.
        assertThat(days[0].strain!!.load).isWithin(0.01).of(61.0)
        assertThat(days[0].sleep!!.performance).isWithin(1e-9).of(1.0)
        assertThat(days[1].previousDayStrain).isEqualTo(days[0].strain)
        assertThat(days[1].strain).isNull()
        assertThat(days[1].sleep).isNull()
    }
}
