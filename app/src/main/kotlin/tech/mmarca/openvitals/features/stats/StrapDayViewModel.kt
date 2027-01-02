package tech.mmarca.openvitals.features.stats

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import tech.mmarca.openvitals.core.performance.LoadCoordinator
import tech.mmarca.openvitals.data.strap.StrapDays
import tech.mmarca.openvitals.domain.strap.StrapDay
import tech.mmarca.openvitals.features.rings.DayDetailDisplay

/** What only the strap knows of the day on screen. */
@HiltViewModel
class StrapDayViewModel @Inject constructor(private val strapDays: StrapDays) : ViewModel() {
    private val _day = MutableStateFlow<StrapDay?>(null)
    val day: StateFlow<StrapDay?> = _day.asStateFlow()
    private val loadCoordinator = LoadCoordinator()

    fun load(page: DayDetailDisplay) {
        loadCoordinator.launch(viewModelScope) load@{
            val day = runCatching { strapDays.of(page) }.getOrNull()
            if (isCurrent) _day.value = day
        }
    }
}
