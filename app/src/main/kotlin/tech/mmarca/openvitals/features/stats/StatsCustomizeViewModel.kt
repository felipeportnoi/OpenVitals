package tech.mmarca.openvitals.features.stats

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import tech.mmarca.openvitals.data.repository.contract.StatsLayoutPreferences

/** Arranges the statistics tab. Each change is kept at once. */
@HiltViewModel
class StatsCustomizeViewModel @Inject constructor(
    private val preferences: StatsLayoutPreferences,
) : ViewModel() {

    val layout: StateFlow<StatsLayout> = preferences.layouts().stateIn(viewModelScope, SharingStarted.Eagerly, preferences.layout())

    fun setShown(entry: StatEntry, isShown: Boolean) = change { it.withShown(entry, isShown) }

    fun setFeatured(entry: StatEntry, isFeatured: Boolean) = change { it.withFeatured(entry, isFeatured) }

    fun move(entry: StatEntry, target: StatEntry) = change { it.moved(entry, target) }

    fun reset() = preferences.setStatsLayout(StatsLayout.default().stored())

    private fun change(edit: (StatsLayout) -> StatsLayout) {
        val before = preferences.layout()
        val after = edit(before)
        if (after != before) preferences.setStatsLayout(after.stored())
    }
}
