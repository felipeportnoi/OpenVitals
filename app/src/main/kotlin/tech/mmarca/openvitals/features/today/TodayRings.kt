package tech.mmarca.openvitals.features.today

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import java.util.Locale
import kotlin.math.roundToInt
import tech.mmarca.openvitals.R
import tech.mmarca.openvitals.ui.theme.Spacing
import tech.mmarca.openvitals.domain.daily.MaxStrain
import tech.mmarca.openvitals.domain.daily.RecoveryBand
import tech.mmarca.openvitals.ui.theme.DistanceColor
import tech.mmarca.openvitals.ui.theme.SleepColor

internal val RecoveryGreen = Color(0xFF16C784)
internal val RecoveryYellow = Color(0xFFF2C230)
internal val RecoveryRed = Color(0xFFE5484D)
internal val StrainColor = DistanceColor

internal fun RecoveryBand.color(): Color = when (this) {
    RecoveryBand.GREEN -> RecoveryGreen
    RecoveryBand.YELLOW -> RecoveryYellow
    RecoveryBand.RED -> RecoveryRed
}

/** The three rings side by side. A tap on one scrolls or opens its card. */
@Composable
internal fun TodayRingsRow(
    display: TodayDisplay,
    onRecoveryClick: () -> Unit,
    onStrainClick: () -> Unit,
    onSleepClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val missing = stringResource(R.string.today_value_missing)
    val recovery = display.recovery
    val strain = display.strain
    val sleep = display.sleep
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        MetricRing(
            label = stringResource(R.string.today_ring_recovery),
            value = recovery?.let { stringResource(R.string.today_percent_value, it.score) } ?: missing,
            fraction = (recovery?.score ?: 0) / 100f,
            color = recovery?.band?.color() ?: MaterialTheme.colorScheme.outline,
            onClick = onRecoveryClick,
            modifier = Modifier.weight(1f),
        )
        MetricRing(
            label = stringResource(R.string.today_ring_strain),
            value = strain?.let { formatStrain(it.strain) } ?: missing,
            fraction = ((strain?.strain ?: 0.0) / MaxStrain).toFloat(),
            color = StrainColor,
            onClick = onStrainClick,
            modifier = Modifier.weight(1f),
        )
        MetricRing(
            label = stringResource(R.string.today_ring_sleep),
            value = sleep?.let {
                stringResource(R.string.today_percent_value, (it.performance * 100).roundToInt())
            } ?: missing,
            fraction = (sleep?.performance ?: 0.0).toFloat(),
            color = SleepColor,
            onClick = onSleepClick,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun MetricRing(
    label: String,
    value: String,
    fraction: Float,
    color: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val animated by animateFloatAsState(
        targetValue = fraction.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 700),
        label = "ring",
    )
    val track = MaterialTheme.colorScheme.surfaceContainerHighest
    Column(
        modifier = modifier
            .clickable(onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = "$label $value" },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .padding(Spacing.xs),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val stroke = size.minDimension * 0.11f
                val inset = stroke / 2f
                val arcSize = androidx.compose.ui.geometry.Size(size.width - stroke, size.height - stroke)
                val topLeft = androidx.compose.ui.geometry.Offset(inset, inset)
                drawArc(
                    color = track,
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = stroke),
                )
                if (animated > 0f) {
                    drawArc(
                        color = color,
                        startAngle = -90f,
                        sweepAngle = 360f * animated,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = stroke, cap = StrokeCap.Round),
                    )
                }
            }
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = Spacing.xs),
        )
    }
}

internal fun formatStrain(strain: Double): String = String.format(Locale.getDefault(), "%.1f", strain)
