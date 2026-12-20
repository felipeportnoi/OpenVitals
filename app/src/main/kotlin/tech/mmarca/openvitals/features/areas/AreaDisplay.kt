package tech.mmarca.openvitals.features.areas

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import java.time.LocalDate
import tech.mmarca.healthcalculations.insights.SleepScoreConfidence
import tech.mmarca.healthcalculations.preferences.BiologicalSex
import tech.mmarca.healthcalculations.preferences.BodyProfile
import tech.mmarca.openvitals.R
import tech.mmarca.openvitals.domain.daily.NormMetric
import tech.mmarca.openvitals.domain.daily.NormProfile
import tech.mmarca.openvitals.domain.daily.NormRating
import tech.mmarca.openvitals.domain.daily.RatingLevel
import tech.mmarca.openvitals.domain.daily.rateAgainstPopulation
import tech.mmarca.openvitals.domain.model.DashboardData

/** One card of an area tab, ready to draw; the composable only formats [value] and [secondary]. */
@Immutable
data class AreaCard(
    val metric: AreaMetric,
    /** The day's figure in the metric's base unit, or null when nothing was recorded. */
    val value: Double?,
    /** BMI beside the weight, the target beside the cardio load, the baseline beside HRV. */
    val secondary: Double? = null,
    val rating: NormRating? = null,
    /** Who the rating compares with, e.g. men aged 18 to 29. */
    @param:StringRes val comparisonRes: Int? = null,
    @param:StringRes val tipRes: Int? = null,
    /** The metric has a reference but the body profile lacks the age or sex it needs. */
    val needsProfile: Boolean = false,
)

@Immutable
data class AreaDisplay(val tab: AreaTab, val cards: List<AreaCard>)

/** The user's population for the norms: age from the birth year, and the sex. */
fun normProfileOf(profile: BodyProfile, today: LocalDate): NormProfile =
    NormProfile(age = profile.birthYear?.let { today.year - it }, sex = profile.sex)

fun buildAreaDisplay(tab: AreaTab, data: DashboardData, profile: NormProfile): AreaDisplay =
    AreaDisplay(tab, tab.metrics.map { metric -> buildCard(metric, data, profile) })

private fun buildCard(metric: AreaMetric, data: DashboardData, profile: NormProfile): AreaCard {
    val (value, secondary) = rawValues(metric, data)
    val rated = if (metric == AreaMetric.WEIGHT_BMI) secondary else value
    val norm = metric.norm
    if (norm == null || rated == null) return AreaCard(metric, value, secondary)
    val rating = rateAgainstPopulation(norm, rated, profile)
        ?: return AreaCard(metric, value, secondary, needsProfile = true)
    return AreaCard(
        metric = metric,
        value = value,
        secondary = secondary,
        rating = rating,
        comparisonRes = comparisonRes(norm, profile.sex),
        tipRes = tipRes(norm, rating.level),
    )
}

private fun rawValues(metric: AreaMetric, data: DashboardData): Pair<Double?, Double?> = when (metric) {
    AreaMetric.SLEEP_DURATION -> data.sleep?.durationHours?.takeIf { it > 0.0 } to null
    AreaMetric.SLEEP_SCORE -> data.sleepScore
        .takeIf { it.confidence != SleepScoreConfidence.NO_DATA }?.score?.toDouble() to null
    AreaMetric.RESTING_HEART_RATE -> data.restingHeartRateBpm.takeIf { it > 0 }?.toDouble() to null
    AreaMetric.HRV -> data.hrvRmssdMs to data.hrvBaselineRmssdMs
    AreaMetric.VO2_MAX -> data.latestVo2Max to null
    AreaMetric.SPO2 -> data.latestSpO2Percent to null
    AreaMetric.STEPS -> data.steps.takeIf { it > 0 }?.toDouble() to null
    AreaMetric.CARDIO_LOAD -> data.weeklyCardioLoad?.currentScore?.toDouble() to
        data.weeklyCardioLoad?.targetScore?.takeIf { it > 0 }?.toDouble()
    AreaMetric.WORKOUTS -> data.workouts.size.takeIf { it > 0 }?.toDouble() to null
    AreaMetric.WEIGHT_BMI -> data.weightKg to data.bmi
    AreaMetric.BODY_FAT -> data.bodyFatPercent.takeIf { it > 0.0 } to null
    AreaMetric.CALORIES_IN -> data.caloriesInKcal?.takeIf { it > 0.0 } to null
    AreaMetric.PROTEIN -> data.proteinGrams?.takeIf { it > 0.0 } to null
}

@StringRes
private fun comparisonRes(norm: NormMetric, sex: BiologicalSex?): Int = when (norm) {
    NormMetric.RESTING_HEART_RATE, NormMetric.VO2_MAX ->
        if (sex == BiologicalSex.MALE) R.string.area_compare_men_young else R.string.area_compare_women_young
    NormMetric.BODY_FAT_PERCENT ->
        if (sex == BiologicalSex.MALE) R.string.area_compare_men else R.string.area_compare_women
    NormMetric.RECOVERY -> R.string.area_compare_own
    else -> R.string.area_compare_adults
}

/** Tips are per side of the scale: the two bad levels share one, OK has one, the two good levels share one. */
@StringRes
private fun tipRes(norm: NormMetric, level: RatingLevel): Int? {
    val tips = Tips[norm] ?: return null
    return when (level) {
        RatingLevel.VERY_POOR, RatingLevel.POOR -> tips[0]
        RatingLevel.OK -> tips[1]
        RatingLevel.GREAT, RatingLevel.EXCELLENT -> tips[2]
    }
}

private val Tips: Map<NormMetric, List<Int>> = mapOf(
    NormMetric.SLEEP_HOURS to listOf(R.string.area_tip_sleep_bad, R.string.area_tip_sleep_ok, R.string.area_tip_sleep_good),
    NormMetric.RESTING_HEART_RATE to listOf(R.string.area_tip_rhr_bad, R.string.area_tip_rhr_ok, R.string.area_tip_rhr_good),
    NormMetric.VO2_MAX to listOf(R.string.area_tip_vo2_bad, R.string.area_tip_vo2_ok, R.string.area_tip_vo2_good),
    NormMetric.SPO2 to listOf(R.string.area_tip_spo2_bad, R.string.area_tip_spo2_ok, R.string.area_tip_spo2_good),
    NormMetric.DAILY_STEPS to listOf(R.string.area_tip_steps_bad, R.string.area_tip_steps_ok, R.string.area_tip_steps_good),
    NormMetric.BMI to listOf(R.string.area_tip_bmi_bad, R.string.area_tip_bmi_ok, R.string.area_tip_bmi_good),
    NormMetric.BODY_FAT_PERCENT to
        listOf(R.string.area_tip_fat_bad, R.string.area_tip_fat_ok, R.string.area_tip_fat_good),
)
