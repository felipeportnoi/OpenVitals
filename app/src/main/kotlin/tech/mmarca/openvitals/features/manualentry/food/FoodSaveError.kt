package tech.mmarca.openvitals.features.manualentry.food

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import tech.mmarca.openvitals.R
import tech.mmarca.openvitals.core.presentation.ScreenError
import tech.mmarca.openvitals.ui.components.InlineGrantPrompt

/** Why the open form was not saved, and what to do. The form keeps what was typed. */
@Composable
internal fun FoodSaveError(error: ScreenError?, onGrant: () -> Unit) {
    when (error) {
        null -> Unit
        ScreenError.PermissionDenied -> KeptInView(error) {
            InlineGrantPrompt(
                message = stringResource(R.string.food_save_needs_permission),
                actionLabel = stringResource(R.string.action_grant_permission),
                onGrant = onGrant,
            )
        }
        else -> KeptInView(error) {
            val invalid = (error as? ScreenError.Text)?.messageRes?.takeIf { it in InvalidInputMessages }
            FormErrorText(stringResource(invalid ?: R.string.food_save_retry))
        }
    }
}

/** About the values themselves: trying again as they are would not help. */
private val InvalidInputMessages = setOf(R.string.food_paste_invalid, R.string.food_invalid_amount)

@Composable
internal fun FormErrorText(text: String) {
    Text(text = text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
}

/** Scrolls [content] into view when [key] changes: with the keyboard open it can start below the edge. */
@Composable
internal fun KeptInView(key: Any, content: @Composable () -> Unit) {
    val requester = remember { BringIntoViewRequester() }
    LaunchedEffect(key) { requester.bringIntoView() }
    Column(modifier = Modifier.bringIntoViewRequester(requester).testTag("food_form_message")) { content() }
}
