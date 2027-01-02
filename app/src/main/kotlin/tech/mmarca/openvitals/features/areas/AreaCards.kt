package tech.mmarca.openvitals.features.areas

import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import tech.mmarca.openvitals.R
import tech.mmarca.openvitals.core.presentation.UnitFormatter
import tech.mmarca.openvitals.domain.daily.NormScale
import tech.mmarca.openvitals.domain.daily.RatingLevel
import tech.mmarca.openvitals.ui.components.OpenVitalsCard
import tech.mmarca.openvitals.ui.theme.BrandColors
import tech.mmarca.openvitals.ui.theme.Spacing

private val ScaleHeight = 6.dp
private val ScaleGap = 2.dp
private val MarkerWidth = 3.dp
private val MarkerOverhang = 3.dp

private val VeryPoorColor = BrandColors.Low
private val PoorColor = Color(0xFFF5A564)
private val OkColor = BrandColors.Medium
private val GreatColor = BrandColors.Good
private val ExcellentColor = Color(0xFF3DBBA8)

fun RatingLevel.color(): Color = when (this) {
    RatingLevel.VERY_POOR -> VeryPoorColor
    RatingLevel.POOR -> PoorColor
    RatingLevel.OK -> OkColor
    RatingLevel.GREAT -> GreatColor
    RatingLevel.EXCELLENT -> ExcellentColor
}

@get:StringRes
val RatingLevel.labelRes: Int
    get() = when (this) {
        RatingLevel.VERY_POOR -> R.string.rating_very_poor
        RatingLevel.POOR -> R.string.rating_poor
        RatingLevel.OK -> R.string.rating_ok
        RatingLevel.GREAT -> R.string.rating_great
        RatingLevel.EXCELLENT -> R.string.rating_excellent
    }

@Composable
fun RatingLevel.label(): String = stringResource(labelRes)

/** One metric: name, today's value, the verdict, where it sits on the scale, and one tip. */
@Composable
fun AreaMetricCard(
    card: AreaCard,
    unitFormatter: UnitFormatter,
    onOpen: () -> Unit,
    onOpenBodyProfile: () -> Unit,
    modifier: Modifier = Modifier,
) {
    OpenVitalsCard(modifier = modifier.fillMaxWidth(), onClick = onOpen) {
        Column(
            modifier = Modifier.padding(Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(card.metric.titleRes),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                card.rating?.let { RatingChip(it.level) }
            }
            Text(
                text = areaValueText(card, unitFormatter) ?: stringResource(card.emptyRes ?: R.string.area_no_data),
                style = MaterialTheme.typography.headlineSmall,
            )
            secondaryValue(card, unitFormatter)?.let { SecondaryLine(it) }
            card.rating?.let { rating ->
                val rated = if (card.metric == AreaMetric.WEIGHT_BMI) card.secondary else card.value
                if (rated != null) RatingScale(rating.scale, rated, rating.level)
            }
            card.comparisonRes?.let { SecondaryLine(stringResource(it)) }
            card.tipRes?.let { Text(text = stringResource(it), style = MaterialTheme.typography.bodyMedium) }
            if (card.needsProfile) {
                SecondaryLine(stringResource(R.string.area_needs_profile))
                TextButton(onClick = onOpenBodyProfile) { Text(stringResource(R.string.area_open_profile)) }
            }
        }
    }
}

@Composable
private fun SecondaryLine(text: String) {
    Text(text = text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun RatingChip(level: RatingLevel) {
    Text(
        text = level.label(),
        style = MaterialTheme.typography.labelMedium,
        color = Color.Black,
        modifier = Modifier
            .clip(MaterialTheme.shapes.small)
            .background(level.color())
            .padding(horizontal = Spacing.sm, vertical = Spacing.xs),
    )
}

@Composable
private fun RatingScale(scale: NormScale, value: Double, level: RatingLevel) {
    val bands = scale.bandLevels()
    val position = scale.positionOf(value)
    val markerColor = MaterialTheme.colorScheme.onSurface
    val description = stringResource(R.string.area_scale_description, level.label())
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(ScaleHeight + MarkerOverhang * 2)
            .semantics { contentDescription = description },
    ) {
        val gap = ScaleGap.toPx()
        val overhang = MarkerOverhang.toPx()
        val segment = (size.width - gap * 4) / 5
        bands.forEachIndexed { index, band ->
            drawRect(
                color = band.color(),
                topLeft = Offset(index * (segment + gap), overhang),
                size = Size(segment, ScaleHeight.toPx()),
            )
        }
        val marker = MarkerWidth.toPx()
        drawRect(
            color = markerColor,
            topLeft = Offset((position * size.width - marker / 2).coerceIn(0f, size.width - marker), 0f),
            size = Size(marker, size.height),
        )
    }
}

/** A row at the end of an area tab that opens another screen. */
@Composable
fun AreaLinkRow(title: String, onClick: () -> Unit) {
    OpenVitalsCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = Spacing.lg, vertical = Spacing.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(text = title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Icon(
                imageVector = Icons.Outlined.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** The main figure; the regularity reads as a spread, "± N min". */
@Composable
private fun areaValueText(card: AreaCard, units: UnitFormatter): String? {
    val value = card.value ?: return null
    if (card.metric == AreaMetric.SLEEP_REGULARITY) {
        return stringResource(R.string.area_regularity_value, units.count(value.roundToInt()))
    }
    return formatAreaValue(card, units)
}

private fun formatAreaValue(card: AreaCard, units: UnitFormatter): String? {
    val value = card.value ?: return null
    return when (card.metric) {
        AreaMetric.SLEEP_DURATION -> units.duration((value * MillisPerHour).toLong())
        AreaMetric.SLEEP_SCORE -> "${value.toInt()}/100"
        AreaMetric.RESTORATIVE_SLEEP -> units.percent(value, decimals = 0).text
        AreaMetric.SLEEP_REGULARITY -> units.count(value.roundToInt())
        AreaMetric.RESTING_HEART_RATE -> units.heartRate(value.toLong()).text
        AreaMetric.HRV -> units.hrv(value).text
        AreaMetric.VO2_MAX -> units.vo2Max(value).text
        AreaMetric.SPO2 -> units.percent(value, decimals = 0).text
        AreaMetric.STEPS -> units.count(value.toLong())
        AreaMetric.CARDIO_LOAD -> units.count(value.toInt())
        AreaMetric.WORKOUTS -> units.count(value.toInt())
        AreaMetric.WEIGHT_BMI -> units.weight(value).text
        AreaMetric.BODY_FAT -> units.percent(value).text
        AreaMetric.CALORIES_IN -> units.energy(value).text
        AreaMetric.PROTEIN -> "${units.decimal(value, 0)} g"
    }
}

/** The figure under the main one: the BMI, the weekly target, the HRV baseline. */
@Composable
private fun secondaryValue(card: AreaCard, units: UnitFormatter): String? {
    val secondary = card.secondary ?: return null
    return when (card.metric) {
        AreaMetric.WEIGHT_BMI -> stringResource(R.string.area_bmi_value, units.decimal(secondary, 1))
        AreaMetric.HRV -> stringResource(R.string.area_hrv_baseline, units.hrv(secondary).text)
        AreaMetric.CARDIO_LOAD -> stringResource(R.string.area_cardio_target, units.count(secondary.toInt()))
        else -> null
    }
}

private const val MillisPerHour = 3_600_000.0
