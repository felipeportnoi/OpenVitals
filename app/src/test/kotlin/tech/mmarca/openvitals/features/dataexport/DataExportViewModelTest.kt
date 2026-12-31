package tech.mmarca.openvitals.features.dataexport

import com.google.common.truth.Truth.assertThat
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import java.io.File
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test
import tech.mmarca.openvitals.R
import tech.mmarca.openvitals.core.presentation.ScreenError
import tech.mmarca.openvitals.domain.report.HealthExportFormat

@OptIn(ExperimentalCoroutinesApi::class)
class DataExportViewModelTest {

    private val builder = mockk<HealthExportBuilder>()
    private val file = File("export.txt")

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After fun tearDown() = Dispatchers.resetMain()

    @Test fun `the file is made from the choices, and another choice drops it`() {
        coEvery { builder.build(any(), any(), any()) } returns file
        val viewModel = DataExportViewModel(builder)
        viewModel.selectDays(30)
        viewModel.selectFormat(HealthExportFormat.PLAIN_TEXT)

        viewModel.build()

        coVerify { builder.build(30, HealthExportFormat.PLAIN_TEXT, any()) }
        assertThat(viewModel.uiState.value.file).isEqualTo(file)
        assertThat(viewModel.uiState.value.isBuilding).isFalse()

        viewModel.selectDays(7)
        assertThat(viewModel.uiState.value.file).isNull()
    }

    @Test fun `a refused read gives no file and says to try again`() {
        coEvery { builder.build(any(), any(), any()) } throws HealthExportIncomplete()
        val viewModel = DataExportViewModel(builder)

        viewModel.build()

        assertThat(viewModel.uiState.value.file).isNull()
        assertThat(viewModel.uiState.value.error).isEqualTo(ScreenError.Text(R.string.data_export_incomplete))
        assertThat(viewModel.uiState.value.isBuilding).isFalse()
    }
}
