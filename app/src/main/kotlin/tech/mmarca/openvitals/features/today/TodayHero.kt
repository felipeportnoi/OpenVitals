package tech.mmarca.openvitals.features.today

import androidx.annotation.StringRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
import tech.mmarca.openvitals.ui.components.OpenVitalsTextButton
import tech.mmarca.openvitals.ui.theme.DayTone
import tech.mmarca.openvitals.ui.theme.Motion
import tech.mmarca.openvitals.ui.theme.Radii
import tech.mmarca.openvitals.ui.theme.Spacing
import tech.mmarca.openvitals.ui.theme.animationDuration
import tech.mmarca.openvitals.ui.theme.color
import tech.mmarca.openvitals.ui.theme.dayTone
import tech.mmarca.openvitals.ui.theme.figureText
import tech.mmarca.openvitals.ui.theme.microLabelStyle
import tech.mmarca.openvitals.ui.theme.numberStyle
import tech.mmarca.openvitals.ui.theme.uppercaseLabel

private val PercentScale = 0.0..100.0
private val StrainScale = 0.0..MaxStrain

/** One of the three figures drawn as rings, large at the top and small in the bar. */
internal data class SummaryFigure(
    val metric: DailyMetric,
    @param:StringRes val label: Int,
    val scale: ClosedFloatingPointRange<Double>,
) {
    /** How much of the circle [value] fills. */
    fun fraction(value: Double?): Float = ((value ?: 0.0) / scale.endInclusive).toFloat()
}

/** Sleep, recovery and strain, in the order they are drawn. */
internal val SummaryFigures = listOf(
    SummaryFigure(DailyMetric.SLEEP_SCORE, R.string.today_ring_sleep, PercentScale),
    SummaryFigure(DailyMetric.RECOVERY, R.string.today_ring_recovery, PercentScale),
    SummaryFigure(DailyMetric.STRAIN, R.string.today_ring_strain, StrainScale),
)

/** What the rings and the day's pill are drawn over on the day's colour. */
internal val HeroShade = Color.Black.copy(alpha = 0.2f)
private val HeroUsual = Color.White.copy(alpha = 0.5f)

/** How far the first cards climb over the foot of the coloured top. */
internal val HeroOverlap = Spacing.xxl

/** The colour of the day's recovery, passing from one day's to the next's. */
@Composable
internal fun animatedDayTone(display: TodayDisplay?): DayTone {
    val tone = display?.recovery?.band.dayTone()
    val spec = tween<Color>(animationDuration(Motion.standardMillis))
    val top by animateColorAsState(tone.top, spec, label = "tone top")
    val bottom by animateColorAsState(tone.bottom, spec, label = "tone bottom")
    return DayTone(top, bottom)
}

/** The day's colour from edge to edge, round at its foot. Everything on it is white. */
@Composable
internal fun HeroGround(tone: DayTone, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    CompositionLocalProvider(LocalContentColor provides Color.White) {
        Column(
            modifier = modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(listOf(tone.top, tone.bottom)),
                    RoundedCornerShape(bottomStart = Radii.xl, bottomEnd = Radii.xl),
                )
                .padding(horizontal = Spacing.lg)
                .padding(bottom = HeroOverlap + Spacing.md),
            content = content,
        )
    }
}

/**
 * How the user is today, on the colour of their recovery: the band in words with the day's tip, then
 * sleep, recovery and strain as three rings. [day] goes above, [dataTime] below.
 */
@Composable
internal fun TodayHero(
    display: TodayDisplay,
    tone: DayTone,
    unitFormatter: UnitFormatter,
    navigation: TodayNavigation,
    modifier: Modifier = Modifier,
    day: @Composable () -> Unit = {},
    dataTime: @Composable () -> Unit = {},
) {
    val date = display.day.date
    HeroGround(tone, modifier) {
        day()
        HeroWords(display)
        // No gap between the columns, only around the circles: the longest label needs the width on a narrow phone.
        Row(modifier = Modifier.fillMaxWidth().padding(vertical = Spacing.lg)) {
            val open = listOf(navigation.onOpenSleep, navigation.onOpenRecovery, navigation.onOpenStrain)
            SummaryFigures.forEachIndexed { place, ring ->
                SummaryRing(place, display, ring, unitFormatter, Modifier.weight(1f)) { open[place](date) }
            }
        }
        if (display.recovery != null) UsualRecovery(display)
        display.strainGap?.let { StrainGapNote(it, navigation.onOpenBodyProfile) }
        dataTime()
    }
}

/** Recovery's band as the headline, with the tip that comes from it; without a score, the reason. */
@Composable
private fun HeroWords(display: TodayDisplay) {
    val recovery = display.recovery
    Column(modifier = Modifier.padding(top = Spacing.sm), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        if (recovery == null) {
            Text(text = missingRecovery(display.day.rings), style = MaterialTheme.typography.titleLarge)
            return@Column
        }
        Text(text = stringResource(recovery.band.word), style = MaterialTheme.typography.headlineMedium)
        display.coaching?.let { CoachTip(it) }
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
            color = Color.White,
            track = HeroShade,
            usualColor = HeroUsual,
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
private const val RingStroke = 0.1f

/** The recovery the user is used to, beside the mark the rings draw it with. */
@Composable
private fun UsualRecovery(display: TodayDisplay) {
    val typical = display.typical(DailyMetric.RECOVERY)?.within(PercentScale)
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm, Alignment.CenterHorizontally),
    ) {
        if (typical != null) Box(Modifier.size(NormalMarkWidth, NormalMarkHeight).background(HeroUsual, CircleShape))
        val usual = when {
            typical != null -> stringResource(R.string.today_normal_range, typical.start.roundToInt(), typical.endInclusive.roundToInt())
            display.comparison == null -> stringResource(R.string.today_history_loading)
            else -> stringResource(R.string.today_normal_learning)
        }
        Text(
            text = if (display.recovery?.isCalibrating == true) "${stringResource(R.string.today_calibrating)} · $usual" else usual,
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

private val NormalMarkWidth = 16.dp
private val NormalMarkHeight = 3.dp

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
            textAlign = if (gap == StrainGap.NO_ZONES) TextAlign.Start else TextAlign.Center,
            modifier = Modifier.weight(1f),
        )
        if (gap == StrainGap.NO_ZONES) {
            OpenVitalsTextButton(onClick = onOpenBodyProfile) {
                Text(stringResource(R.string.today_open_body_profile), color = Color.White)
            }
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
