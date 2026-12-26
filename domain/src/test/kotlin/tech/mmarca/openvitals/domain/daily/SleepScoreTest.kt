package tech.mmarca.openvitals.domain.daily

import com.google.common.truth.Truth.assertThat
import java.time.Duration
import java.time.Instant
import org.junit.Test
import tech.mmarca.healthcalculations.model.HeartRateSample

class SleepScoreTest {

    private val bedtime = Instant.parse("2026-12-19T23:00:00Z")

    private fun night(asleepHours: Long, inBedHours: Long, performance: Double, consistency: Int?) = DailySleepSummary(
        asleep = Duration.ofHours(asleepHours),
        inBed = Duration.ofHours(inBedHours),
        need = SleepNeed(Duration.ofHours(8), Duration.ofHours(8), Duration.ZERO, Duration.ZERO),
        performance = performance,
        stages = null,
        consistencyPercent = consistency,
        bedtime = bedtime,
        wakeTime = bedtime.plus(Duration.ofHours(inBedHours)),
    )

    @Test fun `the mark weighs hours, consistency, efficiency and calm`() {
        // 0.5 * 100 + 0.2 * 50 + 0.2 * 80 + 0.1 * 50
        assertThat(sleepScore(night(8, 10, 1.2, 50), stressPercent = 20.0)).isEqualTo(81)
    }

    @Test fun `what is not known shares its weight out`() {
        // (0.5 * 100 + 0.2 * 80) / 0.7
        assertThat(sleepScore(night(8, 10, 1.0, null))).isEqualTo(94)
        assertThat(sleepScore(null)).isNull()
    }

    @Test fun `the night's stress splits by heart rate over rest, and a gap counts five minutes`() {
        val samples = listOf(0L to 50L, 1L to 58L, 2L to 65L, 60L to 50L).map { (minute, bpm) ->
            HeartRateSample(bedtime.plusSeconds(minute * 60), bpm, "test")
        }
        val stress = sleepStress(samples, bedtime, bedtime.plus(Duration.ofHours(8)), restingBpm = 50)!!
        assertThat(stress.low).isEqualTo(Duration.ofMinutes(1))
        assertThat(stress.medium).isEqualTo(Duration.ofMinutes(1))
        assertThat(stress.high).isEqualTo(MaxReadingGap)
        assertThat(sleepStress(samples, bedtime, bedtime.plusSeconds(3600), restingBpm = null)).isNull()
    }
}
