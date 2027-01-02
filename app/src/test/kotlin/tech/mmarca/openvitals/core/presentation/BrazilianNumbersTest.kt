package tech.mmarca.openvitals.core.presentation

import com.google.common.truth.Truth.assertThat
import java.util.Locale
import org.junit.After
import org.junit.Before
import org.junit.Test
import tech.mmarca.openvitals.domain.preferences.UnitSystem
import tech.mmarca.openvitals.features.stats.effectText
import tech.mmarca.openvitals.features.today.formatStrain
import tech.mmarca.openvitals.features.trends.formatChartHours

/** On a phone in Brazilian Portuguese: a comma for decimals and a point for thousands. */
class BrazilianNumbersTest {
    private val before = Locale.getDefault()
    private val formatter = UnitFormatter(unitSystemProvider = { UnitSystem.METRIC })

    @Before fun setUp() = Locale.setDefault(Locale.forLanguageTag("pt-BR"))

    @After fun tearDown() = Locale.setDefault(before)

    @Test fun `figures follow the phone's language`() {
        assertThat(formatter.count(6200L)).isEqualTo("6.200")
        assertThat(formatter.distance(4200.0).value).isEqualTo("4,2")
        assertThat(formatter.hydration(1.5).value).isEqualTo("1,50")
        assertThat(formatStrain(9.4)).isEqualTo("9,4")
        assertThat(effectText(3.2)).isEqualTo("3,2")
        assertThat(formatChartHours(7.5)).isEqualTo("7,5")
    }
}
