package tech.mmarca.openvitals.features.food

import com.google.common.truth.Truth.assertThat
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.TimeZone
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import tech.mmarca.openvitals.core.period.PersonalDays
import tech.mmarca.openvitals.core.presentation.ScreenError
import tech.mmarca.openvitals.data.repository.contract.ActivityRepository
import tech.mmarca.openvitals.data.repository.contract.FakePreferences
import tech.mmarca.openvitals.data.repository.contract.FoodGoalPreferences
import tech.mmarca.openvitals.data.repository.contract.NutritionRepository
import tech.mmarca.openvitals.domain.daily.FoodGoals
import tech.mmarca.openvitals.domain.daily.MacroSplit
import tech.mmarca.openvitals.domain.model.NutritionEntry
import tech.mmarca.openvitals.domain.model.NutritionNutrient
import tech.mmarca.openvitals.domain.model.NutritionWriteRequest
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

    @Test fun `the food shows without the grants for what was spent`() = runTest {
        val vm = viewModel()
        vm.refresh()
        val state = vm.settled()

        assertThat(state.error).isNull()
        assertThat(state.food).isNotNull()
        assertThat(state.burnedKcal).isNull()
        assertThat(state.canWrite).isTrue()
    }

    @Test fun `a meal that could not be saved is said, and the day is read again in case it was`() = runTest {
        coEvery { nutrition.writeNutritionEntry(any()) } throws SecurityException("no grant")
        val vm = viewModel()
        vm.refresh()
        vm.settled()

        vm.saveMeal(lunch)
        val state = vm.settled()

        assertThat(state.writeError).isEqualTo(ScreenError.PermissionDenied)
        coVerify(exactly = 2) { nutrition.loadNutritionEntries(today, today) }
    }

    private val lunch = MealToSave(
        formId = "form",
        title = "Lunch",
        time = Instant.now(),
        nutrientValues = mapOf(NutritionNutrient.PROTEIN to 30.0, NutritionNutrient.ENERGY to 120.0),
    )

    @Test fun `a meal is one record and counts in the day`() = runTest {
        val written = mutableListOf<NutritionWriteRequest>()
        coEvery { nutrition.writeNutritionEntry(capture(written)) } returns "id"
        coEvery { nutrition.loadNutritionEntries(any(), any()) } answers {
            written.map {
                NutritionEntry(
                    time = it.time, mealType = 0, name = it.name, energyKcal = it.nutrientValues[NutritionNutrient.ENERGY],
                    proteinGrams = it.nutrientValues[NutritionNutrient.PROTEIN], carbsGrams = null, fatGrams = null,
                    fiberGrams = null, sugarGrams = null, source = "app",
                )
            }
        }
        val vm = viewModel()
        vm.refresh()
        vm.settled()

        vm.saveMeal(lunch)
        val state = vm.settled()

        assertThat(written.single().name).isEqualTo("Lunch")
        assertThat(state.saveCompleted).isTrue()
        assertThat(state.food!!.energyKcal).isEqualTo(120.0)
        assertThat(state.food!!.macros.protein).isEqualTo(30.0)
    }

    @Test fun `a meal after midnight keeps its own time and shows on the day still going on`() = runTest {
        val written = mutableListOf<NutritionWriteRequest>()
        coEvery { nutrition.writeNutritionEntry(capture(written)) } returns "id"
        val zone = ZoneId.systemDefault()
        val at = today.atTime(0, 20).atZone(zone).toInstant()
        PersonalDays.update(PersonalDays(mapOf(today to today.atTime(0, 40).atZone(zone).toInstant())))
        try {
            val vm = viewModel()
            vm.saveMeal(lunch.copy(time = at))

            assertThat(vm.settled().selectedDate).isEqualTo(today.minusDays(1))
            assertThat(written.single().time).isEqualTo(at)
        } finally {
            PersonalDays.update(PersonalDays())
        }
    }

    @Test fun `coming back after the day turned shows the new day, unless a past one was chosen`() = runTest {
        // Two in the morning wherever this runs, so that the day can still turn.
        val hoursToTwo = (2 - Instant.now().atZone(ZoneOffset.UTC).hour).let { if (it < -12) it + 24 else it }
        val zone = ZoneOffset.ofHours(hoursToTwo)
        val zoneBefore = TimeZone.getDefault()
        TimeZone.setDefault(TimeZone.getTimeZone(zone))
        val today = LocalDate.now()
        PersonalDays.update(PersonalDays(mapOf(today to today.atTime(5, 0).toInstant(zone))))
        try {
            val vm = viewModel()
            vm.resume()
            assertThat(vm.settled().selectedDate).isEqualTo(today.minusDays(1))

            PersonalDays.update(PersonalDays(mapOf(today to today.atStartOfDay(zone).toInstant())))
            vm.resume()
            assertThat(vm.settled().selectedDate).isEqualTo(today)

            vm.previousDay()
            vm.settled()
            vm.resume()
            assertThat(vm.settled().selectedDate).isEqualTo(today.minusDays(1))
        } finally {
            PersonalDays.update(PersonalDays())
            TimeZone.setDefault(zoneBefore)
        }
    }

    @Test fun `a meal that fails keeps its form open, and trying again is the same record`() = runTest {
        val written = mutableListOf<NutritionWriteRequest>()
        coEvery { nutrition.writeNutritionEntry(capture(written)) } throws IllegalStateException("busy") andThen "id"
        val vm = viewModel()

        vm.saveMeal(lunch)
        assertThat(vm.settled().saveCompleted).isFalse()
        assertThat(vm.uiState.value.writeError).isNotNull()
        vm.saveMeal(lunch)

        assertThat(vm.settled().saveCompleted).isTrue()
        assertThat(vm.uiState.value.writeError).isNull()
        assertThat(written.map { it.clientRecordId }.toSet()).hasSize(1)
    }

    @Test fun `an edited meal keeps the nutrients the form does not show`() = runTest {
        coEvery { nutrition.loadNutritionEntry("record") } returns mockk {
            every { nutrientValues } returns mapOf(
                NutritionNutrient.DIETARY_FIBER to 4.0,
                NutritionNutrient.TOTAL_FAT to 9.0,
            )
        }
        coEvery { nutrition.updateNutritionEntry(any(), any()) } returns Unit
        val vm = viewModel()

        vm.saveMeal(lunch.copy(editingId = "record"))
        vm.settled()

        coVerify {
            nutrition.updateNutritionEntry(
                "record",
                match { it.name == "Lunch" && it.nutrientValues == lunch.nutrientValues + (NutritionNutrient.DIETARY_FIBER to 4.0) },
            )
        }
        coVerify(exactly = 0) { nutrition.writeNutritionEntry(any()) }
    }

    @Test fun `food is never logged ahead of now`() = runTest {
        val before = Instant.now()
        val vm = viewModel()
        vm.saveMeal(lunch.copy(time = before.plusSeconds(86_400)))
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
