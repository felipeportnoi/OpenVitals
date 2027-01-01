package tech.mmarca.openvitals.sensors.ble

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Test
import tech.mmarca.openvitals.sensors.strap.StrapException
import tech.mmarca.openvitals.sensors.strap.StrapFailure

@OptIn(ExperimentalCoroutinesApi::class)
class LiveHeartRateTest {

    @Test
    fun `the sensor is let go of while the strap's history is read, and taken up again after`() = runTest {
        var open = 0
        val live = flow<Long?> {
            open++
            try {
                emit(70)
                awaitCancellation()
            } finally {
                open--
            }
        }
        val reading = MutableStateFlow(false)
        val seen = mutableListOf<Long?>()
        val collecting = launch(UnconfinedTestDispatcher(testScheduler)) { pausedWhile(reading, live).toList(seen) }
        assertThat(open).isEqualTo(1)

        reading.value = true
        testScheduler.runCurrent()
        assertThat(open).isEqualTo(0)

        reading.value = false
        testScheduler.runCurrent()
        assertThat(open).isEqualTo(1)
        assertThat(seen).containsExactly(70L, null, 70L).inOrder()

        collecting.cancel()
        testScheduler.runCurrent()
        assertThat(open).isEqualTo(0)
    }

    @Test
    fun `while Zepp has the strap its broadcast stands in, and its silence has the strap asked again`() = runTest {
        var tries = 0
        val strap = flow<Long?> {
            if (++tries == 1) throw StrapException(StrapFailure.NOT_FOUND)
            emit(80)
            awaitCancellation()
        }
        val broadcast = MutableStateFlow<Long?>(70)
        val seen = mutableListOf<Long?>()
        val collecting = launch { strapFirst(strap, broadcast).toList(seen) }
        testScheduler.advanceTimeBy(600_000)
        assertThat(tries).isEqualTo(1)

        broadcast.value = null
        testScheduler.advanceTimeBy(15_001)
        assertThat(seen).containsExactly(null, 70L, null, 80L).inOrder()
        collecting.cancel()
    }

    @Test
    fun `a refused key is not tried again`() = runTest {
        var tries = 0
        val strap = flow<Long?> {
            tries++
            throw StrapException(StrapFailure.WRONG_KEY)
        }
        val collecting = launch { strapFirst(strap, MutableStateFlow(null)).collect {} }
        testScheduler.advanceTimeBy(600_000)
        assertThat(tries).isEqualTo(1)
        collecting.cancel()
    }
}
