package tech.mmarca.openvitals.features.rings

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import tech.mmarca.openvitals.R
import tech.mmarca.openvitals.core.presentation.UnitFormatter
import tech.mmarca.openvitals.domain.daily.CalibrationNights
import tech.mmarca.openvitals.domain.daily.DailyMetric
import tech.mmarca.openvitals.domain.daily.MetricChange
import tech.mmarca.openvitals.domain.daily.MinHrvNights
import tech.mmarca.openvitals.domain.daily.RecoveryBand
import tech.mmarca.openvitals.domain.daily.RecoveryGap
import tech.mmarca.openvitals.domain.daily.RecoveryScore
import tech.mmarca.openvitals.features.today.labelRes
import tech.mmarca.openvitals.ui.theme.BrandColors
import tech.mmarca.openvitals.ui.theme.color

private val Rows = listOf(
    DailyMetric.HRV,
    DailyMetric.RESTING_HEART_RATE,
    DailyMetric.SLEEP_VS_NEED,
    DailyMetric.RESPIRATORY_RATE,
)

private val WeekMetrics = listOf(
    DailyMetric.RECOVERY,
    DailyMetric.HRV,
    DailyMetric.RESTING_HEART_RATE,
    DailyMetric.RESPIRATORY_RATE,
)

/** What the score is made of. */
private val Parts = listOf(DailyMetric.HRV, DailyMetric.SLEEP_SCORE)

/** The day's recovery: its score, what went into it, and the week. */
@Composable
fun RecoveryRingScreen(viewModel: DayDetailViewModel, unitFormatter: UnitFormatter, navigation: RingsNavigation) {
    DayDetailScaffold(viewModel) { display -> recoveryRing(display, unitFormatter, navigation) }
}

internal fun LazyListScope.recoveryRing(
    display: DayDetailDisplay,
    unitFormatter: UnitFormatter,
    navigation: RingsNavigation,
) {
    val recovery = display.today.recovery
    item(key = "ring") {
        BigRing(
            value = recovery?.let { stringResource(R.string.today_percent_value, it.score) }
                ?: stringResource(if (display.today.isCalibrating) R.string.today_calibrating else R.string.today_value_missing),
            label = listOfNotNull(
                stringResource(DailyMetric.RECOVERY.labelRes),
                if (recovery?.isCalibrating == true) stringResource(R.string.today_calibrating) else null,
            ).joinToString("\n"),
            fraction = (recovery?.score ?: 0) / 100f,
            color = recovery?.band?.color() ?: BrandColors.Good,
            question = R.string.ring_what_is_recovery,
            info = DailyMetric.RECOVERY.info,
        )
    }
    item(key = "insight") {
        InsightBox(
            if (recovery == null) missingRecovery(display) else recoveryInsight(recovery, display),
            Gutter,
        )
    }
    item(key = "rows") { MetricRowsCard(Rows, display, unitFormatter, navigation) }
    item(key = "legend") { SmallNote(stringResource(R.string.ring_legend), Gutter) }
    weeklyTrends(WeekMetrics, display, unitFormatter, navigation)
    item(key = "all") {
        AllDataButton(onClick = { navigation.onOpenAllData(DailyMetric.RECOVERY, display.day.date) })
    }
}

/** What the band allows, then which of its parts moved the most the wrong way, then a word on an HRV far above the usual and on a short history. */
@Composable
private fun recoveryInsight(recovery: RecoveryScore, display: DayDetailDisplay): String {
    val advice = stringResource(
        when (recovery.band) {
            RecoveryBand.GREEN -> R.string.ring_insight_recovery_green
            RecoveryBand.YELLOW -> R.string.ring_insight_recovery_yellow
            RecoveryBand.RED -> R.string.ring_insight_recovery_red
        },
    )
    val culprits = Parts.filter { display.standings.getValue(it).change == MetricChange.WORSE }
        .map { stringResource(it.labelRes) }
    val pulled = if (recovery.band == RecoveryBand.GREEN || culprits.isEmpty()) {
        null
    } else {
        stringResource(R.string.ring_recovery_what_pulls, culprits.joinToString(", "))
    }
    val spike = if (recovery.hrvSpike) stringResource(R.string.ring_recovery_hrv_spike) else null
    val calibrating = if (recovery.isCalibrating) {
        stringResource(
            R.string.ring_recovery_provisional,
            display.day.rings.vitals.earlierHrvRmssdMs.size,
            CalibrationNights,
        )
    } else {
        null
    }
    return listOfNotNull(advice, pulled, spike, calibrating).joinToString(" ")
}

@Composable
private fun missingRecovery(display: DayDetailDisplay): String = when (display.day.rings.recoveryGap) {
    RecoveryGap.CALIBRATING -> stringResource(
        R.string.ring_recovery_calibrating,
        display.day.rings.vitals.earlierHrvRmssdMs.size,
        MinHrvNights,
    )
    RecoveryGap.NO_SLEEP -> stringResource(R.string.ring_recovery_no_sleep)
    RecoveryGap.NO_HRV, null -> stringResource(R.string.ring_recovery_no_hrv)
}
