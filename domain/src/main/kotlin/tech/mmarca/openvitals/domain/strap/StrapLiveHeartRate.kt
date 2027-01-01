package tech.mmarca.openvitals.domain.strap

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.openstrap.protocol.ProtocolTimeoutException
import org.openstrap.protocol.services.Endpoints
import org.openstrap.protocol.services.LiveHeartRate

/** What the live heart rate needs of an open, proved connection. */
interface StrapMessages {
    suspend fun send(endpoint: Int, payload: ByteArray)

    /** Waits for the answer that starts with [reply]; throws [ProtocolTimeoutException] without one. */
    suspend fun request(endpoint: Int, payload: ByteArray, timeoutMs: Long, reply: Int): ByteArray
    fun from(endpoint: Int): Flow<ByteArray>
}

/**
 * The heart rate as the strap measures it, asked for the way Zepp does when its heart rate screen is open. The
 * strap measures without a pause while this runs and is told to stop when it ends; no setting of it changes.
 */
class StrapLiveHeartRate(private val messages: StrapMessages) {

    /** Runs until cancelled. [onBpm] gets null when no reading came for a while. */
    suspend fun stream(onBpm: suspend (Int?) -> Unit): Unit = coroutineScope {
        // Listening before asking, so that the first reading is not missed.
        launch(start = CoroutineStart.UNDISPATCHED) {
            messages.from(Endpoints.HEART_RATE).mapNotNull(LiveHeartRate::parsePush).collectLatest {
                onBpm(it)
                delay(StaleMillis)
                onBpm(null)
            }
        }
        try {
            try {
                messages.request(Endpoints.OPEN_APP, LiveHeartRate.OPEN, OpenTimeoutMillis, LiveHeartRate.OPEN_REPLY)
            } catch (_: ProtocolTimeoutException) {
                // The strap sends on the next request alone too.
            }
            messages.request(Endpoints.HEART_RATE, LiveHeartRate.SUBSCRIBE, SubscribeTimeoutMillis, LiveHeartRate.SUBSCRIBE_REPLY)
            while (true) {
                delay(LiveHeartRate.KEEP_ALIVE_MS)
                messages.send(Endpoints.OPEN_APP, LiveHeartRate.KEEP_ALIVE)
            }
        } finally {
            withContext(NonCancellable) { withTimeoutOrNull(StopTimeoutMillis) { stop() } }
        }
    }

    private suspend fun stop() {
        for ((endpoint, payload) in listOf(Endpoints.OPEN_APP to LiveHeartRate.CLOSE, Endpoints.HEART_RATE to LiveHeartRate.UNSUBSCRIBE)) {
            try {
                messages.send(endpoint, payload)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // The link is gone, and the stream with it.
                return
            }
        }
    }

    private companion object {
        const val StaleMillis = 15_000L
        const val OpenTimeoutMillis = 5_000L
        const val SubscribeTimeoutMillis = 5_000L
        const val StopTimeoutMillis = 3_000L
    }
}
