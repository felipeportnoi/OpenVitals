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
import tech.mmarca.openvitals.domain.daily.Macro
import tech.mmarca.openvitals.ui.components.OpenVitalsTextButton
import tech.mmarca.openvitals.ui.theme.Spacing
import tech.mmarca.openvitals.ui.theme.numberStyle

private val FigureWidth = 88.dp

/** Macros move by this much. */
private const val MacroStep = 5.0

/** The energy goal and the macros that share it: raising one lowers the others. */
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
                GoalStepper(
                    label = stringResource(R.string.food_day_energy),
                    value = unitFormatter.energy(edited.energyKcal).text,
                    detail = null,
                    current = edited,
                    less = edited.withEnergy(EnergyKey.normalize(edited.energyKcal - EnergyKey.step)),
                    more = edited.withEnergy(EnergyKey.normalize(edited.energyKcal + EnergyKey.step)),
                    onChange = { edited = it },
                )
                Macro.entries.forEach { macro ->
                    val grams = edited.macros.gramsOf(macro)
                    GoalStepper(
                        label = stringResource(macro.labelRes),
                        value = stringResource(R.string.food_day_grams, grams.roundToInt()),
                        detail = stringResource(
                            R.string.today_percent_value,
                            (edited.macros.energyOf(macro) / edited.energyKcal * 100).roundToInt(),
                        ),
                        current = edited,
                        less = edited.withMacro(macro, grams - MacroStep),
                        more = edited.withMacro(macro, grams + MacroStep),
                        onChange = { edited = it },
                    )
                }
                Text(
                    text = stringResource(
                        R.string.food_day_goals_sum,
                        unitFormatter.count(edited.macros.energyKcal.roundToInt()),
                        unitFormatter.energy(edited.energyKcal).text,
                    ),
                    style = MaterialTheme.typography.bodyMedium,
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

private val EnergyKey = MetricDailyGoalKey.CALORIES_IN_KCAL

private val Macro.labelRes: Int
    get() = when (this) {
        Macro.CARBS -> R.string.food_day_carbs
        Macro.PROTEIN -> R.string.food_day_protein
        Macro.FAT -> R.string.food_day_fat
    }

/** One goal between the goals a tap on either side gives; a side that changes nothing is off. */
@Composable
private fun GoalStepper(
    label: String,
    value: String,
    detail: String?,
    current: FoodGoals,
    less: FoodGoals,
    more: FoodGoals,
    onChange: (FoodGoals) -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = label, style = MaterialTheme.typography.bodyMedium)
            if (detail != null) Text(text = detail, style = MaterialTheme.typography.bodySmall)
        }
        FilledTonalIconButton(onClick = { onChange(less) }, enabled = less != current) {
            Icon(Icons.Outlined.Remove, contentDescription = stringResource(R.string.food_day_cd_less, label))
        }
        Text(
            text = value,
            style = numberStyle(16.sp),
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(min = FigureWidth),
        )
        FilledTonalIconButton(onClick = { onChange(more) }, enabled = more != current) {
            Icon(Icons.Outlined.Add, contentDescription = stringResource(R.string.food_day_cd_more, label))
        }
    }
}
