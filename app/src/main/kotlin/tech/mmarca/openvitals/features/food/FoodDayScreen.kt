package tech.mmarca.openvitals.features.food

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import tech.mmarca.openvitals.R
import tech.mmarca.openvitals.core.presentation.DateTimeFormatterProvider
import tech.mmarca.openvitals.core.presentation.UnitFormatter
import tech.mmarca.openvitals.core.presentation.resolve
import tech.mmarca.openvitals.domain.daily.DayFood
import tech.mmarca.openvitals.domain.model.NutritionEntry
import tech.mmarca.openvitals.features.manualentry.food.FoodPasteDialog
import tech.mmarca.openvitals.features.manualentry.rememberManualEntryWritePermissionRequester
import tech.mmarca.openvitals.features.today.SectionHeading
import tech.mmarca.openvitals.healthconnect.HealthConnectFeature
import tech.mmarca.openvitals.ui.components.AppBarAction
import tech.mmarca.openvitals.ui.components.DayNavigator
import tech.mmarca.openvitals.ui.components.DeclareAppBar
import tech.mmarca.openvitals.ui.components.ErrorMessage
import tech.mmarca.openvitals.ui.components.FullScreenLoading
import tech.mmarca.openvitals.ui.components.HealthDatePickerDialog
import tech.mmarca.openvitals.ui.components.InlineGrantPrompt
import tech.mmarca.openvitals.ui.components.OpenVitalsTextButton
import tech.mmarca.openvitals.ui.components.ScreenAppBar
import tech.mmarca.openvitals.ui.components.WithHealthConnectFeatureScreen
import tech.mmarca.openvitals.ui.theme.BrandColors
import tech.mmarca.openvitals.ui.theme.Spacing

private val FoodContentMaxWidth = 720.dp

/** Room under the list for the button that floats over it. */
private val ListEndPadding = 96.dp

/** The food tab: the day's energy and macros against the goals, and what was eaten when. */
@Composable
fun FoodDayScreen(viewModel: FoodDayViewModel, unitFormatter: UnitFormatter, onOpenSavedFoods: () -> Unit) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var showDatePicker by remember { mutableStateOf(false) }
    var showGoals by remember { mutableStateOf(false) }
    var form by rememberSaveable(stateSaver = MealFormSaver) { mutableStateOf<MealForm?>(null) }
    val openForm = { opened: MealForm ->
        viewModel.clearWriteError()
        form = opened
    }
    var toRemove by remember { mutableStateOf<NutritionEntry?>(null) }
    val requestWrite = rememberManualEntryWritePermissionRequester { viewModel.refreshWritePermission() }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh() }
    DeclareAppBar(
        remember {
            ScreenAppBar(
                actions = listOf(AppBarAction(Icons.Outlined.Tune, R.string.food_day_goals_title) { showGoals = true }),
            )
        },
    )

    WithHealthConnectFeatureScreen(
        feature = HealthConnectFeature.NUTRITION,
        isLoading = state.isLoading,
        refreshKey = state.selectedDate,
    ) { _ ->
        Box(modifier = Modifier.fillMaxSize()) {
            PullToRefreshBox(
                isRefreshing = state.isLoading && state.food != null,
                onRefresh = viewModel::refresh,
                modifier = Modifier.fillMaxSize(),
            ) {
                val food = state.food
                when {
                    food != null -> FoodDayContent(
                        state = state,
                        food = food,
                        unitFormatter = unitFormatter,
                        dayNavigator = {
                            DayNavigator(
                                date = state.selectedDate,
                                canGoForward = state.selectedDate.isBefore(LocalDate.now()),
                                onPreviousDay = viewModel::previousDay,
                                onNextDay = viewModel::nextDay,
                                onOpenCalendar = { showDatePicker = true },
                                modifier = Modifier.padding(vertical = Spacing.sm),
                            )
                        },
                        onGrantWrite = { requestWrite.launch(state.writePermissions) },
                        onAdd = { openForm(MealForm(newMealFormId(), it)) },
                        onEdit = { openForm(MealForm(newMealFormId(), it.time, it.toMealDraft(), editingId = it.id)) },
                        onRemove = { toRemove = it },
                    )
                    state.isLoading -> FullScreenLoading()
                    else -> ErrorMessage(state.error?.resolve() ?: stringResource(R.string.unknown_error))
                }
            }
            if (state.canWrite) {
                ExtendedFloatingActionButton(
                    onClick = { openForm(MealForm(newMealFormId(), defaultLogTime(state.selectedDate))) },
                    icon = { Icon(Icons.Outlined.Add, contentDescription = null) },
                    text = { Text(stringResource(R.string.food_day_log)) },
                    containerColor = BrandColors.Strain,
                    contentColor = BrandColors.OnData,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(Spacing.lg),
                )
            }
        }
        if (showDatePicker) {
            HealthDatePickerDialog(
                selectedDate = state.selectedDate,
                onDismiss = { showDatePicker = false },
                onConfirm = { date ->
                    showDatePicker = false
                    viewModel.selectDate(date)
                },
            )
        }
        if (showGoals && state.food != null) {
            FoodGoalsDialog(
                goals = state.goals,
                includesExercise = state.includesExercise,
                unitFormatter = unitFormatter,
                onDismiss = { showGoals = false },
                onSave = { goals, includesExercise ->
                    showGoals = false
                    viewModel.setGoals(goals, includesExercise)
                },
            )
        }
        form?.let { open ->
            MealFormDialogs(
                form = open,
                state = state,
                viewModel = viewModel,
                unitFormatter = unitFormatter,
                onChange = { form = it },
                onGrantWrite = { requestWrite.launch(state.writePermissions) },
                onOpenSavedFoods = onOpenSavedFoods,
            )
        }
        toRemove?.let { entry ->
            RemoveFoodDialog(
                entry = entry,
                onDismiss = { toRemove = null },
                onConfirm = {
                    toRemove = null
                    viewModel.remove(entry)
                },
            )
        }
    }
}

/** The meal form, and the paste window over it: backing out of a paste finds the form as it was. */
@Composable
private fun MealFormDialogs(
    form: MealForm,
    state: FoodDayUiState,
    viewModel: FoodDayViewModel,
    unitFormatter: UnitFormatter,
    onChange: (MealForm?) -> Unit,
    onGrantWrite: () -> Unit,
    onOpenSavedFoods: () -> Unit,
) {
    var pasting by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(state.saveCompleted) {
        if (state.saveCompleted) {
            viewModel.onSaveCompletedHandled()
            onChange(null)
        }
    }
    val close = {
        viewModel.clearWriteError()
        onChange(null)
    }
    MealDialog(
        form = form,
        isSaving = state.isSaving,
        saveError = state.writeError.takeUnless { pasting },
        onChange = onChange,
        onGrantWrite = onGrantWrite,
        onDismiss = close,
        onSave = viewModel::saveMeal,
        onPaste = {
            viewModel.clearWriteError()
            pasting = true
        },
        onOpenSavedFoods = {
            close()
            onOpenSavedFoods()
        },
    )
    if (pasting) {
        FoodPasteDialog(
            unitFormatter = unitFormatter,
            enabled = !state.isSaving,
            initialTime = form.time,
            onDismiss = {
                viewModel.clearWriteError()
                pasting = false
            },
            onSave = viewModel::logItems,
            saveError = state.writeError,
            onGrantWrite = onGrantWrite,
        )
    }
}

/** What was typed survives the screen being rebuilt. */
private val MealFormSaver = listSaver<MealForm?, String?>(
    save = { form ->
        form?.run {
            listOf(formId, time.toEpochMilli().toString(), editingId, draft.title, draft.protein, draft.carbs, draft.fat, draft.energy)
        }.orEmpty()
    },
    restore = { saved ->
        saved.takeIf { it.isNotEmpty() }?.let { (formId, time, editingId) ->
            MealForm(
                formId = formId!!,
                time = Instant.ofEpochMilli(time!!.toLong()),
                editingId = editingId,
                draft = MealDraft(saved[3]!!, saved[4]!!, saved[5]!!, saved[6]!!, saved[7]),
            )
        }
    },
)

/** Now on today's page; midday on a day that is over. */
private fun defaultLogTime(date: LocalDate): Instant =
    if (date == LocalDate.now()) Instant.now() else date.atTime(LocalTime.NOON).atZone(ZoneId.systemDefault()).toInstant()

@Composable
internal fun FoodDayContent(
    state: FoodDayUiState,
    food: DayFood,
    unitFormatter: UnitFormatter,
    dayNavigator: @Composable () -> Unit,
    onGrantWrite: () -> Unit,
    onAdd: (Instant) -> Unit,
    onEdit: (NutritionEntry) -> Unit,
    onRemove: (NutritionEntry) -> Unit,
) {
    val timeFormatter = remember { DateTimeFormatterProvider().shortTime() }
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = FoodContentMaxWidth),
            contentPadding = PaddingValues(
                start = Spacing.lg,
                end = Spacing.lg,
                top = Spacing.sm,
                bottom = ListEndPadding,
            ),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            item(key = "day") { dayNavigator() }
            state.writeError?.let { error ->
                item(key = "writeError") {
                    Text(
                        text = error.resolve() ?: stringResource(R.string.unknown_error),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
            if (!state.canWrite) {
                item(key = "grant") {
                    InlineGrantPrompt(
                        message = stringResource(R.string.food_tracker_permission_needed),
                        actionLabel = stringResource(R.string.action_grant_permission),
                        onGrant = onGrantWrite,
                    )
                }
            }
            item(key = "energy") { EnergyCard(food, state.burnedKcal, state.exerciseKcal, unitFormatter) }
            item(key = "macros") { MacrosCard(food, unitFormatter) }
            item(key = "analysis") {
                FoodAnalysisCard(food, isToday = state.selectedDate == LocalDate.now(), unitFormatter, timeFormatter)
            }
            mealItems(food, state.canWrite, unitFormatter, timeFormatter, onAdd, onEdit, onRemove)
        }
    }
}

private fun LazyListScope.mealItems(
    food: DayFood,
    canWrite: Boolean,
    unitFormatter: UnitFormatter,
    timeFormatter: DateTimeFormatter,
    onAdd: (Instant) -> Unit,
    onEdit: (NutritionEntry) -> Unit,
    onRemove: (NutritionEntry) -> Unit,
) {
    item(key = "mealsHeading") { SectionHeading(stringResource(R.string.food_day_meals)) }
    if (food.meals.isEmpty()) {
        item(key = "noMeals") {
            Text(
                text = stringResource(R.string.food_day_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    items(food.meals, key = { "meal-${it.time.toEpochMilli()}" }) { meal ->
        MealCard(
            meal = meal,
            unitFormatter = unitFormatter,
            timeFormatter = timeFormatter,
            onAdd = { onAdd(meal.time) }.takeIf { canWrite },
            onEdit = onEdit.takeIf { canWrite },
            onRemove = onRemove,
        )
    }
}

@Composable
private fun RemoveFoodDialog(entry: NutritionEntry, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.food_day_remove_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                entry.name?.let { Text(it, style = MaterialTheme.typography.titleSmall) }
                Text(stringResource(R.string.food_day_remove_body))
            }
        },
        confirmButton = { OpenVitalsTextButton(onClick = onConfirm) { Text(stringResource(R.string.action_remove)) } },
        dismissButton = { OpenVitalsTextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}
