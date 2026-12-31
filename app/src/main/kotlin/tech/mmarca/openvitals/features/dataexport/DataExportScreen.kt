package tech.mmarca.openvitals.features.dataexport

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.io.File
import kotlinx.coroutines.launch
import tech.mmarca.openvitals.R
import tech.mmarca.openvitals.core.performance.offMainIo
import tech.mmarca.openvitals.core.presentation.resolve
import tech.mmarca.openvitals.domain.report.HealthExportFormat
import tech.mmarca.openvitals.features.settings.SettingsSection
import tech.mmarca.openvitals.features.settings.SettingsSectionList
import tech.mmarca.openvitals.healthconnect.HealthConnectFeature
import tech.mmarca.openvitals.ui.components.OpenVitalsButton
import tech.mmarca.openvitals.ui.components.OpenVitalsCard
import tech.mmarca.openvitals.ui.components.OpenVitalsOutlinedButton
import tech.mmarca.openvitals.ui.components.SectionHeader
import tech.mmarca.openvitals.ui.components.WithHealthConnectFeatureScreen
import tech.mmarca.openvitals.ui.theme.LayoutMetrics
import tech.mmarca.openvitals.ui.theme.Spacing

/** Settings, Export data: every daily statistic of a few days as a text file. */
@Composable
fun DataExportScreen(viewModel: DataExportViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val saved = stringResource(R.string.data_export_saved)
    val notSaved = stringResource(R.string.data_export_not_saved)
    val saveLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(state.format.mimeType),
    ) { destination ->
        val file = state.file
        if (destination != null && file != null) {
            scope.launch {
                val done = context.copyExport(file, destination)
                Toast.makeText(context, if (done) saved else notSaved, Toast.LENGTH_SHORT).show()
            }
        }
    }
    WithHealthConnectFeatureScreen(feature = HealthConnectFeature.HEALTH_REPORT) {
        DataExportContent(
            state = state,
            onSelectDays = viewModel::selectDays,
            onSelectFormat = viewModel::selectFormat,
            onBuild = viewModel::build,
            onSave = { state.file?.let { saveLauncher.launch(it.name) } },
            onShare = { state.file?.let { context.shareExport(it, state.format) } },
        )
    }
}

@Composable
internal fun DataExportContent(
    state: DataExportUiState,
    onSelectDays: (Int) -> Unit,
    onSelectFormat: (HealthExportFormat) -> Unit,
    onBuild: () -> Unit,
    onSave: () -> Unit,
    onShare: () -> Unit,
) {
    val cardModifier = Modifier.padding(horizontal = LayoutMetrics.screenGutter).fillMaxWidth()
    SettingsSectionList {
        item { SectionHeader(stringResource(SettingsSection.DATA_EXPORT.titleRes)) }
        item {
            OpenVitalsCard(modifier = cardModifier) {
                Column(
                    modifier = Modifier.padding(LayoutMetrics.cardPadding),
                    verticalArrangement = Arrangement.spacedBy(Spacing.md),
                ) {
                    Text(stringResource(R.string.data_export_body), style = MaterialTheme.typography.bodyMedium)
                    ChoiceRow(R.string.data_export_period) {
                        DataExportPeriods.forEach { days ->
                            FilterChip(
                                selected = state.days == days,
                                onClick = { onSelectDays(days) },
                                label = { Text(stringResource(R.string.report_lookback_days, days)) },
                                enabled = !state.isBuilding,
                            )
                        }
                    }
                    ChoiceRow(R.string.data_export_format) {
                        HealthExportFormat.entries.forEach { format ->
                            FilterChip(
                                selected = state.format == format,
                                onClick = { onSelectFormat(format) },
                                label = { Text("." + format.extension) },
                                enabled = !state.isBuilding,
                            )
                        }
                    }
                    ExportResult(state, onBuild, onSave, onShare)
                    Text(
                        text = stringResource(R.string.data_export_privacy),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun ChoiceRow(titleRes: Int, chips: @Composable () -> Unit) {
    Column {
        Text(stringResource(titleRes), style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) { chips() }
    }
}

/** The button that makes the file, then the ones that take it out of the app. */
@Composable
private fun ColumnScope.ExportResult(
    state: DataExportUiState,
    onBuild: () -> Unit,
    onSave: () -> Unit,
    onShare: () -> Unit,
) {
    state.error.resolve()?.let {
        Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
    }
    if (state.isBuilding) {
        Text(stringResource(R.string.data_export_building), style = MaterialTheme.typography.bodyMedium)
        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
    }
    if (state.file == null) {
        OpenVitalsButton(onClick = onBuild, enabled = !state.isBuilding, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.data_export_build))
        }
        return
    }
    Text(stringResource(R.string.data_export_ready, state.file.name), style = MaterialTheme.typography.bodyMedium)
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        OpenVitalsButton(onClick = onShare, modifier = Modifier.weight(1f)) {
            Text(stringResource(R.string.report_share_action))
        }
        OpenVitalsOutlinedButton(onClick = onSave, modifier = Modifier.weight(1f)) {
            Text(stringResource(R.string.report_save_action))
        }
    }
}

private fun Context.shareExport(file: File, format: HealthExportFormat) {
    val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", file)
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = format.mimeType
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        clipData = ClipData.newUri(contentResolver, file.name, uri)
    }
    runCatching { startActivity(Intent.createChooser(intent, getString(R.string.data_export_share_title))) }
}

private suspend fun Context.copyExport(file: File, destination: Uri): Boolean = offMainIo {
    contentResolver.openOutputStream(destination)?.use { output ->
        file.inputStream().use { it.copyTo(output) }
    } ?: error("no output stream")
}.isSuccess
