package tech.mmarca.openvitals.features.today

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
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
import tech.mmarca.openvitals.ui.theme.microLabelStyle
import tech.mmarca.openvitals.ui.theme.numberStyle
import tech.mmarca.openvitals.ui.theme.uppercaseLabel

private val PercentScale = 0.0..100.0
private val StrainScale = 0.0..MaxStrain

/** One of the three figures drawn as rings, large in the summary and small in the bar. */
internal data class SummaryFigure(
    val metric: DailyMetric,
    @param:StringRes val label: Int,
    val scale: ClosedFloatingPointRange<Double>,
    val color: Color,
) {
    /** How much of the circle [value] fills. */
    fun fraction(value: Double?): Float = ((value ?: 0.0) / scale.endInclusive).toFloat()
}

/** Sleep, recovery and strain, in the order they are drawn. */
@Composable
internal fun summaryRings(display: TodayDisplay): List<SummaryFigure> = listOf(
    SummaryFigure(DailyMetric.SLEEP_SCORE, R.string.today_ring_sleep, PercentScale, BrandColors.Sleep),
    SummaryFigure(
        DailyMetric.RECOVERY,
        R.string.today_ring_recovery,
        PercentScale,
        display.recovery?.band?.color() ?: MaterialTheme.colorScheme.outline,
    ),
    SummaryFigure(DailyMetric.STRAIN, R.string.today_ring_strain, StrainScale, BrandColors.Strain),
)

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
        // No gap between the columns, only around the circles: the longest label needs the width on a narrow phone.
        Row(modifier = Modifier.fillMaxWidth()) {
            val open = listOf(navigation.onOpenSleep, navigation.onOpenRecovery, navigation.onOpenStrain)
            summaryRings(display).forEachIndexed { place, ring ->
                SummaryRing(place, display, ring, unitFormatter, Modifier.weight(1f)) { open[place](date) }
            }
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
    ring: SummaryFigure,
    unitFormatter: UnitFormatter,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val metric = ring.metric
    val scale = ring.scale
    val value = display.day.metrics[metric]
    val typical = display.typical(metric)?.within(scale)
    val name = stringResource(ring.label)
    val figure = value?.let { metric.format(it, unitFormatter) } ?: stringResource(R.string.today_value_missing)
    val typicalInWords = typical?.let {
        stringResource(R.string.trend_typical_band, metric.format(it.start, unitFormatter), metric.format(it.endInclusive, unitFormatter))
    }
    val fraction = ring.fraction(value)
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
            color = ring.color,
            modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.xs),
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
        Text(
            text = "${name.uppercaseLabel()} ›",
            style = microLabelStyle(),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.clearAndSetSemantics {},
        )
    }
}

private val FigureSize = 28.sp
private const val RingStroke = 0.07f

/** Recovery's band in a word and the usual range on one line; without a score, the reason. */
@Composable
private fun RecoveryInWords(display: TodayDisplay) {
    val recovery = display.recovery
    if (recovery == null) {
        SummaryNote(missingRecovery(display.day.rings))
        return
    }
    val typical = display.typical(DailyMetric.RECOVERY)?.within(PercentScale)
    val shown by rememberRevealed(1f, Motion.standardMillis, delayMillis = Motion.revealMillis)
    FlowRow(
        modifier = Modifier.graphicsLayer { alpha = shown },
        horizontalArrangement = Arrangement.spacedBy(Spacing.md, Alignment.CenterHorizontally),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        RecoveryStatus(recovery)
        when {
            typical != null -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                // The same mark as the thin arc in the rings, which says what that arc is.
                Box(Modifier.size(NormalMarkWidth, NormalMarkHeight).background(BrandColors.Normal, CircleShape))
                SummaryNote(stringResource(R.string.today_normal_range, typical.start.roundToInt(), typical.endInclusive.roundToInt()))
            }
            display.comparison == null -> SummaryNote(stringResource(R.string.today_history_loading))
            else -> SummaryNote(stringResource(R.string.today_normal_learning))
        }
    }
}

private val NormalMarkWidth = 16.dp
private val NormalMarkHeight = 3.dp

/** The band as an icon and a word, never by its colour alone. */
@Composable
private fun RecoveryStatus(recovery: RecoveryScore) {
    val color = recovery.band.color().asText()
    val word = stringResource(recovery.band.word)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        Icon(imageVector = recovery.band.icon, contentDescription = null, tint = color, modifier = Modifier.size(IconSizes.tiny))
        Text(
            text = if (recovery.isCalibrating) "$word · ${stringResource(R.string.today_calibrating)}" else word,
            style = MaterialTheme.typography.labelMedium,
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
            textAlign = if (gap == StrainGap.NO_ZONES) TextAlign.Start else TextAlign.Center,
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
