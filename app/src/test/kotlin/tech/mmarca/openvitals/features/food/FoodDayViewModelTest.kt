package tech.mmarca.openvitals.features.food

import com.google.common.truth.Truth.assertThat
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import tech.mmarca.openvitals.core.presentation.ScreenError
import tech.mmarca.openvitals.data.repository.contract.ActivityRepository
import tech.mmarca.openvitals.data.repository.contract.FakePreferences
import tech.mmarca.openvitals.data.repository.contract.FoodGoalPreferences
import tech.mmarca.openvitals.data.repository.contract.NutritionRepository
import tech.mmarca.openvitals.domain.daily.FoodGoals
import tech.mmarca.openvitals.domain.daily.MacroSplit
import tech.mmarca.openvitals.domain.insights.PastedMealItem
import tech.mmarca.openvitals.features.today.DailyHistorySource
import tech.mmarca.openvitals.util.MainDispatcherRule

class FoodDayViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val today = LocalDate.now()
    private val nutrition = mockk<NutritionRepository> {
        coEvery { loadNutritionEntries(any(), any()) } returns emptyList()
        coEvery { hasNutritionWritePermission() } returns true
        every { nutritionWritePermissions } returns setOf("write")
        coEvery { writeNutritionEntry(any()) } returns "id"
    }

    // Neither the energy spent nor strain can be read.
    private val activity = mockk<ActivityRepository> {
        coEvery { loadDailyNutrition(any(), any()) } throws SecurityException("no grant")
    }
    private val history = mockk<DailyHistorySource> {
        coEvery { loadRings(any(), any(), any(), any()) } throws SecurityException("no grant")
    }
    private val foodGoals = object : FoodGoalPreferences {
        override var macroSplit: MacroSplit? = null
        override var includesExercise = false
    }

    private fun viewModel() = FoodDayViewModel(nutrition, activity, FakePreferences(), foodGoals, history)

    private suspend fun FoodDayViewModel.settled() = uiState.first { !it.isLoading && !it.isSaving }

    private val rice = PastedMealItem("Rice", energyKcal = 195.0, proteinGrams = 4.0, carbsGrams = 42.0, fatGrams = 0.5)

    @Test fun `the food shows without the grants for what was spent`() = runTest {
        val vm = viewModel()
        vm.refresh()
        val state = vm.settled()

        assertThat(state.error).isNull()
        assertThat(state.food).isNotNull()
        assertThat(state.burnedKcal).isNull()
        assertThat(state.canWrite).isTrue()
    }

    @Test fun `a food that could not be saved is said, and the day is read again for those that were`() = runTest {
        coEvery { nutrition.writeNutritionEntry(any()) } returns "id" andThenThrows SecurityException("no grant")
        val vm = viewModel()
        vm.refresh()
        vm.settled()

        vm.logItems(listOf(rice, rice.copy(name = "Beans")), Instant.now())
        val state = vm.settled()

        assertThat(state.writeError).isEqualTo(ScreenError.PermissionDenied)
        coVerify(exactly = 2) { nutrition.loadNutritionEntries(today, today) }
    }

    @Test fun `food is never logged ahead of now`() = runTest {
        val before = Instant.now()
        val vm = viewModel()
        vm.logItems(listOf(rice), before.plusSeconds(86_400))
        vm.settled()

        coVerify { nutrition.writeNutritionEntry(match { it.time < before.plusSeconds(3_600) }) }
    }

    @Test fun `a new goal is measured against without reading the day again`() = runTest {
        val vm = viewModel()
        vm.refresh()
        vm.settled()

        vm.setGoals(FoodGoals(1_800.0), includesExercise = false)

        assertThat(vm.uiState.value.goals.energyKcal).isEqualTo(1_800.0)
        coVerify(exactly = 1) { nutrition.loadNutritionEntries(any(), any()) }
    }
}
