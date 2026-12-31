package tech.mmarca.openvitals.features.today

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.RemoveCircleOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import tech.mmarca.openvitals.R
import tech.mmarca.openvitals.core.presentation.UnitFormatter
import tech.mmarca.openvitals.domain.daily.DailyMetric
import tech.mmarca.openvitals.domain.daily.DayRings
import tech.mmarca.openvitals.domain.daily.MaxStrain
import tech.mmarca.openvitals.domain.daily.MinHrvNights
import tech.mmarca.openvitals.domain.daily.RecoveryBand
import tech.mmarca.openvitals.domain.daily.RecoveryGap
import tech.mmarca.openvitals.domain.daily.RecoveryScore
import tech.mmarca.openvitals.ui.components.OpenVitalsTextButton
import tech.mmarca.openvitals.ui.theme.BrandColors
import tech.mmarca.openvitals.ui.theme.IconSizes
import tech.mmarca.openvitals.ui.theme.Motion
import tech.mmarca.openvitals.ui.theme.Spacing
import tech.mmarca.openvitals.ui.theme.asText
import tech.mmarca.openvitals.ui.theme.color
import tech.mmarca.openvitals.ui.theme.figureText
import tech.mmarca.openvitals.ui.theme.numberStyle

private val PercentScale = 0.0..100.0
private val StrainScale = 0.0..MaxStrain

/** How the user is today: sleep, recovery and strain as three rings, then what recovery's figure means. */
@Composable
internal fun TodaySummary(
    display: TodayDisplay,
    unitFormatter: UnitFormatter,
    navigation: TodayNavigation,
    modifier: Modifier = Modifier,
) {
    val date = display.day.date
    Column(
        modifier = modifier.fillMaxWidth().padding(vertical = Spacing.sm),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.lg),
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
            val share = Modifier.weight(1f)
            val recoveryColor = display.recovery?.band?.color() ?: MaterialTheme.colorScheme.outline
            SummaryRing(0, display, DailyMetric.SLEEP_SCORE, R.string.today_ring_sleep, PercentScale, BrandColors.Sleep, unitFormatter, share) { navigation.onOpenSleep(date) }
            SummaryRing(1, display, DailyMetric.RECOVERY, R.string.today_ring_recovery, PercentScale, recoveryColor, unitFormatter, share) { navigation.onOpenRecovery(date) }
            SummaryRing(2, display, DailyMetric.STRAIN, R.string.today_ring_strain, StrainScale, BrandColors.Strain, unitFormatter, share) { navigation.onOpenStrain(date) }
        }
        RecoveryInWords(display)
        display.strainGap?.let { StrainGapNote(it, navigation.onOpenBodyProfile) }
    }
}

/** One figure in its ring, with the user's usual range as a thin arc inside. */
@Composable
private fun SummaryRing(
    place: Int,
    display: TodayDisplay,
    metric: DailyMetric,
    @StringRes label: Int,
    scale: ClosedFloatingPointRange<Double>,
    color: Color,
    unitFormatter: UnitFormatter,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val value = display.day.metrics[metric]
    val typical = display.typical(metric)?.within(scale)
    val name = stringResource(label)
    val figure = value?.let { metric.format(it, unitFormatter) } ?: stringResource(R.string.today_value_missing)
    val typicalInWords = typical?.let {
        stringResource(R.string.trend_typical_band, metric.format(it.start, unitFormatter), metric.format(it.endInclusive, unitFormatter))
    }
    val fraction = ((value ?: 0.0) / scale.endInclusive).toFloat()
    val delay = place * Motion.pressMillis
    val counted by rememberRevealed(fraction, delayMillis = delay)
    Column(
        modifier = modifier
            .clip(MaterialTheme.shapes.medium)
            .springClickable(onClick)
            .semantics(mergeDescendants = true) { contentDescription = listOfNotNull(name, figure, typicalInWords).joinToString(", ") },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        RingGauge(
            fraction = fraction,
            delayMillis = delay,
            color = color,
            modifier = Modifier.fillMaxWidth(),
            strokeShare = RingStroke,
            usual = typical?.let { (it.start / scale.endInclusive).toFloat()..(it.endInclusive / scale.endInclusive).toFloat() },
        ) {
            Text(
                // Counts with its ring; the last step is the figure itself, never a rounded copy of it.
                text = figureText(if (value == null || counted == fraction) figure else metric.format(counted * scale.endInclusive, unitFormatter)),
                style = numberStyle(FigureSize),
                maxLines = 1,
                modifier = Modifier.clearAndSetSemantics {},
            )
        }
        Text(text = name, style = MaterialTheme.typography.titleSmall, maxLines = 1, modifier = Modifier.clearAndSetSemantics {})
    }
}

private val FigureSize = 28.sp
private const val RingStroke = 0.085f

/** Recovery's band in a word and the usual range; without a score, the reason. */
@Composable
private fun RecoveryInWords(display: TodayDisplay) {
    val recovery = display.recovery
    if (recovery == null) {
        SummaryNote(missingRecovery(display.day.rings))
        return
    }
    val typical = display.typical(DailyMetric.RECOVERY)?.within(PercentScale)
    val shown by rememberRevealed(1f, Motion.standardMillis, delayMillis = Motion.revealMillis)
    Column(
        modifier = Modifier.graphicsLayer { alpha = shown },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        RecoveryStatus(recovery)
        SummaryNote(
            when {
                typical != null -> stringResource(R.string.today_normal_range, typical.start.roundToInt(), typical.endInclusive.roundToInt())
                display.comparison == null -> stringResource(R.string.today_history_loading)
                else -> stringResource(R.string.today_normal_learning)
            },
        )
    }
}

/** The band as an icon and a word, never by its colour alone. */
@Composable
private fun RecoveryStatus(recovery: RecoveryScore) {
    val color = recovery.band.color().asText()
    val word = stringResource(recovery.band.word)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        Icon(imageVector = recovery.band.icon, contentDescription = null, tint = color, modifier = Modifier.size(IconSizes.small))
        Text(
            text = if (recovery.isCalibrating) "$word · ${stringResource(R.string.today_calibrating)}" else word,
            style = MaterialTheme.typography.titleMedium,
            color = color,
        )
    }
}

@Composable
private fun SummaryNote(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
    )
}

/** Why strain is missing, and what fixes it where something does. */
@Composable
private fun StrainGapNote(gap: StrainGap, onOpenBodyProfile: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = stringResource(
                when (gap) {
                    StrainGap.NO_HEART_RATE -> R.string.today_strain_missing_samples
                    StrainGap.NO_ZONES -> R.string.today_strain_missing_zones
                    StrainGap.CALIBRATING -> R.string.today_strain_calibrating
                },
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        if (gap == StrainGap.NO_ZONES) {
            OpenVitalsTextButton(onClick = onOpenBodyProfile) { Text(stringResource(R.string.today_open_body_profile)) }
        }
    }
}

/** Why [rings] have no recovery, in a sentence. */
@Composable
internal fun missingRecovery(rings: DayRings): String = when (rings.recoveryGap) {
    RecoveryGap.CALIBRATING -> stringResource(R.string.ring_recovery_calibrating, rings.vitals.earlierHrvRmssdMs.size, MinHrvNights)
    RecoveryGap.NO_SLEEP -> stringResource(R.string.ring_recovery_no_sleep)
    RecoveryGap.NO_HRV, null -> stringResource(R.string.ring_recovery_no_hrv)
}

/** The day's figures on one line, held at the top once the big ones have scrolled away. */
@Composable
internal fun SummaryBar(display: TodayDisplay, unitFormatter: UnitFormatter, modifier: Modifier = Modifier) {
    val figures = listOf(
        R.string.today_ring_recovery to DailyMetric.RECOVERY,
        R.string.today_ring_sleep to DailyMetric.SLEEP_SCORE,
        R.string.today_ring_strain to DailyMetric.STRAIN,
    )
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = Spacing.lg, vertical = Spacing.sm)
            // The figures themselves are further up for a screen reader.
            .clearAndSetSemantics {},
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        figures.forEach { (label, metric) ->
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                Text(
                    text = stringResource(label),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.alignByBaseline(),
                )
                Text(
                    text = display.day.metrics[metric]?.let { metric.format(it, unitFormatter) } ?: stringResource(R.string.today_value_missing),
                    style = numberStyle(16.sp),
                    modifier = Modifier.alignByBaseline(),
                )
            }
        }
    }
}

private fun TodayDisplay.typical(metric: DailyMetric): ClosedFloatingPointRange<Double>? = comparison?.standings?.get(metric)?.typical

/** A mean and its spread can pass the ends of a scale; a figure cannot. */
private fun ClosedFloatingPointRange<Double>.within(scale: ClosedFloatingPointRange<Double>): ClosedFloatingPointRange<Double> =
    start.coerceIn(scale)..endInclusive.coerceIn(scale)

@get:StringRes
private val RecoveryBand.word: Int
    get() = when (this) {
        RecoveryBand.GREEN -> R.string.today_recovery_high
        RecoveryBand.YELLOW -> R.string.today_recovery_medium
        RecoveryBand.RED -> R.string.today_recovery_low
    }

private val RecoveryBand.icon: ImageVector
    get() = when (this) {
        RecoveryBand.GREEN -> Icons.Outlined.CheckCircle
        RecoveryBand.YELLOW -> Icons.Outlined.RemoveCircleOutline
        RecoveryBand.RED -> Icons.Outlined.ErrorOutline
    }
