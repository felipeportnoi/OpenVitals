package tech.mmarca.openvitals.features.today

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class NormalBandTest {
    @Test
    fun `a value falls on its share of the scale, and past an end stays at it`() {
        val scale = 0.0..21.0

        assertThat(scale.shareOf(10.5)).isEqualTo(0.5f)
        assertThat(scale.shareOf(-3.0)).isEqualTo(0f)
        assertThat(scale.shareOf(30.0)).isEqualTo(1f)
    }

    @Test
    fun `a scale around the usual range leaves room and holds a value far outside it`() {
        val usual = 40.0..60.0

        val near = scaleAround(usual, 50.0)
        assertThat(near.start).isLessThan(40.0)
        assertThat(near.endInclusive).isGreaterThan(60.0)
        assertThat(scaleAround(usual, 120.0).endInclusive).isEqualTo(120.0)
        assertThat(scaleAround(5.0..20.0, 1.0).start).isEqualTo(0.0)
    }

    @Test
    fun `a scale has a width with nothing to draw it from`() {
        listOf(scaleAround(null, null), scaleAround(null, 50.0), scaleAround(50.0..50.0, 50.0)).forEach { scale ->
            assertThat(scale.endInclusive).isGreaterThan(scale.start)
        }
    }
}
