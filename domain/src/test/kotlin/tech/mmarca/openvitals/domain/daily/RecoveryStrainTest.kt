package tech.mmarca.openvitals.domain.daily

import com.google.common.truth.Truth.assertThat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Test
import tech.mmarca.healthcalculations.insights.StrengthAnalysis
import tech.mmarca.healthcalculations.model.ExerciseData
import tech.mmarca.healthcalculations.model.HeartRateSample
import tech.mmarca.healthcalculations.preferences.BodyProfile

/** Recovery's reference values come from the code its weights were fitted with, on made-up nights; strain's from whoop-formulas' README. */
class RecoveryStrainTest {

    private val start = Instant.parse("2026-12-20T07:00:00Z")

    private val steady = listOf(48, 50, 47, 52, 49, 51, 50).map { it.toDouble() }
    private val varied = listOf(
        38, 52, 61, 47, 44, 58, 70, 41, 49, 55, 63, 39, 51, 46, 57,
        66, 43, 48, 60, 54, 45, 50, 42, 59, 53, 40, 56, 47, 62, 49,
    ).map { it.toDouble() }

    private fun recovery(hrv: Double, past: List<Double> = varied, sleep: Double = 80.0) =
        calculateRecovery(RecoveryInputs(hrv, past, sleep))

    @Test fun `recovery gives the reference values`() {
        listOf(
            RecoveryInputs(55.0, steady, 85.0) to 96.36,
            RecoveryInputs(50.0, steady + steady, 80.0) to 74.40,
            RecoveryInputs(44.0, varied, 62.0) to 39.33,
            RecoveryInputs(58.0, varied, 91.0) to 79.76,
            RecoveryInputs(39.0, varied, 48.0) to 17.84,
            RecoveryInputs(75.0, varied, 83.0) to 96.11,
            RecoveryInputs(50.0, varied.take(14), 70.0) to 59.27,
        ).forEach { (inputs, expected) -> assertThat(recoveryPercent(inputs)).isWithin(0.006).of(expected) }
    }

    @Test fun `a higher HRV or better sleep never scores less`() {
        val byHrv = (10..120).map { recoveryPercent(RecoveryInputs(it.toDouble(), varied, 80.0)) }
        val bySleep = (0..100).map { recoveryPercent(RecoveryInputs(50.0, varied, it.toDouble())) }
        assertThat(byHrv).isInStrictOrder()
        assertThat(bySleep).isInStrictOrder()
    }

    @Test fun `only an HRV over two deviations above the usual is a spike`() {
        assertThat(recovery(55.0, steady).hrvSpike).isTrue()
        assertThat(recovery(75.0).hrvSpike).isTrue()
        assertThat(recovery(58.0).hrvSpike).isFalse()
        assertThat(recovery(20.0).hrvSpike).isFalse()
    }

    @Test fun `a score from under fourteen nights is marked as calibrating`() {
        assertThat(recovery(50.0, varied.take(13)).isCalibrating).isTrue()
        assertThat(recovery(50.0, varied.take(14)).isCalibrating).isFalse()
    }

    @Test fun `only the last 30 nights count`() {
        assertThat(recovery(50.0, past = List(20) { 200.0 } + varied)).isEqualTo(recovery(50.0))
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
        // Reference values from the measurement, an hour at 90 bpm with these sessions in the day.
        fun strain(vararg sessions: ExerciseData): Double {
            val strength = strengthByDay(sessions.toList(), ZoneOffset.UTC).values.singleOrNull()?.loadMinutes ?: 0.0
            return calculateStrain(minutes(60, 90), 60.0, scale, strength)!!.strain
        }
        assertThat(strain()).isWithin(0.006).of(3.76)
        assertThat(strain(lifting(0, 30))).isWithin(0.006).of(7.72)
        assertThat(strain(lifting(0, 60))).isWithin(0.006).of(10.41)
        assertThat(strain(lifting(0, 90))).isWithin(0.006).of(10.41)
        assertThat(strain(lifting(0, 40), lifting(200, 40))).isWithin(0.006).of(11.83)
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

    @Test fun `a session recorded twice counts once and a long one stops adding at 60 minutes`() {
        val day = LocalDate.of(2026, 12, 20)
        assertThat(strengthByDay(listOf(lifting(5, 60), lifting(0, 60), lifting(0, 60, type = 0)), ZoneOffset.UTC))
            .containsExactly(day, StrengthDay(minutes = 65.0, loadMinutes = 60.0))
        assertThat(strengthByDay(listOf(lifting(0, 150), lifting(300, 30)), ZoneOffset.UTC))
            .containsExactly(day, StrengthDay(minutes = 180.0, loadMinutes = 90.0))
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
