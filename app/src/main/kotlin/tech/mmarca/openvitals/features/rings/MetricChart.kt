package tech.mmarca.openvitals.features.rings

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import tech.mmarca.openvitals.R
import tech.mmarca.openvitals.domain.daily.DailyMetric
import tech.mmarca.openvitals.domain.daily.MetricTrend
import tech.mmarca.openvitals.domain.daily.TrendSpan
import tech.mmarca.openvitals.domain.daily.recoveryBand
import tech.mmarca.openvitals.features.today.color
import tech.mmarca.openvitals.ui.theme.BrandColors
import tech.mmarca.openvitals.ui.theme.Emphasis
import tech.mmarca.openvitals.ui.theme.Spacing
import tech.mmarca.openvitals.ui.theme.Strokes
import tech.mmarca.openvitals.ui.theme.color
import tech.mmarca.openvitals.ui.theme.microLabelStyle
import tech.mmarca.openvitals.ui.theme.numberStyle

private val FigureHeight = 18.dp
private val WidestBar = 26.dp

/** A metric that never comes near zero: drawn as a line over its own span, since bars would all look alike. */
internal val DailyMetric.isLine: Boolean
    get() = this in setOf(
        DailyMetric.HRV,
        DailyMetric.RESTING_HEART_RATE,
        DailyMetric.RESPIRATORY_RATE,
        DailyMetric.OXYGEN_SATURATION,
        DailyMetric.SKIN_TEMPERATURE,
        DailyMetric.SLEEP_EFFICIENCY,
    )

/** The chart's bottom and top for [values]: from zero for bars, a little past the values for a line. */
internal fun chartScale(isLine: Boolean, values: List<Double>): ClosedFloatingPointRange<Double> {
    val top = values.maxOrNull() ?: 1.0
    if (!isLine) return 0.0..(top * 1.1).coerceAtLeast(1.0)
    val bottom = values.minOrNull() ?: 0.0
    val pad = ((top - bottom) * 0.2).coerceAtLeast(0.5)
    return (bottom - pad)..(top + pad)
}

/**
 * [trend] as bars or a line over the user's normal range. The last day stands out and the others
 * are quiet; a day without data is a hole in the line. [detailed] names the range and rules the
 * average across. A week names each day and writes each figure over it.
 * [valueText] writes a figure short enough to stand on a point.
 */
@Composable
internal fun MetricChart(
    trend: MetricTrend,
    labels: List<String>,
    valueText: (Double) -> String,
    description: String,
    height: Dp,
    modifier: Modifier = Modifier,
    detailed: Boolean = false,
) {
    val measurer = rememberTextMeasurer()
    val scheme = MaterialTheme.colorScheme
    val labelStyle = microLabelStyle(10.sp).copy(color = scheme.onSurfaceVariant)
    val normalLabel = stringResource(R.string.chart_your_normal)
    val valueStyle = numberStyle(10.sp).copy(color = scheme.onSurface)
    val showValues = trend.span == TrendSpan.WEEK
    val scale = remember(trend, detailed) {
        val band = trend.typical?.takeIf { trend.metric.isLine }
        chartScale(
            trend.metric.isLine,
            trend.points.mapNotNull { it.value } + listOfNotNull(band?.start, band?.endInclusive),
        )
    }
    val metric = trend.metric
    val colors = MaterialTheme.colorScheme.outlineVariant to metric.group.color
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .semantics { contentDescription = description },
    ) {
        val plot = Plot(
            top = if (showValues) FigureHeight.toPx() + Spacing.xs.toPx() else Spacing.xs.toPx(),
            bottom = size.height - Spacing.xl.toPx(),
            scale = scale,
            slot = size.width / trend.points.size,
        )
        // Its edges would cut through the figures written over bars.
        normalRange(trend, plot, edges = detailed && metric.isLine)
        if (detailed) frame(trend, plot, grid = colors.first, accent = colors.second)
        if (metric.isLine) line(trend, plot, colors.second) else bars(trend, plot, colors.second)
        trend.points.forEachIndexed { index, point ->
            val center = plot.x(index)
            labels.getOrNull(index)?.takeIf { it.isNotEmpty() }?.let {
                text(measurer.measure(it, labelStyle), center, plot.bottom + Spacing.xs.toPx())
            }
            point.value?.takeIf { showValues }?.let {
                val lift = FigureHeight.toPx() + if (metric.isLine) Spacing.xs.toPx() else 0f
                text(measurer.measure(valueText(it), valueStyle), center, plot.y(it) - lift)
            }
        }
        val normal = trend.typical?.takeIf { detailed }
        if (normal != null) {
            val name = measurer.measure(normalLabel, labelStyle)
            // Clear of the marks: under the range of a line, over that of bars. The caption names it where neither fits.
            val top = if (metric.isLine) plot.y(normal.start) else plot.y(normal.endInclusive) - name.size.height
            val fits = if (metric.isLine) top + name.size.height <= plot.bottom else !showValues && top >= 0f
            if (fits) drawText(name, topLeft = Offset(0f, top))
        }
    }
}

private class Plot(
    val top: Float,
    val bottom: Float,
    val scale: ClosedFloatingPointRange<Double>,
    val slot: Float,
) {
    fun x(index: Int): Float = slot * (index + 0.5f)

    fun y(value: Double): Float {
        val share = ((value - scale.start) / (scale.endInclusive - scale.start)).coerceIn(0.0, 1.0)
        return bottom - (share * (bottom - top)).toFloat()
    }
}

/** The user's normal, drawn the same in every chart. */
private fun DrawScope.normalRange(trend: MetricTrend, plot: Plot, edges: Boolean) {
    val band = trend.typical ?: return
    val top = plot.y(band.endInclusive)
    val foot = plot.y(band.start)
    drawRect(BrandColors.Normal.copy(alpha = Emphasis.disabled), Offset(0f, top), Size(size.width, foot - top))
    if (edges) listOf(top, foot).forEach { y ->
        drawLine(BrandColors.Normal, Offset(0f, y), Offset(size.width, y), Strokes.hairline.toPx())
    }
}

/** A day that is not the last: halfway to the range's grey, still 3:1 on a card. */
private fun Color.quiet(): Color = lerp(this, BrandColors.Normal, QuietShare)

private const val QuietShare = 0.6f

private fun DrawScope.frame(trend: MetricTrend, plot: Plot, grid: Color, accent: Color) {
    (0..2).forEach { step ->
        val y = plot.top + (plot.bottom - plot.top) * step / 2f
        drawLine(grid, Offset(0f, y), Offset(size.width, y), Strokes.hairline.toPx())
    }
    trend.average?.let { average ->
        val y = plot.y(average)
        drawLine(
            color = accent,
            start = Offset(0f, y),
            end = Offset(size.width, y),
            strokeWidth = Strokes.line.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(Spacing.xs.toPx(), Spacing.xs.toPx())),
        )
    }
}

private fun DrawScope.bars(trend: MetricTrend, plot: Plot, color: Color) {
    val width = (plot.slot * 0.6f).coerceAtMost(WidestBar.toPx())
    val radius = CornerRadius((width / 3f).coerceAtMost(Spacing.xs.toPx()))
    trend.points.forEachIndexed { index, point ->
        val value = point.value ?: return@forEachIndexed
        val top = plot.y(value).coerceAtMost(plot.bottom - Strokes.line.toPx())
        val full = if (trend.metric == DailyMetric.RECOVERY) recoveryBand(value.toInt()).color() else color
        drawRoundRect(
            color = if (index == trend.points.lastIndex) full else full.quiet(),
            topLeft = Offset(plot.x(index) - width / 2f, top),
            size = Size(width, plot.bottom - top),
            cornerRadius = radius,
        )
    }
}

private fun DrawScope.line(trend: MetricTrend, plot: Plot, color: Color) {
    val at = trend.points.mapIndexed { index, point -> point.value?.let { Offset(plot.x(index), plot.y(it)) } }
    val path = Path().apply {
        at.forEachIndexed { index, point ->
            if (point == null) return@forEachIndexed
            if (at.getOrNull(index - 1) == null) moveTo(point.x, point.y) else lineTo(point.x, point.y)
        }
    }
    val quiet = color.quiet()
    drawPath(path, quiet, style = Stroke(Strokes.line.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    val radius = if (trend.points.size <= 10) Strokes.line.toPx() * 1.5f else Strokes.line.toPx()
    at.dropLast(1).filterNotNull().forEach { drawCircle(quiet, radius, it) }
    at.last()?.let { drawCircle(color, Spacing.xs.toPx() * 1.5f, it) }
}

/** [layout] centred on [center], kept inside the canvas. */
private fun DrawScope.text(layout: TextLayoutResult, center: Float, top: Float) {
    val room = (size.width - layout.size.width).coerceAtLeast(0f)
    drawText(layout, topLeft = Offset((center - layout.size.width / 2f).coerceIn(0f, room), top.coerceAtLeast(0f)))
}
