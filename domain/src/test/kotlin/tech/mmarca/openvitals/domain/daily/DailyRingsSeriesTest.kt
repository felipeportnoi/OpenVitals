package tech.mmarca.openvitals.domain.daily

import com.google.common.truth.Truth.assertThat
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Test
import tech.mmarca.healthcalculations.model.DailyHrv
import tech.mmarca.healthcalculations.model.DailyRestingHR
import tech.mmarca.healthcalculations.model.HeartRateSample
import tech.mmarca.healthcalculations.model.SleepData

class DailyRingsSeriesTest {

    private val first = LocalDate.of(2026, 12, 14)

    @Test fun `baselines are the medians of the 28 days before, not the day itself`() {
        val resting = (1..28).map { DailyRestingHR(first.minusDays(it.toLong()), 55) } +
            DailyRestingHR(first, 70)
        val hrv = (1..28).map { DailyHrv(first.minusDays(it.toLong()), 50.0) } + DailyHrv(first, 20.0)
        val vitals = dailyVitalsWithBaselines(resting, hrv)(first)
        assertThat(vitals).isEqualTo(DayVitals(70, 55, 20.0, 50.0))
    }

    @Test fun `a day without readings has no values and an empty history no baseline`() {
        val vitals = dailyVitalsWithBaselines(emptyList(), emptyList())(first)
        assertThat(vitals).isEqualTo(DayVitals())
    }

    @Test fun `each day gets its own strain and night, and a day without either stays empty`() {
        val bounds = listOf(50, 100, 120, 150, 180)
        val workout = (0..60).map {
            HeartRateSample(Instant.parse("2026-12-14T07:00:00Z").plusSeconds(it * 60L), 125, "t")
        }
        val night = SleepData(
            id = "n",
            startTime = Instant.parse("2026-12-13T23:00:00Z"),
            endTime = Instant.parse("2026-12-14T07:00:00Z"),
            durationMs = 8 * 3_600_000L,
            source = "t",
        )
        val days = calculateDayRings(
            dates = listOf(first, first.plusDays(1)),
            vitals = { DayVitals(restingHeartRateBpm = 55, restingHeartRateBaselineBpm = 55) },
            heartRate = workout,
            zoneLowerBpm = bounds,
            sleepSessions = listOf(night),
            sleepGoal = Duration.ofHours(8),
            zone = ZoneOffset.UTC,
        )
        assertThat(days.map { it.date }).containsExactly(first, first.plusDays(1)).inOrder()
        assertThat(days[0].strain!!.load).isWithin(1e-6).of(120.0)
        assertThat(days[0].sleep!!.performance).isWithin(1e-9).of(1.0)
        assertThat(days[0].recovery!!.basis).isEqualTo(RecoveryBasis.RHR_SLEEP)
        assertThat(days[1].strain).isNull()
        assertThat(days[1].sleep).isNull()
        // Resting heart rate alone still scores, as a partial estimate.
        assertThat(days[1].recovery!!.basis).isEqualTo(RecoveryBasis.PARTIAL)
    }
}
