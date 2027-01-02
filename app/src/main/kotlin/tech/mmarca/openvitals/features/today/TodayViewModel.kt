package tech.mmarca.openvitals.features.today

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.openstrap.protocol.services.StepTotals
import tech.mmarca.healthcalculations.insights.MetricDailyGoalKey
import tech.mmarca.openvitals.R
import tech.mmarca.openvitals.core.performance.LoadCoordinator
import tech.mmarca.openvitals.core.presentation.ScreenError
import tech.mmarca.openvitals.core.presentation.toScreenError
import tech.mmarca.openvitals.data.mirror.read.LatestRecord
import tech.mmarca.openvitals.data.mirror.read.LatestRecords
import tech.mmarca.openvitals.data.mirror.sync.MirrorSync
import tech.mmarca.openvitals.data.repository.contract.DailyGoalPreferences
import tech.mmarca.openvitals.data.repository.contract.JournalRepository
import tech.mmarca.openvitals.data.repository.contract.TodayPanelPreferences
import tech.mmarca.openvitals.data.strap.StrapSettings
import tech.mmarca.openvitals.data.strap.StrapSync
import tech.mmarca.openvitals.data.strap.StrapSyncState
import tech.mmarca.openvitals.domain.daily.DailyMetric
import tech.mmarca.openvitals.domain.daily.JournalAnswer
import tech.mmarca.openvitals.domain.daily.NightScreenWindow
import tech.mmarca.openvitals.domain.daily.ScreenStateLookback
import tech.mmarca.openvitals.domain.daily.StandingDays
import tech.mmarca.openvitals.domain.daily.nightScreenMinutesByEvening
import tech.mmarca.openvitals.domain.strap.KnownSteps
import tech.mmarca.openvitals.domain.strap.LiveStepCount
import tech.mmarca.openvitals.domain.strap.StrapBattery
import tech.mmarca.openvitals.features.journal.ScreenUseSource
import tech.mmarca.openvitals.sensors.ble.LiveHeartRateSource

@Immutable
data class TodayUiState(
    val selectedDate: LocalDate = LocalDate.now(),
    val display: TodayDisplay? = null,
    val isLoading: Boolean = true,
    val error: ScreenError? = null,
    /** How far the data in the copy goes; null when no other app wrote any lately. */
    val latestRecord: LatestRecord? = null,
    /** The copy is being brought level because the user asked. */
    val isPulling: Boolean = false,
    /** The band is being read without anyone having asked. */
    val isReadingStrap: Boolean = false,
    /** The last direct read of the band brought nothing; its settings screen says why. */
    val strapFailed: Boolean = false,
    /** The band is read directly. */
    val hasStrap: Boolean = false,
    /** The steps of the day in the history; null without any. */
    val stepsHistory: KnownSteps? = null,
    /** The band's battery when it is low, from its last direct read. */
    val strapLowBattery: StrapBattery? = null,
)

/**
 * The home screen, in two steps: the day's own reads draw the rings, then
 * the figures of the [StandingDays] days before draw what compares with
 * them. Coming back to the screen reads the day again and keeps the second
 * step's figures for [FiguresLifetime].
 */
@HiltViewModel
class TodayViewModel @Inject constructor(
    private val historySource: DailyHistorySource,
    private val journalRepository: JournalRepository,
    private val screenUseSource: ScreenUseSource,
    private val nextAlarmSource: NextAlarmSource,
    private val dailyGoalPreferences: DailyGoalPreferences,
    private val panelPreferences: TodayPanelPreferences,
    private val latestRecords: LatestRecords,
    private val mirrorSync: MirrorSync,
    private val strapSync: StrapSync,
    private val strapSettings: StrapSettings,
    liveHeartRateSource: LiveHeartRateSource,
) : ViewModel() {

    private class CachedFigures(val date: LocalDate, val readAt: Instant, val figures: HistoryFigures)

    private val _uiState = MutableStateFlow(TodayUiState())
    val uiState: StateFlow<TodayUiState> = _uiState.asStateFlow()
    val panelMetrics: StateFlow<Set<DailyMetric>> = panelPreferences.panelMetricsFlow

    /** The heart rate right now, on today's page and only while the screen is on: the sensor is connected for it. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val liveHeartRate: StateFlow<Long?> = _uiState.map { it.selectedDate == LocalDate.now() && !it.isReadingStrap }.distinctUntilChanged()
        .flatMapLatest { isToday -> if (isToday) liveHeartRateSource.bpm(::hearSteps) else flowOf(null) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), null)

    private val strapTotals = MutableStateFlow<StrapTotals?>(null)
    private val stepCount = LiveStepCount()

    /** Today's steps, distance and calories as the band counts them, heard over the live heart rate's connection. */
    val movement: StateFlow<MovementNow?> = combine(_uiState, strapTotals) { state, strap ->
        stepCount.movement(state, strap, Instant.now(), ZoneId.systemDefault())
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(), null)
    private val loadCoordinator = LoadCoordinator()
    private var userPinnedPastDay = false
    private var resumedOnce = false
    private var cachedFigures: CachedFigures? = null
    private var loadRunning = false
    private var changedWhileLoading = false

    init {
        load(_uiState.value.selectedDate)
        viewModelScope.launch {
            mirrorSync.dataChanged.collect {
                // A load under way is left to finish, both steps of it, then the day is read again:
                // a first copy of the history brings news every few seconds.
                // A refresh reads the day itself once it has the news.
                if (_uiState.value.isPulling) return@collect
                if (loadRunning) changedWhileLoading = true else load(_uiState.value.selectedDate, quietly = true)
            }
        }
    }

    /** The last count stays on the page when the connection ends. */
    private fun hearSteps(totals: StepTotals?) {
        strapTotals.update { last -> if (totals != null) StrapTotals(totals, LocalDate.now(), isLive = true) else last?.copy(isLive = false) }
    }

    /** What the user asked for: Health Connect's news first, then the day again. */
    fun refresh() {
        if (_uiState.value.isPulling) return
        cachedFigures = null
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isPulling = true)
            optional(Unit) { mirrorSync.refresh() }
            if (strapSettings.enabled) readStrap()
            _uiState.value = _uiState.value.copy(isPulling = false)
            load(_uiState.value.selectedDate)
        }
    }

    /** The band's news without a tap, on coming to the screen ([opened]) and now and then while it stays open. */
    fun refreshStrapIfDue(opened: Boolean) {
        if (_uiState.value.isPulling || _uiState.value.isReadingStrap || !strapSync.isDue(opened)) return
        _uiState.value = _uiState.value.copy(isReadingStrap = true)
        viewModelScope.launch {
            optional(Unit) { mirrorSync.refresh() }
            val result = try {
                strapSync.readUnasked()
            } finally {
                // The live heart rate takes the band up again here, before the copy is brought up to date.
                _uiState.value = _uiState.value.copy(isReadingStrap = false)
            }
            takeStrapResult(result)
            if (result is StrapSyncState.Done) {
                cachedFigures = null
                load(_uiState.value.selectedDate, quietly = true)
            }
        }
    }

    /** After Zepp's news, so that nothing it wrote is written twice; those show while the band, slower, is read. */
    private suspend fun readStrap() {
        load(_uiState.value.selectedDate)
        takeStrapResult(strapSync.readIfEnabled())
    }

    private suspend fun takeStrapResult(result: StrapSyncState) {
        if (result is StrapSyncState.Done) optional(Unit) { mirrorSync.refresh() }
        val failed = result is StrapSyncState.Failed || result is StrapSyncState.NoWritePermission
        _uiState.value = _uiState.value.copy(strapFailed = failed)
    }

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

    fun setPanelMetrics(metrics: Set<DailyMetric>) = panelPreferences.setPanelMetrics(metrics)

    /** [quietly]: nobody asked, so a page already there is replaced without the sign of loading. */
    private fun load(date: LocalDate, quietly: Boolean = false) {
        loadCoordinator.launch(viewModelScope) load@{
            _uiState.value = _uiState.value.copy(
                selectedDate = date,
                isLoading = !quietly || _uiState.value.selectedDate != date || _uiState.value.display == null,
                error = null,
                display = _uiState.value.display.takeIf { _uiState.value.selectedDate == date },
                stepsHistory = _uiState.value.stepsHistory.takeIf { _uiState.value.selectedDate == date },
            )
            loadRunning = true
            changedWhileLoading = false
            _uiState.value = _uiState.value.copy(
                latestRecord = optional(null) { latestRecord() },
                hasStrap = strapSettings.enabled,
                strapLowBattery = strapSettings.lowBattery(Instant.now()),
            )
            runCatching {
                val inputs = loadDay(date)
                val cached = cachedFigures
                    ?.takeIf { it.date == date && Duration.between(it.readAt, inputs.now) < FiguresLifetime }
                    ?.figures
                // With figures at hand the screen skips the step without them.
                if (cached == null && _uiState.value.display == null) show(inputs)
                val figures = cached ?: loadFigures(inputs)
                show(inputs.copy(figures = figures))
            }.onFailure { error ->
                if (!isCurrent) return@load
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    error = error.toScreenError(R.string.screen_error_generic),
                )
            }
            if (!isCurrent) return@load
            loadRunning = false
            if (changedWhileLoading) load(date, quietly = true)
        }
    }

    /** The band's own data when it was read directly and goes further than what other apps wrote. */
    private suspend fun latestRecord(): LatestRecord? {
        val others = latestRecords.latest()
        val strap = strapSettings.latestRecord?.takeIf { strapSettings.enabled } ?: return others
        return if (others == null || strap > others.time) LatestRecord(strap, fromZepp = false, fromStrap = true) else others
    }

    /** Each pass over the heart rate walks every sample of its days, so it stays off the main thread. */
    private suspend fun show(inputs: TodayInputs) {
        val display = withContext(Dispatchers.Default) { buildTodayDisplay(inputs) }
        _uiState.value = _uiState.value.copy(
            display = display,
            isLoading = false,
            stepsHistory = if (inputs.figures == null) _uiState.value.stepsHistory else knownSteps(inputs.date, inputs.figures),
        )
    }

    /** The day's steps and how far they go: no further than the newest record, nor than when they were read. */
    private fun knownSteps(date: LocalDate, figures: HistoryFigures): KnownSteps? {
        val count = figures.steps[date] ?: return null
        val dayStart = date.atStartOfDay(ZoneId.systemDefault()).toInstant()
        val until = listOfNotNull(_uiState.value.latestRecord?.time, cachedFigures?.readAt).minOrNull() ?: dayStart
        return KnownSteps(count, until.coerceAtLeast(dayStart))
    }

    private suspend fun loadDay(date: LocalDate): TodayInputs = coroutineScope {
        val answers = async {
            // The week strip runs to Sunday; the plan asks about the evening before.
            optional(emptyList<JournalAnswer>()) { journalRepository.answersBetween(date.minusDays(DaysPerWeek), date) }
        }
        val reads = historySource.loadRings(first = date.minusDays(StandingDays), last = date, samplesFrom = date)
        TodayInputs(
            date = date,
            now = Instant.now(),
            reads = reads,
            answers = answers.await(),
            nightScreenMinutes = nightScreenMinutes(date, reads),
            nextAlarm = nextAlarmSource.nextAlarm(),
            stepsGoal = dailyGoalPreferences.dailyGoalFor(MetricDailyGoalKey.STEPS),
        )
    }

    private suspend fun loadFigures(inputs: TodayInputs): HistoryFigures {
        val figures = historySource.loadFigures(
            reads = inputs.reads,
            samplesFrom = inputs.date.minusDays(DaysPerWeek),
            // The rings read from the day before the date on.
            samplesUntil = inputs.date.minusDays(1),
        )
        cachedFigures = CachedFigures(inputs.date, inputs.now, figures)
        return figures
    }

    /** The screen before last night's sleep; empty without Usage access. */
    private suspend fun nightScreenMinutes(date: LocalDate, reads: HistoryReads): Map<LocalDate, Long> {
        if (!screenUseSource.hasAccess()) return emptyMap()
        val zone = reads.rings.zone
        val from = date.minusDays(1).atTime(LocalTime.NOON).atZone(zone).toInstant()
        val changes = optional(emptyList()) {
            screenUseSource.screenChanges(from.minus(NightScreenWindow).minus(ScreenStateLookback), Instant.now())
        }
        val nights = reads.rings.sleepSessions.filter { !it.startTime.isBefore(from) }
        return withContext(Dispatchers.Default) { nightScreenMinutesByEvening(nights, changes, zone) }
    }
}

private const val DaysPerWeek = 7L

/** How long the days before keep their figures between visits: they change only with a late sync. */
private val FiguresLifetime: Duration = Duration.ofMinutes(15)
