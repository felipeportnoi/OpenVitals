package tech.mmarca.openvitals.domain.insights

/** One food read from a pasted reply: energy in kcal, the rest in grams. */
data class PastedMealItem(
    val name: String,
    val energyKcal: Double,
    val proteinGrams: Double,
    val carbsGrams: Double,
    val fatGrams: Double,
    val fiberGrams: Double? = null,
    val sugarGrams: Double? = null,
)

/** What keeps a line from being read as a food. */
enum class PastedLineGap { NAME_AND_ENERGY, NAME, ENERGY, SEPARATOR }

/** A line that could not be read, as it was typed, and what it lacks. */
data class SkippedLine(val text: String, val gap: PastedLineGap)

/** What a paste held: the foods it could read, and the other non-blank lines. */
data class PastedMeal(
    val items: List<PastedMealItem>,
    val skipped: List<SkippedLine>,
) {
    val skippedLines: Int get() = skipped.size
    val totalKcal: Double get() = items.sumOf { it.energyKcal }
    val totalProtein: Double get() = items.sumOf { it.proteinGrams }
    val totalCarbs: Double get() = items.sumOf { it.carbsGrams }
    val totalFat: Double get() = items.sumOf { it.fatGrams }
}

/**
 * Reads a chat reply listing foods, one per line, in the format the copied instructions ask for:
 *
 * `- Arroz branco (150 g) | 195 kcal | P 4 g | C 42 g | G 0,5 g`
 *
 * Tolerant of markdown bullets and bold, comma or dot decimals, `kcal`/`cal`, and the English or
 * Portuguese macro labels (P/proteína/protein, C/carboidratos/carbs, G/gordura/F/fat). A `Total`
 * line is ignored; a line without a name and energy is skipped, with what it lacks.
 */
object ClaudeMealParser {
    /** The line format, as the instructions quote it. */
    const val CanonicalExample = "- Arroz branco (150 g) | 195 kcal | P 4 g | C 42 g | G 0,5 g"

    private val number = """(\d+(?:[.,]\d+)?)"""
    private val energyRegex = Regex("""$number\s*(?:kcal|cal|calorias|calories)\b""", RegexOption.IGNORE_CASE)
    private val bulletRegex = Regex("""^\s*(?:[-*•–]|\d+[.)])\s+""")
    private val totalRegex = Regex("""^\s*(?:total|totais|totals|soma)\b""", RegexOption.IGNORE_CASE)

    private val proteinLabels = listOf("proteínas", "proteina", "proteínas", "proteína", "proteinas", "protein", "prot", "p")
    private val carbLabels = listOf("carboidratos", "carboidrato", "carbohydrates", "carbs", "carb", "carbo", "c")
    private val fatLabels = listOf("gorduras", "gordura", "fat", "fats", "lipídios", "g", "f")
    private val fiberLabels = listOf("fibras", "fibra", "fiber", "fibre")
    private val sugarLabels = listOf("açúcares", "açúcar", "acucar", "sugars", "sugar")

    fun parse(text: String): PastedMeal {
        val items = mutableListOf<PastedMealItem>()
        val skipped = mutableListOf<SkippedLine>()
        text.lineSequence().forEach { raw ->
            val line = clean(raw)
            if (line.isBlank()) return@forEach
            if (totalRegex.containsMatchIn(line)) return@forEach
            val item = parseLine(line)
            if (item == null) skipped += SkippedLine(line, gapOf(line)) else items += item
        }
        return PastedMeal(items, skipped)
    }

    private fun clean(raw: String): String =
        raw.replace("**", "").replace("__", "").replace("`", "")
            .replace(bulletRegex, "")
            .trim()

    /** "150 g", "2 un", "195 kcal" and labelled macros: what is not part of a food's name. */
    private val amountRegex = Regex("""$number\s*(?:kcal|cal|calorias|calories|kg|mg|g|ml|l|un|x)?\b""", RegexOption.IGNORE_CASE)

    private fun hasName(text: String): Boolean = text.replace(amountRegex, "").any { it.isLetter() }

    private fun gapOf(line: String): PastedLineGap {
        val hasName = hasName(line.substringBefore('|'))
        val hasEnergy = energyRegex.containsMatchIn(line)
        return when {
            !hasName && !hasEnergy -> PastedLineGap.NAME_AND_ENERGY
            !hasName -> PastedLineGap.NAME
            !hasEnergy -> PastedLineGap.ENERGY
            else -> PastedLineGap.SEPARATOR
        }
    }

    internal fun parseLine(line: String): PastedMealItem? {
        val parts = line.split('|').map { it.trim() }.filter { it.isNotEmpty() }
        if (parts.size < 2) return null
        val name = parts.first().trimEnd(':', '-', '–').trim()
        if (!hasName(name) || energyRegex.containsMatchIn(name)) return null
        var kcal: Double? = null
        var protein: Double? = null
        var carbs: Double? = null
        var fat: Double? = null
        var fiber: Double? = null
        var sugar: Double? = null
        parts.drop(1).forEach { part ->
            energyRegex.find(part)?.let {
                kcal = it.groupValues[1].toAmount()
                return@forEach
            }
            val (label, value) = labelledGrams(part) ?: return@forEach
            when (label) {
                in fiberLabels -> fiber = value
                in sugarLabels -> sugar = value
                in proteinLabels -> protein = value
                in carbLabels -> carbs = value
                in fatLabels -> fat = value
            }
        }
        val energy = kcal ?: return null
        return PastedMealItem(
            name = name,
            energyKcal = energy,
            proteinGrams = protein ?: 0.0,
            carbsGrams = carbs ?: 0.0,
            fatGrams = fat ?: 0.0,
            fiberGrams = fiber,
            sugarGrams = sugar,
        )
    }

    private val labelFirst = Regex("""^([\p{L}]+)\.?\s*:?\s*$number\s*g?$""", RegexOption.IGNORE_CASE)
    private val valueFirst = Regex("""^$number\s*g\s*(?:de\s+|of\s+)?([\p{L}]+)$""", RegexOption.IGNORE_CASE)

    /** "P 4 g", "Proteína: 4,5g", "4 g protein" → the lower-cased label and the grams. */
    private fun labelledGrams(part: String): Pair<String, Double>? {
        labelFirst.find(part)?.let { match ->
            val value = match.groupValues[2].toAmount() ?: return null
            return match.groupValues[1].lowercase() to value
        }
        valueFirst.find(part)?.let { match ->
            val value = match.groupValues[1].toAmount() ?: return null
            return match.groupValues[2].lowercase() to value
        }
        return null
    }

    private fun String.toAmount(): Double? = replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0 }
}
