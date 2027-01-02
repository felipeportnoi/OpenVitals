package tech.mmarca.openvitals.domain.insights

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ClaudeMealParserTest {
    @Test
    fun `reads the canonical portuguese line with comma decimals`() {
        val meal = ClaudeMealParser.parse(ClaudeMealParser.CanonicalExample)

        assertEquals(0, meal.skippedLines)
        val item = meal.items.single()
        assertEquals("Arroz branco (150 g)", item.name)
        assertEquals(195.0, item.energyKcal, 0.001)
        assertEquals(4.0, item.proteinGrams, 0.001)
        assertEquals(42.0, item.carbsGrams, 0.001)
        assertEquals(0.5, item.fatGrams, 0.001)
    }

    @Test
    fun `reads english labels, markdown bold and numbered bullets`() {
        val meal = ClaudeMealParser.parse(
            """
            1. **Grilled chicken (120 g)** | 198 cal | Protein 37.2 g | Carbs 0 g | Fat 4.3 g
            * Banana | 105 kcal | 1,3 g protein | 27 g carbs | 0.4 g fat | Fiber 3,1 g
            """.trimIndent()
        )

        assertEquals(2, meal.items.size)
        assertEquals("Grilled chicken (120 g)", meal.items[0].name)
        assertEquals(37.2, meal.items[0].proteinGrams, 0.001)
        assertEquals(4.3, meal.items[0].fatGrams, 0.001)
        assertEquals(1.3, meal.items[1].proteinGrams, 0.001)
        assertEquals(27.0, meal.items[1].carbsGrams, 0.001)
        assertEquals(3.1, meal.items[1].fiberGrams!!, 0.001)
        assertNull(meal.items[0].fiberGrams)
    }

    @Test
    fun `reads full portuguese labels with colons`() {
        val item = ClaudeMealParser.parse(
            "- Feijão carioca (100 g) | 76 kcal | Proteína: 4,8 g | Carboidratos: 13,6 g | Gordura: 0,5 g"
        ).items.single()

        assertEquals(4.8, item.proteinGrams, 0.001)
        assertEquals(13.6, item.carbsGrams, 0.001)
        assertEquals(0.5, item.fatGrams, 0.001)
    }

    @Test
    fun `ignores a total line and counts garbage lines`() {
        val meal = ClaudeMealParser.parse(
            """
            Aqui está sua refeição:

            - Arroz branco (150 g) | 195 kcal | P 4 g | C 42 g | G 0,5 g
            - Ovo frito (1 un) | 90 kcal | P 6,3 g | C 0,4 g | G 6,8 g
            **Total** | 285 kcal | P 10,3 g | C 42,4 g | G 7,3 g
            Bom apetite!
            """.trimIndent()
        )

        assertEquals(2, meal.items.size)
        assertEquals(2, meal.skippedLines)
        assertEquals(285.0, meal.totalKcal, 0.001)
        assertEquals(10.3, meal.totalProtein, 0.001)
        assertEquals(7.3, meal.totalFat, 0.001)
    }

    @Test
    fun `a line without energy is skipped`() {
        val meal = ClaudeMealParser.parse("- Salada | P 1 g | C 3 g | G 0 g")

        assertEquals(0, meal.items.size)
        assertEquals(1, meal.skippedLines)
    }

    @Test
    fun `a line that cannot be read says what it lacks`() {
        fun gap(line: String) = ClaudeMealParser.parse(line).skipped.single().gap

        assertEquals(PastedLineGap.NAME_AND_ENERGY, gap("150g"))
        assertEquals(PastedLineGap.NAME, gap("150 g | 195 kcal"))
        assertEquals(PastedLineGap.ENERGY, gap("Arroz branco 150 g"))
        assertEquals(PastedLineGap.ENERGY, gap("- Salada | P 1 g"))
        assertEquals(PastedLineGap.SEPARATOR, gap("Arroz branco 195 kcal"))
    }

    @Test
    fun `missing macros default to zero`() {
        val item = ClaudeMealParser.parse("- Café preto | 2 kcal").items.single()

        assertEquals(2.0, item.energyKcal, 0.001)
        assertEquals(0.0, item.proteinGrams, 0.001)
    }
}
