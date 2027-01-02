package tech.mmarca.openvitals.sensors.strap

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.Instant
import java.time.ZoneId
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.openstrap.protocol.ChannelSession
import org.openstrap.protocol.ProtocolException
import org.openstrap.protocol.ProtocolTimeoutException
import org.openstrap.protocol.StrapLink
import org.openstrap.protocol.auth.AuthException
import org.openstrap.protocol.history.FetchCodec
import org.openstrap.protocol.history.GdspClient
import org.openstrap.protocol.history.GdspMessage
import org.openstrap.protocol.history.HistoryDataType
import org.openstrap.protocol.services.BatteryInfo
import org.openstrap.protocol.services.ConnectCodec
import org.openstrap.protocol.services.Endpoints
import org.openstrap.protocol.services.StepTotals
import org.openstrap.protocol.u16
import org.openstrap.protocol.u8
import tech.mmarca.openvitals.domain.strap.StrapBattery
import tech.mmarca.openvitals.domain.strap.StrapHistoryReader
import tech.mmarca.openvitals.domain.strap.StrapLiveHeartRate
import tech.mmarca.openvitals.domain.strap.StrapLiveSteps
import tech.mmarca.openvitals.domain.strap.StrapMessages
import tech.mmarca.openvitals.domain.strap.StrapReadings
import tech.mmarca.openvitals.sensors.ble.hasBluetoothConnectPermission
import tech.mmarca.openvitals.sensors.ble.hasBluetoothScanPermission

/** Why a read of the strap gave nothing. */
enum class StrapFailure { NO_BLUETOOTH_PERMISSION, BLUETOOTH_OFF, NOT_FOUND, WRONG_KEY, LINK_LOST }

class StrapException(val failure: StrapFailure) : Exception(failure.name)

/** How far a read is. */
sealed interface StrapStep {
    data object Searching : StrapStep
    data object Connecting : StrapStep
    data class Reading(val type: HistoryDataType) : StrapStep
}

/** The strap over Bluetooth. An interface so that what is done with a read is tested without a radio. */
interface StrapSource {
    /**
     * Connects, reads and lets go. Throws [StrapException]. [skip] is not asked for; without [sharing], a strap
     * another app is connected to counts as not found.
     */
    suspend fun read(
        key: ByteArray,
        skip: Set<HistoryDataType>,
        sharing: Boolean,
        since: (HistoryDataType) -> Long,
        onStep: (StrapStep) -> Unit,
    ): StrapReadings
}

/** The heart rate straight from the strap, for as long as it is collected. Fails with [StrapException] alone. */
fun interface StrapLiveSource {
    /**
     * [onBattery] hears of the battery when the strap says so by itself; it is not asked. [onSteps] hears the
     * day's steps, distance and calories at each change, for as long as the heart rate is collected.
     */
    fun bpm(key: ByteArray, onBattery: (StrapBattery) -> Unit, onSteps: (StepTotals) -> Unit): Flow<Long?>
}

/**
 * One connection to the Helio Strap: found by its name, opened with its key, asked for its history and
 * closed. No command here changes the strap. Nothing is logged: the packets hold the user's health and
 * what the key is proved with.
 */
class StrapConnection @Inject constructor(@param:ApplicationContext private val context: Context) : StrapSource, StrapLiveSource {

    override suspend fun read(
        key: ByteArray,
        skip: Set<HistoryDataType>,
        sharing: Boolean,
        since: (HistoryDataType) -> Long,
        onStep: (StrapStep) -> Unit,
    ): StrapReadings {
        onStep(StrapStep.Searching)
        val gatt = StrapGatt(context, find(sharing))
        return gatt.closing {
            onStep(StrapStep.Connecting)
            readHistory(key, skip, since, onStep)
        }
    }

    override fun bpm(key: ByteArray, onBattery: (StrapBattery) -> Unit, onSteps: (StepTotals) -> Unit): Flow<Long?> = channelFlow {
        StrapGatt(context, find(sharing = false)).closing { streamLive(key, onBattery, onSteps) { send(it?.toLong()) } }
    }.catch {
        // An answer nobody foresaw must not take the home screen down.
        throw it as? StrapException ?: StrapException(StrapFailure.LINK_LOST)
    }.flowOn(Dispatchers.Default) // Proving the key is arithmetic the main thread must not wait for.

    /** [use], with the connection let go of after it and every failure of the link told as a [StrapException]. */
    private suspend fun <T> StrapGatt.closing(use: suspend StrapGatt.() -> T): T {
        try {
            return use()
        } catch (_: AuthException) {
            throw StrapException(StrapFailure.WRONG_KEY)
        } catch (_: GattUnusableException) {
            throw StrapException(StrapFailure.NO_BLUETOOTH_PERMISSION)
        } catch (_: GattException) {
            throw StrapException(StrapFailure.LINK_LOST)
        } catch (_: ProtocolException) {
            throw StrapException(StrapFailure.LINK_LOST)
        } catch (_: ProtocolTimeoutException) {
            throw StrapException(StrapFailure.LINK_LOST)
        } finally {
            close()
        }
    }

    private suspend fun StrapGatt.streamLive(
        key: ByteArray,
        onBattery: (StrapBattery) -> Unit,
        onSteps: (StepTotals) -> Unit,
        onBpm: suspend (Int?) -> Unit,
    ) = coroutineScope {
        connect()
        val link = GattStrapLink(this@streamLive)
        enableNotifications(MainService, ChannelControl)
        enableNotifications(MainService, ChannelData)
        val session = ChannelSession(link)
        session.start(this)
        try {
            session.handshake(key)
            if (!session.services.has(Endpoints.HEART_RATE)) throw ProtocolException("No heart rate endpoint")
            link.payloadMtu = session.payloadSize() ?: link.payloadMtu
            launch {
                connected.first { !it }
                throw GattException("Link lost")
            }
            launch {
                session.messagesFor(Endpoints.BATTERY).collect { push -> BatteryInfo.parseChannel(push)?.toStrapBattery()?.let(onBattery) }
            }
            val messages = SessionMessages(session)
            val steps = if (session.services.has(Endpoints.REALTIME_ACTIVITY)) launch { StrapLiveSteps(messages).stream(onSteps) } else null
            try {
                StrapLiveHeartRate(messages).stream(onBpm)
            } finally {
                // Told to stop before the session ends under it.
                withContext(NonCancellable) { steps?.cancelAndJoin() }
            }
        } finally {
            session.stop()
            coroutineContext.cancelChildren()
        }
    }

    private suspend fun StrapGatt.readHistory(
        key: ByteArray,
        skip: Set<HistoryDataType>,
        since: (HistoryDataType) -> Long,
        onStep: (StrapStep) -> Unit,
    ): StrapReadings = coroutineScope {
        connect()
        val link = GattStrapLink(this@readHistory)
        enableNotifications(MainService, ChannelControl)
        enableNotifications(MainService, ChannelData)
        val session = ChannelSession(link)
        session.start(this)
        val control = Channel<GdspMessage>(Channel.UNLIMITED)
        val data = Channel<ByteArray>(Channel.UNLIMITED)
        // Listening before the first question, so that no answer is missed.
        launch(start = CoroutineStart.UNDISPATCHED) {
            session.messagesFor(Endpoints.HISTORY).collect { control.send(FetchCodec.parse(it)) }
        }
        launch(start = CoroutineStart.UNDISPATCHED) {
            notifications.filter { it.characteristic == HistoryData }.collect { data.send(it.value) }
        }
        try {
            session.handshake(key)
            if (!session.services.has(Endpoints.HISTORY)) throw ProtocolException("No history endpoint")
            link.payloadMtu = session.payloadSize() ?: link.payloadMtu
            enableNotifications(MainService, HistoryData)
            val client = GdspClient({ session.send(Endpoints.HISTORY, it) }, control, data)
            val readings = StrapHistoryReader(
                client = client,
                zone = ZoneId.systemDefault(),
                now = { System.currentTimeMillis() / MillisPerSecond },
                onType = {
                    // Each type would otherwise wait out its time limits against a link that is gone.
                    if (!connected.value) throw GattException("Link lost")
                    onStep(StrapStep.Reading(it))
                },
            ).read(skip, since)
            StrapReadings(readings.records, readings.workouts, readings.nextStart, readings.failed, battery(session), readings.announced)
        } finally {
            session.stop()
            coroutineContext.cancelChildren()
        }
    }

    /** How much one packet to the strap may hold; null when it does not say. */
    private suspend fun ChannelSession.payloadSize(): Int? = try {
        request(Endpoints.CONNECT, ConnectCodec.MTU_QUERY, timeoutMs = 5_000) { it.size >= 3 && it.u8(0) == MtuReply }
            .u16(1).takeIf { it in PayloadSizes }
    } catch (_: ProtocolTimeoutException) {
        null
    }

    /** Asked last and briefly: a strap that does not say how full it is still gave its history. */
    private suspend fun StrapGatt.battery(session: ChannelSession): StrapBattery? {
        if (!connected.value || !session.services.has(Endpoints.BATTERY)) return null
        return try {
            try {
                // Zepp asks this first; the answer itself is not needed.
                session.request(Endpoints.BATTERY, BatteryInfo.VERSION, BatteryTimeoutMillis) {
                    it.isNotEmpty() && it.u8(0) == BatteryInfo.VERSION_REPLY
                }
            } catch (_: ProtocolTimeoutException) {
                // A strap that leaves it unanswered may still say how full it is.
            }
            BatteryInfo.parseChannel(session.request(Endpoints.BATTERY, BatteryInfo.GET, BatteryTimeoutMillis) { BatteryInfo.parseChannel(it) != null })
                ?.toStrapBattery()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // Whatever it was, the history is already here.
            null
        }
    }

    /**
     * The first strap that answers a scan, else one the phone is paired with. Without [sharing], not one another
     * app is connected to: a link is the phone's, and a second handshake over it would cut Zepp's short.
     */
    @SuppressLint("MissingPermission")
    private suspend fun find(sharing: Boolean): BluetoothDevice {
        if (!hasBluetoothConnectPermission(context) || !hasBluetoothScanPermission(context)) {
            throw StrapException(StrapFailure.NO_BLUETOOTH_PERMISSION)
        }
        val manager = context.getSystemService(BluetoothManager::class.java)
        val adapter = manager?.adapter
        if (adapter?.isEnabled != true) throw StrapException(StrapFailure.BLUETOOTH_OFF)
        return withTimeoutOrNull(ScanMillis) { scan().first() }
            ?: adapter.bondedDevices.orEmpty().firstOrNull {
                isStrap(it.name) && (sharing || manager.getConnectionState(it, BluetoothProfile.GATT) != BluetoothProfile.STATE_CONNECTED)
            }
            ?: throw StrapException(StrapFailure.NOT_FOUND)
    }

    @SuppressLint("MissingPermission")
    private fun scan(): Flow<BluetoothDevice> = callbackFlow {
        val scanner = context.getSystemService(BluetoothManager::class.java)?.adapter?.bluetoothLeScanner
            ?: throw StrapException(StrapFailure.BLUETOOTH_OFF)
        val callback = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                if (isStrap(result.scanRecord?.deviceName ?: result.device.name)) trySend(result.device)
            }

            override fun onScanFailed(errorCode: Int) {
                close(StrapException(StrapFailure.NOT_FOUND))
            }
        }
        scanner.startScan(null, ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build(), callback)
        awaitClose { runCatching { scanner.stopScan(callback) } }
    }

    private fun isStrap(name: String?) = name != null && StrapNames.any(name::startsWith)

    private companion object {
        /** Its name, and the one its maker uses inside. */
        val StrapNames = listOf("Amazfit Helio Strap", "Helio Strap", "Stuttgart")
        const val ScanMillis = 15_000L
        const val MillisPerSecond = 1_000L
        const val BatteryTimeoutMillis = 3_000L
        const val MtuReply = 0x02
        val PayloadSizes = 20..244
    }
}

private val MainService: UUID = UUID.fromString("0000fee0-0000-1000-8000-00805f9b34fb")
private val HistoryData = huami(0x0005)
private val ChannelControl = huami(0x0016)
private val ChannelData = huami(0x0017)

private fun huami(id: Int): UUID = UUID.fromString("0000%04x-0000-3512-2118-0009af100700".format(id))

private fun BatteryInfo.toStrapBattery(): StrapBattery? =
    if (level in 0..100) StrapBattery(level, isCharging = charging == true, at = Instant.now()) else null

/** [ChannelSession] as the live heart rate sees it. */
private class SessionMessages(private val session: ChannelSession) : StrapMessages {
    override suspend fun send(endpoint: Int, payload: ByteArray) = session.send(endpoint, payload)

    override suspend fun request(endpoint: Int, payload: ByteArray, timeoutMs: Long, reply: Int): ByteArray =
        session.request(endpoint, payload, timeoutMs) { it.isNotEmpty() && it.u8(0) == reply }

    override fun from(endpoint: Int): Flow<ByteArray> = session.messagesFor(endpoint)
}

/** [StrapGatt] as the protocol sees it. */
private class GattStrapLink(private val gatt: StrapGatt) : StrapLink {
    override var payloadMtu: Int = 20

    override suspend fun writeControl(data: ByteArray) = gatt.write(MainService, ChannelControl, data)

    override suspend fun writeData(data: ByteArray) = gatt.write(MainService, ChannelData, data)

    override val controlNotifications: Flow<ByteArray> = from(ChannelControl)
    override val dataNotifications: Flow<ByteArray> = from(ChannelData)

    private fun from(characteristic: UUID) = gatt.notifications.filter { it.characteristic == characteristic }.map { it.value }
}
