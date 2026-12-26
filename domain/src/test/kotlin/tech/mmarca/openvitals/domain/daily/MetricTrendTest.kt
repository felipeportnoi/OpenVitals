package tech.mmarca.openvitals.domain.daily

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MetricTrendTest {

    private val last = LocalDate.of(2026, 9, 30)

    private fun days(metric: DailyMetric, vararg newestFirst: Double?) = newestFirst.mapIndexed { index, value ->
        DailyMetricValues(last.minusDays(index.toLong()), if (value == null) emptyMap() else mapOf(metric to value))
    }

    @Test fun `a week is averaged over its recorded days and set against the week before`() {
        val trend = metricTrend(
            DailyMetric.HRV,
            TrendSpan.WEEK,
            last,
            days(DailyMetric.HRV, 60.0, null, 60.0, 60.0, 60.0, 60.0, 60.0) +
                (7L..13L).map { DailyMetricValues(last.minusDays(it), mapOf(DailyMetric.HRV to 50.0)) },
        )

        assertEquals(7, trend.points.size)
        assertNull(trend.points[5].value)
        assertEquals(60.0, trend.average!!, 0.001)
        assertEquals(20.0, trend.changePercent!!, 0.001)
    }

    @Test fun `a day counts by the metric's own goal`() {
        val trend = metricTrend(
            DailyMetric.SLEEP_SCORE,
            TrendSpan.WEEK,
            last,
            days(DailyMetric.SLEEP_SCORE, 90.0, 85.0, 75.0, 60.0),
        )

        assertEquals(
            listOf(TrendSlice.IDEAL to 2, TrendSlice.FAIR to 1, TrendSlice.POOR to 1),
            trend.breakdown,
        )
    }

    @Test fun `half a year is drawn a week to a point`() {
        val trend = metricTrend(DailyMetric.STEPS, TrendSpan.HALF_YEAR, last, days(DailyMetric.STEPS, 1000.0, 3000.0))

        assertEquals(26, trend.points.size)
        assertEquals(2000.0, trend.points.last().value!!, 0.001)
        assertNull(trend.changePercent)
    }

    @Test fun `without a recorded day there is no average and nothing to split`() {
        val trend = metricTrend(DailyMetric.STEPS, TrendSpan.WEEK, last, emptyList())

        assertNull(trend.average)
        assertEquals(0, trend.recordedDays)
    }

    @Test fun `a metric worked out from every heart rate sample has no half year`() {
        assertEquals(listOf(TrendSpan.WEEK, TrendSpan.MONTH), trendSpans(DailyMetric.STRAIN))
        assertEquals(TrendSpan.entries, trendSpans(DailyMetric.HRV))
    }
}
