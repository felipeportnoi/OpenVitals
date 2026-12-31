package tech.mmarca.openvitals.domain.daily

import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import tech.mmarca.healthcalculations.model.ExerciseData

class FoodGoalsTest {

    private val noon = Instant.parse("2026-12-30T12:00:00Z")

    private fun workout(id: String, fromMinute: Long, minutes: Long, active: Double?) = ExerciseData(
        id = id,
        title = null,
        exerciseType = 0,
        startTime = noon.plusSeconds(fromMinute * 60),
        endTime = noon.plusSeconds((fromMinute + minutes) * 60),
        durationMs = minutes * 60_000,
        source = id,
        activeCaloriesKcal = active,
    )

    @Test fun `macros start at 60, 20 and 20 percent of the energy`() {
        assertEquals(Macros(carbs = 405.0, protein = 135.0, fat = 60.0), FoodGoals(2700.0).macros)
    }

    @Test fun `no split of 100 percent gives macros that pass the energy goal, and little is left unused`() {
        for (energy in 500..6000 step 250) {
            for (carbs in 0..100 step 5) for (protein in 0..100 - carbs step 5) {
                val goals = FoodGoals(energy.toDouble(), MacroSplit(carbs, protein, 100 - carbs - protein))
                assertTrue("$goals", goals.split.isWhole)
                assertTrue("$goals", energy - goals.macros.energyKcal in 0.0..17.0)
            }
        }
    }

    @Test fun `a split that does not make 100 is not a goal`() {
        assertFalse(MacroSplit(60, 25, 20).isWhole)
        assertFalse(MacroSplit(60, 15, 20).isWhole)
        assertFalse(MacroSplit(120, -40, 20).isWhole)
    }

    @Test fun `goals saved in grams become the nearest split, over the energy goal or not`() {
        assertEquals(MacroSplit(60, 20, 20), MacroSplit.of(Macros(405.0, 135.0, 60.0)))
        assertEquals(MacroSplit(40, 40, 20), MacroSplit.of(Macros(400.0, 400.0, 89.0)))
        for (grams in 5..300 step 7) assertTrue(MacroSplit.of(Macros(271.0, grams.toDouble(), 61.0)).isWhole)
        assertEquals(MacroSplit.Default, MacroSplit.of(Macros(0.0, 0.0, 0.0)))
    }

    @Test fun `exercise raises the goal and the macros with it`() {
        assertEquals(Macros(carbs = 450.0, protein = 150.0, fat = 66.0), FoodGoals(2700.0).withExercise(300.0).macros)
    }

    @Test fun `a session two apps recorded counts once, and one without energy not at all`() {
        val same = listOf(workout("a", 0, 60, 300.0), workout("b", 2, 57, 340.0))

        assertEquals(340.0, exerciseEnergy(same), 0.0)
        assertEquals(440.0, exerciseEnergy(same + workout("c", 60, 30, 100.0) + workout("d", 200, 30, null)), 0.0)
        assertEquals(0.0, exerciseEnergy(emptyList()), 0.0)
    }
}
