package tech.mmarca.openvitals.features.trends

import com.google.common.truth.Truth.assertThat
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import tech.mmarca.openvitals.core.period.TimeRange
import tech.mmarca.openvitals.core.presentation.ScreenError
import tech.mmarca.openvitals.data.repository.contract.ActivityRepository
import tech.mmarca.openvitals.data.repository.contract.FakePreferences
import tech.mmarca.openvitals.data.repository.contract.HeartRepository
import tech.mmarca.openvitals.features.today.DailyRingSources
import tech.mmarca.openvitals.features.today.emptyRingReads
import tech.mmarca.openvitals.util.MainDispatcherRule

class TrendsViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val heart = mockk<HeartRepository> {
        coEvery { loadDailyRestingHR(any(), any()) } returns emptyList()
        coEvery { loadHrvSamples(any(), any()) } returns emptyList()
    }
    private val activity = mockk<ActivityRepository> { coEvery { loadWorkouts(any(), any()) } returns emptyList() }
    private val sources = mockk<DailyRingSources> {
        coEvery { load(any(), any(), any()) } returns emptyRingReads()
        every { heartScale(any(), any()) } returns null
    }

    private fun viewModel() = TrendsViewModel(heart, activity, sources, FakePreferences())

    private suspend fun TrendsViewModel.settled() = uiState.first { !it.isLoading }

    @Test fun `days without data stay in the period, and a day alone is not a range here`() = runTest {
        val vm = viewModel()
        val display = vm.settled().display!!
        assertThat(display.days).isNotEmpty()
        assertThat(display.strainNeedsZones).isTrue()

        vm.selectRange(TimeRange.DAY)
        assertThat(vm.uiState.value.selectedRange).isEqualTo(TimeRange.WEEK)
    }

    @Test fun `workouts without a grant only leave strength training out`() = runTest {
        coEvery { activity.loadWorkouts(any(), any()) } throws SecurityException("no grant")

        val state = viewModel().settled()

        assertThat(state.error).isNull()
        assertThat(state.display).isNotNull()
    }

    @Test fun `heart data without a grant is a missing grant`() = runTest {
        coEvery { heart.loadHrvSamples(any(), any()) } throws SecurityException("no grant")

        assertThat(viewModel().settled().error).isEqualTo(ScreenError.PermissionDenied)
    }
}
