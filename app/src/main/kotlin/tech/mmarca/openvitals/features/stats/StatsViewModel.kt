package tech.mmarca.openvitals.features.stats

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import tech.mmarca.openvitals.core.performance.LoadCoordinator
import tech.mmarca.openvitals.core.period.currentDay
import tech.mmarca.openvitals.data.repository.contract.BodyProfilePreferences
import tech.mmarca.openvitals.data.repository.contract.PeriodPreferences
import tech.mmarca.openvitals.data.repository.contract.StatsLayoutPreferences
import tech.mmarca.openvitals.data.strap.StrapDays
import tech.mmarca.openvitals.domain.daily.NormProfile
import tech.mmarca.openvitals.domain.model.DashboardData
import tech.mmarca.openvitals.domain.model.DashboardMetric
import tech.mmarca.openvitals.domain.model.DashboardQuery
import tech.mmarca.openvitals.domain.strap.StrapDay
import tech.mmarca.openvitals.domain.usecase.LoadDashboardDayUseCase
import tech.mmarca.openvitals.features.areas.normProfileOf
import tech.mmarca.openvitals.features.rings.DayDetailDisplay

/** The figures only the day summary has. [data] is null until read; [failed] says it could not be. */
@Immutable
data class StatsTilesState(
    val data: DashboardData? = null,
    val profile: NormProfile = NormProfile(age = null, sex = null),
    val failed: Boolean = false,
    /** What only the strap knows of the day; null until read. */
    val strap: StrapDay? = null,
)

/** What the statistics tab shows beside the day [DayDetailDisplay] holds, and how the user arranged it. */
@HiltViewModel
class StatsViewModel @Inject constructor(
    private val loadDashboardDay: LoadDashboardDayUseCase,
    private val bodyProfilePreferences: BodyProfilePreferences,
    private val periodPreferences: PeriodPreferences,
    private val layoutPreferences: StatsLayoutPreferences,
    private val strapDays: StrapDays,
) : ViewModel() {

    private val _tiles = MutableStateFlow(StatsTilesState())
    val tiles: StateFlow<StatsTilesState> = _tiles.asStateFlow()
    val layout: StateFlow<StatsLayout> = layoutPreferences.layouts()
        .stateIn(viewModelScope, SharingStarted.Eagerly, layoutPreferences.layout())
    private val loadCoordinator = LoadCoordinator()

    /** What the tiles were last read for; a new page, even of the same day, is a new read. */
    private var readFor: Pair<DayDetailDisplay, Set<DashboardMetric>>? = null

    /** Reads the tiles that are on, and no other. */
    fun load(page: DayDetailDisplay, layout: StatsLayout) {
        val metrics = tileMetrics(layout.shown)
        // What is already read stays when a tile goes.
        readFor?.let { (readPage, read) -> if (readPage === page && read.containsAll(metrics)) return }
        readFor = page to metrics
        val date = page.day.date
        _tiles.value = StatsTilesState(
            data = _tiles.value.data?.takeIf { it.date == date },
            profile = profile(),
            strap = _tiles.value.strap?.takeIf { it.date == date },
        )
        loadCoordinator.launch(viewModelScope) load@{
            val strap = runCatching { strapDays.of(page) }.getOrNull()
            if (!isCurrent) return@load
            _tiles.value = _tiles.value.copy(strap = strap)
            val result = runCatching {
                loadDashboardDay(
                    DashboardQuery(
                        date = date,
                        activityWeekMode = periodPreferences.activityWeekMode,
                        visibleMetrics = metrics,
                        includeHistoricalBaselines = false,
                    ),
                )
            }
            if (!isCurrent) return@load
            _tiles.value = _tiles.value.copy(data = result.getOrNull(), failed = result.isFailure)
            // Coming back to the tab tries again.
            if (result.isFailure) readFor = null
        }
    }

    private fun profile() = normProfileOf(bodyProfilePreferences.bodyProfile(), currentDay())
}

/** The layout of the statistics tab as the user has it. */
internal fun StatsLayoutPreferences.layout(): StatsLayout = StatsLayout.of(statsLayoutFlow.value, legacyPick)

internal fun StatsLayoutPreferences.layouts(): Flow<StatsLayout> = statsLayoutFlow.map { StatsLayout.of(it, legacyPick) }
