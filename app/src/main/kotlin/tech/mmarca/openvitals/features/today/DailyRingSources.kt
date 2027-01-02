package tech.mmarca.openvitals.features.today

import tech.mmarca.openvitals.core.period.personalEnd
import tech.mmarca.openvitals.core.period.personalStart
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import tech.mmarca.healthcalculations.insights.HeartRateZoneBasis
import tech.mmarca.healthcalculations.insights.HeartRateZones
import tech.mmarca.healthcalculations.insights.MetricDailyGoalKey
import tech.mmarca.healthcalculations.model.HeartRateSample
import tech.mmarca.healthcalculations.model.SleepData
import tech.mmarca.openvitals.data.repository.contract.BodyEnergyCalibrationPreferences
import tech.mmarca.openvitals.data.repository.contract.BodyProfilePreferences
import tech.mmarca.openvitals.data.repository.contract.DailyGoalPreferences
import tech.mmarca.openvitals.data.repository.contract.HeartRepository
import tech.mmarca.openvitals.data.repository.contract.SleepRepository
import tech.mmarca.openvitals.domain.daily.HeartScale
import tech.mmarca.openvitals.domain.daily.VitalsHistoryDays
import tech.mmarca.openvitals.domain.daily.measuredMaxAbovePredicted

/** What the rings read for a run of days, whichever screen draws them. */
data class RingReads(
    val heartRate: List<HeartRateSample>,
    val sleepSessions: List<SleepData>,
    /** The year's highest heart rate, which the zones may take as the maximum. */
    val observedMaxBpm: Int?,
    val sleepGoal: Duration,
    val zone: ZoneId,
)

/**
 * The reads and settings the recovery, strain and sleep rings share between
 * the Today screen and the trends: the heart rate from the day before
 * [first] (its strain adds to that night's sleep need), the sleep of the month
 * before [first] onward (debt, consistency and which HRV is the night's), the zones, and the sleep goal.
 */
class DailyRingSources @Inject constructor(
    private val heartRepository: HeartRepository,
    private val sleepRepository: SleepRepository,
    private val dailyGoalPreferences: DailyGoalPreferences,
    private val bodyProfilePreferences: BodyProfilePreferences,
    private val calibrationPreferences: BodyEnergyCalibrationPreferences,
) {
    suspend fun load(
        first: LocalDate,
        last: LocalDate,
        /** The first day whose strain is wanted, when that is later than [first]. */
        samplesFrom: LocalDate = first,
    ): RingReads = coroutineScope {
        val zone = ZoneId.systemDefault()
        val end = minOf(last.personalEnd(zone), Instant.now())
        val heartRate = async {
            heartRepository.loadHeartRateSamples(samplesFrom.minusDays(1).personalStart(zone), end)
        }
        val sleep = async { sleepRepository.loadSleepSessions(first.minusDays(VitalsHistoryDays), last) }
        val observedMax = async {
            runCatching { heartRepository.loadMaxHeartRate(end.minus(ObservedMaxWindow), end) }.getOrNull()
        }
        RingReads(
            heartRate = heartRate.await(),
            sleepSessions = sleep.await(),
            observedMaxBpm = observedMax.await()?.toInt(),
            sleepGoal = Duration.ofMinutes(
                (dailyGoalPreferences.dailyGoalFor(MetricDailyGoalKey.SLEEP_HOURS) * 60.0).toLong(),
            ),
            zone = zone,
        )
    }

    /**
     * What recovery alone needs, for a long run of days: the sleep and the goal, without the
     * heart rate samples that strain reads (months of them are too many). Without strain, a
     * night's need has no strain extra, so its recovery can sit a few points from Today's.
     */
    suspend fun loadForRecovery(first: LocalDate, last: LocalDate): RingReads =
        RingReads(
            heartRate = emptyList(),
            sleepSessions = sleepRepository.loadSleepSessions(first.minusDays(VitalsHistoryDays), last),
            observedMaxBpm = null,
            sleepGoal = Duration.ofMinutes(
                (dailyGoalPreferences.dailyGoalFor(MetricDailyGoalKey.SLEEP_HOURS) * 60.0).toLong(),
            ),
            zone = ZoneId.systemDefault(),
        )

    /**
     * The maximum heart rate and the zones' lower bounds: the user's own limits
     * when set, else the body profile's basis, as the workout screen places
     * them. [nightRestingBpm] only judges whether the observed maximum is
     * believable. Null without an age or a maximum.
     */
    fun heartScale(observedMaxBpm: Int?, nightRestingBpm: Int?): HeartScale? {
        val calibration = calibrationPreferences.bodyEnergyCalibration()
        val manual = calibration.manualZoneThresholdsBpm.takeIf { calibration.useManualZones }
        val profile = bodyProfilePreferences.bodyProfile()
        val basis = HeartRateZoneBasis.of(
            profile,
            observedMaxBpm = measuredMaxAbovePredicted(observedMaxBpm, profile),
            nightRestingBpm = nightRestingBpm,
        ) ?: return null
        return HeartRateZones.boundsOf(manual, basis)?.let { HeartScale(basis.maxBpm, it.lowerBpm) }
    }
}

/** How far back the observed maximum heart rate is looked for. */
private val ObservedMaxWindow: Duration = Duration.ofDays(365)
