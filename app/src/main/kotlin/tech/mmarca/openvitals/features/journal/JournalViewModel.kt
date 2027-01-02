package tech.mmarca.openvitals.features.journal

import tech.mmarca.openvitals.core.period.currentDay
import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import tech.mmarca.healthcalculations.model.DatePeriod
import tech.mmarca.openvitals.R
import tech.mmarca.openvitals.core.performance.LoadCoordinator
import tech.mmarca.openvitals.core.presentation.ScreenError
import tech.mmarca.openvitals.core.presentation.toScreenError
import tech.mmarca.openvitals.data.repository.contract.ActivityRepository
import tech.mmarca.openvitals.data.repository.contract.CaffeineRepository
import tech.mmarca.openvitals.data.repository.contract.HeartRepository
import tech.mmarca.openvitals.data.repository.contract.JournalRepository
import tech.mmarca.openvitals.data.repository.contract.loadHrvBetween
import tech.mmarca.openvitals.domain.daily.VitalsHistoryDays
import tech.mmarca.openvitals.domain.daily.JournalFactor
import tech.mmarca.openvitals.domain.daily.NightScreenWindow
import tech.mmarca.openvitals.domain.daily.ScreenStateChange
import tech.mmarca.openvitals.domain.daily.ScreenStateLookback
import tech.mmarca.openvitals.domain.daily.calculateDayRings
import tech.mmarca.openvitals.domain.daily.dailyVitals
import tech.mmarca.openvitals.domain.daily.detectJournalFactors
import tech.mmarca.openvitals.domain.daily.nightScreenMinutesByEvening
import tech.mmarca.openvitals.features.today.DailyRingSources
import tech.mmarca.openvitals.navigation.selectedDayOrNull

@Immutable
data class JournalUiState(
    val selectedDate: LocalDate = currentDay(),
    val display: JournalDisplay? = null,
    val isLoading: Boolean = true,
    val error: ScreenError? = null,
    /** Whether Usage access is granted, so the screen before bed can be detected; checked on each load. */
    val screenUseAccess: Boolean = true,
)

/**
 * The journal: a day's answers (a workout, late caffeine, a screen at night, a drink) and, over
 * the last [JournalWindowDays] days, how the next morning's recovery differs with and without each.
 * Workouts and caffeine come from Health Connect, and the screen before bed from the phone's own
 * screen events once Usage access is granted, until answered by hand; recovery is the Today
 * calculation without strain, so months of heart rate samples are not read.
 */
@HiltViewModel
class JournalViewModel @Inject constructor(
    private val journalRepository: JournalRepository,
    private val heartRepository: HeartRepository,
    private val activityRepository: ActivityRepository,
    private val caffeineRepository: CaffeineRepository,
    private val ringSources: DailyRingSources,
    private val screenUseSource: ScreenUseSource,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        JournalUiState(selectedDate = (savedStateHandle.selectedDayOrNull() ?: currentDay()).coerceAtMost(currentDay())),
    )
    val uiState: StateFlow<JournalUiState> = _uiState.asStateFlow()
    private val loadCoordinator = LoadCoordinator()
    private var userPinnedPastDay = _uiState.value.selectedDate.isBefore(currentDay())
    private var resumedOnce = false

    init {
        load(_uiState.value.selectedDate)
    }

    fun refresh() = load(_uiState.value.selectedDate)

    fun resume() {
        if (!resumedOnce) {
            resumedOnce = true
            return
        }
        load(if (userPinnedPastDay) _uiState.value.selectedDate else currentDay())
    }

    fun previousDay() = selectDate(_uiState.value.selectedDate.minusDays(1))

    fun nextDay() {
        val next = _uiState.value.selectedDate.plusDays(1)
        if (!next.isAfter(currentDay())) selectDate(next)
    }

    fun selectDate(date: LocalDate) {
        val today = currentDay()
        val clamped = date.coerceAtMost(today)
        userPinnedPastDay = clamped.isBefore(today)
        load(clamped)
    }

    /** Records the user's answer for the selected day; null takes it back, to what was detected. */
    fun answer(factor: JournalFactor, value: Boolean?) {
        val date = _uiState.value.selectedDate
        viewModelScope.launch {
            runCatching { journalRepository.answer(date, factor, value, Instant.now()) }
                .onSuccess { load(date) }
                .onFailure { error ->
                    if (error is CancellationException) throw error
                    _uiState.value = _uiState.value.copy(error = error.toScreenError(R.string.screen_error_generic))
                }
        }
    }

    private fun load(date: LocalDate) {
        _uiState.value = _uiState.value.copy(
            selectedDate = date,
            // Another day's answers under this date could be tapped, and change this one's.
            display = _uiState.value.display.takeIf { _uiState.value.selectedDate == date },
            isLoading = true,
            error = null,
            screenUseAccess = screenUseSource.hasAccess(),
        )
        loadCoordinator.launch(viewModelScope) load@{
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

    private suspend fun loadDisplay(selectedDate: LocalDate): JournalDisplay = coroutineScope {
        val today = currentDay()
        val first = today.minusDays(JournalWindowDays - 1)
        val windowStart = minOf(first, selectedDate)
        val baselineStart = windowStart.minusDays(VitalsHistoryDays)
        val answers = async { journalRepository.answersBetween(windowStart, today) }
        val restingHeartRate = async { heartRepository.loadDailyRestingHR(baselineStart, today) }
        val hrv = async { heartRepository.loadHrvBetween(baselineStart, today) }
        // A missing grant for workouts or nutrition only means nothing is detected.
        val workouts = async { optional { activityRepository.loadWorkouts(windowStart, today) }.map { it.startTime } }
        val caffeine = async {
            optional { caffeineRepository.loadCaffeineData(DatePeriod(windowStart, today)).entries }.map { it.startTime }
        }
        val reads = ringSources.loadForRecovery(windowStart, today)
        val screenChanges = async { optional { screenChangesFor(windowStart, reads.zone) } }
        val dailyResting = restingHeartRate.await()
        val hrvSamples = hrv.await()
        val workoutStarts = workouts.await()
        val caffeineTimes = caffeine.await()
        val storedAnswers = answers.await()
        val changes = screenChanges.await()
        withContext(Dispatchers.Default) {
            val dates = generateSequence(windowStart) { it.plusDays(1) }.takeWhile { !it.isAfter(today) }.toList()
            val recoveryByDate = calculateDayRings(
                dates = dates,
                vitals = dailyVitals(dailyResting, hrvSamples, reads.sleepSessions, reads.zone),
                heartRate = emptyList(),
                heartScale = null,
                workouts = emptyList(),
                sleepSessions = reads.sleepSessions,
                sleepGoal = reads.sleepGoal,
                zone = reads.zone,
            ).mapNotNull { day -> day.recovery?.let { day.date to it.score } }.toMap()
            buildJournalDisplay(
                JournalInputs(
                    selectedDate = selectedDate,
                    windowDates = dates,
                    answers = storedAnswers,
                    detected = detectJournalFactors(
                        workoutStarts = workoutStarts,
                        caffeineTimes = caffeineTimes,
                        zone = reads.zone,
                        nightScreenMinutes = nightScreenMinutesByEvening(reads.sleepSessions, changes, reads.zone),
                    ),
                    recoveryByDate = recoveryByDate,
                ),
            )
        }
    }

    /** The phone's screen changes from before the window's first evening until now; empty without access. */
    private suspend fun screenChangesFor(windowStart: LocalDate, zone: ZoneId): List<ScreenStateChange> {
        if (!screenUseSource.hasAccess()) return emptyList()
        val from = windowStart.atTime(LocalTime.NOON).atZone(zone).toInstant()
            .minus(NightScreenWindow)
            .minus(ScreenStateLookback)
        return screenUseSource.screenChanges(from, Instant.now())
    }

    private suspend fun <T> optional(read: suspend () -> List<T>): List<T> =
        try {
            read()
        } catch (failure: CancellationException) {
            throw failure
        } catch (_: Exception) {
            emptyList()
        }
}

/** The days the impacts are worked out over. */
const val JournalWindowDays = 90L
