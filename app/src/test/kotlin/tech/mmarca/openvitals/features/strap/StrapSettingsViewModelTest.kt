package tech.mmarca.openvitals.features.strap

import com.google.common.truth.Truth.assertThat
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import java.security.GeneralSecurityException
import java.time.Instant
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import tech.mmarca.openvitals.data.mirror.sync.MirrorSync
import tech.mmarca.openvitals.data.strap.SecretBox
import tech.mmarca.openvitals.data.strap.StrapSettings
import tech.mmarca.openvitals.data.strap.StrapSync
import tech.mmarca.openvitals.data.strap.StrapSyncState
import tech.mmarca.openvitals.domain.strap.StrapBattery
import tech.mmarca.openvitals.sensors.strap.StrapFailure
import tech.mmarca.openvitals.util.FakeSharedPreferences
import tech.mmarca.openvitals.util.MainDispatcherRule

class StrapSettingsViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private var keystoreWorks = true
    private val box = object : SecretBox {
        override fun seal(plain: ByteArray) =
            if (keystoreWorks) plain.joinToString(",") else throw GeneralSecurityException("keystore")

        override fun open(sealed: String) = sealed.split(",").map { it.toByte() }.toByteArray()
    }
    private val settings = StrapSettings(FakeSharedPreferences(), box)
    private val syncState = MutableStateFlow<StrapSyncState>(StrapSyncState.Idle)
    private val strapSync = mockk<StrapSync> {
        every { state } returns syncState
        every { writePermissions } returns emptySet()
        coEvery { missingTemperaturePermission() } returns emptySet()
    }
    private val mirrorSync = mockk<MirrorSync> { coEvery { refresh() } returns Unit }

    private fun viewModel() = StrapSettingsViewModel(settings, strapSync, mirrorSync)

    @Test fun `a wrong key is said and not stored`() {
        val vm = viewModel()
        vm.typeKey("not a key")
        vm.saveKey()

        assertThat(vm.uiState.value.keyIsWrong).isTrue()
        assertThat(settings.hasKey).isFalse()

        vm.typeKey("not a key!")
        assertThat(vm.uiState.value.keyIsWrong).isFalse()
    }

    @Test fun `a saved key turns the reading on and leaves the field`() = runTest {
        val vm = viewModel()
        vm.typeKey(Key)
        vm.saveKey()
        val state = vm.uiState.first { it.hasKey }

        assertThat(state.enabled).isTrue()
        assertThat(state.typedKey).isEmpty()

        vm.forgetKey()
        assertThat(vm.uiState.value.hasKey).isFalse()
        assertThat(vm.uiState.value.enabled).isFalse()
    }

    @Test fun `a phone that cannot seal the key says so and keeps what was typed`() = runTest {
        keystoreWorks = false
        val vm = viewModel()
        vm.typeKey(Key)
        vm.saveKey()
        val state = vm.uiState.first { it.keyNotSaved }

        assertThat(state.typedKey).isEqualTo(Key)
        assertThat(settings.hasKey).isFalse()
        assertThat(settings.enabled).isFalse()
    }

    @Test fun `the battery is in the notification until it is turned off, the reading is off or the key is gone`() = runTest {
        val battery = StrapBattery(64, isCharging = false, at = Instant.ofEpochSecond(1_800_000_000))
        val vm = viewModel()
        vm.typeKey(Key)
        vm.saveKey()
        vm.uiState.first { it.hasKey }
        assertThat(settings.notifiedBattery.first()).isNull()
        settings.battery = battery
        assertThat(settings.notifiedBattery.first()).isEqualTo(battery)

        vm.setBatteryNotification(false)
        assertThat(vm.uiState.value.batteryNotification).isFalse()
        assertThat(settings.notifiedBattery.first()).isNull()
        vm.setBatteryNotification(true)

        vm.setEnabled(false)
        assertThat(settings.notifiedBattery.first()).isNull()
        vm.setEnabled(true)
        assertThat(settings.notifiedBattery.first()).isEqualTo(battery)

        vm.forgetKey()
        assertThat(settings.notifiedBattery.first()).isNull()
    }

    @Test fun `the copy is read again only after a band that answered`() = runTest {
        coEvery { strapSync.readIfEnabled() } returns StrapSyncState.Failed(StrapFailure.BLUETOOTH_OFF)
        val vm = viewModel()
        vm.readNow()
        coVerify(exactly = 1) { mirrorSync.refresh() }

        coEvery { strapSync.readIfEnabled() } returns StrapSyncState.Done(records = 1, partial = false)
        vm.readNow()
        coVerify(exactly = 3) { mirrorSync.refresh() }
    }

    @Test fun `the band is read even when the copy cannot be`() = runTest {
        coEvery { mirrorSync.refresh() } throws IllegalStateException("refused")
        coEvery { strapSync.readIfEnabled() } returns StrapSyncState.Done(records = 1, partial = false)
        viewModel().readNow()

        coVerify(exactly = 1) { strapSync.readIfEnabled() }
    }

    private companion object {
        const val Key = "00112233445566778899aabbccddeeff"
    }
}
