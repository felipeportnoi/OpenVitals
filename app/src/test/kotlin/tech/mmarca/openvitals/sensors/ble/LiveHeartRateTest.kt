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
}
