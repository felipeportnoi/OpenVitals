package tech.mmarca.openvitals.features.today

import com.google.common.truth.Truth.assertThat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Test
import tech.mmarca.healthcalculations.model.HeartRateSample

class HeartRateDayTest {

    private val date = LocalDate.of(2026, 12, 20)

    private fun at(time: String, bpm: Long) = HeartRateSample(Instant.parse(time), bpm, "test")

    private fun day(vararg samples: HeartRateSample) = heartRateDay(samples.toList(), date, ZoneOffset.UTC)

    @Test
    fun `the last reading is the latest one of the day, whatever the order`() {
        val day = day(
            at("2026-12-20T12:02:00Z", 90),
            at("2026-12-20T06:00:00Z", 50),
            at("2026-12-19T23:59:00Z", 40),
            at("2026-12-21T00:00:00Z", 180),
        )!!

        assertThat(day.latestBpm).isEqualTo(90)
        assertThat(day.latestTime).isEqualTo(Instant.parse("2026-12-20T12:02:00Z"))
        assertThat(day.lowestBpm to day.highestBpm).isEqualTo(50L to 90L)
    }

    @Test
    fun `the line holds the mean of each ten minutes at its time of day`() {
        val line = day(
            at("2026-12-20T00:01:00Z", 50),
            at("2026-12-20T06:00:00Z", 60),
            at("2026-12-20T06:09:00Z", 80),
            at("2026-12-20T12:00:00Z", 90),
        )!!.line

        // 50, 70 and 90: the foot, the middle and the top.
        assertThat(line.map { it.y }.toFloatArray()).usingTolerance(1e-4).containsExactly(floatArrayOf(0.1f, 0.5f, 0.9f)).inOrder()
        assertThat(line.map { it.x }.toFloatArray()).usingTolerance(0.005).containsExactly(floatArrayOf(0f, 0.25f, 0.5f)).inOrder()
    }

    @Test
    fun `a steady heart is a line in the middle and a day without readings is none`() {
        assertThat(day(at("2026-12-20T06:00:00Z", 60), at("2026-12-20T07:00:00Z", 60))!!.line.map { it.y }).containsExactly(0.5f, 0.5f)
        assertThat(day(at("2026-12-19T06:00:00Z", 60))).isNull()
    }
}
