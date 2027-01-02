package tech.mmarca.openvitals.features.today

import tech.mmarca.openvitals.core.period.personalEnd
import tech.mmarca.openvitals.core.period.personalStart
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import tech.mmarca.healthcalculations.model.DailyRestingHR
import tech.mmarca.healthcalculations.model.ExerciseData
import tech.mmarca.healthcalculations.model.HeartRateSample
import tech.mmarca.healthcalculations.model.HrvSample
import tech.mmarca.openvitals.data.local.strap.StrapStressDao
import tech.mmarca.openvitals.data.repository.VitalsPeriodMetric
import tech.mmarca.openvitals.data.repository.contract.ActivityRepository
import tech.mmarca.openvitals.data.repository.contract.HeartRepository
import tech.mmarca.openvitals.data.repository.contract.VitalsRepository
import tech.mmarca.openvitals.data.repository.contract.loadHrvBetween
import tech.mmarca.openvitals.domain.daily.DailyHistoryInputs
import tech.mmarca.openvitals.domain.daily.HeartScale
import tech.mmarca.openvitals.domain.daily.MeasuredStress
import tech.mmarca.openvitals.domain.daily.VitalsHistoryDays
import tech.mmarca.openvitals.domain.daily.dailyVitals

/** What the rings of a run of days are worked out from. */
data class HistoryReads(
    val first: LocalDate,
    val last: LocalDate,
    val rings: RingReads,
    val restingHeartRate: List<DailyRestingHR>,
    val hrv: List<HrvSample>,
    /** From the day before [first]. */
    val workouts: List<ExerciseData>,
    val heartScale: HeartScale?,
    /** What the band itself measured on [last]; empty when it was not read directly. */
    val measuredStress: List<MeasuredStress> = emptyList(),
)

/** The other daily figures of the same days; one without a grant is empty. */
data class HistoryFigures(
    val respiratoryRate: Map<LocalDate, Double> = emptyMap(),
    val oxygenSaturation: Map<LocalDate, Double> = emptyMap(),
    val skinTemperature: Map<LocalDate, Double> = emptyMap(),
    val steps: Map<LocalDate, Long> = emptyMap(),
    val calories: Map<LocalDate, Double> = emptyMap(),
    /** The samples of the days before the ones [HistoryReads] holds. */
    val earlierHeartRate: List<HeartRateSample> = emptyList(),
)

/**
 * The reads behind `buildDailyHistory`, for the home screen, a ring's screen
 * and a metric's trend. In two steps: [loadRings] is enough to draw the
 * rings of the last day; [loadFigures] adds what the comparison needs.
 */
class DailyHistorySource @Inject constructor(
    private val heartRepository: HeartRepository,
    private val vitalsRepository: VitalsRepository,
    private val activityRepository: ActivityRepository,
    private val ringSources: DailyRingSources,
    private val strapStress: StrapStressDao,
) {
    /** Heart rate samples from the day before [samplesFrom] only; none with [withSamples] off. */
    suspend fun loadRings(
        first: LocalDate,
        last: LocalDate,
        samplesFrom: LocalDate = first,
        withSamples: Boolean = true,
    ): HistoryReads = coroutineScope {
        val baselineStart = first.minusDays(VitalsHistoryDays)
        val restingHeartRate = async { heartRepository.loadDailyRestingHR(baselineStart, last) }
        val hrv = async { heartRepository.loadHrvBetween(baselineStart, last) }
        val workouts = async { optional(emptyList()) { activityRepository.loadWorkouts(first.minusDays(1), last) } }
        val stress = async { if (withSamples) optional(emptyList()) { measuredStress(last) } else emptyList() }
        val rings = if (withSamples) ringSources.load(first, last, samplesFrom) else ringSources.loadForRecovery(first, last)
        val resting = restingHeartRate.await()
        HistoryReads(
            first = first,
            last = last,
            rings = rings,
            restingHeartRate = resting,
            hrv = hrv.await(),
            workouts = workouts.await(),
            heartScale = ringSources.heartScale(
                observedMaxBpm = rings.observedMaxBpm,
                nightRestingBpm = resting.lastOrNull { it.bpm > 0 }?.bpm?.toInt(),
            ),
            measuredStress = stress.await(),
        )
    }

    /** The other figures of [reads]' days, and the samples from [samplesFrom] up to the ones it already has. */
    suspend fun loadFigures(
        reads: HistoryReads,
        samplesFrom: LocalDate? = null,
        samplesUntil: LocalDate? = null,
    ): HistoryFigures = coroutineScope {
        val respiratoryRate = async { daily(VitalsPeriodMetric.RESPIRATORY_RATE, reads) }
        val oxygenSaturation = async { daily(VitalsPeriodMetric.SPO2, reads) }
        val skinTemperature = async { daily(VitalsPeriodMetric.SKIN_TEMPERATURE, reads) }
        val steps = async {
            optional(emptyMap()) {
                activityRepository.loadDailySteps(reads.first, reads.last).associate { it.date to it.steps }
            }
        }
        val calories = async {
            optional(emptyMap()) {
                activityRepository.loadDailyNutrition(reads.first, reads.last)
                    .filter { it.hasCaloriesBurnedData }
                    .associate { it.date to it.caloriesBurnedKcal }
            }
        }
        val earlier = async {
            if (samplesFrom == null || samplesUntil == null || !samplesFrom.isBefore(samplesUntil)) {
                emptyList()
            } else {
                optional(emptyList()) {
                    heartRepository.loadHeartRateSamples(
                        samplesFrom.personalStart(reads.rings.zone),
                        samplesUntil.personalStart(reads.rings.zone),
                    )
                }
            }
        }
        HistoryFigures(
            respiratoryRate = respiratoryRate.await(),
            oxygenSaturation = oxygenSaturation.await(),
            skinTemperature = skinTemperature.await(),
            steps = steps.await(),
            calories = calories.await(),
            earlierHeartRate = earlier.await(),
        )
    }

    /** Steps of part of a day; null when they cannot be read. */
    suspend fun stepsBetween(start: Instant, end: Instant): Long? = optional(null) { activityRepository.loadStepsBetween(start, end) }

    private suspend fun measuredStress(date: LocalDate): List<MeasuredStress> {
        val zone = ZoneId.systemDefault()
        return strapStress.between(date.personalStart(zone).epochSecond, date.personalEnd(zone).epochSecond)
            .map { MeasuredStress(Instant.ofEpochSecond(it.epochSecond), it.stress) }
    }

    private suspend fun daily(metric: VitalsPeriodMetric, reads: HistoryReads): Map<LocalDate, Double> =
        optional(emptyMap()) {
            vitalsRepository.loadDailyVitals(metric, reads.first, reads.last).associate { it.date to it.value }
        }
}

/** The inputs of `buildDailyHistory` for [dates], which lie within these reads. */
internal fun HistoryReads.toInputs(dates: List<LocalDate>, figures: HistoryFigures?): DailyHistoryInputs {
    val more = figures ?: HistoryFigures()
    return DailyHistoryInputs(
        dates = dates,
        vitals = dailyVitals(restingHeartRate, hrv, rings.sleepSessions, rings.zone),
        respiratoryRate = more.respiratoryRate,
        oxygenSaturation = more.oxygenSaturation,
        skinTemperature = more.skinTemperature,
        steps = more.steps,
        calories = more.calories,
        workouts = workouts,
        sleepSessions = rings.sleepSessions,
        heartRate = more.earlierHeartRate + rings.heartRate,
        heartScale = heartScale,
        sleepGoal = rings.sleepGoal,
        zone = rings.zone,
    )
}

/** The days from [first] to [last], both included. */
internal fun daysBetween(first: LocalDate, last: LocalDate): List<LocalDate> =
    generateSequence(first) { it.plusDays(1) }.takeWhile { !it.isAfter(last) }.toList()

/** A figure that cannot be read (a missing grant) is a figure that is not there, not a failed screen. */
internal suspend fun <T> optional(fallback: T, read: suspend () -> T): T =
    try {
        read()
    } catch (failure: CancellationException) {
        throw failure
    } catch (_: Exception) {
        fallback
    }
