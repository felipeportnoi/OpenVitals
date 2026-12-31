package tech.mmarca.openvitals.features.today

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import tech.mmarca.openvitals.ui.theme.BrandColors
import tech.mmarca.openvitals.ui.theme.Motion

/** A full-circle gauge from twelve o'clock, square, with [content] in its middle. */
@Composable
internal fun RingGauge(
    fraction: Float,
    color: Color,
    modifier: Modifier = Modifier,
    /** The stroke as a share of the diameter. */
    strokeShare: Float = 0.07f,
    /** A band of the circle marked on the track, as shares of it: the day's suggested strain. */
    target: ClosedFloatingPointRange<Float>? = null,
    /** The user's usual range as a thin arc inside the ring, where the fill never covers it. */
    usual: ClosedFloatingPointRange<Float>? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val animated by animateFloatAsState(
        targetValue = fraction.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = Motion.revealMillis),
        label = "ring",
    )
    val track = MaterialTheme.colorScheme.surfaceContainerHighest
    Box(modifier = modifier.aspectRatio(1f), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val stroke = size.minDimension * strokeShare
            arc(track, 0f, 1f, stroke, StrokeCap.Butt)
            target?.let { arc(color.copy(alpha = TargetAlpha), it.start, it.endInclusive - it.start, stroke, StrokeCap.Butt) }
            if (animated > 0f) arc(color, 0f, animated, stroke, StrokeCap.Round)
            usual?.let { arc(BrandColors.Normal, it.start, it.endInclusive - it.start, stroke * UsualStroke, StrokeCap.Round, inset = stroke * UsualInset) }
        }
        content()
    }
}

private fun DrawScope.arc(color: Color, from: Float, share: Float, stroke: Float, cap: StrokeCap, inset: Float = 0f) {
    val edge = inset + stroke / 2f
    drawArc(
        color = color,
        startAngle = 360f * from - 90f,
        sweepAngle = 360f * share,
        useCenter = false,
        topLeft = Offset(edge, edge),
        size = Size(size.width - 2 * edge, size.height - 2 * edge),
        style = Stroke(width = stroke, cap = cap),
    )
}

private const val TargetAlpha = 0.35f

/** The usual range's stroke and its distance from the edge, in strokes of the ring. */
private const val UsualStroke = 0.45f
private const val UsualInset = 1.5f
