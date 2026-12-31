package tech.mmarca.openvitals.domain.daily

import com.google.common.truth.Truth.assertThat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.math.exp
import kotlin.math.sqrt
import org.junit.Test
import tech.mmarca.healthcalculations.insights.StrengthAnalysis
import tech.mmarca.healthcalculations.model.ExerciseData
import tech.mmarca.healthcalculations.model.HeartRateSample
import tech.mmarca.healthcalculations.preferences.BodyProfile

/** The reference values are the worked examples of whoop-formulas' README. */
class RecoveryStrainTest {

    private val start = Instant.parse("2026-12-20T07:00:00Z")

    /** 30 nights whose medians over 7 and 30 are 50 ms, with a deviation of ln(HRV) of 0.15. */
    private val nights = List(30) { 50 * exp(listOf(0.0, 1.0, -1.0)[it % 3] * 0.15 * sqrt(29.0 / 20.0)) }

    private fun recovery(hrv: Double, past: List<Double> = nights, sleep: Double = 80.0, consistency: Double? = 60.0) =
        calculateRecovery(RecoveryInputs(hrv, past, sleep, consistency))

    @Test fun `recovery gives the reference's three examples`() {
        // The README rounds its constants: 55 ms gives 80.5 with the exact ones, 80 there.
        mapOf(55.0 to 80.0, 50.0 to 67.0, 45.0 to 54.0).forEach { (hrv, expected) ->
            assertThat(recoveryPercent(RecoveryInputs(hrv, nights, 80.0, 60.0))).isWithin(0.6).of(expected)
        }
        assertThat(listOf(55.0, 50.0, 45.0).map { recovery(it).band })
            .containsExactly(RecoveryBand.GREEN, RecoveryBand.GREEN, RecoveryBand.YELLOW).inOrder()
    }

    @Test fun `a lower HRV never scores more, however low`() {
        val scores = (10..90).map { recoveryPercent(RecoveryInputs(it.toDouble(), nights, 80.0, 60.0)) }
        assertThat(scores).isInOrder()
        assertThat(scores.first()).isLessThan(50.0)
    }

    @Test fun `better sleep scores more and an unknown consistency counts as 80`() {
        assertThat(recovery(50.0, sleep = 95.0).score).isGreaterThan(recovery(50.0, sleep = 60.0).score)
        assertThat(recovery(50.0, consistency = null)).isEqualTo(recovery(50.0, consistency = 80.0))
    }

    @Test fun `only an HRV over two deviations above the usual is a spike`() {
        assertThat(recovery(50 * exp(0.29)).hrvSpike).isFalse()
        assertThat(recovery(50 * exp(0.32)).hrvSpike).isTrue()
        assertThat(recovery(50 * exp(-0.5)).hrvSpike).isFalse()
    }

    @Test fun `only the last 30 nights count`() {
        assertThat(recovery(50.0, past = List(20) { 200.0 } + nights)).isEqualTo(recovery(50.0))
    }

    // -------------------------------------------------------------- strain

    private val scale = HeartScale(maxBpm = 190, zoneLowerBpm = listOf(60, 100, 120, 140, 180))

    private fun minutes(count: Int, bpm: Long, from: Instant = start) =
        (0 until count).map { HeartRateSample(from.plusSeconds(it * 60L), bpm, "test") }

    @Test fun `45 minutes at 150 give the reference's 11,6`() {
        assertThat(calculateStrain(minutes(45, 150), 60.0, scale)!!.strain).isWithin(0.05).of(11.6)
    }

    @Test fun `a day at rest stays at the curve's floor and an impossible day at 21`() {
        assertThat(calculateStrain(minutes(1440, 62), 60.0, scale)!!.strain).isWithin(0.05).of(3.8)
        assertThat(calculateStrain(minutes(1440, 188), 60.0, scale)!!.strain).isEqualTo(MaxStrain)
    }

    @Test fun `how often the band reads does not change the strain, and hours without it add nothing`() {
        val everyMinute = calculateStrain(minutes(61, 150), 60.0, scale)!!
        val everyFiveSeconds = calculateStrain(
            (0..720).map { HeartRateSample(start.plusSeconds(it * 5L), 150, "test") },
            60.0,
            scale,
        )!!
        val withGap = calculateStrain(minutes(31, 150) + minutes(30, 150, start.plusSeconds(6 * 3600)), 60.0, scale)!!
        assertThat(everyFiveSeconds.strain).isWithin(0.1).of(everyMinute.strain)
        assertThat(withGap.load).isWithin(1e-6).of(everyMinute.load)
    }

    @Test fun `strength adds inside the logarithm`() {
        val without = calculateStrain(minutes(60, 90), 60.0, scale)!!
        val with = calculateStrain(minutes(60, 90), 60.0, scale, strengthMinutes = 60.0)!!
        assertThat(with.load).isWithin(1e-6).of(without.load + 60)
        assertThat(with.strain).isWithin(0.1).of(8.0)
    }

    @Test fun `no strain without two readings or with a rest above the maximum`() {
        assertThat(calculateStrain(minutes(1, 150), 60.0, scale)).isNull()
        assertThat(calculateStrain(minutes(10, 150), 190.0, scale)).isNull()
    }

    private fun lifting(fromMinute: Long, minutes: Long, type: Int = StrengthAnalysis.EXERCISE_TYPES.first()) = ExerciseData(
        id = "$fromMinute",
        title = null,
        exerciseType = type,
        startTime = start.plusSeconds(fromMinute * 60),
        endTime = start.plusSeconds((fromMinute + minutes) * 60),
        durationMs = minutes * 60_000,
        source = "test",
    )

    @Test fun `a session recorded twice counts once and a long one stops adding at 90 minutes`() {
        val day = LocalDate.of(2026, 12, 20)
        assertThat(strengthByDay(listOf(lifting(5, 60), lifting(0, 60), lifting(0, 60, type = 0)), ZoneOffset.UTC))
            .containsExactly(day, StrengthDay(minutes = 65.0, loadMinutes = 65.0))
        assertThat(strengthByDay(listOf(lifting(0, 150), lifting(300, 30)), ZoneOffset.UTC))
            .containsExactly(day, StrengthDay(minutes = 180.0, loadMinutes = 120.0))
    }

    @Test fun `a measured maximum counts only above the one of the age`() {
        val today = LocalDate.of(2026, 12, 20)
        // 208 - 0.7 * 30 = 187.
        val profile = BodyProfile(birthYear = 1996)
        assertThat(measuredMaxAbovePredicted(178, profile, today)).isNull()
        assertThat(measuredMaxAbovePredicted(193, profile, today)).isEqualTo(193)
        assertThat(measuredMaxAbovePredicted(178, BodyProfile(), today)).isEqualTo(178)
    }
}
