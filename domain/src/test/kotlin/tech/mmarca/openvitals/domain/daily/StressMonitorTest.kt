package tech.mmarca.openvitals.domain.daily

import com.google.common.truth.Truth.assertThat
import java.time.Duration
import java.time.Instant
import org.junit.Test
import tech.mmarca.healthcalculations.model.HeartRateSample

class StressMonitorTest {

    private val start = Instant.parse("2026-12-20T09:00:00Z")

    private fun at(minute: Long, bpm: Long) = HeartRateSample(start.plusSeconds(minute * 60), bpm, "test")

    /** Rest 50 and maximum 190: 113 bpm is the top of the scale. */
    private fun day(samples: List<HeartRateSample>, workouts: List<ClosedRange<Instant>> = emptyList()) =
        stressDay(samples, restingBpm = 50, maxBpm = 190, workouts = workouts, sleep = emptyList())!!

    @Test fun `rest is zero, the top is held at three and ten minutes make a point`() {
        val points = day(listOf(at(0, 50), at(10, 150), at(20, 60), at(25, 103))).points
        assertThat(points.map { it.score }).containsExactly(0.0, 3.0, 1.5).inOrder()
    }

    @Test fun `a workout and the half hour after it are not stress`() {
        val workout = start..start.plus(Duration.ofMinutes(30))
        val points = day(listOf(at(10, 160), at(55, 120), at(70, 50)), listOf(workout)).points
        assertThat(points.map { it.time }).containsExactly(start.plusSeconds(70 * 60))
    }

    @Test fun `peaks are an hour apart and at least medium`() {
        val stress = day(listOf(at(0, 113), at(20, 110), at(120, 100), at(240, 60)))
        assertThat(stress.peaks().map { it.time }).containsExactly(start, start.plusSeconds(120 * 60)).inOrder()
        assertThat(stress.timeAt(StressLevel.LOW)).isEqualTo(StressBucket)
    }

    @Test fun `without a resting rate there is nothing to measure from`() {
        assertThat(stressDay(listOf(at(0, 90)), null, 190, emptyList(), emptyList())).isNull()
    }
}
