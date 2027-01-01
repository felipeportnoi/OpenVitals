package tech.mmarca.openvitals.features.today

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import tech.mmarca.openvitals.domain.daily.DailyMetric
import tech.mmarca.openvitals.domain.daily.MetricStanding

class VerdictTest {

    private fun verdict(metric: DailyMetric, value: Double?, usual: ClosedFloatingPointRange<Double>? = 50.0..60.0, dayIsOver: Boolean = false) =
        MetricStanding(metric, value, average = null, typical = usual).verdict(dayIsOver)

    @Test
    fun `past the usual range is excellent on the good side and a warning on the other`() {
        assertThat(verdict(DailyMetric.HRV, 65.0)).isEqualTo(Verdict.EXCELLENT)
        assertThat(verdict(DailyMetric.HRV, 55.0)).isEqualTo(Verdict.NORMAL)
        assertThat(verdict(DailyMetric.HRV, 45.0)).isEqualTo(Verdict.WATCH)
        assertThat(verdict(DailyMetric.RESTING_HEART_RATE, 45.0)).isEqualTo(Verdict.EXCELLENT)
        assertThat(verdict(DailyMetric.RESTING_HEART_RATE, 65.0)).isEqualTo(Verdict.WATCH)
    }

    @Test
    fun `a metric with no good side is a warning on both`() {
        assertThat(verdict(DailyMetric.RESPIRATORY_RATE, 45.0)).isEqualTo(Verdict.WATCH)
        assertThat(verdict(DailyMetric.RESPIRATORY_RATE, 65.0)).isEqualTo(Verdict.WATCH)
    }

    @Test
    fun `what adds up through the day is not judged low before it ends`() {
        assertThat(verdict(DailyMetric.STEPS, 10.0)).isEqualTo(Verdict.IN_PROGRESS)
        assertThat(verdict(DailyMetric.STEPS, 10.0, dayIsOver = true)).isEqualTo(Verdict.WATCH)
        assertThat(verdict(DailyMetric.STRAIN, 70.0)).isEqualTo(Verdict.ABOVE)
    }

    @Test
    fun `a night far longer than usual is not praised`() {
        assertThat(verdict(DailyMetric.SLEEP_TIME, 70.0)).isEqualTo(Verdict.ABOVE)
        assertThat(verdict(DailyMetric.SLEEP_TIME, 45.0)).isEqualTo(Verdict.WATCH)
    }

    @Test
    fun `a mark with goals needs no usual range`() {
        assertThat(verdict(DailyMetric.SLEEP_CONSISTENCY, 85.0, usual = null)).isEqualTo(Verdict.EXCELLENT)
        assertThat(verdict(DailyMetric.SLEEP_CONSISTENCY, 75.0, usual = null)).isEqualTo(Verdict.WATCH)
        assertThat(verdict(DailyMetric.SLEEP_CONSISTENCY, 35.0, usual = null)).isEqualTo(Verdict.POOR)
    }

    @Test
    fun `no figure and no usual range are told apart`() {
        assertThat(verdict(DailyMetric.HRV, null)).isEqualTo(Verdict.NO_DATA)
        assertThat(verdict(DailyMetric.HRV, 55.0, usual = null)).isEqualTo(Verdict.LEARNING)
    }
}
