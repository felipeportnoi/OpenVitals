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
import tech.mmarca.openvitals.data.repository.contract.FoodGoalPreferences
import tech.mmarca.openvitals.data.repository.contract.NutritionRepository
import tech.mmarca.openvitals.domain.daily.DayFood
import tech.mmarca.openvitals.domain.daily.FoodGoals
import tech.mmarca.openvitals.domain.daily.Macro
import tech.mmarca.openvitals.domain.daily.MacroSplit
import tech.mmarca.openvitals.domain.daily.Macros
import tech.mmarca.openvitals.domain.daily.buildDailyHistory
import tech.mmarca.openvitals.domain.daily.dayFood
import tech.mmarca.openvitals.domain.daily.exerciseEnergy
import tech.mmarca.openvitals.domain.insights.PastedMealItem
import tech.mmarca.openvitals.domain.model.NutritionEntry
import tech.mmarca.openvitals.domain.model.NutritionWriteRequest
import tech.mmarca.openvitals.features.manualentry.food.newPasteId
import tech.mmarca.openvitals.features.manualentry.food.pastedItemRequests
import tech.mmarca.openvitals.features.today.DailyHistorySource
import tech.mmarca.openvitals.features.today.optional
import tech.mmarca.openvitals.features.today.toInputs

@Immutable
data class FoodDayUiState(
    val selectedDate: LocalDate = LocalDate.now(),
    val food: DayFood? = null,
    /** The goals as the user set them; the day's own, in [food], can have exercise on top. */
    val goals: FoodGoals = FoodGoals(MetricDailyGoalKey.CALORIES_IN_KCAL.defaultValue),
    val includesExercise: Boolean = false,
    /** What exercise adds to the day's goal; null when it is not asked for or cannot be read. */
    val exerciseKcal: Double? = null,
    /** Energy spent in the day; null without the grant or the data. */
    val burnedKcal: Double? = null,
    val isLoading: Boolean = true,
    val error: ScreenError? = null,
    val canWrite: Boolean = true,
    val writePermissions: Set<String> = emptySet(),
    val isSaving: Boolean = false,
    /** Food was saved: the form that asked for it can close. */
    val saveCompleted: Boolean = false,
    val writeError: ScreenError? = null,
)

/**
 * A day's food: every nutrition record of the day by the time it was eaten,
 * against the goals. A meal is typed in as a title and its macros, or pasted
 * from a chat reply; a goal is the same one the nutrition screens and widgets measure against.
 */
@HiltViewModel
class FoodDayViewModel @Inject constructor(
    private val nutritionRepository: NutritionRepository,
    private val activityRepository: ActivityRepository,
    private val goalPreferences: DailyGoalPreferences,
    private val foodPreferences: FoodGoalPreferences,
    private val historySource: DailyHistorySource,
) : ViewModel() {

    /** What the day's food is worked out from, so a changed goal needs no new read. */
    private data class Reads(
        val date: LocalDate,
        val entries: List<NutritionEntry>,
        val strain: Double? = null,
        val exerciseKcal: Double? = null,
    )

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
                writeError = _uiState.value.writeError.takeUnless { canWrite && it == ScreenError.PermissionDenied },
                writePermissions = nutritionRepository.nutritionWritePermissions,
            )
        }
    }

    /** One record per meal; the day shown follows it. An edit keeps the nutrients the form does not show. */
    fun saveMeal(meal: MealToSave) {
        val at = meal.time.coerceAtMost(Instant.now())
        val request = NutritionWriteRequest(
            time = at,
            nutrientValues = meal.nutrientValues,
            name = meal.title,
            clientRecordId = mealClientRecordId(meal.formId),
            // A later try replaces what an earlier one may have left behind.
            clientRecordVersion = Instant.now().toEpochMilli(),
        )
        write(thenShow = at.atZone(ZoneId.systemDefault()).toLocalDate(), savesFood = true) {
            if (meal.editingId == null) {
                nutritionRepository.writeNutritionEntry(request)
            } else {
                val kept = nutritionRepository.loadNutritionEntry(meal.editingId)?.nutrientValues.orEmpty()
                    .filter { (nutrient, value) -> nutrient !in MealFormNutrients && value > 0.0 }
                nutritionRepository.updateNutritionEntry(
                    meal.editingId,
                    request.copy(nutrientValues = kept + meal.nutrientValues),
                )
            }
        }
    }

    /** One record per pasted food, all at [time]; the day shown follows it. */
    fun logItems(items: List<PastedMealItem>, time: Instant, pasteId: String = newPasteId()) {
        val at = time.coerceAtMost(Instant.now())
        val requests = pastedItemRequests(items, at, pasteId)
        if (requests.isEmpty()) {
            _uiState.value = _uiState.value.copy(writeError = ScreenError.Text(R.string.food_paste_invalid))
            return
        }
        write(thenShow = at.atZone(ZoneId.systemDefault()).toLocalDate(), savesFood = true) {
            requests.forEach { nutritionRepository.writeNutritionEntry(it) }
        }
    }

    fun onSaveCompletedHandled() {
        _uiState.value = _uiState.value.copy(saveCompleted = false)
    }

    /** A form opened or closed: what went wrong before is not about it. */
    fun clearWriteError() {
        _uiState.value = _uiState.value.copy(writeError = null)
    }

    fun remove(entry: NutritionEntry) {
        write(thenShow = _uiState.value.selectedDate) { nutritionRepository.deleteNutritionEntry(entry.id) }
    }

    /** Kept in grams too, for the nutrition screens and widgets. */
    fun setGoals(goals: FoodGoals, includesExercise: Boolean) {
        goalPreferences.setDailyGoalFor(MetricDailyGoalKey.CALORIES_IN_KCAL, goals.energyKcal)
        storedGrams(goals).forEach { (macro, grams) -> goalPreferences.setDailyGoalFor(macro.goalKey, grams) }
        foodPreferences.macroSplit = goals.split
        foodPreferences.includesExercise = includesExercise
        reads?.let(::show)
        if (includesExercise && reads?.exerciseKcal == null) load(_uiState.value.selectedDate)
    }

    private fun write(thenShow: LocalDate, savesFood: Boolean = false, action: suspend () -> Unit) {
        if (_uiState.value.isSaving) return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isSaving = true, saveCompleted = false, writeError = null)
            // Save means saved: a screen closed mid-write must not lose the record.
            val failure = runCatching { withContext(NonCancellable) { action() } }.exceptionOrNull()
            _uiState.value = _uiState.value.copy(
                isSaving = false,
                saveCompleted = savesFood && failure == null,
                writeError = failure?.toScreenError(),
            )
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
                show(reads?.takeIf { it.date == date }?.copy(entries = entries) ?: Reads(date, entries))
                val (burned, strain) = spentOn(date)
                val exercise = if (foodPreferences.includesExercise) exerciseOn(date) else null
                if (!isCurrent) return@load
                show(Reads(date, entries, strain, exercise))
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

    private suspend fun exerciseOn(date: LocalDate): Double? = optional(null) {
        exerciseEnergy(activityRepository.loadWorkoutsWithMetrics(date, date))
    }

    private fun show(read: Reads) {
        reads = read
        val goals = foodGoals(goalPreferences, foodPreferences)
        val includesExercise = foodPreferences.includesExercise
        val exercise = read.exerciseKcal?.takeIf { includesExercise }
        _uiState.value = _uiState.value.copy(
            goals = goals,
            includesExercise = includesExercise,
            exerciseKcal = exercise,
            food = dayFood(
                entries = read.entries,
                goals = goals.withExercise(exercise ?: 0.0),
                now = Instant.now().takeIf { read.date == LocalDate.now() },
                strain = read.strain,
                zone = ZoneId.systemDefault(),
            ),
        )
    }
}

/**
 * The user's goals. The daily goals hold the macros in grams, which other screens can change alone, so the
 * split typed here stands only while they are what it gives; otherwise the split is the one nearest to them.
 * Macros nobody set follow the energy instead of their fixed defaults.
 */
internal fun foodGoals(goals: DailyGoalPreferences, food: FoodGoalPreferences): FoodGoals {
    val energy = goals.dailyGoalFor(MetricDailyGoalKey.CALORIES_IN_KCAL)
    val typed = food.macroSplit
    val split = when {
        Macro.entries.all { goals.dailyGoalFor(it.goalKey) == it.goalKey.defaultValue } -> typed ?: MacroSplit.Default
        typed != null && storedGrams(FoodGoals(energy, typed)).all { (macro, grams) -> goals.dailyGoalFor(macro.goalKey) == grams } -> typed
        else -> MacroSplit.of(
            Macros(
                carbs = goals.dailyGoalFor(MetricDailyGoalKey.CARBS_GRAMS),
                protein = goals.dailyGoalFor(MetricDailyGoalKey.PROTEIN_GRAMS),
                fat = goals.dailyGoalFor(MetricDailyGoalKey.FAT_GRAMS),
            ),
        )
    }
    return FoodGoals(energy, split)
}

/** The grams of [goals] as a daily goal can hold them, each within its own limits. */
private fun storedGrams(goals: FoodGoals): Map<Macro, Double> =
    Macro.entries.associateWith { it.goalKey.normalize(goals.macros.gramsOf(it)) }
