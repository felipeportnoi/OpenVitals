package tech.mmarca.openvitals.features.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import tech.mmarca.healthcalculations.preferences.BiologicalSex
import tech.mmarca.openvitals.R
import tech.mmarca.openvitals.ui.theme.Spacing

/**
 * "Calculated from your age": the age-predicted maximum, the maximum in use and where it comes
 * from, and the five zones in bpm. Follows the card's draft, so it moves as the year is typed.
 */
@Composable
internal fun BodyProfileHeartRatesBlock(
    rates: BodyProfileHeartRates,
    sex: BiologicalSex?,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth().padding(top = Spacing.lg)) {
        HorizontalDivider()
        Text(
            text = stringResource(R.string.settings_body_profile_derived_title),
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.padding(top = Spacing.md),
        )
        DerivedLine(stringResource(R.string.settings_body_profile_derived_age, rates.ageYears))
        DerivedLine(
            stringResource(R.string.settings_body_profile_derived_age_estimate, rates.ageEstimateBpm) + " · " +
                stringResource(
                    if (usesGulatiFormula(sex)) {
                        R.string.settings_body_profile_derived_formula_gulati
                    } else {
                        R.string.settings_body_profile_derived_formula_tanaka
                    },
                ),
        )
        DerivedLine(
            stringResource(
                R.string.settings_body_profile_derived_max_in_use,
                rates.maxBpm,
                stringResource(rates.maxSource.labelRes),
            ),
            emphasized = true,
        )
        Text(
            text = stringResource(R.string.activity_heart_rate_zones_title),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(top = Spacing.md),
        )
        rates.zones.forEachIndexed { index, zone -> ZoneRow(ZoneLabels[index], zone) }
        Text(
            text = zoneNote(rates),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = Spacing.xs),
        )
    }
}

@Composable
private fun DerivedLine(text: String, emphasized: Boolean = false) {
    Text(
        text = text,
        style = if (emphasized) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodySmall,
        color = if (emphasized) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = Spacing.xs),
    )
}

@Composable
private fun ZoneRow(labelRes: Int, zone: HeartRateZoneRange) {
    Row(
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = Spacing.xs),
    ) {
        Text(
            text = stringResource(labelRes),
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.weight(1f),
        )
        Text(text = zoneRangeText(zone), style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun zoneRangeText(zone: HeartRateZoneRange): String {
    val upper = zone.upperBpm
    return when {
        upper == null -> stringResource(R.string.settings_body_profile_zone_from, zone.lowerBpm)
        zone.lowerBpm <= 0 -> stringResource(R.string.settings_body_profile_zone_up_to, upper)
        else -> stringResource(R.string.settings_body_profile_zone_range, zone.lowerBpm, upper)
    }
}

@Composable
private fun zoneNote(rates: BodyProfileHeartRates): String {
    val resting = rates.restingBpm
    return when {
        rates.manualZones -> stringResource(R.string.activity_heart_rate_zones_manual)
        resting != null -> stringResource(R.string.settings_body_profile_zones_reserve, resting)
        else -> stringResource(R.string.settings_body_profile_zones_max)
    }
}

internal val MaxHeartRateSource.labelRes: Int
    get() = when (this) {
        MaxHeartRateSource.ENTERED -> R.string.settings_body_profile_max_source_entered
        MaxHeartRateSource.MEASURED -> R.string.settings_body_profile_max_source_measured
        MaxHeartRateSource.AGE -> R.string.settings_body_profile_max_source_age
    }

private val ZoneLabels = listOf(
    R.string.activity_heart_rate_zone_1,
    R.string.activity_heart_rate_zone_2,
    R.string.activity_heart_rate_zone_3,
    R.string.activity_heart_rate_zone_4,
    R.string.activity_heart_rate_zone_5,
)
