package tech.mmarca.openvitals.features.food

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.abs
import kotlin.math.roundToInt
import tech.mmarca.openvitals.R
import tech.mmarca.openvitals.core.presentation.UnitFormatter
import tech.mmarca.openvitals.domain.daily.DayFood
import tech.mmarca.openvitals.domain.daily.DayPart
import tech.mmarca.openvitals.domain.daily.FoodAdvice
import tech.mmarca.openvitals.domain.daily.FoodPace
import tech.mmarca.openvitals.domain.daily.TimedMeal
import tech.mmarca.openvitals.domain.daily.dayPart
import tech.mmarca.openvitals.domain.model.NutritionEntry
import tech.mmarca.openvitals.features.nutrition.NutritionEntryEditKind
import tech.mmarca.openvitals.features.nutrition.editKind
import tech.mmarca.openvitals.features.today.CardLabel
import tech.mmarca.openvitals.features.today.Dot
import tech.mmarca.openvitals.features.today.RingGauge
import tech.mmarca.openvitals.features.today.localTime
import tech.mmarca.openvitals.ui.components.OpenVitalsCard
import tech.mmarca.openvitals.ui.theme.BrandColors
import tech.mmarca.openvitals.ui.theme.IconSizes
import tech.mmarca.openvitals.ui.theme.Spacing
import tech.mmarca.openvitals.ui.theme.numberStyle

private val EnergyRingSize = 148.dp
private val MacroRingSize = 76.dp

/** Eaten, left and the goal around a ring, over what the day spent. */
@Composable
internal fun EnergyCard(food: DayFood, burnedKcal: Double?, exerciseKcal: Double?, unitFormatter: UnitFormatter) {
    val left = food.leftKcal
    OpenVitalsCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(Spacing.lg),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            CardLabel(stringResource(R.string.food_day_energy), Modifier.fillMaxWidth())
            Row(verticalAlignment = Alignment.CenterVertically) {
                SideFigure(food.energyKcal, stringResource(R.string.food_day_eaten), unitFormatter, Modifier.weight(1f))
                RingGauge(
                    fraction = (food.energyKcal / food.goals.energyKcal.coerceAtLeast(1.0)).toFloat(),
                    color = if (left < 0) BrandColors.Attention else BrandColors.Energy,
                    strokeShare = 0.08f,
                    modifier = Modifier.size(EnergyRingSize),
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(text = unitFormatter.count(abs(left).roundToInt()), style = numberStyle(32.sp))
                        SmallText(stringResource(if (left < 0) R.string.food_day_over else R.string.food_day_left))
                    }
                }
                SideFigure(food.goals.energyKcal, stringResource(R.string.food_day_goal), unitFormatter, Modifier.weight(1f))
            }
            if (exerciseKcal != null && exerciseKcal >= 1.0) {
                SmallText(stringResource(R.string.food_day_goal_exercise, unitFormatter.energy(exerciseKcal).text))
            }
            if (burnedKcal != null) {
                val balance = (food.energyKcal - burnedKcal).roundToInt()
                SmallText(
                    stringResource(
                        R.string.food_day_burned,
                        unitFormatter.energy(burnedKcal).text,
                        (if (balance > 0) "+" else if (balance < 0) "−" else "") + unitFormatter.count(abs(balance)),
                    ),
                )
            }
        }
    }
}

@Composable
private fun SideFigure(value: Double, label: String, unitFormatter: UnitFormatter, modifier: Modifier) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text = unitFormatter.count(value.roundToInt()), style = numberStyle(22.sp))
        SmallText(label)
    }
}

@Composable
private fun SmallText(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = modifier,
    )
}

/** The three macros, each a ring of its goal. */
@Composable
internal fun MacrosCard(food: DayFood, unitFormatter: UnitFormatter) {
    OpenVitalsCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
            CardLabel(stringResource(R.string.food_day_macros))
            Row {
                val each = Modifier.weight(1f)
                val eaten = food.macros
                val goal = food.goals.macros
                MacroRing(R.string.food_day_carbs, eaten.carbs, goal.carbs, BrandColors.Carbs, unitFormatter, each)
                MacroRing(R.string.food_day_protein, eaten.protein, goal.protein, BrandColors.Protein, unitFormatter, each)
                MacroRing(R.string.food_day_fat, eaten.fat, goal.fat, BrandColors.Fat, unitFormatter, each)
            }
        }
    }
}

@Composable
private fun MacroRing(
    label: Int,
    eaten: Double,
    goal: Double,
    color: Color,
    unitFormatter: UnitFormatter,
    modifier: Modifier,
) {
    val share = eaten / goal.coerceAtLeast(1.0)
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Dot(color)
            Text(
                text = stringResource(label),
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.padding(start = Spacing.xs),
            )
        }
        RingGauge(
            fraction = share.toFloat(),
            color = color,
            strokeShare = 0.1f,
            modifier = Modifier.size(MacroRingSize),
        ) {
            Text(
                text = stringResource(R.string.today_percent_value, (share * 100).roundToInt()),
                style = numberStyle(15.sp),
            )
        }
        SmallText(
            stringResource(
                R.string.food_day_macro_of_goal,
                unitFormatter.count(eaten.roundToInt()),
                unitFormatter.count(goal.roundToInt()),
            ),
        )
    }
}

/** The day read back in a few sentences. */
@Composable
internal fun FoodAnalysisCard(
    food: DayFood,
    isToday: Boolean,
    unitFormatter: UnitFormatter,
    timeFormatter: DateTimeFormatter,
) {
    OpenVitalsCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
            Row {
                CardLabel(stringResource(R.string.food_day_analysis), Modifier.weight(1f))
                if (food.meals.isNotEmpty()) {
                    CardLabel(pluralStringResource(R.plurals.food_day_meal_count, food.meals.size, food.meals.size))
                }
            }
            Text(
                text = analysisText(food, isToday, unitFormatter, timeFormatter),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

@Composable
private fun analysisText(
    food: DayFood,
    isToday: Boolean,
    unitFormatter: UnitFormatter,
    timeFormatter: DateTimeFormatter,
): String {
    val analysis = food.analysis
        ?: return stringResource(if (isToday) R.string.food_day_nothing_today else R.string.food_day_nothing_that_day)
    val percent = { share: Double -> (share * 100).roundToInt() }
    val sentences = mutableListOf(
        stringResource(
            R.string.food_day_summary,
            unitFormatter.energy(food.energyKcal).text,
            percent(analysis.energyShare),
            food.macros.protein.roundToInt(),
            food.goals.macros.protein.roundToInt(),
        ),
        stringResource(
            when (analysis.advice) {
                FoodAdvice.PROTEIN_BEHIND -> R.string.food_day_advice_protein
                FoodAdvice.FAT_OVER -> R.string.food_day_advice_fat
                FoodAdvice.ENERGY_OVER -> R.string.food_day_advice_energy
                FoodAdvice.BALANCED -> R.string.food_day_advice_balanced
            },
        ),
    )
    analysis.timing?.let { timing ->
        sentences += stringResource(
            when (timing.pace) {
                FoodPace.BEHIND -> R.string.food_day_pace_behind
                FoodPace.ON_TRACK -> R.string.food_day_pace_on_track
                FoodPace.AHEAD -> R.string.food_day_pace_ahead
            },
            Instant.now().localTime(timeFormatter),
            percent(timing.expected),
        )
        timing.sinceLastMeal?.let {
            sentences += stringResource(R.string.food_day_since_last, unitFormatter.duration(it.toMillis()))
        }
    }
    if (analysis.underFuelled) sentences += stringResource(R.string.food_day_hard_day)
    return sentences.joinToString(" ")
}

private val DayPart.labelRes: Int
    get() = when (this) {
        DayPart.MORNING -> R.string.food_day_morning
        DayPart.AFTERNOON -> R.string.food_day_afternoon
        DayPart.EVENING -> R.string.food_day_evening
        DayPart.NIGHT -> R.string.food_day_night
    }

/** What was eaten at one time; [onAdd] logs more at that same time, [onEdit] opens a meal typed here. */
@Composable
internal fun MealCard(
    meal: TimedMeal,
    unitFormatter: UnitFormatter,
    timeFormatter: DateTimeFormatter,
    onAdd: (() -> Unit)?,
    onEdit: ((NutritionEntry) -> Unit)?,
    onRemove: (NutritionEntry) -> Unit,
) {
    val time = meal.time.localTime(timeFormatter)
    OpenVitalsCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(vertical = Spacing.md)) {
            Row(
                modifier = Modifier.padding(start = Spacing.lg, end = Spacing.md),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(text = time, style = numberStyle(20.sp))
                        SmallText(
                            " · " + stringResource(dayPart(meal.time.atZone(ZoneId.systemDefault()).toLocalTime()).labelRes),
                        )
                    }
                    SmallText(unitFormatter.energy(meal.energyKcal).text)
                }
                if (onAdd != null) {
                    FilledTonalIconButton(onClick = onAdd) {
                        Icon(Icons.Outlined.Add, contentDescription = stringResource(R.string.food_day_cd_add, time))
                    }
                }
            }
            meal.entries.forEach { entry ->
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant,
                    modifier = Modifier.padding(top = Spacing.sm),
                )
                FoodRow(
                    entry = entry,
                    unitFormatter = unitFormatter,
                    onEdit = onEdit?.takeIf { entry.isEditableMeal }?.let { edit -> { edit(entry) } },
                    onRemove = { onRemove(entry) }.takeIf { entry.canRemove },
                )
            }
        }
    }
}

/** Another app's record is its own to delete, and a drink goes with its water, from the drinks screen. */
private val NutritionEntry.canRemove: Boolean
    get() = id.isNotBlank() && isLoggedInOpenVitals && editKind() != NutritionEntryEditKind.DRINK

@Composable
private fun FoodRow(
    entry: NutritionEntry,
    unitFormatter: UnitFormatter,
    onEdit: (() -> Unit)?,
    onRemove: (() -> Unit)?,
) {
    val name = entry.name?.takeIf { it.isNotBlank() } ?: stringResource(R.string.food_day_unnamed)
    val grams = { value: Double? -> unitFormatter.count((value ?: 0.0).roundToInt()) }
    Row(
        modifier = Modifier
            .clickable(
                enabled = onEdit != null,
                onClickLabel = stringResource(R.string.action_edit),
                role = Role.Button.takeIf { onEdit != null },
                onClick = { onEdit?.invoke() },
            )
            .padding(start = Spacing.lg, end = Spacing.xs, top = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = name, style = MaterialTheme.typography.bodyMedium)
            Text(
                text = stringResource(
                    R.string.food_day_item_macros,
                    grams(entry.carbsGrams),
                    grams(entry.proteinGrams),
                    grams(entry.fatGrams),
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(
            text = unitFormatter.count((entry.energyKcal ?: 0.0).roundToInt()),
            style = numberStyle(16.sp),
            modifier = Modifier.padding(end = if (onRemove == null) Spacing.lg else Spacing.xs),
        )
        if (onRemove != null) {
            IconButton(onClick = onRemove) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = stringResource(R.string.food_day_cd_remove, name),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(IconSizes.small),
                )
            }
        }
    }
}
