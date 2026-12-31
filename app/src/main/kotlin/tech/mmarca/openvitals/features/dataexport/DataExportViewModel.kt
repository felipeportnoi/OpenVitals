package tech.mmarca.openvitals.features.dataexport

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.File
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import tech.mmarca.openvitals.R
import tech.mmarca.openvitals.core.presentation.ScreenError
import tech.mmarca.openvitals.core.presentation.toScreenError
import tech.mmarca.openvitals.domain.report.HealthExportFormat

/** The periods offered, in days, today included. */
val DataExportPeriods = listOf(7, 14, 30)

data class DataExportUiState(
    val days: Int = DataExportPeriods.first(),
    val format: HealthExportFormat = HealthExportFormat.MARKDOWN,
    val isBuilding: Boolean = false,
    /** The file made from the choices on screen, waiting to be saved or shared. */
    val file: File? = null,
    val error: ScreenError? = null,
)

@HiltViewModel
class DataExportViewModel @Inject constructor(
    private val builder: HealthExportBuilder,
) : ViewModel() {
    private val _uiState = MutableStateFlow(DataExportUiState())
    val uiState: StateFlow<DataExportUiState> = _uiState.asStateFlow()

    fun selectDays(days: Int) = choose { copy(days = days) }

    fun selectFormat(format: HealthExportFormat) = choose { copy(format = format) }

    /** Another choice makes the file at hand the wrong one. */
    private fun choose(change: DataExportUiState.() -> DataExportUiState) {
        if (_uiState.value.isBuilding) return
        _uiState.value = _uiState.value.change().copy(file = null, error = null)
    }

    fun build() {
        val state = _uiState.value
        if (state.isBuilding) return
        _uiState.value = state.copy(isBuilding = true, file = null, error = null)
        viewModelScope.launch {
            _uiState.value = try {
                state.copy(file = builder.build(state.days, state.format), error = null)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: HealthExportIncomplete) {
                state.copy(file = null, error = ScreenError.Text(R.string.data_export_incomplete))
            } catch (failure: Exception) {
                state.copy(file = null, error = failure.toScreenError(R.string.screen_error_generic))
            }
        }
    }
}
