package tech.mmarca.openvitals.features.today

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.RemoveCircleOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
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
import tech.mmarca.openvitals.ui.theme.IconSizes
import tech.mmarca.openvitals.ui.theme.Spacing
import tech.mmarca.openvitals.ui.theme.asText
import tech.mmarca.openvitals.ui.theme.color
import tech.mmarca.openvitals.ui.theme.figureText
import tech.mmarca.openvitals.ui.theme.numberStyle

private val HeroSize = 72.sp
private val FigureSize = 28.sp
private val HeroMaxWidth = 360.dp
private val PercentScale = 0.0..100.0
private val StrainScale = 0.0..MaxStrain

/** How the user is today: recovery as the one big figure, then sleep, strain and HRV. */
@Composable
internal fun TodaySummary(
    display: TodayDisplay,
    unitFormatter: UnitFormatter,
    navigation: TodayNavigation,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.xl)) {
        RecoveryHero(
            display = display,
            onClick = { navigation.onOpenRecovery(display.day.date) },
            modifier = Modifier.align(Alignment.CenterHorizontally),
        )
        SupportFigures(display, unitFormatter, navigation)
        display.strainGap?.let { StrainGapNote(it, navigation.onOpenBodyProfile) }
    }
}

@Composable
private fun RecoveryHero(display: TodayDisplay, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val recovery = display.recovery
    Column(
        modifier = modifier
            .widthIn(max = HeroMaxWidth)
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) {}
            .padding(Spacing.sm),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        Text(text = stringResource(R.string.today_ring_recovery), style = MaterialTheme.typography.titleLarge)
        Text(
            text = figureText(
                recovery?.let { stringResource(R.string.today_percent_value, it.score) } ?: stringResource(R.string.today_value_missing),
            ),
            style = numberStyle(HeroSize),
            maxLines = 1,
        )
        if (recovery == null) {
            HeroNote(missingRecovery(display.day.rings))
        } else {
            RecoveryStatus(recovery)
            val typical = display.typical(DailyMetric.RECOVERY)?.within(PercentScale)
            NormalBand(
                value = recovery.score.toDouble(),
                typical = typical,
                scale = PercentScale,
                dotColor = recovery.band.color().asText(),
                modifier = Modifier.padding(top = Spacing.md),
            )
            HeroNote(
                when {
                    typical != null -> stringResource(R.string.today_normal_range, typical.start.roundToInt(), typical.endInclusive.roundToInt())
                    display.comparison == null -> stringResource(R.string.today_history_loading)
                    else -> stringResource(R.string.today_normal_learning)
                },
            )
        }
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
private fun HeroNote(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
    )
}

@Composable
private fun SupportFigures(display: TodayDisplay, unitFormatter: UnitFormatter, navigation: TodayNavigation) {
    val date = display.day.date
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.lg)) {
        val share = Modifier.weight(1f)
        SupportFigure(display, DailyMetric.SLEEP_SCORE, R.string.today_ring_sleep, unitFormatter, share, PercentScale) { navigation.onOpenSleep(date) }
        SupportFigure(display, DailyMetric.STRAIN, R.string.today_ring_strain, unitFormatter, share, StrainScale) { navigation.onOpenStrain(date) }
        SupportFigure(display, DailyMetric.HRV, R.string.today_hrv_label, unitFormatter, share) { navigation.onOpenMetric(DailyMetric.HRV, date) }
    }
}

/** A figure over its own usual range. Without a [scale] of its own, one is drawn around that range. */
@Composable
private fun SupportFigure(
    display: TodayDisplay,
    metric: DailyMetric,
    @StringRes label: Int,
    unitFormatter: UnitFormatter,
    modifier: Modifier = Modifier,
    scale: ClosedFloatingPointRange<Double>? = null,
    onClick: () -> Unit,
) {
    val value = display.day.metrics[metric]
    val usual = display.typical(metric)
    val drawnScale = scale ?: scaleAround(usual, value)
    val typical = usual?.within(drawnScale)
    val name = stringResource(label)
    val figure = value?.let { metric.format(it, unitFormatter) } ?: stringResource(R.string.today_value_missing)
    val typicalInWords = typical?.let {
        stringResource(R.string.trend_typical_band, metric.format(it.start, unitFormatter), metric.format(it.endInclusive, unitFormatter))
    }
    Column(
        modifier = modifier
            .clip(MaterialTheme.shapes.medium)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = listOfNotNull(name, figure, typicalInWords).joinToString(", ") }
            .padding(vertical = Spacing.sm),
    ) {
        Text(
            text = name,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
        Text(
            text = figureText(figure),
            style = numberStyle(FigureSize),
            maxLines = 1,
        )
        NormalBand(
            // On a scale drawn around the usual range, a place means nothing before there is one.
            value = value.takeIf { scale != null || typical != null },
            typical = typical,
            scale = drawnScale,
            dotColor = MaterialTheme.colorScheme.onSurface,
        )
    }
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
