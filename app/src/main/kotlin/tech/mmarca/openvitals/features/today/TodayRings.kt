package tech.mmarca.openvitals.features.today

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import tech.mmarca.openvitals.R
import tech.mmarca.openvitals.domain.daily.MaxStrain
import tech.mmarca.openvitals.ui.theme.BrandColors
import tech.mmarca.openvitals.ui.theme.IconSizes
import tech.mmarca.openvitals.ui.theme.Spacing
import tech.mmarca.openvitals.ui.theme.color
import tech.mmarca.openvitals.ui.theme.microLabelStyle
import tech.mmarca.openvitals.ui.theme.figureText
import tech.mmarca.openvitals.ui.theme.numberStyle
import tech.mmarca.openvitals.ui.theme.uppercaseLabel

private val MiniRingSize = 34.dp
private const val MiniStrokeShare = 0.12f

/** One ring of the home screen: its label, figure and fill. */
private data class RingFigure(val label: String, val value: String, val fraction: Float, val color: Color, val note: String? = null) {
    /** A word is long for a ring; a figure is not. */
    val isWord: Boolean get() = value.length > LongestFigure
}

private const val LongestFigure = 5

@Composable
private fun ringFigures(display: TodayDisplay): List<RingFigure> {
    val missing = stringResource(R.string.today_value_missing)
    val sleepScore = display.day.sleepScore
    val recovery = display.recovery
    val strain = display.strain
    return listOf(
        RingFigure(
            label = stringResource(R.string.today_ring_sleep),
            value = sleepScore?.let { stringResource(R.string.today_percent_value, it) } ?: missing,
            fraction = (sleepScore ?: 0) / 100f,
            color = BrandColors.Sleep,
        ),
        RingFigure(
            label = stringResource(R.string.today_ring_recovery),
            value = recovery?.let { stringResource(R.string.today_percent_value, it.score) }
                ?: if (display.isCalibrating) stringResource(R.string.today_calibrating) else missing,
            fraction = (recovery?.score ?: 0) / 100f,
            color = recovery?.band?.color() ?: MaterialTheme.colorScheme.outline,
            note = if (recovery?.isCalibrating == true) stringResource(R.string.today_calibrating) else null,
        ),
        RingFigure(
            label = stringResource(R.string.today_ring_strain),
            value = strain?.let { formatStrain(it.strain) } ?: missing,
            fraction = ((strain?.strain ?: 0.0) / MaxStrain).toFloat(),
            color = BrandColors.Strain,
        ),
    )
}

/** Sleep, recovery and strain side by side; each opens its screen. */
@Composable
internal fun TodayRingsRow(display: TodayDisplay, navigation: TodayNavigation, modifier: Modifier = Modifier) {
    val open = listOf(navigation.onOpenSleep, navigation.onOpenRecovery, navigation.onOpenStrain)
    Row(modifier = modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.lg)) {
        ringFigures(display).forEachIndexed { index, ring ->
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(MaterialTheme.shapes.medium)
                    .clickable(role = Role.Button) { open[index](display.day.date) }
                    .semantics(mergeDescendants = true) { contentDescription = listOfNotNull(ring.label, ring.value, ring.note).joinToString(" ") },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(Spacing.sm),
            ) {
                RingGauge(fraction = ring.fraction, color = ring.color, modifier = Modifier.fillMaxWidth()) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clearAndSetSemantics {}) {
                        Text(text = figureText(ring.value), style = numberStyle(if (ring.isWord) 14.sp else 24.sp), maxLines = 1)
                        ring.note?.let {
                            Text(text = it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clearAndSetSemantics {}) {
                    Text(text = ring.label.uppercaseLabel(), style = microLabelStyle(10.sp), maxLines = 1)
                    Icon(
                        imageVector = Icons.Outlined.ChevronRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(IconSizes.tiny),
                    )
                }
            }
        }
    }
}

/** The rings again, small, held at the top once the big ones have scrolled away. */
@Composable
internal fun MiniRingsBar(display: TodayDisplay, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = Spacing.lg, vertical = Spacing.sm)
            // The rings themselves are further up for a screen reader.
            .clearAndSetSemantics {},
        horizontalArrangement = Arrangement.SpaceEvenly,
    ) {
        val missing = stringResource(R.string.today_value_missing)
        ringFigures(display).forEach { ring ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                RingGauge(
                    fraction = ring.fraction,
                    color = ring.color,
                    modifier = Modifier.width(MiniRingSize),
                    strokeShare = MiniStrokeShare,
                ) {}
                Text(text = if (ring.isWord) missing else ring.value, style = numberStyle(16.sp), modifier = Modifier.padding(start = Spacing.sm))
            }
        }
    }
}
