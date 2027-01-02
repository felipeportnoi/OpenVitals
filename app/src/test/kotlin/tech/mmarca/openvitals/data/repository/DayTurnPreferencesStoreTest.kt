package tech.mmarca.openvitals.data.repository

import com.google.common.truth.Truth.assertThat
import org.junit.After
import org.junit.Test
import tech.mmarca.openvitals.core.period.DayTurn
import tech.mmarca.openvitals.core.period.PersonalDays
import tech.mmarca.openvitals.util.FakeSharedPreferences

class DayTurnPreferencesStoreTest {

    private val prefs = FakeSharedPreferences()

    @After fun forgetTheDays() = PersonalDays.update(PersonalDays())

    @Test
    fun `the day turns with the sleep until the user says otherwise, and the choice survives a restart`() {
        val store = DayTurnPreferencesStore(prefs)
        assertThat(store.chosen()).isEqualTo(DayTurn.WHEN_I_SLEEP)

        store.setDayTurn(DayTurn.AT_MIDNIGHT)

        assertThat(PersonalDays.current.turn).isEqualTo(DayTurn.AT_MIDNIGHT)
        assertThat(DayTurnPreferencesStore(prefs).chosen()).isEqualTo(DayTurn.AT_MIDNIGHT)
    }
}
