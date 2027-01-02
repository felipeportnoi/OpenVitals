package tech.mmarca.openvitals.features.rings

import tech.mmarca.openvitals.core.period.currentDay
import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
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
import tech.mmarca.openvitals.domain.daily.DailyMetricValues
import tech.mmarca.openvitals.domain.daily.MetricTrend
import tech.mmarca.openvitals.domain.daily.TrendSpan
import tech.mmarca.openvitals.domain.daily.buildDailyHistory
import tech.mmarca.openvitals.domain.daily.metricTrend
import tech.mmarca.openvitals.domain.daily.trendSpans
import tech.mmarca.openvitals.domain.strap.SkinTemperatureGap
import tech.mmarca.openvitals.features.today.DailyHistorySource
import tech.mmarca.openvitals.features.today.daysBetween
import tech.mmarca.openvitals.features.today.optional
import tech.mmarca.openvitals.features.today.toInputs
import tech.mmarca.openvitals.navigation.TREND_METRIC_ARG
import tech.mmarca.openvitals.navigation.selectedDayOrNull

@Immutable
data class MetricTrendUiState(
    val metric: DailyMetric,
    val span: TrendSpan = TrendSpan.WEEK,
    /** The last day of the run shown. */
    val last: LocalDate = currentDay(),
    val trend: MetricTrend? = null,
    /** Why a run up to today has no skin temperature, when that is known. */
    val gap: SkinTemperatureGap? = null,
    val isLoading: Boolean = true,
    val error: ScreenError? = null,
) {
    val first: LocalDate get() = last.minusDays(span.days - 1)
}

/**
 * One metric over a week, a month or half a year, with the run before to
 * compare. The days read stay for the other metrics of the same run, so a
 * tap on a chip does not read again; half a year is not compared, which
 * would take a whole year.
 */
@HiltViewModel
class MetricTrendViewModel @Inject constructor(
    private val historySource: DailyHistorySource,
    private val temperatureGaps: SkinTemperatureGaps,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private data class Run(val span: TrendSpan, val last: LocalDate)

    private val _uiState = MutableStateFlow(
        MetricTrendUiState(
            metric = savedStateHandle.get<String>(TREND_METRIC_ARG)
                ?.let { name -> DailyMetric.entries.firstOrNull { it.name == name } }
                ?: DailyMetric.RECOVERY,
            last = (savedStateHandle.selectedDayOrNull() ?: currentDay()).coerceAtMost(currentDay()),
        ),
    )
    val uiState: StateFlow<MetricTrendUiState> = _uiState.asStateFlow()
    private val loadCoordinator = LoadCoordinator()
    private var loaded: Pair<Run, List<DailyMetricValues>>? = null

    init {
        load()
    }

    fun refresh() {
        loaded = null
        load()
    }

    fun selectMetric(metric: DailyMetric) {
        val span = _uiState.value.span.takeIf { it in trendSpans(metric) } ?: TrendSpan.MONTH
        _uiState.value = _uiState.value.copy(metric = metric, span = span, trend = null)
        load()
    }

    fun selectSpan(span: TrendSpan) {
        if (span !in trendSpans(_uiState.value.metric)) return
        _uiState.value = _uiState.value.copy(span = span, trend = null)
        load()
    }

    fun previousPeriod() = moveTo(_uiState.value.last.minusDays(_uiState.value.span.days))

    fun nextPeriod() = moveTo(_uiState.value.last.plusDays(_uiState.value.span.days))

    private fun moveTo(last: LocalDate) {
        _uiState.value = _uiState.value.copy(last = last.coerceAtMost(currentDay()), trend = null)
        load()
    }

    private fun load() {
        val state = _uiState.value
        val run = Run(state.span, state.last)
        loadCoordinator.launch(viewModelScope) load@{
            _uiState.value = _uiState.value.copy(isLoading = true, error = null)
            runCatching {
                val kept = loaded?.takeIf { it.first == run }
                val days = kept?.second ?: read(run).also { if (isCurrent) loaded = run to it }
                val trend = withContext(Dispatchers.Default) { metricTrend(state.metric, state.span, state.last, days) }
                trend to gapOf(state, trend)
            }.onSuccess { (trend, gap) ->
                if (!isCurrent) return@load
                _uiState.value = _uiState.value.copy(trend = trend, gap = gap, isLoading = false)
            }.onFailure { error ->
                if (!isCurrent) return@load
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    error = error.toScreenError(R.string.screen_error_generic),
                )
            }
        }
    }

    private suspend fun gapOf(state: MetricTrendUiState, trend: MetricTrend): SkinTemperatureGap? {
        val isEmpty = state.metric == DailyMetric.SKIN_TEMPERATURE && trend.average == null
        return if (isEmpty && state.last == currentDay()) optional(null) { temperatureGaps.of(state.last) } else null
    }

    private suspend fun read(run: Run): List<DailyMetricValues> {
        val current = run.last.minusDays(run.span.days - 1)
        val first = if (run.span == TrendSpan.HALF_YEAR) current else current.minusDays(run.span.days)
        val reads = historySource.loadRings(
            first = first,
            last = run.last,
            // Two months of samples are too many: a month of strain has nothing to compare with.
            samplesFrom = if (run.span == TrendSpan.WEEK) first else current,
            // Up to a month they are always read: the sleep mark and the need lean on them, and
            // without them the same day would show another figure than on its own screen.
            withSamples = run.span != TrendSpan.HALF_YEAR,
        )
        val figures = historySource.loadFigures(reads)
        return withContext(Dispatchers.Default) {
            buildDailyHistory(reads.toInputs(daysBetween(first, run.last), figures)).map { it.metrics }
        }
    }
}
