package tech.mmarca.openvitals.features.rings

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import tech.mmarca.openvitals.R
import tech.mmarca.openvitals.domain.strap.SkinTemperatureGap

/** Why there is no skin temperature, in a sentence. */
@Composable
internal fun SkinTemperatureGap.text(): String = when (this) {
    SkinTemperatureGap.NoPermission -> stringResource(R.string.skin_temperature_gap_permission)
    SkinTemperatureGap.NotMeasured -> stringResource(R.string.skin_temperature_gap_not_measured)
    is SkinTemperatureGap.NightsMissing -> pluralStringResource(R.plurals.skin_temperature_gap_nights, nights, nights)
    SkinTemperatureGap.ReferenceNight -> stringResource(R.string.skin_temperature_gap_reference)
}
