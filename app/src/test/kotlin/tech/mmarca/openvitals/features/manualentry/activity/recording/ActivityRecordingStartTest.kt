package tech.mmarca.openvitals.features.manualentry.activity.recording

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import tech.mmarca.openvitals.features.manualentry.activity.CardioActivityTypeId
import tech.mmarca.openvitals.features.manualentry.activity.DefaultActivityEntryTypes

class ActivityRecordingStartTest {

    private fun blocker(
        canWrite: Boolean = true,
        isBusy: Boolean = false,
        ownStart: Boolean = false,
        waitsForGps: Boolean = false,
        gpsProviderEnabled: Boolean = true,
        missesSensor: Boolean = false,
    ) = recordingStartBlocker(canWrite, isBusy, ownStart, waitsForGps, gpsProviderEnabled, missesSensor)

    @Test fun `each reason has its own message and none leaves the line out`() {
        assertThat(blocker()).isNull()
        assertThat(blocker(isBusy = true, canWrite = false)).isEqualTo(RecordingStartBlocker.BUSY)
        assertThat(blocker(canWrite = false)).isEqualTo(RecordingStartBlocker.NO_WRITE_PERMISSION)
        assertThat(blocker(waitsForGps = true, gpsProviderEnabled = false)).isEqualTo(RecordingStartBlocker.GPS_OFF)
        assertThat(blocker(waitsForGps = true)).isEqualTo(RecordingStartBlocker.WAITING_FOR_GPS)
        assertThat(blocker(missesSensor = true)).isEqualTo(RecordingStartBlocker.NO_SENSOR)
    }

    @Test fun `a plan or a watch start waits for neither GPS nor a sensor`() {
        assertThat(blocker(ownStart = true, waitsForGps = true, missesSensor = true)).isNull()
    }

    @Test fun `cardio is the first type a recording offers and needs no GPS`() {
        val cardio = recordableTypes(DefaultActivityEntryTypes).first()
        assertThat(cardio.id).isEqualTo(CardioActivityTypeId)
        assertThat(cardio.supportsGpsRoute).isFalse()
    }
}
