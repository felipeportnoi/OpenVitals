package tech.mmarca.openvitals.domain.daily

import java.time.Duration
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import tech.mmarca.openvitals.domain.model.NutritionEntry

class DayFoodTest {

    private val goals = FoodGoals(2000.0, Macros(carbs = 300.0, protein = 100.0, fat = 45.0))

    private fun at(time: String) = Instant.parse("2026-09-30T$time:00Z")

    private fun entry(time: String, kcal: Double?, protein: Double = 0.0, fat: Double = 0.0) = NutritionEntry(
        time = at(time),
        mealType = 0,
        name = "food",
        energyKcal = kcal,
        proteinGrams = protein,
        carbsGrams = 0.0,
        fatGrams = fat,
        fiberGrams = null,
        sugarGrams = null,
        source = "test",
    )

    private fun food(vararg entries: NutritionEntry, now: Instant? = null, strain: Double? = null) =
        dayFood(entries.toList(), goals, now, strain, ZoneOffset.UTC)

    @Test fun `what was logged together is one meal, and an empty record is none`() {
        val meals = mealsByTime(
            listOf(entry("12:40", 300.0), entry("08:10", 100.0), entry("08:00", 200.0), entry("10:00", null)),
        )

        assertEquals(listOf(at("08:00"), at("12:40")), meals.map { it.time })
        assertEquals(300.0, meals.first().energyKcal, 0.001)
    }

    @Test fun `protein further behind than the energy is what the advice names`() {
        assertEquals(FoodAdvice.PROTEIN_BEHIND, food(entry("08:00", 1000.0, protein = 20.0)).analysis?.advice)
        assertEquals(FoodAdvice.BALANCED, food(entry("08:00", 1000.0, protein = 50.0)).analysis?.advice)
        assertEquals(FoodAdvice.FAT_OVER, food(entry("08:00", 1000.0, protein = 50.0, fat = 50.0)).analysis?.advice)
        assertEquals(FoodAdvice.ENERGY_OVER, food(entry("08:00", 2200.0, protein = 110.0)).analysis?.advice)
    }

    @Test fun `the pace is judged against the clock, and only while the day runs`() {
        val breakfast = entry("08:00", 200.0, protein = 10.0)

        val timing = food(breakfast, now = at("14:00")).analysis?.timing
        assertEquals(0.5, timing!!.expected, 0.001)
        assertEquals(FoodPace.BEHIND, timing.pace)
        assertEquals(Duration.ofHours(6), timing.sinceLastMeal)
        assertNull(food(breakfast, now = at("10:00")).analysis?.timing?.sinceLastMeal)
        assertNull(food(breakfast).analysis?.timing)
    }

    @Test fun `a hard day with little eaten asks for more`() {
        assertTrue(food(entry("08:00", 500.0, protein = 30.0), strain = 15.0).analysis!!.underFuelled)
        assertEquals(false, food(entry("08:00", 500.0, protein = 30.0), strain = 9.0).analysis!!.underFuelled)
    }

    @Test fun `an empty day has no analysis`() {
        assertNull(food().analysis)
        assertEquals(2000.0, food().leftKcal, 0.001)
    }

    @Test fun `the hours of the day have four names`() {
        assertEquals(
            listOf(DayPart.NIGHT, DayPart.MORNING, DayPart.AFTERNOON, DayPart.EVENING),
            listOf(4, 5, 12, 18).map { dayPart(LocalTime.of(it, 0)) },
        )
    }

    @Test fun `macros follow from the energy goal`() {
        assertEquals(Macros(carbs = 300.0, protein = 100.0, fat = 45.0), splitMacros(2000.0))
    }
}
