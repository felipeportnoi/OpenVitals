package tech.mmarca.openvitals.features.settings

import androidx.compose.runtime.Immutable
import java.time.LocalDate
import tech.mmarca.healthcalculations.insights.HeartRateZoneBasis
import tech.mmarca.healthcalculations.insights.HeartRateZones
import tech.mmarca.healthcalculations.insights.ageMaxHeartRate
import tech.mmarca.healthcalculations.insights.isObservedMaxHeartRateTrustworthy
import tech.mmarca.healthcalculations.preferences.BiologicalSex
import tech.mmarca.healthcalculations.preferences.BodyProfile
import tech.mmarca.healthcalculations.preferences.HeartZoneThresholds
import tech.mmarca.openvitals.domain.daily.measuredMaxAbovePredicted

/**
 * The two Health Connect readings the zones' basis takes beside the profile: the year's highest
 * heart rate and today's resting rate. The same two the workout detail and Today read.
 */
@Immutable
data class BodyProfileHeartRateReadings(
    val observedMaxBpm: Int? = null,
    val nightRestingBpm: Int? = null,
)

/** Where the maximum heart rate in use comes from, in [HeartRateZoneBasis]'s order. */
enum class MaxHeartRateSource { ENTERED, MEASURED, AGE }

/** One zone in bpm: [lowerBpm] 0 means no floor, [upperBpm] null means no ceiling (the user's own limits). */
@Immutable
data class HeartRateZoneRange(val lowerBpm: Int, val upperBpm: Int?)

/**
 * What the body profile works out for the heart: the age, the age-predicted maximum, the maximum the
 * app actually uses with its source, and the five zones it places heart rates on.
 */
@Immutable
data class BodyProfileHeartRates(
    val ageYears: Int,
    val ageEstimateBpm: Int,
    val maxBpm: Int,
    val maxSource: MaxHeartRateSource,
    /** The resting rate the zones are shares of the reserve from; null when they are shares of the maximum. */
    val restingBpm: Int?,
    val zones: List<HeartRateZoneRange>,
    val manualZones: Boolean,
)

/**
 * The heart rates [profile] gives, null without a valid birth year. The maximum and the zones come
 * from [HeartRateZoneBasis] and [HeartRateZones], the code every screen places heart rates with, so
 * the number shown is the number used.
 */
fun bodyProfileHeartRates(
    profile: BodyProfile,
    readings: BodyProfileHeartRateReadings = BodyProfileHeartRateReadings(),
    manualZones: HeartZoneThresholds? = null,
    today: LocalDate = LocalDate.now(),
): BodyProfileHeartRates? {
    val normalized = profile.normalized(today)
    val age = normalized.ageYears(today) ?: return null
    val basis = HeartRateZoneBasis.of(
        normalized,
        today = today,
        observedMaxBpm = measuredMaxAbovePredicted(readings.observedMaxBpm, normalized, today),
        nightRestingBpm = readings.nightRestingBpm,
    ) ?: return null
    val bounds = HeartRateZones.boundsOf(manualZones, basis) ?: return null
    return BodyProfileHeartRates(
        ageYears = age,
        ageEstimateBpm = ageMaxHeartRate(age, normalized.sex).toInt(),
        maxBpm = basis.maxBpm,
        maxSource = maxHeartRateSource(normalized, basis, readings),
        restingBpm = basis.restingBpm?.takeIf { it < basis.maxBpm && manualZones == null },
        zones = zoneRanges(bounds),
        manualZones = manualZones != null,
    )
}

private fun maxHeartRateSource(
    normalized: BodyProfile,
    basis: HeartRateZones.Basis,
    readings: BodyProfileHeartRateReadings,
): MaxHeartRateSource {
    if (normalized.maxHeartRateBpm != null) return MaxHeartRateSource.ENTERED
    val observed = readings.observedMaxBpm
    val resting = basis.restingBpm
    val measured = observed != null && resting != null && observed == basis.maxBpm &&
        isObservedMaxHeartRateTrustworthy(observed, resting)
    return if (measured) MaxHeartRateSource.MEASURED else MaxHeartRateSource.AGE
}

private fun zoneRanges(bounds: HeartRateZones.Bounds): List<HeartRateZoneRange> =
    bounds.lowerBpm.mapIndexed { index, lower ->
        val upper = bounds.lowerBpm.getOrNull(index + 1)?.minus(1) ?: bounds.maxBpm
        HeartRateZoneRange(lowerBpm = lower, upperBpm = upper)
    }

/** The formula the age estimate used, as [ageMaxHeartRate] picks it. */
fun usesGulatiFormula(sex: BiologicalSex?): Boolean = sex == BiologicalSex.FEMALE
