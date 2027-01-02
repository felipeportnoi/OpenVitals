package tech.mmarca.openvitals.data.repository

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import tech.mmarca.openvitals.core.period.DayTurn
import tech.mmarca.openvitals.core.period.PersonalDays
import tech.mmarca.openvitals.data.repository.contract.DayTurnPreferences

/** In the app's preferences file, so a backup carries it. A choice takes effect in [PersonalDays] at once. */
@Singleton
class DayTurnPreferencesStore internal constructor(
    private val prefs: SharedPreferences,
) : DayTurnPreferences {

    @Inject
    constructor(@ApplicationContext context: Context) :
        this(context.getSharedPreferences(PreferencesRepository.PREFS_FILE, Context.MODE_PRIVATE))

    private val turn = MutableStateFlow(read())

    override val dayTurnFlow: StateFlow<DayTurn> = turn.asStateFlow()

    override fun setDayTurn(turn: DayTurn) {
        prefs.edit { putString(KEY, turn.name) }
        this.turn.value = turn
        PersonalDays.update(PersonalDays.current.copy(turn = turn))
    }

    private fun read(): DayTurn =
        prefs.getString(KEY, null).let { stored -> DayTurn.entries.firstOrNull { it.name == stored } } ?: DayTurn.WHEN_I_SLEEP

    private companion object {
        const val KEY = "day_turn"
    }
}
