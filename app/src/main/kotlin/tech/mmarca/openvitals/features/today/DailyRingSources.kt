package tech.mmarca.openvitals.features.today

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
 * [first] (its strain adds to that night's sleep need), the sleep of the week
 * before [first] onward (debt and consistency), the zones, and the sleep goal.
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
        val end = minOf(last.plusDays(1).atStartOfDay(zone).toInstant(), Instant.now())
        val heartRate = async {
            heartRepository.loadHeartRateSamples(samplesFrom.minusDays(1).atStartOfDay(zone).toInstant(), end)
        }
        val sleep = async { sleepRepository.loadSleepSessions(first.minusDays(SleepHistoryDays), last) }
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
            sleepSessions = sleepRepository.loadSleepSessions(first.minusDays(SleepHistoryDays), last),
            observedMaxBpm = null,
            sleepGoal = Duration.ofMinutes(
                (dailyGoalPreferences.dailyGoalFor(MetricDailyGoalKey.SLEEP_HOURS) * 60.0).toLong(),
            ),
            zone = ZoneId.systemDefault(),
        )

    /**
     * The zones' lower bounds: the user's own limits when set, else the body
     * profile's basis, as the workout screen places them. [nightRestingBpm]
     * only judges whether the observed maximum is believable.
     */
    fun zoneLowerBounds(observedMaxBpm: Int?, nightRestingBpm: Int?): List<Int>? {
        val calibration = calibrationPreferences.bodyEnergyCalibration()
        val manual = calibration.manualZoneThresholdsBpm.takeIf { calibration.useManualZones }
        val basis = HeartRateZoneBasis.of(
            bodyProfilePreferences.bodyProfile(),
            observedMaxBpm = observedMaxBpm,
            nightRestingBpm = nightRestingBpm,
        )
        return HeartRateZones.boundsOf(manual, basis)?.lowerBpm
    }
}

/** Nights before the first day read for the sleep debt and consistency. */
private const val SleepHistoryDays = 7L

/** How far back the observed maximum heart rate is looked for. */
private val ObservedMaxWindow: Duration = Duration.ofDays(365)
