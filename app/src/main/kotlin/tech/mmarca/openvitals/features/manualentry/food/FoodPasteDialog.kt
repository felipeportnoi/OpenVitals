package tech.mmarca.openvitals.features.manualentry.food

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import java.time.Instant
import kotlinx.coroutines.launch
import tech.mmarca.openvitals.R
import tech.mmarca.openvitals.core.presentation.UnitFormatter
import tech.mmarca.openvitals.core.presentation.setSensitiveText
import tech.mmarca.openvitals.domain.insights.ClaudeMealParser
import tech.mmarca.openvitals.domain.insights.PastedMealItem
import tech.mmarca.openvitals.features.manualentry.ManualEntryTimestampFields
import tech.mmarca.openvitals.ui.components.OpenVitalsOutlinedButton
import tech.mmarca.openvitals.ui.components.OpenVitalsTextButton
import tech.mmarca.openvitals.ui.theme.Spacing

private val PasteFieldMinHeight = 120.dp

/**
 * Paste a chat reply listing foods and their macros, see what was read, and log every item.
 * The instructions button copies the prompt that asks the chat for the line format the parser reads.
 */
@Composable
internal fun FoodPasteDialog(
    unitFormatter: UnitFormatter,
    enabled: Boolean,
    onDismiss: () -> Unit,
    onSave: (List<PastedMealItem>, Instant) -> Unit,
    initialTime: Instant? = null,
) {
    var text by rememberSaveable { mutableStateOf("") }
    var entryTime by remember { mutableStateOf(initialTime ?: Instant.now()) }
    var copied by remember { mutableStateOf(false) }
    val meal = remember(text) { ClaudeMealParser.parse(text) }
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val prompt = stringResource(R.string.food_paste_prompt, ClaudeMealParser.CanonicalExample)
    val promptLabel = stringResource(R.string.food_paste_copy_prompt)

    AlertDialog(
        modifier = Modifier.imePadding(),
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.food_paste_title)) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(Spacing.md),
            ) {
                Text(
                    text = stringResource(R.string.food_paste_help),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OpenVitalsOutlinedButton(
                    onClick = {
                        scope.launch { copied = clipboard.setSensitiveText(promptLabel, prompt) }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("food_paste_copy_prompt"),
                ) {
                    Text(stringResource(if (copied) R.string.food_paste_prompt_copied else R.string.food_paste_copy_prompt))
                }
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text(stringResource(R.string.food_paste_field)) },
                    minLines = 4,
                    enabled = enabled,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = PasteFieldMinHeight)
                        .testTag("food_paste_field"),
                )
                PastedMealPreview(meal.items, meal.skippedLines, unitFormatter)
                ManualEntryTimestampFields(
                    timestamp = entryTime,
                    enabled = enabled,
                    onTimestampChanged = { entryTime = it },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            OpenVitalsTextButton(
                onClick = { onSave(meal.items, entryTime) },
                enabled = enabled && meal.items.isNotEmpty(),
                modifier = Modifier.testTag("food_paste_save"),
            ) {
                Text(pluralStringResource(R.plurals.food_paste_save, meal.items.size, meal.items.size))
            }
        },
        dismissButton = {
            OpenVitalsTextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}

@Composable
private fun PastedMealPreview(
    items: List<PastedMealItem>,
    skippedLines: Int,
    unitFormatter: UnitFormatter,
) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        items.forEach { item ->
            Text(text = item.name, style = MaterialTheme.typography.titleSmall)
            Text(
                text = macroSummary(item.energyKcal, item.proteinGrams, item.carbsGrams, item.fatGrams, unitFormatter),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (items.size > 1) {
            Text(
                text = stringResource(
                    R.string.food_paste_total,
                    macroSummary(
                        items.sumOf { it.energyKcal },
                        items.sumOf { it.proteinGrams },
                        items.sumOf { it.carbsGrams },
                        items.sumOf { it.fatGrams },
                        unitFormatter,
                    ),
                ),
                style = MaterialTheme.typography.labelLarge,
            )
        }
        if (skippedLines > 0) {
            Text(
                text = pluralStringResource(R.plurals.food_paste_skipped, skippedLines, skippedLines),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
    }
}

@Composable
private fun macroSummary(
    kcal: Double,
    protein: Double,
    carbs: Double,
    fat: Double,
    unitFormatter: UnitFormatter,
): String = stringResource(
    R.string.food_paste_macros,
    unitFormatter.energy(kcal).text,
    unitFormatter.decimal(protein, 1),
    unitFormatter.decimal(carbs, 1),
    unitFormatter.decimal(fat, 1),
)
