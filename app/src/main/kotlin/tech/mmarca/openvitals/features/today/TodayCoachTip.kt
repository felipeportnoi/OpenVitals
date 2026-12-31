package tech.mmarca.openvitals.features.today

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import kotlin.math.roundToInt
import tech.mmarca.openvitals.R
import tech.mmarca.openvitals.core.presentation.DateTimeFormatterProvider
import tech.mmarca.openvitals.domain.daily.CoachAdvice
import tech.mmarca.openvitals.domain.daily.DailyCoaching
import tech.mmarca.openvitals.ui.components.OpenVitalsCard
import tech.mmarca.openvitals.ui.theme.Spacing

/** The tip's headline and sentence; without one of its own, the sentence is the suggested strain. */
internal data class CoachCopy(@StringRes val headline: Int, @StringRes val body: Int? = null)

/** Null for [CoachAdvice.NO_DATA]: no data, no tip. */
internal fun coachCopy(coaching: DailyCoaching): CoachCopy? = when (coaching.advice) {
    CoachAdvice.PUSH -> CoachCopy(R.string.today_coach_push_title)
    CoachAdvice.MAINTAIN -> CoachCopy(
        R.string.today_coach_maintain_title,
        if (coaching.afterHardDay) R.string.today_coach_after_hard_day_body else null,
    )
    CoachAdvice.RECOVER -> CoachCopy(R.string.today_coach_recover_title)
    CoachAdvice.SLEEP_DEBT -> CoachCopy(
        R.string.today_coach_sleep_debt_title,
        if (coaching.suggestedBedtime != null) {
            R.string.today_coach_sleep_debt_body
        } else {
            R.string.today_coach_sleep_debt_body_no_bedtime
        },
    )
    CoachAdvice.NO_DATA -> null
}

/** One tip for the day, the first card of the day: at most two short sentences. Nothing without data. */
@Composable
internal fun CoachTip(coaching: DailyCoaching, modifier: Modifier = Modifier) {
    val copy = coachCopy(coaching) ?: return
    val timeFormatter = remember { DateTimeFormatterProvider().shortTime() }
    val percent = ((coaching.sleepPerformance ?: 0.0) * 100).roundToInt()
    val body = when (copy.body) {
        null -> coaching.strainRange?.let { suggestedStrain(it) }
        R.string.today_coach_sleep_debt_body ->
            stringResource(copy.body, percent, coaching.suggestedBedtime?.format(timeFormatter).orEmpty())
        R.string.today_coach_sleep_debt_body_no_bedtime -> stringResource(copy.body, percent)
        else -> stringResource(copy.body)
    }
    OpenVitalsCard(modifier = modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            Text(text = stringResource(copy.headline), style = MaterialTheme.typography.titleMedium)
            body?.let {
                Text(text = it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** Its ends are whole numbers, so no decimals. */
@Composable
private fun suggestedStrain(range: ClosedFloatingPointRange<Double>): String {
    val top = range.endInclusive.roundToInt().toString()
    return if (range.start <= 0.0) {
        stringResource(R.string.today_coach_strain_up_to, top)
    } else {
        stringResource(R.string.today_coach_strain_range, range.start.roundToInt().toString(), top)
    }
}
