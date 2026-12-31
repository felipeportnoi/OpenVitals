package tech.mmarca.openvitals.domain.daily

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FoodGoalsTest {

    private fun goals(energy: Double) = FoodGoals(energy, splitMacros(energy))

    private fun assertFits(goals: FoodGoals) =
        assertTrue("$goals holds ${goals.macros.energyKcal}", goals.macros.energyKcal <= goals.energyKcal)

    @Test fun `macros start at 60, 20 and 20 percent of the energy`() {
        assertEquals(Macros(carbs = 405.0, protein = 135.0, fat = 60.0), splitMacros(2700.0))
    }

    @Test fun `no energy goal gives macros that pass it, and little is left unused`() {
        for (energy in 500..6000 step 50) {
            val goals = goals(energy.toDouble())
            assertFits(goals)
            assertTrue("$goals", energy - goals.macros.energyKcal < 17.0)
        }
    }

    @Test fun `raising one macro lowers the others and stays on the energy goal`() {
        val raised = goals(2700.0).withMacro(Macro.PROTEIN, 200.0)

        assertEquals(200.0, raised.macros.protein, 0.0)
        assertTrue(raised.macros.carbs < 405.0 && raised.macros.fat < 60.0)
        // Carbs keep three times the energy of fat.
        assertEquals(3.0, raised.macros.energyOf(Macro.CARBS) / raised.macros.energyOf(Macro.FAT), 0.1)
        assertFits(raised)
    }

    @Test fun `no run of taps on any macro passes the energy goal`() {
        for (energy in listOf(500.0, 2050.0, 2700.0, 6000.0)) {
            Macro.entries.forEach { macro ->
                var goals = goals(energy)
                repeat(250) {
                    goals = goals.withMacro(macro, goals.macros.gramsOf(macro) + 5.0)
                    assertFits(goals)
                    Macro.entries.forEach { assertEquals(it.goalKey.normalize(goals.macros.gramsOf(it)), goals.macros.gramsOf(it), 0.0) }
                }
                // At the end of its room another tap changes nothing.
                assertEquals(goals, goals.withMacro(macro, goals.macros.gramsOf(macro) + 5.0))
            }
        }
    }

    @Test fun `another energy goal keeps the split the user chose`() {
        val chosen = goals(2000.0).withMacro(Macro.PROTEIN, 200.0)

        val more = chosen.withEnergy(3000.0)

        assertEquals(300.0, more.macros.protein, 3.0)
        assertFits(more)
    }

    @Test fun `goals saved over the energy goal are brought back to it, and ones on it are left alone`() {
        val over = FoodGoals(2000.0, Macros(carbs = 600.0, protein = 200.0, fat = 100.0)).fitted()

        assertFits(over)
        assertEquals(over, over.fitted())
        assertEquals(over.macros.carbs, over.macros.protein * 3, 3.0)
    }
}
