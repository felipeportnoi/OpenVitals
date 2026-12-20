package tech.mmarca.openvitals.features.today

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.time.Duration
import kotlin.math.roundToInt
import tech.mmarca.openvitals.R
import tech.mmarca.openvitals.ui.theme.Spacing
import tech.mmarca.openvitals.core.presentation.UnitFormatter
import tech.mmarca.openvitals.domain.daily.DailySleepSummary
import tech.mmarca.openvitals.domain.daily.RecoveryBasis
import tech.mmarca.openvitals.ui.components.DetailRow
import tech.mmarca.openvitals.ui.components.OpenVitalsCard
import tech.mmarca.openvitals.ui.components.OpenVitalsTextButton
import tech.mmarca.openvitals.ui.theme.SleepColor

private val ZoneColors = listOf(
    Color(0xFF9AA5B1),
    Color(0xFF3B7DD8),
    Color(0xFF16C784),
    Color(0xFFF29D38),
    Color(0xFFE5484D),
)
private val AccentDotSize = 10.dp
private val LegendDotSize = 8.dp
private val ZoneBarHeight = 8.dp
private val StageBarHeight = 12.dp
private val ZoneLabelWidth = 64.dp
private val DeepColor = Color(0xFF3F2FA8)
private val RemColor = Color(0xFF8E7CF0)
private val LightColor = Color(0xFFB9AEF5)
private val AwakeColor = Color(0xFFE0B94F)

@Composable
private fun TodayCard(
    title: String,
    headline: String,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    OpenVitalsCard(modifier = modifier.fillMaxWidth(), onClick = onClick) {
        Column(
            modifier = Modifier.padding(Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(AccentDotSize)
                        .clip(CircleShape)
                        .background(accent),
                )
                Spacer(Modifier.width(Spacing.sm))
                Text(text = title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Text(text = headline, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            content()
        }
    }
}

@Composable
internal fun RecoveryCard(display: TodayDisplay, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val recovery = display.recovery
    val missing = stringResource(R.string.today_value_missing)
    TodayCard(
        title = stringResource(R.string.today_ring_recovery),
        headline = recovery?.let { stringResource(R.string.today_percent_value, it.score) } ?: missing,
        accent = recovery?.band?.color() ?: MaterialTheme.colorScheme.outline,
        onClick = onClick,
        modifier = modifier,
    ) {
        if (recovery == null) {
            SecondaryText(stringResource(R.string.today_recovery_missing))
            return@TodayCard
        }
        SecondaryText(
            stringResource(
                when (recovery.basis) {
                    RecoveryBasis.HRV_RHR_SLEEP -> R.string.today_recovery_basis_full
                    RecoveryBasis.RHR_SLEEP -> R.string.today_recovery_basis_no_hrv
                    RecoveryBasis.PARTIAL -> R.string.today_recovery_basis_partial
                },
            ),
        )
        DetailRow(
            label = stringResource(R.string.today_hrv_label),
            value = display.hrvRmssdMs?.let { hrv ->
                val value = stringResource(R.string.today_ms_value, hrv.roundToInt())
                recovery.hrvPercentFromBaseline?.let { percent ->
                    value + " · " + stringResource(R.string.today_vs_baseline, signed(percent) + "%")
                } ?: value
            } ?: missing,
        )
        DetailRow(
            label = stringResource(R.string.today_resting_hr_label),
            value = display.restingHeartRateBpm?.let { bpm ->
                val value = stringResource(R.string.today_bpm_value, bpm.toInt())
                recovery.restingHeartRateDeltaBpm?.let { delta ->
                    value + " · " + stringResource(R.string.today_vs_baseline, signed(delta.toInt()))
                } ?: value
            } ?: missing,
        )
        DetailRow(
            label = stringResource(R.string.today_sleep_performance_label),
            value = display.sleep?.let {
                stringResource(R.string.today_percent_value, (it.performance * 100).roundToInt())
            } ?: missing,
        )
    }
}

@Composable
internal fun StrainCard(
    display: TodayDisplay,
    onClick: () -> Unit,
    onOpenBodyProfile: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val strain = display.strain
    TodayCard(
        title = stringResource(R.string.today_ring_strain),
        headline = strain?.let { formatStrain(it.strain) } ?: stringResource(R.string.today_value_missing),
        accent = StrainColor,
        onClick = onClick,
        modifier = modifier,
    ) {
        display.optimalStrain?.let { range ->
            SecondaryText(
                stringResource(
                    R.string.today_strain_target,
                    formatStrain(range.start),
                    formatStrain(range.endInclusive),
                ),
            )
        }
        when (display.strainGap) {
            StrainGap.NO_HEART_RATE -> SecondaryText(stringResource(R.string.today_strain_missing_samples))
            StrainGap.NO_ZONES -> {
                SecondaryText(stringResource(R.string.today_strain_missing_zones))
                OpenVitalsTextButton(onClick = onOpenBodyProfile) {
                    Text(stringResource(R.string.today_open_body_profile))
                }
            }
            null -> Unit
        }
        if (strain != null) {
            Text(
                text = stringResource(R.string.today_strain_zones_label),
                style = MaterialTheme.typography.labelLarge,
            )
            val maxMinutes = strain.zoneMinutes.maxOrNull()?.takeIf { it > 0.0 } ?: 1.0
            strain.zoneMinutes.forEachIndexed { index, minutes ->
                ZoneRow(
                    label = stringResource(R.string.today_zone_label, index + 1),
                    value = stringResource(R.string.today_minutes_value, minutes.roundToInt()),
                    fraction = (minutes / maxMinutes).toFloat(),
                    color = ZoneColors[index],
                )
            }
        }
    }
}

@Composable
internal fun SleepCard(
    sleep: DailySleepSummary?,
    unitFormatter: UnitFormatter,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    TodayCard(
        title = stringResource(R.string.today_ring_sleep),
        headline = sleep?.let { stringResource(R.string.today_percent_value, (it.performance * 100).roundToInt()) }
            ?: stringResource(R.string.today_value_missing),
        accent = SleepColor,
        onClick = onClick,
        modifier = modifier,
    ) {
        if (sleep == null) {
            SecondaryText(stringResource(R.string.today_sleep_missing))
            return@TodayCard
        }
        val format = { duration: Duration -> unitFormatter.duration(duration.toMillis()) }
        Text(
            text = stringResource(R.string.today_sleep_asleep_vs_need, format(sleep.asleep), format(sleep.need.total)),
            style = MaterialTheme.typography.bodyLarge,
        )
        SecondaryText(
            stringResource(
                R.string.today_sleep_need_breakdown,
                format(sleep.need.baseline),
                format(sleep.need.strainExtra),
                format(sleep.need.debtExtra),
            ),
        )
        sleep.stages?.let { stages ->
            StageBar(
                segments = listOf(
                    stages.deepMinutes to DeepColor,
                    stages.remMinutes to RemColor,
                    stages.lightMinutes to LightColor,
                    stages.awakeMinutes to AwakeColor,
                ),
            )
            StageLegendRow(stringResource(R.string.today_stage_deep), stages.deepMinutes, DeepColor, format)
            StageLegendRow(stringResource(R.string.today_stage_rem), stages.remMinutes, RemColor, format)
            StageLegendRow(stringResource(R.string.today_stage_light), stages.lightMinutes, LightColor, format)
            StageLegendRow(stringResource(R.string.today_stage_awake), stages.awakeMinutes, AwakeColor, format)
        }
        DetailRow(
            label = stringResource(R.string.today_sleep_consistency),
            value = sleep.consistencyPercent?.let { stringResource(R.string.today_percent_value, it) }
                ?: stringResource(R.string.today_sleep_consistency_missing),
        )
    }
}

@Composable
private fun SecondaryText(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun ZoneRow(label: String, value: String, fraction: Float, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(text = label, style = MaterialTheme.typography.bodySmall, modifier = Modifier.width(ZoneLabelWidth))
        Box(
            modifier = Modifier
                .weight(1f)
                .height(ZoneBarHeight)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHighest),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(fraction.coerceIn(0f, 1f))
                    .background(color),
            )
        }
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier
                .width(ZoneLabelWidth)
                .padding(start = Spacing.sm),
        )
    }
}

@Composable
private fun StageBar(segments: List<Pair<Int, Color>>) {
    val total = segments.sumOf { it.first }.takeIf { it > 0 } ?: return
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(StageBarHeight)
            .clip(CircleShape),
    ) {
        segments.filter { it.first > 0 }.forEach { (minutes, color) ->
            Box(
                modifier = Modifier
                    .weight(minutes.toFloat() / total)
                    .fillMaxHeight()
                    .background(color),
            )
        }
    }
}

@Composable
private fun StageLegendRow(label: String, minutes: Int, color: Color, format: (Duration) -> String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(LegendDotSize)
                .clip(CircleShape)
                .background(color),
        )
        Spacer(Modifier.width(Spacing.sm))
        DetailRow(label = label, value = format(Duration.ofMinutes(minutes.toLong())))
    }
}

private fun signed(value: Int): String = if (value > 0) "+$value" else value.toString()
