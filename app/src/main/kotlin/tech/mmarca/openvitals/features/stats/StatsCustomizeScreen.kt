package tech.mmarca.openvitals.features.stats

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.DragHandle
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.ReorderableLazyListState
import sh.calvin.reorderable.rememberReorderableLazyListState
import tech.mmarca.openvitals.R
import tech.mmarca.openvitals.features.rings.Gutter
import tech.mmarca.openvitals.features.today.SectionHeading
import tech.mmarca.openvitals.ui.components.OpenVitalsTextButton
import tech.mmarca.openvitals.ui.theme.BrandColors
import tech.mmarca.openvitals.ui.theme.IconSizes
import tech.mmarca.openvitals.ui.theme.Spacing

/** What a row of the customize screen can do to its statistic. */
internal data class StatsCustomizeActions(
    val setShown: (StatEntry, Boolean) -> Unit,
    val setFeatured: (StatEntry, Boolean) -> Unit,
    val move: (StatEntry, StatEntry) -> Unit,
    val reset: () -> Unit,
)

@Composable
fun StatsCustomizeScreen(viewModel: StatsCustomizeViewModel) {
    val layout by viewModel.layout.collectAsStateWithLifecycle()
    StatsCustomizeContent(layout, StatsCustomizeActions(viewModel::setShown, viewModel::setFeatured, viewModel::move, viewModel::reset))
}

/** Every statistic once: the featured first, then by section, what is off at the end of its own. */
@Composable
internal fun StatsCustomizeContent(layout: StatsLayout, actions: StatsCustomizeActions) {
    val listState = rememberLazyListState()
    val reorderState = rememberReorderableLazyListState(listState) { from, to ->
        val entry = AllStats.firstOrNull { it.id == from.key }
        val target = AllStats.firstOrNull { it.id == to.key }
        if (entry != null && target != null) actions.move(entry, target)
    }
    var askReset by rememberSaveable { mutableStateOf(false) }
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxWidth().widthIn(max = ContentMaxWidth),
            contentPadding = PaddingValues(top = Spacing.sm, bottom = Spacing.xl),
        ) {
            item(key = "intro") {
                Text(
                    text = stringResource(R.string.stats_customize_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Gutter,
                )
            }
            if (layout.featured.isNotEmpty()) {
                item(key = "featured") { SectionHeading(stringResource(R.string.stats_highlights), Gutter.animateItem()) }
                rows(layout.featured, layout, reorderState, actions)
            }
            for (section in StatsSection.entries) {
                val shown = layout.shownIn(section)
                val hidden = layout.hiddenIn(section)
                if (shown.isEmpty() && hidden.isEmpty()) continue
                item(key = section) { SectionHeading(stringResource(section.titleRes), Gutter.animateItem()) }
                rows(shown, layout, reorderState, actions)
                rows(hidden, layout, reorderState, actions)
            }
            item(key = "reset") {
                OpenVitalsTextButton(onClick = { askReset = true }, modifier = Gutter.padding(top = Spacing.lg)) {
                    Text(stringResource(R.string.stats_customize_reset))
                }
            }
        }
    }
    if (askReset) {
        AlertDialog(
            onDismissRequest = { askReset = false },
            title = { Text(stringResource(R.string.stats_customize_reset)) },
            text = { Text(stringResource(R.string.stats_customize_reset_body)) },
            confirmButton = {
                OpenVitalsTextButton(onClick = { askReset = false; actions.reset() }) { Text(stringResource(R.string.stats_customize_reset_confirm)) }
            },
            dismissButton = { OpenVitalsTextButton(onClick = { askReset = false }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}

private fun LazyListScope.rows(
    entries: List<StatEntry>,
    layout: StatsLayout,
    reorderState: ReorderableLazyListState,
    actions: StatsCustomizeActions,
) = entries.forEachIndexed { index, entry ->
    item(key = entry.id) {
        val isOn = entry !in layout.hidden
        ReorderableItem(reorderState, key = entry.id, enabled = isOn) { isDragging ->
            CustomizeRow(
                entry = entry,
                isOn = isOn,
                isFeatured = entry in layout.featured,
                isDragging = isDragging,
                handle = Modifier.draggableHandle(enabled = isOn),
                onMoveUp = entries.getOrNull(index - 1)?.takeIf { isOn }?.let { { actions.move(entry, it) } },
                onMoveDown = entries.getOrNull(index + 1)?.takeIf { isOn }?.let { { actions.move(entry, it) } },
                actions = actions,
            )
        }
    }
}

@Composable
private fun CustomizeRow(
    entry: StatEntry,
    isOn: Boolean,
    isFeatured: Boolean,
    isDragging: Boolean,
    handle: Modifier,
    onMoveUp: (() -> Unit)?,
    onMoveDown: (() -> Unit)?,
    actions: StatsCustomizeActions,
) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val name = entry.label()
    val strength by animateFloatAsState(if (isOn) 1f else OffAlpha, label = "strength")
    val moves = listOfNotNull(
        onMoveUp?.let { stringResource(R.string.workout_plan_move_up) to it },
        onMoveDown?.let { stringResource(R.string.workout_plan_move_down) to it },
    )
    val featureLabel = stringResource(if (isFeatured) R.string.stats_customize_unfeature else R.string.stats_customize_feature, name)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(if (isDragging) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.background)
            .heightIn(min = RowHeight)
            .then(Gutter)
            .semantics { customActions = moves.map { (label, move) -> CustomAccessibilityAction(label) { move(); true } } },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(entry.icon, contentDescription = null, tint = muted, modifier = Modifier.size(IconSizes.medium).alpha(strength))
        Text(
            text = name,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f).padding(horizontal = Spacing.md).alpha(strength),
        )
        IconToggleButton(checked = isFeatured, onCheckedChange = { actions.setFeatured(entry, it) }) {
            Icon(
                imageVector = if (isFeatured) Icons.Filled.Star else Icons.Outlined.StarOutline,
                contentDescription = featureLabel,
                tint = if (isFeatured) BrandColors.Attention else muted,
            )
        }
        Switch(checked = isOn, onCheckedChange = { actions.setShown(entry, it) }, modifier = Modifier.semantics { contentDescription = name })
        Box(modifier = handle.size(HandleSize), contentAlignment = Alignment.CenterEnd) {
            if (isOn) Icon(Icons.Outlined.DragHandle, contentDescription = null, tint = muted)
        }
    }
}

private val ContentMaxWidth = 720.dp
private val RowHeight = 56.dp
private val HandleSize = 48.dp
private const val OffAlpha = 0.5f
