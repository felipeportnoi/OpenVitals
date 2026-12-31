package tech.mmarca.openvitals.domain.daily

import kotlin.math.floor
import tech.mmarca.healthcalculations.insights.MetricDailyGoalKey

/*
 * The food goals: an energy goal and the three macros that share it. The
 * macros never hold more energy than the goal: raising one lowers the others.
 */

/** [share] is its part of the energy until the user picks another. */
enum class Macro(val kcalPerGram: Double, val share: Double, val goalKey: MetricDailyGoalKey) {
    CARBS(4.0, 0.6, MetricDailyGoalKey.CARBS_GRAMS),
    PROTEIN(4.0, 0.2, MetricDailyGoalKey.PROTEIN_GRAMS),
    FAT(9.0, 0.2, MetricDailyGoalKey.FAT_GRAMS),
}

/** Grams of the three macros. */
data class Macros(val carbs: Double, val protein: Double, val fat: Double) {

    val energyKcal: Double get() = Macro.entries.sumOf(::energyOf)

    fun gramsOf(macro: Macro): Double = when (macro) {
        Macro.CARBS -> carbs
        Macro.PROTEIN -> protein
        Macro.FAT -> fat
    }

    fun energyOf(macro: Macro): Double = gramsOf(macro) * macro.kcalPerGram
}

data class FoodGoals(val energyKcal: Double, val macros: Macros) {

    /** Another energy goal, split between the macros as this one is. */
    fun withEnergy(kcal: Double): FoodGoals =
        FoodGoals(kcal, divide(kcal, Macro.entries.associateWith(macros::energyOf)).toMacros())

    /** [grams] of [macro], as far as the energy goal allows; the other two share what is left as they do now. */
    fun withMacro(macro: Macro, grams: Double): FoodGoals {
        val others = Macro.entries - macro
        val room = (energyKcal - others.sumOf { it.goalKey.minValue * it.kcalPerGram }) / macro.kcalPerGram
        val kept = grams.coerceAtMost(floor(room)).coerceIn(macro.goalKey.minValue, macro.goalKey.maxValue)
        val rest = divide(energyKcal - kept * macro.kcalPerGram, others.associateWith(macros::energyOf))
        return copy(macros = (rest + (macro to kept)).toMacros())
    }

    /** These goals with the macros on the energy goal, for ones saved when nothing kept them there. */
    fun fitted(): FoodGoals =
        if (macros.energyKcal in energyKcal - WholeGramLoss..energyKcal) this else withEnergy(energyKcal)
}

/** [energyKcal] split into 60 % carbohydrate, 20 % protein and 20 % fat. */
fun splitMacros(energyKcal: Double): Macros = divide(energyKcal, Macro.entries.associateWith { it.share }).toMacros()

/** What rounding three macros down to whole grams can leave unused: a gram of each. */
private val WholeGramLoss = Macro.entries.sumOf { it.kcalPerGram }

/**
 * [energyKcal] shared by [weights], in whole grams rounded down so the sum never passes it. A
 * macro whose part is outside what its goal may be takes the limit, and the others share the rest.
 */
private fun divide(energyKcal: Double, weights: Map<Macro, Double>): Map<Macro, Double> {
    if (weights.isEmpty()) return emptyMap()
    val total = weights.values.sum()
    val grams = weights.mapValues { (macro, weight) ->
        energyKcal * (if (total > 0.0) weight / total else 1.0 / weights.size) / macro.kcalPerGram
    }
    val limited = grams.entries.firstOrNull { (macro, value) -> value < macro.goalKey.minValue }
        ?: grams.entries.firstOrNull { (macro, value) -> value > macro.goalKey.maxValue }
        // The small addition keeps 135 g from coming out as 134 when the division lands a hair under.
        ?: return grams.mapValues { (_, value) -> floor(value + 1e-6) }
    val macro = limited.key
    val fixed = macro.goalKey.normalize(limited.value)
    return divide(energyKcal - fixed * macro.kcalPerGram, weights - macro) + (macro to fixed)
}

private fun Map<Macro, Double>.toMacros() =
    Macros(carbs = getValue(Macro.CARBS), protein = getValue(Macro.PROTEIN), fat = getValue(Macro.FAT))
