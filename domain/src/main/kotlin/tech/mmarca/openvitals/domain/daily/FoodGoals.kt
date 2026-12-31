package tech.mmarca.openvitals.domain.daily

import java.time.Instant
import kotlin.math.floor
import tech.mmarca.healthcalculations.insights.MetricDailyGoalKey
import tech.mmarca.healthcalculations.model.ExerciseData

/*
 * The food goals: an energy goal and the share of it each macro takes. The
 * shares are whole percents that make 100, so the macros never hold more
 * energy than the goal.
 */

enum class Macro(val kcalPerGram: Double, val goalKey: MetricDailyGoalKey) {
    CARBS(4.0, MetricDailyGoalKey.CARBS_GRAMS),
    PROTEIN(4.0, MetricDailyGoalKey.PROTEIN_GRAMS),
    FAT(9.0, MetricDailyGoalKey.FAT_GRAMS),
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

/** Percent of the energy each macro takes. Only one that [isWhole] is a goal; the others are still being typed. */
data class MacroSplit(val carbs: Int, val protein: Int, val fat: Int) {

    val total: Int get() = carbs + protein + fat
    val isWhole: Boolean get() = total == WholePercent && Macro.entries.all { percentOf(it) in 0..WholePercent }

    fun percentOf(macro: Macro): Int = when (macro) {
        Macro.CARBS -> carbs
        Macro.PROTEIN -> protein
        Macro.FAT -> fat
    }

    /** What the split gives of [energyKcal], in whole grams rounded down so the sum never passes it. */
    fun macrosOf(energyKcal: Double): Macros {
        // The small addition keeps 135 g from coming out as 134 when the division lands a hair under.
        fun grams(macro: Macro) = floor(energyKcal * percentOf(macro) / WholePercent / macro.kcalPerGram + 1e-6)
        return Macros(grams(Macro.CARBS), grams(Macro.PROTEIN), grams(Macro.FAT))
    }

    companion object {
        /** Until the user picks another. */
        val Default = MacroSplit(carbs = 60, protein = 20, fat = 20)

        /** The nearest split to [macros], for goals saved in grams, whatever they add up to. */
        fun of(macros: Macros): MacroSplit {
            val energy = macros.energyKcal
            if (energy <= 0.0) return Default
            val exact = Macro.entries.associateWith { macros.energyOf(it) / energy * WholePercent }
            val left = WholePercent - exact.values.sumOf { floor(it).toInt() }
            // The points rounding down lost go to those that lost most.
            val raised = exact.entries.sortedByDescending { it.value - floor(it.value) }.take(left).map { it.key }
            fun percent(macro: Macro) = floor(exact.getValue(macro)).toInt() + if (macro in raised) 1 else 0
            return MacroSplit(percent(Macro.CARBS), percent(Macro.PROTEIN), percent(Macro.FAT))
        }
    }
}

const val WholePercent = 100

data class FoodGoals(val energyKcal: Double, val split: MacroSplit = MacroSplit.Default) {
    val macros: Macros get() = split.macrosOf(energyKcal)

    /** The day's goal with what exercise burned on top; the macros grow with it. */
    fun withExercise(burnedKcal: Double): FoodGoals = copy(energyKcal = energyKcal + burnedKcal.coerceAtLeast(0.0))
}

/**
 * The energy [workouts] burned over resting, a stretch of time counted once: two apps often record the
 * same session, and the one with more energy stands. A session without a figure adds nothing.
 */
fun exerciseEnergy(workouts: List<ExerciseData>): Double {
    val counted = mutableListOf<Pair<Instant, Instant>>()
    var energy = 0.0
    workouts.mapNotNull { workout -> workout.activeCaloriesKcal?.let { workout to it } }
        .sortedByDescending { it.second }
        .forEach { (workout, burned) ->
            if (counted.any { (start, end) -> workout.startTime < end && start < workout.endTime }) return@forEach
            counted += workout.startTime to workout.endTime
            energy += burned
        }
    return energy
}
