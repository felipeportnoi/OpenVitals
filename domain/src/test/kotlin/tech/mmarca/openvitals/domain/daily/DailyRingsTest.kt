package tech.mmarca.openvitals.domain.daily

import com.google.common.truth.Truth.assertThat
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
import org.junit.Test
import tech.mmarca.healthcalculations.model.SleepData
import tech.mmarca.healthcalculations.model.SleepStage

class DailyRingsTest {

    @Test fun `recovery on baseline with full sleep is green and uses all three signals`() {
        val recovery = calculateRecovery(
            RecoveryInputs(
                hrvRmssdMs = 50.0,
                hrvBaselineRmssdMs = 50.0,
                restingHeartRateBpm = 55,
                restingHeartRateBaselineBpm = 55,
                sleepPerformance = 1.0,
            ),
        )!!
        assertThat(recovery.basis).isEqualTo(RecoveryBasis.HRV_RHR_SLEEP)
        // 65 * 0.5 + 65 * 0.25 + 100 * 0.25
        assertThat(recovery.score).isEqualTo(74)
        assertThat(recovery.band).isEqualTo(RecoveryBand.GREEN)
        assertThat(recovery.hrvPercentFromBaseline).isEqualTo(0)
    }

    @Test fun `recovery without HRV weighs resting heart rate and sleep evenly`() {
        val recovery = calculateRecovery(
            RecoveryInputs(
                hrvRmssdMs = null,
                hrvBaselineRmssdMs = 48.0,
                restingHeartRateBpm = 60,
                restingHeartRateBaselineBpm = 55,
                sleepPerformance = 0.7,
            ),
        )!!
        assertThat(recovery.basis).isEqualTo(RecoveryBasis.RHR_SLEEP)
        assertThat(recovery.hrvComponent).isNull()
        assertThat(recovery.restingHeartRateDeltaBpm).isEqualTo(5)
        assertThat(recovery.band).isEqualTo(RecoveryBand.YELLOW)
    }

    @Test fun `low HRV and high resting heart rate after a short night is red`() {
        val recovery = calculateRecovery(
            RecoveryInputs(
                hrvRmssdMs = 30.0,
                hrvBaselineRmssdMs = 50.0,
                restingHeartRateBpm = 64,
                restingHeartRateBaselineBpm = 55,
                sleepPerformance = 0.55,
            ),
        )!!
        assertThat(recovery.band).isEqualTo(RecoveryBand.RED)
    }

    @Test fun `HRV without a baseline does not count`() {
        val recovery = calculateRecovery(
            RecoveryInputs(
                hrvRmssdMs = 40.0,
                hrvBaselineRmssdMs = null,
                restingHeartRateBpm = 55,
                restingHeartRateBaselineBpm = 55,
                sleepPerformance = 1.0,
            ),
        )!!
        assertThat(recovery.basis).isEqualTo(RecoveryBasis.RHR_SLEEP)
    }

    @Test fun `no resting heart rate and no sleep gives no recovery`() {
        assertThat(calculateRecovery(RecoveryInputs(40.0, 40.0, null, null, null))).isNull()
    }

    @Test fun `zone 1 alone adds no strain and an hour in zone 3 is moderate`() {
        val allDayLight = calculateStrain(listOf(Duration.ofHours(14), Duration.ZERO, Duration.ZERO, Duration.ZERO, Duration.ZERO))
        assertThat(allDayLight.strain).isEqualTo(0.0)

        val hourZone3 = calculateStrain(listOf(Duration.ZERO, Duration.ZERO, Duration.ofHours(1), Duration.ZERO, Duration.ZERO))
        assertThat(hourZone3.load).isEqualTo(120.0)
        assertThat(hourZone3.strain).isWithin(0.5).of(12.0)
    }

    @Test fun `strain never passes 21 and grows with load`() {
        assertThat(strainFromLoad(10_000.0)).isAtMost(MaxStrain)
        assertThat(strainFromLoad(200.0)).isGreaterThan(strainFromLoad(100.0))
    }

    @Test fun `sleep need adds strain and a third of the debt`() {
        val need = calculateSleepNeed(
            baseline = Duration.ofHours(8),
            previousDayStrain = MaxStrain,
            earlierNightsAsleep = listOf(Duration.ofHours(6), Duration.ofHours(7), Duration.ofHours(8), Duration.ofHours(4)),
        )
        assertThat(need.strainExtra).isEqualTo(Duration.ofMinutes(45))
        // Shortfall of the three nights before: 2h + 1h + 0 = 3h, a third repaid.
        assertThat(need.debtExtra).isEqualTo(Duration.ofHours(1))
        assertThat(need.total).isEqualTo(Duration.ofMinutes(8 * 60 + 45 + 60))
    }

    @Test fun `sleep summary reads stages and performance`() {
        val start = Instant.parse("2026-12-19T23:00:00Z")
        val night = night(start, hours = 8, stages = listOf(
            SleepStage(start, start.plusSeconds(4 * 3600), SleepStage.STAGE_LIGHT),
            SleepStage(start.plusSeconds(4 * 3600), start.plusSeconds(6 * 3600), SleepStage.STAGE_DEEP),
            SleepStage(start.plusSeconds(6 * 3600), start.plusSeconds(7 * 3600 + 1800), SleepStage.STAGE_REM),
            SleepStage(start.plusSeconds(7 * 3600 + 1800), start.plusSeconds(8 * 3600), SleepStage.STAGE_AWAKE),
        ))
        val summary = summarizeSleep(night, emptyList(), Duration.ofHours(8), null, ZoneOffset.UTC)!!
        assertThat(summary.stages).isEqualTo(SleepStageMinutes(240, 120, 90, 30))
        assertThat(summary.asleep).isEqualTo(Duration.ofMinutes(450))
        assertThat(summary.performance).isWithin(1e-9).of(450.0 / 480.0)
        assertThat(summary.consistencyPercent).isNull()
    }

    @Test fun `a regular schedule across midnight scores high consistency`() {
        val nights = (0 until 7).map { day ->
            // Bedtime alternates 23:45 and 00:15: 15 minutes either side of midnight.
            val start = Instant.parse("2026-12-10T23:45:00Z")
                .plusSeconds(day * 86_400L + if (day % 2 == 0) 0 else 1800)
            night(start, hours = 8)
        }
        assertThat(sleepConsistency(nights, ZoneOffset.UTC)).isEqualTo(85)
    }

    @Test fun `main sleep per night keeps the longest session of each day`() {
        val main = night(Instant.parse("2026-12-19T23:00:00Z"), hours = 7)
        val nap = night(Instant.parse("2026-12-20T13:00:00Z"), hours = 1)
        val byNight = mainSleepPerNight(listOf(nap, main), ZoneOffset.UTC)
        assertThat(byNight.values.single()).isEqualTo(main)
    }

    private fun night(start: Instant, hours: Long, stages: List<SleepStage> = emptyList()): SleepData {
        val end = start.plusSeconds(hours * 3600)
        return SleepData(
            id = start.toString(),
            startTime = start,
            endTime = end,
            durationMs = hours * 3_600_000L,
            source = "test",
            stages = stages,
        )
    }
}
