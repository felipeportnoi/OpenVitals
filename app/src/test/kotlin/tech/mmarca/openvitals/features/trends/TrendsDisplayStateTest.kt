package tech.mmarca.openvitals.features.trends

import com.google.common.truth.Truth.assertThat
import java.time.LocalDate
import org.junit.Test
import tech.mmarca.openvitals.domain.daily.RecoveryBand

class TrendsDisplayStateTest {

    @Test fun `averages skip the days without a figure and the bands are counted`() {
        val date = LocalDate.of(2026, 12, 14)
        val days = listOf(
            day(date, recovery = 80, band = RecoveryBand.GREEN, strain = 12.0, sleep = 8.0),
            day(date.plusDays(1), recovery = 40, band = RecoveryBand.YELLOW, strain = null, sleep = 6.0),
            day(date.plusDays(2), recovery = null, band = null, strain = 8.0, sleep = null),
        )
        val summary = summarizeTrend(days)
        assertThat(summary.averageRecovery).isEqualTo(60)
        assertThat(summary.averageStrain).isWithin(1e-9).of(10.0)
        assertThat(summary.averageSleepHours).isWithin(1e-9).of(7.0)
        assertThat(summary.greenDays).isEqualTo(1)
        assertThat(summary.yellowDays).isEqualTo(1)
        assertThat(summary.redDays).isEqualTo(0)
        assertThat(summary.averageHrvMs).isNull()
    }

    private fun day(date: LocalDate, recovery: Int?, band: RecoveryBand?, strain: Double?, sleep: Double?) =
        TrendDay(date, recovery, band, strain, sleep, null, null, null, null)
}
