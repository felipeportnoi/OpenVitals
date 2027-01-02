package tech.mmarca.openvitals.features.strap

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.ZoneId
import org.openstrap.protocol.history.HistoryDataType
import tech.mmarca.openvitals.R
import tech.mmarca.openvitals.core.presentation.DateTimeFormatterProvider
import tech.mmarca.openvitals.core.reminders.hasNotificationPermission
import tech.mmarca.openvitals.data.strap.StrapSyncState
import tech.mmarca.openvitals.domain.strap.StrapBattery
import tech.mmarca.openvitals.features.settings.SettingsSection
import tech.mmarca.openvitals.features.settings.SettingsSectionList
import tech.mmarca.openvitals.sensors.strap.StrapFailure
import tech.mmarca.openvitals.sensors.strap.StrapStep
import tech.mmarca.openvitals.ui.components.InlineGrantPrompt
import tech.mmarca.openvitals.ui.components.OpenVitalsButton
import tech.mmarca.openvitals.ui.components.OpenVitalsCard
import tech.mmarca.openvitals.ui.components.OpenVitalsTextButton
import tech.mmarca.openvitals.ui.components.SectionHeader
import tech.mmarca.openvitals.ui.components.rememberHealthConnectPermissionLauncher
import tech.mmarca.openvitals.ui.components.rememberNotificationPermissionRequest
import tech.mmarca.openvitals.ui.theme.LayoutMetrics
import tech.mmarca.openvitals.ui.theme.Spacing

/** Settings, Helio Strap: reads the strap without Zepp in between, when the user asks for new data. */
@Composable
fun StrapSettingsScreen(viewModel: StrapSettingsViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val healthPermissions = rememberHealthConnectPermissionLauncher(onGranted = viewModel::readNow)
    val bluetoothPermissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { granted ->
        if (granted.values.all { it }) viewModel.readNow()
    }
    val context = LocalContext.current
    var notificationsAllowed by remember { mutableStateOf(hasNotificationPermission(context)) }
    // Given in the system's settings, it is seen on the way back.
    LifecycleResumeEffect(Unit) {
        val allowed = hasNotificationPermission(context)
        if (allowed && !notificationsAllowed) viewModel.setBatteryNotification(viewModel.uiState.value.batteryNotification)
        notificationsAllowed = allowed
        onPauseOrDispose {}
    }
    val notifications = rememberNotificationPermissionRequest { notificationsAllowed = it }
    StrapSettingsContent(
        state = state,
        notificationsAllowed = notificationsAllowed,
        onTypeKey = viewModel::typeKey,
        onSaveKey = viewModel::saveKey,
        onEnabled = viewModel::setEnabled,
        onBatteryNotification = { shown ->
            viewModel.setBatteryNotification(shown)
            if (shown) notifications.request { viewModel.setBatteryNotification(true) }
        },
        onForget = viewModel::forgetKey,
        onRead = viewModel::readNow,
        onGrantBluetooth = { bluetoothPermissions.launch(BluetoothPermissions) },
        onGrantWrite = { healthPermissions.launch(viewModel.writePermissions + state.missingTemperature) },
        onGrantTemperature = { healthPermissions.launch(state.missingTemperature) },
    )
}

private val BluetoothPermissions: Array<String> =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
    } else {
        // Below API 31 a scan finds nothing without fine location.
        arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
    }

@Composable
internal fun StrapSettingsContent(
    state: StrapSettingsUiState,
    notificationsAllowed: Boolean,
    onTypeKey: (String) -> Unit,
    onSaveKey: () -> Unit,
    onEnabled: (Boolean) -> Unit,
    onBatteryNotification: (Boolean) -> Unit,
    onForget: () -> Unit,
    onRead: () -> Unit,
    onGrantBluetooth: () -> Unit,
    onGrantWrite: () -> Unit,
    onGrantTemperature: () -> Unit,
) {
    SettingsSectionList {
        item { SectionHeader(stringResource(SettingsSection.HELIO_STRAP.titleRes)) }
        item {
            StrapCard {
                Text(stringResource(R.string.strap_body), style = MaterialTheme.typography.bodyMedium)
                if (state.hasKey) {
                    SwitchRow(R.string.strap_enabled, R.string.strap_enabled_body, state.enabled, onEnabled)
                    if (state.enabled) {
                        ReadingStatus(state, onRead, onGrantBluetooth, onGrantWrite, onGrantTemperature)
                        BatteryNotification(state.batteryNotification, notificationsAllowed, onBatteryNotification)
                    }
                    OpenVitalsTextButton(onClick = onForget, enabled = state.sync !is StrapSyncState.Running) {
                        Text(stringResource(R.string.strap_forget_key))
                    }
                } else {
                    KeyField(state, onTypeKey, onSaveKey)
                }
            }
        }
        item {
            StrapCard {
                Text(stringResource(R.string.strap_zepp_title), style = MaterialTheme.typography.titleSmall)
                listOf(R.string.strap_zepp_one_link, R.string.strap_zepp_keep, R.string.strap_zepp_twice, R.string.strap_live, R.string.strap_missing)
                    .forEach { SmallText(it) }
            }
        }
    }
}

@Composable
private fun StrapCard(content: @Composable ColumnScope.() -> Unit) {
    OpenVitalsCard(modifier = Modifier.padding(horizontal = LayoutMetrics.screenGutter, vertical = Spacing.sm).fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(LayoutMetrics.cardPadding),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
            content = content,
        )
    }
}

@Composable
private fun SmallText(@StringRes text: Int) {
    Text(
        text = stringResource(text),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun KeyField(state: StrapSettingsUiState, onTypeKey: (String) -> Unit, onSaveKey: () -> Unit) {
    val supportingText = when {
        state.keyIsWrong -> R.string.strap_key_wrong
        state.keyNotSaved -> R.string.strap_key_not_saved
        else -> R.string.strap_key_hint
    }
    OutlinedTextField(
        value = state.typedKey,
        onValueChange = onTypeKey,
        label = { Text(stringResource(R.string.strap_key_label)) },
        supportingText = { Text(stringResource(supportingText)) },
        isError = state.keyIsWrong || state.keyNotSaved,
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        // A password field, so the keyboard neither learns the key nor suggests it.
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
        modifier = Modifier.fillMaxWidth(),
    )
    OpenVitalsButton(onClick = onSaveKey, enabled = state.typedKey.isNotBlank(), modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.strap_save_key))
    }
}

@Composable
private fun BatteryNotification(shown: Boolean, allowed: Boolean, onShown: (Boolean) -> Unit) {
    SwitchRow(R.string.strap_notification_switch, R.string.strap_notification_switch_body, shown, onShown)
    if (shown && !allowed) {
        InlineGrantPrompt(
            message = stringResource(R.string.strap_notification_not_allowed),
            actionLabel = stringResource(R.string.strap_grant),
            onGrant = { onShown(true) },
        )
    }
}

@Composable
private fun SwitchRow(@StringRes title: Int, @StringRes body: Int, checked: Boolean, onChecked: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChecked)
            .padding(vertical = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(stringResource(title), style = MaterialTheme.typography.bodyMedium)
            SmallText(body)
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}

@Composable
private fun ReadingStatus(
    state: StrapSettingsUiState,
    onRead: () -> Unit,
    onGrantBluetooth: () -> Unit,
    onGrantWrite: () -> Unit,
    onGrantTemperature: () -> Unit,
) {
    val latest = remember(state.latestRecord) {
        state.latestRecord?.let { DateTimeFormatterProvider().mediumDateTime().format(it.atZone(ZoneId.systemDefault())) }
    }
    if (latest != null) Text(stringResource(R.string.strap_latest, latest), style = MaterialTheme.typography.bodyMedium)
    state.battery?.let { BatteryLine(it) }
    val sync = state.sync
    when {
        sync is StrapSyncState.Running -> {
            Text(stepText(sync.step), style = MaterialTheme.typography.bodyMedium)
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }
        sync is StrapSyncState.Done -> Text(
            text = stringResource(if (sync.partial) R.string.strap_done_partial else R.string.strap_done, sync.records),
            style = MaterialTheme.typography.bodyMedium,
        )
        sync is StrapSyncState.NoWritePermission -> InlineGrantPrompt(
            message = stringResource(R.string.strap_no_write),
            actionLabel = stringResource(R.string.strap_grant),
            onGrant = onGrantWrite,
        )
        sync is StrapSyncState.Failed && sync.failure == StrapFailure.NO_BLUETOOTH_PERMISSION -> InlineGrantPrompt(
            message = stringResource(R.string.strap_no_bluetooth_permission),
            actionLabel = stringResource(R.string.strap_grant),
            onGrant = onGrantBluetooth,
        )
        sync is StrapSyncState.Failed -> Text(
            text = stringResource(failureText(sync.failure)),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error,
        )
    }
    // The grants a read cannot do without are asked for first, and this one with them.
    if (state.missingTemperature.isNotEmpty() && sync !is StrapSyncState.NoWritePermission) {
        InlineGrantPrompt(
            message = stringResource(R.string.strap_no_temperature_write),
            actionLabel = stringResource(R.string.strap_grant),
            onGrant = onGrantTemperature,
        )
    }
    OpenVitalsButton(onClick = onRead, enabled = sync !is StrapSyncState.Running, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.strap_read_now))
    }
}

@Composable
private fun BatteryLine(battery: StrapBattery) {
    val time = remember(battery) { DateTimeFormatterProvider().mediumDateTime().format(battery.at.atZone(ZoneId.systemDefault())) }
    Text(
        text = stringResource(if (battery.isCharging) R.string.strap_battery_charging else R.string.strap_battery, battery.percent, time),
        style = MaterialTheme.typography.bodyMedium,
    )
}

@StringRes
private fun failureText(failure: StrapFailure?): Int = when (failure) {
    StrapFailure.NO_BLUETOOTH_PERMISSION -> R.string.strap_no_bluetooth_permission
    StrapFailure.BLUETOOTH_OFF -> R.string.strap_bluetooth_off
    StrapFailure.NOT_FOUND -> R.string.strap_not_found
    StrapFailure.WRONG_KEY -> R.string.strap_key_refused
    StrapFailure.LINK_LOST -> R.string.strap_link_lost
    null -> R.string.strap_not_saved
}

@Composable
private fun stepText(step: StrapStep): String = when (step) {
    StrapStep.Searching -> stringResource(R.string.strap_searching)
    StrapStep.Connecting -> stringResource(R.string.strap_connecting)
    is StrapStep.Reading -> stringResource(
        R.string.strap_reading,
        stringResource(
            when (step.type) {
                HistoryDataType.ACTIVITY -> R.string.strap_kind_activity
                HistoryDataType.SLEEP_RESULT -> R.string.strap_kind_sleep
                HistoryDataType.HRV_RMSSD -> R.string.strap_kind_hrv
                HistoryDataType.RESTING_HEART_RATE -> R.string.strap_kind_resting
                HistoryDataType.SPO2_SINGLE -> R.string.strap_kind_oxygen
                HistoryDataType.SLEEP_BREATH_RATE -> R.string.strap_kind_breath
                HistoryDataType.STRESS_ALL_DAY -> R.string.strap_kind_stress
                HistoryDataType.BODY_TEMPERATURE_ALL_DAY -> R.string.strap_kind_temperature
                HistoryDataType.SPO2_OSA, HistoryDataType.SPO2_OSA_EVENT, HistoryDataType.SPO2_OSA_EVENT_ALT -> R.string.strap_kind_sleep_oxygen
                HistoryDataType.PAI -> R.string.strap_figure_pai
                HistoryDataType.RECOVERY_HEART_RATE -> R.string.strap_kind_recovery
                else -> R.string.strap_kind_workouts
            },
        ),
    )
}
