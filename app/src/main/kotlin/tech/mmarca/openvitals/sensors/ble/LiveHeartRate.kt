package tech.mmarca.openvitals.sensors.ble

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.takeWhile
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.withContext
import org.openstrap.protocol.services.StepTotals
import tech.mmarca.openvitals.data.repository.BleDeviceRepository
import tech.mmarca.openvitals.data.strap.StrapSettings
import tech.mmarca.openvitals.data.strap.StrapSync
import tech.mmarca.openvitals.data.strap.StrapSyncState
import tech.mmarca.openvitals.domain.model.BleSensorCapability
import tech.mmarca.openvitals.sensors.strap.StrapException
import tech.mmarca.openvitals.sensors.strap.StrapFailure
import tech.mmarca.openvitals.sensors.strap.StrapLiveSource

/** The heart rate as the strap or the saved sensor sends it, for as long as it is collected; null while there is none. */
fun interface LiveHeartRateSource {
    /** [onSteps] hears the strap's count of the day too, when it is read directly, and null when that ends. */
    fun bpm(onSteps: (StepTotals?) -> Unit): Flow<Long?>
}

/**
 * Through a coordinator of its own, so that opening or leaving the home screen never drops a workout's
 * sensors; a workout's own reading comes first. The readings are shown and not stored: the strap keeps
 * them and the next read of its history brings them.
 */
class LiveHeartRate @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val devices: BleDeviceRepository,
    private val workoutSensors: BleSensorCoordinator,
    private val strapSync: StrapSync,
    private val strapSettings: StrapSettings,
    private val strap: StrapLiveSource,
) : LiveHeartRateSource {

    private val sensors by lazy { BleSensorCoordinator(context, devices) }

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun bpm(onSteps: (StepTotals?) -> Unit): Flow<Long?> {
        val workout = workoutSensors.metrics.map { it.heartRateBpm }
        val own = pausedWhile(strapSync.state.map { it is StrapSyncState.Running }, strapOrSensor(onSteps))
        return workout.map { it != null }.distinctUntilChanged()
            .flatMapLatest { recorded -> if (recorded) workout else own }
            .distinctUntilChanged()
    }

    private fun strapOrSensor(onSteps: (StepTotals?) -> Unit): Flow<Long?> = flow {
        val key = withContext(Dispatchers.IO) { if (strapSettings.enabled) strapSettings.key() else null }
        if (key == null) {
            emitAll(sensor())
        } else {
            val live = strap.bpm(key, onBattery = { strapSettings.battery = it }, onSteps = onSteps).onCompletion { onSteps(null) }
            emitAll(strapFirst(live, sensor()))
        }
    }

    private fun sensor(): Flow<Long?> = flow {
        if (BleSensorCapability.HEART_RATE !in devices.resolveCapabilityAssignments()) {
            emit(null)
            return@flow
        }
        sensors.refreshConnections(setOf(BleSensorCapability.HEART_RATE))
        try {
            emitAll(sensors.metrics.map { it.heartRateBpm })
        } finally {
            sensors.disconnectAll()
        }
    }.distinctUntilChanged()
}

/**
 * [live], let go of while [busy]: a strap with a connection open does not answer the scan that the read of
 * its history starts with.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal fun pausedWhile(busy: Flow<Boolean>, live: Flow<Long?>): Flow<Long?> =
    busy.distinctUntilChanged().flatMapLatest { if (it) flowOf(null) else live }

/**
 * The strap read directly, and while it cannot be (Zepp has it, or it is away) the saved [sensor], a strap's
 * broadcast included. The strap is tried again once the sensor has been silent for a while, less and less often;
 * a refused key or a missing grant will not mend itself, so those leave the sensor alone.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal fun strapFirst(strap: Flow<Long?>, sensor: Flow<Long?>): Flow<Long?> = flow {
    var silence = FirstSilence
    while (true) {
        try {
            strap.collect {
                if (it != null) silence = FirstSilence
                emit(it)
            }
        } catch (failure: StrapException) {
            emit(null)
            if (failure.failure == StrapFailure.WRONG_KEY || failure.failure == StrapFailure.NO_BLUETOOTH_PERMISSION) {
                emitAll(sensor)
                return@flow
            }
        }
        val patience = silence
        sensor.distinctUntilChanged()
            .transformLatest {
                emit(Reading(it, silent = false))
                if (it == null) {
                    delay(patience)
                    emit(Reading(null, silent = true))
                }
            }
            .takeWhile { !it.silent }
            .collect { emit(it.bpm) }
        silence = minOf(silence * 2, LongestSilence)
    }
}

private class Reading(val bpm: Long?, val silent: Boolean)

private val FirstSilence = 15.seconds
private val LongestSilence = 2.minutes
