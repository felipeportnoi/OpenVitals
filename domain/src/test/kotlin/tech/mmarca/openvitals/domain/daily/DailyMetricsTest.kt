package tech.mmarca.openvitals.domain.daily

import com.google.common.truth.Truth.assertThat
import java.time.LocalDate
import org.junit.Test

class DailyMetricsTest {

    private val today = LocalDate.of(2026, 12, 20)

    private fun days(metric: DailyMetric, value: Double?, vararg before: Double): List<DailyMetricValues> =
        before.mapIndexed { index, it ->
            DailyMetricValues(today.minusDays(index + 1L), mapOf(metric to it))
        } + DailyMetricValues(today, value?.let { mapOf(metric to it) }.orEmpty())

    @Test fun `the average leaves the day itself and anything older than the window out`() {
        val history = days(DailyMetric.HRV, 80.0, 40.0, 60.0) +
            DailyMetricValues(today.minusDays(StandingDays + 1), mapOf(DailyMetric.HRV to 500.0))
        val standing = standingOf(DailyMetric.HRV, today, history)
        assertThat(standing.average).isEqualTo(50.0)
        assertThat(standing.value).isEqualTo(80.0)
    }

    @Test fun `the same rise is better for HRV, worse for resting heart rate and only different for breathing`() {
        fun changeOf(metric: DailyMetric) = standingOf(metric, today, days(metric, 60.0, 50.0, 50.0)).change
        assertThat(changeOf(DailyMetric.HRV)).isEqualTo(MetricChange.BETTER)
        assertThat(changeOf(DailyMetric.RESTING_HEART_RATE)).isEqualTo(MetricChange.WORSE)
        assertThat(changeOf(DailyMetric.RESPIRATORY_RATE)).isEqualTo(MetricChange.CHANGED)
    }

    @Test fun `a figure level with the average, or without one, has no arrow`() {
        val level = standingOf(DailyMetric.HRV, today, days(DailyMetric.HRV, 50.5, 50.0))
        assertThat(level.direction).isEqualTo(0)
        assertThat(level.change).isEqualTo(MetricChange.SAME)
        assertThat(standingOf(DailyMetric.HRV, today, days(DailyMetric.HRV, 50.0)).change).isNull()
        assertThat(standingOf(DailyMetric.HRV, today, days(DailyMetric.HRV, null, 50.0)).change).isNull()
    }

    @Test fun `a steady metric keeps a range as wide as the noise and needs five days`() {
        assertThat(typicalRange(DailyMetric.RESTING_HEART_RATE, List(4) { 55.0 })).isNull()
        val range = typicalRange(DailyMetric.RESTING_HEART_RATE, List(5) { 55.0 })!!
        assertThat(range.start).isEqualTo(53.0)
        assertThat(range.endInclusive).isEqualTo(57.0)
    }

    @Test fun `past the range on the good side still counts as in it`() {
        val before = doubleArrayOf(50.0, 50.0, 50.0, 50.0, 50.0)
        fun inRange(metric: DailyMetric, value: Double) = standingOf(metric, today, days(metric, value, *before)).inRange
        assertThat(inRange(DailyMetric.HRV, 90.0)).isTrue()
        assertThat(inRange(DailyMetric.HRV, 30.0)).isFalse()
        assertThat(inRange(DailyMetric.RESTING_HEART_RATE, 40.0)).isTrue()
        assertThat(inRange(DailyMetric.RESTING_HEART_RATE, 60.0)).isFalse()
        assertThat(inRange(DailyMetric.RESPIRATORY_RATE, 60.0)).isFalse()
    }

    @Test fun `the monitor counts only what it can judge`() {
        val monitor = healthMonitor(today, days(DailyMetric.HRV, 50.0, 50.0, 50.0, 50.0, 50.0, 50.0))
        assertThat(monitor.standings).hasSize(5)
        assertThat(monitor.judged).isEqualTo(1)
        assertThat(monitor.inRange).isEqualTo(1)
    }

    @Test fun `marks are judged from the side that is better`() {
        assertThat(markBounds(DailyMetric.SLEEP_SCORE)!!.levelOf(85.0)).isEqualTo(MarkLevel.IDEAL)
        assertThat(markBounds(DailyMetric.SLEEP_SCORE)!!.levelOf(69.9)).isEqualTo(MarkLevel.POOR)
        assertThat(markBounds(DailyMetric.SLEEP_STRESS)!!.levelOf(5.0)).isEqualTo(MarkLevel.IDEAL)
        assertThat(markBounds(DailyMetric.SLEEP_STRESS)!!.levelOf(16.0)).isEqualTo(MarkLevel.POOR)
        assertThat(markBounds(DailyMetric.STEPS)).isNull()
    }
}
