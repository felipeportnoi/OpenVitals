package tech.mmarca.openvitals.features.food

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import tech.mmarca.healthcalculations.insights.MetricDailyGoalKey
import tech.mmarca.openvitals.R
import tech.mmarca.openvitals.core.performance.LoadCoordinator
import tech.mmarca.openvitals.core.presentation.ScreenError
import tech.mmarca.openvitals.core.presentation.toScreenError
import tech.mmarca.openvitals.data.repository.contract.ActivityRepository
import tech.mmarca.openvitals.data.repository.contract.DailyGoalPreferences
import tech.mmarca.openvitals.data.repository.contract.NutritionRepository
import tech.mmarca.openvitals.domain.daily.DayFood
import tech.mmarca.openvitals.domain.daily.FoodGoals
import tech.mmarca.openvitals.domain.daily.Macros
import tech.mmarca.openvitals.domain.daily.buildDailyHistory
import tech.mmarca.openvitals.domain.daily.dayFood
import tech.mmarca.openvitals.domain.daily.splitMacros
import tech.mmarca.openvitals.domain.insights.PastedMealItem
import tech.mmarca.openvitals.domain.model.NutritionEntry
import tech.mmarca.openvitals.features.manualentry.food.pastedItemRequests
import tech.mmarca.openvitals.features.today.DailyHistorySource
import tech.mmarca.openvitals.features.today.optional
import tech.mmarca.openvitals.features.today.toInputs

@Immutable
data class FoodDayUiState(
    val selectedDate: LocalDate = LocalDate.now(),
    val food: DayFood? = null,
    /** Energy spent in the day; null without the grant or the data. */
    val burnedKcal: Double? = null,
    val isLoading: Boolean = true,
    val error: ScreenError? = null,
    val canWrite: Boolean = true,
    val writePermissions: Set<String> = emptySet(),
    val isSaving: Boolean = false,
    val writeError: ScreenError? = null,
)

/**
 * A day's food: every nutrition record of the day by the time it was eaten,
 * against the goals. A pasted reply is the one way in; a goal is the same
 * one the nutrition screens and widgets measure against.
 */
@HiltViewModel
class FoodDayViewModel @Inject constructor(
    private val nutritionRepository: NutritionRepository,
    private val activityRepository: ActivityRepository,
    private val goalPreferences: DailyGoalPreferences,
    private val historySource: DailyHistorySource,
) : ViewModel() {

    /** What the day's food is worked out from, so a changed goal needs no new read. */
    private data class Reads(val date: LocalDate, val entries: List<NutritionEntry>, val strain: Double?)

    private val _uiState = MutableStateFlow(FoodDayUiState())
    val uiState: StateFlow<FoodDayUiState> = _uiState.asStateFlow()
    private val loadCoordinator = LoadCoordinator()
    private var reads: Reads? = null

    /** Also what the screen calls each time it comes to the front, the first one included. */
    fun refresh() {
        load(_uiState.value.selectedDate)
        refreshWritePermission()
    }

    fun previousDay() = selectDate(_uiState.value.selectedDate.minusDays(1))

    fun nextDay() = selectDate(_uiState.value.selectedDate.plusDays(1))

    fun selectDate(date: LocalDate) {
        if (!date.isAfter(LocalDate.now())) load(date)
    }

    fun refreshWritePermission() {
        viewModelScope.launch {
            val canWrite = optional(false) { nutritionRepository.hasNutritionWritePermission() }
            _uiState.value = _uiState.value.copy(
                canWrite = canWrite,
                writePermissions = nutritionRepository.nutritionWritePermissions,
            )
        }
    }

    /** One record per pasted food, all at [time]; the day shown follows it. */
    fun logItems(items: List<PastedMealItem>, time: Instant) {
        val at = time.coerceAtMost(Instant.now())
        val requests = pastedItemRequests(items, at)
        if (requests.isEmpty()) return
        write(thenShow = at.atZone(ZoneId.systemDefault()).toLocalDate()) {
            requests.forEach { nutritionRepository.writeNutritionEntry(it) }
        }
    }

    fun remove(entry: NutritionEntry) {
        write(thenShow = _uiState.value.selectedDate) { nutritionRepository.deleteNutritionEntry(entry.id) }
    }

    fun setGoals(goals: FoodGoals) {
        goalPreferences.setDailyGoalFor(MetricDailyGoalKey.CALORIES_IN_KCAL, goals.energyKcal)
        goalPreferences.setDailyGoalFor(MetricDailyGoalKey.CARBS_GRAMS, goals.macros.carbs)
        goalPreferences.setDailyGoalFor(MetricDailyGoalKey.PROTEIN_GRAMS, goals.macros.protein)
        goalPreferences.setDailyGoalFor(MetricDailyGoalKey.FAT_GRAMS, goals.macros.fat)
        reads?.let(::show)
    }

    private fun write(thenShow: LocalDate, action: suspend () -> Unit) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isSaving = true, writeError = null)
            // Save means saved: a screen closed mid-write must not lose the record.
            val failure = runCatching { withContext(NonCancellable) { action() } }.exceptionOrNull()
            _uiState.value = _uiState.value.copy(isSaving = false, writeError = failure?.toScreenError())
            // Even after a failure: some of the foods may have been written.
            load(thenShow)
        }
    }

    private fun load(date: LocalDate) {
        loadCoordinator.launch(viewModelScope) load@{
            val sameDay = _uiState.value.selectedDate == date
            _uiState.value = _uiState.value.copy(
                selectedDate = date,
                isLoading = true,
                error = null,
                food = _uiState.value.food.takeIf { sameDay },
                burnedKcal = _uiState.value.burnedKcal.takeIf { sameDay },
            )
            runCatching {
                nutritionRepository.loadNutritionEntries(date, date)
            }.onSuccess { entries ->
                if (!isCurrent) return@load
                show(Reads(date, entries, strain = reads?.takeIf { it.date == date }?.strain))
                val (burned, strain) = spentOn(date)
                if (!isCurrent) return@load
                show(Reads(date, entries, strain))
                _uiState.value = _uiState.value.copy(burnedKcal = burned, isLoading = false)
            }.onFailure { error ->
                if (!isCurrent) return@load
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    error = error.toScreenError(R.string.screen_error_generic),
                )
            }
        }
    }

    /** The day's energy spent and strain; each null when it cannot be read. */
    private suspend fun spentOn(date: LocalDate): Pair<Double?, Double?> = coroutineScope {
        val burned = async {
            optional(null) {
                activityRepository.loadDailyNutrition(date, date)
                    .firstOrNull { it.date == date && it.hasCaloriesBurnedData }?.caloriesBurnedKcal
            }
        }
        val strain = async {
            optional(null) {
                val rings = historySource.loadRings(date, date)
                buildDailyHistory(rings.toInputs(listOf(date), figures = null)).last().rings.strain?.strain
            }
        }
        burned.await() to strain.await()
    }

    private fun show(read: Reads) {
        reads = read
        _uiState.value = _uiState.value.copy(
            food = dayFood(
                entries = read.entries,
                goals = goalPreferences.foodGoals(),
                now = Instant.now().takeIf { read.date == LocalDate.now() },
                strain = read.strain,
                zone = ZoneId.systemDefault(),
            ),
        )
    }
}

/**
 * The user's goals, the macros always within the energy goal, which other screens can change alone.
 * Macros nobody set follow from it instead of their fixed defaults.
 */
internal fun DailyGoalPreferences.foodGoals(): FoodGoals {
    val energy = dailyGoalFor(MetricDailyGoalKey.CALORIES_IN_KCAL)
    val untouched = MacroKeys.all { dailyGoalFor(it) == it.defaultValue }
    return FoodGoals(
        energyKcal = energy,
        macros = if (untouched) {
            splitMacros(energy)
        } else {
            Macros(
                carbs = dailyGoalFor(MetricDailyGoalKey.CARBS_GRAMS),
                protein = dailyGoalFor(MetricDailyGoalKey.PROTEIN_GRAMS),
                fat = dailyGoalFor(MetricDailyGoalKey.FAT_GRAMS),
            )
        },
    ).fitted()
}

private val MacroKeys =
    listOf(MetricDailyGoalKey.CARBS_GRAMS, MetricDailyGoalKey.PROTEIN_GRAMS, MetricDailyGoalKey.FAT_GRAMS)
