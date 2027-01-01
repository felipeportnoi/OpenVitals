package tech.mmarca.openvitals.domain.strap

import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.records.HeartRateVariabilityRmssdRecord
import androidx.health.connect.client.records.OxygenSaturationRecord
import androidx.health.connect.client.records.Record
import androidx.health.connect.client.records.RespiratoryRateRecord
import androidx.health.connect.client.records.RestingHeartRateRecord
import androidx.health.connect.client.records.SkinTemperatureRecord
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.metadata.Device
import androidx.health.connect.client.records.metadata.Metadata
import androidx.health.connect.client.units.Percentage
import androidx.health.connect.client.units.Temperature
import androidx.health.connect.client.units.TemperatureDelta
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.reflect.KClass
import org.openstrap.protocol.history.ActivitySample
import org.openstrap.protocol.history.HeartRateSentinel
import org.openstrap.protocol.history.HrvRmssd
import org.openstrap.protocol.history.RestingHeartRate
import org.openstrap.protocol.history.SleepBreathRate
import org.openstrap.protocol.history.SleepResult
import org.openstrap.protocol.history.SleepStage
import org.openstrap.protocol.history.SleepStageType
import org.openstrap.protocol.history.SpO2Reading

/** What every id of a record read from the strap starts with. */
const val StrapClientIdPrefix = "helio-strap:"

private const val TemperatureId = "skin-temperature:"

/** The id of the skin temperature of the night that ends on [date]. */
fun skinTemperatureClientId(date: LocalDate): String = StrapClientIdPrefix + TemperatureId + date.toEpochDay()

/** The record types a read of the strap writes. */
val StrapRecordTypes: List<KClass<out Record>> = listOf(
    StepsRecord::class,
    HeartRateRecord::class,
    SleepSessionRecord::class,
    ExerciseSessionRecord::class,
    HeartRateVariabilityRmssdRecord::class,
    RestingHeartRateRecord::class,
    OxygenSaturationRecord::class,
    RespiratoryRateRecord::class,
)

/** A stretch of time some record covers; the end is not in it. */
data class TimeSpan(val start: Instant, val end: Instant) {
    fun overlaps(other: TimeSpan): Boolean = start < other.end && other.start < end
}

/**
 * The strap's readings as Health Connect records. Each id comes from the record's own time, so a
 * second read of the same hours replaces and never adds; [version] grows with each read.
 */
class StrapRecords(private val zone: ZoneId, private val version: Long) {

    fun of(readings: StrapReadings): List<Record> {
        val minutes = readings.records.filterIsInstance<ActivitySample>().associateBy { it.timestamp }.values.sortedBy { it.timestamp }
        val workouts = readings.workouts.mapNotNull(::workout)
        val workoutSpans = workouts.filterIsInstance<ExerciseSessionRecord>().map { TimeSpan(it.startTime, it.endTime) }
        val detailed = readings.workouts.mapNotNull { it.detail?.takeIf { detail -> detail.heartRate.isNotEmpty() }?.timestamp }.toSet()
        // A workout with its own heart rate, a beat a second, stands for the minutes it covers.
        val second = workoutSpans.filter { it.start.epochSecond in detailed }
        return steps(minutes) +
            heartRate(minutes.filter { sample -> second.none { sample.at >= it.start && sample.at < it.end } }) +
            workouts +
            readings.workouts.mapNotNull(::workoutHeartRate) +
            readings.records.filterIsInstance<SleepResult>().associateBy { it.day(zone) }.values.flatMap(::sleep) +
            readings.records.distinctBy { it::class to it.timestamp }.mapNotNull(::reading)
    }

    private fun steps(minutes: List<ActivitySample>): List<Record> =
        minutes.filter { it.steps > 0 && it.isWorn }.groupBy { it.timestamp / StepsSlot }.map { (slot, samples) ->
            StepsRecord(
                startTime = samples.first().at,
                startZoneOffset = offsetAt(samples.first().at),
                endTime = samples.last().at.plusSeconds(Minute),
                endZoneOffset = offsetAt(samples.last().at),
                count = samples.sumOf { it.steps }.toLong(),
                metadata = metadata("steps:${slot * StepsSlot}"),
            )
        }

    private fun heartRate(minutes: List<ActivitySample>): List<Record> =
        minutes.filter { it.heartRate != null && it.isWorn }.groupBy { it.timestamp / HeartRateSlot }.map { (slot, samples) ->
            heartRateRecord(samples.map { it.at to checkNotNull(it.heartRate) }, "heart-rate:${slot * HeartRateSlot}")
        }

    private fun workoutHeartRate(workout: StrapWorkout): Record? {
        val end = workout.end ?: return null
        val samples = workout.detail?.heartRate.orEmpty()
            .map { (millis, bpm) -> Instant.ofEpochMilli(millis) to bpm }
            .filter { (time, bpm) -> bpm in HeartRateSentinel.VALID && time >= workout.start && time < end }
            .distinctBy { it.first }
            .sortedBy { it.first }
        return if (samples.isEmpty()) null else heartRateRecord(samples, "workout-heart-rate:${workout.summary.trackId}")
    }

    private fun heartRateRecord(samples: List<Pair<Instant, Int>>, id: String) = HeartRateRecord(
        startTime = samples.first().first,
        startZoneOffset = offsetAt(samples.first().first),
        // A record needs a length, even with one sample.
        endTime = samples.last().first.plusSeconds(1),
        endZoneOffset = offsetAt(samples.last().first),
        samples = samples.map { (time, bpm) -> HeartRateRecord.Sample(time, bpm.toLong()) },
        metadata = metadata(id),
    )

    private fun workout(workout: StrapWorkout): Record? {
        val end = workout.end ?: return null
        return ExerciseSessionRecord(
            startTime = workout.start,
            startZoneOffset = offsetAt(workout.start),
            endTime = end,
            endZoneOffset = offsetAt(end),
            metadata = metadata("workout:${workout.summary.trackId}"),
            exerciseType = exerciseType(workout.summary.sportType),
        )
    }

    /** The main sleep of each day the strap gave one for, by the day it ends on. */
    internal fun mainSleeps(readings: StrapReadings): Map<LocalDate, TimeSpan> =
        readings.records.filterIsInstance<SleepResult>().associateBy { it.day(zone) }.values
            .mapNotNull { result -> mainSpan(result)?.let { it.end.atZone(zone).toLocalDate() to it } }
            .toMap()

    private fun mainSpan(result: SleepResult): TimeSpan? {
        fun time(minute: Int) = Instant.ofEpochSecond(result.resolveTime(minute, zone))
        val stages = result.orderedStages
        val first = stages.firstOrNull() ?: return null
        val end = result.mainSleepEndFixed.takeIf { it > first.start }?.let(::time) ?: time(stages.last().stop + 1)
        return TimeSpan(time(first.start), end).takeIf { it.start < it.end && it.end.epochSecond - it.start.epochSecond <= LongestSleep }
    }

    private fun sleep(result: SleepResult): List<Record> {
        fun time(minute: Int) = Instant.ofEpochSecond(result.resolveTime(minute, zone))
        // A stage's stop is the last minute it covers.
        fun span(start: Int, stop: Int) = TimeSpan(time(start), time(stop + 1)).takeIf { it.start < it.end }
        val stages = result.orderedStages
        val main = mainSpan(result)
        val day = result.day(zone)
        val naps = result.shortSleeps.mapNotNull { span(it.start, it.stop) }.filter { nap -> main == null || !nap.overlaps(main) }
        return listOfNotNull(main?.let { session(it, stages, ::time, "sleep:$day") }) +
            naps.map { session(it, result.shortStages, ::time, "nap:${it.start.epochSecond}") }
    }

    private fun session(span: TimeSpan, stages: List<SleepStage>, time: (Int) -> Instant, id: String): Record {
        val kept = mutableListOf<SleepSessionRecord.Stage>()
        stages.sortedBy { it.start }.forEach { stage ->
            // Stages of one session may not overlap or leave it.
            val start = maxOf(time(stage.start), span.start, kept.lastOrNull()?.endTime ?: span.start)
            val end = minOf(time(stage.stop + 1), span.end)
            if (start < end) kept += SleepSessionRecord.Stage(start, end, stage.type.healthConnectStage)
        }
        return SleepSessionRecord(
            startTime = span.start,
            startZoneOffset = offsetAt(span.start),
            endTime = span.end,
            endZoneOffset = offsetAt(span.end),
            metadata = metadata(id),
            stages = kept,
        )
    }

    /** The readings that are one figure at one moment; null for any other, or one out of its range. */
    private fun reading(record: org.openstrap.protocol.history.HistoryRecord): Record? {
        val time = Instant.ofEpochSecond(record.timestamp)
        val offset = offsetAt(time)
        return when (record) {
            is HrvRmssd -> record.rmssd.takeIf { it in 1..200 }?.let {
                HeartRateVariabilityRmssdRecord(time, offset, it.toDouble(), metadata("hrv:${record.timestamp}"))
            }
            is RestingHeartRate -> record.heartRate.takeIf { it in 30..120 }?.let {
                RestingHeartRateRecord(time, offset, it.toLong(), metadata("resting:${record.timestamp}"))
            }
            is SpO2Reading -> record.spo2.takeIf { record.isPlausible }?.let {
                OxygenSaturationRecord(time, offset, Percentage(it.toDouble()), metadata("spo2:${record.timestamp}"))
            }
            is SleepBreathRate -> record.breathRate.takeIf { it in 4..40 }?.let {
                RespiratoryRateRecord(time, offset, it.toDouble(), metadata("breath:${record.timestamp}"))
            }
            else -> null
        }
    }

    /**
     * A night's skin temperature the way Health Connect keeps it: what is usual for the user, and how far
     * from that the night was.
     */
    fun skinTemperature(night: NightTemperature, baseline: Double): SkinTemperatureRecord = SkinTemperatureRecord(
        startTime = night.span.start,
        startZoneOffset = offsetAt(night.span.start),
        endTime = night.span.end,
        endZoneOffset = offsetAt(night.span.end),
        metadata = metadata(TemperatureId + night.date.toEpochDay()),
        deltas = listOf(SkinTemperatureRecord.Delta(night.span.start, TemperatureDelta.celsius(night.celsius - baseline))),
        baseline = Temperature.celsius(baseline),
        measurementLocation = SkinTemperatureRecord.MEASUREMENT_LOCATION_WRIST,
    )

    private fun metadata(id: String) = Metadata.autoRecorded(
        clientRecordId = StrapClientIdPrefix + id,
        clientRecordVersion = version,
        device = Device(type = Device.TYPE_FITNESS_BAND, manufacturer = "Amazfit", model = "Helio Strap"),
    )

    private fun offsetAt(time: Instant) = zone.rules.getOffset(time)

    private val SleepResult.orderedStages: List<SleepStage>
        get() = mainStages.filter { it.stop >= it.start }.sortedBy { it.start }

    private val ActivitySample.at: Instant get() = Instant.ofEpochSecond(timestamp)

    private companion object {
        const val Minute = 60L
        const val StepsSlot = 15 * Minute
        const val HeartRateSlot = 15 * Minute
        const val LongestSleep = 20 * 60 * Minute
    }
}

private val StrapWorkout.start: Instant get() = Instant.ofEpochSecond(summary.trackId)

/** Pauses count: the heart rate runs through them. Null for a workout with no length. */
private val StrapWorkout.end: Instant?
    get() = (summary.totalTime ?: summary.exerciseTime)?.takeIf { it > 0 }?.let { start.plusSeconds(it.toLong()) }

private val SleepStageType.healthConnectStage: Int
    get() = when (this) {
        SleepStageType.AWAKE -> SleepSessionRecord.STAGE_TYPE_AWAKE
        SleepStageType.DEEP -> SleepSessionRecord.STAGE_TYPE_DEEP
        SleepStageType.REM -> SleepSessionRecord.STAGE_TYPE_REM
        // Zepp shows a stage with a code it does not know as light sleep.
        SleepStageType.LIGHT, SleepStageType.UNKNOWN -> SleepSessionRecord.STAGE_TYPE_LIGHT
    }

/** Zepp's sport ids; one not listed is an "other workout". */
private fun exerciseType(sport: Int): Int = when (sport) {
    1, 11 -> ExerciseSessionRecord.EXERCISE_TYPE_RUNNING
    2 -> ExerciseSessionRecord.EXERCISE_TYPE_RUNNING_TREADMILL
    3, 40, 215 -> ExerciseSessionRecord.EXERCISE_TYPE_WALKING
    4 -> ExerciseSessionRecord.EXERCISE_TYPE_BIKING
    6 -> ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_POOL
    7 -> ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_OPEN_WATER
    8, 143 -> ExerciseSessionRecord.EXERCISE_TYPE_BIKING_STATIONARY
    9 -> ExerciseSessionRecord.EXERCISE_TYPE_ELLIPTICAL
    15, 224, 225 -> ExerciseSessionRecord.EXERCISE_TYPE_HIKING
    23 -> ExerciseSessionRecord.EXERCISE_TYPE_ROWING_MACHINE
    24, 50, 52, 222, 226 -> ExerciseSessionRecord.EXERCISE_TYPE_STRENGTH_TRAINING
    49 -> ExerciseSessionRecord.EXERCISE_TYPE_HIGH_INTENSITY_INTERVAL_TRAINING
    60 -> ExerciseSessionRecord.EXERCISE_TYPE_YOGA
    61 -> ExerciseSessionRecord.EXERCISE_TYPE_PILATES
    else -> ExerciseSessionRecord.EXERCISE_TYPE_OTHER_WORKOUT
}
