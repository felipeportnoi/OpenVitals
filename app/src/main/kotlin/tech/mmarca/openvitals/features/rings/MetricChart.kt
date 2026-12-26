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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import tech.mmarca.openvitals.domain.daily.DailyMetric
import tech.mmarca.openvitals.domain.daily.MetricTrend
import tech.mmarca.openvitals.domain.daily.TrendSpan
import tech.mmarca.openvitals.domain.daily.recoveryBand
import tech.mmarca.openvitals.features.today.color
import tech.mmarca.openvitals.ui.theme.Spacing
import tech.mmarca.openvitals.ui.theme.Strokes
import tech.mmarca.openvitals.ui.theme.color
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
 * [trend] as bars or a line, with its typical band and average ruled across
 * when [detailed]. A week names each day and writes each figure over it.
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
    val labelStyle = TextStyle(fontSize = 10.sp, color = scheme.onSurfaceVariant)
    val valueStyle = numberStyle(10.sp).copy(color = scheme.onSurface)
    val showValues = trend.span == TrendSpan.WEEK
    val scale = remember(trend, detailed) {
        val band = trend.typical?.takeIf { detailed && trend.metric.isLine }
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
            top = if (showValues) FigureHeight.toPx() else Spacing.xs.toPx(),
            bottom = size.height - Spacing.xl.toPx(),
            scale = scale,
            slot = size.width / trend.points.size,
        )
        if (detailed) frame(trend, plot, grid = colors.first, accent = colors.second)
        if (metric.isLine) line(trend, plot, colors.second) else bars(trend, plot, colors.second)
        trend.points.forEachIndexed { index, point ->
            val center = plot.x(index)
            labels.getOrNull(index)?.takeIf { it.isNotEmpty() }?.let {
                text(measurer.measure(it, labelStyle), center, plot.bottom + Spacing.xs.toPx())
            }
            point.value?.takeIf { showValues }?.let {
                text(measurer.measure(valueText(it), valueStyle), center, plot.y(it) - FigureHeight.toPx())
            }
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

private fun DrawScope.frame(trend: MetricTrend, plot: Plot, grid: Color, accent: Color) {
    (0..3).forEach { step ->
        val y = plot.top + (plot.bottom - plot.top) * step / 3f
        drawLine(grid, Offset(0f, y), Offset(size.width, y), Strokes.hairline.toPx())
    }
    trend.typical?.let { band ->
        val top = plot.y(band.endInclusive)
        drawRect(accent.copy(alpha = 0.12f), Offset(0f, top), Size(size.width, plot.y(band.start) - top))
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
        drawRoundRect(
            color = if (trend.metric == DailyMetric.RECOVERY) recoveryBand(value.toInt()).color() else color,
            topLeft = Offset(plot.x(index) - width / 2f, top),
            size = Size(width, plot.bottom - top),
            cornerRadius = radius,
        )
    }
}

private fun DrawScope.line(trend: MetricTrend, plot: Plot, color: Color) {
    val at = trend.points.mapIndexedNotNull { index, point -> point.value?.let { Offset(plot.x(index), plot.y(it)) } }
    if (at.size > 1) {
        val path = Path().apply {
            moveTo(at.first().x, at.first().y)
            at.drop(1).forEach { lineTo(it.x, it.y) }
        }
        drawPath(path, color, style = Stroke(Strokes.line.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
    val radius = if (trend.points.size <= 10) Spacing.xs.toPx() else Strokes.line.toPx()
    at.forEach { drawCircle(color, radius, it) }
}

/** [layout] centred on [center], kept inside the canvas. */
private fun DrawScope.text(layout: TextLayoutResult, center: Float, top: Float) {
    val room = (size.width - layout.size.width).coerceAtLeast(0f)
    drawText(layout, topLeft = Offset((center - layout.size.width / 2f).coerceIn(0f, room), top.coerceAtLeast(0f)))
}
