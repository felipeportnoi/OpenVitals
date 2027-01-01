package tech.mmarca.openvitals.sensors.ble

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import tech.mmarca.openvitals.data.repository.BleDeviceRepository
import tech.mmarca.openvitals.data.strap.StrapSync
import tech.mmarca.openvitals.data.strap.StrapSyncState
import tech.mmarca.openvitals.domain.model.BleSensorCapability

/** The heart rate as the saved sensor sends it, for as long as it is collected; null while there is none. */
fun interface LiveHeartRateSource {
    fun bpm(): Flow<Long?>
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
) : LiveHeartRateSource {

    private val sensors by lazy { BleSensorCoordinator(context, devices) }

    override fun bpm(): Flow<Long?> = pausedWhile(strapSync.state.map { it is StrapSyncState.Running }, connected())

    private fun connected(): Flow<Long?> = flow {
        if (BleSensorCapability.HEART_RATE !in devices.resolveCapabilityAssignments()) {
            emit(null)
            return@flow
        }
        sensors.refreshConnections(setOf(BleSensorCapability.HEART_RATE))
        try {
            emitAll(combine(workoutSensors.metrics, sensors.metrics) { workout, own -> workout.heartRateBpm ?: own.heartRateBpm })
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
