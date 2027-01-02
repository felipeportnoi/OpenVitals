package tech.mmarca.openvitals.features.stats

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import tech.mmarca.openvitals.R
import tech.mmarca.openvitals.domain.daily.DailyMetric
import tech.mmarca.openvitals.features.today.labelRes
import tech.mmarca.openvitals.ui.theme.Spacing

/** Which figures the tab shows first. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HighlightsSheet(
    selected: Set<DailyMetric>,
    onChange: (Set<DailyMetric>) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Text(
            text = stringResource(R.string.today_panel_customize_body),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(horizontal = Spacing.xl, vertical = Spacing.sm),
        )
        LazyColumn(modifier = Modifier.navigationBarsPadding()) {
            items(DailyMetric.entries) { metric ->
                val isSelected = metric in selected
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .toggleable(value = isSelected, role = Role.Checkbox) { checked ->
                            onChange(if (checked) selected + metric else selected - metric)
                        }
                        .padding(horizontal = Spacing.xl, vertical = Spacing.md),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(metric.labelRes),
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.weight(1f),
                    )
                    Checkbox(checked = isSelected, onCheckedChange = null)
                }
            }
        }
    }
}
