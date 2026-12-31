package tech.mmarca.openvitals.features.today

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import tech.mmarca.openvitals.ui.theme.Strokes

/** A point of a [DayLineChart]: both from 0 to 1, [y] upward. */
data class LinePoint(val x: Float, val y: Float)

/**
 * A line with a soft fill under it, broken where two points are further than
 * [gap] apart: a stretch without readings is not drawn over. [gridlines] are
 * heights to rule across; [description] is what a screen reader says of the line.
 */
@Composable
internal fun DayLineChart(
    points: List<LinePoint>,
    color: Color,
    description: String,
    modifier: Modifier = Modifier,
    gap: Float = 0.05f,
    gridlines: List<Float> = emptyList(),
    gridColor: Color = Color.Transparent,
) {
    val drawn by rememberRevealed(1f)
    Canvas(modifier = modifier.semantics { contentDescription = description }) {
        gridlines.forEach { height ->
            val y = size.height * (1f - height)
            drawLine(gridColor, Offset(0f, y), Offset(size.width, y), strokeWidth = Strokes.hairline.toPx())
        }
        splitAtGaps(points, gap).forEach { run ->
            val at = run.map { Offset(it.x * size.width, (1f - it.y) * size.height) }
            if (at.size == 1) {
                drawCircle(color, radius = 1.5.dp.toPx(), center = at.single())
                return@forEach
            }
            val line = Path().apply {
                moveTo(at.first().x, at.first().y)
                at.drop(1).forEach { lineTo(it.x, it.y) }
            }
            val fill = Path().apply {
                addPath(line)
                lineTo(at.last().x, size.height)
                lineTo(at.first().x, size.height)
                close()
            }
            // Drawn from left to right, as the day went.
            clipRect(right = size.width * drawn) {
                drawPath(fill, Brush.verticalGradient(listOf(color.copy(alpha = 0.28f), Color.Transparent)))
                drawPath(line, color, style = Stroke(Strokes.line.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }
    }
}

/** [points] in runs with no more than [gap] between neighbours. */
internal fun splitAtGaps(points: List<LinePoint>, gap: Float): List<List<LinePoint>> {
    val runs = mutableListOf<MutableList<LinePoint>>()
    points.forEach { point ->
        val last = runs.lastOrNull()?.last()
        if (last == null || point.x - last.x > gap) runs += mutableListOf(point) else runs.last() += point
    }
    return runs
}
