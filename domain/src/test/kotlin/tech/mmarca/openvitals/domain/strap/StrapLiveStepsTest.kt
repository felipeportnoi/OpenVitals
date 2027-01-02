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
    private var refuses = false

    private val strap = object : StrapMessages {
        override suspend fun send(endpoint: Int, payload: ByteArray) {
            sent += "%04x ".format(endpoint) + payload.toHex()
            if (refuses) throw IllegalStateException("refused")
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

    @Test fun `an error about the steps does not reach the heart rate beside them`() = runTest {
        refuses = true
        val job = launch { StrapLiveSteps(strap).stream {} }
        runCurrent()
        assertThat(job.isActive).isTrue()
        job.cancel()
        job.join()
        assertThat(sent).containsExactly("0016 0501", "0016 03", "0016 0500").inOrder()
    }

    private val midnight = Instant.parse("2027-01-01T03:00:00Z")
    private val now = midnight.plusSeconds(10 * 3600)
    private fun LiveStepCount.live(steps: Int, meters: Int?, known: KnownSteps?, at: Instant = now) =
        live(StepTotals(steps, meters, null), known, midnight, at)

    @Test fun `a total the history bears out is shown as it is`() {
        val count = LiveStepCount()
        val known = KnownSteps(6000, now.minusSeconds(600))
        assertThat(count.live(6300, 4500, known)).isEqualTo(6300)
        // Newer records, and none of them steps.
        assertThat(count.live(6301, 4500, known.copy(until = now))).isEqualTo(6301)
        assertThat(LiveStepCount().live(6300, 4500, known = null)).isEqualTo(6300)
    }

    @Test fun `steps walked with the app closed are counted once`() {
        val later = now.plusSeconds(3600)
        // A right total, and one that starts from a wrong number; the history back first, and the strap back first.
        for ((first, meters, known, expected) in listOf(Case(6300, 4500, 6300, 9301), Case(8969, 42, 6300, 9301))) {
            for (historyFirst in listOf(true, false)) {
                val count = LiveStepCount()
                val before = KnownSteps(known, now)
                val after = KnownSteps(known + 3000, later)
                assertThat(count.live(first, meters, before)).isEqualTo(known)
                assertThat(count.resting(before, midnight)).isEqualTo(known)
                if (historyFirst) {
                    assertThat(count.resting(after, midnight)).isEqualTo(known + 3000)
                } else {
                    assertThat(count.live(first + 3000, meters + 2100, before, later)).isEqualTo(known + 3000)
                }
                count.live(first + 3000, meters + 2100, after, later)
                assertThat(count.live(first + 3001, meters + 2101, after, later)).isEqualTo(expected)
            }
        }
    }

    private data class Case(val first: Int, val meters: Int, val known: Long, val expected: Long)

    @Test fun `a total that starts from a wrong number counts on from the history`() {
        val known = KnownSteps(50, now.minusSeconds(600))
        // Too many steps for the distance, and too many since the history though the distance allows them.
        for (meters in listOf(42, 7000)) {
            val count = LiveStepCount()
            assertThat(count.live(8969, meters, known)).isEqualTo(50)
            assertThat(count.live(8979, meters + 8, known)).isEqualTo(60)
            // Newer records, and none of them steps: the ten stay.
            assertThat(count.live(8979, meters + 8, known.copy(until = now))).isEqualTo(60)
            assertThat(count.live(8980, meters + 9, KnownSteps(60, now))).isEqualTo(61)
        }
        val unknown = LiveStepCount()
        assertThat(unknown.live(8969, 42, known = null)).isNull()
        assertThat(unknown.live(8970, 43, known)).isEqualTo(50)
    }

    @Test fun `a history ahead of the strap is not taken back, and a new day starts over`() {
        val count = LiveStepCount()
        val known = KnownSteps(7000, now)
        assertThat(count.live(6300, 4500, known)).isEqualTo(7000)
        assertThat(count.live(6400, 4600, known)).isEqualTo(7100)
        val tomorrow = midnight.plusSeconds(86_400)
        assertThat(count.resting(null, tomorrow)).isNull()
        assertThat(count.live(StepTotals(3, 2, 0), null, tomorrow, tomorrow.plusSeconds(60))).isEqualTo(3)
    }
}
