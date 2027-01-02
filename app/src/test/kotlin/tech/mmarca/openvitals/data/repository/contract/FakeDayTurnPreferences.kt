package tech.mmarca.openvitals.data.repository.contract

import kotlinx.coroutines.flow.MutableStateFlow
import tech.mmarca.openvitals.core.period.DayTurn

class FakeDayTurnPreferences(initial: DayTurn = DayTurn.WHEN_I_SLEEP) : DayTurnPreferences {
    override val dayTurnFlow = MutableStateFlow(initial)

    override fun setDayTurn(turn: DayTurn) {
        dayTurnFlow.value = turn
    }
}
