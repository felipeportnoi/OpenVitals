package tech.mmarca.openvitals.domain.strap

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.openstrap.protocol.ProtocolTimeoutException
import org.openstrap.protocol.toHex

@OptIn(ExperimentalCoroutinesApi::class)
class StrapLiveHeartRateTest {

    private val sent = mutableListOf<String>()
    private val pushes = MutableSharedFlow<ByteArray>()
    private var openIsAnswered = true

    private val strap = object : StrapMessages {
        override suspend fun send(endpoint: Int, payload: ByteArray) {
            sent += "%04x ".format(endpoint) + payload.toHex()
        }

        override suspend fun request(endpoint: Int, payload: ByteArray, timeoutMs: Long, reply: Int): ByteArray {
            send(endpoint, payload)
            if (endpoint == 0x001D && !openIsAnswered) throw ProtocolTimeoutException("silent")
            return byteArrayOf(reply.toByte(), 1)
        }

        override fun from(endpoint: Int): Flow<ByteArray> = pushes
    }

    @Test fun `the strap is asked to start, kept at it and told to stop, and nothing else`() = runTest {
        val seen = mutableListOf<Int?>()
        val job = launch { StrapLiveHeartRate(strap).stream { seen += it } }
        runCurrent()
        pushes.emit(byteArrayOf(5, 72, 0))
        pushes.emit(byteArrayOf(5, 0, 0))
        advanceTimeBy(10_001)
        job.cancel()
        job.join()

        assertThat(seen).containsExactly(72)
        assertThat(sent).containsExactly("001d 0401", "0048 0301", "001d 0402", "001d 0400", "0048 0300").inOrder()
    }

    @Test fun `an old reading goes, and a strap that only answers the second request still streams`() = runTest {
        openIsAnswered = false
        val seen = mutableListOf<Int?>()
        val job = launch { StrapLiveHeartRate(strap).stream { seen += it } }
        runCurrent()
        pushes.emit(byteArrayOf(5, 72, 0))
        advanceTimeBy(15_001)
        job.cancel()

        assertThat(seen).containsExactly(72, null).inOrder()
    }
}
