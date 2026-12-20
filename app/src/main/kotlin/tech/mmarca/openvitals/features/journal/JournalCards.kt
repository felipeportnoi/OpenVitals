package tech.mmarca.openvitals.features.journal

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import tech.mmarca.openvitals.R
import tech.mmarca.openvitals.domain.daily.JournalFactor
import tech.mmarca.openvitals.domain.daily.JournalImpact
import tech.mmarca.openvitals.domain.daily.JournalSource
import tech.mmarca.openvitals.domain.daily.NightScreenMinutes
import tech.mmarca.openvitals.ui.components.InlineGrantPrompt
import tech.mmarca.openvitals.ui.components.OpenVitalsCard
import tech.mmarca.openvitals.ui.theme.Spacing

/** Differences smaller than this, in recovery points, read as no clear effect. */
private const val NoticeablePoints = 3

private val BetterColor = Color(0xFF16C784)
private val WorseColor = Color(0xFFE5484D)

internal fun JournalFactor.labelRes(): Int = when (this) {
    JournalFactor.WORKOUT -> R.string.journal_factor_workout
    JournalFactor.LATE_CAFFEINE -> R.string.journal_factor_late_caffeine
    JournalFactor.NIGHT_SCREEN -> R.string.journal_factor_night_screen
    JournalFactor.ALCOHOL -> R.string.journal_factor_alcohol
}

@Composable
internal fun JournalDayCard(
    rows: List<JournalRow>,
    onAnswer: (JournalFactor, Boolean?) -> Unit,
    modifier: Modifier = Modifier,
) {
    OpenVitalsCard(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            Text(stringResource(R.string.journal_day_title), style = MaterialTheme.typography.titleMedium)
            rows.forEachIndexed { index, row ->
                if (index > 0) HorizontalDivider()
                JournalQuestionRow(row, onAnswer)
            }
        }
    }
}

@Composable
private fun JournalQuestionRow(row: JournalRow, onAnswer: (JournalFactor, Boolean?) -> Unit) {
    val value = row.value
    val manual = value?.source == JournalSource.MANUAL
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        Column(modifier = Modifier.weight(1f)) {
            Text(stringResource(row.factor.labelRes()), style = MaterialTheme.typography.bodyLarge)
            Text(
                text = stringResource(
                    when {
                        value == null -> R.string.journal_source_unanswered
                        manual -> R.string.journal_source_manual
                        row.factor == JournalFactor.NIGHT_SCREEN -> R.string.journal_source_detected_screen
                        else -> R.string.journal_source_detected
                    },
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        // Tapping the answer already given by hand takes it back.
        listOf(true to R.string.journal_answer_yes, false to R.string.journal_answer_no).forEach { (option, label) ->
            val selected = value?.value == option
            FilterChip(
                selected = selected,
                onClick = { onAnswer(row.factor, if (selected && manual) null else option) },
                label = { Text(stringResource(label)) },
            )
        }
    }
}

/** Usage access is missing: the screen before bed stays a question until the user allows it. */
@Composable
internal fun ScreenUseGrantCard(onGrant: () -> Unit, modifier: Modifier = Modifier) {
    OpenVitalsCard(modifier = modifier.fillMaxWidth()) {
        InlineGrantPrompt(
            message = stringResource(R.string.journal_screen_use_grant, NightScreenMinutes.toInt()),
            actionLabel = stringResource(R.string.journal_screen_use_grant_action),
            onGrant = onGrant,
            modifier = Modifier.padding(Spacing.lg),
        )
    }
}

@Composable
internal fun JournalImpactCard(
    impacts: List<JournalImpact>,
    daysWithRecovery: Int,
    modifier: Modifier = Modifier,
) {
    OpenVitalsCard(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            Text(stringResource(R.string.journal_impact_title), style = MaterialTheme.typography.titleMedium)
            Text(
                text = pluralStringResource(
                    R.plurals.journal_impact_subtitle,
                    daysWithRecovery,
                    JournalWindowDays.toInt(),
                    daysWithRecovery,
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            impacts.forEachIndexed { index, impact ->
                if (index > 0) HorizontalDivider()
                JournalImpactRow(impact)
            }
        }
    }
}

@Composable
private fun JournalImpactRow(impact: JournalImpact) {
    val difference = impact.differencePoints
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(impact.factor.labelRes()),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.weight(1f),
            )
            if (difference != null) {
                Text(
                    text = stringResource(R.string.journal_impact_points, difference),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = when {
                        difference >= NoticeablePoints -> BetterColor
                        difference <= -NoticeablePoints -> WorseColor
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
        }
        Text(
            text = if (difference == null) {
                stringResource(
                    R.string.journal_impact_needs_days,
                    impact.daysWith,
                    impact.daysWithout,
                    JournalImpact.MinDaysPerSide,
                )
            } else {
                stringResource(
                    R.string.journal_impact_detail,
                    impact.meanRecoveryWith ?: 0,
                    impact.daysWith,
                    impact.meanRecoveryWithout ?: 0,
                    impact.daysWithout,
                )
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
