package tech.mmarca.openvitals.features.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import tech.mmarca.openvitals.R
import tech.mmarca.openvitals.core.period.DayTurn
import tech.mmarca.openvitals.core.period.PersonalDays
import tech.mmarca.openvitals.ui.components.OpenVitalsCard

/** When the day turns: with the user's sleep or at midnight. */
@Composable
internal fun DayTurnCard(selected: DayTurn, onSelect: (DayTurn) -> Unit, modifier: Modifier = Modifier) {
    OpenVitalsCard(modifier = modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(text = stringResource(R.string.settings_day_turn_title), style = MaterialTheme.typography.titleSmall)
            Text(
                text = when (selected) {
                    DayTurn.WHEN_I_SLEEP -> stringResource(R.string.settings_day_turn_sleep_body, PersonalDays.LatestTurn.hour)
                    DayTurn.AT_MIDNIGHT -> stringResource(R.string.settings_day_turn_midnight_body)
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) {
                DayTurn.entries.forEachIndexed { index, turn ->
                    SegmentedButton(
                        selected = selected == turn,
                        onClick = { onSelect(turn) },
                        shape = SegmentedButtonDefaults.itemShape(index = index, count = DayTurn.entries.size),
                        label = {
                            Text(
                                stringResource(
                                    when (turn) {
                                        DayTurn.WHEN_I_SLEEP -> R.string.settings_day_turn_sleep
                                        DayTurn.AT_MIDNIGHT -> R.string.settings_day_turn_midnight
                                    },
                                ),
                            )
                        },
                    )
                }
            }
        }
    }
}
