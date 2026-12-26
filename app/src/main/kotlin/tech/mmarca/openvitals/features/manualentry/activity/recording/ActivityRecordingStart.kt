package tech.mmarca.openvitals.features.manualentry.activity.recording

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.location.Location
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import tech.mmarca.openvitals.R
import tech.mmarca.openvitals.domain.model.BleConnectionStatus
import tech.mmarca.openvitals.domain.model.BleDeviceConnectionStatus
import tech.mmarca.openvitals.domain.model.BleSensorCapability
import tech.mmarca.openvitals.features.manualentry.activity.ActivityEntryType
import tech.mmarca.openvitals.features.manualentry.activity.ActivityRecordingSensor
import tech.mmarca.openvitals.features.manualentry.activity.CardioActivityTypeId
import tech.mmarca.openvitals.features.manualentry.activity.supportsLiveRecording
import tech.mmarca.openvitals.ui.components.OpenVitalsOutlinedButton
import tech.mmarca.openvitals.ui.theme.Spacing

/** The types a live recording offers, cardio first: it is the one the home screen starts. */
internal fun recordableTypes(types: List<ActivityEntryType>): List<ActivityEntryType> =
    types.filter { it.supportsLiveRecording }.sortedByDescending { it.id == CardioActivityTypeId }

/** Why Start cannot be pressed, for the line under it. */
internal enum class RecordingStartBlocker(@param:StringRes val messageRes: Int) {
    NO_WRITE_PERMISSION(R.string.activity_recording_blocked_write_permission),
    BUSY(R.string.activity_recording_blocked_busy),
    GPS_OFF(R.string.activity_recording_blocked_gps_off),
    WAITING_FOR_GPS(R.string.activity_recording_blocked_gps_fix),
    NO_SENSOR(R.string.activity_recording_blocked_sensor),
}

/**
 * The reason [activityRecordingStartEnabled] is false, or null when it is not. [ownStart] is a plan
 * or a watch start, which waits for neither GPS nor a sensor of this phone.
 */
internal fun recordingStartBlocker(
    canWrite: Boolean,
    isBusy: Boolean,
    ownStart: Boolean,
    waitsForGps: Boolean,
    gpsProviderEnabled: Boolean,
    missesSensor: Boolean,
): RecordingStartBlocker? = when {
    isBusy -> RecordingStartBlocker.BUSY
    !canWrite -> RecordingStartBlocker.NO_WRITE_PERMISSION
    ownStart -> null
    waitsForGps && !gpsProviderEnabled -> RecordingStartBlocker.GPS_OFF
    waitsForGps -> RecordingStartBlocker.WAITING_FOR_GPS
    missesSensor -> RecordingStartBlocker.NO_SENSOR
    else -> null
}

@Composable
internal fun RecordingStartBlockerText(blocker: RecordingStartBlocker?) {
    if (blocker == null) return
    Text(
        text = stringResource(blocker.messageRes),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.fillMaxWidth(),
    )
}

/** Zepp, which has to be told to broadcast the band's heart rate before a recording can find it. */
private const val ZeppPackage = "com.huami.watch.hmwatchmanager"

/** With no heart rate sensor connected: how to make a Zepp band send it, and the way there. */
@Composable
internal fun HeartRateSensorHint(deviceStatuses: List<BleDeviceConnectionStatus>, modifier: Modifier = Modifier) {
    val connected = deviceStatuses.any {
        it.status == BleConnectionStatus.CONNECTED && BleSensorCapability.HEART_RATE in it.capabilities
    }
    if (connected) return
    val context = LocalContext.current
    val zepp = remember(context) { context.packageManager.getLaunchIntentForPackage(ZeppPackage) }
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        Text(
            text = stringResource(
                if (zepp == null) R.string.activity_recording_no_heart_rate else R.string.activity_recording_no_heart_rate_zepp,
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (zepp != null) {
            OpenVitalsOutlinedButton(onClick = { context.open(zepp) }, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.activity_recording_open_zepp))
            }
        }
    }
}

private fun Context.open(intent: Intent) {
    try {
        startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        // Uninstalled since the button was drawn.
    }
}

/** Whether Start can be pressed. Without GPS there is nothing to wait for. */
internal fun activityRecordingStartEnabled(
    baseEnabled: Boolean,
    recordingWithoutGps: Boolean,
    supportsGpsRoute: Boolean,
    hasPrecisePermission: Boolean,
    hasPreciseFix: Boolean,
    hasRequiredSensor: Boolean,
): Boolean = baseEnabled && when {
    recordingWithoutGps -> true
    supportsGpsRoute -> !hasPrecisePermission || hasPreciseFix
    else -> hasRequiredSensor
}

/** What pressing Start does. */
internal sealed interface ActivityRecordingStartAction {
    data object RequestActivityRecognitionPermission : ActivityRecordingStartAction

    data object RequestLocationPermission : ActivityRecordingStartAction

    data class StartHeartRateRecoveryTest(
        val config: HeartRateRecoveryTestConfig,
    ) : ActivityRecordingStartAction

    data class StartRecording(
        val initialFix: Location?,
        val restSeconds: Long,
        val withoutGps: Boolean,
    ) : ActivityRecordingStartAction
}

internal fun activityRecordingStartAction(
    supportsStepCounting: Boolean,
    hasActivityRecognitionPermission: Boolean,
    supportsGpsRoute: Boolean,
    recordingWithoutGps: Boolean,
    hasPrecisePermission: Boolean,
    hrrTest: Boolean,
    recordingSensor: ActivityRecordingSensor,
    latestPreciseFix: Location?,
    restSecondsText: String,
    hrrWarmupMinutesText: String = "3",
    hrrTargetBpmText: String = "",
): ActivityRecordingStartAction = when {
    supportsStepCounting && !hasActivityRecognitionPermission ->
        ActivityRecordingStartAction.RequestActivityRecognitionPermission
    // Not asked for when the user declined GPS: a needless location prompt breeds distrust.
    supportsGpsRoute && !recordingWithoutGps && !hasPrecisePermission ->
        ActivityRecordingStartAction.RequestLocationPermission
    hrrTest && recordingSensor == ActivityRecordingSensor.BLE -> {
        val warmupMinutes = hrrWarmupMinutesText.trim().toIntOrNull()
        val targetBpm = hrrTargetBpmText.trim().toIntOrNull()
        ActivityRecordingStartAction.StartHeartRateRecoveryTest(
            HeartRateRecoveryTestConfig(
                warmupSeconds = ((warmupMinutes ?: 3) * 60).coerceIn(0, 60 * 60),
                // A target is optional: the effort can always be ended by hand.
                targetHeartRateBpm = targetBpm?.takeIf { it > 0 },
            ),
        )
    }
    else -> ActivityRecordingStartAction.StartRecording(
        initialFix = if (supportsGpsRoute && !recordingWithoutGps) latestPreciseFix else null,
        restSeconds = restSecondsText.toLongOrNull()?.coerceAtLeast(0L) ?: 0L,
        withoutGps = recordingWithoutGps,
    )
}

/**
 * Whether a recording starts as soon as the activity recognition grant comes in: only when
 * [afterGrant], the start action with that grant held, is starting without GPS. A recovery test
 * is set up first, and with GPS the location grant and a fix come first.
 */
internal fun startsAtActivityRecognitionGrant(afterGrant: ActivityRecordingStartAction): Boolean =
    afterGrant is ActivityRecordingStartAction.StartRecording && afterGrant.withoutGps
