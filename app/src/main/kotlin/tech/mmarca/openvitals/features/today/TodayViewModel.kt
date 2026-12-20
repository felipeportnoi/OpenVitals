package tech.mmarca.openvitals.features.today

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import tech.mmarca.openvitals.R
import tech.mmarca.openvitals.core.performance.LoadCoordinator
import tech.mmarca.openvitals.core.presentation.ScreenError
import tech.mmarca.openvitals.core.presentation.toScreenError
import tech.mmarca.openvitals.data.repository.contract.PeriodPreferences
import tech.mmarca.openvitals.data.repository.contract.SleepWindowPreferences
import tech.mmarca.openvitals.domain.model.DashboardMetric
import tech.mmarca.openvitals.domain.model.DashboardQuery
import tech.mmarca.openvitals.domain.usecase.LoadDashboardDayUseCase

@Immutable
data class TodayUiState(
    val selectedDate: LocalDate = LocalDate.now(),
    val display: TodayDisplay? = null,
    val isLoading: Boolean = true,
    val error: ScreenError? = null,
)

/**
 * The Today screen: recovery, strain and sleep for one day. Reads the day's
 * resting heart rate and HRV with their baselines through the dashboard loader,
 * the heart rate of the day and the day before, and the last nights' sleep.
 */
@HiltViewModel
class TodayViewModel @Inject constructor(
    private val loadDashboardDayUseCase: LoadDashboardDayUseCase,
    private val ringSources: DailyRingSources,
    private val periodPreferences: PeriodPreferences,
    private val sleepWindowPreferences: SleepWindowPreferences,
) : ViewModel() {

    private val _uiState = MutableStateFlow(TodayUiState())
    val uiState: StateFlow<TodayUiState> = _uiState.asStateFlow()
    private val loadCoordinator = LoadCoordinator()
    private var userPinnedPastDay = false
    private var resumedOnce = false

    init {
        load(_uiState.value.selectedDate)
    }

    fun refresh() = load(_uiState.value.selectedDate)

    /** On return to the screen: today moves on, a day the user chose stays. The first resume is the load [init] made. */
    fun resume() {
        if (!resumedOnce) {
            resumedOnce = true
            return
        }
        load(if (userPinnedPastDay) _uiState.value.selectedDate else LocalDate.now())
    }

    fun previousDay() = selectDate(_uiState.value.selectedDate.minusDays(1))

    fun nextDay() {
        val next = _uiState.value.selectedDate.plusDays(1)
        if (!next.isAfter(LocalDate.now())) selectDate(next)
    }

    fun selectDate(date: LocalDate) {
        val today = LocalDate.now()
        val clamped = date.coerceAtMost(today)
        userPinnedPastDay = clamped.isBefore(today)
        load(clamped)
    }

    private fun load(date: LocalDate) {
        loadCoordinator.launch(viewModelScope) load@{
            _uiState.value = _uiState.value.copy(
                selectedDate = date,
                isLoading = true,
                error = null,
                display = _uiState.value.display.takeIf { _uiState.value.selectedDate == date },
            )
            runCatching { loadDisplay(date) }
                .onSuccess { display ->
                    if (!isCurrent) return@load
                    _uiState.value = _uiState.value.copy(display = display, isLoading = false)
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

    private suspend fun loadDisplay(date: LocalDate): TodayDisplay = coroutineScope {
        val data = async {
            loadDashboardDayUseCase(
                DashboardQuery(
                    date = date,
                    sleepWindow = sleepWindowPreferences.sleepWindow,
                    activityWeekMode = periodPreferences.activityWeekMode,
                    visibleMetrics = TodayMetrics,
                    includeWeeklyTrainingSignals = false,
                ),
            )
        }
        val reads = async { ringSources.load(date, date) }
        val dayData = data.await()
        val ringReads = reads.await()
        val inputs = TodayInputs(
            date = date,
            data = dayData,
            heartRate = ringReads.heartRate,
            sleepSessions = ringReads.sleepSessions,
            zoneLowerBpm = ringSources.zoneLowerBounds(
                observedMaxBpm = ringReads.observedMaxBpm,
                nightRestingBpm = dayData.restingHeartRateBpm.takeIf { it > 0 }?.toInt(),
            ),
            sleepGoal = ringReads.sleepGoal,
            zone = ringReads.zone,
        )
        // Each pass over the heart rate walks every sample of two days.
        withContext(Dispatchers.Default) { buildTodayDisplay(inputs) }
    }
}

private val TodayMetrics = setOf(
    DashboardMetric.SLEEP,
    DashboardMetric.RESTING_HEART_RATE,
    DashboardMetric.HRV,
)
