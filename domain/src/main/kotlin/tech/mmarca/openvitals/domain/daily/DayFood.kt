package tech.mmarca.openvitals.domain.daily

import java.time.Duration
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import tech.mmarca.openvitals.domain.model.NutritionEntry

/*
 * A day's food by the clock: what was eaten together, against the day's
 * goals, and one line of advice. Same placement note as DailyRings.kt; the
 * thresholds are app heuristics.
 */

/** Grams of the three macros. */
data class Macros(val carbs: Double, val protein: Double, val fat: Double)

data class FoodGoals(val energyKcal: Double, val macros: Macros)

private const val CarbsShare = 0.6
private const val ProteinShare = 0.2
private const val FatShare = 0.2
private const val KcalPerGramCarbs = 4.0
private const val KcalPerGramProtein = 4.0
private const val KcalPerGramFat = 9.0

/** [energyKcal] split into 60 % carbohydrate, 20 % protein and 20 % fat, to the nearest 5 g. */
fun splitMacros(energyKcal: Double): Macros {
    fun grams(share: Double, kcalPerGram: Double) = Math.round(energyKcal * share / kcalPerGram / 5.0) * 5.0
    return Macros(
        carbs = grams(CarbsShare, KcalPerGramCarbs),
        protein = grams(ProteinShare, KcalPerGramProtein),
        fat = grams(FatShare, KcalPerGramFat),
    )
}

enum class DayPart { MORNING, AFTERNOON, EVENING, NIGHT }

fun dayPart(time: LocalTime): DayPart = when (time.hour) {
    in 5..11 -> DayPart.MORNING
    in 12..17 -> DayPart.AFTERNOON
    in 18..23 -> DayPart.EVENING
    else -> DayPart.NIGHT
}

/** What was logged at about the same time. */
data class TimedMeal(val time: Instant, val entries: List<NutritionEntry>) {
    val energyKcal: Double get() = entries.sumOf { it.energyKcal ?: 0.0 }
}

/** Entries logged within this long of a meal's first belong to it. */
private val MealSpan: Duration = Duration.ofMinutes(15)

/** [entries] with something in them, grouped by when they were eaten, the earliest first. */
fun mealsByTime(entries: List<NutritionEntry>): List<TimedMeal> {
    val meals = mutableListOf<TimedMeal>()
    entries.filter { it.hasFood }.sortedBy { it.time }.forEach { entry ->
        val last = meals.lastOrNull()
        if (last != null && Duration.between(last.time, entry.time) <= MealSpan) {
            meals[meals.lastIndex] = last.copy(entries = last.entries + entry)
        } else {
            meals += TimedMeal(entry.time, listOf(entry))
        }
    }
    return meals
}

private val NutritionEntry.hasFood: Boolean
    get() = listOf(energyKcal, proteinGrams, carbsGrams, fatGrams).any { (it ?: 0.0) > 0.0 }

/** The one thing worth changing, or that nothing is. */
enum class FoodAdvice { PROTEIN_BEHIND, FAT_OVER, ENERGY_OVER, BALANCED }

enum class FoodPace { BEHIND, ON_TRACK, AHEAD }

/** How far the day should be by now, and how far it is. Shares of the energy goal. */
data class FoodTiming(val expected: Double, val pace: FoodPace, val sinceLastMeal: Duration?)

data class FoodAnalysis(
    /** Eaten over the goal, as a share. */
    val energyShare: Double,
    val advice: FoodAdvice,
    /** Only while the day is still running. */
    val timing: FoodTiming?,
    /** A hard day with little eaten so far. */
    val underFuelled: Boolean,
)

data class DayFood(
    val meals: List<TimedMeal>,
    val energyKcal: Double,
    val macros: Macros,
    val goals: FoodGoals,
    /** Null with nothing eaten. */
    val analysis: FoodAnalysis?,
) {
    val leftKcal: Double get() = goals.energyKcal - energyKcal
}

/** Eating is spread between these hours when judging the pace. */
private val EatingFrom: LocalTime = LocalTime.of(7, 0)
private val EatingUntil: LocalTime = LocalTime.of(21, 0)

private const val ProteinLag = 0.1
private const val EnergyOverShare = 1.05
private const val PaceMargin = 0.15
private const val FuelHungryStrain = 14.0
private const val LittleEatenShare = 0.7

/** [now] is null for a day that is over. */
fun dayFood(
    entries: List<NutritionEntry>,
    goals: FoodGoals,
    now: Instant?,
    strain: Double?,
    zone: ZoneId,
): DayFood {
    val meals = mealsByTime(entries)
    val eaten = meals.flatMap { it.entries }
    val energy = eaten.sumOf { it.energyKcal ?: 0.0 }
    val macros = Macros(
        carbs = eaten.sumOf { it.carbsGrams ?: 0.0 },
        protein = eaten.sumOf { it.proteinGrams ?: 0.0 },
        fat = eaten.sumOf { it.fatGrams ?: 0.0 },
    )
    val share = energy / goals.energyKcal.coerceAtLeast(1.0)
    return DayFood(
        meals = meals,
        energyKcal = energy,
        macros = macros,
        goals = goals,
        analysis = if (meals.isEmpty()) {
            null
        } else {
            FoodAnalysis(
                energyShare = share,
                advice = when {
                    macros.protein / goals.macros.protein.coerceAtLeast(1.0) < share - ProteinLag -> FoodAdvice.PROTEIN_BEHIND
                    macros.fat > goals.macros.fat -> FoodAdvice.FAT_OVER
                    share > EnergyOverShare -> FoodAdvice.ENERGY_OVER
                    else -> FoodAdvice.BALANCED
                },
                timing = now?.let { foodTiming(it, share, meals.last().time, zone) },
                underFuelled = strain != null && strain >= FuelHungryStrain && share < LittleEatenShare,
            )
        },
    )
}

private fun foodTiming(now: Instant, share: Double, lastMeal: Instant, zone: ZoneId): FoodTiming? {
    val clock = now.atZone(zone).toLocalTime()
    if (clock.isBefore(EatingFrom)) return null
    val expected = (
        Duration.between(EatingFrom, clock).toMinutes().toDouble() / Duration.between(EatingFrom, EatingUntil).toMinutes()
        ).coerceIn(0.0, 1.0)
    return FoodTiming(
        expected = expected,
        pace = when {
            share < expected - PaceMargin -> FoodPace.BEHIND
            share > expected + PaceMargin -> FoodPace.AHEAD
            else -> FoodPace.ON_TRACK
        },
        sinceLastMeal = Duration.between(lastMeal, now).takeIf { it >= LongGap },
    )
}

/** A gap shorter than this since the last meal is not worth naming. */
private val LongGap: Duration = Duration.ofHours(4)
