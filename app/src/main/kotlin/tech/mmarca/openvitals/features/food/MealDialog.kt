package tech.mmarca.openvitals.features.food

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import java.time.Instant
import java.time.ZoneId
import tech.mmarca.openvitals.R
import tech.mmarca.openvitals.core.presentation.ScreenError
import tech.mmarca.openvitals.features.manualentry.ManualEntryTimestampFields
import tech.mmarca.openvitals.features.manualentry.food.FoodSaveError
import tech.mmarca.openvitals.ui.components.OpenVitalsTextButton
import tech.mmarca.openvitals.ui.theme.Spacing

/** The meal form while it is open. [formId] and [editingId] are as in [MealToSave]. */
data class MealForm(
    val formId: String,
    val time: Instant,
    val draft: MealDraft = MealDraft(),
    val editingId: String? = null,
)

/**
 * A meal as its title and macros; the energy follows them until it is typed over. The caller
 * closes the form once the meal is saved, so a failed save keeps what was typed.
 */
@Composable
internal fun MealDialog(
    form: MealForm,
    isSaving: Boolean,
    saveError: ScreenError?,
    onChange: (MealForm) -> Unit,
    onGrantWrite: () -> Unit,
    onDismiss: () -> Unit,
    onSave: (MealToSave) -> Unit,
    onPaste: () -> Unit,
    onOpenSavedFoods: () -> Unit,
) {
    val draft = form.draft
    val defaultTitle = stringResource(
        defaultMealTitleRes(form.time.atZone(ZoneId.systemDefault()).toLocalTime()),
    )
    val nutrientValues = draft.nutrientValues
    val isNew = form.editingId == null
    AlertDialog(
        modifier = Modifier.imePadding(),
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (isNew) R.string.meal_form_new else R.string.meal_form_edit)) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(Spacing.sm),
            ) {
                FoodSaveError(saveError, onGrantWrite)
                MealFields(
                    draft = draft,
                    defaultTitle = defaultTitle,
                    focusTitle = isNew,
                    enabled = !isSaving,
                    onChange = { onChange(form.copy(draft = it)) },
                )
                ManualEntryTimestampFields(
                    timestamp = form.time,
                    enabled = !isSaving,
                    onTimestampChanged = { onChange(form.copy(time = it)) },
                    modifier = Modifier.fillMaxWidth(),
                )
                if (isNew) {
                    Text(
                        text = stringResource(R.string.meal_form_other_ways),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OpenVitalsTextButton(onClick = onPaste, enabled = !isSaving, modifier = Modifier.testTag("meal_paste")) {
                        Text(stringResource(R.string.food_paste_action))
                    }
                    OpenVitalsTextButton(onClick = onOpenSavedFoods, enabled = !isSaving) {
                        Text(stringResource(R.string.food_catalog_saved_outside))
                    }
                }
            }
        },
        confirmButton = {
            OpenVitalsTextButton(
                onClick = {
                    nutrientValues?.let {
                        onSave(MealToSave(form.formId, draft.title.trim().ifEmpty { defaultTitle }, form.time, it, form.editingId))
                    }
                },
                enabled = !isSaving && nutrientValues != null,
                modifier = Modifier.testTag("meal_save"),
            ) { Text(stringResource(R.string.action_save)) }
        },
        dismissButton = { OpenVitalsTextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

@Composable
private fun MealFields(
    draft: MealDraft,
    defaultTitle: String,
    focusTitle: Boolean,
    enabled: Boolean,
    onChange: (MealDraft) -> Unit,
) {
    val titleFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { if (focusTitle) runCatching { titleFocus.requestFocus() } }
    OutlinedTextField(
        value = draft.title,
        onValueChange = { onChange(draft.copy(title = it)) },
        label = { Text(stringResource(R.string.meal_form_title)) },
        placeholder = { Text(defaultTitle) },
        singleLine = true,
        enabled = enabled,
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.Sentences,
            imeAction = ImeAction.Next,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .focusRequester(titleFocus)
            .testTag("meal_title"),
    )
    AmountField(draft.protein, R.string.meal_form_protein, "meal_protein", enabled) { onChange(draft.copy(protein = it)) }
    AmountField(draft.carbs, R.string.meal_form_carbs, "meal_carbs", enabled) { onChange(draft.copy(carbs = it)) }
    AmountField(draft.fat, R.string.meal_form_fat, "meal_fat", enabled) { onChange(draft.copy(fat = it)) }
    AmountField(
        value = draft.energyText,
        labelRes = R.string.meal_form_energy,
        tag = "meal_energy",
        enabled = enabled,
        imeAction = ImeAction.Done,
        note = if (draft.energy == null) {
            stringResource(R.string.meal_form_energy_auto)
        } else {
            stringResource(R.string.meal_form_energy_macros, draft.kcalFromMacros)
        },
    ) { onChange(draft.copy(energy = it)) }
}

@Composable
private fun AmountField(
    value: String,
    labelRes: Int,
    tag: String,
    enabled: Boolean,
    imeAction: ImeAction = ImeAction.Next,
    note: String? = null,
    onChange: (String) -> Unit,
) {
    val isError = mealAmount(value) == null
    val supporting = if (isError) stringResource(R.string.meal_form_invalid) else note
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(stringResource(labelRes)) },
        supportingText = supporting?.let { { Text(it) } },
        isError = isError,
        singleLine = true,
        enabled = enabled,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = imeAction),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(tag),
    )
}
