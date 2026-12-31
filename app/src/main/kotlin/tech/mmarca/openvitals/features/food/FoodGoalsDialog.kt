package tech.mmarca.openvitals.features.food

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import tech.mmarca.healthcalculations.insights.MetricDailyGoalKey
import tech.mmarca.openvitals.R
import tech.mmarca.openvitals.core.presentation.UnitFormatter
import tech.mmarca.openvitals.domain.daily.FoodGoals
import tech.mmarca.openvitals.domain.daily.Macro
import tech.mmarca.openvitals.domain.daily.MacroSplit
import tech.mmarca.openvitals.domain.daily.WholePercent
import tech.mmarca.openvitals.features.today.ForwardChevron
import tech.mmarca.openvitals.ui.components.OpenVitalsTextButton
import tech.mmarca.openvitals.ui.theme.LayoutMetrics
import tech.mmarca.openvitals.ui.theme.Spacing
import tech.mmarca.openvitals.ui.theme.numberStyle

private val EnergyKey = MetricDailyGoalKey.CALORIES_IN_KCAL

/** What the dialog shows: the goals in a list, or one of them being typed. */
private enum class GoalsPage { LIST, ENERGY, SPLIT }

/** The energy goal, the percent of it each macro takes, and whether exercise adds to it. */
@Composable
internal fun FoodGoalsDialog(
    goals: FoodGoals,
    includesExercise: Boolean,
    unitFormatter: UnitFormatter,
    onDismiss: () -> Unit,
    onSave: (FoodGoals, Boolean) -> Unit,
) {
    var edited by remember { mutableStateOf(goals) }
    var withExercise by remember { mutableStateOf(includesExercise) }
    var page by remember { mutableStateOf(GoalsPage.LIST) }
    val toList = { page = GoalsPage.LIST }
    when (page) {
        GoalsPage.LIST -> AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text(stringResource(R.string.food_day_goals_title)) },
            text = {
                GoalsList(
                    goals = edited,
                    withExercise = withExercise,
                    unitFormatter = unitFormatter,
                    onOpen = { page = it },
                    onExercise = { withExercise = it },
                )
            },
            confirmButton = {
                OpenVitalsTextButton(onClick = { onSave(edited, withExercise) }) { Text(stringResource(R.string.action_save)) }
            },
            dismissButton = { OpenVitalsTextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
        )
        GoalsPage.ENERGY -> EnergyPage(edited.energyKcal, unitFormatter, toList) {
            edited = edited.copy(energyKcal = it)
            toList()
        }
        GoalsPage.SPLIT -> SplitPage(edited, toList) {
            edited = edited.copy(split = it)
            toList()
        }
    }
}

@Composable
private fun GoalsList(
    goals: FoodGoals,
    withExercise: Boolean,
    unitFormatter: UnitFormatter,
    onOpen: (GoalsPage) -> Unit,
    onExercise: (Boolean) -> Unit,
) {
    Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
        GoalRow(
            label = stringResource(R.string.food_day_energy),
            detail = null,
            value = unitFormatter.energy(goals.energyKcal).text,
            onClick = { onOpen(GoalsPage.ENERGY) },
        )
        Macro.entries.forEach { macro ->
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            GoalRow(
                label = stringResource(macro.labelRes),
                detail = stringResource(R.string.food_day_grams, goals.macros.gramsOf(macro).roundToInt()),
                value = stringResource(R.string.today_percent_value, goals.split.percentOf(macro)),
                onClick = { onOpen(GoalsPage.SPLIT) },
            )
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .toggleable(value = withExercise, role = Role.Switch, onValueChange = onExercise)
                .padding(vertical = Spacing.md),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.food_goals_exercise),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(text = stringResource(R.string.food_goals_exercise_note), style = MaterialTheme.typography.bodySmall)
            }
            Switch(checked = withExercise, onCheckedChange = null)
        }
    }
}

@Composable
private fun GoalRow(label: String, detail: String?, value: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = LayoutMetrics.minTouchTarget)
            .padding(vertical = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
            if (detail != null) Text(text = detail, style = MaterialTheme.typography.bodySmall)
        }
        Text(text = value, style = numberStyle(16.sp), color = MaterialTheme.colorScheme.onSurface)
        ForwardChevron()
    }
}

@Composable
private fun EnergyPage(energyKcal: Double, unitFormatter: UnitFormatter, onBack: () -> Unit, onDone: (Double) -> Unit) {
    var typed by remember { mutableStateOf(energyKcal.roundToInt().toString()) }
    val value = typed.toDoubleOrNull()?.takeIf { it in EnergyKey.minValue..EnergyKey.maxValue }
    PageDialog(
        title = stringResource(R.string.food_day_energy),
        onBack = onBack,
        onDone = value?.let { { onDone(it) } },
    ) {
        NumberField(
            value = typed,
            label = stringResource(R.string.food_day_energy),
            suffix = "kcal",
            hint = stringResource(
                R.string.food_goals_energy_hint,
                unitFormatter.count(EnergyKey.minValue.roundToInt()),
                unitFormatter.count(EnergyKey.maxValue.roundToInt()),
            ),
            isError = value == null,
            onChange = { typed = it },
        )
    }
}

/** The three percents together: one alone cannot change while they have to make 100. */
@Composable
private fun SplitPage(goals: FoodGoals, onBack: () -> Unit, onDone: (MacroSplit) -> Unit) {
    var typed by remember { mutableStateOf(Macro.entries.associateWith { goals.split.percentOf(it).toString() }) }
    fun percent(macro: Macro) = typed.getValue(macro).toIntOrNull() ?: 0
    val split = MacroSplit(percent(Macro.CARBS), percent(Macro.PROTEIN), percent(Macro.FAT))
    PageDialog(
        title = stringResource(R.string.food_goals_split_title),
        onBack = onBack,
        onDone = if (split.isWhole) ({ onDone(split) }) else null,
    ) {
        val macros = split.macrosOf(goals.energyKcal)
        Macro.entries.forEach { macro ->
            NumberField(
                value = typed.getValue(macro),
                label = stringResource(macro.labelRes),
                suffix = "%",
                hint = stringResource(R.string.food_day_grams, macros.gramsOf(macro).roundToInt()),
                isError = false,
                onChange = { typed = typed + (macro to it) },
            )
        }
        val missing = WholePercent - split.total
        Text(
            text = when {
                missing > 0 -> stringResource(R.string.food_goals_split_under, split.total, missing)
                missing < 0 -> stringResource(R.string.food_goals_split_over, split.total, -missing)
                else -> stringResource(R.string.food_goals_split_whole)
            },
            style = MaterialTheme.typography.bodyMedium,
            color = if (missing == 0) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error,
        )
    }
}

/** One page over the list; [onDone] is null while what is typed cannot be a goal. */
@Composable
private fun PageDialog(title: String, onBack: () -> Unit, onDone: (() -> Unit)?, content: @Composable () -> Unit) {
    AlertDialog(
        onDismissRequest = onBack,
        title = { Text(title) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(Spacing.md),
            ) { content() }
        },
        confirmButton = {
            OpenVitalsTextButton(onClick = { onDone?.invoke() }, enabled = onDone != null) {
                Text(stringResource(android.R.string.ok))
            }
        },
        dismissButton = { OpenVitalsTextButton(onClick = onBack) { Text(stringResource(R.string.action_cancel)) } },
    )
}

@Composable
private fun NumberField(
    value: String,
    label: String,
    suffix: String,
    hint: String,
    isError: Boolean,
    onChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = value,
        onValueChange = { text -> if (text.length <= MaxDigits && text.all { it in '0'..'9' }) onChange(text) },
        label = { Text(label) },
        suffix = { Text(suffix) },
        supportingText = { Text(hint) },
        isError = isError,
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = Modifier.fillMaxWidth(),
    )
}

private const val MaxDigits = 4

private val Macro.labelRes: Int
    get() = when (this) {
        Macro.CARBS -> R.string.food_day_carbs
        Macro.PROTEIN -> R.string.food_day_protein
        Macro.FAT -> R.string.food_day_fat
    }
