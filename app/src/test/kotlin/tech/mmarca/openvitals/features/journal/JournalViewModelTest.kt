package tech.mmarca.openvitals.features.journal

import androidx.lifecycle.SavedStateHandle
import com.google.common.truth.Truth.assertThat
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import java.time.LocalDate
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import tech.mmarca.openvitals.core.presentation.ScreenError
import tech.mmarca.openvitals.data.repository.contract.ActivityRepository
import tech.mmarca.openvitals.data.repository.contract.CaffeineRepository
import tech.mmarca.openvitals.data.repository.contract.FakeJournalRepository
import tech.mmarca.openvitals.data.repository.contract.HeartRepository
import tech.mmarca.openvitals.data.repository.contract.JournalRepository
import tech.mmarca.openvitals.domain.daily.JournalAnswer
import tech.mmarca.openvitals.domain.daily.JournalFactor
import tech.mmarca.openvitals.features.today.DailyRingSources
import tech.mmarca.openvitals.features.today.emptyRingReads
import tech.mmarca.openvitals.navigation.SELECTED_DAY_ARG
import tech.mmarca.openvitals.util.MainDispatcherRule

class JournalViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val yesterday = LocalDate.now().minusDays(1)
    private val answers = FakeJournalRepository()
    private val heart = mockk<HeartRepository> {
        coEvery { loadDailyRestingHR(any(), any()) } returns emptyList()
        coEvery { loadHrvSamples(any(), any()) } returns emptyList()
    }

    private fun viewModel(journal: JournalRepository = answers, opened: LocalDate? = null) = JournalViewModel(
        journalRepository = journal,
        heartRepository = heart,
        // Neither grant is there: nothing is detected.
        activityRepository = mockk<ActivityRepository> { coEvery { loadWorkouts(any(), any()) } throws SecurityException("no grant") },
        caffeineRepository = mockk<CaffeineRepository> { coEvery { loadCaffeineData(any()) } throws SecurityException("no grant") },
        ringSources = mockk<DailyRingSources> { coEvery { loadForRecovery(any(), any()) } returns emptyRingReads() },
        screenUseSource = mockk<ScreenUseSource> { every { hasAccess() } returns false },
        savedStateHandle = SavedStateHandle(opened?.let { mapOf(SELECTED_DAY_ARG to it.toString()) }.orEmpty()),
    )

    private suspend fun JournalViewModel.settled() = uiState.first { !it.isLoading }

    private fun JournalUiState.alcohol() = display!!.rows.single { it.factor == JournalFactor.ALCOHOL }.value

    @Test fun `without the grants the questions are still there to answer`() = runTest {
        val state = viewModel().settled()

        assertThat(state.error).isNull()
        assertThat(state.screenUseAccess).isFalse()
        assertThat(state.display!!.rows.map { it.factor }).containsExactlyElementsIn(JournalFactor.entries)
    }

    @Test fun `an answer belongs to the day shown, and can be taken back`() = runTest {
        val vm = viewModel()
        vm.settled()
        vm.previousDay()
        vm.settled()

        vm.answer(JournalFactor.ALCOHOL, true)
        assertThat(vm.uiState.first { it.display != null && it.alcohol() != null }.alcohol()!!.value).isTrue()
        assertThat(answers.stored.keys).containsExactly(yesterday to JournalFactor.ALCOHOL)

        vm.answer(JournalFactor.ALCOHOL, null)
        assertThat(vm.uiState.first { it.display != null && it.alcohol() == null }.selectedDate).isEqualTo(yesterday)
    }

    @Test fun `it opens on the day it was opened from, and stays there on coming back`() = runTest {
        val vm = viewModel(opened = yesterday)
        vm.resume()
        vm.resume()

        assertThat(vm.settled().selectedDate).isEqualTo(yesterday)
    }

    @Test fun `another day's answers never show under the new date`() = runTest {
        val blocked = CompletableDeferred<Unit>()
        var reads = 0
        val slow = object : JournalRepository by answers {
            override suspend fun answersBetween(start: LocalDate, end: LocalDate): List<JournalAnswer> {
                if (reads++ > 0) blocked.await()
                return answers.answersBetween(start, end)
            }
        }
        val vm = viewModel(slow)
        vm.settled()
        vm.previousDay()

        assertThat(vm.uiState.value.selectedDate).isEqualTo(yesterday)
        assertThat(vm.uiState.value.display).isNull()
        blocked.complete(Unit)
        assertThat(vm.settled().display).isNotNull()
    }

    @Test fun `an answer that was not kept is said`() = runTest {
        val failing = object : JournalRepository by answers {
            override suspend fun answer(date: LocalDate, factor: JournalFactor, value: Boolean?, now: java.time.Instant) =
                throw IllegalStateException("disk full")
        }
        val vm = viewModel(failing)
        vm.settled()
        vm.answer(JournalFactor.ALCOHOL, true)

        assertThat(vm.uiState.value.error).isEqualTo(ScreenError.Message("disk full"))
    }
}
