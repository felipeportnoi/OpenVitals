package tech.mmarca.openvitals.features.stats

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import tech.mmarca.openvitals.core.performance.LoadCoordinator
import tech.mmarca.openvitals.data.repository.contract.BodyProfilePreferences
import tech.mmarca.openvitals.data.repository.contract.PeriodPreferences
import tech.mmarca.openvitals.data.repository.contract.SleepWindowPreferences
import tech.mmarca.openvitals.data.repository.contract.TodayPanelPreferences
import tech.mmarca.openvitals.domain.daily.DailyMetric
import tech.mmarca.openvitals.domain.daily.NormProfile
import tech.mmarca.openvitals.domain.model.DashboardData
import tech.mmarca.openvitals.domain.model.DashboardQuery
import tech.mmarca.openvitals.domain.usecase.LoadDashboardDayUseCase
import tech.mmarca.openvitals.features.areas.normProfileOf
import tech.mmarca.openvitals.features.rings.DayDetailDisplay

/** The figures only the day summary has. [data] is null until read; [failed] says it could not be. */
@Immutable
data class StatsTilesState(
    val data: DashboardData? = null,
    val profile: NormProfile = NormProfile(age = null, sex = null),
    val failed: Boolean = false,
)

/** What the statistics tab shows beside the day [DayDetailDisplay] holds, and the figures the user put first. */
@HiltViewModel
class StatsViewModel @Inject constructor(
    private val loadDashboardDay: LoadDashboardDayUseCase,
    private val bodyProfilePreferences: BodyProfilePreferences,
    private val periodPreferences: PeriodPreferences,
    private val sleepWindowPreferences: SleepWindowPreferences,
    private val panelPreferences: TodayPanelPreferences,
) : ViewModel() {

    private val _tiles = MutableStateFlow(StatsTilesState())
    val tiles: StateFlow<StatsTilesState> = _tiles.asStateFlow()
    val highlights: StateFlow<Set<DailyMetric>> = panelPreferences.panelMetricsFlow
    private val loadCoordinator = LoadCoordinator()

    /** The page the tiles were last read for; a new one, even of the same day, is a new read. */
    private var readFor: DayDetailDisplay? = null

    fun setHighlights(metrics: Set<DailyMetric>) = panelPreferences.setPanelMetrics(metrics)

    fun load(page: DayDetailDisplay) {
        if (readFor === page) return
        readFor = page
        val date = page.day.date
        _tiles.value = StatsTilesState(data = _tiles.value.data?.takeIf { it.date == date }, profile = profile())
        loadCoordinator.launch(viewModelScope) load@{
            val result = runCatching {
                loadDashboardDay(
                    DashboardQuery(
                        date = date,
                        sleepWindow = sleepWindowPreferences.sleepWindow,
                        activityWeekMode = periodPreferences.activityWeekMode,
                        visibleMetrics = StatsTileMetrics,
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

    private fun profile() = normProfileOf(bodyProfilePreferences.bodyProfile(), LocalDate.now())
}
