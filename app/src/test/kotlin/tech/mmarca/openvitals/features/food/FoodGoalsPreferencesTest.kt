package tech.mmarca.openvitals.features.food

import com.google.common.truth.Truth.assertThat
import io.mockk.every
import io.mockk.mockk
import org.junit.Test
import tech.mmarca.healthcalculations.insights.MetricDailyGoalKey
import tech.mmarca.openvitals.data.repository.FoodGoalPreferencesStore
import tech.mmarca.openvitals.data.repository.contract.DailyGoalPreferences
import tech.mmarca.openvitals.domain.daily.FoodGoals
import tech.mmarca.openvitals.domain.daily.MacroSplit
import tech.mmarca.openvitals.util.FakeSharedPreferences

class FoodGoalsPreferencesTest {

    private val saved = MetricDailyGoalKey.entries.associateWith { it.defaultValue }.toMutableMap()
    private val daily = mockk<DailyGoalPreferences> { every { dailyGoalFor(any()) } answers { saved.getValue(firstArg()) } }
    private val prefs = FakeSharedPreferences()
    private val food = FoodGoalPreferencesStore(prefs)

    private fun save(energy: Double, carbs: Double, protein: Double, fat: Double) {
        saved[MetricDailyGoalKey.CALORIES_IN_KCAL] = energy
        saved[MetricDailyGoalKey.CARBS_GRAMS] = carbs
        saved[MetricDailyGoalKey.PROTEIN_GRAMS] = protein
        saved[MetricDailyGoalKey.FAT_GRAMS] = fat
    }

    @Test fun `goals nobody set are 60, 20 and 20 percent`() {
        assertThat(foodGoals(daily, food)).isEqualTo(FoodGoals(2000.0, MacroSplit(60, 20, 20)))
    }

    @Test fun `goals saved in grams before keep their split`() {
        save(2700.0, carbs = 270.0, protein = 270.0, fat = 60.0)
        assertThat(foodGoals(daily, food)).isEqualTo(FoodGoals(2700.0, MacroSplit(40, 40, 20)))
    }

    @Test fun `the split typed stands until another screen changes the grams`() {
        food.macroSplit = MacroSplit(55, 24, 21)
        val macros = FoodGoals(1200.0, MacroSplit(55, 24, 21)).macros
        save(1200.0, macros.carbs, macros.protein, macros.fat)
        assertThat(foodGoals(daily, FoodGoalPreferencesStore(prefs)).split).isEqualTo(MacroSplit(55, 24, 21))

        save(1200.0, carbs = 120.0, protein = 120.0, fat = 26.67)
        assertThat(foodGoals(daily, food).split).isEqualTo(MacroSplit(40, 40, 20))
    }

    @Test fun `exercise is left out until asked for`() {
        assertThat(food.includesExercise).isFalse()
        food.includesExercise = true
        assertThat(FoodGoalPreferencesStore(prefs).includesExercise).isTrue()
    }
}
