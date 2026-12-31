package tech.mmarca.openvitals.features.today

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import tech.mmarca.openvitals.ui.theme.LocalReducedMotion
import tech.mmarca.openvitals.ui.theme.Motion
import tech.mmarca.openvitals.ui.theme.animationDuration

/**
 * [target] as it is drawn: from nothing the first time it is shown, then from value to value as it
 * changes. Scrolling away and back, or returning to the screen, does not play it again.
 */
@Composable
internal fun rememberRevealed(target: Float, durationMillis: Int = Motion.ambientMillis, delayMillis: Int = 0): State<Float> {
    var seen by rememberSaveable { mutableStateOf(false) }
    val duration = animationDuration(durationMillis)
    val drawn = remember { Animatable(if (seen || duration == 0) target else 0f) }
    LaunchedEffect(target) {
        val delay = if (seen || duration == 0) 0 else delayMillis
        seen = true
        // Quick at first and slow to settle, so the figure is close to its place within the first half.
        drawn.animateTo(target, tween(duration, delay, LinearOutSlowInEasing))
    }
    return drawn.asState()
}

private const val PressedScale = 0.94f

/** A click that the whole thing gives way to, and springs back from. */
internal fun Modifier.springClickable(onClick: () -> Unit): Modifier = composed {
    val interactions = remember { MutableInteractionSource() }
    val pressed by interactions.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && !LocalReducedMotion.current) PressedScale else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow),
        label = "press",
    )
    graphicsLayer {
        scaleX = scale
        scaleY = scale
    }.clickable(interactionSource = interactions, indication = LocalIndication.current, role = Role.Button, onClick = onClick)
}
