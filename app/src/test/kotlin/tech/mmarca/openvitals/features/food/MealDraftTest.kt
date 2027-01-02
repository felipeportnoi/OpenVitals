package tech.mmarca.openvitals.features.food

import com.google.common.truth.Truth.assertThat
import java.time.Instant
import java.time.LocalTime
import org.junit.Test
import tech.mmarca.openvitals.R
import tech.mmarca.openvitals.domain.model.NutritionEntry
import tech.mmarca.openvitals.domain.model.NutritionNutrient.ENERGY
import tech.mmarca.openvitals.domain.model.NutritionNutrient.PROTEIN
import tech.mmarca.openvitals.domain.model.NutritionNutrient.TOTAL_CARBOHYDRATE
import tech.mmarca.openvitals.domain.model.NutritionNutrient.TOTAL_FAT

class MealDraftTest {

    private fun entry(clientRecordId: String?, kcal: Double? = null, own: Boolean = true) = NutritionEntry(
        time = Instant.EPOCH, mealType = 0, name = "Almoço", energyKcal = kcal, proteinGrams = 30.0, carbsGrams = 50.0,
        fatGrams = 10.5, fiberGrams = null, sugarGrams = null, source = "app", id = "1",
        clientRecordId = clientRecordId, isOwnEntry = own,
    )

    @Test fun `the energy follows the macros`() {
        val draft = MealDraft(protein = "30", carbs = "50", fat = "10")

        assertThat(draft.energyText).isEqualTo("410")
        assertThat(draft.nutrientValues)
            .containsExactly(PROTEIN, 30.0, TOTAL_CARBOHYDRATE, 50.0, TOTAL_FAT, 10.0, ENERGY, 410.0)
    }

    @Test fun `an energy typed by the user stands, and a cleared one is worked out again`() {
        val draft = MealDraft(protein = "30", energy = "500")

        assertThat(draft.copy(carbs = "50").nutrientValues).containsEntry(ENERGY, 500.0)
        assertThat(draft.copy(energy = "").energyText).isEmpty()
        assertThat(draft.copy(energy = "").nutrientValues).containsEntry(ENERGY, 120.0)
    }

    @Test fun `a comma and a point both mark decimals`() {
        assertThat(MealDraft(protein = "12,5").nutrientValues).containsEntry(PROTEIN, 12.5)
        assertThat(MealDraft(protein = "12.5").nutrientValues).containsEntry(PROTEIN, 12.5)
    }

    @Test fun `blank macros are zero and are not written, but one value is needed`() {
        assertThat(MealDraft(fat = "10").nutrientValues).containsExactly(TOTAL_FAT, 10.0, ENERGY, 90.0)
        assertThat(MealDraft(title = "Almoço").nutrientValues).isNull()
        assertThat(MealDraft(protein = "0", carbs = "0").nutrientValues).isNull()
    }

    @Test fun `a field that is no amount stops the save`() {
        listOf("150g", "-3", "1.234,5", "NaN", "10001").forEach { text ->
            assertThat(MealDraft(protein = text, carbs = "10").nutrientValues).isNull()
        }
    }

    @Test fun `a logged meal opens with what it holds`() {
        val followed = entry("x", kcal = 415.0).toMealDraft()
        assertThat(followed.energy).isNull()
        assertThat(followed.nutrientValues).containsEntry(TOTAL_FAT, 10.5)

        assertThat(entry("x", kcal = 600.0).toMealDraft().energy).isEqualTo("600")
    }

    @Test fun `only meals typed or pasted here open again`() {
        assertThat(entry(mealClientRecordId("a")).isEditableMeal).isTrue()
        assertThat(entry("openvitals_food_1_pasted_uuid").isEditableMeal).isTrue()
        assertThat(entry("openvitals_food_1_banana_uuid").isEditableMeal).isFalse()
        assertThat(entry(mealClientRecordId("a"), own = false).isEditableMeal).isFalse()
        assertThat(entry(null).isEditableMeal).isFalse()
    }

    @Test fun `a meal without a title is named by its hour`() {
        fun at(hour: Int) = defaultMealTitleRes(LocalTime.of(hour, 0))

        assertThat(at(8)).isEqualTo(R.string.meal_breakfast)
        assertThat(at(12)).isEqualTo(R.string.meal_lunch)
        assertThat(at(16)).isEqualTo(R.string.meal_snack)
        assertThat(at(20)).isEqualTo(R.string.meal_dinner)
        assertThat(at(1)).isEqualTo(R.string.meal_snack)
    }
}
