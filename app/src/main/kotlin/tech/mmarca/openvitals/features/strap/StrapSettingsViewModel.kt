package tech.mmarca.openvitals.features.strap

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Instant
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import tech.mmarca.openvitals.data.mirror.sync.MirrorSync
import tech.mmarca.openvitals.data.strap.StrapSettings
import tech.mmarca.openvitals.data.strap.StrapSync
import tech.mmarca.openvitals.data.strap.StrapSyncState
import tech.mmarca.openvitals.data.strap.parseStrapKey
import tech.mmarca.openvitals.domain.strap.StrapBattery
import tech.mmarca.openvitals.features.today.optional

data class StrapSettingsUiState(
    val hasKey: Boolean = false,
    val enabled: Boolean = false,
    /** What is typed or pasted; gone from memory once saved. */
    val typedKey: String = "",
    val keyIsWrong: Boolean = false,
    /** The phone's keystore refused to seal the key; what was typed stays. */
    val keyNotSaved: Boolean = false,
    val batteryNotification: Boolean = true,
    val latestRecord: Instant? = null,
    val battery: StrapBattery? = null,
    /** The grant to write skin temperature, when it is the only thing missing; empty otherwise. */
    val missingTemperature: Set<String> = emptySet(),
    val sync: StrapSyncState = StrapSyncState.Idle,
)

@HiltViewModel
class StrapSettingsViewModel @Inject constructor(
    private val settings: StrapSettings,
    private val strapSync: StrapSync,
    private val mirrorSync: MirrorSync,
) : ViewModel() {
    private val _uiState = MutableStateFlow(StrapSettingsUiState())
    val uiState: StateFlow<StrapSettingsUiState> = _uiState.asStateFlow()

    val writePermissions: Set<String> = strapSync.writePermissions

    init {
        showStored()
        viewModelScope.launch {
            strapSync.state.collect { sync ->
                _uiState.update { it.copy(sync = sync) }
                if (sync is StrapSyncState.Done) showStored()
            }
        }
    }

    fun typeKey(text: String) = _uiState.update { it.copy(typedKey = text, keyIsWrong = false, keyNotSaved = false) }

    /** Saving a key turns the reading on: it is what the key is for. */
    fun saveKey() {
        val key = parseStrapKey(_uiState.value.typedKey)
        if (key == null) {
            _uiState.update { it.copy(keyIsWrong = true) }
            return
        }
        viewModelScope.launch {
            val saved = optional(false) {
                withContext(Dispatchers.IO) {
                    settings.saveKey(key)
                    settings.enabled = true
                }
                true
            }
            _uiState.update { if (saved) it.copy(typedKey = "") else it.copy(keyNotSaved = true) }
            showStored()
        }
    }

    fun setEnabled(enabled: Boolean) {
        settings.enabled = enabled
        showStored()
    }

    /** Also called once notifications are allowed, so that the notification comes without waiting for a read. */
    fun setBatteryNotification(shown: Boolean) {
        settings.batteryNotification = shown
        showStored()
    }

    fun forgetKey() {
        settings.forget()
        showStored()
    }

    /** What the home screen's "update" does: Zepp's news first, so that nothing it wrote is written twice. */
    fun readNow() {
        viewModelScope.launch {
            optional(Unit) { mirrorSync.refresh() }
            if (strapSync.readIfEnabled() is StrapSyncState.Done) optional(Unit) { mirrorSync.refresh() }
        }
    }

    private fun showStored() {
        _uiState.update {
            it.copy(
                hasKey = settings.hasKey,
                enabled = settings.enabled,
                batteryNotification = settings.batteryNotification,
                latestRecord = settings.latestRecord,
                battery = settings.battery,
            )
        }
        viewModelScope.launch {
            val missing = optional(emptySet()) { strapSync.missingTemperaturePermission() }
            _uiState.update { it.copy(missingTemperature = missing) }
        }
    }
}
