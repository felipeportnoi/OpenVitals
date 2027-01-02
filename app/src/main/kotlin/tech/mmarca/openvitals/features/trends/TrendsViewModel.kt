package tech.mmarca.openvitals.features.trends

import tech.mmarca.openvitals.core.period.currentDay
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
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import tech.mmarca.healthcalculations.model.DatePeriod
import tech.mmarca.openvitals.R
import tech.mmarca.openvitals.core.performance.LoadCoordinator
import tech.mmarca.openvitals.core.period.PeriodSelection
import tech.mmarca.openvitals.core.period.PeriodSelectionDriver
import tech.mmarca.openvitals.core.period.TimeRange
import tech.mmarca.openvitals.core.period.WeekPeriodMode
import tech.mmarca.openvitals.core.presentation.ScreenError
import tech.mmarca.openvitals.core.presentation.toScreenError
import tech.mmarca.openvitals.data.repository.contract.ActivityRepository
import tech.mmarca.openvitals.data.repository.contract.HeartRepository
import tech.mmarca.openvitals.data.repository.contract.PeriodPreferences
import tech.mmarca.openvitals.data.repository.contract.loadHrvBetween
import tech.mmarca.openvitals.domain.daily.VitalsHistoryDays
import tech.mmarca.openvitals.domain.daily.calculateDayRings
import tech.mmarca.openvitals.domain.daily.dailyVitals
import tech.mmarca.openvitals.features.today.DailyRingSources
import tech.mmarca.openvitals.features.today.optional

/** The ranges the trends offer: a year of heart rate samples is too much to read for strain. */
val TrendRanges = listOf(TimeRange.WEEK, TimeRange.MONTH)

@Immutable
data class TrendsUiState(
    val selectedRange: TimeRange = TimeRange.WEEK,
    val selectedDate: LocalDate = currentDay(),
    val weekPeriodMode: WeekPeriodMode = WeekPeriodMode.MONDAY_TO_SUNDAY,
    val display: TrendsDisplay? = null,
    val isLoading: Boolean = true,
    val error: ScreenError? = null,
)

/**
 * Recovery, strain and sleep day by day over a week or a month, from the same
 * calculation as the Today screen. Resting heart rate and HRV are each day's
 * daily values, against the median of the 28 days before, as on the dashboard.
 */
@HiltViewModel
class TrendsViewModel @Inject constructor(
    private val heartRepository: HeartRepository,
    private val activityRepository: ActivityRepository,
    private val ringSources: DailyRingSources,
    private val periodPreferences: PeriodPreferences,
) : ViewModel() {

    private val periodDriver = PeriodSelectionDriver(
        initialRange = TimeRange.WEEK,
        initialWeekPeriodMode = periodPreferences.weekPeriodMode,
    )
    private val _uiState = MutableStateFlow(TrendsUiState(weekPeriodMode = periodPreferences.weekPeriodMode))
    val uiState: StateFlow<TrendsUiState> = _uiState.asStateFlow()
    private val loadCoordinator = LoadCoordinator()
    private var resumedOnce = false

    init {
        viewModelScope.launch {
            periodPreferences.weekPeriodModeFlow.drop(1).collect { mode ->
                periodDriver.weekPeriodMode = mode
                _uiState.value = _uiState.value.copy(weekPeriodMode = mode)
                if (_uiState.value.selectedRange == TimeRange.WEEK) load()
            }
        }
        load()
    }

    fun refresh() = load()

    fun selectRange(range: TimeRange) {
        // A tap on a chart day asks for the Day range; the trends stay on their own.
        if (range !in TrendRanges) return
        apply(periodDriver.selectRange(range))
    }

    fun previousPeriod() = apply(periodDriver.previousPeriod())

    fun nextPeriod() {
        periodDriver.nextPeriod()?.let(::apply)
    }

    fun selectDate(date: LocalDate) = apply(periodDriver.selectDate(date))

    /** On return to the screen: the current period moves on, a past one the user chose stays. */
    fun resume() {
        if (!resumedOnce) {
            resumedOnce = true
            return
        }
        periodDriver.resumeCurrentPeriod()?.let(::apply) ?: load()
    }

    private fun apply(selection: PeriodSelection) {
        _uiState.value = _uiState.value.copy(
            selectedRange = selection.selectedRange,
            selectedDate = selection.selectedDate,
        )
        load()
    }

    private fun load() {
        val selection = periodDriver.selection
        val period = selection.period(weekPeriodMode = periodDriver.weekPeriodMode)
        loadCoordinator.launch(viewModelScope) load@{
            _uiState.value = _uiState.value.copy(isLoading = true, error = null)
            runCatching { loadDisplay(period) }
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

    private suspend fun loadDisplay(period: DatePeriod): TrendsDisplay = coroutineScope {
        val today = currentDay()
        val last = period.end.coerceAtMost(today)
        val dates = generateSequence(period.start) { it.plusDays(1) }.takeWhile { !it.isAfter(last) }.toList()
        val baselineStart = period.start.minusDays(VitalsHistoryDays)
        val restingHeartRate = async { heartRepository.loadDailyRestingHR(baselineStart, last) }
        val hrv = async { heartRepository.loadHrvBetween(baselineStart, last) }
        // A missing grant leaves strength training out of strain, as on the home screen.
        val workouts = async { optional(emptyList()) { activityRepository.loadWorkouts(period.start.minusDays(1), last) } }
        val reads = ringSources.load(period.start, last)
        val dailyResting = restingHeartRate.await()
        val hrvSamples = hrv.await()
        val heartScale = ringSources.heartScale(
            observedMaxBpm = reads.observedMaxBpm,
            nightRestingBpm = dailyResting.lastOrNull { it.bpm > 0 }?.bpm?.toInt(),
        )
        // Every sample of the period is walked once per day bucket.
        withContext(Dispatchers.Default) {
            val days = calculateDayRings(
                dates = dates,
                vitals = dailyVitals(dailyResting, hrvSamples, reads.sleepSessions, reads.zone),
                heartRate = reads.heartRate,
                heartScale = heartScale,
                workouts = workouts.await(),
                sleepSessions = reads.sleepSessions,
                sleepGoal = reads.sleepGoal,
                zone = reads.zone,
            ).map { it.toTrendDay() }
            TrendsDisplay(
                days = days,
                summary = summarizeTrend(days),
                sleepGoalHours = reads.sleepGoal.toMinutes() / 60.0,
                strainNeedsZones = heartScale == null,
            )
        }
    }
}
