package tech.mmarca.openvitals.domain.daily

import tech.mmarca.healthcalculations.preferences.BiologicalSex

/*
 * Where a value stands against people of the user's age and sex, on five
 * levels. Same placement note as DailyRings.kt. Each table names its source;
 * a metric whose population values depend too much on the device (HRV) has
 * no table and is judged against the user's own baseline instead.
 */

/** The five levels every rated value lands on, worst first. */
enum class RatingLevel { VERY_POOR, POOR, OK, GREAT, EXCELLENT }

/** A metric the app rates against a published reference. */
enum class NormMetric {
    RESTING_HEART_RATE,
    VO2_MAX,
    SLEEP_HOURS,
    DAILY_STEPS,
    BMI,
    BODY_FAT_PERCENT,
    SYSTOLIC_PRESSURE,
    SPO2,
    RECOVERY,
    /** Deep plus REM sleep, as a percentage of the time asleep. */
    RESTORATIVE_SLEEP_PERCENT,
    /** Spread of the sleep midpoint over the last nights, in minutes. */
    SLEEP_REGULARITY,
}

/** The published reference a rating came from, so the screen can name it. */
enum class NormSource {
    /** YMCA resting heart rate norms, as tabled by Golding (YMCA Fitness Testing and Assessment Manual). */
    YMCA,
    /** Cooper Institute VO2 max categories (Heyward, Advanced Fitness Assessment). */
    COOPER,
    /** National Sleep Foundation recommended durations (Hirshkowitz et al., 2015). */
    NSF,
    /** Tudor-Locke step-count activity classes (Tudor-Locke & Bassett, 2004; 2011). */
    TUDOR_LOCKE,
    /** World Health Organization BMI classes for adults. */
    WHO,
    /** American Council on Exercise body fat categories. */
    ACE,
    /** American Heart Association blood pressure categories (2017). */
    AHA,
    /** The usual clinical ranges: oxygen saturation at rest, and the AASM-style adult sleep stage shares. */
    CLINICAL,
    /** The app's own bands: recovery, and the regularity of the sleep schedule. */
    APP,
}

/** Who the user is, for the tables that depend on it. */
data class NormProfile(val age: Int?, val sex: BiologicalSex?)

data class NormRating(
    val metric: NormMetric,
    val level: RatingLevel,
    val source: NormSource,
    /** The level's lower bounds in the metric's unit, worst level first, for drawing the scale. */
    val scale: NormScale,
)

/**
 * A scale of five bands. [cuts] are the four boundaries between them in
 * ascending value order. [higherIsBetter] says which end is excellent; a
 * scale with a healthy middle (BMI, body fat) folds instead, see [foldedLevels].
 */
data class NormScale(
    val cuts: List<Double>,
    val higherIsBetter: Boolean,
    /** For a scale with a healthy middle: the level of each of the five bands, in ascending value order. */
    val foldedLevels: List<RatingLevel>? = null,
) {
    init {
        require(cuts.size == 4 && cuts.zipWithNext().all { (a, b) -> a < b })
        require(foldedLevels == null || foldedLevels.size == 5)
    }

    /** The level of [value]: a value on a boundary belongs to the band above it. */
    fun levelOf(value: Double): RatingLevel {
        val band = cuts.count { value >= it }
        foldedLevels?.let { return it[band] }
        return if (higherIsBetter) RatingLevel.entries[band] else RatingLevel.entries[4 - band]
    }
}

/**
 * The rating of [value] for [metric], or null when no reference fits the
 * profile: the age-dependent tables here cover adults 18 to 29, and the
 * sex-dependent ones need the sex.
 */
fun rateAgainstPopulation(metric: NormMetric, value: Double, profile: NormProfile): NormRating? {
    val (scale, source) = scaleFor(metric, profile) ?: return null
    return NormRating(metric, scale.levelOf(value), source, scale)
}

private fun scaleFor(metric: NormMetric, profile: NormProfile): Pair<NormScale, NormSource>? = when (metric) {
    NormMetric.RESTING_HEART_RATE -> youngAdult(profile)?.let { sex ->
        // YMCA, ages 18-25: athlete/excellent, good/above average, average, below average, poor.
        val cuts = if (sex == BiologicalSex.MALE) listOf(62.0, 70.0, 74.0, 82.0) else listOf(66.0, 74.0, 79.0, 85.0)
        NormScale(cuts, higherIsBetter = false) to NormSource.YMCA
    }
    NormMetric.VO2_MAX -> youngAdult(profile)?.let { sex ->
        // Cooper Institute, ages 20-29: very poor and poor, fair, good, excellent, superior (mL/kg/min).
        val cuts = if (sex == BiologicalSex.MALE) listOf(36.5, 42.5, 46.5, 52.5) else listOf(31.0, 35.0, 39.0, 41.0)
        NormScale(cuts, higherIsBetter = true) to NormSource.COOPER
    }
    // NSF, ages 18-64: 7-9 hours recommended, 6 and up to 10-11 may be appropriate.
    NormMetric.SLEEP_HOURS -> NormScale(
        cuts = listOf(6.0, 7.0, 7.5, 9.5),
        higherIsBetter = true,
        foldedLevels = listOf(RatingLevel.VERY_POOR, RatingLevel.POOR, RatingLevel.OK, RatingLevel.EXCELLENT, RatingLevel.OK),
    ) to NormSource.NSF
    // Tudor-Locke: sedentary, low active, somewhat active, active, highly active.
    NormMetric.DAILY_STEPS -> NormScale(listOf(5_000.0, 7_500.0, 10_000.0, 12_500.0), higherIsBetter = true) to
        NormSource.TUDOR_LOCKE
    // WHO: thinness, mild thinness, normal, overweight, obese.
    NormMetric.BMI -> NormScale(
        cuts = listOf(17.0, 18.5, 25.0, 30.0),
        higherIsBetter = true,
        foldedLevels = listOf(RatingLevel.VERY_POOR, RatingLevel.POOR, RatingLevel.EXCELLENT, RatingLevel.POOR, RatingLevel.VERY_POOR),
    ) to NormSource.WHO
    NormMetric.BODY_FAT_PERCENT -> profile.sex?.let { sex ->
        // ACE: below essential, athletes, fitness, average, obese.
        val cuts = if (sex == BiologicalSex.MALE) listOf(6.0, 14.0, 18.0, 25.0) else listOf(14.0, 21.0, 25.0, 32.0)
        NormScale(
            cuts = cuts,
            higherIsBetter = true,
            foldedLevels = listOf(RatingLevel.POOR, RatingLevel.EXCELLENT, RatingLevel.GREAT, RatingLevel.OK, RatingLevel.VERY_POOR),
        ) to NormSource.ACE
    }
    // AHA, systolic: normal, elevated, stage 1, stage 2; below 90 is low.
    NormMetric.SYSTOLIC_PRESSURE -> NormScale(
        cuts = listOf(90.0, 120.0, 130.0, 140.0),
        higherIsBetter = true,
        foldedLevels = listOf(RatingLevel.POOR, RatingLevel.EXCELLENT, RatingLevel.OK, RatingLevel.POOR, RatingLevel.VERY_POOR),
    ) to NormSource.AHA
    NormMetric.SPO2 -> NormScale(listOf(90.0, 94.0, 95.0, 97.0), higherIsBetter = true) to NormSource.CLINICAL
    // The recovery bands, split in five: red, low yellow, high yellow, green, high green.
    NormMetric.RECOVERY -> NormScale(listOf(34.0, 50.0, 67.0, 85.0), higherIsBetter = true) to NormSource.APP
    // Typical adults: deep about 13-23% and REM about 20-25% of the night, so 35-50% together.
    NormMetric.RESTORATIVE_SLEEP_PERCENT -> NormScale(listOf(25.0, 35.0, 40.0, 50.0), higherIsBetter = true) to
        NormSource.CLINICAL
    // Minutes the midpoint wanders: under half an hour is regular, an hour and a half or more is shift-like.
    NormMetric.SLEEP_REGULARITY -> NormScale(listOf(30.0, 45.0, 60.0, 90.0), higherIsBetter = false) to NormSource.APP
}

/** The sex when the profile is an adult of 18 to 29, the band the age-dependent tables cover. */
private fun youngAdult(profile: NormProfile): BiologicalSex? =
    profile.sex?.takeIf { profile.age != null && profile.age in 18..29 }
