package tech.mmarca.openvitals.features.rings

import androidx.lifecycle.SavedStateHandle
import com.google.common.truth.Truth.assertThat
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import tech.mmarca.openvitals.data.strap.SkinTemperatureGaps
import tech.mmarca.openvitals.domain.daily.DailyMetric
import tech.mmarca.openvitals.domain.daily.TrendSpan
import tech.mmarca.openvitals.domain.strap.SkinTemperatureGap
import tech.mmarca.openvitals.features.today.DailyHistorySource
import tech.mmarca.openvitals.features.today.HistoryFigures
import tech.mmarca.openvitals.features.today.emptyHistoryReads
import tech.mmarca.openvitals.navigation.TREND_METRIC_ARG
import tech.mmarca.openvitals.util.MainDispatcherRule

class MetricTrendViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val history = mockk<DailyHistorySource> {
        coEvery { loadRings(any(), any(), any(), any()) } answers { emptyHistoryReads(firstArg(), secondArg()) }
        coEvery { loadFigures(any(), any(), any()) } returns HistoryFigures()
    }

    private val gaps = mockk<SkinTemperatureGaps> { coEvery { of(any(), any()) } returns SkinTemperatureGap.NoPermission }

    private fun viewModel(metric: DailyMetric) =
        MetricTrendViewModel(history, gaps, SavedStateHandle(mapOf(TREND_METRIC_ARG to metric.name)))

    private suspend fun MetricTrendViewModel.settled() = uiState.first { !it.isLoading && it.trend != null }

    @Test fun `another metric of the same days is not read again, a refresh is`() = runTest {
        val vm = viewModel(DailyMetric.HRV)
        vm.settled()
        vm.selectMetric(DailyMetric.STEPS)
        assertThat(vm.settled().trend!!.metric).isEqualTo(DailyMetric.STEPS)
        coVerify(exactly = 1) { history.loadRings(any(), any(), any(), any()) }

        vm.refresh()
        vm.settled()
        coVerify(exactly = 2) { history.loadRings(any(), any(), any(), any()) }
    }

    @Test fun `an empty skin temperature says why up to today alone`() = runTest {
        val vm = viewModel(DailyMetric.SKIN_TEMPERATURE)
        assertThat(vm.settled().gap).isEqualTo(SkinTemperatureGap.NoPermission)
        vm.previousPeriod()
        assertThat(vm.settled().gap).isNull()
    }

    @Test fun `half a year leaves the heart rate out, and strain, which needs it, falls back to a month`() = runTest {
        val vm = viewModel(DailyMetric.HRV)
        vm.settled()
        vm.selectSpan(TrendSpan.HALF_YEAR)
        vm.settled()
        coVerify(exactly = 1) { history.loadRings(any(), any(), any(), withSamples = false) }

        vm.selectMetric(DailyMetric.STRAIN)
        assertThat(vm.settled().span).isEqualTo(TrendSpan.MONTH)

        vm.selectSpan(TrendSpan.HALF_YEAR)
        assertThat(vm.uiState.value.span).isEqualTo(TrendSpan.MONTH)
    }
}
