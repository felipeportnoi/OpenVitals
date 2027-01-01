package tech.mmarca.openvitals.features.today

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class NightLineTest {

    @Test
    fun `nights are evenly spaced between the lowest and the highest`() {
        val line = nightLine(listOf(50.0, 60.0, 40.0))

        assertThat(line.map { it.x }).containsExactly(0f, 0.5f, 1f).inOrder()
        assertThat(line.map { it.y }.toFloatArray()).usingTolerance(1e-4).containsExactly(floatArrayOf(0.5f, 0.9f, 0.1f)).inOrder()
    }

    @Test
    fun `one night, or nights all the same, sit in the middle`() {
        assertThat(nightLine(listOf(52.0))).containsExactly(LinePoint(0.5f, 0.5f))
        assertThat(nightLine(listOf(52.0, 52.0)).map { it.y }).containsExactly(0.5f, 0.5f)
    }
}
