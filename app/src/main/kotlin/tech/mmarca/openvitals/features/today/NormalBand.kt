package tech.mmarca.openvitals.features.today

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.dp
import tech.mmarca.openvitals.ui.theme.BrandColors

private val BandHeight = 16.dp
private val TrackHeight = 4.dp
private val RangeHeight = 8.dp
private val DotRadius = 6.dp
private val DotGap = 2.dp

/** How much of the usual range's width is left on each side of it, on a scale with no ends of its own. */
private const val ScaleMargin = 0.75

/**
 * The app's mark, DESIGN.md "Assinatura visual": the user's usual range on a line, and today as a dot.
 * Always as tall, so the page does not move when the range arrives. Says nothing to a screen reader:
 * whoever draws it says the range in words.
 */
@Composable
internal fun NormalBand(
    value: Double?,
    typical: ClosedFloatingPointRange<Double>?,
    scale: ClosedFloatingPointRange<Double>,
    dotColor: Color,
    modifier: Modifier = Modifier,
) {
    val track = MaterialTheme.colorScheme.surfaceContainerHighest
    val page = MaterialTheme.colorScheme.background
    Canvas(modifier = modifier.fillMaxWidth().height(BandHeight)) {
        val trackThick = TrackHeight.toPx()
        drawRoundRect(track, Offset(0f, (size.height - trackThick) / 2), Size(size.width, trackThick), CornerRadius(trackThick / 2))
        typical?.let { range(scale.shareOf(it.start), scale.shareOf(it.endInclusive)) }
        value?.let {
            val radius = DotRadius.toPx()
            val center = Offset(radius + (size.width - 2 * radius) * scale.shareOf(it), size.height / 2)
            drawCircle(page, radius + DotGap.toPx(), center)
            drawCircle(dotColor, radius, center)
        }
    }
}

/** From [from] to [to], shares of the width that a dot's middle can reach. */
private fun DrawScope.range(from: Float, to: Float) {
    val inset = DotRadius.toPx()
    val span = size.width - 2 * inset
    val thick = RangeHeight.toPx()
    drawRoundRect(
        color = BrandColors.Normal,
        topLeft = Offset(inset + span * from, (size.height - thick) / 2),
        size = Size(maxOf(span * (to - from), thick), thick),
        cornerRadius = CornerRadius(thick / 2),
    )
}

/** Where [value] falls on this scale, 0 to 1; past an end is that end. */
internal fun ClosedFloatingPointRange<Double>.shareOf(value: Double): Float {
    val width = endInclusive - start
    return if (width <= 0.0) 0f else ((value - start) / width).coerceIn(0.0, 1.0).toFloat()
}

/** A scale for a figure that has none, such as HRV: the usual range with room around it, and today's value inside. */
internal fun scaleAround(typical: ClosedFloatingPointRange<Double>?, value: Double?): ClosedFloatingPointRange<Double> {
    val range = typical ?: value?.let { it..it } ?: return 0.0..1.0
    val margin = maxOf((range.endInclusive - range.start) * ScaleMargin, 1.0)
    val low = minOf(range.start - margin, value ?: range.start)
    val high = maxOf(range.endInclusive + margin, value ?: range.endInclusive)
    return low.coerceAtLeast(0.0)..high
}
