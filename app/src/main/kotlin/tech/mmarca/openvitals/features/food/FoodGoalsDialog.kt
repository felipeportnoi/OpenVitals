package tech.mmarca.openvitals.features.food

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import tech.mmarca.healthcalculations.insights.MetricDailyGoalKey
import tech.mmarca.openvitals.R
import tech.mmarca.openvitals.core.presentation.UnitFormatter
import tech.mmarca.openvitals.domain.daily.FoodGoals
import tech.mmarca.openvitals.domain.daily.splitMacros
import tech.mmarca.openvitals.ui.components.OpenVitalsTextButton
import tech.mmarca.openvitals.ui.theme.Spacing
import tech.mmarca.openvitals.ui.theme.numberStyle

private val FigureWidth = 88.dp

/** Macros move by this much; their goals start from round numbers. */
private const val MacroStep = 5.0

/** The energy goal and the macros, which follow it until one is changed by hand. */
@Composable
internal fun FoodGoalsDialog(
    goals: FoodGoals,
    unitFormatter: UnitFormatter,
    onDismiss: () -> Unit,
    onSave: (FoodGoals) -> Unit,
) {
    var edited by remember { mutableStateOf(goals) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.food_day_goals_title)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(Spacing.md),
            ) {
                val macros = edited.macros
                GoalStepper(
                    label = stringResource(R.string.food_day_energy),
                    value = edited.energyKcal,
                    key = MetricDailyGoalKey.CALORIES_IN_KCAL,
                    text = { unitFormatter.energy(it).text },
                    onChange = { edited = FoodGoals(it, splitMacros(it)) },
                )
                val grams = @Composable { value: Double -> stringResource(R.string.food_day_grams, value.roundToInt()) }
                GoalStepper(
                    label = stringResource(R.string.food_day_carbs),
                    value = macros.carbs,
                    key = MetricDailyGoalKey.CARBS_GRAMS,
                    step = MacroStep,
                    text = grams,
                    onChange = { edited = edited.copy(macros = macros.copy(carbs = it)) },
                )
                GoalStepper(
                    label = stringResource(R.string.food_day_protein),
                    value = macros.protein,
                    key = MetricDailyGoalKey.PROTEIN_GRAMS,
                    step = MacroStep,
                    text = grams,
                    onChange = { edited = edited.copy(macros = macros.copy(protein = it)) },
                )
                GoalStepper(
                    label = stringResource(R.string.food_day_fat),
                    value = macros.fat,
                    key = MetricDailyGoalKey.FAT_GRAMS,
                    step = MacroStep,
                    text = grams,
                    onChange = { edited = edited.copy(macros = macros.copy(fat = it)) },
                )
                Text(
                    text = stringResource(R.string.food_day_goals_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            OpenVitalsTextButton(onClick = { onSave(edited) }) { Text(stringResource(R.string.action_save)) }
        },
        dismissButton = {
            OpenVitalsTextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}

@Composable
private fun GoalStepper(
    label: String,
    value: Double,
    key: MetricDailyGoalKey,
    text: @Composable (Double) -> String,
    onChange: (Double) -> Unit,
    step: Double = key.step,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(text = label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        FilledTonalIconButton(onClick = { onChange(key.normalize(value - step)) }, enabled = value > key.minValue) {
            Icon(Icons.Outlined.Remove, contentDescription = stringResource(R.string.food_day_cd_less, label))
        }
        Text(
            text = text(value),
            style = numberStyle(16.sp),
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(min = FigureWidth),
        )
        FilledTonalIconButton(onClick = { onChange(key.normalize(value + step)) }, enabled = value < key.maxValue) {
            Icon(Icons.Outlined.Add, contentDescription = stringResource(R.string.food_day_cd_more, label))
        }
    }
}
