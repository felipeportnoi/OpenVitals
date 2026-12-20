package tech.mmarca.openvitals.features.today

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import tech.mmarca.healthcalculations.insights.HeartRateZoneBasis
import tech.mmarca.healthcalculations.insights.HeartRateZones
import tech.mmarca.healthcalculations.insights.MetricDailyGoalKey
import tech.mmarca.openvitals.R
import tech.mmarca.openvitals.core.performance.LoadCoordinator
import tech.mmarca.openvitals.core.presentation.ScreenError
import tech.mmarca.openvitals.core.presentation.toScreenError
import tech.mmarca.openvitals.data.repository.contract.BodyEnergyCalibrationPreferences
import tech.mmarca.openvitals.data.repository.contract.BodyProfilePreferences
import tech.mmarca.openvitals.data.repository.contract.DailyGoalPreferences
import tech.mmarca.openvitals.data.repository.contract.HeartRepository
import tech.mmarca.openvitals.data.repository.contract.PeriodPreferences
import tech.mmarca.openvitals.data.repository.contract.SleepRepository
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
    private val heartRepository: HeartRepository,
    private val sleepRepository: SleepRepository,
    private val periodPreferences: PeriodPreferences,
    private val sleepWindowPreferences: SleepWindowPreferences,
    private val dailyGoalPreferences: DailyGoalPreferences,
    private val bodyProfilePreferences: BodyProfilePreferences,
    private val calibrationPreferences: BodyEnergyCalibrationPreferences,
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
        val zone = ZoneId.systemDefault()
        val dayEnd = minOf(date.plusDays(1).atStartOfDay(zone).toInstant(), Instant.now())
        val previousStart = date.minusDays(1).atStartOfDay(zone).toInstant()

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
        val heartRate = async { heartRepository.loadHeartRateSamples(previousStart, dayEnd) }
        val sleepSessions = async {
            sleepRepository.loadSleepSessions(date.minusDays(SleepHistoryDays), date)
        }
        val observedMax = async {
            runCatching { heartRepository.loadMaxHeartRate(dayEnd.minus(ObservedMaxWindow), dayEnd) }.getOrNull()
        }

        val dayData = data.await()
        val zoneLowerBpm = zoneLowerBounds(
            observedMaxBpm = observedMax.await()?.toInt(),
            nightRestingBpm = dayData.restingHeartRateBpm.takeIf { it > 0 }?.toInt(),
        )
        val inputs = TodayInputs(
            date = date,
            data = dayData,
            heartRate = heartRate.await(),
            sleepSessions = sleepSessions.await(),
            zoneLowerBpm = zoneLowerBpm,
            sleepGoal = Duration.ofMinutes(
                (dailyGoalPreferences.dailyGoalFor(MetricDailyGoalKey.SLEEP_HOURS) * 60.0).toLong(),
            ),
            zone = zone,
        )
        // Each pass over the heart rate walks every sample of two days.
        withContext(Dispatchers.Default) { buildTodayDisplay(inputs) }
    }

    /** The user's own limits when set, else the zones of the body profile, as the workout screen places them. */
    private fun zoneLowerBounds(observedMaxBpm: Int?, nightRestingBpm: Int?): List<Int>? {
        val calibration = calibrationPreferences.bodyEnergyCalibration()
        val manual = calibration.manualZoneThresholdsBpm.takeIf { calibration.useManualZones }
        val basis = HeartRateZoneBasis.of(
            bodyProfilePreferences.bodyProfile(),
            observedMaxBpm = observedMaxBpm,
            nightRestingBpm = nightRestingBpm,
        )
        return HeartRateZones.boundsOf(manual, basis)?.lowerBpm
    }
}

private val TodayMetrics = setOf(
    DashboardMetric.SLEEP,
    DashboardMetric.RESTING_HEART_RATE,
    DashboardMetric.HRV,
)

/** Nights before the last one read for the sleep debt and consistency. */
private const val SleepHistoryDays = 7L

/** How far back the observed maximum heart rate is looked for. */
private val ObservedMaxWindow: Duration = Duration.ofDays(365)
