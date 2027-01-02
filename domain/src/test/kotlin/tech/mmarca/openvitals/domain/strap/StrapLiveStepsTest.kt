package tech.mmarca.openvitals.domain.strap

import com.google.common.truth.Truth.assertThat
import java.time.Instant
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.openstrap.protocol.ProtocolTimeoutException
import org.openstrap.protocol.hexToBytes
import org.openstrap.protocol.services.StepTotals
import org.openstrap.protocol.toHex

@OptIn(ExperimentalCoroutinesApi::class)
class StrapLiveStepsTest {

    private val sent = mutableListOf<String>()
    private val pushes = MutableSharedFlow<ByteArray>()
    private var isAnswered = true

    private val strap = object : StrapMessages {
        override suspend fun send(endpoint: Int, payload: ByteArray) {
            sent += "%04x ".format(endpoint) + payload.toHex()
        }

        override suspend fun request(endpoint: Int, payload: ByteArray, timeoutMs: Long, reply: Int): ByteArray {
            send(endpoint, payload)
            if (!isAnswered) throw ProtocolTimeoutException("silent")
            return byteArrayOf(reply.toByte(), 1)
        }

        override fun from(endpoint: Int): Flow<ByteArray> = pushes
    }

    @Test fun `the strap is asked to tell its steps, once for the total and to stop, and nothing else`() = runTest {
        for (answers in listOf(true, false)) {
            isAnswered = answers
            sent.clear()
            val seen = mutableListOf<StepTotals>()
            val job = launch { StrapLiveSteps(strap).stream { seen += it } }
            runCurrent()
            pushes.emit("04010cd2040000840300002d000000".hexToBytes())
            pushes.emit("0601".hexToBytes())
            pushes.emit("070cd3040000840300002d000000".hexToBytes())
            pushes.emit("070cffffffff840300002d000000".hexToBytes())
            job.cancel()
            job.join()

            assertThat(seen).containsExactly(StepTotals(1234, 900, 45), StepTotals(1235, 900, 45)).inOrder()
            assertThat(sent).containsExactly("0016 0501", "0016 03", "0016 0500").inOrder()
        }
    }

    private val midnight = Instant.parse("2027-01-01T03:00:00Z")
    private val now = midnight.plusSeconds(10 * 3600)
    private fun LiveStepCount.of(steps: Int, meters: Int?, known: KnownSteps?) = of(StepTotals(steps, meters, null), known, midnight, now)

    @Test fun `a total the history bears out is shown as it is`() {
        val count = LiveStepCount()
        val known = KnownSteps(6000, now.minusSeconds(600))
        assertThat(count.of(6300, 4500, known)).isEqualTo(6300)
        assertThat(count.of(6301, 4500, known)).isEqualTo(6301)
        assertThat(LiveStepCount().of(6300, 4500, known = null)).isEqualTo(6300)
    }

    @Test fun `a total that starts from a wrong number counts on from the history`() {
        val known = KnownSteps(50, now.minusSeconds(600))
        // Too many steps for the distance, and too many since the history though the distance allows them.
        for (meters in listOf(42, 7000)) {
            val count = LiveStepCount()
            assertThat(count.of(8969, meters, known)).isEqualTo(50)
            assertThat(count.of(8979, meters + 8, known)).isEqualTo(60)
            // The next read of the history has those ten.
            val later = KnownSteps(60, now)
            assertThat(count.of(8979, meters + 8, later)).isEqualTo(60)
            assertThat(count.of(8980, meters + 9, later)).isEqualTo(61)
        }
        assertThat(LiveStepCount().of(8969, 42, known = null)).isNull()
    }

    @Test fun `a history ahead of the strap is not taken back`() {
        val count = LiveStepCount()
        val known = KnownSteps(7000, now)
        assertThat(count.of(6300, 4500, known)).isEqualTo(7000)
        assertThat(count.of(7100, 5100, known)).isEqualTo(7800)
        // Midnight: the strap starts over.
        assertThat(count.of(3, 2, known = null)).isEqualTo(3)
    }
}
