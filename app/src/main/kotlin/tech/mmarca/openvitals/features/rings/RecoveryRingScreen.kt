package tech.mmarca.openvitals.features.rings

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import tech.mmarca.openvitals.R
import tech.mmarca.openvitals.core.presentation.UnitFormatter
import tech.mmarca.openvitals.domain.daily.DailyMetric
import tech.mmarca.openvitals.domain.daily.MetricChange
import tech.mmarca.openvitals.domain.daily.RecoveryBand
import tech.mmarca.openvitals.domain.daily.RecoveryBasis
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
                ?: stringResource(R.string.today_value_missing),
            label = stringResource(DailyMetric.RECOVERY.labelRes),
            fraction = (recovery?.score ?: 0) / 100f,
            color = recovery?.band?.color() ?: BrandColors.Good,
            question = R.string.ring_what_is_recovery,
            info = DailyMetric.RECOVERY.info,
        )
    }
    item(key = "insight") {
        InsightBox(
            if (recovery == null) stringResource(R.string.today_recovery_missing) else recoveryInsight(recovery, display),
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

/** What the band allows, then what the score was drawn from, then which of its parts moved the most the wrong way. */
@Composable
private fun recoveryInsight(recovery: RecoveryScore, display: DayDetailDisplay): String {
    val advice = stringResource(
        when (recovery.band) {
            RecoveryBand.GREEN -> R.string.ring_insight_recovery_green
            RecoveryBand.YELLOW -> R.string.ring_insight_recovery_yellow
            RecoveryBand.RED -> R.string.ring_insight_recovery_red
        },
    )
    val culprits = Rows.take(3).filter { display.standings.getValue(it).change == MetricChange.WORSE }
        .map { stringResource(it.labelRes) }
    val pulled = if (recovery.band == RecoveryBand.GREEN || culprits.isEmpty()) {
        null
    } else {
        stringResource(R.string.ring_recovery_what_pulls, culprits.joinToString(", "))
    }
    val basis = when (recovery.basis) {
        RecoveryBasis.HRV_RHR_SLEEP -> null
        RecoveryBasis.RHR_SLEEP -> stringResource(R.string.today_recovery_basis_no_hrv) + "."
        RecoveryBasis.PARTIAL -> stringResource(R.string.today_recovery_basis_partial) + "."
    }
    return listOfNotNull(advice, pulled, basis).joinToString(" ")
}
