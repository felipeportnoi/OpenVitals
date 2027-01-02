package tech.mmarca.openvitals.features.rings

import androidx.lifecycle.SavedStateHandle
import com.google.common.truth.Truth.assertThat
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import tech.mmarca.openvitals.core.presentation.ScreenError
import tech.mmarca.openvitals.data.strap.SkinTemperatureGaps
import tech.mmarca.openvitals.domain.daily.DailyMetric
import tech.mmarca.openvitals.domain.strap.SkinTemperatureGap
import tech.mmarca.openvitals.features.today.DailyHistorySource
import tech.mmarca.openvitals.features.today.HistoryFigures
import tech.mmarca.openvitals.features.today.emptyHistoryReads
import tech.mmarca.openvitals.util.MainDispatcherRule

class DayDetailViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val today = LocalDate.now()
    private val history = mockk<DailyHistorySource> {
        coEvery { loadRings(any(), any(), any(), any()) } answers { emptyHistoryReads(firstArg(), secondArg()) }
        coEvery { loadFigures(any(), any(), any()) } returns HistoryFigures()
    }

    private val gaps = mockk<SkinTemperatureGaps> { coEvery { of(any(), any()) } returns SkinTemperatureGap.NightsMissing(2) }

    private suspend fun DayDetailViewModel.settled() = uiState.first { !it.isLoading }

    @Test fun `coming back soon reads nothing, and a day to come cannot be chosen`() = runTest {
        val vm = DayDetailViewModel(history, gaps, SavedStateHandle())
        vm.settled()
        vm.resume()
        vm.nextDay()

        assertThat(vm.settled().selectedDate).isEqualTo(today)
        coVerify(exactly = 1) { history.loadRings(any(), any(), any(), any()) }
    }

    @Test fun `a page that failed is read again on the way back, as after a grant`() = runTest {
        coEvery { history.loadRings(any(), any(), any(), any()) } throws SecurityException("no grant")
        val vm = DayDetailViewModel(history, gaps, SavedStateHandle())
        assertThat(vm.settled().error).isEqualTo(ScreenError.PermissionDenied)

        coEvery { history.loadRings(any(), any(), any(), any()) } answers { emptyHistoryReads(firstArg(), secondArg()) }
        vm.resume()

        assertThat(vm.uiState.first { it.display != null }.error).isNull()
    }

    @Test fun `a day without skin temperature says why, and a reason that cannot be read costs nothing`() = runTest {
        val display = DayDetailViewModel(history, gaps, SavedStateHandle()).settled().display!!
        assertThat(display.gapOf(DailyMetric.SKIN_TEMPERATURE)).isEqualTo(SkinTemperatureGap.NightsMissing(2))
        assertThat(display.gapOf(DailyMetric.HRV)).isNull()

        coEvery { gaps.of(any(), any()) } throws IllegalStateException()
        assertThat(DayDetailViewModel(history, gaps, SavedStateHandle()).settled().display!!.skinTemperatureGap).isNull()
    }
}
