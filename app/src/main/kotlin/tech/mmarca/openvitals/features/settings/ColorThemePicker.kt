package tech.mmarca.openvitals.features.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import tech.mmarca.openvitals.R
import tech.mmarca.openvitals.domain.preferences.AppColorTheme
import tech.mmarca.openvitals.domain.preferences.AppVisualTheme
import tech.mmarca.openvitals.ui.theme.Emphasis
import tech.mmarca.openvitals.ui.theme.LayoutMetrics
import tech.mmarca.openvitals.ui.theme.Spacing
import tech.mmarca.openvitals.ui.theme.colorScheme

private val SwatchSize = 36.dp
private val SelectedRingWidth = 2.dp

/** One circle per accent palette, the chosen one ringed and checked. Dimmed while dynamic color replaces it. */
@Composable
internal fun ColorThemePicker(
    selected: AppColorTheme,
    visualTheme: AppVisualTheme,
    onSelect: (AppColorTheme) -> Unit,
    enabled: Boolean,
    modifier: Modifier = Modifier,
) {
    // The swatches show the palette as it would look in the mode on screen now.
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    Column(modifier = modifier.padding(top = Spacing.md)) {
        Text(text = stringResource(R.string.settings_color_theme_title), style = MaterialTheme.typography.titleSmall)
        Text(
            text = stringResource(R.string.settings_color_theme_body),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = Spacing.xs),
        )
        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = Spacing.sm)
                .alpha(if (enabled) 1f else Emphasis.disabled)
                .selectableGroup(),
        ) {
            AppColorTheme.entries.forEach { theme ->
                val name = stringResource(theme.labelRes)
                val swatchDescription = stringResource(R.string.settings_color_theme_swatch, name)
                val scheme = theme.colorScheme(dark, visualTheme)
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(LayoutMetrics.minTouchTarget)
                        .selectable(
                            selected = theme == selected,
                            enabled = enabled,
                            role = Role.RadioButton,
                            onClick = { onSelect(theme) },
                        )
                        .semantics { contentDescription = swatchDescription },
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(SwatchSize)
                            .background(scheme.primary, CircleShape)
                            .then(
                                if (theme == selected) {
                                    Modifier.border(SelectedRingWidth, MaterialTheme.colorScheme.onSurface, CircleShape)
                                } else {
                                    Modifier
                                },
                            ),
                    ) {
                        if (theme == selected) {
                            Icon(imageVector = Icons.Outlined.Check, contentDescription = null, tint = scheme.onPrimary)
                        }
                    }
                }
            }
        }
    }
}

@get:StringRes
internal val AppColorTheme.labelRes: Int
    get() = when (this) {
        AppColorTheme.DEFAULT -> R.string.settings_color_theme_default
        AppColorTheme.OCEAN -> R.string.settings_color_theme_ocean
        AppColorTheme.FOREST -> R.string.settings_color_theme_forest
        AppColorTheme.SUNSET -> R.string.settings_color_theme_sunset
        AppColorTheme.GRAPE -> R.string.settings_color_theme_grape
        AppColorTheme.GRAPHITE -> R.string.settings_color_theme_graphite
    }
