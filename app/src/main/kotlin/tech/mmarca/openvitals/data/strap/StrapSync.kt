package tech.mmarca.openvitals.data.strap

import android.content.Context
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.records.HeartRateVariabilityRmssdRecord
import androidx.health.connect.client.records.OxygenSaturationRecord
import androidx.health.connect.client.records.Record
import androidx.health.connect.client.records.RespiratoryRateRecord
import androidx.health.connect.client.records.RestingHeartRateRecord
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.StepsRecord
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.reflect.KClass
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withTimeoutOrNull
import org.openstrap.protocol.history.HistoryDataType
import tech.mmarca.openvitals.data.local.strap.StrapDetailDao
import tech.mmarca.openvitals.data.local.strap.StrapNightTemperatureDao
import tech.mmarca.openvitals.data.local.strap.StrapStressDao
import tech.mmarca.openvitals.data.mirror.codec.MirrorRecordType
import tech.mmarca.openvitals.data.mirror.db.MirrorOriginSpan
import tech.mmarca.openvitals.data.mirror.db.MirrorRecordDao
import tech.mmarca.openvitals.data.mirror.read.ZeppPackage
import tech.mmarca.openvitals.data.repository.AppleHealthImportRepository
import tech.mmarca.openvitals.domain.strap.StrapClientIdPrefix
import tech.mmarca.openvitals.domain.strap.StrapReadings
import tech.mmarca.openvitals.domain.strap.StrapRecordTypes
import tech.mmarca.openvitals.domain.strap.StrapRecords
import tech.mmarca.openvitals.domain.strap.TimeSpan
import tech.mmarca.openvitals.domain.strap.ZeppCoverage
import tech.mmarca.openvitals.healthconnect.HealthConnectManager
import tech.mmarca.openvitals.sensors.ble.BleSensorCoordinator
import tech.mmarca.openvitals.sensors.strap.StrapException
import tech.mmarca.openvitals.sensors.strap.StrapFailure
import tech.mmarca.openvitals.sensors.strap.StrapSource
import tech.mmarca.openvitals.sensors.strap.StrapStep

sealed interface StrapSyncState {
    data object Idle : StrapSyncState
    data class Running(val step: StrapStep) : StrapSyncState

    /** [partial]: the strap did not answer for some kinds of data, which the next read asks for again. */
    data class Done(val records: Int, val partial: Boolean) : StrapSyncState

    /** [failure] is null when the strap answered and the records could not be saved. */
    data class Failed(val failure: StrapFailure?) : StrapSyncState
    data object NoWritePermission : StrapSyncState
}

/** Reads the strap when asked, and puts what it recorded in Health Connect beside what Zepp wrote. */
@Singleton
class StrapSync internal constructor(
    private val source: StrapSource,
    private val settings: StrapSettings,
    private val mirror: MirrorRecordDao,
    private val ownData: StrapOwnData,
    private val ownPackage: String,
    private val grantedPermissions: suspend () -> Set<String>,
    private val insert: suspend (List<Record>) -> Unit,
    private val delete: suspend (KClass<out Record>, List<String>) -> Unit,
    private val temperatureIsSupported: () -> Boolean,
    /** A workout is taking the strap's heart rate: its connection is not touched unasked. */
    private val workoutHasStrap: () -> Boolean,
    private val now: () -> Instant,
) {
    @Inject
    internal constructor(
        source: StrapSource,
        settings: StrapSettings,
        mirror: MirrorRecordDao,
        stress: StrapStressDao,
        nights: StrapNightTemperatureDao,
        details: StrapDetailDao,
        healthConnect: HealthConnectManager,
        writer: AppleHealthImportRepository,
        workoutSensors: BleSensorCoordinator,
        @ApplicationContext context: Context,
    ) : this(
        source, settings, mirror, StrapOwnData(stress, nights, details, mirror), context.packageName, healthConnect::grantedPermissions,
        writer::insertImportedRecords, writer::deleteImportedRecordsByClientIds, healthConnect::isSkinTemperatureAvailable,
        { workoutSensors.metrics.value.heartRateBpm != null }, Instant::now,
    )

    /** What a read writes; asked for on the strap's settings screen. */
    val writePermissions: Set<String> = StrapRecordTypes.map(HealthPermission::getWritePermission).toSet()

    /** The grant to write skin temperature, when this phone has such a record and the grant is missing. The rest is read without it. */
    suspend fun missingTemperaturePermission(): Set<String> =
        if (temperatureIsSupported() && TemperatureWritePermission !in grantedPermissions()) setOf(TemperatureWritePermission) else emptySet()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val lock = Mutex()

    /** Reads in a row that the strap did not answer. */
    @Volatile private var failures = 0
    private val _state = MutableStateFlow<StrapSyncState>(StrapSyncState.Idle)
    val state: StateFlow<StrapSyncState> = _state.asStateFlow()

    /** One read, when the direct reading is on; a second ask while one runs is left out. Goes on if the caller leaves. */
    suspend fun readIfEnabled(): StrapSyncState {
        if (settings.enabled) scope.async { read(asked = true) }.await()
        return state.value
    }

    /**
     * Whether a read nobody asked for may start: the app was just [opened], or has been open for a while. A strap
     * that did not answer is tried again sooner, but only on opening and each time a little later.
     */
    fun isDue(opened: Boolean): Boolean {
        if (!settings.enabled || state.value is StrapSyncState.Running || workoutHasStrap()) return false
        val age = Duration.between(settings.lastTry ?: return true, now())
        val wait = when {
            !opened -> WhileOpen
            failures > 0 -> minOf(AfterFailure.multipliedBy(1L shl minOf(failures - 1, 3)), WhileOpen)
            else -> AfterOpening
        }
        return age.isNegative || age >= wait
    }

    /** [readIfEnabled] without anyone having asked: leaves a strap Zepp is connected to alone, and spares it the long types. */
    suspend fun readUnasked(): StrapSyncState {
        if (settings.enabled) scope.async { read(asked = false) }.await()
        return state.value
    }

    private suspend fun read(asked: Boolean) {
        if (!lock.tryLock()) return
        try {
            settings.lastTry = now()
            _state.value = StrapSyncState.Running(StrapStep.Searching)
            _state.value = withTimeoutOrNull(LongestRead.toMillis()) { readAndSave(asked) } ?: StrapSyncState.Failed(StrapFailure.LINK_LOST)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: StrapException) {
            _state.value = StrapSyncState.Failed(failure.failure)
        } catch (_: Exception) {
            _state.value = StrapSyncState.Failed(null)
        } finally {
            failures = if (state.value is StrapSyncState.Failed) failures + 1 else 0
            lock.unlock()
        }
    }

    private suspend fun readAndSave(asked: Boolean): StrapSyncState {
        val key = settings.key() ?: return StrapSyncState.Failed(StrapFailure.WRONG_KEY)
        val granted = grantedPermissions()
        // All of them: a type read and not saved would be passed over by the next read.
        if (!granted.containsAll(writePermissions)) return StrapSyncState.NoWritePermission
        val readings = source.read(key, skip = if (asked) emptySet() else recentlyRead(), sharing = asked, ::startOf) { _state.value = StrapSyncState.Running(it) }
        settings.battery = readings.battery ?: settings.battery
        settings.announced = readings.announced ?: settings.announced
        val zone = ZoneId.systemDefault()
        val mapping = StrapRecords(zone, version = now().epochSecond)
        val records = mapping.of(readings.withoutWorkoutsBefore(settings.nextStart(HistoryDataType.SPORT_SUMMARY)))
        val since = minOf(now().minus(FirstRead), records.minOfOrNull { it.span.start } ?: now()).minus(Duration.ofDays(1))
        val zepp = zeppCoverage(since)
        val fresh = records.filterNot { zepp.covers(it::class, it.span) }
        fresh.chunked(InsertBatch).forEach { insert(it) }
        removeCovered(zepp, since)
        ownData.save(readings, zone)
        // A night is not known without its sleep: its minutes are asked for again with it.
        val lacksNights = HistoryDataType.SLEEP_RESULT in readings.failed
        settings.setNextStarts(if (lacksNights) readings.nextStart - HistoryDataType.BODY_TEMPERATURE_ALL_DAY else readings.nextStart)
        if (HistoryDataType.SPORT_SUMMARY in readings.nextStart) settings.hasWorkoutEffects = true
        if (temperatureIsSupported() && TemperatureWritePermission in granted) {
            ownData.recordNights(mapping, now().atZone(zone).toLocalDate(), insert, delete)
        }
        records.maxOfOrNull { it.span.end }?.let { settings.latestRecord = maxOf(it, settings.latestRecord ?: it) }
        return StrapSyncState.Done(fresh.size, partial = readings.failed.isNotEmpty())
    }

    /** A day of temperatures is most of what a read brings, and only a night's end makes them news. */
    private fun recentlyRead(): Set<HistoryDataType> {
        val temperature = settings.nextStart(HistoryDataType.BODY_TEMPERATURE_ALL_DAY) ?: return emptySet()
        val age = Duration.between(Instant.ofEpochSecond(temperature), now())
        return if (!age.isNegative && age < TemperatureLifetime) setOf(HistoryDataType.BODY_TEMPERATURE_ALL_DAY) else emptySet()
    }

    private fun startOf(type: HistoryDataType): Long {
        // The first temperatures go back as far as any first read, and say nothing without the sleep of their nights.
        if (type == HistoryDataType.SLEEP_RESULT && settings.nextStart(HistoryDataType.BODY_TEMPERATURE_ALL_DAY) == null) {
            return now().minus(FirstRead).epochSecond
        }
        // Once more for what the strap says of them; those already saved are not saved again.
        if (type == HistoryDataType.SPORT_SUMMARY && !settings.hasWorkoutEffects) return now().minus(FirstRead).epochSecond
        val stored = settings.nextStart(type) ?: return now().minus(FirstRead).epochSecond
        return when (type) {
            // The hour the last read stopped in, whole: its records are written again with what came since.
            HistoryDataType.ACTIVITY -> stored - stored % SecondsPerHour
            // The strap rewrites a night as it learns more of it.
            HistoryDataType.SLEEP_RESULT, HistoryDataType.RESTING_HEART_RATE -> stored - SecondsPerDay
            // The day's score grows until the day ends.
            HistoryDataType.PAI -> stored - SecondsPerDay
            // Whole nights only.
            HistoryDataType.BODY_TEMPERATURE_ALL_DAY -> stored - SecondsPerDay
            else -> stored
        }
    }

    private suspend fun zeppCoverage(since: Instant) = ZeppCoverage(
        spans = StrapRecordTypes.associateWith { type -> spansOf(type, ZeppPackage, since).map { it.span } },
        zone = ZoneId.systemDefault(),
    )

    /** Zepp caught up with something the strap gave first: its copy stays and the strap's goes. */
    private suspend fun removeCovered(zepp: ZeppCoverage, since: Instant) {
        for (type in StrapRecordTypes) {
            val covered = spansOf(type, ownPackage, since).filter { own ->
                own.clientRecordId?.startsWith(StrapClientIdPrefix) == true && zepp.covers(type, own.span)
            }
            if (covered.isNotEmpty()) delete(type, covered.mapNotNull { it.clientRecordId })
        }
    }

    private suspend fun spansOf(type: KClass<out Record>, origin: String, since: Instant): List<MirrorOriginSpan> =
        mirror.spansOfOrigin(mirrorTypes.getValue(type).code, origin, since.toEpochMilli())

    private companion object {
        /** How far back the first read goes. */
        val FirstRead: Duration = Duration.ofDays(7)
        val LongestRead: Duration = Duration.ofMinutes(10)
        val AfterOpening: Duration = Duration.ofMinutes(5)
        val AfterFailure: Duration = Duration.ofMinutes(2)
        val WhileOpen: Duration = Duration.ofMinutes(15)
        val TemperatureLifetime: Duration = Duration.ofHours(3)
        const val InsertBatch = 300
        const val SecondsPerHour = 3_600L
        const val SecondsPerDay = 86_400L

        val mirrorTypes: Map<KClass<out Record>, MirrorRecordType> = mapOf(
            StepsRecord::class to MirrorRecordType.Steps,
            HeartRateRecord::class to MirrorRecordType.HeartRate,
            SleepSessionRecord::class to MirrorRecordType.SleepSession,
            ExerciseSessionRecord::class to MirrorRecordType.ExerciseSession,
            HeartRateVariabilityRmssdRecord::class to MirrorRecordType.HeartRateVariabilityRmssd,
            RestingHeartRateRecord::class to MirrorRecordType.RestingHeartRate,
            OxygenSaturationRecord::class to MirrorRecordType.OxygenSaturation,
            RespiratoryRateRecord::class to MirrorRecordType.RespiratoryRate,
        )
    }
}

/** Without the workouts an earlier read already saved. */
private fun StrapReadings.withoutWorkoutsBefore(cursor: Long?): StrapReadings =
    if (cursor == null) this else StrapReadings(records, workouts.filter { it.summary.trackId >= cursor }, nextStart, failed)

private val MirrorOriginSpan.span: TimeSpan
    get() = TimeSpan(Instant.ofEpochMilli(startMillis), Instant.ofEpochMilli(endMillis))

private val Record.span: TimeSpan
    get() = when (this) {
        is StepsRecord -> TimeSpan(startTime, endTime)
        is HeartRateRecord -> TimeSpan(startTime, endTime)
        is SleepSessionRecord -> TimeSpan(startTime, endTime)
        is ExerciseSessionRecord -> TimeSpan(startTime, endTime)
        is HeartRateVariabilityRmssdRecord -> TimeSpan(time, time)
        is RestingHeartRateRecord -> TimeSpan(time, time)
        is OxygenSaturationRecord -> TimeSpan(time, time)
        is RespiratoryRateRecord -> TimeSpan(time, time)
        else -> error("Not a record the strap gives")
    }
