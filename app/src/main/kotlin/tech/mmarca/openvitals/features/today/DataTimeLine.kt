package tech.mmarca.openvitals.features.today

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import java.time.LocalDate
import java.time.ZoneId
import tech.mmarca.openvitals.R
import tech.mmarca.openvitals.core.presentation.DateTimeFormatterProvider
import tech.mmarca.openvitals.data.mirror.read.LatestRecord
import tech.mmarca.openvitals.ui.theme.BrandColors
import tech.mmarca.openvitals.ui.theme.LayoutMetrics
import tech.mmarca.openvitals.ui.theme.Spacing

/** Said once under the data's time: a band with no battery measures no night. */
@Composable
internal fun LowStrapBattery(percent: Int) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(bottom = Spacing.sm),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Not the red of a low level: on a red day it would not show.
        Dot(LocalContentColor.current)
        Text(
            text = stringResource(R.string.today_strap_battery_low, percent),
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(start = Spacing.sm),
        )
    }
}

/** How far the data goes, and the way to ask for more: the band reaches the app through Zepp, some time late, or directly. */
@Composable
internal fun DataTimeLine(latest: LatestRecord?, isPulling: Boolean, strapFailed: Boolean, onRefresh: () -> Unit) {
    val time = remember(latest) {
        latest?.time?.atZone(ZoneId.systemDefault())?.let {
            val formats = DateTimeFormatterProvider()
            // Yesterday's 23:10 must not read as today's.
            (if (it.toLocalDate() == LocalDate.now()) formats.shortTime() else formats.mediumDateTime()).format(it)
        }
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = !isPulling, onClick = onRefresh)
            .heightIn(min = LayoutMetrics.minTouchTarget),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Dot(if (isPulling || strapFailed || latest == null) BrandColors.Medium else LocalContentColor.current)
        Text(
            text = when {
                isPulling -> stringResource(R.string.today_data_refreshing)
                strapFailed -> stringResource(R.string.today_strap_failed)
                time == null -> stringResource(R.string.today_data_none)
                latest?.fromStrap == true -> stringResource(R.string.today_data_strap, time)
                latest?.fromZepp == true -> stringResource(R.string.today_data_zepp, time)
                else -> stringResource(R.string.today_data_other, time)
            },
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(start = Spacing.sm),
        )
    }
}
