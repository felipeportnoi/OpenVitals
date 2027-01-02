package tech.mmarca.openvitals.data.repository.contract

import kotlinx.coroutines.flow.StateFlow
import tech.mmarca.openvitals.core.period.DayTurn
import tech.mmarca.openvitals.core.period.DayTurnChoice

/** When one day ends and the next begins. */
interface DayTurnPreferences : DayTurnChoice {
    val dayTurnFlow: StateFlow<DayTurn>

    override fun chosen(): DayTurn = dayTurnFlow.value

    fun setDayTurn(turn: DayTurn)
}
