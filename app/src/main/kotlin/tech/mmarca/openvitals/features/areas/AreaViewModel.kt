package tech.mmarca.openvitals.features.areas

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import tech.mmarca.openvitals.R
import tech.mmarca.openvitals.core.performance.LoadCoordinator
import tech.mmarca.openvitals.core.presentation.ScreenError
import tech.mmarca.openvitals.core.presentation.toScreenError
import tech.mmarca.openvitals.data.repository.contract.BodyProfilePreferences
import tech.mmarca.openvitals.data.repository.contract.PeriodPreferences
import tech.mmarca.openvitals.data.repository.contract.SleepRepository
import tech.mmarca.openvitals.data.repository.contract.SleepWindowPreferences
import tech.mmarca.openvitals.domain.daily.RegularityNights
import tech.mmarca.openvitals.domain.daily.SleepQualityFigures
import tech.mmarca.openvitals.domain.daily.sleepQualityFigures
import tech.mmarca.openvitals.domain.model.DashboardData
import tech.mmarca.openvitals.domain.model.DashboardQuery
import tech.mmarca.openvitals.domain.usecase.LoadDashboardDayUseCase

@Immutable
data class AreaUiState(
    val display: AreaDisplay? = null,
    val isLoading: Boolean = true,
    val error: ScreenError? = null,
)

/**
 * One area tab: today's figures for the tab's main metrics, each rated
 * against the user's population. One instance per tab, keyed by [AreaTab].
 */
@HiltViewModel
class AreaViewModel @Inject constructor(
    private val loadDashboardDayUseCase: LoadDashboardDayUseCase,
    private val bodyProfilePreferences: BodyProfilePreferences,
    private val periodPreferences: PeriodPreferences,
    private val sleepWindowPreferences: SleepWindowPreferences,
    private val sleepRepository: SleepRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(AreaUiState())
    val uiState: StateFlow<AreaUiState> = _uiState.asStateFlow()
    private val loadCoordinator = LoadCoordinator()
    private var tab: AreaTab? = null

    /** Loads [area] the first time, and again on each return so today and the profile stay current. */
    fun show(area: AreaTab) {
        tab = area
        refresh()
    }

    fun refresh() {
        val area = tab ?: return
        loadCoordinator.launch(viewModelScope) load@{
            _uiState.value = _uiState.value.copy(isLoading = true, error = null)
            runCatching {
                val today = LocalDate.now()
                val (data, sleep) = loadArea(area, today)
                buildAreaDisplay(area, data, normProfileOf(bodyProfilePreferences.bodyProfile(), today), sleep)
            }
                .onSuccess { display ->
                    if (!isCurrent) return@load
                    _uiState.value = AreaUiState(display = display, isLoading = false)
                }
                .onFailure { error ->
                    if (!isCurrent) return@load
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        error = error.toScreenError(R.string.screen_error_generic),
                    )
                }
        }
    }

    /** The dashboard's figures for [area], and on the Sleep tab the last week of nights beside them. */
    private suspend fun loadArea(area: AreaTab, today: LocalDate): Pair<DashboardData, SleepQualityFigures> =
        coroutineScope {
            val sleep = async {
                if (area != AreaTab.SLEEP) return@async SleepQualityFigures()
                val sessions = sleepRepository.loadSleepSessions(today.minusDays(RegularityNights.toLong()), today)
                sleepQualityFigures(sessions, today, ZoneId.systemDefault())
            }
            val data = loadDashboardDayUseCase(
                DashboardQuery(
                    date = today,
                    sleepWindow = sleepWindowPreferences.sleepWindow,
                    activityWeekMode = periodPreferences.activityWeekMode,
                    visibleMetrics = area.dashboardMetrics,
                    includeWeeklyTrainingSignals = area == AreaTab.ACTIVITY,
                ),
            )
            data to sleep.await()
        }
}
