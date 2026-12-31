package tech.mmarca.openvitals.features.appearance

import androidx.annotation.StringRes
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import tech.mmarca.openvitals.R
import tech.mmarca.openvitals.domain.preferences.AppVisualTheme
import tech.mmarca.openvitals.features.today.CardLabel
import tech.mmarca.openvitals.features.today.Dot
import tech.mmarca.openvitals.features.today.RingGauge
import tech.mmarca.openvitals.ui.theme.BrandColors
import tech.mmarca.openvitals.ui.theme.IconSizes
import tech.mmarca.openvitals.ui.theme.Spacing
import tech.mmarca.openvitals.ui.theme.Strokes
import tech.mmarca.openvitals.ui.theme.VisualThemePreview
import tech.mmarca.openvitals.ui.theme.numberStyle

private val PreviewRingSize = 72.dp

/** What the preview ring shows: a sample, not the user's own. */
private const val SampleRecovery = 72

/** The looks of the app, two to a row, each card drawn in the look it offers. */
@Composable
internal fun VisualThemePicker(
    selected: AppVisualTheme,
    onSelect: (AppVisualTheme) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
        CardLabel(stringResource(R.string.visual_theme_title))
        Text(
            text = stringResource(R.string.visual_theme_current, stringResource(selected.nameRes)),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Column(modifier = Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
            AppVisualTheme.entries.chunked(2).forEach { pair ->
                Row(
                    modifier = Modifier.height(IntrinsicSize.Max),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.md),
                ) {
                    pair.forEach { theme ->
                        ThemeCard(
                            theme = theme,
                            isSelected = theme == selected,
                            onSelect = { onSelect(theme) },
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                        )
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun ThemeCard(theme: AppVisualTheme, isSelected: Boolean, onSelect: () -> Unit, modifier: Modifier) {
    VisualThemePreview(theme) {
        val shape = MaterialTheme.shapes.medium
        val colors = MaterialTheme.colorScheme
        Surface(
            color = colors.surfaceContainer,
            contentColor = colors.onSurface,
            shape = shape,
            modifier = modifier
                .border(
                    width = if (isSelected) Strokes.line else Strokes.hairline,
                    color = if (isSelected) colors.primary else colors.outlineVariant,
                    shape = shape,
                )
                .clip(shape)
                .selectable(selected = isSelected, role = Role.RadioButton, onClick = onSelect),
        ) {
            Column(modifier = Modifier.padding(Spacing.md), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                Row(
                    // A sample: read aloud it would pass for the user's own recovery.
                    modifier = Modifier
                        .fillMaxWidth()
                        .clearAndSetSemantics {},
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    RingGauge(
                        fraction = SampleRecovery / 100f,
                        color = BrandColors.Good,
                        strokeShare = 0.09f,
                        modifier = Modifier.size(PreviewRingSize),
                    ) {
                        Text(
                            text = stringResource(R.string.today_percent_value, SampleRecovery),
                            style = numberStyle(18.sp),
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                        listOf(colors.primary, BrandColors.Sleep, BrandColors.Strain).forEach { Dot(it) }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stringResource(theme.nameRes),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f),
                    )
                    if (isSelected) {
                        Icon(
                            imageVector = Icons.Outlined.Check,
                            contentDescription = null,
                            tint = colors.primary,
                            modifier = Modifier.size(IconSizes.small),
                        )
                    }
                }
                Text(
                    text = stringResource(theme.descriptionRes),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            }
        }
    }
}

@get:StringRes
internal val AppVisualTheme.nameRes: Int
    get() = when (this) {
        AppVisualTheme.STANDARD -> R.string.visual_theme_standard
        AppVisualTheme.CLASSIC -> R.string.visual_theme_classic
        AppVisualTheme.OLED -> R.string.visual_theme_oled
        AppVisualTheme.NIGHT -> R.string.visual_theme_night
        AppVisualTheme.SOFT -> R.string.visual_theme_soft
        AppVisualTheme.SPORT -> R.string.visual_theme_sport
        AppVisualTheme.EDITORIAL -> R.string.visual_theme_editorial
    }

@get:StringRes
private val AppVisualTheme.descriptionRes: Int
    get() = when (this) {
        AppVisualTheme.STANDARD -> R.string.visual_theme_standard_body
        AppVisualTheme.CLASSIC -> R.string.visual_theme_classic_body
        AppVisualTheme.OLED -> R.string.visual_theme_oled_body
        AppVisualTheme.NIGHT -> R.string.visual_theme_night_body
        AppVisualTheme.SOFT -> R.string.visual_theme_soft_body
        AppVisualTheme.SPORT -> R.string.visual_theme_sport_body
        AppVisualTheme.EDITORIAL -> R.string.visual_theme_editorial_body
    }
