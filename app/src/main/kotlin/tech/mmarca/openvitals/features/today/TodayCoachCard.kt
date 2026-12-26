package tech.mmarca.openvitals.features.today

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import tech.mmarca.openvitals.R
import tech.mmarca.openvitals.core.presentation.DateTimeFormatterProvider
import tech.mmarca.openvitals.domain.daily.CoachAdvice
import tech.mmarca.openvitals.domain.daily.DailyCoaching
import tech.mmarca.openvitals.ui.components.OpenVitalsCard
import tech.mmarca.openvitals.ui.theme.BrandColors
import tech.mmarca.openvitals.ui.theme.IconSizes
import tech.mmarca.openvitals.ui.theme.Spacing
import tech.mmarca.openvitals.ui.theme.asText

/** The coach card's headline and sentence for one piece of advice; null for [CoachAdvice.NO_DATA]. */
internal data class CoachCopy(@StringRes val headline: Int, @StringRes val body: Int)

internal fun coachCopy(coaching: DailyCoaching): CoachCopy? = when (coaching.advice) {
    CoachAdvice.PUSH -> CoachCopy(R.string.today_coach_push_title, R.string.today_coach_push_body)
    CoachAdvice.MAINTAIN -> CoachCopy(
        R.string.today_coach_maintain_title,
        if (coaching.afterHardDay) R.string.today_coach_after_hard_day_body else R.string.today_coach_maintain_body,
    )
    CoachAdvice.RECOVER -> CoachCopy(R.string.today_coach_recover_title, R.string.today_coach_recover_body)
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

private const val OutlookGlow = 0.22f

/** One recommendation for the day under the rings: a headline, a sentence and the suggested strain. */
@Composable
internal fun CoachCard(coaching: DailyCoaching, modifier: Modifier = Modifier) {
    val copy = coachCopy(coaching)
    if (copy == null) {
        Text(
            text = stringResource(R.string.today_coach_no_data),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = modifier.padding(horizontal = Spacing.sm),
        )
        return
    }
    val timeFormatter = remember { DateTimeFormatterProvider().shortTime() }
    val percent = ((coaching.sleepPerformance ?: 0.0) * 100).roundToInt()
    val body = when (copy.body) {
        R.string.today_coach_sleep_debt_body ->
            stringResource(copy.body, percent, coaching.suggestedBedtime?.format(timeFormatter).orEmpty())
        R.string.today_coach_sleep_debt_body_no_bedtime -> stringResource(copy.body, percent)
        else -> stringResource(copy.body)
    }
    val glow = Brush.horizontalGradient(
        listOf(BrandColors.Strain.copy(alpha = OutlookGlow), Color.Transparent),
    )
    OpenVitalsCard(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .background(glow)
                .fillMaxWidth()
                .padding(Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.xs),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Outlined.WbSunny,
                    contentDescription = null,
                    tint = BrandColors.Medium.asText(),
                    modifier = Modifier.size(IconSizes.small),
                )
                CardLabel(stringResource(R.string.today_outlook), Modifier.padding(start = Spacing.sm))
            }
            Text(
                text = stringResource(copy.headline),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            Text(text = body, style = MaterialTheme.typography.bodyMedium)
            coaching.strainRange?.let { range ->
                Text(
                    text = if (range.start <= 0.0) {
                        stringResource(R.string.today_coach_strain_up_to, formatStrain(range.endInclusive))
                    } else {
                        stringResource(
                            R.string.today_coach_strain_range,
                            formatStrain(range.start),
                            formatStrain(range.endInclusive),
                        )
                    },
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
