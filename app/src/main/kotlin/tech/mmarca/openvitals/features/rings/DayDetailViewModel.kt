package tech.mmarca.openvitals.features.rings

import tech.mmarca.openvitals.core.period.personalDay
import tech.mmarca.openvitals.core.period.currentDay
import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import tech.mmarca.openvitals.R
import tech.mmarca.openvitals.core.performance.LoadCoordinator
import tech.mmarca.openvitals.core.presentation.ScreenError
import tech.mmarca.openvitals.core.presentation.toScreenError
import tech.mmarca.openvitals.data.strap.SkinTemperatureGaps
import tech.mmarca.openvitals.domain.daily.DailyMetric
import tech.mmarca.openvitals.domain.daily.StandingDays
import tech.mmarca.openvitals.features.today.DailyHistorySource
import tech.mmarca.openvitals.features.today.optional
import tech.mmarca.openvitals.navigation.selectedDayOrNull

@Immutable
data class DayDetailUiState(
    val selectedDate: LocalDate = currentDay(),
    val display: DayDetailDisplay? = null,
    val isLoading: Boolean = true,
    val error: ScreenError? = null,
)

/**
 * One day in detail beside the [StandingDays] days before it: what the
 * sleep, recovery and strain screens and the two monitors draw, each its own
 * part of it. From the same reads as the home screen, so the figures match.
 */
@HiltViewModel
class DayDetailViewModel @Inject constructor(
    private val historySource: DailyHistorySource,
    private val temperatureGaps: SkinTemperatureGaps,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        DayDetailUiState(selectedDate = (savedStateHandle.selectedDayOrNull() ?: currentDay()).coerceAtMost(currentDay())),
    )
    val uiState: StateFlow<DayDetailUiState> = _uiState.asStateFlow()
    /** When the page shown was read; null until it is. */
    private var readAt: Instant? = null
    private val loadCoordinator = LoadCoordinator()

    init {
        load(_uiState.value.selectedDate)
    }

    /**
     * Back on the screen: a page left open for a while, as the statistics tab is, is read again,
     * and so is one that never loaded, since the user may be back from granting access.
     */
    fun resume() {
        val readAt = readAt ?: run {
            if (_uiState.value.error != null) refresh()
            return
        }
        if (Duration.between(readAt, Instant.now()) < StaleAfter) return
        val wasToday = readAt.personalDay() == _uiState.value.selectedDate
        load(if (wasToday) currentDay() else _uiState.value.selectedDate)
    }

    fun refresh() = load(_uiState.value.selectedDate)

    fun previousDay() = selectDate(_uiState.value.selectedDate.minusDays(1))

    fun nextDay() = selectDate(_uiState.value.selectedDate.plusDays(1))

    fun selectDate(date: LocalDate) {
        if (!date.isAfter(currentDay())) load(date)
    }

    private fun load(date: LocalDate) {
        loadCoordinator.launch(viewModelScope) load@{
            _uiState.value = _uiState.value.copy(
                selectedDate = date,
                isLoading = true,
                error = null,
                display = _uiState.value.display.takeIf { _uiState.value.selectedDate == date },
            )
            runCatching {
                val reads = historySource.loadRings(date.minusDays(StandingDays), date, samplesFrom = date)
                val figures = historySource.loadFigures(
                    reads = reads,
                    samplesFrom = date.minusDays(SampleDays),
                    samplesUntil = date.minusDays(1),
                )
                // Walks every heart rate sample of the days read.
                withContext(Dispatchers.Default) { buildDayDetail(date, Instant.now(), reads, figures) }.let { display ->
                    if (display.standings.getValue(DailyMetric.SKIN_TEMPERATURE).value != null) return@let display
                    display.copy(skinTemperatureGap = optional(null) { temperatureGaps.of(date) })
                }
            }.onSuccess { display ->
                if (!isCurrent) return@load
                readAt = Instant.now()
                _uiState.value = _uiState.value.copy(display = display, isLoading = false)
            }.onFailure { error ->
                if (!isCurrent) return@load
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    error = error.toScreenError(R.string.screen_error_generic),
                )
            }
        }
    }
}

/** A page older than this is read again when the user comes back to it. */
private val StaleAfter: Duration = Duration.ofMinutes(15)

/** Days before the one shown that strain and zones are averaged over, as on the home screen. */
private const val SampleDays = 7L
